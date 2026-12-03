package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentEngine
import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.core.document.EngineCapability
import com.kiteoffice.engine.office.xml.Element
import com.kiteoffice.engine.office.xml.Node
import java.nio.charset.StandardCharsets
import java.util.Locale

class WordEngine : DocumentEngine<WordDocument> {
    override val name = "Kite native text engine"

    override fun capabilities() = listOf(
        EngineCapability("docx", true, true, "text, headings, lists, tables, pictures, links, headers and footers; anything not edited is saved exactly as it was"),
        EngineCapability("odt", true, true, "text, headings, lists, tables and pictures; advanced layout is simplified on save"),
        EngineCapability("rtf", true, true, "paragraphs and bold/italic/underline"),
        EngineCapability("txt", true, true, "plain paragraphs"),
        EngineCapability("md", true, true, "headings, quotes, lists and bold/italic"),
    )

    override fun create(kind: DocumentKind, title: String): WordDocument = WordDocument(title = title)

    override fun open(extension: String, bytes: ByteArray): WordDocument = when (extension.lowercase(Locale.ROOT)) {
        "docx" -> DocxReader(ZipIo.read(bytes)).read()
        "odt" -> readOdt(bytes)
        "rtf" -> RtfCodec.read(bytes.toString(StandardCharsets.ISO_8859_1))
        "txt" -> readText(bytes)
        "md" -> MarkdownCodec.read(bytes.toString(StandardCharsets.UTF_8))
        "doc" -> throw DocumentException("Legacy binary .doc is not supported by this engine. Convert it to .docx in Word or LibreOffice, then import it.")
        else -> throw DocumentException("Unsupported document format: .$extension")
    }

    override fun save(extension: String, document: WordDocument): ByteArray = when (extension.lowercase(Locale.ROOT)) {
        "docx" -> DocxWriter(document).write()
        "odt" -> writeOdt(document)
        "rtf" -> RtfCodec.write(document).toByteArray(StandardCharsets.ISO_8859_1)
        "txt" -> document.blocks.joinToString("\n\n") { it.text }.toByteArray(StandardCharsets.UTF_8)
        "md" -> MarkdownCodec.write(document).toByteArray(StandardCharsets.UTF_8)
        "pdf" -> throw DocumentException("Use the PDF exporter from the Word editor")
        else -> throw DocumentException("Unsupported document export: .$extension")
    }

    private fun readText(bytes: ByteArray): WordDocument {
        var text = bytes.toString(StandardCharsets.UTF_8)
        if (text.startsWith("\uFEFF")) text = text.substring(1)
        if (text.any { it.code == 0 }) throw DocumentException("This text file contains binary data")
        val paragraphs = text.replace("\r\n", "\n").replace('\r', '\n').split(Regex("\n\\s*\n"))
            .flatMap { chunk -> chunk.split('\n') }
        return WordDocument("Untitled", paragraphs.map { WordBlock(runs = listOf(TextRun(it))) }.ifEmpty { listOf(WordBlock()) })
    }

    // ---- ODT -----------------------------------------------------------------------------
    private data class OdtTextStyle(
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val colorArgb: Int? = null,
        val highlightArgb: Int? = null,
        val fontSizeSp: Float? = null,
        val fontFamily: String? = null,
        val strike: Boolean = false,
        val script: TextScript = TextScript.NORMAL,
    )

    private data class OdtParaStyle(
        val blockStyle: BlockStyle? = null,
        val alignment: BlockAlignment = BlockAlignment.START,
        val textStyle: OdtTextStyle = OdtTextStyle(),
    )

