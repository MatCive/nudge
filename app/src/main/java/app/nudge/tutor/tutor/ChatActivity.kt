package app.nudge.tutor.tutor

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.nudge.tutor.parent.ParentActivity
import app.nudge.tutor.profile.ProfileStore
import app.nudge.tutor.ui.ChatScreen
import app.nudge.tutor.ui.theme.NudgeTheme

/**
 * The conversation with the tutor. Opens over the app the student is studying in (own task);
 * closing it brings them back there, with the floating button ready for the next exercise.
 */
class ChatActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        TutorConfig.load(this)
        ProfileStore.load(this)
        setContent {
            val messages by ChatStore.messages.collectAsState()
            val pending by ChatStore.pendingImages.collectAsState()
            val busy by ChatStore.busy.collectAsState()
            val connection by TutorConfig.connection.collectAsState()
            val profile by ProfileStore.profile.collectAsState()
            val consent by ProfileStore.consent.collectAsState()
            NudgeTheme {
                ChatScreen(
                    messages = messages,
                    pendingImages = pending,
                    busy = busy,
                    connected = connection != null,
                    setupDone = consent,
                    largerText = profile.largerText,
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
