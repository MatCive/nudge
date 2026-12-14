package app.nudge.tutor.capture

import android.content.Context
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.ByteArrayOutputStream
import java.io.File

/** Where an image came from: decides what "Retake" does and the wording of the preview. */
enum class CaptureSource { SCREEN, CAMERA, IMAGE, PDF }

/** An image at full resolution, as taken or imported. [id] changes with every capture. */
class Capture(val id: Long, val bitmap: Bitmap, val source: CaptureSource = CaptureSource.SCREEN)

/** The image that will be sent to the tutor: cropped, scaled down and JPEG-compressed. */
class PreparedImage(val file: File, val width: Int, val height: Int, val sizeBytes: Int, val bitmap: Bitmap)

sealed interface PreviewStage {
    /** The student chooses what to send (crop). */
    data object Editing : PreviewStage

    /** Cropping and compressing. */
    data object Preparing : PreviewStage

    /** Shows exactly what the tutor will receive. */
    class Ready(val image: PreparedImage) : PreviewStage
}

/**
 * In-memory state shared by the overlay service and the preview screen. Living outside the
 * activity, it survives rotation and lets the service know whether the preview is on screen.
 */
object CaptureStore {
    private val mutableCapture = MutableStateFlow<Capture?>(null)
    val capture: StateFlow<Capture?> = mutableCapture.asStateFlow()

    private val mutableCrop = MutableStateFlow(CropRect.FULL)
    val crop: StateFlow<CropRect> = mutableCrop.asStateFlow()

    private val mutableStage = MutableStateFlow<PreviewStage>(PreviewStage.Editing)
    val stage: StateFlow<PreviewStage> = mutableStage.asStateFlow()

    private val mutablePreviewOpen = MutableStateFlow(false)

    /** True while the preview screen is in front: the floating button stays out of the way. */
    val previewOpen: StateFlow<Boolean> = mutablePreviewOpen.asStateFlow()

    private var nextId = 1L

    fun newCapture(bitmap: Bitmap, source: CaptureSource = CaptureSource.SCREEN) {
        mutableCrop.value = CropRect.FULL
        mutableStage.value = PreviewStage.Editing
        mutableCapture.value = Capture(nextId++, bitmap, source)
    }

    fun clear() {
        mutableCapture.value = null
        mutableCrop.value = CropRect.FULL
        mutableStage.value = PreviewStage.Editing
    }

    fun dragCrop(handle: CropHandle, dx: Float, dy: Float) = mutableCrop.update { it.drag(handle, dx, dy) }

    fun resetCrop() {
        mutableCrop.value = CropRect.FULL
    }

    fun setStage(stage: PreviewStage) {
        mutableStage.value = stage
    }

    fun setPreviewOpen(open: Boolean) {
        mutablePreviewOpen.value = open
    }

    /**
     * Crops [bitmap] to [crop], scales it to at most [ImageSizing.MAX_LONG_SIDE] and saves it as
     * JPEG in the cache folder, ready for the tutor (phase 3). Slow: call off the main thread.
     */
    fun prepare(context: Context, bitmap: Bitmap, crop: CropRect): PreparedImage {
        val rect = crop.toPixels(bitmap.width, bitmap.height)
        val cropped = Bitmap.createBitmap(bitmap, rect.left, rect.top, rect.width, rect.height)
        val (width, height) = ImageSizing.fitWithin(rect.width, rect.height)
        val scaled = if (width == rect.width && height == rect.height) {
            cropped
        } else {
            Bitmap.createScaledBitmap(cropped, width, height, true)
        }
        val bytes = ByteArrayOutputStream().use {
            scaled.compress(Bitmap.CompressFormat.JPEG, ImageSizing.JPEG_QUALITY, it)
            it.toByteArray()
        }
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "capture.jpg").apply { writeBytes(bytes) }
        return PreparedImage(file, width, height, bytes.size, scaled)
    }
}
