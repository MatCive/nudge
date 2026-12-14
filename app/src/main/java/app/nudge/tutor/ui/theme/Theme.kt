package app.nudge.tutor.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val NudgeBlue = Color(0xFF3D5AFE)
private val NudgeBlueLight = Color(0xFF8C9EFF)
private val NudgeAmber = Color(0xFFFFB300)

private val LightColors = lightColorScheme(
    primary = NudgeBlue,
    secondary = NudgeAmber,
)

private val DarkColors = darkColorScheme(
    primary = NudgeBlueLight,
    secondary = NudgeAmber,
)

/** App-wide theme. Fixed brand colours (no dynamic colour) so the app looks the same on every device. */
@Composable
fun NudgeTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content,
    )
}
