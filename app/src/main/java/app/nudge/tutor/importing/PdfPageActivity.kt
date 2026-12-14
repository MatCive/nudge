package app.nudge.tutor.importing

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.nudge.tutor.R
import app.nudge.tutor.capture.CapturePreviewActivity
import app.nudge.tutor.capture.CaptureSource
import app.nudge.tutor.capture.CaptureStore
import app.nudge.tutor.ui.PdfPageScreen
import app.nudge.tutor.ui.theme.NudgeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Lets the student choose one page of a PDF (copied into the cache by the chat), then hands
 * it to the crop preview like a screen capture.
 */
class PdfPageActivity : ComponentActivity() {
    // PdfRenderer is not thread-safe: one page at a time, on one thread.
    private val pdfThread = Dispatchers.IO.limitedParallelism(1)
    private var document: PdfDocument? = null

    private var page by mutableIntStateOf(0)
    private var pageCount by mutableIntStateOf(0)
    private var preview by mutableStateOf<Bitmap?>(null)
    private var busy by mutableStateOf(true)
    private var renderJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        page = savedInstanceState?.getInt(KEY_PAGE) ?: 0
        setContent {
            NudgeTheme {
                PdfPageScreen(
                    page = page,
                    pageCount = pageCount,
                    preview = preview,
                    busy = busy,
                    onPrevious = { show(page - 1) },
                    onNext = { show(page + 1) },
                    onUse = ::usePage,
                    onCancel = ::finish,
                )
            }
        }
        lifecycleScope.launch {
            val opened = withContext(pdfThread) { runCatching { PdfDocument(file(this@PdfPageActivity)) }.getOrNull() }
            if (opened == null) {
                failed()
                return@launch
            }
            document = opened
            pageCount = opened.pageCount
            if (pageCount == 0) {
                failed()
                return@launch
            }
            show(page)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_PAGE, page)
    }

    private fun show(index: Int) {
        val doc = document ?: return
        page = ImportSizing.clampPage(index, pageCount)
        val wanted = page
        busy = true
        renderJob?.cancel()
        renderJob = lifecycleScope.launch {
            val bitmap = withContext(pdfThread) { runCatching { doc.render(wanted, ImportSizing.PDF_PREVIEW_LONG_SIDE) }.getOrNull() }
            if (wanted != page) return@launch
            preview = bitmap
            busy = false
            if (bitmap == null) failed()
        }
    }

    private fun usePage() {
        val doc = document ?: return
        if (busy) return
        busy = true
        val wanted = page
        lifecycleScope.launch {
            val bitmap = withContext(pdfThread) { runCatching { doc.render(wanted, ImportSizing.PDF_RENDER_LONG_SIDE) }.getOrNull() }
            if (bitmap == null) {
                busy = false
                failed()
                return@launch
            }
            CaptureStore.newCapture(bitmap, CaptureSource.PDF)
            startActivity(Intent(this@PdfPageActivity, CapturePreviewActivity::class.java))
            finish()
        }
    }

    private fun failed() {
        Toast.makeText(this, R.string.import_pdf_failed, Toast.LENGTH_LONG).show()
        finish()
    }

    override fun onDestroy() {
        val doc = document
        document = null
        if (doc != null) {
            // Close on the PDF thread, after any rendering in progress.
            CoroutineScope(pdfThread).launch { runCatching { doc.close() } }
        }
        super.onDestroy()
    }

    companion object {
        private const val KEY_PAGE = "page"

        fun file(context: Context): File = File(File(context.cacheDir, "import"), "document.pdf")
    }
}
