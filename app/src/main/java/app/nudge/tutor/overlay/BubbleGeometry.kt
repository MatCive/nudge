package app.nudge.tutor.overlay

import kotlin.math.roundToInt

/** A screen rectangle in pixels. Plain Kotlin (not android.graphics.Rect) so it works in unit tests. */
data class Area(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
    val centerX: Int get() = left + width / 2
}

enum class Edge { LEFT, RIGHT }

/**
 * Where the bubble rests: which side of the screen, and how far down as a fraction (0 = top, 1 = bottom).
 * Stored this way rather than in pixels so it survives rotation and screen size changes.
 */
data class BubblePlacement(val edge: Edge, val verticalFraction: Float) {
    companion object {
        val DEFAULT = BubblePlacement(Edge.RIGHT, 0.5f)
    }
}

/** Pure maths for positioning the floating bubble. */
object BubbleGeometry {

    /** Top-left corner (x, y) of a bubble of [size] px resting at [placement] inside [area]. */
    fun position(area: Area, size: Int, margin: Int, placement: BubblePlacement): Pair<Int, Int> {
        val x = when (placement.edge) {
            Edge.LEFT -> area.left + margin
            Edge.RIGHT -> area.right - margin - size
        }.coerceAtLeast(area.left)
        val fraction = placement.verticalFraction.coerceIn(0f, 1f)
        val y = area.top + margin + (fraction * verticalTravel(area, size, margin)).roundToInt()
        return x to y
    }

    /** Placement the bubble snaps to when released with its top-left corner at ([x], [y]). */
    fun snap(area: Area, size: Int, margin: Int, x: Int, y: Int): BubblePlacement {
        val edge = if (x + size / 2 < area.centerX) Edge.LEFT else Edge.RIGHT
        val travel = verticalTravel(area, size, margin)
        val fraction = if (travel == 0) 0f else ((y - area.top - margin).toFloat() / travel).coerceIn(0f, 1f)
        return BubblePlacement(edge, fraction)
    }

    private fun verticalTravel(area: Area, size: Int, margin: Int): Int =
        (area.height - 2 * margin - size).coerceAtLeast(0)
}
