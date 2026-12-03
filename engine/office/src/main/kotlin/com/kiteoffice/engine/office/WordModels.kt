package com.kiteoffice.engine.office

import java.util.UUID

enum class BlockStyle(val label: String, val markdownPrefix: String = "") {
    BODY("Body"),
    TITLE("Title"),
    HEADING_1("Heading 1", "# "),
    HEADING_2("Heading 2", "## "),
    HEADING_3("Heading 3", "### "),
    QUOTE("Quote", "> "),
    BULLET("Bullet", "- "),
    NUMBERED("Numbered", "1. "),
}

enum class BlockAlignment { START, CENTER, END, JUSTIFY }

enum class TextScript { NORMAL, SUPERSCRIPT, SUBSCRIPT }

data class TextRun(
    val text: String = "",
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val colorArgb: Int? = null,
    val highlightArgb: Int? = null,
    val fontSizeSp: Float? = null,
    val fontFamily: String? = null,
    val strike: Boolean = false,
    val script: TextScript = TextScript.NORMAL,
    /** A web address, or "#name" for a place in this document. */
    val link: String? = null,
    /** Formatting this app does not show but keeps, as WordprocessingML. */
    val extra: String? = null,
)

data class WordTableCell(
    val runs: List<TextRun> = listOf(TextRun()),
    val alignment: BlockAlignment = BlockAlignment.START,
    val imageIds: List<String> = emptyList(),
    /** Columns this cell covers. */
    val span: Int = 1,
    /** Part of the cell above it. */
    val mergedAbove: Boolean = false,
    val fillArgb: Int? = null,
) {
    val text: String get() = runs.joinToString("") { it.text }
}

data class WordTable(
    val id: String = UUID.randomUUID().toString(),
    val rows: List<List<WordTableCell>> = emptyList(),
    val afterBlockIndex: Int = -1,
    val columnShares: List<Float> = emptyList(),
)

data class WordHeaderFooterMeta(
    val headerText: String? = null,
    val footerText: String? = null,
    val hasPageNumbers: Boolean = false,
)

data class WordImageMeta(
    val id: String = UUID.randomUUID().toString(),
    val relationshipId: String = "",
    val targetPath: String = "",
    val contentType: String = "",
    val description: String = "",
    val afterBlockIndex: Int = -1,
    val widthEmu: Long? = null,
    val heightEmu: Long? = null,
    val crop: SlideCrop? = null,
    /** Degrees, clockwise. Width and height are those before turning. */
    val rotation: Float = 0f,
)

data class WordBlock(
    val id: String = UUID.randomUUID().toString(),
    val style: BlockStyle = BlockStyle.BODY,
    val runs: List<TextRun> = listOf(TextRun()),
    val alignment: BlockAlignment = BlockAlignment.START,
    val tableId: String? = null,
    /** When set, this block is a picture: the matching [WordImageMeta.id] in [WordDocument.images]. */
    val imageId: String? = null,
    /** Indent steps of half an inch; nesting level for lists. */
    val indent: Int = 0,
    /** A drawing, text box or chart that is kept in the file but not edited here: its words, or what it is. */
    val note: String? = null,
    /** The block this one was split or copied from, whose finer layout it shares. */
    val like: String? = null,
) {
    val text: String get() = runs.joinToString("") { it.text }
}

/** Text of a body block that stands for a manual page break (also Markdown's horizontal rule). */
const val PAGE_BREAK_TEXT = "---"

val WordBlock.isPageBreakBlock: Boolean
    get() = tableId == null && imageId == null && note == null && style == BlockStyle.BODY && text == PAGE_BREAK_TEXT

data class WordDocument(
    val title: String,
    val blocks: List<WordBlock> = listOf(WordBlock()),
    /** US Letter in twips, used by DOCX and PDF export. */
    val pageWidthTwips: Int = 12240,
    val pageHeightTwips: Int = 15840,
    val marginTwips: Int = 1440,
    val tables: List<WordTable> = emptyList(),
    val headerFooter: WordHeaderFooterMeta = WordHeaderFooterMeta(),
    val images: List<WordImageMeta> = emptyList(),
    val embeddedMedia: Map<String, ByteArray> = emptyMap(),
    /** The package this was opened from; saving to DOCX keeps everything in it that was not edited. */
    val source: DocxSource? = null,
) {
    fun image(id: String?): WordImageMeta? = id?.let { images.firstOrNull { it.id == id } }
    fun imageFor(block: WordBlock): WordImageMeta? = image(block.imageId)

    fun bytesFor(image: WordImageMeta): ByteArray? = embeddedMedia[image.targetPath]

    val plainText: String get() = blocks.joinToString("\n") { it.text }
    val wordCount: Int get() = blocks.sumOf { block -> block.text.split(Regex("\\s+")).count { it.any(Char::isLetterOrDigit) } }
    val characterCount: Int get() = plainText.count { !it.isWhitespace() }
}
