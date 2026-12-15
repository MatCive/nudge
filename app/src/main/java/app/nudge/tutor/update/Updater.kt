package app.nudge.tutor.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.IntentCompat
import app.nudge.tutor.AppVersion
import app.nudge.tutor.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Executors

/** A published build, as described by latest.json. */
data class Release(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val size: Long,
    val minSdk: Int,
    val notes: String,
) {
    val label: String get() = AppVersion.label(versionName, versionCode)
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val percent: Int) : UpdateState

    /** Android needs "Install unknown apps" turned on for Ipazia before it can install the update. */
    data class NeedsPermission(val release: Release) : UpdateState

    /** The APK is verified and handed to Android; the system asks the user to confirm. */
    data class Installing(val release: Release) : UpdateState
    data class Failed(val release: Release?, val reason: String) : UpdateState
}

/**
 * In-app updates outside the Play Store.
 *
 * The release workflow publishes, on this repository's GitHub Releases page:
 *   latest.json  { "versionCode": 12, "versionName": "0.0.1", "apk": "https://…/nudge-12.apk",
 *                  "sha256": "…", "size": 123, "minSdk": 29, "notes": { "en": "…" } }
 *   nudge-12.apk  (signed with the same key as the installed app)
 *
 * The app downloads latest.json, offers the update if its versionCode is higher than the
 * installed one, downloads the APK, checks its SHA-256, package name and versionCode, then
 * installs it through Android's package installer, which shows the system "Update" prompt.
 * Android itself refuses an APK signed with a different key.
 */
object Updater {

    private const val TAG = "NudgeUpdater"
    private const val ACTION_INSTALL_STATUS = "app.nudge.tutor.UPDATE_INSTALL_STATUS"
    private const val CACHE_DIR = "updates"

    /** Empty when the build was made without an update address: the updater is then hidden. */
    val enabled: Boolean get() = BuildConfig.UPDATE_URL.isNotEmpty()

    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = mutableState.asStateFlow()

    private val io = Executors.newSingleThreadExecutor()

    @Volatile private var lastCheckMs = 0L

    /** The release handed to Android's installer, for when its answer arrives. */
    @Volatile private var installingRelease: Release? = null

    /** A check or a download is running. */
    private val working: Boolean
        get() = state.value is UpdateState.Checking || state.value is UpdateState.Downloading

    /** Called when the main screen comes to the front. */
    fun onAppResumed(context: Context) {
        if (!enabled) return
        val current = state.value
        // Back from the "Install unknown apps" page with the switch turned on: carry on.
        if (current is UpdateState.NeedsPermission && canInstall(context)) {
            install(context)
            return
        }
        if (current !is UpdateState.Installing && UpdateRules.isCheckDue(lastCheckMs, System.currentTimeMillis())) {
            check()
        }
    }

