package app.nudge.tutor.capture

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import java.nio.ByteBuffer

/**
 * One screen-capture session: a [MediaProjection] (the user's consent), a virtual display that
 * mirrors the screen (or the single app the user chose) and an [ImageReader] that always keeps
 * the most recent frame. Taking a capture just copies that frame, so the user is asked for
 * consent once per study session, not once per capture.
 *
 * Since Android 14 a projection can create only one virtual display; on rotation the display
 * and reader are resized instead. The projection ends when the user stops sharing (status bar
 * chip), when the screen locks (Android 15+) or when another app starts sharing: [onStopped]
 * is then called on the main thread and this object cannot be used again.
 *
 * @param context a context whose window metrics describe the screen (the overlay window context).
 */
class ScreenCapturer(
    private val context: Context,
    private val onStopped: () -> Unit,
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val imageThread = HandlerThread("nudge-capture").apply { start() }
    private val imageHandler = Handler(imageThread.looper)

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null

    @Volatile
    private var reader: ImageReader? = null

    /** Most recent frame, kept open so a capture works even if the screen has not changed. */
    private val frameLock = Any()
    private var latestFrame: Image? = null

    /** Size of the captured content reported by Android 14+, e.g. the single app chosen. */
    private var contentSize: Pair<Int, Int>? = null

    /**
     * False when the user shared a single app (Android 14+) and that app is not on screen:
     * a capture would show an old frame of it instead of what the student is looking at.
     */
    @Volatile
    var capturedContentVisible: Boolean = true
        private set

    val isActive: Boolean get() = projection != null

    private val callback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "Screen sharing stopped by the system or the user")
            release()
            onStopped()
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width <= 0 || height <= 0) return
            contentSize = width to height
            resizeTo(width, height)
        }

        override fun onCapturedContentVisibilityChanged(isVisible: Boolean) {
            capturedContentVisible = isVisible
        }
    }

    /**
     * Starts capturing with the consent returned by the system dialog. The caller must already be
     * a foreground service of type mediaProjection. Returns false if Android refused.
     */
    fun start(resultCode: Int, data: Intent): Boolean {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        val newProjection = try {
            manager.getMediaProjection(resultCode, data)
        } catch (e: RuntimeException) {
            Log.w(TAG, "getMediaProjection failed", e)
            null
        } ?: return false

        // Must be registered before createVirtualDisplay (Android 14+).
        newProjection.registerCallback(callback, mainHandler)
        projection = newProjection

        val (width, height) = screenSize()
        val newReader = newReader(width, height)
        reader = newReader
        virtualDisplay = try {
            newProjection.createVirtualDisplay(
                "nudge-capture",
                width,
                height,
                densityDpi(),
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                newReader.surface,
                null,
                null,
            )
        } catch (e: RuntimeException) {
            Log.w(TAG, "createVirtualDisplay failed", e)
            null
        }
        if (virtualDisplay == null) {
            stop()
            return false
        }
        capturedContentVisible = true
        return true
    }

    /** Ends the session on our side (e.g. the study session is over). [onStopped] is not called. */
    fun stop() {
        val current = projection
        current?.unregisterCallback(callback)
        release()
        runCatching { current?.stop() }
    }

    /** Call when the screen configuration changed (rotation) so captures match the new size. */
    fun onScreenChanged() {
        // On Android 14+ onCapturedContentResize reports the exact size, also for single-app sharing.
        if (contentSize != null) return
        val (width, height) = screenSize()
        resizeTo(width, height)
    }

    /** Copies the latest frame into a bitmap, or returns null if no frame has arrived yet. */
    fun latestBitmap(): Bitmap? = synchronized(frameLock) {
        val frame = latestFrame ?: return null
        try {
            frame.toBitmap()
        } catch (e: RuntimeException) {
            Log.w(TAG, "Could not read the frame", e)
            null
        }
    }

    private fun release() {
        virtualDisplay?.release()
        virtualDisplay = null
        val oldReader = reader
        reader = null
        clearFrame()
        imageHandler.post { oldReader?.close() }
        imageThread.quitSafely()
        projection = null
    }

    private fun resizeTo(width: Int, height: Int) {
        val display = virtualDisplay ?: return
        val oldReader = reader
        if (oldReader != null && oldReader.width == width && oldReader.height == height) return
        val newReader = newReader(width, height)
        reader = newReader
        display.resize(width, height, densityDpi())
        display.surface = newReader.surface
        clearFrame()
        imageHandler.post { oldReader?.close() }
    }

    private fun newReader(width: Int, height: Int): ImageReader =
        ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, MAX_IMAGES).apply {
            setOnImageAvailableListener({ source ->
                val image = try {
                    source.acquireLatestImage()
                } catch (e: IllegalStateException) {
                    null
                } ?: return@setOnImageAvailableListener
                synchronized(frameLock) {
                    if (source !== reader) {
                        image.close()
                    } else {
                        latestFrame?.close()
                        latestFrame = image
                    }
                }
            }, imageHandler)
        }

    private fun clearFrame() = synchronized(frameLock) {
        latestFrame?.close()
        latestFrame = null
    }

    /** Full size of the screen in pixels, as currently rotated. */
    private fun screenSize(): Pair<Int, Int> {
        val windowManager = context.getSystemService(WindowManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            return bounds.width() to bounds.height()
        }
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        return metrics.widthPixels to metrics.heightPixels
    }

    private fun densityDpi(): Int = context.resources.configuration.densityDpi

    companion object {
        private const val TAG = "ScreenCapturer"

        /** One frame kept by us, one being acquired, one spare. */
        private const val MAX_IMAGES = 3
    }
}

/** Copies an RGBA_8888 [Image] into a bitmap of the same size, skipping the row padding. */
private fun Image.toBitmap(): Bitmap {
    val plane = planes[0]
    val source = plane.buffer.duplicate().apply { rewind() }
    val rowStride = plane.rowStride
    val paddedWidth = rowStride / plane.pixelStride
    // The last row of the buffer may be shorter than rowStride: copy into a full-size buffer.
    val padded = ByteBuffer.allocateDirect(rowStride * height)
    source.limit(minOf(source.limit(), padded.capacity()))
    padded.put(source)
    padded.rewind()
    val full = Bitmap.createBitmap(paddedWidth, height, Bitmap.Config.ARGB_8888)
    full.copyPixelsFromBuffer(padded)
    if (paddedWidth == width) return full
    return Bitmap.createBitmap(full, 0, 0, width, height).also { full.recycle() }
}
