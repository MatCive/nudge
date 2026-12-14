package app.nudge.tutor.importing

import kotlin.math.max
import kotlin.math.roundToInt

/** Sizes for photos, imported images and PDF pages. Pure maths, unit-tested. */
object ImportSizing {
    /**
     * Longest side kept in memory for cropping. Enough to select one exercise on a page and
     * still send it sharp (the tutor gets at most 1568 px), without holding a 50-megapixel
     * photo in memory.
     */
    const val MAX_EDIT_LONG_SIDE = 3200

    /** Longest side of a PDF page rendered for cropping. */
    const val PDF_RENDER_LONG_SIDE = 2800

    /** Longest side of the PDF page shown while choosing the page. */
    const val PDF_PREVIEW_LONG_SIDE = 1400

    /** Biggest PDF accepted (copied into the cache before opening). */
    const val MAX_PDF_BYTES = 60L * 1024 * 1024

    /** Scales [width] x [height] so that its longest side is [longSide] (up or down). */
    fun scaleTo(width: Int, height: Int, longSide: Int): Pair<Int, Int> {
        require(width > 0 && height > 0) { "Empty image: ${width}x$height" }
        val scale = longSide.toDouble() / max(width, height)
        return max(1, (width * scale).roundToInt()) to max(1, (height * scale).roundToInt())
    }

    /** Size to decode a photo or image at: never bigger than [maxLongSide], never upscaled. */
    fun decodeSize(width: Int, height: Int, maxLongSide: Int = MAX_EDIT_LONG_SIDE): Pair<Int, Int> =
        if (max(width, height) <= maxLongSide) width to height else scaleTo(width, height, maxLongSide)

    /**
     * Pixel size to render a PDF page whose size is [widthPt] x [heightPt] points. Pages are
     * rendered at a fixed long side whatever their paper size, so A4, A5 and slides all come
     * out readable.
     */
    fun pdfPageSize(widthPt: Int, heightPt: Int, longSide: Int = PDF_RENDER_LONG_SIDE): Pair<Int, Int> =
        scaleTo(max(1, widthPt), max(1, heightPt), longSide)

    /** Clamps a page index into 0 until [pageCount]. */
    fun clampPage(index: Int, pageCount: Int): Int = if (pageCount <= 0) 0 else index.coerceIn(0, pageCount - 1)
}
