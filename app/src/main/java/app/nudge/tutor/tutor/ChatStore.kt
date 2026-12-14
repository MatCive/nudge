package app.nudge.tutor.tutor

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import app.nudge.tutor.history.HistoryStore
import app.nudge.tutor.history.OpenedSession
import app.nudge.tutor.profile.ProfileStore
import java.time.LocalDate
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The current conversation with the tutor. Kept in memory while the app runs and saved to the
 * encrypted history ([HistoryStore]) after each question and answer. Shared by the chat screen and the overlay service, so a rotation or
 * closing the chat does not lose it.
 */
object ChatStore {
    private const val THUMBNAIL_LONG_SIDE = 360

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var nextId = 1L
    private var job: Job? = null

    /** History id of the current conversation; null until its first question. */
    private var sessionId: String? = null
    private var sessionStart = 0L

    private val mutableMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = mutableMessages.asStateFlow()

    private val mutablePending = MutableStateFlow<List<ChatImage>>(emptyList())

    /** Images attached to the next question. */
    val pendingImages: StateFlow<List<ChatImage>> = mutablePending.asStateFlow()

    private val mutableBusy = MutableStateFlow(false)

    /** True while the tutor is answering. */
    val busy: StateFlow<Boolean> = mutableBusy.asStateFlow()

    private val mutableOpen = MutableStateFlow(false)

    /** True while the chat is on screen: the floating button stays out of the way. */
    val chatOpen: StateFlow<Boolean> = mutableOpen.asStateFlow()

    private val mutableSpend = MutableStateFlow<TutorOutcome.Done?>(null)

    /** Spend reported with the last answer. */
    val lastSpend: StateFlow<TutorOutcome.Done?> = mutableSpend.asStateFlow()

    fun setOpen(open: Boolean) {
        mutableOpen.value = open
    }

    /** Adds a prepared capture to the next question. */
    fun attach(jpeg: ByteArray, preview: Bitmap) {
        val image = ChatImage(nextId++, jpeg, thumbnail(preview))
        mutablePending.update { it + image }
    }

    fun removePending(id: Long) {
        mutablePending.update { list -> list.filterNot { it.id == id } }
    }

    val isEmpty: Boolean get() = mutableMessages.value.isEmpty() && mutablePending.value.isEmpty()

    /** Sends the student's question (text and/or attached images) and streams the answer. */
    fun send(context: Context, text: String) {
        if (mutableBusy.value) return
        val images = mutablePending.value
        if (text.isBlank() && images.isEmpty()) return
        val student = ChatMessage(nextId++, Role.STUDENT, text.trim(), images)
        mutablePending.value = emptyList()
        mutableMessages.update { it + student }
        if (sessionId == null) {
            sessionStart = student.at
            sessionId = HistoryStore.newSessionId(student.at)
        }
        persist(context)
        ask(context)
    }

    /** Asks again after an error, with the same question. */
    fun retry(context: Context) {
        if (mutableBusy.value) return
        mutableMessages.update { list -> list.filterNot { it.role == Role.TUTOR && it.state == MessageState.ERROR } }
        if (mutableMessages.value.lastOrNull()?.role == Role.STUDENT) ask(context)
    }

    /** Stops the answer being written; what arrived so far stays. */
    fun stop() {
        job?.cancel()
    }

    /** Starts a new conversation. Attached images are kept. */
    fun newConversation() {
        job?.cancel()
        mutableMessages.value = emptyList()
        sessionId = null
    }

    /** Ends everything, e.g. when the study session stops. */
    fun clear() {
        job?.cancel()
        mutableMessages.value = emptyList()
        mutablePending.value = emptyList()
        sessionId = null
    }

    /**
     * Brings back a saved conversation so the student can read it and go on asking. Its
     * pictures are sent again with the next question, as in the original conversation.
     */
    fun restore(session: OpenedSession) {
        job?.cancel()
        val record = session.record
        mutableMessages.value = record.messages.map { m ->
            ChatMessage(
                id = nextId++,
                role = m.role,
                text = m.text,
                images = m.images.mapNotNull { image -> session.image(image.file)?.let { ChatImage(nextId++, it, image.thumbnail) } },
                state = if (m.error != null) MessageState.ERROR else MessageState.DONE,
                error = m.error?.let { name -> TutorError.entries.find { it.name == name } },
                at = m.at,
            )
        }
        sessionId = record.id
        sessionStart = record.startedAt
    }

