package app.nudge.tutor.capture

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageSizingTest {
    @Test
    fun tabletLandscapeIsScaledToMaxLongSide() {
        assertEquals(1568 to 980, ImageSizing.fitWithin(2304, 1440))
    }

    @Test
    fun tabletPortraitIsScaledToMaxLongSide() {
        assertEquals(980 to 1568, ImageSizing.fitWithin(1440, 2304))
    }

    @Test
    fun smallImagesAreNeverEnlarged() {
        assertEquals(800 to 300, ImageSizing.fitWithin(800, 300))
        assertEquals(1568 to 1568, ImageSizing.fitWithin(1568, 1568))
    }

    @Test
    fun verySkinnyCropKeepsAtLeastOnePixel() {
        assertEquals(1568 to 1, ImageSizing.fitWithin(5000, 1))
    }
}
