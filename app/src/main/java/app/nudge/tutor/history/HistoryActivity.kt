package app.nudge.tutor.history

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.nudge.tutor.R
import app.nudge.tutor.parent.ParentPin
import app.nudge.tutor.profile.ProfileStore
import app.nudge.tutor.tutor.ChatActivity
import app.nudge.tutor.tutor.ChatImage
import app.nudge.tutor.tutor.ChatMessage
import app.nudge.tutor.tutor.ChatStore
import app.nudge.tutor.tutor.MessageState
import app.nudge.tutor.tutor.TutorError
import app.nudge.tutor.ui.HistoryListScreen
import app.nudge.tutor.ui.HistoryViewerScreen
import app.nudge.tutor.ui.PinGate
import app.nudge.tutor.ui.theme.NudgeTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Saved conversations. The student opens one to read it again and keep asking; the parent
 * (behind the PIN) can search, read, export and delete them.
 */
class HistoryActivity : ComponentActivity() {
    private var query by mutableStateOf("")
    private var results by mutableStateOf<List<SessionSummary>?>(null)
    private var viewing by mutableStateOf<Viewing?>(null)

    private class Viewing(val summary: SessionSummary, val session: OpenedSession, val messages: List<ChatMessage>)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val parentMode = intent.getBooleanExtra(EXTRA_PARENT, false)
        HistoryStore.load(this, ProfileStore.load(this).historyDays)
        setContent {
            val all by HistoryStore.summaries.collectAsState()
            NudgeTheme {
                if (parentMode) {
                    PinGate(onCancel = { finish() }) { ParentContent(all) }
                } else {
                    HistoryListScreen(
                        sessions = all,
                        parentMode = false,
                        query = "",
                        onQuery = {},
                        onOpen = ::continueConversation,
                        onDeleteAll = {},
                        onClose = { finish() },
                    )
                }
            }
        }
    }

    @Composable
    private fun ParentContent(all: List<SessionSummary>) {
        // Searching opens every conversation: wait until the parent stops typing.
        LaunchedEffect(query, all) {
            if (query.isBlank()) {
                results = null
                return@LaunchedEffect
            }
            delay(300)
            results = HistoryStore.search(this@HistoryActivity, query)
        }
        val current = viewing
        if (current != null) {
            BackHandler { viewing = null }
            HistoryViewerScreen(
                title = current.summary.title,
                messages = current.messages,
                onBack = { viewing = null },
                onExport = { export(current) },
                onDelete = {
                    HistoryStore.delete(this, current.summary.id)
                    viewing = null
                },
            )
        } else {
            HistoryListScreen(
                sessions = results ?: all,
                parentMode = true,
                query = query,
                onQuery = { query = it },
                onOpen = ::view,
                onDeleteAll = { HistoryStore.deleteAll(this) },
                onClose = { finish() },
            )
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        if (ParentPin.isUnlocked) ParentPin.unlock()
    }

    /** Student: the conversation goes back into the chat, ready for the next question. */
    private fun continueConversation(summary: SessionSummary) {
        lifecycleScope.launch {
            val session = HistoryStore.open(this@HistoryActivity, summary.id)
            if (session == null) {
                Toast.makeText(this@HistoryActivity, R.string.history_open_failed, Toast.LENGTH_LONG).show()
                return@launch
            }
            ChatStore.restore(session)
            ChatActivity.open(this@HistoryActivity)
            finish()
        }
    }

    /** Parent: read-only view. */
    private fun view(summary: SessionSummary) {
        lifecycleScope.launch {
            val session = HistoryStore.open(this@HistoryActivity, summary.id)
            if (session == null) {
                Toast.makeText(this@HistoryActivity, R.string.history_open_failed, Toast.LENGTH_LONG).show()
                return@launch
            }
            var id = 1L
            val messages = session.record.messages.map { m ->
                ChatMessage(
                    id = id++,
                    role = m.role,
                    text = m.text,
                    // Only the thumbnails are needed to look at it.
                    images = m.images.map { ChatImage(id++, ByteArray(0), it.thumbnail) },
                    state = if (m.error != null) MessageState.ERROR else MessageState.DONE,
                    error = m.error?.let { name -> TutorError.entries.find { it.name == name } },
                    at = m.at,
                )
            }
            viewing = Viewing(summary, session, messages)
        }
    }

    /** Shares the conversation as text (pictures are not included). */
    private fun export(viewing: Viewing) {
        val text = HistoryCodec.transcript(
            viewing.session.record,
            getString(R.string.history_student),
            getString(R.string.history_tutor),
            getString(R.string.history_picture),
        ) { time ->
            DateUtils.formatDateTime(this, time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR)
        }
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.history_export_subject))
            .putExtra(Intent.EXTRA_TEXT, text)
        startActivity(Intent.createChooser(send, getString(R.string.history_export)))
    }

    companion object {
        private const val EXTRA_PARENT = "parent"

        fun open(context: Context, parent: Boolean) {
            context.startActivity(Intent(context, HistoryActivity::class.java).putExtra(EXTRA_PARENT, parent))
        }
    }
}
