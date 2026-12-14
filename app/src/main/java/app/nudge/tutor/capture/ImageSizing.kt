package app.nudge.tutor.capture

import kotlin.math.max
import kotlin.math.roundToInt

/** Sizes for the image that is sent to the AI tutor. Pure maths, unit-tested. */
object ImageSizing {
    /**
     * Longest side of the image sent to the tutor. Claude's vision models downscale anything
     * larger, so bigger images would only cost upload time and tokens.
     */
    const val MAX_LONG_SIDE = 1568

    /** JPEG quality: keeps small text sharp while staying around a few hundred KB. */
    const val JPEG_QUALITY = 85

    /** Scales [width] x [height] down (never up) so that the longest side is at most [maxLongSide]. */
    fun fitWithin(width: Int, height: Int, maxLongSide: Int = MAX_LONG_SIDE): Pair<Int, Int> {
        require(width > 0 && height > 0) { "Empty image: ${width}x$height" }
        val longSide = max(width, height)
        if (longSide <= maxLongSide) return width to height
        val scale = maxLongSide.toDouble() / longSide
        return max(1, (width * scale).roundToInt()) to max(1, (height * scale).roundToInt())
    }
}
