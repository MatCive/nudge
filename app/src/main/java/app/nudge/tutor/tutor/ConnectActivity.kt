package app.nudge.tutor.tutor

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.nudge.tutor.BuildConfig
import app.nudge.tutor.ui.ConnectScreen
import app.nudge.tutor.ui.ConnectUiState
import app.nudge.tutor.ui.PinGate
import app.nudge.tutor.ui.theme.NudgeTheme
import kotlinx.coroutines.launch

/**
 * Connects this device to the tutor proxy with a one-time code from the admin page.
 * Opened from the main screen, or by the admin page's link (nudge://pair?server=…&code=…):
 * the link only fills in the fields, the person still has to confirm. Behind the parent PIN.
 */
class ConnectActivity : ComponentActivity() {

    private var ui by mutableStateOf(ConnectUiState())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val saved = TutorConfig.load(this)
        ui = ConnectUiState(server = saved?.serverUrl ?: BuildConfig.PROXY_URL)
        readLink(intent)
        setContent {
            val connection by TutorConfig.connection.collectAsState()
            NudgeTheme {
                PinGate(onCancel = { finish() }) {
                ConnectScreen(
                    state = ui,
                    connection = connection,
                    onServerChange = { ui = ui.copy(server = it, error = null) },
                    onCodeChange = { ui = ui.copy(code = it.uppercase(), error = null) },
                    onConnect = ::connect,
                    onDisconnect = { TutorConfig.clear(this) },
                    onClose = { finish() },
                )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        readLink(intent)
    }

    private fun readLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "nudge" || data.host != "pair") return
        ui = ui.copy(
            server = data.getQueryParameter("server") ?: ui.server,
            code = data.getQueryParameter("code")?.uppercase() ?: ui.code,
            fromLink = true,
            error = null,
        )
    }

    private fun connect() {
        val server = TutorConfig.normaliseServerUrl(ui.server)
        if (server == null) {
            ui = ui.copy(error = ConnectUiState.Error.BAD_SERVER)
            return
        }
        val code = ui.code.filter { it.isLetterOrDigit() }
        if (code.length != 8) {
            ui = ui.copy(error = ConnectUiState.Error.BAD_CODE)
            return
        }
        ui = ui.copy(server = server, working = true, error = null)
        lifecycleScope.launch {
            val result = TutorApi.pair(server, code, Build.MODEL ?: "Android")
            ui = if (result.connection != null) {
                TutorConfig.save(this@ConnectActivity, result.connection)
                ui.copy(working = false, code = "")
            } else {
                ui.copy(
                    working = false,
                    error = when (result.error) {
                        app.nudge.tutor.tutor.TutorError.UNAUTHORIZED -> ConnectUiState.Error.BAD_CODE
                        app.nudge.tutor.tutor.TutorError.NETWORK -> ConnectUiState.Error.NETWORK
                        else -> ConnectUiState.Error.OTHER
                    },
                )
            }
        }
    }
}
