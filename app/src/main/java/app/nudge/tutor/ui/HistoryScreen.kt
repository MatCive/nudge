package app.nudge.tutor.ui

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nudge.tutor.R
import app.nudge.tutor.history.SessionSummary
import app.nudge.tutor.tutor.ChatMessage

/** List of saved conversations. In [parentMode] there is a search field and "delete all". */
@Composable
fun HistoryListScreen(
    sessions: List<SessionSummary>,
    parentMode: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onOpen: (SessionSummary) -> Unit,
    onDeleteAll: () -> Unit,
    onClose: () -> Unit,
) {
    var confirmDeleteAll by remember { mutableStateOf(false) }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(if (parentMode) R.string.history_parent_title else R.string.history_title),
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onClose) { Text(stringResource(R.string.chat_close)) }
                }
                Text(
                    stringResource(if (parentMode) R.string.history_parent_hint else R.string.history_hint),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (parentMode) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQuery,
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.history_search)) },
                    )
                }
                if (sessions.isEmpty()) {
                    Text(
                        stringResource(if (query.isBlank()) R.string.history_empty else R.string.history_no_results),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(top = 24.dp),
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth().padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(sessions, key = { it.id }) { session -> SessionCard(session) { onOpen(session) } }
            }
            if (parentMode && sessions.isNotEmpty() && query.isBlank()) {
                OutlinedButton(onClick = { confirmDeleteAll = true }, modifier = Modifier.padding(top = 8.dp)) {
                    Text(stringResource(R.string.history_delete_all))
                }
            }
        }
    }
    if (confirmDeleteAll) {
        AlertDialog(
            onDismissRequest = { confirmDeleteAll = false },
            title = { Text(stringResource(R.string.history_delete_all_title)) },
            text = { Text(stringResource(R.string.history_delete_all_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteAll = false
                    onDeleteAll()
                }) { Text(stringResource(R.string.history_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteAll = false }) { Text(stringResource(R.string.panel_cancel)) } },
        )
    }
}

@Composable
private fun SessionCard(session: SessionSummary, onClick: () -> Unit) {
    val context = LocalContext.current
    val date = DateUtils.formatDateTime(
        context,
        session.startedAt,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY,
    )
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                session.title.ifBlank { stringResource(R.string.history_picture_question) },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                date + " · " + stringResource(R.string.history_counts, session.questions, session.images),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** A saved conversation, read-only, for the parent. */
@Composable
fun HistoryViewerScreen(
    title: String,
    messages: List<ChatMessage>,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by remember { mutableStateOf(false) }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onBack) { Text(stringResource(R.string.history_back)) }
                Text(
                    title.ifBlank { stringResource(R.string.history_picture_question) },
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    maxLines = 1,
                )
                TextButton(onClick = onExport) { Text(stringResource(R.string.history_export)) }
                TextButton(onClick = { confirmDelete = true }) { Text(stringResource(R.string.history_delete)) }
            }
            ConversationView(
                messages = messages,
                largerText = false,
                speakingId = null,
                onRead = {},
                modifier = Modifier.weight(1f).fillMaxWidth(),
            )
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.history_delete_title)) },
            text = { Text(stringResource(R.string.history_delete_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text(stringResource(R.string.history_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.panel_cancel)) } },
        )
    }
}
