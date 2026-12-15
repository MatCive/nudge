package app.nudge.tutor.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.nudge.tutor.R
import app.nudge.tutor.capture.CropHandle
import app.nudge.tutor.capture.CropRect
import app.nudge.tutor.capture.PreparedImage
import app.nudge.tutor.capture.PreviewStage
import kotlin.math.min
import kotlin.math.roundToInt

/** Preview of a capture: choose the part to send (crop), then see the final image. */
@Composable
fun CapturePreviewScreen(
    bitmap: Bitmap,
    crop: CropRect,
    stage: PreviewStage,
    /** False for a photo, an imported image or a PDF page. */
    fromScreen: Boolean,
    onDrag: (CropHandle, Float, Float) -> Unit,
    onWholeScreen: () -> Unit,
    onRetake: () -> Unit,
    onUse: () -> Unit,
    onEditAgain: () -> Unit,
    onAsk: (PreparedImage) -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (stage) {
                is PreviewStage.Ready -> {
                    Header(
                        title = stringResource(R.string.preview_ready_title),
                        hint = stringResource(
                            R.string.preview_ready_hint,
                            stage.image.width,
                            stage.image.height,
                            (stage.image.sizeBytes + 1023) / 1024,
                        ),
                    )
                    val result = remember(stage.image) { stage.image.bitmap.asImageBitmap() }
                    Image(
                        bitmap = result,
                        contentDescription = stringResource(R.string.preview_ready_title),
                        contentScale = ContentScale.Fit,
                        filterQuality = FilterQuality.Medium,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                    )
                    ButtonRow {
                        OutlinedButton(onClick = onEditAgain, modifier = buttonSize) {
                            Text(stringResource(R.string.preview_edit_again))
                        }
                        Button(onClick = { onAsk(stage.image) }, modifier = buttonSize) {
                            Text(stringResource(R.string.preview_ask))
                        }
                    }
                }

                else -> {
                    val preparing = stage is PreviewStage.Preparing
                    Header(
                        title = stringResource(R.string.preview_title),
                        hint = stringResource(if (fromScreen) R.string.preview_hint else R.string.preview_hint_image),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CropEditor(bitmap = bitmap, crop = crop, onDrag = onDrag, enabled = !preparing)
                        if (preparing) CircularProgressIndicator()
                    }
                    ButtonRow {
                        OutlinedButton(onClick = onRetake, enabled = !preparing, modifier = buttonSize) {
                            Text(stringResource(if (fromScreen) R.string.preview_retake else R.string.preview_cancel))
                        }
                        TextButton(onClick = onWholeScreen, enabled = !preparing && !crop.isFull, modifier = buttonSize) {
                            Text(stringResource(if (fromScreen) R.string.preview_whole_screen else R.string.preview_whole_image))
                        }
                        Button(onClick = onUse, enabled = !preparing, modifier = buttonSize) {
                            Text(stringResource(R.string.preview_use))
                        }
                    }
                }
            }
        }
    }
}

private val buttonSize = Modifier.heightIn(min = 56.dp)

@Composable
private fun Header(title: String, hint: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = hint,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun ButtonRow(content: @Composable () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/**
 * The capture with a selection rectangle on top. Drag a corner to resize it, drag inside it to
 * move it. Outside the selection the image is dimmed.
 */
@Composable
private fun CropEditor(
    bitmap: Bitmap,
    crop: CropRect,
    onDrag: (CropHandle, Float, Float) -> Unit,
    enabled: Boolean,
) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val density = LocalDensity.current
    val touchRadius = with(density) { 36.dp.toPx() }
    val handleRadius = with(density) { 10.dp.toPx() }
    val stroke = with(density) { 2.dp.toPx() }
    val handleColor = MaterialTheme.colorScheme.primary
    val currentCrop by rememberUpdatedState(crop)
    val currentEnabled by rememberUpdatedState(enabled)

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val boxWidth = constraints.maxWidth.toFloat()
        val boxHeight = constraints.maxHeight.toFloat()
        val scale = min(boxWidth / bitmap.width, boxHeight / bitmap.height)
        val imageWidth = bitmap.width * scale
        val imageHeight = bitmap.height * scale
        val offsetX = (boxWidth - imageWidth) / 2
        val offsetY = (boxHeight - imageHeight) / 2

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(imageWidth, imageHeight, offsetX, offsetY) {
                    var handle: CropHandle? = null
                    detectDragGestures(
                        onDragStart = { start ->
                            handle = if (!currentEnabled) {
                                null
                            } else {
                                currentCrop.hitTest(
                                    x = (start.x - offsetX) / imageWidth,
                                    y = (start.y - offsetY) / imageHeight,
                                    touchX = touchRadius / imageWidth,
                                    touchY = touchRadius / imageHeight,
                                )
                            }
                        },
                        onDragEnd = { handle = null },
                        onDragCancel = { handle = null },
                        onDrag = { change, amount ->
                            val active = handle ?: return@detectDragGestures
                            change.consume()
                            onDrag(active, amount.x / imageWidth, amount.y / imageHeight)
                        },
                    )
                },
        ) {
            drawImage(
                image = image,
                dstOffset = IntOffset(offsetX.roundToInt(), offsetY.roundToInt()),
                dstSize = IntSize(imageWidth.roundToInt(), imageHeight.roundToInt()),
                filterQuality = FilterQuality.Medium,
            )
            val left = offsetX + crop.left * imageWidth
            val top = offsetY + crop.top * imageHeight
            val right = offsetX + crop.right * imageWidth
            val bottom = offsetY + crop.bottom * imageHeight
            val imageRight = offsetX + imageWidth
            val imageBottom = offsetY + imageHeight
            val dim = Color.Black.copy(alpha = 0.55f)
            // Dim the four bands around the selection.
            drawRect(dim, Offset(offsetX, offsetY), Size(imageWidth, top - offsetY))
            drawRect(dim, Offset(offsetX, bottom), Size(imageWidth, imageBottom - bottom))
            drawRect(dim, Offset(offsetX, top), Size(left - offsetX, bottom - top))
            drawRect(dim, Offset(right, top), Size(imageRight - right, bottom - top))
            drawRect(Color.White, Offset(left, top), Size(right - left, bottom - top), style = Stroke(stroke))
            for (corner in listOf(Offset(left, top), Offset(right, top), Offset(left, bottom), Offset(right, bottom))) {
                drawCircle(Color.White, handleRadius + stroke, corner)
                drawCircle(handleColor, handleRadius, corner)
            }
        }
    }
}
