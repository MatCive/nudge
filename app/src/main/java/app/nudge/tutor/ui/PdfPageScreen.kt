package app.nudge.tutor.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.nudge.tutor.R

/** Choose one page of a PDF to show the tutor. */
@Composable
fun PdfPageScreen(
    page: Int,
    pageCount: Int,
    preview: Bitmap?,
    busy: Boolean,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onUse: () -> Unit,
    onCancel: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.import_pdf_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                stringResource(R.string.import_pdf_hint),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 4.dp),
            )
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (preview != null) {
                    Image(
                        bitmap = preview.asImageBitmap(),
                        contentDescription = stringResource(R.string.import_pdf_page, page + 1, pageCount),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (busy) CircularProgressIndicator()
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(onClick = onPrevious, enabled = page > 0, modifier = Modifier.heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.import_pdf_previous))
                }
                Text(
                    if (pageCount > 0) stringResource(R.string.import_pdf_page, page + 1, pageCount) else "",
                    style = MaterialTheme.typography.titleMedium,
                )
                OutlinedButton(onClick = onNext, enabled = page < pageCount - 1, modifier = Modifier.heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.import_pdf_next))
                }
            }
            Row(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                TextButton(onClick = onCancel, modifier = Modifier.heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.panel_cancel))
                }
                Button(onClick = onUse, enabled = !busy && preview != null, modifier = Modifier.heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.import_pdf_use))
                }
            }
        }
    }
}
