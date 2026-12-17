package com.example.pdfsigner.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.pdfsigner.model.DrawingStroke
import com.example.pdfsigner.model.EditorMode
import com.example.pdfsigner.model.NormalizedPoint
import com.example.pdfsigner.model.PageAnnotations
import com.example.pdfsigner.model.RenderedPage
import com.example.pdfsigner.model.SelectedAnnotation
import com.example.pdfsigner.model.SignatureAnnotation
import com.example.pdfsigner.model.StickyNoteAnnotation
import com.example.pdfsigner.model.StrokeKind
import com.example.pdfsigner.model.TextAnnotation
import com.example.ui.theme.CobaltAccent
import com.example.ui.theme.DangerRed
import kotlin.math.max
import kotlin.math.roundToInt

private fun EditorMode.isStrokeDrawingMode(): Boolean = when (this) {
    EditorMode.DRAW,
    EditorMode.PEN,
    EditorMode.HIGHLIGHTER,
    EditorMode.UNDERLINE,
    EditorMode.STRIKETHROUGH -> true
    else -> false
}

@Composable
fun PdfEditorCanvas(
    renderedPage: RenderedPage,
    annotations: PageAnnotations,
    editorMode: EditorMode,
    selectedAnnotation: SelectedAnnotation?,
    drawColorArgb: Int,
    drawStrokeWidthFraction: Float,
    isHighlighter: Boolean,
    zoomResetTrigger: Int,
    pageRotationDegrees: Float = 0f,
    onScaleChanged: (Float) -> Unit,
    onSelectAnnotation: (SelectedAnnotation?) -> Unit,
    onTapToAddText: (Float, Float) -> Unit,
    onEditText: (TextAnnotation) -> Unit,
    onTapToAddNote: (Float, Float, Boolean) -> Unit = { _, _, _ -> },
    onEditNote: (StickyNoteAnnotation) -> Unit = {},
    onEraseAt: (Float, Float) -> Unit = { _, _ -> },
    onAddStroke: (DrawingStroke) -> Unit,
    onBeginTransform: () -> Unit,
    onMoveSignature: (String, Float, Float) -> Unit,
    onResizeSignature: (String, Float) -> Unit,
    onMoveText: (String, Float, Float) -> Unit,
    onDeleteSelected: () -> Unit,
    modifier: Modifier = Modifier
) {
    var scale by remember(renderedPage.pageIndex) { mutableFloatStateOf(1f) }
    var panOffset by remember(renderedPage.pageIndex) { mutableStateOf(Offset.Zero) }
    val activeStrokePoints = remember { mutableStateListOf<NormalizedPoint>() }

    LaunchedEffect(zoomResetTrigger, renderedPage.pageIndex) {
        scale = 1f
        panOffset = Offset.Zero
        onScaleChanged(1f)
    }

    val activeStrokeKind = when (editorMode) {
        EditorMode.HIGHLIGHTER -> StrokeKind.HIGHLIGHTER
        EditorMode.UNDERLINE -> StrokeKind.UNDERLINE
        EditorMode.STRIKETHROUGH -> StrokeKind.STRIKETHROUGH
        else -> if (isHighlighter) StrokeKind.HIGHLIGHTER else StrokeKind.PEN
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .testTag("pdf_editor_canvas"),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val horizontalPaddingPx = with(density) { 24.dp.toPx() }
        val verticalPaddingPx = with(density) { 72.dp.toPx() }
        val availWidthPx = (constraints.maxWidth - horizontalPaddingPx).coerceAtLeast(100f)
        val availHeightPx = (constraints.maxHeight - verticalPaddingPx).coerceAtLeast(100f)

        val pageAspect = renderedPage.pdfWidthPt.toFloat() /
            renderedPage.pdfHeightPt.toFloat().coerceAtLeast(1f)
        val viewportAspect = availWidthPx / availHeightPx

        val basePageWidthPx = if (viewportAspect > pageAspect) {
            availHeightPx * pageAspect
        } else {
            availWidthPx
        }
        val basePageHeightPx = basePageWidthPx / pageAspect
        val basePageWidthDp = with(density) { basePageWidthPx.toDp() }
        val basePageHeightDp = with(density) { basePageHeightPx.toDp() }

        fun clampPan(raw: Offset, targetScale: Float): Offset {
            val maxPanX = max(0f, (basePageWidthPx * targetScale - constraints.maxWidth * 0.75f) / 2f)
            val maxPanY = max(0f, (basePageHeightPx * targetScale - constraints.maxHeight * 0.75f) / 2f)
            return Offset(
                x = raw.x.coerceIn(-maxPanX, maxPanX),
                y = raw.y.coerceIn(-maxPanY, maxPanY)
            )
        }

        // Outer viewport handles pinch-to-zoom and pan whenever not actively drawing or erasing
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(editorMode, basePageWidthPx, basePageHeightPx) {
                    if (!editorMode.isStrokeDrawingMode() && editorMode != EditorMode.ERASER) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            val updatedPan = if (newScale <= 1.01f) {
                                Offset.Zero
                            } else {
                                clampPan(panOffset + pan, newScale)
                            }
                            scale = newScale
                            panOffset = updatedPan
                            onScaleChanged(newScale)
                        }
                    }
                }
                .pointerInput(editorMode) {
                    detectTapGestures(
                        onTap = {
                            if (editorMode != EditorMode.ADD_TEXT &&
                                editorMode != EditorMode.FILL_FORM &&
                                editorMode != EditorMode.COMMENT &&
                                editorMode != EditorMode.STICKY_NOTE
                            ) {
                                onSelectAnnotation(null)
                            }
                        },
                        onDoubleTap = {
                            if (editorMode == EditorMode.READ) {
                                val nextScale = if (scale > 1.3f) 1f else 2f
                                scale = nextScale
                                panOffset = if (nextScale == 1f) Offset.Zero else panOffset
                                onScaleChanged(nextScale)
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            // Transformed PDF sheet container
            Box(
                modifier = Modifier
                    .graphicsLayer {
                        translationX = panOffset.x
                        translationY = panOffset.y
                        scaleX = scale
                        scaleY = scale
                        rotationZ = pageRotationDegrees
                    }
                    .size(width = basePageWidthDp, height = basePageHeightDp)
                    .shadow(
                        elevation = 10.dp,
                        shape = RoundedCornerShape(3.dp),
                        ambientColor = Color.Black.copy(alpha = 0.25f),
                        spotColor = Color.Black.copy(alpha = 0.28f)
                    )
                    .background(Color.White)
            ) {
                // 1. Rendered PDF page bitmap
                Image(
                    bitmap = renderedPage.bitmap.asImageBitmap(),
                    contentDescription = stringResource(
                        R.string.page_indicator_format,
                        renderedPage.pageIndex + 1,
                        renderedPage.pageIndex + 1
                    ),
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )

                // 2. Active gesture layer per editor mode
                val pageGestureModifier = when {
                    editorMode.isStrokeDrawingMode() -> Modifier.pointerInput(
                        editorMode,
                        drawColorArgb,
                        drawStrokeWidthFraction,
                        isHighlighter,
                        basePageWidthPx,
                        basePageHeightPx
                    ) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                activeStrokePoints.clear()
                                activeStrokePoints.add(
                                    NormalizedPoint(
                                        x = (startOffset.x / basePageWidthPx).coerceIn(0f, 1f),
                                        y = (startOffset.y / basePageHeightPx).coerceIn(0f, 1f)
                                    )
                                )
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val pos = change.position
                                val nx = (pos.x / basePageWidthPx).coerceIn(0f, 1f)
                                val ny = if (activeStrokeKind == StrokeKind.UNDERLINE || activeStrokeKind == StrokeKind.STRIKETHROUGH) {
                                    activeStrokePoints.firstOrNull()?.y ?: (pos.y / basePageHeightPx).coerceIn(0f, 1f)
                                } else {
                                    (pos.y / basePageHeightPx).coerceIn(0f, 1f)
                                }
                                activeStrokePoints.add(NormalizedPoint(nx, ny))
                            },
                            onDragEnd = {
                                if (activeStrokePoints.isNotEmpty()) {
                                    onAddStroke(
                                        DrawingStroke(
                                            points = activeStrokePoints.toList(),
                                            colorArgb = drawColorArgb,
                                            strokeWidthFraction = drawStrokeWidthFraction,
                                            isHighlighter = isHighlighter || activeStrokeKind == StrokeKind.HIGHLIGHTER,
                                            kind = activeStrokeKind
                                        )
                                    )
                                    activeStrokePoints.clear()
                                }
                            },
                            onDragCancel = {
                                activeStrokePoints.clear()
                            }
                        )
                    }

                    editorMode == EditorMode.ERASER -> Modifier.pointerInput(basePageWidthPx, basePageHeightPx) {
                        detectTapGestures(
                            onTap = { tapOffset ->
                                val nx = (tapOffset.x / basePageWidthPx).coerceIn(0f, 1f)
                                val ny = (tapOffset.y / basePageHeightPx).coerceIn(0f, 1f)
                                onEraseAt(nx, ny)
                            }
                        )
                    }

                    editorMode == EditorMode.ADD_TEXT || editorMode == EditorMode.FILL_FORM -> Modifier.pointerInput(
                        editorMode,
                        basePageWidthPx,
                        basePageHeightPx
                    ) {
                        detectTapGestures(
                            onTap = { tapOffset ->
                                val nx = (tapOffset.x / basePageWidthPx).coerceIn(0.03f, 0.85f)
                                val ny = (tapOffset.y / basePageHeightPx).coerceIn(0.03f, 0.92f)
                                onTapToAddText(nx, ny)
                            }
                        )
                    }

                    editorMode == EditorMode.COMMENT || editorMode == EditorMode.STICKY_NOTE -> Modifier.pointerInput(
                        editorMode,
                        basePageWidthPx,
                        basePageHeightPx
                    ) {
                        detectTapGestures(
                            onTap = { tapOffset ->
                                val nx = (tapOffset.x / basePageWidthPx).coerceIn(0.03f, 0.90f)
                                val ny = (tapOffset.y / basePageHeightPx).coerceIn(0.03f, 0.90f)
                                onTapToAddNote(nx, ny, editorMode == EditorMode.COMMENT)
                            }
                        )
                    }

                    else -> Modifier
                }

                // 3. Freehand strokes vector canvas
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .then(pageGestureModifier)
                ) {
                    annotations.strokes.forEach { stroke ->
                        drawNormalizedStroke(stroke)
                    }
                    if (activeStrokePoints.isNotEmpty()) {
                        drawNormalizedStroke(
                            DrawingStroke(
                                points = activeStrokePoints,
                                colorArgb = drawColorArgb,
                                strokeWidthFraction = drawStrokeWidthFraction,
                                isHighlighter = isHighlighter || activeStrokeKind == StrokeKind.HIGHLIGHTER,
                                kind = activeStrokeKind
                            )
                        )
                    }
                }

                // 4. Interactive Signature Overlays
                val overlaysInteractive = !editorMode.isStrokeDrawingMode() && editorMode != EditorMode.ERASER
                annotations.signatures.forEach { signature ->
                    val isSelected = selectedAnnotation is SelectedAnnotation.Signature &&
                        selectedAnnotation.id == signature.id
                    SignatureOverlayItem(
                        signature = signature,
                        pageWidthPx = basePageWidthPx,
                        pageHeightPx = basePageHeightPx,
                        isSelected = isSelected,
                        interactive = overlaysInteractive,
                        onSelect = {
                            onSelectAnnotation(SelectedAnnotation.Signature(signature.id))
                        },
                        onBeginTransform = onBeginTransform,
                        onMove = { dx, dy -> onMoveSignature(signature.id, dx, dy) },
                        onResize = { dw -> onResizeSignature(signature.id, dw) },
                        onDelete = onDeleteSelected
                    )
                }

                // 5. Interactive Text Overlays
                annotations.texts.forEach { textAnnotation ->
                    val isSelected = selectedAnnotation is SelectedAnnotation.Text &&
                        selectedAnnotation.id == textAnnotation.id
                    TextOverlayItem(
                        annotation = textAnnotation,
                        pageWidthPx = basePageWidthPx,
                        pageHeightPx = basePageHeightPx,
                        pdfWidthPt = renderedPage.pdfWidthPt,
                        isSelected = isSelected,
                        interactive = overlaysInteractive,
                        onSelect = {
                            onSelectAnnotation(SelectedAnnotation.Text(textAnnotation.id))
                        },
                        onEdit = { onEditText(textAnnotation) },
                        onBeginTransform = onBeginTransform,
                        onMove = { dx, dy -> onMoveText(textAnnotation.id, dx, dy) },
                        onDelete = onDeleteSelected
                    )
                }

                // 6. Sticky Notes & Comments Badges
                annotations.notes.forEach { note ->
                    val xPx = (note.xFraction * basePageWidthPx).roundToInt()
                    val yPx = (note.yFraction * basePageHeightPx).roundToInt()
                    IconButton(
                        onClick = { onEditNote(note) },
                        modifier = Modifier.offset { IntOffset(xPx - 14, yPx - 14) }
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(note.colorArgb),
                            shadowElevation = 4.dp
                        ) {
                            Icon(
                                imageVector = if (note.isComment) Icons.AutoMirrored.Filled.Comment else Icons.AutoMirrored.Filled.StickyNote2,
                                contentDescription = note.content,
                                tint = Color(0xFF1E293B),
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

fun DrawScope.drawNormalizedStroke(stroke: DrawingStroke) {
    if (stroke.points.isEmpty()) return
    val color = Color(stroke.colorArgb)
    val strokePx = max(2f, stroke.strokeWidthFraction * size.width)

    if (stroke.kind == StrokeKind.UNDERLINE || stroke.kind == StrokeKind.STRIKETHROUGH) {
        val first = stroke.points.first()
        val last = stroke.points.last()
        drawLine(
            color = color,
            start = Offset(first.x * size.width, first.y * size.height),
            end = Offset(last.x * size.width, first.y * size.height),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
        return
    }

    if (stroke.points.size == 1) {
        val p = stroke.points.first()
        drawCircle(
            color = color,
            radius = strokePx / 2f,
            center = Offset(p.x * size.width, p.y * size.height)
        )
        return
    }

    val path = Path().apply {
        val first = stroke.points.first()
        moveTo(first.x * size.width, first.y * size.height)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            val midX = (prev.x + curr.x) * 0.5f * size.width
            val midY = (prev.y + curr.y) * 0.5f * size.height
            quadraticTo(prev.x * size.width, prev.y * size.height, midX, midY)
        }
        val last = stroke.points.last()
        lineTo(last.x * size.width, last.y * size.height)
    }

    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokePx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )
    )
}

@Composable
private fun SignatureOverlayItem(
    signature: SignatureAnnotation,
    pageWidthPx: Float,
    pageHeightPx: Float,
    isSelected: Boolean,
    interactive: Boolean,
    onSelect: () -> Unit,
    onBeginTransform: () -> Unit,
    onMove: (Float, Float) -> Unit,
    onResize: (Float) -> Unit,
    onDelete: () -> Unit
) {
    val density = LocalDensity.current
    val xPx = (signature.xFraction * pageWidthPx).roundToInt()
    val yPx = (signature.yFraction * pageHeightPx).roundToInt()
    val widthDp = with(density) { (signature.widthFraction * pageWidthPx).toDp() }
    val heightDp = with(density) { (signature.heightFraction * pageHeightPx).toDp() }

    Box(
        modifier = Modifier
            .offset { IntOffset(xPx, yPx) }
            .size(width = widthDp, height = heightDp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isSelected) {
                        Modifier
                            .background(CobaltAccent.copy(alpha = 0.06f), RoundedCornerShape(4.dp))
                            .border(1.5.dp, CobaltAccent, RoundedCornerShape(4.dp))
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (interactive) {
                        Modifier
                            .pointerInput(signature.id) {
                                detectTapGestures(onTap = { onSelect() })
                            }
                            .pointerInput(signature.id, pageWidthPx, pageHeightPx) {
                                detectDragGestures(
                                    onDragStart = {
                                        onSelect()
                                        onBeginTransform()
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        onMove(
                                            dragAmount.x / pageWidthPx,
                                            dragAmount.y / pageHeightPx
                                        )
                                    }
                                )
                            }
                    } else Modifier
                )
        ) {
            Image(
                bitmap = signature.bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.action_sign),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isSelected && interactive) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 20.dp, y = (-20).dp)
                    .testTag("delete_signature_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .shadow(4.dp, CircleShape)
                        .background(DangerRed, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cd_delete_annotation),
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 20.dp, y = 20.dp)
                    .size(48.dp)
                    .pointerInput(signature.id, pageWidthPx) {
                        detectDragGestures(
                            onDragStart = { onBeginTransform() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onResize(dragAmount.x / pageWidthPx)
                            }
                        )
                    }
                    .testTag("resize_signature_handle"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .shadow(4.dp, CircleShape)
                        .background(CobaltAccent, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInFull,
                        contentDescription = stringResource(R.string.cd_resize_annotation),
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun TextOverlayItem(
    annotation: TextAnnotation,
    pageWidthPx: Float,
    pageHeightPx: Float,
    pdfWidthPt: Int,
    isSelected: Boolean,
    interactive: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onBeginTransform: () -> Unit,
    onMove: (Float, Float) -> Unit,
    onDelete: () -> Unit
) {
    val density = LocalDensity.current
    val xPx = (annotation.xFraction * pageWidthPx).roundToInt()
    val yPx = (annotation.yFraction * pageHeightPx).roundToInt()
    val ptToPxScale = pageWidthPx / pdfWidthPt.toFloat().coerceAtLeast(1f)
    val fontSizeSp = with(density) { (annotation.fontSizePt * ptToPxScale).toSp() }
    val lineHeightSp = with(density) { (annotation.fontSizePt * ptToPxScale * 1.2f).toSp() }

    Box(
        modifier = Modifier.offset { IntOffset(xPx, yPx) }
    ) {
        Box(
            modifier = Modifier
                .then(
                    if (isSelected) {
                        Modifier
                            .background(CobaltAccent.copy(alpha = 0.08f), RoundedCornerShape(4.dp))
                            .border(1.5.dp, CobaltAccent, RoundedCornerShape(4.dp))
                    } else if (annotation.isFormField) {
                        Modifier
                            .background(Color(0x142563EB), RoundedCornerShape(3.dp))
                    } else {
                        Modifier
                    }
                )
                .then(
                    if (interactive) {
                        Modifier
                            .pointerInput(annotation.id) {
                                detectTapGestures(
                                    onTap = { onSelect() },
                                    onDoubleTap = { onEdit() }
                                )
                            }
                            .pointerInput(annotation.id, pageWidthPx, pageHeightPx) {
                                detectDragGestures(
                                    onDragStart = {
                                        onSelect()
                                        onBeginTransform()
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        onMove(
                                            dragAmount.x / pageWidthPx,
                                            dragAmount.y / pageHeightPx
                                        )
                                    }
                                )
                            }
                    } else Modifier
                )
                .padding(horizontal = 3.dp, vertical = 1.dp)
        ) {
            Text(
                text = annotation.text,
                color = Color(annotation.colorArgb),
                fontSize = fontSizeSp,
                lineHeight = lineHeightSp,
                fontWeight = if (annotation.isBold) FontWeight.Bold else FontWeight.Normal
            )
        }

        if (isSelected && interactive) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(y = (-44).dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_text_annotation_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.cd_edit_annotation),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_text_annotation_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_delete_annotation),
                            tint = Color(0xFFFCA5A5),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
