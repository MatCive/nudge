package app.nudge.tutor.importing

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.IOException

/**
 * Reads photos, images and PDF documents chosen by the student. Everything happens on the
 * tablet: nothing is uploaded until the student sends the cropped image to the tutor.
 * All functions are slow: call them off the main thread.
 */
object ImageImport {

    /** Decodes an image (camera photo or gallery), already rotated upright, at an editable size. */
    fun decodeImage(context: Context, uri: Uri): Bitmap {
        val path = uri.path
        val source = if (uri.scheme == "file" && path != null) {
            ImageDecoder.createSource(File(path))
        } else {
            ImageDecoder.createSource(context.contentResolver, uri)
        }
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val (width, height) = ImportSizing.decodeSize(info.size.width, info.size.height)
            decoder.setTargetSize(width, height)
            // Software bitmaps: they are cropped and compressed afterwards.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = false
        }
    }

    /** Where the camera app writes the photo (shared through the FileProvider). */
    fun cameraFile(context: Context): File {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        return File(dir, "photo.jpg")
    }

    /**
     * Copies a PDF chosen in the file picker into the cache: [PdfRenderer] needs a seekable
     * file, which cloud providers (e.g. Google Drive) don't always give.
     */
    fun copyPdf(context: Context, uri: Uri): File {
        val dir = File(context.cacheDir, "import").apply { mkdirs() }
        val target = File(dir, "document.pdf")
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $uri")
        input.use { stream ->
            target.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > ImportSizing.MAX_PDF_BYTES) throw PdfTooLargeException()
                    out.write(buffer, 0, read)
                }
            }
        }
        return target
    }
}

class PdfTooLargeException : IOException("PDF too large")

/** An open PDF document. Not thread-safe: use it from one thread at a time. */
class PdfDocument(file: File) : AutoCloseable {
    private val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer = try {
        PdfRenderer(descriptor)
    } catch (e: Exception) {
        descriptor.close()
        throw e
    }

    val pageCount: Int get() = renderer.pageCount

    /** Renders one page on a white background, its longest side [longSide] pixels. */
    fun render(index: Int, longSide: Int): Bitmap {
        renderer.openPage(ImportSizing.clampPage(index, pageCount)).use { page ->
            val (width, height) = ImportSizing.pdfPageSize(page.width, page.height, longSide)
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
            return bitmap
        }
    }

    override fun close() {
        renderer.close()
        descriptor.close()
    }
}
