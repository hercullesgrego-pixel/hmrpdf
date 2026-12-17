package com.example.pdfsigner.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.pdfsigner.model.SavedSignature
import com.example.ui.theme.CobaltAccent
import com.example.ui.theme.EmeraldSave
import com.example.ui.theme.InkBlack
import com.example.ui.theme.InkBlue
import com.example.ui.theme.InkCrimson
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

private data class RawSignatureStroke(
    val points: List<Offset>,
    val colorArgb: Int,
    val strokeWidthPx: Float
)

@Composable
fun SignaturePadDialog(
    savedSignatures: List<SavedSignature>,
    onDismiss: () -> Unit,
    onInsertNewSignature: (Bitmap) -> Unit,
    onSelectSavedSignature: (SavedSignature) -> Unit,
    onDeleteSavedSignature: (SavedSignature) -> Unit
) {
    val strokes = remember { mutableStateListOf<RawSignatureStroke>() }
    val currentPoints = remember { mutableStateListOf<Offset>() }
    var selectedColorArgb by remember { mutableIntStateOf(InkBlack.toArgb()) }
    var strokeWidthPx by remember { mutableFloatStateOf(8f) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .widthIn(max = 520.dp)
                .testTag("signature_pad_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.signature_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("signature_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_close)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Drawing pad
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFFDFEFE))
                        .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                        .onSizeChanged { canvasSize = it }
                        .pointerInput(selectedColorArgb, strokeWidthPx) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    currentPoints.clear()
                                    currentPoints.add(start)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val clamped = Offset(
                                        x = change.position.x.coerceIn(0f, size.width.toFloat()),
                                        y = change.position.y.coerceIn(0f, size.height.toFloat())
                                    )
                                    currentPoints.add(clamped)
                                },
                                onDragEnd = {
                                    if (currentPoints.isNotEmpty()) {
                                        strokes.add(
                                            RawSignatureStroke(
                                                points = currentPoints.toList(),
                                                colorArgb = selectedColorArgb,
                                                strokeWidthPx = strokeWidthPx
                                            )
                                        )
                                        currentPoints.clear()
                                    }
                                },
                                onDragCancel = {
                                    currentPoints.clear()
                                }
                            )
                        }
                        .testTag("signature_canvas")
                ) {
                    // Baseline guide & hint
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val baselineY = size.height * 0.78f
                        drawLine(
                            color = Color(0xFFCBD5E1),
                            start = Offset(24.dp.toPx(), baselineY),
                            end = Offset(size.width - 24.dp.toPx(), baselineY),
                            strokeWidth = 1.5.dp.toPx()
                        )
                        // Subtle 'X' sign mark
                        val xCenter = 32.dp.toPx()
                        val xY = baselineY - 12.dp.toPx()
                        val arm = 5.dp.toPx()
                        drawLine(
                            color = Color(0xFF94A3B8),
                            start = Offset(xCenter - arm, xY - arm),
                            end = Offset(xCenter + arm, xY + arm),
                            strokeWidth = 1.5.dp.toPx()
                        )
                        drawLine(
                            color = Color(0xFF94A3B8),
                            start = Offset(xCenter + arm, xY - arm),
                            end = Offset(xCenter - arm, xY + arm),
                            strokeWidth = 1.5.dp.toPx()
                        )

                        // Committed strokes
                        strokes.forEach { stroke ->
                            drawRawStroke(stroke)
                        }
                        if (currentPoints.isNotEmpty()) {
                            drawRawStroke(
                                RawSignatureStroke(
                                    points = currentPoints,
                                    colorArgb = selectedColorArgb,
                                    strokeWidthPx = strokeWidthPx
                                )
                            )
                        }
                    }

                    if (strokes.isEmpty() && currentPoints.isEmpty()) {
                        Text(
                            text = stringResource(R.string.signature_sheet_hint),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFF94A3B8),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Ink color + thickness controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val inkOptions = listOf(
                            InkBlack to "Preto",
                            InkBlue to "Azul",
                            InkCrimson to "Vermelho"
                        )
                        inkOptions.forEach { (color, label) ->
                            val argb = color.toArgb()
                            val selected = selectedColorArgb == argb
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable { selectedColorArgb = argb }
                                    .testTag("sig_color_$label"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .background(color, CircleShape)
                                        .then(
                                            if (selected) Modifier.border(2.5.dp, CobaltAccent, CircleShape)
                                            else Modifier.border(1.dp, Color.Black.copy(alpha = 0.15f), CircleShape)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = label,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val thicknessOptions = listOf(
                            5f to stringResource(R.string.stroke_thin),
                            8f to stringResource(R.string.stroke_medium),
                            13f to stringResource(R.string.stroke_thick)
                        )
                        thicknessOptions.forEach { (widthVal, label) ->
                            FilterChip(
                                selected = strokeWidthPx == widthVal,
                                onClick = { strokeWidthPx = widthVal },
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            )
                        }
                    }
                }

                // Saved signatures section
                if (savedSignatures.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.signature_saved_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        savedSignatures.forEach { saved ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.White,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .width(126.dp)
                                    .height(58.dp)
                                    .clickable { onSelectSavedSignature(saved) }
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Image(
                                        bitmap = saved.bitmap.asImageBitmap(),
                                        contentDescription = stringResource(R.string.signature_saved_section),
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                    IconButton(
                                        onClick = { onDeleteSavedSignature(saved) },
                                        modifier = Modifier.align(Alignment.TopEnd)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = stringResource(R.string.cd_delete_annotation),
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            strokes.clear()
                            currentPoints.clear()
                        },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("signature_clear_button")
                    ) {
                        Text(text = stringResource(R.string.signature_clear))
                    }

                    Button(
                        onClick = {
                            val bmp = renderSignatureBitmap(strokes, canvasSize)
                            if (bmp != null) {
                                onInsertNewSignature(bmp)
                            }
                        },
                        enabled = strokes.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldSave,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(vertical = 12.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("signature_insert_button")
                    ) {
                        Text(text = stringResource(R.string.signature_insert))
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRawStroke(
    stroke: RawSignatureStroke
) {
    if (stroke.points.isEmpty()) return
    val color = Color(stroke.colorArgb)
    if (stroke.points.size == 1) {
        drawCircle(
            color = color,
            radius = stroke.strokeWidthPx / 2f,
            center = stroke.points.first()
        )
        return
    }
    val path = Path().apply {
        moveTo(stroke.points.first().x, stroke.points.first().y)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            quadraticTo(
                prev.x,
                prev.y,
                (prev.x + curr.x) * 0.5f,
                (prev.y + curr.y) * 0.5f
            )
        }
        lineTo(stroke.points.last().x, stroke.points.last().y)
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = stroke.strokeWidthPx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

/**
 * Renders the user's strokes into a high-DPI transparent Bitmap tightly cropped around
 * the signature bounds for crisp placement and export.
 */
private fun renderSignatureBitmap(
    strokes: List<RawSignatureStroke>,
    canvasSize: IntSize
): Bitmap? {
    if (strokes.isEmpty() || canvasSize.width <= 0 || canvasSize.height <= 0) return null

    var minX = Float.MAX_VALUE
    var minY = Float.MAX_VALUE
    var maxX = Float.MIN_VALUE
    var maxY = Float.MIN_VALUE
    var maxStrokeWidth = 8f

    for (stroke in strokes) {
        maxStrokeWidth = max(maxStrokeWidth, stroke.strokeWidthPx)
        for (pt in stroke.points) {
            minX = min(minX, pt.x)
            minY = min(minY, pt.y)
            maxX = max(maxX, pt.x)
            maxY = max(maxY, pt.y)
        }
    }

    if (minX > maxX || minY > maxY) return null

    val margin = maxStrokeWidth * 1.5f + 12f
    val cropLeft = (minX - margin).coerceAtLeast(0f)
    val cropTop = (minY - margin).coerceAtLeast(0f)
    val cropRight = (maxX + margin).coerceAtMost(canvasSize.width.toFloat())
    val cropBottom = (maxY + margin).coerceAtMost(canvasSize.height.toFloat())

    val cropWidth = max(48f, cropRight - cropLeft)
    val cropHeight = max(28f, cropBottom - cropTop)

    // Render at 2x resolution for ultra-sharp print/PDF export
    val scale = 2f
    val outWidth = ceil(cropWidth * scale).toInt().coerceIn(64, 1600)
    val outHeight = ceil(cropHeight * scale).toInt().coerceIn(40, 1000)

    val bitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    canvas.scale(scale, scale)
    canvas.translate(-floor(cropLeft), -floor(cropTop))

    val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        style = AndroidPaint.Style.STROKE
        strokeCap = AndroidPaint.Cap.ROUND
        strokeJoin = AndroidPaint.Join.ROUND
    }

    for (stroke in strokes) {
        if (stroke.points.isEmpty()) continue
        paint.color = stroke.colorArgb
        paint.strokeWidth = stroke.strokeWidthPx

        if (stroke.points.size == 1) {
            val pt = stroke.points.first()
            val dotPaint = AndroidPaint(paint).apply { style = AndroidPaint.Style.FILL }
            canvas.drawCircle(pt.x, pt.y, stroke.strokeWidthPx / 2f, dotPaint)
            continue
        }

        val path = AndroidPath()
        val first = stroke.points.first()
        path.moveTo(first.x, first.y)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            path.quadTo(
                prev.x,
                prev.y,
                (prev.x + curr.x) * 0.5f,
                (prev.y + curr.y) * 0.5f
            )
        }
        val last = stroke.points.last()
        path.lineTo(last.x, last.y)
        canvas.drawPath(path, paint)
    }

    return bitmap
}
