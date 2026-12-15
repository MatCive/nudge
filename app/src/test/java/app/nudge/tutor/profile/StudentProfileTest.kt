package app.nudge.tutor.profile

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class StudentProfileTest {
    private val full = StudentProfile(
        nickname = "Ale",
        birthYear = 2011,
        schoolLevel = SchoolLevel.UPPER_SECONDARY,
        schoolTrack = "Liceo scientifico",
        schoolYear = 2,
        subjects = listOf("Matematica", "Fisica"),
        language = "it",
        tone = Tone.CALM,
        helpLevel = HelpLevel.HINTS,
        largerText = true,
        shortSentences = true,
        autoReadAloud = true,
        speechRate = 1.2f,
        notes = "Va incoraggiata",
        dailyQuestionLimit = 40,
        historyEnabled = false,
        historyDays = 30,
    )

    @Test
    fun storageRoundTrip() {
        assertEquals(full, StudentProfile.fromJson(JSONObject(full.toJson().toString())))
        assertEquals(StudentProfile(), StudentProfile.fromJson(JSONObject(StudentProfile().toJson().toString())))
    }

    @Test
    fun proxyJsonMatchesTheProxyContract() {
        val json = full.toProxyJson(currentYear = 2026)
        assertEquals(15, json.getInt("age"))
        assertEquals("upper_secondary", json.getString("schoolLevel"))
        assertEquals("Liceo scientifico", json.getString("schoolTrack"))
        assertEquals("hints", json.getString("helpLevel"))
        assertEquals("calm", json.getString("tone"))
        assertEquals(2, json.getJSONArray("subjects").length())
        assertEquals(true, json.getBoolean("shortSentences"))
        // App-only settings stay on the device.
        assertFalse(json.has("largerText"))
        assertFalse(json.has("dailyQuestionLimit"))
        assertFalse(json.has("birthYear"))
        assertFalse(json.has("speechRate"))
    }

    @Test
    fun emptyProfileSendsOnlyDefaults() {
        val json = StudentProfile().toProxyJson(2026)
        assertEquals(setOf("language", "tone", "helpLevel"), json.keys().asSequence().toSet())
    }

    @Test
    fun implausibleAgeIsDropped() {
        assertNull(StudentProfile(birthYear = 2025).age(2026))
        assertNull(StudentProfile(birthYear = 1900).age(2026))
        assertEquals(14, StudentProfile(birthYear = 2012).age(2026))
    }

    @Test
    fun unknownValuesFallBackToDefaults() {
        val p = StudentProfile.fromJson(JSONObject("""{"tone":"x","helpLevel":"y","schoolLevel":"z","dailyQuestionLimit":-3}"""))
        assertEquals(Tone.FRIENDLY, p.tone)
        assertEquals(HelpLevel.GUIDE, p.helpLevel)
        assertNull(p.schoolLevel)
        assertEquals(0, p.dailyQuestionLimit)
    }
}