    private fun readOdt(bytes: ByteArray): WordDocument {
        val zip = ZipIo.read(bytes)
        val contentXml = zip["content.xml"] ?: throw DocumentException("This is not an OpenDocument text file")
        val doc = parseXml(contentXml)
        val textStyles = HashMap<String, OdtTextStyle>()
        val paraStyles = HashMap<String, OdtParaStyle>()
        val listOrdered = HashMap<String, Boolean>()

        zip["styles.xml"]?.let(::parseXml)?.let { parseOdtStyles(it, textStyles, paraStyles, listOrdered) }
        parseOdtStyles(doc, textStyles, paraStyles, listOrdered)

        val body = doc.getElementsByTagNameNS(OFFICE_NS, "text").item(0) as? Element ?: throw DocumentException("The OpenDocument body is missing")
        val blocks = ArrayList<WordBlock>()
        val tables = ArrayList<WordTable>()
        val images = ArrayList<WordImageMeta>()
        val media = LinkedHashMap<String, ByteArray>()
        fun length(raw: String): Long? = Regex("([0-9.]+)(cm|mm|in|pt|px)").matchEntire(raw.trim())?.let { m ->
            (m.groupValues[1].toDouble() * when (m.groupValues[2]) { "cm" -> 360_000.0; "mm" -> 36_000.0; "in" -> 914_400.0; "px" -> 9_525.0; else -> 12_700.0 }).toLong()
        }
        fun pictures(p: Element): List<String> = p.deep("frame").mapNotNull { frame ->
            val path = frame.kids("image").map { it.getAttributeNS(XLINK_NS, "href").removePrefix("./") }.firstOrNull { it in zip } ?: return@mapNotNull null
            media[path] = zip.getValue(path)
            WordImageMeta(targetPath = path, contentType = DocxReader.imageType(path), description = frame.kid("desc")?.textContent.orEmpty(), widthEmu = length(frame.getAttributeNS(SVG_NS, "width")), heightEmu = length(frame.getAttributeNS(SVG_NS, "height"))).also { images += it }.id
        }
        fun addWithPictures(p: Element, block: WordBlock) {
            val found = pictures(p)
            if (found.isEmpty() || block.text.isNotBlank()) blocks += block
            found.forEach { blocks += WordBlock(imageId = it, alignment = block.alignment) }
        }
        for (node in body.childElements()) {
            when (node.localName) {
                "p" -> {
                    val pStyleName = node.getAttributeNS(TEXT_NS, "style-name")
                    val pStyle = paraStyles[pStyleName]
                    val inferred = pStyle?.blockStyle ?: inferBlockStyleFromName(pStyleName)
                    addWithPictures(node, odtParagraph(node, inferred, pStyle?.alignment ?: BlockAlignment.START, pStyle?.textStyle ?: OdtTextStyle(), textStyles))
                }
                "h" -> {
                    val level = node.getAttributeNS(TEXT_NS, "outline-level").toIntOrNull() ?: 1
                    val pStyleName = node.getAttributeNS(TEXT_NS, "style-name")
                    val pStyle = paraStyles[pStyleName]
                    val headingStyle = when (level) {
                        1 -> BlockStyle.HEADING_1
                        2 -> BlockStyle.HEADING_2
                        else -> BlockStyle.HEADING_3
                    }
                    blocks += odtParagraph(node, headingStyle, pStyle?.alignment ?: BlockAlignment.START, pStyle?.textStyle ?: OdtTextStyle(), textStyles)
                }
                "list" -> {
                    val listStyleName = node.getAttributeNS(TEXT_NS, "style-name")
                    val ordered = listOrdered[listStyleName] ?: listStyleName.contains("num", true)
                    for (item in node.childElements().filter { it.localName == "list-item" }) {
                        for (p in item.childElements().filter { it.localName == "p" }) {
                            val pStyle = paraStyles[p.getAttributeNS(TEXT_NS, "style-name")]
                            blocks += odtParagraph(p, if (ordered) BlockStyle.NUMBERED else BlockStyle.BULLET, pStyle?.alignment ?: BlockAlignment.START, pStyle?.textStyle ?: OdtTextStyle(), textStyles)
                        }
                    }
                }
                "table" -> {
                    val rows = ArrayList<List<WordTableCell>>()
                    for (tr in node.childElements().filter { it.localName == "table-row" }) {
                        val rowCells = ArrayList<WordTableCell>()
                        for (tc in tr.childElements().filter { it.localName == "table-cell" }) {
                            val cellRuns = ArrayList<TextRun>()
                            val ps = tc.childElements().filter { it.localName == "p" }
                            ps.forEachIndexed { idx, p ->
                                if (idx > 0) cellRuns += TextRun("\n")
                                cellRuns.addAll(odtParagraph(p, BlockStyle.BODY, BlockAlignment.START, OdtTextStyle(), textStyles).runs)
                            }
                            rowCells += WordTableCell(cellRuns.ifEmpty { listOf(TextRun()) }, imageIds = ps.flatMap(::pictures))
                        }
                        if (rowCells.isNotEmpty()) rows += rowCells
                    }
                    val table = WordTable(rows = rows, afterBlockIndex = blocks.lastIndex)
                    tables += table
                    for (row in rows) {
                        val parts = row.map { it.text }.filter { it.isNotBlank() }
                        if (parts.isNotEmpty()) blocks += WordBlock(runs = listOf(TextRun(parts.joinToString("  ·  "))), tableId = table.id)
                    }
                    if (blocks.lastOrNull()?.tableId != table.id) blocks += WordBlock(tableId = table.id)
                }
            }
        }
        if (blocks.isEmpty()) blocks += WordBlock()
        return WordDocument("Untitled", blocks, tables = tables, images = images, embeddedMedia = media)
    }

