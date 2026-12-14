package app.nudge.tutor.profile

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.time.LocalDate

/**
 * Stores the student profile, the parent's consent and today's question count in private
 * preferences. Everything here stays on the device.
 */
object ProfileStore {
    private const val PREFS = "profile"
    private const val KEY_PROFILE = "profile_json"
    private const val KEY_CONSENT_AT = "consent_at"
    private const val KEY_COUNT_DAY = "count_day"
    private const val KEY_COUNT = "count"

    private val mutableProfile = MutableStateFlow(StudentProfile())
    val profile: StateFlow<StudentProfile> = mutableProfile.asStateFlow()

    private val mutableConsent = MutableStateFlow(false)

    /** True once a parent agreed that questions and images go to the AI service. */
    val consent: StateFlow<Boolean> = mutableConsent.asStateFlow()

    private var loaded = false

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): StudentProfile {
        if (!loaded) {
            val p = prefs(context)
            mutableProfile.value = p.getString(KEY_PROFILE, null)
                ?.let { runCatching { StudentProfile.fromJson(JSONObject(it)) }.getOrNull() }
                ?: StudentProfile()
            mutableConsent.value = p.getLong(KEY_CONSENT_AT, 0) > 0
            loaded = true
        }
        return mutableProfile.value
    }

    fun save(context: Context, profile: StudentProfile) {
        prefs(context).edit { putString(KEY_PROFILE, profile.toJson().toString()) }
        mutableProfile.value = profile
    }

    fun setConsent(context: Context, given: Boolean) {
        prefs(context).edit {
            if (given) putLong(KEY_CONSENT_AT, System.currentTimeMillis()) else remove(KEY_CONSENT_AT)
        }
        mutableConsent.value = given
    }

    fun hasConsent(context: Context): Boolean {
        load(context)
        return mutableConsent.value
    }

    /** Questions asked today on this tablet. */
    fun questionsToday(context: Context): Int {
        val p = prefs(context)
        return if (p.getString(KEY_COUNT_DAY, null) == LocalDate.now().toString()) p.getInt(KEY_COUNT, 0) else 0
    }

    /** True if the daily limit set by the parent allows one more question. */
    fun canAsk(context: Context): Boolean {
        val limit = load(context).dailyQuestionLimit
        return limit <= 0 || questionsToday(context) < limit
    }

    fun countQuestion(context: Context) {
        val today = LocalDate.now().toString()
        val p = prefs(context)
        val count = if (p.getString(KEY_COUNT_DAY, null) == today) p.getInt(KEY_COUNT, 0) else 0
        p.edit {
            putString(KEY_COUNT_DAY, today)
            putInt(KEY_COUNT, count + 1)
        }
    }
}
