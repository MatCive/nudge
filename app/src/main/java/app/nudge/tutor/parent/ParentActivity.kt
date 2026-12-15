package app.nudge.tutor.parent

import android.content.Intent
import android.os.Bundle
import app.nudge.tutor.language.NudgeActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.nudge.tutor.history.HistoryActivity
import app.nudge.tutor.language.AppLanguage
import app.nudge.tutor.profile.ProfileStore
import app.nudge.tutor.tutor.ConnectActivity
import app.nudge.tutor.tutor.TutorConfig
import app.nudge.tutor.ui.ParentScreen
import app.nudge.tutor.ui.PinGate
import app.nudge.tutor.ui.theme.NudgeTheme

/** Parent area behind the PIN: student profile, support options, limits, consent, tutor connection. */
class ParentActivity : NudgeActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ProfileStore.load(this)
        TutorConfig.load(this)
        setContent {
            val profile by ProfileStore.profile.collectAsState()
            val consent by ProfileStore.consent.collectAsState()
            val connection by TutorConfig.connection.collectAsState()
            NudgeTheme {
                PinGate(onCancel = { finish() }) {
                    ParentScreen(
                        profile = profile,
                        consent = consent,
                        connection = connection,
                        onProfileChange = { ProfileStore.save(this, it) },
                        onConsentChange = { ProfileStore.setConsent(this, it) },
                        onConnection = { startActivity(Intent(this, ConnectActivity::class.java)) },
                        onChangePin = { pin -> ParentPin.set(this, pin) },
                        onOpenHistory = { HistoryActivity.open(this, parent = true) },
                        appLanguage = AppLanguage.current(this),
                        onAppLanguage = { AppLanguage.set(this, it) },
                        onClose = { finish() },
                    )
                }
            }
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        // Stay unlocked while the parent is using the area.
        if (ParentPin.isUnlocked) ParentPin.unlock()
    }
}
