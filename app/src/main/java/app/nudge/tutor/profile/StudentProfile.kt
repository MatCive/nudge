package app.nudge.tutor.profile

import org.json.JSONArray
import org.json.JSONObject

enum class SchoolLevel(val wire: String) {
    PRIMARY("primary"),
    LOWER_SECONDARY("lower_secondary"),
    UPPER_SECONDARY("upper_secondary"),
    UNIVERSITY("university"),
}

enum class HelpLevel(val wire: String) {
    HINTS("hints"),
    GUIDE("guide"),
    EXPLAIN("explain"),
}

enum class Tone(val wire: String) {
    FRIENDLY("friendly"),
    CALM("calm"),
    PLAYFUL("playful"),
}

/**
 * The student's profile, set by a parent. It shapes the tutor's explanations (the proxy turns it
 * into the system prompt) and some app behaviour (text size, limits). Stored only on the device.
 */
data class StudentProfile(
    val nickname: String = "",
    val birthYear: Int? = null,
    val schoolLevel: SchoolLevel? = null,
    val schoolTrack: String = "",
    val schoolYear: Int? = null,
    val subjects: List<String> = emptyList(),
    /** "it" or "en". */
    val language: String = "it",
    val tone: Tone = Tone.FRIENDLY,
    val helpLevel: HelpLevel = HelpLevel.GUIDE,
    val largerText: Boolean = false,
    val shortSentences: Boolean = false,
    val autoReadAloud: Boolean = false,
    /** Reading speed for answers read aloud: 1.0 = normal. */
    val speechRate: Float = 1.0f,
    val notes: String = "",
    /** Questions per day on this tablet; 0 = no limit (the proxy has its own limits too). */
    val dailyQuestionLimit: Int = 0,
    /** Conversations are saved on the tablet (encrypted) for the student and the parent. */
    val historyEnabled: Boolean = true,
    /** Conversations older than this many days are deleted; 0 = keep until deleted by hand. */
    val historyDays: Int = 90,
) {
    /** Age this year, or null when the birth year is missing or implausible. */
    fun age(currentYear: Int): Int? = birthYear?.let { currentYear - it }?.takeIf { it in 6..99 }

    /** What the proxy receives (proxy/src/types.ts StudentProfile). Empty fields are left out. */
    fun toProxyJson(currentYear: Int): JSONObject {
        val json = JSONObject()
        nickname.trim().takeIf { it.isNotEmpty() }?.let { json.put("nickname", it) }
        age(currentYear)?.let { json.put("age", it) }
        schoolLevel?.let { json.put("schoolLevel", it.wire) }
        schoolTrack.trim().takeIf { it.isNotEmpty() }?.let { json.put("schoolTrack", it) }
        schoolYear?.let { json.put("schoolYear", it) }
        if (subjects.isNotEmpty()) json.put("subjects", JSONArray(subjects))
        json.put("language", language)
        json.put("tone", tone.wire)
        json.put("helpLevel", helpLevel.wire)
        if (shortSentences) json.put("shortSentences", true)
        notes.trim().takeIf { it.isNotEmpty() }?.let { json.put("notes", it) }
        return json
    }

    /** Full profile for local storage. */
    fun toJson(): JSONObject = JSONObject()
        .put("nickname", nickname)
        .put("birthYear", birthYear ?: JSONObject.NULL)
        .put("schoolLevel", schoolLevel?.wire ?: JSONObject.NULL)
        .put("schoolTrack", schoolTrack)
        .put("schoolYear", schoolYear ?: JSONObject.NULL)
        .put("subjects", JSONArray(subjects))
        .put("language", language)
        .put("tone", tone.wire)
        .put("helpLevel", helpLevel.wire)
        .put("largerText", largerText)
        .put("shortSentences", shortSentences)
        .put("autoReadAloud", autoReadAloud)
        .put("speechRate", speechRate.toDouble())
        .put("notes", notes)
        .put("dailyQuestionLimit", dailyQuestionLimit)
        .put("historyEnabled", historyEnabled)
        .put("historyDays", historyDays)

    companion object {
        /** Subjects offered as quick choices (Italian school names; free text also allowed). */
        val COMMON_SUBJECTS = listOf(
            "Italiano", "Matematica", "Inglese", "Storia", "Geografia", "Scienze", "Fisica", "Chimica",
            "Latino", "Greco", "Filosofia", "Arte", "Tecnologia", "Informatica", "Francese", "Spagnolo", "Tedesco",
        )

        private fun JSONObject.optIntOrNull(key: String): Int? = if (isNull(key) || !has(key)) null else optInt(key)

        fun fromJson(json: JSONObject): StudentProfile {
            val subjects = json.optJSONArray("subjects")?.let { array -> List(array.length()) { array.optString(it) } }
                ?.filter { it.isNotBlank() }.orEmpty()
            return StudentProfile(
                nickname = json.optString("nickname"),
                birthYear = json.optIntOrNull("birthYear"),
                schoolLevel = SchoolLevel.entries.find { it.wire == json.optString("schoolLevel") },
                schoolTrack = json.optString("schoolTrack"),
                schoolYear = json.optIntOrNull("schoolYear"),
                subjects = subjects,
                language = json.optString("language", "it").ifBlank { "it" },
                tone = Tone.entries.find { it.wire == json.optString("tone") } ?: Tone.FRIENDLY,
                helpLevel = HelpLevel.entries.find { it.wire == json.optString("helpLevel") } ?: HelpLevel.GUIDE,
                largerText = json.optBoolean("largerText"),
                shortSentences = json.optBoolean("shortSentences"),
                autoReadAloud = json.optBoolean("autoReadAloud"),
                speechRate = json.optDouble("speechRate", 1.0).toFloat().coerceIn(0.5f, 2f),
                notes = json.optString("notes"),
                dailyQuestionLimit = json.optInt("dailyQuestionLimit", 0).coerceAtLeast(0),
                historyEnabled = json.optBoolean("historyEnabled", true),
                historyDays = json.optInt("historyDays", 90).coerceAtLeast(0),
            )
        }
    }
}
