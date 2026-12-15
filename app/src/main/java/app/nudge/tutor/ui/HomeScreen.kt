package app.nudge.tutor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.nudge.tutor.R
import app.nudge.tutor.overlay.SessionState
import app.nudge.tutor.ui.theme.NudgeTheme

/**
 * Main screen: asks for the overlay permission if missing, otherwise starts and stops the
 * study session (the floating button).
 */
@Composable
fun HomeScreen(
    versionLabel: String,
    overlayAllowed: Boolean,
    sessionState: SessionState,
    onOpenOverlaySettings: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
    tutorSection: @Composable () -> Unit = {},
    onParentArea: () -> Unit = {},
    footer: @Composable () -> Unit = {},
) {
    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.welcome_title),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.welcome_subtitle),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 480.dp),
            )
            Spacer(Modifier.height(40.dp))
            if (overlayAllowed) {
                SessionControls(sessionState, onStart, onStop)
                Spacer(Modifier.height(32.dp))
                tutorSection()
            } else {
                PermissionCard(onOpenOverlaySettings)
            }
            Spacer(Modifier.height(32.dp))
            TextButton(onClick = onParentArea) { Text(stringResource(R.string.parent_open)) }
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.version_label, versionLabel),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            footer()
        }
    }
}

@Composable
private fun PermissionCard(onOpenOverlaySettings: () -> Unit) {
    Card(modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
        Column(modifier = Modifier.padding(24.dp)) {
            Text(
                text = stringResource(R.string.permission_title),
                style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.height(12.dp))
            Text(text = stringResource(R.string.permission_body), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(12.dp))
            Text(text = stringResource(R.string.permission_steps), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(20.dp))
            Button(onClick = onOpenOverlaySettings, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.permission_button))
            }
        }
    }
}

@Composable
private fun SessionControls(sessionState: SessionState, onStart: () -> Unit, onStop: () -> Unit) {
    val bigButton = Modifier.widthIn(min = 280.dp).heightIn(min = 64.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        when (sessionState) {
            SessionState.STOPPED -> Button(onClick = onStart, modifier = bigButton) {
                Text(stringResource(R.string.session_start), style = MaterialTheme.typography.titleMedium)
            }

            SessionState.VISIBLE -> OutlinedButton(onClick = onStop, modifier = bigButton) {
                Text(stringResource(R.string.session_stop), style = MaterialTheme.typography.titleMedium)
            }

            SessionState.HIDDEN -> {
                Button(onClick = onStart, modifier = bigButton) {
                    Text(stringResource(R.string.session_show), style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onStop, modifier = bigButton) {
                    Text(stringResource(R.string.session_stop), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(
                when (sessionState) {
                    SessionState.STOPPED -> R.string.session_hint_stopped
                    SessionState.VISIBLE -> R.string.session_hint_visible
                    SessionState.HIDDEN -> R.string.session_hint_hidden
                },
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp),
        )
    }
}

@Preview(showBackground = true, widthDp = 800, heightDp = 1280)
@Composable
private fun HomeScreenPermissionPreview() {
    NudgeTheme {
        HomeScreen("0.0.1 (1)", overlayAllowed = false, SessionState.STOPPED, {}, {}, {})
    }
}

@Preview(showBackground = true, widthDp = 800, heightDp = 1280)
@Composable
private fun HomeScreenSessionPreview() {
    NudgeTheme {
        HomeScreen("0.0.1 (1)", overlayAllowed = true, SessionState.VISIBLE, {}, {}, {})
    }
}
