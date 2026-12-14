package app.nudge.tutor.tutor

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.nudge.tutor.parent.ParentActivity
import app.nudge.tutor.profile.ProfileStore
import app.nudge.tutor.R
import app.nudge.tutor.ui.ChatScreen
import app.nudge.tutor.ui.VoiceUi
import app.nudge.tutor.voice.ConversationState
import app.nudge.tutor.voice.Dictation
import app.nudge.tutor.voice.DictationState
import app.nudge.tutor.voice.Speaker
import app.nudge.tutor.voice.VoiceController
import app.nudge.tutor.ui.theme.NudgeTheme

/**
 * The conversation with the tutor. Opens over the app the student is studying in (own task);
 * closing it brings them back there, with the floating button ready for the next exercise.
 */
class ChatActivity : ComponentActivity() {

    /** What to do once the microphone permission is granted. */
    private var afterPermission: (() -> Unit)? = null

    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val action = afterPermission
        afterPermission = null
        if (granted) {
            action?.invoke()
        } else {
            Toast.makeText(this, R.string.voice_permission_denied, Toast.LENGTH_LONG).show()
        }
    }

    private fun withMicrophone(action: () -> Unit) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            action()
        } else {
            afterPermission = action
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        TutorConfig.load(this)
        ProfileStore.load(this)
        VoiceController.attach(this)
        val voiceAvailable = Dictation.isAvailable(this)
        setContent {
            val messages by ChatStore.messages.collectAsState()
            val pending by ChatStore.pendingImages.collectAsState()
            val busy by ChatStore.busy.collectAsState()
            val connection by TutorConfig.connection.collectAsState()
            val profile by ProfileStore.profile.collectAsState()
            val consent by ProfileStore.consent.collectAsState()
            val dictation by Dictation.state.collectAsState()
            val conversation by VoiceController.conversation.collectAsState()
            val speakingId by Speaker.speakingId.collectAsState()
            val voice = VoiceUi(
                available = voiceAvailable,
                dictation = dictation,
                conversation = conversation,
                speakingId = speakingId,
                onMic = { result ->
                    if (dictation is DictationState.Listening) {
                        Dictation.finish()
                    } else {
                        withMicrophone {
                            Speaker.stop()
                            Dictation.start(this, profile.language, result)
                        }
                    }
                },
                onRead = VoiceController::toggleRead,
                onConversationToggle = {
                    if (conversation == ConversationState.OFF) {
                        withMicrophone { VoiceController.startConversation() }
                    } else {
                        VoiceController.stopConversation()
                    }
                },
                onConversationResume = { withMicrophone { VoiceController.resume() } },
            )
            NudgeTheme {
                ChatScreen(
                    messages = messages,
                    pendingImages = pending,
                    busy = busy,
                    connected = connection != null,
                    setupDone = consent,
                    largerText = profile.largerText,
                    voice = voice,
                    onSend = { text -> ChatStore.send(this, text) },
                    onStop = ChatStore::stop,
                    onRetry = { ChatStore.retry(this) },
                    onRemoveImage = ChatStore::removePending,
                    onNewConversation = ChatStore::newConversation,
                    onConnect = { startActivity(Intent(this, ParentActivity::class.java)) },
                    onClose = { finish() },
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ChatStore.setOpen(true)
    }

    override fun onStop() {
        // Leaving the chat (closing it or switching app) stops the microphone and the voice.
        VoiceController.stopConversation()
        Dictation.stop()
        Dictation.reset()
        ChatStore.setOpen(false)
        super.onStop()
    }

    companion object {
        fun open(context: Context) {
            context.startActivity(
                Intent(context, ChatActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
