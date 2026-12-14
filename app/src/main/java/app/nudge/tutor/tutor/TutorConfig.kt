package app.nudge.tutor.tutor

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI

/** Where the tutor proxy is and this device's token for it. */
data class TutorConnection(val serverUrl: String, val token: String, val deviceName: String)

/**
 * Stores the connection to the tutor proxy in private app storage. The token identifies this
 * device to the proxy and can be revoked from the admin page; it is not the AI provider's key,
 * which never leaves the proxy.
 */
object TutorConfig {
    private const val PREFS = "tutor"
    private const val KEY_SERVER = "server_url"
    private const val KEY_TOKEN = "device_token"
    private const val KEY_NAME = "device_name"

    private val mutableConnection = MutableStateFlow<TutorConnection?>(null)
    val connection: StateFlow<TutorConnection?> = mutableConnection.asStateFlow()
    private var loaded = false

    fun load(context: Context): TutorConnection? {
        if (!loaded) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val server = prefs.getString(KEY_SERVER, null)
            val token = prefs.getString(KEY_TOKEN, null)
            mutableConnection.value = if (server != null && token != null) {
                TutorConnection(server, token, prefs.getString(KEY_NAME, null).orEmpty())
            } else {
                null
            }
            loaded = true
        }
        return mutableConnection.value
    }

    fun save(context: Context, connection: TutorConnection) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putString(KEY_SERVER, connection.serverUrl)
            putString(KEY_TOKEN, connection.token)
            putString(KEY_NAME, connection.deviceName)
        }
        mutableConnection.value = connection
        loaded = true
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { clear() }
        mutableConnection.value = null
        loaded = true
    }

    /**
     * Cleans up an address typed by a person: adds https://, drops paths and trailing slashes.
     * Returns null unless it is an https address with a host (the device token must never travel
     * unencrypted).
     */
    fun normaliseServerUrl(input: String): String? {
        var text = input.trim()
        if (text.isEmpty()) return null
        if (!text.contains("://")) text = "https://$text"
        val uri = runCatching { URI(text) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        val host = uri.host?.lowercase() ?: return null
        if (!host.contains('.')) return null
        val port = if (uri.port == -1 || uri.port == 443) "" else ":${uri.port}"
        return "https://$host$port"
    }
}
