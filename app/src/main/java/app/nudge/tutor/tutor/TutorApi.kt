package app.nudge.tutor.tutor

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** How a tutor request ended. */
sealed interface TutorOutcome {
    data class Done(val stopReason: String, val costEur: Double, val monthSpentEur: Double, val monthBudgetEur: Double) : TutorOutcome
    data class Failed(val error: TutorError) : TutorOutcome
}

data class PairResult(val connection: TutorConnection?, val error: TutorError?)

data class ProxyStatus(val deviceName: String, val model: String, val monthSpentEur: Double, val monthBudgetEur: Double)

/** HTTP calls to the tutor proxy (proxy/src/index.ts). Blocking I/O runs on Dispatchers.IO. */
object TutorApi {
    private const val CONNECT_TIMEOUT_MS = 15_000
    /** The tutor may think for a while before the first words. */
    private const val READ_TIMEOUT_MS = 120_000

    private fun open(url: String, method: String, token: String?): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json, text/event-stream")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
        }

    private fun HttpURLConnection.sendJson(body: String) {
        doOutput = true
        val bytes = body.toByteArray(Charsets.UTF_8)
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        setFixedLengthStreamingMode(bytes.size)
        outputStream.use { it.write(bytes) }
    }

    private fun HttpURLConnection.errorCode(): String? = runCatching {
        val text = errorStream?.bufferedReader()?.use { it.readText() } ?: return@runCatching null
        JSONObject(text).optJSONObject("error")?.optString("code")
    }.getOrNull()

    /** Trades a pairing code from the admin page for a device token. */
    suspend fun pair(serverUrl: String, code: String, deviceName: String): PairResult = withContext(Dispatchers.IO) {
        try {
            val connection = open("$serverUrl/v1/pair", "POST", null)
            try {
                connection.sendJson(JSONObject().put("code", code).put("deviceName", deviceName).toString())
                val status = connection.responseCode
                if (status != 200) {
                    val code = connection.errorCode()
                    return@withContext PairResult(null, if (code == "bad_code") TutorError.UNAUTHORIZED else TutorError.from(status, code))
                }
                val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                PairResult(TutorConnection(serverUrl, json.getString("token"), json.optString("deviceName")), null)
            } finally {
                connection.disconnect()
            }
        } catch (e: IOException) {
            PairResult(null, TutorError.NETWORK)
        } catch (e: org.json.JSONException) {
            PairResult(null, TutorError.GENERIC)
        }
    }

    /** Checks the token and reads this month's spend. Null if unreachable. */
    suspend fun status(connection: TutorConnection): Result<ProxyStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val http = open("${connection.serverUrl}/v1/status", "GET", connection.token)
            try {
                val status = http.responseCode
                if (status != 200) throw TutorException(TutorError.from(status, http.errorCode()))
                val json = JSONObject(http.inputStream.bufferedReader().use { it.readText() })
                ProxyStatus(
                    deviceName = json.optString("deviceName"),
                    model = json.optString("model"),
                    monthSpentEur = json.optDouble("monthSpentEur", 0.0),
                    monthBudgetEur = json.optDouble("monthBudgetEur", 0.0),
                )
            } finally {
                http.disconnect()
            }
        }
    }

    /** Builds the request body for POST /v1/tutor. */
    fun requestBody(turns: List<OutgoingTurn>, locale: String, profile: JSONObject?): String {
        val messages = JSONArray()
        for (turn in turns) {
            val message = JSONObject()
                .put("role", if (turn.role == Role.STUDENT) "user" else "assistant")
                .put("text", turn.text)
            if (turn.images.isNotEmpty()) {
                val images = JSONArray()
                turn.images.forEach { images.put(Base64.encodeToString(it.jpeg, Base64.NO_WRAP)) }
                message.put("images", images)
            }
            messages.put(message)
        }
        val body = JSONObject().put("messages", messages).put("locale", locale)
        if (profile != null) body.put("profile", profile)
        return body.toString()
    }

    /**
     * Sends the conversation and streams the answer: [onText] receives each new piece of text.
     * Cancelling the coroutine closes the connection, which also stops the tutor on the proxy.
     */
    suspend fun stream(connection: TutorConnection, body: String, onText: (String) -> Unit): TutorOutcome =
        withContext(Dispatchers.IO) {
            val http = try {
                open("${connection.serverUrl}/v1/tutor", "POST", connection.token)
            } catch (e: IOException) {
                return@withContext TutorOutcome.Failed(TutorError.NETWORK)
            }
            val cancelHandle = currentCoroutineContext().job.invokeOnCompletion { http.disconnect() }
            try {
                http.sendJson(body)
                val status = http.responseCode
                if (status != 200) return@withContext TutorOutcome.Failed(TutorError.from(status, http.errorCode()))
                val parser = SseParser()
                http.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val line = reader.readLine() ?: break
                        val event = parser.feed(line) ?: continue
                        val data = runCatching { JSONObject(event.data) }.getOrNull() ?: continue
                        when (event.name) {
                            "delta" -> onText(data.optString("text"))
                            "done" -> return@withContext TutorOutcome.Done(
                                stopReason = data.optString("stopReason", "end"),
                                costEur = data.optDouble("costEur", 0.0),
                                monthSpentEur = data.optDouble("monthSpentEur", 0.0),
                                monthBudgetEur = data.optDouble("monthBudgetEur", 0.0),
                            )
                            "error" -> return@withContext TutorOutcome.Failed(TutorError.from(200, data.optString("code")))
                        }
                    }
                }
                TutorOutcome.Failed(TutorError.NETWORK)
            } catch (e: IOException) {
                currentCoroutineContext().ensureActive()
                TutorOutcome.Failed(TutorError.NETWORK)
            } finally {
                cancelHandle.dispose()
                http.disconnect()
            }
        }
}

class TutorException(val error: TutorError) : Exception(error.name)
