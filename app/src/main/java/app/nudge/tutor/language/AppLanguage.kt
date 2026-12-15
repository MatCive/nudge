package app.nudge.tutor.language

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.activity.ComponentActivity
import java.util.Locale

/**
 * Language of the app's screens, independent of the tablet's language. "" follows the system.
 *
 * Android 13+ keeps the choice itself (it also appears in Settings → Apps → Nudge → Language)
 * and restarts the screens. On older Android the choice is kept here and applied by
 * [NudgeActivity] to every screen.
 */
object AppLanguage {
    /** Languages offered: system default, then the translations in res/xml/locales_config.xml. */
    val CHOICES = listOf("", "it", "en")

    private const val PREFS = "app_language"
    private const val KEY = "tag"

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** The chosen language tag, or "" for the system language. */
    fun current(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            return if (locales.isEmpty) "" else normalise(locales[0].language)
        }
        return normalise(prefs(context).getString(KEY, "").orEmpty())
    }

    /** Only languages we offer; anything else means "system". */
    fun normalise(tag: String): String = tag.substringBefore('-').lowercase().takeIf { it in CHOICES } ?: ""

    fun set(activity: Activity, tag: String) {
        val chosen = normalise(tag)
        if (chosen == current(activity)) return
        prefs(activity).edit().putString(KEY, chosen).apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            // Android applies it and recreates the screens on its own.
            activity.getSystemService(LocaleManager::class.java).applicationLocales =
                if (chosen.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(chosen)
        } else {
            activity.recreate()
        }
    }

    /** Before Android 13: a context showing the chosen language (unchanged if "system"). */
    fun wrap(base: Context): Context {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base
        val tag = normalise(prefs(base).getString(KEY, "").orEmpty())
        if (tag.isEmpty()) return base
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(Locale.forLanguageTag(tag)))
        return base.createConfigurationContext(config)
    }
}

/** Base of all Nudge screens: applies the app language on Android versions before 13. */
open class NudgeActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLanguage.wrap(newBase))
    }
}
