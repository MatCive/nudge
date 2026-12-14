package app.nudge.tutor

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import app.nudge.tutor.overlay.OverlayPermission
import app.nudge.tutor.overlay.SessionState
import app.nudge.tutor.overlay.StudySession
import app.nudge.tutor.ui.HomeScreen
import app.nudge.tutor.ui.UpdateSection
import app.nudge.tutor.ui.theme.NudgeTheme
import app.nudge.tutor.update.Updater

class MainActivity : ComponentActivity() {

    /** Re-checked every time the user comes back, e.g. from the system settings page. */
    private var overlayAllowed by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        overlayAllowed = OverlayPermission.isGranted(this)
        setContent {
            val sessionState by StudySession.state.collectAsState()
            val updateState by Updater.state.collectAsState()
            // The study-session notification (with its Stop button) needs this on Android 13+.
            // The session starts whatever the answer: without it the notification is just not shown.
            val notificationPermission = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission(),
            ) { StudySession.start(this) }

            NudgeTheme {
                HomeScreen(
                    versionLabel = AppVersion.label(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                    overlayAllowed = overlayAllowed,
                    sessionState = sessionState,
                    onOpenOverlaySettings = { startActivity(OverlayPermission.settingsIntent(this)) },
                    onStart = {
                        if (needsNotificationPermission()) {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            StudySession.start(this)
                        }
                    },
                    onStop = { StudySession.stop(this) },
                    footer = {
                        if (Updater.enabled) {
                            UpdateSection(
                                state = updateState,
                                onCheck = { Updater.check() },
                                onInstall = { Updater.install(this) },
                                onAllowInstall = { Updater.openInstallPermissionSettings(this) },
                            )
                        }
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        overlayAllowed = OverlayPermission.isGranted(this)
        // Permission revoked while a session was running: end it cleanly.
        if (!overlayAllowed && StudySession.state.value != SessionState.STOPPED) {
            StudySession.stop(this)
        }
        Updater.onAppResumed(this)
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
}
