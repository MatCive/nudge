package app.nudge.tutor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.nudge.tutor.ui.WelcomeScreen
import app.nudge.tutor.ui.theme.NudgeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            NudgeTheme {
                WelcomeScreen(
                    versionLabel = AppVersion.label(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                )
            }
        }
    }
}