    private fun parseOdtStyles(
        xml: com.kiteoffice.engine.office.xml.Document,
        textStyles: MutableMap<String, OdtTextStyle>,
        paraStyles: MutableMap<String, OdtParaStyle>,
        listOrdered: MutableMap<String, Boolean>,
    ) {
        xml.getElementsByTagNameNS(STYLE_NS, "style").asElements().forEach { styleEl ->
            val name = styleEl.getAttributeNS(STYLE_NS, "name").takeIf { it.isNotBlank() } ?: return@forEach
            val family = styleEl.getAttributeNS(STYLE_NS, "family")
            val textProps = styleEl.childElements().firstOrNull { it.localName == "text-properties" }
            val parsedText = OdtTextStyle(
                bold = textProps?.getAttributeNS(FO_NS, "font-weight").equals("bold", true) || (textProps?.getAttributeNS(FO_NS, "font-weight")?.toIntOrNull() ?: 0) >= 600,
                italic = textProps?.getAttributeNS(FO_NS, "font-style").equals("italic", true),
                underline = textProps?.getAttributeNS(STYLE_NS, "text-underline-style")?.let { it.isNotBlank() && !it.equals("none", true) } == true,
                colorArgb = textProps?.getAttributeNS(FO_NS, "color")?.let(::parseHexColor),
                highlightArgb = textProps?.getAttributeNS(FO_NS, "background-color")?.let(::parseHexColor),
                fontSizeSp = textProps?.getAttributeNS(FO_NS, "font-size")?.let(::parsePtSize),
                fontFamily = textProps?.getAttributeNS(STYLE_NS, "font-name")?.ifBlank { textProps.getAttributeNS(FO_NS, "font-family") }?.takeIf { it.isNotBlank() },
                strike = textProps?.getAttributeNS(STYLE_NS, "text-line-through-style")?.let { it.isNotBlank() && !it.equals("none", true) } == true,
                script = textProps?.getAttributeNS(STYLE_NS, "text-position").orEmpty().let {
                    when {
                        it.startsWith("super") -> TextScript.SUPERSCRIPT
                        it.startsWith("sub") -> TextScript.SUBSCRIPT
                        else -> TextScript.NORMAL
                    }
                },
            )
            if (family == "text") {
                textStyles[name] = parsedText
            } else if (family == "paragraph") {
                val paraProps = styleEl.childElements().firstOrNull { it.localName == "paragraph-properties" }
                val align = when (paraProps?.getAttributeNS(FO_NS, "text-align")?.lowercase(Locale.ROOT)) {
                    "center" -> BlockAlignment.CENTER
                    "end", "right" -> BlockAlignment.END
                    "justify" -> BlockAlignment.JUSTIFY
                    else -> BlockAlignment.START
                }
                val blockStyle = inferBlockStyleFromName(name).takeIf { it != BlockStyle.BODY }
                paraStyles[name] = OdtParaStyle(blockStyle, align, parsedText)
            }
        }
        xml.getElementsByTagNameNS(TEXT_NS, "list-style").asElements().forEach { listEl ->
            val name = listEl.getAttributeNS(STYLE_NS, "name").takeIf { it.isNotBlank() } ?: return@forEach
            val hasNumber = listEl.getElementsByTagNameNS(TEXT_NS, "list-level-style-number").length > 0
            listOrdered[name] = hasNumber
        }
    }

