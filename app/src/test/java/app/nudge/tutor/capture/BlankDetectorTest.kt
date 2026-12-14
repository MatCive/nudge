package app.nudge.tutor.capture

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlankDetectorTest {
    private val width = 128
    private val height = 80
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val darkGrey = 0xFF121212.toInt()

    private fun image(fill: Int) = IntArray(width * height) { fill }

    @Test
    fun allBlackIsBlank() {
        assertTrue(BlankDetector.isBlank(image(black), width, height))
    }

    @Test
    fun blackAppWithVisibleStatusBarIsStillBlank() {
        val pixels = image(black)
        // Status bar (top 4 rows) and taskbar (bottom 5 rows) are drawn even over protected apps.
        for (y in 0 until 4) for (x in 0 until width) pixels[y * width + x] = white
        for (y in height - 5 until height) for (x in 0 until width) pixels[y * width + x] = white
        assertTrue(BlankDetector.isBlank(pixels, width, height))
    }

    @Test
    fun darkThemeAppIsNotBlank() {
        assertFalse(BlankDetector.isBlank(image(darkGrey), width, height))
    }

    @Test
    fun blackPageWithSomeTextIsNotBlank() {
        val pixels = image(black)
        // Two lines of (blurred) text across the middle.
        for (y in 30 until 32) for (x in 20 until 100) pixels[y * width + x] = 0xFF808080.toInt()
        for (y in 45 until 47) for (x in 20 until 100) pixels[y * width + x] = 0xFF808080.toInt()
        assertFalse(BlankDetector.isBlank(pixels, width, height))
    }

    @Test
    fun whitePageIsNotBlank() {
        assertFalse(BlankDetector.isBlank(image(white), width, height))
    }
}
