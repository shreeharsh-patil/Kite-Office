package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentException
import java.util.zip.ZipInputStream

/**
 * The old binary formats of Microsoft Office. Kite reads them but never writes them: opening one makes a new
 * .docx, .xlsx or .pptx, and the original stays as it is.
 */
object LegacyOffice {
    val extensions = setOf("doc", "xls", "ppt")

    /** A file ready to be stored as Kite's own copy. [notice] is what the reader of the copy should be told. */
    class Converted(val extension: String, val bytes: ByteArray, val notice: String?)

    fun isCompound(bytes: ByteArray): Boolean = CompoundFile.isCompound(bytes)

    /** Whether opening a file of this name and content has to go through [convert]. */
    fun needsConversion(extension: String, bytes: ByteArray): Boolean {
        val ext = extension.lowercase()
        return ext in extensions || (ext in setOf("docx", "xlsx", "pptx") && isCompound(bytes))
    }

    /** What an old Office file really is, judged by what is inside it; null when it is not one. */
    fun detect(bytes: ByteArray): String? {
        if (!isCompound(bytes)) return null
        return runCatching { kindOf(CompoundFile.open(bytes)) }.getOrNull()
    }

    private fun kindOf(file: CompoundFile): String? = when {
        file.has("WordDocument") -> "doc"
        file.has("Workbook") || file.has("Book") -> "xls"
        file.has("PowerPoint Document") -> "ppt"
        else -> null
    }

    fun convert(extension: String, bytes: ByteArray, title: String): Converted {
        val ext = extension.lowercase()
        if (!isCompound(bytes)) return misnamed(ext, bytes)
        val file = CompoundFile.open(bytes)
        if (file.has("EncryptedPackage")) throw protectedFile()
        val kind = kindOf(file) ?: throw DocumentException("This is not a Word, Excel or PowerPoint file that Kite can read.")
        return guarded {
            when (kind) {
                "doc" -> {
                    val read = DocReader(file, title).read()
                    Converted("docx", DocxWriter(read.value).write(), notice("docx", "doc", read.truncated))
                }
                "xls" -> {
                    val read = XlsReader(file, title).read()
                    Converted("xlsx", XlsxWriter(read.value).write(), notice("xlsx", "xls", read.truncated, " Formulas show their last saved values."))
                }
                else -> {
                    val read = PptReader(file, title).read()
                    Converted("pptx", PresentationEngine().save("pptx", read.value), notice("pptx", "ppt", read.truncated))
                }
            }
        }
    }

    private fun notice(to: String, from: String, truncated: Boolean, extra: String = ""): String =
        "Opened as a new .$to copy. Pictures and most formatting are not carried over.$extra" +
            (if (truncated) " The file is very large, so only the first part was copied." else "") +
            " Your .$from file is unchanged."

    /** Files that carry an old extension but are really something newer, which is common. */
    private fun misnamed(ext: String, bytes: ByteArray): Converted {
        if (ext == "doc" && bytes.size > 5 && String(bytes, 0, 5, Charsets.US_ASCII) == "{\\rtf") return Converted("rtf", bytes, null)
        val inside = if (bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
            runCatching {
                ZipInputStream(bytes.inputStream()).use { zip ->
                    generateSequence { zip.nextEntry }.take(200).firstNotNullOfOrNull { entry ->
                        when {
                            entry.name.startsWith("word/") -> "docx"
                            entry.name.startsWith("xl/") -> "xlsx"
                            entry.name.startsWith("ppt/") -> "pptx"
                            else -> null
                        }
                    }
                }
            }.getOrNull()
        } else {
            null
        }
        if (inside != null) return Converted(inside, bytes, null)
        val modern = when (ext) { "xls" -> "xlsx"; "ppt" -> "pptx"; else -> "docx" }
        throw DocumentException("This is not a real .$ext file. It may be damaged, or be a web page or text given that name. If you have it as .$modern, open that instead.")
    }

    internal fun protectedFile() = DocumentException("This file is protected with a password. Kite cannot open password-protected files. Remove the password in the app that made it.")

    /** For the engines, which hand back a model and not a file. */
    internal fun compound(extension: String, bytes: ByteArray): CompoundFile {
        if (!isCompound(bytes)) misnamed(extension, bytes).let { throw DocumentException("This .$extension file is really a .${it.extension} file. Rename it and open it again.") }
        val file = CompoundFile.open(bytes)
        if (file.has("EncryptedPackage")) throw protectedFile()
        return file
    }
}

/** A model read from an old file, and whether Kite had to stop before the end of it. */
internal class Read<T>(val value: T, val truncated: Boolean)
