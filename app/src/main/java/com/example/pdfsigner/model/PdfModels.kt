package com.example.pdfsigner.model

import android.graphics.Bitmap
import java.util.UUID

enum class EditorMode {
    READ,
    HIGHLIGHTER,
    PEN,
    SIGN,
    UNDERLINE,
    STRIKETHROUGH,
    COMMENT,
    STICKY_NOTE,
    ERASER,
    ADD_TEXT,
    FILL_FORM,
    DRAW
}

enum class StrokeKind {
    PEN,
    HIGHLIGHTER,
    UNDERLINE,
    STRIKETHROUGH
}

data class NormalizedPoint(
    val x: Float,
    val y: Float
)

data class DrawingStroke(
    val id: String = UUID.randomUUID().toString(),
    val points: List<NormalizedPoint>,
    val colorArgb: Int,
    val strokeWidthFraction: Float,
    val isHighlighter: Boolean = false,
    val kind: StrokeKind = if (isHighlighter) StrokeKind.HIGHLIGHTER else StrokeKind.PEN
)

data class TextAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val xFraction: Float,
    val yFraction: Float,
    val fontSizePt: Float = 16f,
    val colorArgb: Int,
    val isBold: Boolean = false,
    val isFormField: Boolean = false
)

data class StickyNoteAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val content: String,
    val author: String = "Horus Tecnologia",
    val xFraction: Float,
    val yFraction: Float,
    val colorArgb: Int = 0xFFFACC15.toInt(),
    val isComment: Boolean = false
)

data class SignatureAnnotation(
    val id: String = UUID.randomUUID().toString(),
    val bitmap: Bitmap,
    val xFraction: Float,
    val yFraction: Float,
    val widthFraction: Float,
    val heightFraction: Float
)

data class PageAnnotations(
    val strokes: List<DrawingStroke> = emptyList(),
    val texts: List<TextAnnotation> = emptyList(),
    val signatures: List<SignatureAnnotation> = emptyList(),
    val notes: List<StickyNoteAnnotation> = emptyList()
) {
    val isEmpty: Boolean
        get() = strokes.isEmpty() && texts.isEmpty() && signatures.isEmpty() && notes.isEmpty()
}

data class SavedSignature(
    val id: String,
    val bitmap: Bitmap,
    val fileName: String
)

data class RenderedPage(
    val pageIndex: Int,
    val bitmap: Bitmap,
    val pdfWidthPt: Int,
    val pdfHeightPt: Int
)

sealed interface SelectedAnnotation {
    val id: String

    data class Signature(override val id: String) : SelectedAnnotation
    data class Text(override val id: String) : SelectedAnnotation
    data class Note(override val id: String) : SelectedAnnotation
}

data class PendingTextDialog(
    val existingId: String? = null,
    val initialText: String = "",
    val xFraction: Float = 0.2f,
    val yFraction: Float = 0.3f,
    val fontSizePt: Float = 16f,
    val colorArgb: Int = 0xFF0F172A.toInt(),
    val isBold: Boolean = false,
    val isFormField: Boolean = false
)

data class PendingNoteDialog(
    val existingId: String? = null,
    val initialContent: String = "",
    val xFraction: Float = 0.2f,
    val yFraction: Float = 0.3f,
    val isComment: Boolean = false
)
