package com.kiteoffice.engine.pdf

import com.kiteoffice.core.document.DocumentException
import java.io.File

/**
 * Typed exception hierarchy for PDF inspection, rendering, and mutation failures.
 * Extends [DocumentException] so generic document callers can handle it uniformly.
 */
sealed class PdfException(message: String, cause: Throwable? = null) : DocumentException(message, cause) {
    class PasswordRequired(message: String = "This PDF is password-protected. Enter a password to unlock it.", cause: Throwable? = null) :
        PdfException(message, cause)

    class InvalidPassword(message: String = "Incorrect password for this PDF.", cause: Throwable? = null) :
        PdfException(message, cause)

    class Malformed(message: String = "This PDF appears damaged or unsupported.", cause: Throwable? = null) :
        PdfException(message, cause)

    class Oversized(message: String = "This PDF exceeds the 64 MB safety limit.") :
        PdfException(message)

    class InvalidPageRange(message: String) :
        PdfException(message)

    class SecurityRestricted(message: String = "This PDF restricts the requested modification.") :
        PdfException(message)

    class IoFailure(message: String, cause: Throwable? = null) :
        PdfException(message, cause)
}

data class PdfMetadata(
    val title: String,
    val author: String,
    val subject: String,
    val keywords: String,
    val creator: String,
    val producer: String,
    val pageCount: Int,
    val isEncrypted: Boolean,
    val fileSizeBytes: Long,
)

data class PdfPageInfo(
    val index: Int,
    val widthPt: Float,
    val heightPt: Float,
    val rotationDegrees: Int,
)

data class PdfSearchHit(
    val pageIndex: Int,
    val snippet: String,
    val matchCount: Int,
    val matchStartInSnippet: Int,
    val matchLength: Int,
)

enum class PdfFieldType {
    TEXT,
    CHECKBOX,
    CHOICE,
    RADIO,
    OTHER,
}

data class PdfFormField(
    val name: String,
    val label: String,
    val type: PdfFieldType,
    val value: String,
    val checked: Boolean = false,
    val options: List<String> = emptyList(),
    val readOnly: Boolean = false,
    val required: Boolean = false,
    val multiline: Boolean = false,
)

/** Normalized page point in [0f, 1f], top-left origin matching Android screen coordinates. */
data class PdfPoint(val x: Float, val y: Float)

/** Normalized rectangle in [0f, 1f], top-left origin matching Android screen coordinates. */
data class PdfNormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    fun normalized(): PdfNormalizedRect {
        val l = minOf(left, right).coerceIn(0f, 1f)
        val r = maxOf(left, right).coerceIn(0f, 1f)
        val t = minOf(top, bottom).coerceIn(0f, 1f)
        val b = maxOf(top, bottom).coerceIn(0f, 1f)
        return PdfNormalizedRect(l, t, r, b)
    }

    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
}

sealed interface PdfAnnotationDraft {
    val id: String
    val pageIndex: Int

    data class Highlight(
        override val id: String,
        override val pageIndex: Int,
        val rect: PdfNormalizedRect,
        val colorArgb: Int = 0xFFFFEB3B.toInt(),
        val opacity: Float = 0.35f,
    ) : PdfAnnotationDraft

    data class InkStroke(
        override val id: String,
        override val pageIndex: Int,
        val points: List<PdfPoint>,
        val colorArgb: Int = 0xFF1A1D16.toInt(),
        val strokeWidthPt: Float = 2.5f,
    ) : PdfAnnotationDraft

    data class TextNote(
        override val id: String,
        override val pageIndex: Int,
        val anchor: PdfPoint,
        val text: String,
        val title: String = "Note",
        val colorArgb: Int = 0xFFFF6B4A.toInt(),
    ) : PdfAnnotationDraft

    data class SignatureStamp(
        override val id: String,
        override val pageIndex: Int,
        /** The place before turning; may reach over the edge of the page. */
        val rect: PdfNormalizedRect,
        val pngBytes: ByteArray,
        /** Degrees, clockwise, around the middle. */
        val rotation: Float = 0f,
    ) : PdfAnnotationDraft
}

data class PdfSaveResult(
    val file: File,
    val pageCount: Int,
    val sizeBytes: Long,
)
