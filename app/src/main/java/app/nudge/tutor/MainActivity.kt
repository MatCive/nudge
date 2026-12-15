package app.nudge.tutor

import android.Manifest
import android.content.Intent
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
import app.nudge.tutor.tutor.ChatActivity
import app.nudge.tutor.parent.ParentActivity
import app.nudge.tutor.tutor.ProxyStatus
import app.nudge.tutor.tutor.TutorApi
import app.nudge.tutor.tutor.TutorConfig
import app.nudge.tutor.tutor.TutorError
import app.nudge.tutor.tutor.TutorException
import app.nudge.tutor.ui.TutorCard
import app.nudge.tutor.update.Updater
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    /** Re-checked every time the user comes back, e.g. from the system settings page. */
    private var overlayAllowed by mutableStateOf(false)

    /** Device name and this month's spend, read from the proxy on every resume. */
    private var tutorStatus by mutableStateOf<ProxyStatus?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        overlayAllowed = OverlayPermission.isGranted(this)
        TutorConfig.load(this)
        setContent {
            val sessionState by StudySession.state.collectAsState()
            val updateState by Updater.state.collectAsState()
            val tutorConnection by TutorConfig.connection.collectAsState()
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
                    tutorSection = {
                        TutorCard(
                            connection = tutorConnection,
                            status = tutorStatus,
                            onOpenChat = { ChatActivity.open(this) },
                            onConnect = { startActivity(Intent(this, ParentActivity::class.java)) },
                        )
                    },
                    onParentArea = { startActivity(Intent(this, ParentActivity::class.java)) },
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
        refreshTutorStatus()
    }

    private fun refreshTutorStatus() {
        val connection = TutorConfig.load(this) ?: run {
            tutorStatus = null
            return
        }
        lifecycleScope.launch {
            TutorApi.status(connection)
                .onSuccess { tutorStatus = it }
                .onFailure { e ->
                    tutorStatus = null
                    // Disconnected on the admin page: forget the token.
                    if (e is TutorException && e.error == TutorError.UNAUTHORIZED) TutorConfig.clear(this@MainActivity)
                }
        }
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
}