    /** Saves the conversation as it is now, if the parent left history on. */
    private fun persist(context: Context) {
        val id = sessionId ?: return
        val appContext = context.applicationContext
        if (!ProfileStore.load(appContext).historyEnabled) return
        HistoryStore.save(appContext, id, sessionStart, mutableMessages.value)
    }

    private fun ask(context: Context) {
        val appContext = context.applicationContext
        val connection = TutorConfig.load(appContext)
        val answerId = nextId++
        val blocked = when {
            connection == null -> TutorError.NOT_CONNECTED
            !ProfileStore.hasConsent(appContext) -> TutorError.NO_CONSENT
            !ProfileStore.canAsk(appContext) -> TutorError.DAILY_LIMIT
            else -> null
        }
        if (connection == null || blocked != null) {
            mutableMessages.update { it + ChatMessage(answerId, Role.TUTOR, "", state = MessageState.ERROR, error = blocked) }
            return
        }
        ProfileStore.countQuestion(appContext)
        val turns = ConversationRules.toTurns(mutableMessages.value)
        val profile = ProfileStore.load(appContext).toProxyJson(LocalDate.now().year)
        mutableMessages.update { it + ChatMessage(answerId, Role.TUTOR, "", state = MessageState.STREAMING) }
        mutableBusy.value = true
        job = scope.launch {
            val outcome = try {
                val body = TutorApi.requestBody(turns, Locale.getDefault().toLanguageTag(), profile)
                TutorApi.stream(connection, body) { piece ->
                    updateAnswer(answerId) { it.copy(text = it.text + piece) }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                null
            } finally {
                mutableBusy.value = false
            }
            when (outcome) {
                null -> updateAnswer(answerId) { it.copy(state = MessageState.DONE) }
                is TutorOutcome.Done -> {
                    mutableSpend.value = outcome
                    updateAnswer(answerId) {
                        when (outcome.stopReason) {
                            "refusal" -> it.copy(state = MessageState.ERROR, error = TutorError.REFUSED)
                            "max_tokens" -> it.copy(state = MessageState.DONE, error = TutorError.TRUNCATED)
                            else -> it.copy(state = MessageState.DONE)
                        }
                    }
                }
                is TutorOutcome.Failed -> updateAnswer(answerId) {
                    // Keep a partial answer readable, but mark it as failed.
                    it.copy(state = MessageState.ERROR, error = outcome.error)
                }
            }
            if (outcome is TutorOutcome.Failed && outcome.error == TutorError.UNAUTHORIZED) {
                // The device was disconnected on the admin page.
                TutorConfig.clear(appContext)
            }
        }
        job?.invokeOnCompletion {
            // Cancelled before the coroutine body ran its cleanup.
            if (mutableBusy.value) mutableBusy.value = false
            updateAnswer(answerId) { if (it.state == MessageState.STREAMING) it.copy(state = MessageState.DONE) else it }
            persist(appContext)
        }
    }

    private fun updateAnswer(id: Long, change: (ChatMessage) -> ChatMessage) {
        mutableMessages.update { list -> list.map { if (it.id == id) change(it) else it } }
    }

    private fun thumbnail(bitmap: Bitmap): String {
        val scale = THUMBNAIL_LONG_SIDE.toFloat() / max(bitmap.width, bitmap.height)
        val small = if (scale < 1f) {
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).roundToInt().coerceAtLeast(1), (bitmap.height * scale).roundToInt().coerceAtLeast(1), true)
        } else {
            bitmap
        }
        val bytes = ByteArrayOutputStream().use {
            small.compress(Bitmap.CompressFormat.JPEG, 75, it)
            it.toByteArray()
        }
        return "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
    }
}