    private fun inferBlockStyleFromName(name: String): BlockStyle = when {
        name.equals("Title", true) || name.equals("P_title", true) -> BlockStyle.TITLE
        name.startsWith("Heading_20_1", true) || name.equals("Heading1", true) -> BlockStyle.HEADING_1
        name.startsWith("Heading_20_2", true) || name.equals("Heading2", true) -> BlockStyle.HEADING_2
        name.startsWith("Heading_20_3", true) || name.equals("Heading3", true) -> BlockStyle.HEADING_3
        name.equals("Quote", true) || name.equals("Quotations", true) || name.equals("P_quote", true) -> BlockStyle.QUOTE
        else -> BlockStyle.BODY
    }

    private fun odtParagraph(
        p: Element,
        style: BlockStyle,
        alignment: BlockAlignment,
        baseTextStyle: OdtTextStyle,
        textStyles: Map<String, OdtTextStyle>,
    ): WordBlock {
        val runs = ArrayList<TextRun>()
        fun append(text: String, st: OdtTextStyle) {
            if (text.isNotEmpty()) {
                runs += TextRun(
                    text = text,
                    bold = st.bold,
                    italic = st.italic,
                    underline = st.underline,
                    colorArgb = st.colorArgb,
                    highlightArgb = st.highlightArgb,
                    fontSizeSp = st.fontSizeSp,
                    fontFamily = st.fontFamily,
                    strike = st.strike,
                    script = st.script,
                )
            }
        }
        fun visit(node: Node, current: OdtTextStyle) {
            if (node !is Element) return
            when (node.localName) {
                "span" -> {
                    val styleName = node.getAttributeNS(TEXT_NS, "style-name")
                    val resolved = textStyles[styleName]
                    val nextStyle = if (resolved != null) {
                        OdtTextStyle(
                            bold = current.bold || resolved.bold,
                            italic = current.italic || resolved.italic,
                            underline = current.underline || resolved.underline,
                            colorArgb = resolved.colorArgb ?: current.colorArgb,
                            highlightArgb = resolved.highlightArgb ?: current.highlightArgb,
                            fontSizeSp = resolved.fontSizeSp ?: current.fontSizeSp,
                            fontFamily = resolved.fontFamily ?: current.fontFamily,
                            strike = current.strike || resolved.strike,
                            script = if (resolved.script != TextScript.NORMAL) resolved.script else current.script,
                        )
                    } else {
                        val low = styleName.lowercase(Locale.ROOT)
                        current.copy(
                            bold = current.bold || low.contains("bold"),
                            italic = current.italic || low.contains("italic"),
                            underline = current.underline || low.contains("underline"),
                        )
                    }
                    for (i in 0 until node.childNodes.length) {
                        val child = node.childNodes.item(i)
                        if (child is com.kiteoffice.engine.office.xml.Text) append(child.data, nextStyle) else visit(child, nextStyle)
                    }
                }
                "s" -> append(" ".repeat(node.getAttributeNS(TEXT_NS, "c").toIntOrNull()?.coerceIn(1, 100) ?: 1), current)
                "tab" -> append("\t", current)
                "line-break" -> append("\n", current)
                "title", "desc" -> Unit // The description of a picture is not text on the page.
                else -> for (i in 0 until node.childNodes.length) {
                    val child = node.childNodes.item(i)
                    if (child is com.kiteoffice.engine.office.xml.Text) append(child.data, current) else visit(child, current)
                }
            }
        }
        for (i in 0 until p.childNodes.length) {
            val child = p.childNodes.item(i)
            if (child is com.kiteoffice.engine.office.xml.Text) append(child.data, baseTextStyle) else visit(child, baseTextStyle)
        }
        return WordBlock(style = style, runs = runs.ifEmpty { listOf(TextRun()) }, alignment = alignment)
    }

