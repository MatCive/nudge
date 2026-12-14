package app.nudge.tutor.update

import java.net.URI

/** Pure rules of the in-app updater, kept free of Android classes so they can be unit-tested. */
object UpdateRules {

    /** How often the app checks by itself when it is opened. The button checks at any time. */
    const val AUTO_CHECK_INTERVAL_MS: Long = 15 * 60 * 1000L

    private val sha256Pattern = Regex("^[0-9a-f]{64}$")

    /** A release is offered only if it is newer than the installed build and runs on this device. */
    fun isNewer(remoteVersionCode: Int, installedVersionCode: Int, remoteMinSdk: Int, deviceSdk: Int): Boolean =
        remoteVersionCode > installedVersionCode && remoteMinSdk <= deviceSdk

    /** True when the last automatic check is old enough (or never happened). */
    fun isCheckDue(lastCheckMs: Long, nowMs: Long, intervalMs: Long = AUTO_CHECK_INTERVAL_MS): Boolean =
        lastCheckMs <= 0L || nowMs - lastCheckMs >= intervalMs || nowMs < lastCheckMs

    /** Resolves the APK address in latest.json, which may be absolute or relative to latest.json. */
    fun resolveUrl(manifestUrl: String, ref: String): String = URI(manifestUrl).resolve(ref.trim()).toString()

    /** Only HTTPS downloads are accepted. */
    fun isSecureUrl(url: String): Boolean = url.startsWith("https://", ignoreCase = true)

    fun isValidSha256(hex: String): Boolean = sha256Pattern.matches(hex)

    fun toHex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }

    /** Download progress in percent, 0..100; 0 when the total size is unknown. */
    fun percent(done: Long, total: Long): Int =
        if (total <= 0L) 0 else (done * 100 / total).coerceIn(0, 100).toInt()

    /** Release notes in the device language, else English, else whatever is there. */
    fun pickNotes(notes: Map<String, String>, language: String): String =
        notes[language]?.takeIf { it.isNotBlank() }
            ?: notes["en"]?.takeIf { it.isNotBlank() }
            ?: notes.values.firstOrNull { it.isNotBlank() }
            ?: ""
}
