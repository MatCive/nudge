package app.nudge.tutor.capture

import kotlin.math.abs
import kotlin.math.roundToInt

/** A rectangle in pixels; right and bottom are exclusive. */
data class PixelRect(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width: Int get() = right - left
    val height: Int get() = bottom - top
}

/** What the student is dragging in the crop editor. */
enum class CropHandle { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE }

/**
 * The selected part of a captured screen, as fractions (0..1) of the image width and height,
 * so it stays valid whatever size the preview is drawn at. Pure maths, unit-tested.
 */
data class CropRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {

    val isFull: Boolean
        get() = left <= EPSILON && top <= EPSILON && right >= 1f - EPSILON && bottom >= 1f - EPSILON

    /** Converts to pixels of an image of the given size, always at least 1 x 1 and inside it. */
    fun toPixels(imageWidth: Int, imageHeight: Int): PixelRect {
        val l = (left * imageWidth).roundToInt().coerceIn(0, imageWidth - 1)
        val t = (top * imageHeight).roundToInt().coerceIn(0, imageHeight - 1)
        val r = (right * imageWidth).roundToInt().coerceIn(l + 1, imageWidth)
        val b = (bottom * imageHeight).roundToInt().coerceIn(t + 1, imageHeight)
        return PixelRect(l, t, r, b)
    }

    /**
     * Which handle a touch at ([x], [y]) grabs. Corners win if the touch is within
     * [touchX] / [touchY] of them, then the inside of the rectangle (move). Null otherwise.
     */
    fun hitTest(x: Float, y: Float, touchX: Float, touchY: Float): CropHandle? {
        val corners = listOf(
            CropHandle.TOP_LEFT to (left to top),
            CropHandle.TOP_RIGHT to (right to top),
            CropHandle.BOTTOM_LEFT to (left to bottom),
            CropHandle.BOTTOM_RIGHT to (right to bottom),
        )
        corners
            .filter { (_, c) -> abs(x - c.first) <= touchX && abs(y - c.second) <= touchY }
            .minByOrNull { (_, c) -> abs(x - c.first) / touchX + abs(y - c.second) / touchY }
            ?.let { return it.first }
        if (x in left..right && y in top..bottom) return CropHandle.MOVE
        return null
    }

    /** Applies a drag of ([dx], [dy]) (fractions) to [handle], keeping the rectangle valid. */
    fun drag(handle: CropHandle, dx: Float, dy: Float, minSize: Float = MIN_SIZE): CropRect = when (handle) {
        CropHandle.MOVE -> {
            val mx = dx.coerceIn(-left, 1f - right)
            val my = dy.coerceIn(-top, 1f - bottom)
            CropRect(left + mx, top + my, right + mx, bottom + my)
        }
        CropHandle.TOP_LEFT -> copy(
            left = (left + dx).coerceIn(0f, right - minSize),
            top = (top + dy).coerceIn(0f, bottom - minSize),
        )
        CropHandle.TOP_RIGHT -> copy(
            right = (right + dx).coerceIn(left + minSize, 1f),
            top = (top + dy).coerceIn(0f, bottom - minSize),
        )
        CropHandle.BOTTOM_LEFT -> copy(
            left = (left + dx).coerceIn(0f, right - minSize),
            bottom = (bottom + dy).coerceIn(top + minSize, 1f),
        )
        CropHandle.BOTTOM_RIGHT -> copy(
            right = (right + dx).coerceIn(left + minSize, 1f),
            bottom = (bottom + dy).coerceIn(top + minSize, 1f),
        )
    }

    companion object {
        val FULL = CropRect(0f, 0f, 1f, 1f)

        /** Smallest selection, as a fraction of each side. */
        const val MIN_SIZE = 0.05f
        private const val EPSILON = 0.001f
    }
}
