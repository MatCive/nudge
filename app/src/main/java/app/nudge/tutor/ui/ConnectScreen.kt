package app.nudge.tutor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.nudge.tutor.R
import app.nudge.tutor.tutor.TutorConnection

data class ConnectUiState(
    val server: String = "",
    val code: String = "",
    val fromLink: Boolean = false,
    val working: Boolean = false,
    val error: Error? = null,
) {
    enum class Error { BAD_SERVER, BAD_CODE, NETWORK, OTHER }
}

/** "Connect to the tutor": server address and one-time code from the admin page. */
@Composable
fun ConnectScreen(
    state: ConnectUiState,
    connection: TutorConnection?,
    onServerChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onClose: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
                Text(
                    stringResource(R.string.connect_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(16.dp))
                if (connection != null) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(stringResource(R.string.connect_connected, connection.deviceName), style = MaterialTheme.typography.titleMedium)
                            Text(connection.serverUrl, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Button(onClick = onClose) { Text(stringResource(R.string.preview_done)) }
                                OutlinedButton(onClick = onDisconnect) { Text(stringResource(R.string.connect_disconnect)) }
                            }
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                    Text(stringResource(R.string.connect_again_hint), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                } else {
                    Text(stringResource(R.string.connect_body), style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(16.dp))
                }
                if (state.fromLink) {
                    Text(stringResource(R.string.connect_from_link), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = state.server,
                    onValueChange = onServerChange,
                    label = { Text(stringResource(R.string.connect_server)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    isError = state.error == ConnectUiState.Error.BAD_SERVER,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = state.code,
                    onValueChange = onCodeChange,
                    label = { Text(stringResource(R.string.connect_code)) },
                    placeholder = { Text("ABCD-EFGH") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, keyboardType = KeyboardType.Ascii),
                    isError = state.error == ConnectUiState.Error.BAD_CODE,
                    modifier = Modifier.fillMaxWidth(),
                )
                state.error?.let { error ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(
                            when (error) {
                                ConnectUiState.Error.BAD_SERVER -> R.string.connect_error_server
                                ConnectUiState.Error.BAD_CODE -> R.string.connect_error_code
                                ConnectUiState.Error.NETWORK -> R.string.connect_error_network
                                ConnectUiState.Error.OTHER -> R.string.chat_error_generic
                            },
                        ),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onConnect, enabled = !state.working, modifier = Modifier.heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.connect_button))
                    }
                    if (state.working) CircularProgressIndicator()
                    if (connection == null) TextButton(onClick = onClose) { Text(stringResource(R.string.panel_cancel)) }
                }
            }
        }
    }
}
