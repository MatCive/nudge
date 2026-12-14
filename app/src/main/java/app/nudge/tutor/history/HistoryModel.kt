package app.nudge.tutor.history

import app.nudge.tutor.tutor.Role
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.text.Normalizer

/** A picture of a saved conversation: [file] holds the encrypted JPEG, [thumbnail] is a data URL. */
data class StoredImage(val file: String, val thumbnail: String)

data class StoredMessage(
    val role: Role,
    val text: String,
    val at: Long,
    val images: List<StoredImage> = emptyList(),
    /** Name of the [app.nudge.tutor.tutor.TutorError], if the answer failed. */
    val error: String? = null,
)

/** One conversation, from "New question" to the next one. */
data class SessionRecord(
    val id: String,
    val startedAt: Long,
    val updatedAt: Long,
    val messages: List<StoredMessage>,
)

/** What lists and searches show, without opening the conversation. */
data class SessionSummary(
    val id: String,
    val startedAt: Long,
    val updatedAt: Long,
    /** Beginning of the first question; empty when it was only a picture. */
    val title: String,
    val questions: Int,
    val images: Int,
)

/** Pure history logic: JSON format, summaries, search, retention, export. Unit-tested. */
object HistoryCodec {
    const val TITLE_LENGTH = 80
    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun toJson(record: SessionRecord): JSONObject {
        val messages = JSONArray()
        record.messages.forEach { m ->
            val images = JSONArray()
            m.images.forEach { images.put(JSONObject().put("file", it.file).put("thumbnail", it.thumbnail)) }
            messages.put(
                JSONObject()
                    .put("role", m.role.name.lowercase())
                    .put("text", m.text)
                    .put("at", m.at)
                    .put("images", images)
                    .put("error", m.error ?: JSONObject.NULL),
            )
        }
        return JSONObject()
            .put("version", 1)
            .put("id", record.id)
            .put("startedAt", record.startedAt)
            .put("updatedAt", record.updatedAt)
            .put("messages", messages)
    }

    fun fromJson(json: JSONObject): SessionRecord {
        val array = json.optJSONArray("messages") ?: JSONArray()
        val messages = List(array.length()) { i ->
            val m = array.getJSONObject(i)
            val images = m.optJSONArray("images") ?: JSONArray()
            StoredMessage(
                role = if (m.optString("role") == "tutor") Role.TUTOR else Role.STUDENT,
                text = m.optString("text"),
                at = m.optLong("at"),
                images = List(images.length()) { j ->
                    val image = images.getJSONObject(j)
                    StoredImage(image.optString("file"), image.optString("thumbnail"))
                },
                error = if (m.isNull("error")) null else m.optString("error").ifBlank { null },
            )
        }
        return SessionRecord(json.getString("id"), json.optLong("startedAt"), json.optLong("updatedAt"), messages)
    }

    fun summary(record: SessionRecord): SessionSummary {
        val questions = record.messages.filter { it.role == Role.STUDENT }
        val first = questions.firstOrNull { it.text.isNotBlank() }?.text.orEmpty()
        return SessionSummary(
            id = record.id,
            startedAt = record.startedAt,
            updatedAt = record.updatedAt,
            title = title(first),
            questions = questions.size,
            images = record.messages.sumOf { it.images.size },
        )
    }

    /** First line of [text], shortened on a word boundary. */
    fun title(text: String): String {
        val line = text.trim().lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        if (line.length <= TITLE_LENGTH) return line
        val cut = line.lastIndexOf(' ', TITLE_LENGTH).takeIf { it > TITLE_LENGTH / 2 } ?: TITLE_LENGTH
        return line.substring(0, cut).trimEnd() + "…"
    }

    fun summariesToJson(summaries: List<SessionSummary>): JSONArray {
        val array = JSONArray()
        summaries.forEach {
            array.put(
                JSONObject()
                    .put("id", it.id)
                    .put("startedAt", it.startedAt)
                    .put("updatedAt", it.updatedAt)
                    .put("title", it.title)
                    .put("questions", it.questions)
                    .put("images", it.images),
            )
        }
        return array
    }

    fun summariesFromJson(array: JSONArray): List<SessionSummary> = List(array.length()) { i ->
        val o = array.getJSONObject(i)
        SessionSummary(
            o.getString("id"),
            o.optLong("startedAt"),
            o.optLong("updatedAt"),
            o.optString("title"),
            o.optInt("questions"),
            o.optInt("images"),
        )
    }

    /** Newest first. */
    fun sorted(summaries: Collection<SessionSummary>): List<SessionSummary> = summaries.sortedByDescending { it.updatedAt }

    /** Lower case without accents, so "perche" finds "perché". */
    fun normalise(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()

    /** True when every word of [query] appears somewhere in the conversation. */
    fun matches(record: SessionRecord, query: String): Boolean {
        val words = normalise(query).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return true
        val haystack = normalise(record.messages.joinToString("\n") { it.text })
        return words.all { haystack.contains(it) }
    }

    /** Ids of conversations last used more than [days] days before [now]; none when days is 0. */
    fun expired(summaries: List<SessionSummary>, now: Long, days: Int): List<String> =
        if (days <= 0) emptyList() else summaries.filter { now - it.updatedAt > days * DAY_MS }.map { it.id }

    /** File name for an image, derived from its content: saving again never duplicates it. */
    fun imageFileName(jpeg: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(jpeg)
        return "img-" + digest.take(12).joinToString("") { "%02x".format(it) } + ".bin"
    }

    /** Valid session ids only (they become folder names). */
    fun isValidId(id: String): Boolean = id.matches(Regex("[a-z0-9-]{8,64}"))

    /**
     * Plain-text transcript for the parent's export. [formatTime] formats a timestamp;
     * pictures are listed, not included.
     */
    fun transcript(record: SessionRecord, studentLabel: String, tutorLabel: String, pictureLabel: String, formatTime: (Long) -> String): String =
        buildString {
            append(formatTime(record.startedAt)).append("\n\n")
            record.messages.forEach { m ->
                append(if (m.role == Role.STUDENT) studentLabel else tutorLabel)
                append(" (").append(formatTime(m.at)).append("):\n")
                if (m.images.isNotEmpty()) append("[").append(pictureLabel).append(" × ").append(m.images.size).append("]\n")
                if (m.text.isNotBlank()) append(m.text.trim()).append('\n')
                append('\n')
            }
        }.trimEnd() + "\n"
}