    /** Downloads latest.json and compares its versionCode with the installed one. */
    fun check() {
        if (!enabled || working) return
        mutableState.value = UpdateState.Checking
        io.execute {
            try {
                val manifestUrl = BuildConfig.UPDATE_URL
                val release = parse(manifestUrl, JSONObject(httpGetText(manifestUrl)))
                lastCheckMs = System.currentTimeMillis()
                val newer = UpdateRules.isNewer(
                    release.versionCode, BuildConfig.VERSION_CODE, release.minSdk, Build.VERSION.SDK_INT,
                )
                mutableState.value = if (newer) UpdateState.Available(release) else UpdateState.UpToDate
            } catch (e: Exception) {
                Log.w(TAG, "Update check failed", e)
                mutableState.value = UpdateState.Failed(null, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** Downloads (if needed), verifies and installs the release that is on offer. */
    fun install(context: Context) {
        val release = offeredRelease() ?: return
        if (working) return
        val app = context.applicationContext
        if (!canInstall(app)) {
            mutableState.value = UpdateState.NeedsPermission(release)
            return
        }
        mutableState.value = UpdateState.Downloading(release, 0)
        io.execute {
            try {
                val apk = download(app, release)
                installingRelease = release
                mutableState.value = UpdateState.Installing(release)
                installWithSession(app, apk)
            } catch (e: Exception) {
                Log.w(TAG, "Update install failed", e)
                mutableState.value = UpdateState.Failed(release, e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** Opens the "Install unknown apps" page for Ipazia. */
    fun openInstallPermissionSettings(context: Context) {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Cannot open install permission settings", e)
        }
    }

    private fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    private fun offeredRelease(): Release? = when (val s = state.value) {
        is UpdateState.Available -> s.release
        is UpdateState.NeedsPermission -> s.release
        is UpdateState.Failed -> s.release
        // Install tapped again while the system prompt was dismissed without an answer.
        is UpdateState.Installing -> s.release
        else -> null
    }

    // ------------------------------------------------------------------ network

    private fun open(url: String, timeoutMs: Int): HttpURLConnection {
        require(UpdateRules.isSecureUrl(url)) { "insecure_url" }
        return (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Ipazia/${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            setRequestProperty("Cache-Control", "no-cache")
        }
    }

    private fun httpGetText(url: String): String {
        val conn = open(url, 15_000)
        try {
            check(conn.responseCode == HttpURLConnection.HTTP_OK) { "HTTP ${conn.responseCode}" }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(manifestUrl: String, json: JSONObject): Release {
        val language = Locale.getDefault().language
        val notes = when (val n = json.opt("notes")) {
            is JSONObject -> UpdateRules.pickNotes(n.keys().asSequence().associateWith { n.optString(it) }, language)
            is String -> n
            else -> ""
        }
        val sha256 = json.getString("sha256").lowercase(Locale.ROOT)
        require(UpdateRules.isValidSha256(sha256)) { "invalid_sha256" }
        val versionCode = json.getInt("versionCode")
        return Release(
            versionCode = versionCode,
            versionName = json.optString("versionName", versionCode.toString()),
            apkUrl = UpdateRules.resolveUrl(manifestUrl, json.getString("apk")),
            sha256 = sha256,
            size = json.optLong("size", -1L),
            minSdk = json.optInt("minSdk", 1),
            notes = notes.trim(),
        )
    }

    private fun download(context: Context, release: Release): File {
        val dir = File(context.cacheDir, CACHE_DIR).apply { mkdirs() }
        val target = File(dir, "nudge-${release.versionCode}.apk")
        // Old downloads are useless once a newer one is on offer.
        dir.listFiles()?.forEach { if (it.name != target.name) it.delete() }
        if (target.exists() && sha256(target) == release.sha256) return target

        val partial = File(dir, target.name + ".part")
        val conn = open(release.apkUrl, 60_000)
        try {
            check(conn.responseCode == HttpURLConnection.HTTP_OK) { "HTTP ${conn.responseCode}" }
            val total = if (release.size > 0) release.size else conn.contentLengthLong
            conn.inputStream.use { input ->
                partial.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    var lastPercent = -1
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        done += n
                        val percent = UpdateRules.percent(done, total)
                        if (percent != lastPercent) {
                            lastPercent = percent
                            mutableState.value = UpdateState.Downloading(release, percent)
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }

        // Checks: SHA-256 from latest.json, package name and versionCode. Android checks the signature.
        if (sha256(partial) != release.sha256) {
            partial.delete()
            error("sha256_mismatch")
        }
        val info = context.packageManager.getPackageArchiveInfo(partial.absolutePath, 0)
        if (info == null || info.packageName != context.packageName || info.longVersionCode != release.versionCode.toLong()) {
            partial.delete()
            error("invalid_apk")
        }
        check(partial.renameTo(target)) { "rename_failed" }
        return target
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        return UpdateRules.toHex(digest.digest())
    }

    // ------------------------------------------------------------------ install

    private fun installWithSession(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            // Once Ipazia itself installed a previous update, Android may skip the prompt.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { output ->
                    input.copyTo(output, 64 * 1024)
                    session.fsync(output)
                }
            }
            val status = PendingIntent.getBroadcast(
                context,
                sessionId,
                Intent(context, UpdateInstallReceiver::class.java).setAction(ACTION_INSTALL_STATUS),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(status.intentSender)
        }
    }

    /** Result of the installation, sent by Android to [UpdateInstallReceiver]. */
    internal fun onInstallStatus(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_STATUS) return
        val release = installingRelease
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
                try {
                    context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (e: Exception) {
                    Log.w(TAG, "Cannot show the install prompt", e)
                    mutableState.value = UpdateState.Failed(release, e.message ?: "prompt_failed")
                }
            }

            // On success Android usually closes Ipazia before this arrives.
            PackageInstaller.STATUS_SUCCESS -> mutableState.value = UpdateState.Idle

            // The user tapped Cancel: keep offering the update.
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                mutableState.value = release?.let { UpdateState.Available(it) } ?: UpdateState.Idle

            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "status $status"
                Log.w(TAG, "Install failed: $message")
                mutableState.value = UpdateState.Failed(release, message)
            }
        }
    }
}

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Updater.onInstallStatus(context, intent)
    }
}