    private fun writeOdt(document: WordDocument): ByteArray {
        val textStyleNames = LinkedHashMap<OdtTextStyle, String>()
        val paraStyleNames = LinkedHashMap<Pair<BlockStyle, BlockAlignment>, String>()
        fun textStyleFor(run: TextRun): String? {
            val st = OdtTextStyle(run.bold, run.italic, run.underline, run.colorArgb, run.highlightArgb, run.fontSizeSp, run.fontFamily, run.strike, run.script)
            if (st == OdtTextStyle()) return null
            return textStyleNames.getOrPut(st) { "T${textStyleNames.size + 1}" }
        }
        fun paraStyleFor(style: BlockStyle, align: BlockAlignment): String? {
            if (style in setOf(BlockStyle.BODY, BlockStyle.BULLET, BlockStyle.NUMBERED) && align == BlockAlignment.START) return null
            return paraStyleNames.getOrPut(style to align) {
                when {
                    style == BlockStyle.TITLE && align == BlockAlignment.START -> "P_title"
                    style == BlockStyle.QUOTE && align == BlockAlignment.START -> "P_quote"
                    else -> "P${paraStyleNames.size + 1}"
                }
            }
        }

        fun StringBuilder.appendOdtRuns(runs: List<TextRun>) {
            for (run in runs) {
                val styleName = textStyleFor(run)
                val escaped = xmlEscape(run.text).replace("\n", "<text:line-break/>").replace("\t", "<text:tab/>")
                if (styleName != null) append("""<text:span text:style-name="$styleName">$escaped</text:span>""")
                else append(escaped)
            }
        }

        val body = StringBuilder()
        val tablesById = document.tables.associateBy { it.id }
        val emittedTables = HashSet<String>()
        var activeListStyle: BlockStyle? = null
        val pictures = LinkedHashMap<String, ByteArray>()
        fun frame(id: String): String? {
            val img = document.image(id) ?: return null
            val name = "Pictures/" + img.targetPath.substringAfterLast('/')
            pictures[name] = document.bytesFor(img) ?: return null
            fun inches(emu: Long?, other: Double) = String.format(Locale.ROOT, "%.3fin", emu?.let { it / 914_400.0 } ?: other)
            return """<draw:frame text:anchor-type="as-char" svg:width="${inches(img.widthEmu, 4.0)}" svg:height="${inches(img.heightEmu, 3.0)}"><draw:image xlink:href="${xmlEscape(name)}" xlink:type="simple" xlink:show="embed" xlink:actuate="onLoad"/><svg:desc>${xmlEscape(img.description)}</svg:desc></draw:frame>"""
        }
        fun closeList() {
            if (activeListStyle != null) {
                body.append("</text:list>")
                activeListStyle = null
            }
        }
        for (block in document.blocks) {
            if (block.note != null) continue
            if (block.imageId != null) {
                closeList()
                val p = paraStyleFor(BlockStyle.BODY, block.alignment)?.let { """ text:style-name="$it"""" }.orEmpty()
                frame(block.imageId)?.let { body.append("<text:p$p>$it</text:p>") }
                continue
            }
            val linkedTable = block.tableId?.let { tablesById[it] }
            if (linkedTable != null) {
                closeList()
                if (emittedTables.add(linkedTable.id)) {
                    body.append("<table:table>")
                    for (row in linkedTable.rows) {
                        body.append("<table:table-row>")
                        for (cell in row) {
                            body.append("<table:table-cell><text:p>")
                            body.appendOdtRuns(cell.runs)
                            cell.imageIds.forEach { id -> frame(id)?.let(body::append) }
                            body.append("</text:p></table:table-cell>")
                        }
                        body.append("</table:table-row>")
                    }
                    body.append("</table:table>")
                }
                continue
            }
            if (block.style == BlockStyle.BULLET || block.style == BlockStyle.NUMBERED) {
                if (activeListStyle != block.style) {
                    closeList()
                    val listName = if (block.style == BlockStyle.NUMBERED) "L_num" else "L_bullet"
                    body.append("""<text:list text:style-name="$listName">""")
                    activeListStyle = block.style
                }
                val pStyle = paraStyleFor(block.style, block.alignment)
                body.append("<text:list-item><text:p")
                pStyle?.let { body.append(""" text:style-name="$it"""") }
                body.append(">")
                body.appendOdtRuns(block.runs)
                body.append("</text:p></text:list-item>")
                continue
            }
            closeList()
            val pStyle = paraStyleFor(block.style, block.alignment)
            val styleAttr = pStyle?.let { """ text:style-name="$it"""" }.orEmpty()
            val (openTag, closeTag) = when (block.style) {
                BlockStyle.HEADING_1 -> """<text:h text:outline-level="1"$styleAttr>""" to "</text:h>"
                BlockStyle.HEADING_2 -> """<text:h text:outline-level="2"$styleAttr>""" to "</text:h>"
                BlockStyle.HEADING_3 -> """<text:h text:outline-level="3"$styleAttr>""" to "</text:h>"
                else -> """<text:p$styleAttr>""" to "</text:p>"
            }
            body.append(openTag)
            body.appendOdtRuns(block.runs)
            body.append(closeTag)
        }
        closeList()

        val autoStyles = buildString {
            append("<office:automatic-styles>")
            for ((pair, name) in paraStyleNames) {
                val (style, align) = pair
                append("""<style:style style:name="$name" style:family="paragraph">""")
                if (align != BlockAlignment.START) {
                    val foAlign = when (align) { BlockAlignment.CENTER -> "center"; BlockAlignment.END -> "end"; BlockAlignment.JUSTIFY -> "justify"; else -> "start" }
                    append("""<style:paragraph-properties fo:text-align="$foAlign"/>""")
                }
                val tp = StringBuilder()
                if (style == BlockStyle.TITLE) tp.append(""" fo:font-size="24pt" fo:font-weight="bold"""")
                if (style == BlockStyle.HEADING_1) tp.append(""" fo:font-size="18pt" fo:font-weight="bold"""")
                if (style == BlockStyle.HEADING_2) tp.append(""" fo:font-size="14pt" fo:font-weight="bold"""")
                if (style == BlockStyle.HEADING_3) tp.append(""" fo:font-size="12pt" fo:font-weight="bold"""")
                if (style == BlockStyle.QUOTE) tp.append(""" fo:font-style="italic" fo:color="#555555"""")
                if (tp.isNotEmpty()) append("<style:text-properties$tp/>")
                append("</style:style>")
            }
            for ((st, name) in textStyleNames) {
                append("""<style:style style:name="$name" style:family="text"><style:text-properties""")
                if (st.bold) append(""" fo:font-weight="bold"""")
                if (st.italic) append(""" fo:font-style="italic"""")
                if (st.underline) append(""" style:text-underline-style="solid" style:text-underline-width="auto" style:text-underline-color="font-color"""")
                if (st.strike) append(""" style:text-line-through-style="solid"""")
                when (st.script) {
                    TextScript.SUPERSCRIPT -> append(""" style:text-position="super 58%"""")
                    TextScript.SUBSCRIPT -> append(""" style:text-position="sub 58%"""")
                    TextScript.NORMAL -> Unit
                }
                st.colorArgb?.let { append(""" fo:color="#${hexColor(it)}"""") }
                st.highlightArgb?.let { append(""" fo:background-color="#${hexColor(it)}"""") }
                st.fontSizeSp?.let { append(""" fo:font-size="${String.format(Locale.ROOT, "%.1f", it)}pt"""") }
                st.fontFamily?.let { append(""" style:font-name="${xmlEscape(it)}"""") }
                append("/></style:style>")
            }
            append("""<text:list-style style:name="L_bullet"><text:list-level-style-bullet text:level="1" text:bullet-char="•"/></text:list-style>""")
            append("""<text:list-style style:name="L_num"><text:list-level-style-number text:level="1" style:num-suffix="." style:num-format="1"/></text:list-style>""")
            append("</office:automatic-styles>")
        }
        val content = """<?xml version="1.0" encoding="UTF-8"?><office:document-content xmlns:office="$OFFICE_NS" xmlns:text="$TEXT_NS" xmlns:style="$STYLE_NS" xmlns:fo="$FO_NS" xmlns:table="$TABLE_NS" xmlns:draw="$DRAW_NS" xmlns:svg="$SVG_NS" xmlns:xlink="$XLINK_NS" office:version="1.2">$autoStyles<office:body><office:text>$body</office:text></office:body></office:document-content>"""
        val styles = """<?xml version="1.0" encoding="UTF-8"?><office:document-styles xmlns:office="$OFFICE_NS" xmlns:style="$STYLE_NS" office:version="1.2"><office:styles/></office:document-styles>"""
        val manifest = """<?xml version="1.0" encoding="UTF-8"?><manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2"><manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.text"/><manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/><manifest:file-entry manifest:full-path="styles.xml" manifest:media-type="text/xml"/>${pictures.keys.joinToString("") { """<manifest:file-entry manifest:full-path="${xmlEscape(it)}" manifest:media-type="${DocxReader.imageType(it)}"/>""" }}</manifest:manifest>"""
        return ZipIo.write(
            listOf(
                "mimetype" to "application/vnd.oasis.opendocument.text".toByteArray(StandardCharsets.US_ASCII),
                "content.xml" to content.toUtf8(),
                "styles.xml" to styles.toUtf8(),
                "META-INF/manifest.xml" to manifest.toUtf8(),
            ) + pictures.toList(),
            stored = setOf("mimetype"),
        )
    }

    // ---- XML helpers ---------------------------------------------------------------------
    private fun parseXml(bytes: ByteArray): com.kiteoffice.engine.office.xml.Document = SafeXml.parse(bytes, "The document XML is malformed")

    private fun parseHexColor(raw: String): Int? {
        val hex = raw.trim().removePrefix("#")
        if (hex.equals("transparent", true) || hex.length != 6) return null
        return hex.toIntOrNull(16)?.let { 0xFF000000.toInt() or it }
    }

    private fun parsePtSize(raw: String): Float? {
        val m = Regex("^\\s*([0-9.]+)\\s*(pt|px)?\\s*$", RegexOption.IGNORE_CASE).matchEntire(raw) ?: return null
        return m.groupValues[1].toFloatOrNull()?.coerceIn(6f, 96f)
    }

    private fun Element.childElements(): List<Element> {
        val list = ArrayList<Element>()
        for (i in 0 until childNodes.length) (childNodes.item(i) as? Element)?.let(list::add)
        return list
    }

    private fun com.kiteoffice.engine.office.xml.NodeList?.asElements(): List<Element> = if (this == null) emptyList() else (0 until length).mapNotNull { item(it) as? Element }

    private fun hexColor(argb: Int): String = String.format(Locale.ROOT, "%06X", argb and 0xFFFFFF)

    private fun String.toUtf8(): ByteArray = toByteArray(StandardCharsets.UTF_8)
    private fun xmlEscape(text: String): String = buildString(text.length) {
        for (ch in text) when (ch) {
            '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;"); '"' -> append("&quot;"); '\'' -> append("&apos;")
            '\t', '\n', '\r' -> append(ch)
            else -> if (ch.code >= 32) append(ch)
        }
    }

    companion object {
        const val DRAW_NS = "urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
        const val SVG_NS = "urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0"
        const val XLINK_NS = "http://www.w3.org/1999/xlink"
        const val OFFICE_NS = "urn:oasis:names:tc:opendocument:xmlns:office:1.0"
        const val TEXT_NS = "urn:oasis:names:tc:opendocument:xmlns:text:1.0"
        const val STYLE_NS = "urn:oasis:names:tc:opendocument:xmlns:style:1.0"
        const val FO_NS = "urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0"
        const val TABLE_NS = "urn:oasis:names:tc:opendocument:xmlns:table:1.0"
    }
}
