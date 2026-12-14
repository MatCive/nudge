package app.nudge.tutor.voice

import android.content.Context
import app.nudge.tutor.profile.ProfileStore
import app.nudge.tutor.tutor.ChatStore
import app.nudge.tutor.tutor.MessageState
import app.nudge.tutor.tutor.Role
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

enum class ConversationState { OFF, LISTENING, THINKING, SPEAKING, PAUSED }

/**
 * Voice features of the chat:
 * - reading an answer aloud on request, or automatically when the parent turned that on;
 * - hands-free conversation: listen → send → read the answer → listen again, until stopped or
 *   the student stays silent.
 */
object VoiceController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var watcher: Job? = null
    private lateinit var appContext: Context

    private val mutableState = MutableStateFlow(ConversationState.OFF)
    val conversation: StateFlow<ConversationState> = mutableState.asStateFlow()

    /** Starts watching the chat for finished answers. Safe to call repeatedly. */
    fun attach(context: Context) {
        appContext = context.applicationContext
        if (watcher != null) return
        watcher = scope.launch {
            launch {
                // Each time an answer finishes (busy goes from true to false).
                ChatStore.busy.drop(1).filter { !it }.collect { onAnswerFinished() }
            }
            // Silence, noise or an error while listening: pause until the student taps.
            Dictation.state.collect { state ->
                val stopped = state is DictationState.NoSpeech || state is DictationState.Failed || state is DictationState.Unavailable
                if (stopped && mutableState.value == ConversationState.LISTENING) mutableState.value = ConversationState.PAUSED
            }
        }
    }

    private fun language(): String = ProfileStore.load(appContext).language

    private fun rate(): Float = ProfileStore.load(appContext).speechRate

    /** Reads one message aloud (the speaker button), or stops it if it is being read. */
    fun toggleRead(messageId: Long) {
        if (Speaker.speakingId.value == messageId) {
            Speaker.stop()
            return
        }
        val message = ChatStore.messages.value.find { it.id == messageId } ?: return
        Speaker.speak(appContext, message.id, message.text, language(), rate())
    }

    private fun onAnswerFinished() {
        val last = ChatStore.messages.value.lastOrNull() ?: return
        val usable = last.role == Role.TUTOR && last.state == MessageState.DONE && last.text.isNotBlank()
        when {
            mutableState.value == ConversationState.THINKING -> {
                if (!usable) {
                    mutableState.value = ConversationState.PAUSED
                    return
                }
                mutableState.value = ConversationState.SPEAKING
                Speaker.speak(appContext, last.id, last.text, language(), rate()) {
                    if (mutableState.value == ConversationState.SPEAKING) listen()
                }
            }
            mutableState.value == ConversationState.OFF && usable && ProfileStore.load(appContext).autoReadAloud ->
                Speaker.speak(appContext, last.id, last.text, language(), rate())
        }
    }

    /** Turns hands-free conversation on and starts listening. */
    fun startConversation() {
        Speaker.stop()
        listen()
    }

    /** Listening again after a pause ("tap to talk"). */
    fun resume() = listen()

    fun stopConversation() {
        mutableState.value = ConversationState.OFF
        Dictation.stop()
        Speaker.stop()
    }

    private fun listen() {
        mutableState.value = ConversationState.LISTENING
        Dictation.start(appContext, language()) { text ->
            if (mutableState.value != ConversationState.LISTENING) return@start
            mutableState.value = ConversationState.THINKING
            ChatStore.send(appContext, text)
            // The question could not be sent (e.g. not connected): nothing to wait for.
            if (!ChatStore.busy.value) onAnswerFinished()
        }
    }
}
