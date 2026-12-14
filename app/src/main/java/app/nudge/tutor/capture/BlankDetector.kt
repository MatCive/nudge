package app.nudge.tutor.capture

import kotlin.math.max

/**
 * Recognises captures that came out black: apps that block screenshots (FLAG_SECURE, e.g. some
 * banking, streaming or exam apps) appear as a black rectangle. Pure maths, unit-tested.
 *
 * Works on a small, smoothed copy of the capture: any text or drawing on the screen turns into
 * grey pixels there, so only a really empty screen counts as blank. The outer border is ignored
 * because the status bar and the taskbar stay visible even when the app itself is hidden.
 */
object BlankDetector {
    /** Width of the sample image the caller should scale the capture down to. */
    const val SAMPLE_WIDTH = 128

    /** A pixel is "black" if none of its channels is above this. */
    private const val DARK_LEVEL = 6

    /** Share of black pixels above which the screen counts as blank. */
    private const val BLANK_SHARE = 0.98

    private const val IGNORE_X = 0.05
    private const val IGNORE_Y = 0.10

    /** [pixels] are ARGB colours, row by row, of an image [width] x [height]. */
    fun isBlank(pixels: IntArray, width: Int, height: Int): Boolean {
        require(pixels.size >= width * height) { "Not enough pixels" }
        val x0 = (width * IGNORE_X).toInt()
        val y0 = (height * IGNORE_Y).toInt()
        var total = 0
        var dark = 0
        for (y in y0 until height - y0) {
            for (x in x0 until width - x0) {
                val p = pixels[y * width + x]
                val brightest = max((p shr 16) and 0xFF, max((p shr 8) and 0xFF, p and 0xFF))
                total++
                if (brightest <= DARK_LEVEL) dark++
            }
        }
        return total == 0 || dark >= total * BLANK_SHARE
    }
}
