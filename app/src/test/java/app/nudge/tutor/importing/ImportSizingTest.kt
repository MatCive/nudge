package app.nudge.tutor.importing

import org.junit.Assert.assertEquals
import org.junit.Test

class ImportSizingTest {
    @Test
    fun bigPhotosAreDecodedSmaller() {
        assertEquals(3200 to 2400, ImportSizing.decodeSize(8160, 6120))
        assertEquals(2400 to 3200, ImportSizing.decodeSize(6120, 8160))
    }

    @Test
    fun smallImagesAreNotUpscaled() {
        assertEquals(1200 to 800, ImportSizing.decodeSize(1200, 800))
    }

    @Test
    fun pdfPagesAreRenderedAtFixedLongSide() {
        // A4 portrait: 595 x 842 points.
        assertEquals(1979 to 2800, ImportSizing.pdfPageSize(595, 842))
        // A small A6 page is scaled up to stay readable.
        assertEquals(986 to 1400, ImportSizing.pdfPageSize(298, 423, 1400))
    }

    @Test
    fun pageIndexIsClamped() {
        assertEquals(0, ImportSizing.clampPage(-3, 10))
        assertEquals(9, ImportSizing.clampPage(42, 10))
        assertEquals(4, ImportSizing.clampPage(4, 10))
        assertEquals(0, ImportSizing.clampPage(5, 0))
    }
}
