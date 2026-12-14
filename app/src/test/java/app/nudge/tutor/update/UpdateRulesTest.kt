package app.nudge.tutor.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRulesTest {

    @Test
    fun newerBuildIsOffered() {
        assertTrue(UpdateRules.isNewer(remoteVersionCode = 12, installedVersionCode = 11, remoteMinSdk = 29, deviceSdk = 36))
    }

    @Test
    fun sameOrOlderBuildIsNotOffered() {
        assertFalse(UpdateRules.isNewer(12, 12, 29, 36))
        assertFalse(UpdateRules.isNewer(10, 12, 29, 36))
    }

    @Test
    fun buildForNewerAndroidIsNotOffered() {
        assertFalse(UpdateRules.isNewer(20, 12, remoteMinSdk = 37, deviceSdk = 36))
    }

    @Test
    fun checkIsDueWhenNeverCheckedOrIntervalPassed() {
        assertTrue(UpdateRules.isCheckDue(lastCheckMs = 0, nowMs = 1_000))
        assertTrue(UpdateRules.isCheckDue(lastCheckMs = 1_000, nowMs = 1_000 + UpdateRules.AUTO_CHECK_INTERVAL_MS))
        assertFalse(UpdateRules.isCheckDue(lastCheckMs = 1_000, nowMs = 2_000))
    }

    @Test
    fun checkIsDueWhenClockWentBackwards() {
        assertTrue(UpdateRules.isCheckDue(lastCheckMs = 5_000, nowMs = 1_000))
    }

    @Test
    fun relativeApkUrlIsResolvedAgainstManifest() {
        assertEquals(
            "https://github.com/o/r/releases/latest/download/nudge-12.apk",
            UpdateRules.resolveUrl("https://github.com/o/r/releases/latest/download/latest.json", "nudge-12.apk"),
        )
    }

    @Test
    fun absoluteApkUrlIsKept() {
        val apk = "https://github.com/o/r/releases/download/v0.1.0-build.12/nudge-12.apk"
        assertEquals(apk, UpdateRules.resolveUrl("https://github.com/o/r/releases/latest/download/latest.json", apk))
    }

    @Test
    fun onlyHttpsIsSecure() {
        assertTrue(UpdateRules.isSecureUrl("https://example.com/a.apk"))
        assertFalse(UpdateRules.isSecureUrl("http://example.com/a.apk"))
    }

    @Test
    fun sha256Validation() {
        assertTrue(UpdateRules.isValidSha256("a".repeat(64)))
        assertFalse(UpdateRules.isValidSha256("A".repeat(64)))
        assertFalse(UpdateRules.isValidSha256("a".repeat(63)))
    }

    @Test
    fun hexEncoding() {
        assertEquals("00ff10", UpdateRules.toHex(byteArrayOf(0, -1, 16)))
    }

    @Test
    fun percentIsClampedAndZeroWhenUnknown() {
        assertEquals(50, UpdateRules.percent(50, 100))
        assertEquals(100, UpdateRules.percent(150, 100))
        assertEquals(0, UpdateRules.percent(50, -1))
    }

    @Test
    fun notesPreferDeviceLanguageThenEnglish() {
        val notes = mapOf("en" to "Fixes", "it" to "Correzioni")
        assertEquals("Correzioni", UpdateRules.pickNotes(notes, "it"))
        assertEquals("Fixes", UpdateRules.pickNotes(notes, "de"))
        assertEquals("Solo", UpdateRules.pickNotes(mapOf("it" to "Solo"), "de"))
        assertEquals("", UpdateRules.pickNotes(emptyMap(), "it"))
    }
}
