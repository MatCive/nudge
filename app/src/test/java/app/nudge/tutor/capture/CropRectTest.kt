package app.nudge.tutor.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CropRectTest {
    private val middle = CropRect(0.25f, 0.25f, 0.75f, 0.75f)

    @Test
    fun fullCropCoversWholeImage() {
        assertTrue(CropRect.FULL.isFull)
        assertEquals(PixelRect(0, 0, 2304, 1440), CropRect.FULL.toPixels(2304, 1440))
        assertFalse(middle.isFull)
    }

    @Test
    fun toPixelsRoundsAndStaysInside() {
        assertEquals(PixelRect(250, 100, 750, 300), middle.toPixels(1000, 400))
        // A degenerate rectangle still gives at least one pixel.
        val r = CropRect(1f, 1f, 1f, 1f).toPixels(100, 100)
        assertEquals(PixelRect(99, 99, 100, 100), r)
    }

    @Test
    fun hitTestPrefersCornersThenInside() {
        assertEquals(CropHandle.TOP_LEFT, middle.hitTest(0.26f, 0.24f, 0.05f, 0.05f))
        assertEquals(CropHandle.BOTTOM_RIGHT, middle.hitTest(0.77f, 0.76f, 0.05f, 0.05f))
        assertEquals(CropHandle.MOVE, middle.hitTest(0.5f, 0.5f, 0.05f, 0.05f))
        assertNull(middle.hitTest(0.05f, 0.5f, 0.05f, 0.05f))
    }

    @Test
    fun movingStopsAtTheImageBorder() {
        val moved = middle.drag(CropHandle.MOVE, dx = 0.5f, dy = -0.1f)
        assertRect(CropRect(0.5f, 0.15f, 1f, 0.65f), moved)
    }

    @Test
    fun cornerDragResizesAndKeepsMinimumSize() {
        assertRect(CropRect(0.1f, 0.25f, 0.75f, 0.75f), middle.drag(CropHandle.TOP_LEFT, -0.15f, 0f))
        val squashed = middle.drag(CropHandle.BOTTOM_RIGHT, -1f, -1f)
        assertEquals(0.25f + CropRect.MIN_SIZE, squashed.right, 1e-6f)
        assertEquals(0.25f + CropRect.MIN_SIZE, squashed.bottom, 1e-6f)
        val outside = middle.drag(CropHandle.TOP_RIGHT, 2f, -2f)
        assertRect(CropRect(0.25f, 0f, 1f, 0.75f), outside)
    }

    private fun assertRect(expected: CropRect, actual: CropRect) {
        assertEquals(expected.left, actual.left, 1e-6f)
        assertEquals(expected.top, actual.top, 1e-6f)
        assertEquals(expected.right, actual.right, 1e-6f)
        assertEquals(expected.bottom, actual.bottom, 1e-6f)
    }
}
