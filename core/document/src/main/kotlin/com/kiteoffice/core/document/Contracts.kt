package com.kiteoffice.core.document

enum class DocumentKind(val label: String) {
    WORD("Document"),
    SHEET("Spreadsheet"),
    SLIDES("Presentation"),
    PDF("PDF"),
    UNKNOWN("File"),
}

data class EngineCapability(
    val format: String,
    val canRead: Boolean,
    val canWrite: Boolean,
    val fidelity: String,
)

/**
 * Every editor depends on this contract, never on a concrete parser.
 * Implementations report only the formats they genuinely read and write.
 */
interface DocumentEngine<T> {
    val name: String
    fun capabilities(): List<EngineCapability>
    fun create(kind: DocumentKind, title: String): T
    fun open(extension: String, bytes: ByteArray): T
    fun save(extension: String, document: T): ByteArray
}

/** PDF page operations. Rendering is done separately with Android's PdfRenderer. */
interface PdfOperations {
    fun pageCount(bytes: ByteArray): Int
    fun extractText(bytes: ByteArray, page: Int): String
    fun removePage(bytes: ByteArray, page: Int): ByteArray
    fun rotatePage(bytes: ByteArray, page: Int, clockwise: Boolean): ByteArray
    fun reorderPages(bytes: ByteArray, order: List<Int>): ByteArray
    fun extractPages(bytes: ByteArray, pages: List<Int>): ByteArray
    fun merge(first: ByteArray, second: ByteArray): ByteArray
    fun stampText(bytes: ByteArray, page: Int, text: String, signed: Boolean): ByteArray
}

open class DocumentException(message: String, cause: Throwable? = null) : Exception(message, cause)

object MimeTypes {
    fun mime(extension: String): String = when (extension.lowercase()) {
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "doc" -> "application/msword"
        "odt" -> "application/vnd.oasis.opendocument.text"
        "rtf" -> "application/rtf"
        "txt" -> "text/plain"
        "md" -> "text/markdown"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "xls" -> "application/vnd.ms-excel"
        "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
        "csv" -> "text/csv"
        "tsv" -> "text/tab-separated-values"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "ppt" -> "application/vnd.ms-powerpoint"
        "odp" -> "application/vnd.oasis.opendocument.presentation"
        "pdf" -> "application/pdf"
        else -> "application/octet-stream"
    }

    fun kindForExtension(extension: String): DocumentKind = when (extension.lowercase()) {
        "docx", "doc", "odt", "rtf", "txt", "md" -> DocumentKind.WORD
        "xlsx", "xls", "ods", "csv", "tsv" -> DocumentKind.SHEET
        "pptx", "ppt", "odp" -> DocumentKind.SLIDES
        "pdf" -> DocumentKind.PDF
        else -> DocumentKind.UNKNOWN
    }

    fun kindForMime(mime: String, fallbackName: String = ""): DocumentKind {
        val ext = fallbackName.substringAfterLast('.', "").lowercase()
        return when {
            ext.isNotBlank() && kindForExtension(ext) != DocumentKind.UNKNOWN -> kindForExtension(ext)
            mime.contains("word") || mime.contains("opendocument.text") || mime.startsWith("text/") -> DocumentKind.WORD
            mime.contains("spreadsheet") || mime.contains("ms-excel") || mime.contains("csv") -> DocumentKind.SHEET
            mime.contains("presentation") || mime.contains("powerpoint") -> DocumentKind.SLIDES
            mime == "application/pdf" -> DocumentKind.PDF
            else -> DocumentKind.UNKNOWN
        }
    }
}

object Limits {
    const val MAX_DOCUMENT_BYTES: Long = 64L * 1024 * 1024
    const val MAX_ZIP_ENTRIES = 4_000
    const val MAX_ZIP_ENTRY_BYTES: Long = 24L * 1024 * 1024
    const val MAX_ZIP_TOTAL_BYTES: Long = 160L * 1024 * 1024
    const val MAX_SHEET_ROWS = 5_000
    const val MAX_SHEET_COLUMNS = 120
    const val MAX_SLIDES = 250
}
