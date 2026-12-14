package app.nudge.tutor.capture

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import app.nudge.tutor.overlay.StudySession
import app.nudge.tutor.tutor.ChatActivity
import app.nudge.tutor.tutor.ChatStore
import app.nudge.tutor.ui.CapturePreviewScreen
import app.nudge.tutor.ui.theme.NudgeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shows the screen that was just captured. The student can select one part of it (e.g. one
 * exercise), keep the whole screen, or retake; then sees exactly what the tutor will receive.
 * All state lives in [CaptureStore], so a rotation keeps the selection.
 */
class CapturePreviewActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val capture by CaptureStore.capture.collectAsState()
            val crop by CaptureStore.crop.collectAsState()
            val stage by CaptureStore.stage.collectAsState()

            // Nothing to show (e.g. the study session ended): close.
            LaunchedEffect(capture) { if (capture == null) finish() }

            NudgeTheme {
                capture?.let { current ->
                    CapturePreviewScreen(
                        bitmap = current.bitmap,
                        crop = crop,
                        stage = stage,
                        fromScreen = current.source == CaptureSource.SCREEN,
                        onDrag = CaptureStore::dragCrop,
                        onWholeScreen = CaptureStore::resetCrop,
                        onRetake = {
                            // Screen: capture again. Photo, image or PDF: back to the chat, where
                            // the student can choose again.
                            if (current.source == CaptureSource.SCREEN) {
                                StudySession.retake(this)
                            } else {
                                CaptureStore.clear()
                            }
                            finish()
                        },
                        onUse = { prepare(current, crop) },
                        onEditAgain = { CaptureStore.setStage(PreviewStage.Editing) },
                        onAsk = { image -> askTutor(image) },
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        CaptureStore.setPreviewOpen(true)
    }

    override fun onStop() {
        CaptureStore.setPreviewOpen(false)
        super.onStop()
    }

    /** Hands the prepared image to the chat and opens it. */
    private fun askTutor(image: PreparedImage) {
        val jpeg = runCatching { image.file.readBytes() }.getOrNull() ?: return
        ChatStore.attach(jpeg, image.bitmap)
        CaptureStore.clear()
        ChatActivity.open(this)
        finish()
    }

    private fun prepare(capture: Capture, crop: CropRect) {
        if (CaptureStore.stage.value != PreviewStage.Editing) return
        CaptureStore.setStage(PreviewStage.Preparing)
        val appContext = applicationContext
        lifecycleScope.launch {
            val prepared = withContext(Dispatchers.Default) {
                runCatching { CaptureStore.prepare(appContext, capture.bitmap, crop) }.getOrNull()
            }
            // A new capture may have arrived meanwhile: only show the result for this one.
            if (CaptureStore.capture.value?.id != capture.id) return@launch
            CaptureStore.setStage(if (prepared != null) PreviewStage.Ready(prepared) else PreviewStage.Editing)
        }
    }
}
