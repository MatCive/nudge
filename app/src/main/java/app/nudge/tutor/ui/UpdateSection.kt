package app.nudge.tutor.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import app.nudge.tutor.ui.theme.NudgeTheme
import app.nudge.tutor.update.Release
import app.nudge.tutor.update.UpdateState

/**
 * Update status under the version number: a "Check for updates" link, or a card when a newer
 * build is available, with download progress and the steps Android needs.
 */
@Composable
fun UpdateSection(
    state: UpdateState,
    onCheck: () -> Unit,
    onInstall: () -> Unit,
    onAllowInstall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        when (state) {
            is UpdateState.Available -> ReleaseCard(state.release) {
                Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.update_install))
                }
            }

            is UpdateState.Downloading -> ReleaseCard(state.release) {
                Text(stringResource(R.string.update_downloading, state.percent))
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { state.percent / 100f }, modifier = Modifier.fillMaxWidth())
            }

            is UpdateState.NeedsPermission -> ReleaseCard(state.release) {
                Text(stringResource(R.string.update_permission_body))
                Spacer(Modifier.height(12.dp))
                Button(onClick = onAllowInstall, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.update_permission_button))
                }
            }

            is UpdateState.Installing -> ReleaseCard(state.release) {
                Text(stringResource(R.string.update_installing))
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onInstall, modifier = Modifier.align(Alignment.End)) {
                    Text(stringResource(R.string.update_install_again))
                }
            }

            is UpdateState.Failed -> {
                val release = state.release
                if (release != null) {
                    ReleaseCard(release) {
                        ErrorText(state.reason)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.update_retry))
                        }
                    }
                } else {
                    ErrorText(state.reason)
                    CheckLink(onCheck)
                }
            }

            UpdateState.Checking -> StatusText(stringResource(R.string.update_checking))

            UpdateState.UpToDate -> {
                StatusText(stringResource(R.string.update_up_to_date))
                CheckLink(onCheck)
            }

            UpdateState.Idle -> CheckLink(onCheck)
        }
    }
}

@Composable
private fun ReleaseCard(release: Release, actions: @Composable () -> Unit) {
    Card(modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = stringResource(R.string.update_available_title, release.label),
                style = MaterialTheme.typography.titleMedium,
            )
            if (release.notes.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(text = release.notes, style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(16.dp))
            actions()
        }
    }
}

@Composable
private fun StatusText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ErrorText(reason: String) {
    Text(
        text = stringResource(R.string.update_failed, reason),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun CheckLink(onCheck: () -> Unit) {
    TextButton(onClick = onCheck) {
        Text(stringResource(R.string.update_check))
    }
}

private val previewRelease = Release(
    versionCode = 12,
    versionName = "0.0.1",
    apkUrl = "https://example.com/nudge-12.apk",
    sha256 = "0".repeat(64),
    size = 1,
    minSdk = 29,
    notes = "Floating button fixes.",
)

@Preview(showBackground = true, widthDp = 600)
@Composable
private fun UpdateAvailablePreview() {
    NudgeTheme { UpdateSection(UpdateState.Available(previewRelease), {}, {}, {}) }
}

@Preview(showBackground = true, widthDp = 600)
@Composable
private fun UpdateDownloadingPreview() {
    NudgeTheme { UpdateSection(UpdateState.Downloading(previewRelease, 40), {}, {}, {}) }
}
