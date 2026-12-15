package app.nudge.tutor.history

import android.content.Context
import android.util.Log
import app.nudge.tutor.tutor.ChatMessage
import app.nudge.tutor.tutor.MessageState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** A saved conversation opened again: its record and a way to read its pictures. */
class OpenedSession(val record: SessionRecord, private val readImage: (String) -> ByteArray?) {
    fun image(file: String): ByteArray? = readImage(file)
}

/**
 * Conversation history on the tablet, encrypted with a Keystore key ([HistoryKey]):
 * `files/history/<session>/session.bin` (text and thumbnails) and `img-….bin` (pictures as sent),
 * plus `index.bin` (the list). Nothing leaves the tablet. All disk work runs on one background
 * thread, in order.
 */
object HistoryStore {
    private const val TAG = "NudgeHistory"
    private val io = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + io)

    private var aes: AesGcm? = null
    private var root: File? = null
    private val index = LinkedHashMap<String, SessionSummary>()
    private var indexLoaded = false

    private val mutableSummaries = MutableStateFlow<List<SessionSummary>>(emptyList())

    /** Saved conversations, newest first. */
    val summaries: StateFlow<List<SessionSummary>> = mutableSummaries.asStateFlow()

    fun newSessionId(now: Long = System.currentTimeMillis()): String {
        val day = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date(now))
        return day.lowercase() + "-" + UUID.randomUUID().toString().take(8)
    }

    /** Loads the list and deletes conversations older than [retentionDays] (0 = keep). */
    fun load(context: Context, retentionDays: Int) {
        val app = context.applicationContext
        scope.launch {
            runCatching {
                ensureIndex(app)
                val expired = HistoryCodec.expired(index.values.toList(), System.currentTimeMillis(), retentionDays)
                expired.forEach { deleteFiles(it) }
                if (expired.isNotEmpty()) writeIndex()
            }.onFailure { Log.w(TAG, "History could not be loaded", it) }
        }
    }

    /**
     * Saves the conversation [id] as it is now. Answers still being written are left out; they
     * are saved when finished. Pictures already on disk are not written again.
     */
    fun save(context: Context, id: String, startedAt: Long, messages: List<ChatMessage>) {
        val app = context.applicationContext
        val snapshot = messages.filter { it.state != MessageState.STREAMING }
        if (snapshot.isEmpty() || !HistoryCodec.isValidId(id)) return
        scope.launch {
            runCatching {
                ensureIndex(app)
                val dir = File(root, id).apply { mkdirs() }
                val stored = snapshot.map { m ->
                    val images = m.images.map { image ->
                        val name = HistoryCodec.imageFileName(image.jpeg)
                        val file = File(dir, name)
                        if (!file.exists()) writeAtomically(file, cipher().encrypt(image.jpeg))
                        StoredImage(name, image.thumbnailDataUrl)
                    }
                    StoredMessage(m.role, m.text, m.at, images, m.error?.name)
                }
                val record = SessionRecord(id, startedAt, stored.maxOf { it.at }, stored)
                writeAtomically(File(dir, SESSION_FILE), cipher().encrypt(HistoryCodec.toJson(record).toString().toByteArray()))
                index[id] = HistoryCodec.summary(record)
                writeIndex()
            }.onFailure { Log.w(TAG, "Conversation not saved", it) }
        }
    }

    /** Opens a saved conversation, or null if it can't be read. */
    suspend fun open(context: Context, id: String): OpenedSession? = withContext(io) {
        runCatching {
            ensureIndex(context.applicationContext)
            val record = readRecord(id) ?: return@runCatching null
            val dir = File(root, id)
            OpenedSession(record) { name ->
                runCatching { cipher().decrypt(File(dir, name).readBytes()) }.getOrNull()
            }
        }.getOrNull()
    }

    /** Conversations containing every word of [query] (case and accents ignored). */
    suspend fun search(context: Context, query: String): List<SessionSummary> = withContext(io) {
        runCatching {
            ensureIndex(context.applicationContext)
            if (query.isBlank()) return@runCatching HistoryCodec.sorted(index.values)
            HistoryCodec.sorted(index.values.filter { summary -> readRecord(summary.id)?.let { HistoryCodec.matches(it, query) } == true })
        }.getOrDefault(emptyList())
    }

    fun delete(context: Context, id: String) {
        val app = context.applicationContext
        scope.launch {
            runCatching {
                ensureIndex(app)
                deleteFiles(id)
                writeIndex()
            }
        }
    }

    fun deleteAll(context: Context) {
        val app = context.applicationContext
        scope.launch {
            runCatching {
                ensureIndex(app)
                index.keys.toList().forEach { deleteFiles(it) }
                root?.listFiles()?.forEach { it.deleteRecursively() }
                index.clear()
                writeIndex()
            }
        }
    }

    // --- on the io thread only ---

    private fun cipher(): AesGcm = aes ?: AesGcm(HistoryKey.get()).also { aes = it }

    private fun ensureIndex(context: Context) {
        if (indexLoaded) return
        val dir = File(context.filesDir, "history").apply { mkdirs() }
        root = dir
        val file = File(dir, INDEX_FILE)
        val loaded = runCatching {
            if (file.exists()) HistoryCodec.summariesFromJson(JSONArray(String(cipher().decrypt(file.readBytes())))) else null
        }.getOrNull()
        index.clear()
        if (loaded != null) {
            loaded.forEach { index[it.id] = it }
        } else {
            // No index or a damaged one: rebuild it from the conversations.
            dir.listFiles()?.filter { it.isDirectory }?.forEach { folder ->
                readRecord(folder.name)?.let { index[it.id] = HistoryCodec.summary(it) }
            }
        }
        indexLoaded = true
        publish()
    }

    private fun readRecord(id: String): SessionRecord? {
        if (!HistoryCodec.isValidId(id)) return null
        val file = File(File(root, id), SESSION_FILE)
        if (!file.exists()) return null
        return runCatching { HistoryCodec.fromJson(JSONObject(String(cipher().decrypt(file.readBytes())))) }.getOrNull()
    }

    private fun deleteFiles(id: String) {
        if (HistoryCodec.isValidId(id)) File(root, id).deleteRecursively()
        index.remove(id)
    }

    private fun writeIndex() {
        val dir = root ?: return
        writeAtomically(File(dir, INDEX_FILE), cipher().encrypt(HistoryCodec.summariesToJson(index.values.toList()).toString().toByteArray()))
        publish()
    }

    private fun publish() {
        mutableSummaries.value = HistoryCodec.sorted(index.values)
    }

    private fun writeAtomically(file: File, bytes: ByteArray) {
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeBytes(bytes)
        if (!temp.renameTo(file)) {
            file.delete()
            temp.renameTo(file)
        }
    }

    private const val SESSION_FILE = "session.bin"
    private const val INDEX_FILE = "index.bin"
}
