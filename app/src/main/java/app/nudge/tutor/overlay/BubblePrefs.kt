package app.nudge.tutor.overlay

import android.content.Context
import androidx.core.content.edit

/** Remembers where the student left the floating button. */
class BubblePrefs(context: Context) {
    private val prefs = context.getSharedPreferences("bubble", Context.MODE_PRIVATE)

    fun load(): BubblePlacement {
        val edge = runCatching { Edge.valueOf(prefs.getString(KEY_EDGE, null) ?: "") }
            .getOrDefault(BubblePlacement.DEFAULT.edge)
        val fraction = prefs.getFloat(KEY_FRACTION, BubblePlacement.DEFAULT.verticalFraction)
        return BubblePlacement(edge, fraction)
    }

    fun save(placement: BubblePlacement) {
        prefs.edit {
            putString(KEY_EDGE, placement.edge.name)
            putFloat(KEY_FRACTION, placement.verticalFraction)
        }
    }

    private companion object {
        const val KEY_EDGE = "edge"
        const val KEY_FRACTION = "vertical_fraction"
    }
}
