package com.kiteoffice.engine.office

import kotlin.math.sin
import kotlin.math.cos
import kotlin.math.abs
import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.engine.office.xml.Document
import com.kiteoffice.engine.office.xml.Element
import com.kiteoffice.engine.office.xml.Node
import java.util.Locale
import java.util.UUID

private const val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
private const val WP = "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
private const val PIC = "http://schemas.openxmlformats.org/drawingml/2006/picture"
private const val CT = "http://schemas.openxmlformats.org/package/2006/content-types"
private const val MAIN = "word/document.xml"
internal const val MAX_INDENT = 6
internal const val INDENT_TWIPS = 720

/** The opened DOCX package, kept so that saving only touches what was edited. */
class DocxSource internal constructor(
    internal val parts: Map<String, ByteArray>,
    internal val places: Map<String, Place>,
    internal val tables: Map<String, WordTable>,
    internal val images: Map<String, WordImageMeta>,
    internal val headerFooter: WordHeaderFooterMeta,
    internal val page: Triple<Int, Int, Int>,
) {
    /** Where a block came from: the child of the body, and which object in it (-1 for its text). */
    internal class Place(val element: Int, val item: Int, val block: WordBlock)
}

private fun Element.w(name: String): String = getAttributeNS(W, name).ifEmpty { getAttribute("w:$name") }
private fun Element.value(name: String): String? = kid(name)?.w("val")
private fun Element?.flag(name: String): Boolean? = this?.kid(name)?.let { it.w("val").lowercase() !in setOf("0", "false", "off") }
private fun color(hex: String?): Int? = hex?.takeIf { it.length == 6 }?.toIntOrNull(16)?.let { 0xFF000000.toInt() or it }

private val OBJECTS = setOf("drawing", "pict", "object", "AlternateContent")
private val WRAPPERS = setOf("hyperlink", "ins", "moveTo", "smartTag", "customXml", "sdt", "sdtContent", "fldSimple", "dir", "bdo")

/** What a paragraph holds, in reading order. */
private sealed interface Piece {
    val run: Element
    class Text(override val run: Element, val text: String, val hyperlink: Element?) : Piece
    /** A picture, drawing or page break: [index] counts these within the paragraph. */
    class Item(override val run: Element, val element: Element, val index: Int) : Piece
}

private fun pieces(p: Element): List<Piece> {
    val out = ArrayList<Piece>()
    var items = 0
    fun visit(parent: Element, link: Element?) {
        for (e in parent.kids()) when {
            e.localName == "r" && e.namespaceURI == W -> {
                val text = StringBuilder()
                fun flush() { if (text.isNotEmpty()) out += Piece.Text(e, text.toString(), link); text.clear() }
                for (c in e.kids()) when (c.localName) {
                    "t" -> text.append(c.textContent)
                    "tab" -> text.append('\t')
                    "cr" -> text.append('\n')
                    "noBreakHyphen" -> text.append('-')
                    "br" -> if (c.w("type") == "page") { flush(); out += Piece.Item(e, c, items++) } else text.append('\n')
                    in OBJECTS -> { flush(); out += Piece.Item(e, c, items++) }
                }
                flush()
            }
            e.localName in WRAPPERS -> visit(e, if (e.localName == "hyperlink") e else link)
        }
    }
    visit(p, null)
    return out
}

// ---- reading -----------------------------------------------------------------------------------

private class Styles(xml: ByteArray?) {
    val root: Element? = xml?.let { SafeXml.parse(it, "Damaged styles").documentElement }
    private val byId = root?.kids("style").orEmpty().associateBy { it.w("styleId") }
    val defaultSize: Float? = (root?.at("docDefaults", "rPrDefault", "rPr") ?: root?.kids("style")?.firstOrNull { it.w("type") == "paragraph" && it.w("default") == "1" }?.kid("rPr"))
        ?.value("sz")?.toFloatOrNull()?.div(2)

    fun chain(id: String?): List<Element> {
        val out = ArrayList<Element>()
        var at = byId[id]
        while (at != null && at !in out && out.size < 12) { out += at; at = byId[at.value("basedOn")] }
        return out
    }
    fun name(id: String?): String = byId[id]?.value("name").orEmpty().ifBlank { id.orEmpty() }
    fun idNamed(vararg names: String): String? = root?.kids("style")?.firstOrNull { s -> s.w("type") == "paragraph" && names.any { it.equals(s.value("name"), true) } }?.w("styleId")
    fun isDefault(id: String?) = id == null || byId[id]?.w("default") == "1"

    fun blockStyle(id: String?): BlockStyle? = (listOf(id.orEmpty()) + chain(id).map { it.value("name").orEmpty() }).firstNotNullOfOrNull { raw ->
        when (raw.lowercase(Locale.ROOT).replace(" ", "")) {
            "title" -> BlockStyle.TITLE
            "heading1" -> BlockStyle.HEADING_1
            "heading2" -> BlockStyle.HEADING_2
            "heading3", "heading4", "heading5", "heading6", "heading7", "heading8", "heading9" -> BlockStyle.HEADING_3
            "quote", "intensequote" -> BlockStyle.QUOTE
            else -> null
        }
    }
}

private class Numbering(xml: ByteArray?) {
    private val root = xml?.let { SafeXml.parse(it, "Damaged numbering").documentElement }
    private val formats = root?.kids("abstractNum").orEmpty().associate { a -> a.w("abstractNumId") to a.kids("lvl").associate { it.w("ilvl") to it.value("numFmt").orEmpty() } }
    private val nums = root?.kids("num").orEmpty().associate { it.w("numId") to formats[it.value("abstractNumId")].orEmpty() }

    /** Null when the paragraph is not in a list after all. */
    fun style(numId: String?, level: String): BlockStyle? = when {
        numId == null || numId == "0" -> null
        else -> when (nums[numId]?.let { it[level] ?: it["0"] }) { "none" -> null; "bullet", null -> BlockStyle.BULLET; else -> BlockStyle.NUMBERED }
    }
}

internal class DocxReader(private val parts: Map<String, ByteArray>) {
    private val main = SafeXml.parse(parts[MAIN] ?: throw DocumentException("This is not a Word document: word/document.xml is missing"), "The Word document is damaged")
    private val rels = PartRels.of(parts, MAIN)
    private val styles = Styles(parts["word/styles.xml"])
    private val numbering = Numbering(parts["word/numbering.xml"])
    private val blocks = ArrayList<WordBlock>()
    private val places = HashMap<String, DocxSource.Place>()
    private val tables = ArrayList<WordTable>()
    private val images = ArrayList<WordImageMeta>()
    private val media = LinkedHashMap<String, ByteArray>()

    fun read(): WordDocument {
        val body = main.documentElement.kid("body") ?: throw DocumentException("The Word document body is missing")
        val children = body.kids()
        children.forEachIndexed { i, e -> add(e, i) }
        if (blocks.isEmpty()) blocks += WordBlock()
        val sect = children.lastOrNull { it.localName == "sectPr" } ?: body.deep("sectPr").lastOrNull()
        var header: String? = null; var footer: String? = null; var numbers = false
        for (ref in sect?.kids().orEmpty()) {
            val isHeader = ref.localName == "headerReference"
            if (!isHeader && ref.localName != "footerReference") continue
            val part = parts[rels.target(ref.relId("id"))]?.let { SafeXml.parse(it, "Damaged header") }?.documentElement ?: continue
            // A page number stands for itself; the digit saved next to it is only the last one shown.
            val hasNumber = part.deep("instrText").any { it.textContent.contains("PAGE") } || part.deep("fldSimple").any { it.w("instr").contains("PAGE") }
            numbers = numbers || hasNumber
            val text = part.deep("p").map(::plainText).filter { it.isNotBlank() }.joinToString("\n").trim().ifBlank { null }
            if (isHeader) header = header ?: text else footer = footer ?: text
        }
        val size = sect?.kid("pgSz"); val margin = sect?.kid("pgMar")
        val page = Triple(
            size?.w("w")?.toIntOrNull()?.takeIf { it in 4000..40000 } ?: 12240,
            size?.w("h")?.toIntOrNull()?.takeIf { it in 4000..40000 } ?: 15840,
            (margin?.w("left")?.ifBlank { margin.w("top") })?.toIntOrNull()?.takeIf { it in 0..5000 } ?: 1440,
        )
        val meta = WordHeaderFooterMeta(header, footer, numbers)
        val title = parts["docProps/core.xml"]?.let { runCatching { SafeXml.parse(it, "Damaged properties").documentElement.deep("title").firstOrNull()?.textContent?.trim() }.getOrNull() }
        return WordDocument(
            title = title?.ifBlank { null } ?: "Untitled", blocks = blocks, pageWidthTwips = page.first, pageHeightTwips = page.second, marginTwips = page.third,
            tables = tables, headerFooter = meta, images = images, embeddedMedia = media,
            source = DocxSource(parts, places, tables.associateBy { it.id }, images.associateBy { it.id }, meta, page),
        )
    }

    /** Text of a header paragraph without the results of its fields. */
    private fun plainText(p: Element): String {
        val out = StringBuilder(); var depth = 0
        for (r in p.deep("r")) {
            if ((r.parentNode as? Element)?.localName == "fldSimple") continue
            for (c in r.kids()) when (c.localName) {
                "fldChar" -> when (c.w("fldCharType")) { "begin" -> depth++; "end" -> depth-- }
                "t" -> if (depth == 0) out.append(c.textContent)
                "tab" -> if (depth == 0) out.append(' ')
            }
        }
        return out.toString().trim()
    }

    private fun add(e: Element, at: Int) {
        when (e.localName) {
            "p" -> paragraph(e, at)
            "tbl" -> table(e, at)
            "sdt", "sdtContent", "customXml", "ins" -> e.kids().forEach { add(it, at) }
        }
    }

    private fun put(block: WordBlock, at: Int, item: Int = -1) { blocks += block; places[block.id] = DocxSource.Place(at, item, block) }

    private fun paragraph(p: Element, at: Int) {
        val pieces = pieces(p)
        val base = properties(p)
        val runs = runs(p, pieces)
        val hasText = runs.any { it.text.isNotBlank() }
        var textDone = false
        for (piece in pieces) when (piece) {
            is Piece.Text -> if (hasText && !textDone && piece.text.isNotBlank()) { put(base.copy(runs = runs), at); textDone = true }
            is Piece.Item -> if (piece.element.localName == "br") put(WordBlock(runs = listOf(TextRun(PAGE_BREAK_TEXT))), at, piece.index)
            else {
                val found = pictures(piece.element)
                found.forEach { put(WordBlock(imageId = it, alignment = base.alignment), at, piece.index) }
                if (found.isEmpty()) note(piece.element)?.let { put(WordBlock(note = it, alignment = base.alignment), at, piece.index) }
            }
        }
        // A paragraph that only holds a picture or a page break is not also an empty line.
        if (!textDone && pieces.none { it is Piece.Item }) put(base.copy(runs = runs.ifEmpty { listOf(TextRun()) }), at)
    }

    private fun properties(p: Element): WordBlock {
        val pPr = p.kid("pPr")
        val styleId = pPr?.value("pStyle")
        val chain = styles.chain(styleId)
        val numPr = pPr?.kid("numPr")
        val styleNum = chain.firstNotNullOfOrNull { it.at("pPr", "numPr") }
        val level = numPr?.value("ilvl") ?: styleNum?.value("ilvl") ?: "0"
        val heading = styles.blockStyle(styleId)
        // Numbered headings stay headings.
        val list = if (heading == null) numbering.style(numPr?.value("numId") ?: styleNum?.value("numId"), level) else null
        val style = list ?: heading ?: BlockStyle.BODY
        val jc = pPr?.value("jc") ?: chain.firstNotNullOfOrNull { it.kid("pPr")?.value("jc") }
        val indent = if (list != null) level.toIntOrNull() ?: 0 else pPr?.kid("ind")?.let { it.w("left").ifBlank { it.w("start") } }?.toIntOrNull()?.div(INDENT_TWIPS) ?: 0
        return WordBlock(
            style = style, indent = indent.coerceIn(0, MAX_INDENT),
            alignment = when (jc) { "center" -> BlockAlignment.CENTER; "right", "end" -> BlockAlignment.END; "both", "distribute" -> BlockAlignment.JUSTIFY; else -> BlockAlignment.START },
        )
    }

    private fun runs(p: Element, pieces: List<Piece>): List<TextRun> {
        val styleId = p.at("pPr", "pStyle")?.w("val")
        // Headings and quotes have their own look in the editor; other styles bring theirs along.
        val inherited = if (styles.isDefault(styleId) || styles.blockStyle(styleId) != null) emptyList() else styles.chain(styleId).filter { it.w("default") != "1" }.mapNotNull { it.kid("rPr") }
        val out = ArrayList<TextRun>()
        for (piece in pieces) {
            if (piece !is Piece.Text) continue
            val run = textRun(piece, inherited)
            val last = out.lastOrNull()
            if (last != null && last.copy(text = "") == run.copy(text = "")) out[out.lastIndex] = last.copy(text = last.text + run.text) else out += run
        }
        return out
    }

    private fun textRun(piece: Piece.Text, inherited: List<Element>): TextRun {
        val own = piece.run.kid("rPr")
        val all = listOfNotNull(own) + styles.chain(own?.value("rStyle")).mapNotNull { it.kid("rPr") } + inherited
        fun flag(name: String) = all.firstNotNullOfOrNull { it.flag(name) } == true
        val link = piece.hyperlink?.let { h -> rels.list.firstOrNull { it.id == h.relId("id") && it.external }?.target ?: h.w("anchor").takeIf { it.isNotBlank() }?.let { "#$it" } }
        val underline = all.firstNotNullOfOrNull { it.value("u") }
        return TextRun(
            text = piece.text, bold = flag("b"), italic = flag("i"), strike = flag("strike") || flag("dstrike"),
            underline = underline != null && underline != "none",
            colorArgb = all.firstNotNullOfOrNull { it.kid("color") }?.let { color(it.w("val")) },
            highlightArgb = own?.value("highlight")?.takeIf { it != "none" }?.let { HIGHLIGHTS[it.lowercase()] ?: 0xFFFFE9A0.toInt() } ?: color(own?.kid("shd")?.w("fill")),
            fontSizeSp = all.firstNotNullOfOrNull { it.value("sz") }?.toFloatOrNull()?.div(2)?.takeIf { it != styles.defaultSize || own?.kid("sz") != null },
            fontFamily = own?.kid("rFonts")?.let { it.w("ascii").ifBlank { it.w("hAnsi") } }?.ifBlank { null },
            script = when (all.firstNotNullOfOrNull { it.value("vertAlign") }) { "superscript" -> TextScript.SUPERSCRIPT; "subscript" -> TextScript.SUBSCRIPT; else -> TextScript.NORMAL },
            link = link,
            extra = own?.kids()?.filter { it.namespaceURI == W && (it.localName !in KNOWN_RUN || (it.localName == "rFonts" && it.w("ascii").isBlank() && it.w("hAnsi").isBlank())) }?.joinToString("") { e ->
                buildString {
                    append("<w:${e.localName}")
                    for (i in 0 until e.attributes.length) e.attributes.item(i).let { a -> if (a.namespaceURI == W) append(""" w:${a.localName}="${escapeXml(a.nodeValue)}"""") }
                    append("/>")
                }
            }?.ifBlank { null },
        )
    }

    /** Pictures in a drawing, in the form this app can show; Word stores newer drawings twice, once for old versions. */
    private fun visible(obj: Element): Element = if (obj.localName == "AlternateContent") obj.kid("Choice") ?: obj.kid("Fallback") ?: obj else obj

    private fun pictures(obj: Element): List<String> {
        val shown = visible(obj)
        val blips = shown.deep("blip").filter { b -> rels.target(b.relId("embed")) in parts }
        val docPr = shown.deep("docPr").firstOrNull()
        val about = docPr?.attr("descr")?.ifBlank { null } ?: docPr?.attr("title").orEmpty()
        val out = ArrayList<String>()
        fun keep(rid: String, w: Long?, h: Long?, crop: SlideCrop?, turn: Float = 0f) {
            val path = rels.target(rid) ?: return
            media.getOrPut(path) { parts.getValue(path) }
            val meta = WordImageMeta(relationshipId = rid, targetPath = path, contentType = imageType(path), description = about, afterBlockIndex = blocks.size, widthEmu = w, heightEmu = h, crop = crop, rotation = turn)
            images += meta; out += meta.id
        }
        for (b in blips) {
            val outer = if (blips.size == 1) shown.deep("extent").firstOrNull { it.namespaceURI == WP } else null
            val frame = outer ?: generateSequence(b.parentNode as? Element) { it.parentNode as? Element }.takeWhile { it !== shown }.firstOrNull { it.localName == "pic" }?.at("spPr", "xfrm", "ext")
            val cut = (b.parentNode as? Element)?.kid("srcRect")
            val turn = ((b.parentNode?.parentNode as? Element)?.at("spPr", "xfrm")?.attr("rot")?.toFloatOrNull() ?: 0f) / 60_000f
            fun edge(n: String) = (cut?.attr(n)?.toFloatOrNull() ?: 0f) / 100_000f
            keep(b.relId("embed")!!, frame?.attr("cx")?.toLongOrNull(), frame?.attr("cy")?.toLongOrNull(), SlideCrop(edge("l"), edge("t"), edge("r"), edge("b")).takeIf { it != SlideCrop() }, turn)
        }
        if (blips.isEmpty()) for (v in shown.deep("imagedata")) {
            val rid = v.relId("id") ?: continue
            if (rels.target(rid) !in parts) continue
            val css = (v.parentNode as? Element)?.attr("style").orEmpty()
            fun side(n: String) = Regex("(?:^|;)\\s*$n:([0-9.]+)(pt|in|px)?").find(css)?.let { m -> (m.groupValues[1].toDouble() * when (m.groupValues[2]) { "in" -> 914_400; "px" -> 9525; else -> 12_700 }).toLong() }
            keep(rid, side("width"), side("height"), null)
        }
        return out
    }

    /** Words for a drawing that stays in the file but cannot be edited here. */
    private fun note(obj: Element): String? {
        val shown = visible(obj)
        val text = shown.deep("txbxContent").flatMap { it.deep("p") }.joinToString("\n") { p -> pieces(p).filterIsInstance<Piece.Text>().joinToString("") { it.text } }.trim()
        val kind = shown.deep("graphicData").firstOrNull()?.attr("uri").orEmpty()
        return when {
            text.isNotEmpty() -> text
            kind.endsWith("/chart") || kind.endsWith("/chartex") -> "Chart"
            kind.endsWith("/diagram") -> "Diagram"
            obj.localName == "object" -> "Embedded object"
            shown.deep("line").isNotEmpty() || shown.deep("rect").any { it.attr("hr") != null || it.attributes.getNamedItemNS("urn:schemas-microsoft-com:office:office", "hr") != null } -> "Line"
            else -> "Drawing"
        }
    }

    private fun table(tbl: Element, at: Int) {
        val rows = tbl.kids("tr").map { tr ->
            tr.kids("tc").map { tc ->
                val pr = tc.kid("tcPr")
                val pictures = ArrayList<String>()
                val runs = ArrayList<TextRun>()
                tc.kids("p").forEachIndexed { i, p ->
                    val pieces = pieces(p)
                    if (i > 0) runs += TextRun("\n")
                    runs += runs(p, pieces)
                    pieces.filterIsInstance<Piece.Item>().filter { it.element.localName != "br" }.forEach { pictures += pictures(it.element) }
                }
                WordTableCell(
                    runs = runs.ifEmpty { listOf(TextRun()) }, alignment = tc.kid("p")?.let(::properties)?.alignment ?: BlockAlignment.START, imageIds = pictures,
                    span = pr?.value("gridSpan")?.toIntOrNull()?.coerceIn(1, 60) ?: 1,
                    mergedAbove = pr?.kid("vMerge")?.let { it.w("val") != "restart" } == true, fillArgb = color(pr?.kid("shd")?.w("fill")),
                )
            }
        }.filter { it.isNotEmpty() }
        if (rows.isEmpty()) return
        val table = WordTable(rows = rows, afterBlockIndex = blocks.lastIndex, columnShares = tbl.kid("tblGrid")?.kids("gridCol").orEmpty().map { it.w("w").toFloatOrNull() ?: 0f }.takeIf { g -> g.isNotEmpty() && g.all { it > 0 } }.orEmpty())
        tables += table
        // Plain-text formats and search read these lines.
        val lines = rows.map { row -> row.map { it.text }.filter { it.isNotBlank() } }.filter { it.isNotEmpty() }.map { it.joinToString("  ·  ") }
        lines.ifEmpty { listOf("") }.forEach { put(WordBlock(runs = listOf(TextRun(it)), tableId = table.id), at) }
    }

    companion object {
        private val KNOWN_RUN = setOf("rFonts", "b", "bCs", "i", "iCs", "strike", "dstrike", "color", "sz", "szCs", "highlight", "u", "shd", "vertAlign")
        val HIGHLIGHTS = mapOf("yellow" to 0xFFFFF176.toInt(), "green" to 0xFFA8E6A3.toInt(), "cyan" to 0xFF9FE4E8.toInt(), "magenta" to 0xFFF3A6D8.toInt(), "blue" to 0xFFA9C7FF.toInt(), "red" to 0xFFFFA8A0.toInt(), "lightgray" to 0xFFD9D9D9.toInt())
        fun imageType(path: String) = when (path.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "png" -> "image/png"; "jpg", "jpeg", "jfif" -> "image/jpeg"; "gif" -> "image/gif"; "webp" -> "image/webp"; "bmp" -> "image/bmp"
            "tif", "tiff" -> "image/tiff"; "svg" -> "image/svg+xml"; "emf" -> "image/x-emf"; "wmf" -> "image/x-wmf"; else -> "application/octet-stream"
        }
    }
}

// ---- writing -----------------------------------------------------------------------------------

internal class DocxWriter(private val doc: WordDocument) {
    private val source = doc.source ?: DocxSource(blank(doc), emptyMap(), emptyMap(), emptyMap(), WordHeaderFooterMeta(), Triple(12240, 15840, 1440))
    private val parts = LinkedHashMap(source.parts)
    private val main = SafeXml.parse(parts.getValue(MAIN), "The Word document is damaged")
    private val relsPath = PartRels.pathFor(MAIN)
    private val relsDoc = SafeXml.parse(parts[relsPath] ?: """<Relationships xmlns="$PKG_REL"/>""".toByteArray(), "Damaged relationships")
    private val types = SafeXml.parse(parts.getValue("[Content_Types].xml"), "Damaged content types")
    private val stylesDoc = SafeXml.parse(parts["word/styles.xml"] ?: """<w:styles xmlns:w="$W"/>""".toByteArray(), "Damaged styles")
    private val styles = Styles(parts["word/styles.xml"])
    private val addedStyles = HashMap<BlockStyle, String?>()
    private val images = doc.images.associateBy { it.id }
    private val tables = doc.tables.associateBy { it.id }
    private val body = main.documentElement.kid("body") ?: throw DocumentException("The Word document body is missing")
    private val originals = body.kids()
    private val tablesDone = HashSet<String>()
    private var numberingDoc: Document? = null
    private var bulletNum = ""
    private var countingAbstract = ""
    /** List settings of the paragraph written last, so a list carries on instead of starting again. */
    private val openLists = HashMap<BlockStyle, Element>()
    private var nextId = 1

    fun write(): ByteArray {
        val sect = originals.lastOrNull { it.localName == "sectPr" }
        val own = originals.map { it.cloneNode(true) as Element }
        while (body.firstChild != null) body.removeChild(body.firstChild!!)
        val byElement = source.places.values.groupBy { it.element }
        val done = HashSet<Int>()
        val blocks = doc.blocks
        fun quiet(from: Int) { // Bookmarks and the like between paragraphs travel with the paragraph after them.
            var j = from
            while (j - 1 >= 0 && j - 1 !in byElement && j - 1 !in done && originals[j - 1].localName != "sectPr") j--
            for (k in j until from) { done += k; body.appendChild(own[k]) }
        }
        nextId = main.documentElement.let { 1 + originals.flatMap { e -> e.deep("docPr") }.mapNotNull { it.attr("id")?.toIntOrNull() }.filter { it < 1_000_000_000 }.let { ids -> ids.maxOrNull() ?: 0 } }
        var i = 0
        while (i < blocks.size) {
            val block = blocks[i]
            val place = source.places[block.id]
            if (place == null || place.element in done) { fresh(block); i++; continue }
            var j = i + 1
            while (j < blocks.size && source.places[blocks[j].id]?.element == place.element) j++
            val here = blocks.subList(i, j)
            val before = byElement.getValue(place.element)
            done += place.element
            quiet(place.element)
            val element = own[place.element]
            val untouched = here.size == before.size && here.all { same(it) }
            when (element.localName) {
                "p" -> { if (!untouched) patchParagraph(element, here); append(element, here.first().style) }
                "tbl" -> tables[block.tableId]?.let { t -> if (tablesDone.add(t.id)) append(patchTable(element, source.tables.getValue(t.id), t)) }
                else -> if (untouched || here.map { it.id }.toSet() == before.map { it.block.id }.toSet() && here.all { same(it) }) {
                    here.mapNotNull { it.tableId }.forEach(tablesDone::add); append(element)
                } else here.forEach(::fresh)
            }
            i = j
        }
        quiet(originals.size - if (sect != null) 1 else 0)
        for (table in doc.tables) if (table.id !in source.tables && tablesDone.add(table.id)) append(freshTable(table))
        // Word needs a paragraph at the end.
        if (body.kids().lastOrNull()?.localName != "p") append(one("<w:p/>"))
        section(sect?.cloneNode(true) as Element?)
        return save()
    }

    private fun same(block: WordBlock): Boolean {
        val was = source.places[block.id]?.block ?: return false
        if (block.imageId != null) return block == was && images[block.imageId] == source.images[block.imageId]
        if (block.tableId != null) return tables[block.tableId]?.copy(afterBlockIndex = 0) == source.tables[block.tableId]?.copy(afterBlockIndex = 0)
        return block == was
    }

    private fun append(e: Element, style: BlockStyle? = null) {
        // Word joins two tables that touch.
        if (e.localName == "tbl" && (body.lastChild as? Element)?.localName == "tbl") body.appendChild(one("<w:p/>"))
        body.appendChild(e)
        if (e.localName == "p") {
            val num = e.at("pPr", "numPr")
            if (num == null || style == null) openLists.clear() else openLists[style] = num
        } else openLists.clear()
    }

    private fun one(xml: String): Element = nodes(xml).first()
    private fun nodes(xml: String): List<Element> =
        SafeXml.parse("""<x xmlns:w="$W" xmlns:r="$REL" xmlns:wp="$WP" xmlns:a="$DML" xmlns:pic="$PIC">$xml</x>""".toByteArray(), "Internal fragment").documentElement.kids().map { main.importNode(it, true) as Element }

    // ---- one block ------------------------------------------------------------------------------

    private fun fresh(block: WordBlock) {
        val table = block.tableId
        val picture = block.imageId?.let(images::get)
        when {
            table != null -> tables[table]?.let { if (tablesDone.add(it.id)) append(freshTable(it)) }
            block.isPageBreakBlock -> append(one("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>"""))
            block.imageId != null -> if (picture != null) drawing(picture)?.let { xml ->
                append(one("<w:p>${jc(block.alignment)?.let { "<w:pPr><w:jc w:val=\"$it\"/></w:pPr>" }.orEmpty()}$xml</w:p>"))
            }
            block.note != null -> { // Moved or copied: the drawing itself comes along, untouched.
                val from = source.places[block.id] ?: source.places[block.like] ?: return
                val item = pieces(originals[from.element]).filterIsInstance<Piece.Item>().firstOrNull { it.index == from.item } ?: return
                val p = one("<w:p><w:r/></w:p>")
                p.kid("r")!!.appendChild(item.element.cloneNode(true))
                append(p)
            }
            else -> {
                val from = source.places[block.id] ?: source.places[block.like]
                val p = one("<w:p/>")
                val old = from?.let { originals[it.element] }?.takeIf { it.localName == "p" }?.kid("pPr")
                if (old != null) p.appendChild((old.cloneNode(true) as Element).also { c -> c.kid("sectPr")?.let(c::removeChild) })
                setProperties(p, from?.block?.takeIf { old != null }, block)
                runs(block.runs).forEach(p::appendChild)
                append(p, block.style)
            }
        }
    }

    private fun patchParagraph(p: Element, here: List<WordBlock>) {
        val was = source.places.getValue(here.first().id).element
        val all = source.places.values.filter { it.element == was }
        val items = pieces(p).filterIsInstance<Piece.Item>()
        val wanted = here.map { source.places.getValue(it.id).item }.toSet()
        for (item in items) if (item.index !in wanted && all.any { it.item == item.index }) {
            item.element.parentNode!!.removeChild(item.element)
            if (item.run.kids().none { it.localName != "rPr" }) item.run.parentNode?.removeChild(item.run)
        }
        val text = here.firstOrNull { source.places.getValue(it.id).item == -1 }
        val oldText = all.firstOrNull { it.item == -1 }?.block
        if (text == null && oldText != null) setRuns(p, emptyList()) else if (text != null && text.runs != oldText?.runs) setRuns(p, text.runs)
        val lead = text ?: here.first()
        if (!lead.isPageBreakBlock) setProperties(p, source.places.getValue(lead.id).block, lead)
        for (block in here) {
            val now = images[block.imageId] ?: continue
            val old = source.images[block.imageId] ?: continue
            if (now == old) continue
            val item = items.firstOrNull { it.index == source.places.getValue(block.id).item } ?: continue
            val replacement = if (now.targetPath != old.targetPath || now.crop != old.crop || item.element.deep("blip").size != 1) drawing(now)?.let { one(it).kid("drawing") } else null
            if (replacement != null) { item.element.parentNode!!.replaceChild(replacement, item.element); continue }
            for (e in item.element.deep("extent") + item.element.deep("spPr").mapNotNull { it.at("xfrm", "ext") }) {
                now.widthEmu?.let { e.setAttribute("cx", "$it") }; now.heightEmu?.let { e.setAttribute("cy", "$it") }
            }
            if (now.rotation != old.rotation) {
                for (e in item.element.deep("spPr").mapNotNull { it.kid("xfrm") }) if (now.rotation == 0f) e.removeAttribute("rot") else e.setAttribute("rot", "${turnOf(now)}")
                for (box in item.element.deep("inline") + item.element.deep("anchor")) {
                    val spare = spare(now)
                    (box.kid("effectExtent") ?: main.createElementNS(WP, "wp:effectExtent").also { box.insertBefore(it, box.kid("extent")?.nextSibling) }).apply { setAttribute("l", "${spare.first}"); setAttribute("r", "${spare.first}"); setAttribute("t", "${spare.second}"); setAttribute("b", "${spare.second}") }
                }
            }
        }
    }

    /** Puts new text into a paragraph and leaves its pictures, notes and bookmarks where they are. */
    private fun setRuns(p: Element, runs: List<TextRun>) {
        val keepers = OBJECTS + setOf("footnoteReference", "endnoteReference", "commentReference")
        fun keeps(e: Element) = e.localName in setOf("pPr", "bookmarkStart", "bookmarkEnd", "commentRangeStart", "commentRangeEnd") ||
            keepers.any { e.deep(it).isNotEmpty() } || e.deep("br").any { it.w("type") == "page" }
        var spot: Node? = null
        for (child in p.kids()) {
            if (child.localName == "pPr") continue
            val hasText = child.localName == "r" || child.localName in WRAPPERS
            if (!keeps(child)) { if (spot == null && hasText) { spot = main.createComment("text"); p.insertBefore(spot, child) }; p.removeChild(child); continue }
            for (r in if (child.localName == "r") listOf(child) else child.deep("r")) {
                if (generateSequence(r.parentNode as? Element) { it.parentNode as? Element }.takeWhile { it !== p }.any { it.localName in OBJECTS }) continue
                val plain = r.kids().filter { it.localName in setOf("t", "tab", "cr", "noBreakHyphen", "fldChar", "instrText") || (it.localName == "br" && it.w("type") != "page") }
                if (plain.isNotEmpty() && spot == null) { spot = main.createComment("text"); p.insertBefore(spot, child) }
                plain.forEach(r::removeChild)
            }
        }
        runs(runs).forEach { p.insertBefore(it, spot) }
        spot?.let(p::removeChild)
    }

    private fun jc(a: BlockAlignment) = when (a) { BlockAlignment.START -> null; BlockAlignment.CENTER -> "center"; BlockAlignment.END -> "right"; BlockAlignment.JUSTIFY -> "both" }

    private fun setProperties(p: Element, was: WordBlock?, now: WordBlock) {
        val list = now.style == BlockStyle.BULLET || now.style == BlockStyle.NUMBERED
        val restyle = was == null && now.style != BlockStyle.BODY || was != null && was.style != now.style
        val reindent = was?.indent ?: 0 != now.indent
        val realign = was?.alignment ?: BlockAlignment.START != now.alignment
        if (!restyle && !reindent && !realign) return
        val pPr = p.kid("pPr") ?: (one("<w:pPr/>").also { p.insertBefore(it, p.firstChild) })
        fun set(name: String, xml: String?) {
            pPr.kid(name)?.let(pPr::removeChild)
            if (xml == null) return
            val after = PARAGRAPH_ORDER.drop(PARAGRAPH_ORDER.indexOf(name) + 1).toSet()
            pPr.insertBefore(one(xml), pPr.kids().firstOrNull { it.localName in after })
        }
        if (restyle) {
            set("pStyle", styleId(now.style)?.let { """<w:pStyle w:val="$it"/>""" })
            set("ind", null)
            if (list) {
                val carry = openLists[now.style]?.value("numId")
                set("numPr", """<w:numPr><w:ilvl w:val="${now.indent.coerceIn(0, MAX_INDENT)}"/><w:numId w:val="${carry ?: newList(now.style)}"/></w:numPr>""")
            } else set("numPr", if (was != null && pPr.kid("numPr") == null && was.style in setOf(BlockStyle.BULLET, BlockStyle.NUMBERED) && styleId(now.style) == null) """<w:numPr><w:numId w:val="0"/></w:numPr>""" else null)
        }
        if (list) {
            if (reindent) (pPr.kid("numPr") ?: one("""<w:numPr><w:ilvl w:val="0"/></w:numPr>""").also { pPr.insertBefore(it, pPr.kids().firstOrNull { k -> k.localName != "pStyle" }) }).let { n ->
                val level = n.kid("ilvl") ?: one("<w:ilvl/>").also { n.insertBefore(it, n.firstChild) }
                level.setAttributeNS(W, "w:val", "${now.indent.coerceIn(0, MAX_INDENT)}")
            }
        } else if (reindent || (restyle && now.indent > 0)) set("ind", now.indent.takeIf { it > 0 }?.let { """<w:ind w:left="${it.coerceAtMost(MAX_INDENT) * INDENT_TWIPS}"/>""" })
        if (realign) set("jc", """<w:jc w:val="${jc(now.alignment) ?: "left"}"/>""")
    }

    private fun runs(runs: List<TextRun>): List<Element> = nodes(runs.filter { it.text.isNotEmpty() }.joinToString("") { run ->
        val r = runXml(run)
        when {
            run.link == null -> r
            run.link.startsWith("#") -> """<w:hyperlink w:anchor="${escapeXml(run.link.drop(1))}">$r</w:hyperlink>"""
            else -> """<w:hyperlink r:id="${relationship("hyperlink", run.link, external = true)}">$r</w:hyperlink>"""
        }
    })

    private fun runXml(run: TextRun): String = buildString {
        val props = LinkedHashMap<String, String>()
        run.extra?.let { x -> nodes(x).forEach { e -> props[e.localName] = Regex("<w:${e.localName}\\b[^>]*/>").find(x)!!.value } }
        run.fontFamily?.let { val f = escapeXml(it); props["rFonts"] = """<w:rFonts w:ascii="$f" w:hAnsi="$f" w:cs="$f"/>""" }
        if (run.bold) props["b"] = "<w:b/>"
        if (run.italic) props["i"] = "<w:i/>"
        if (run.strike) props["strike"] = "<w:strike/>"
        run.colorArgb?.let { props["color"] = """<w:color w:val="${hexRgb(it)}"/>""" }
        run.fontSizeSp?.let { props["sz"] = """<w:sz w:val="${Math.round(it * 2).coerceIn(2, 800)}"/>""" }
        run.highlightArgb?.let { h ->
            val name = DocxReader.HIGHLIGHTS.entries.firstOrNull { it.value == h }?.key
            if (name != null) props["highlight"] = """<w:highlight w:val="${if (name == "lightgray") "lightGray" else name}"/>""" else props["shd"] = """<w:shd w:val="clear" w:color="auto" w:fill="${hexRgb(h)}"/>"""
        }
        if (run.underline) props["u"] = """<w:u w:val="single"/>"""
        if (run.script != TextScript.NORMAL) props["vertAlign"] = """<w:vertAlign w:val="${run.script.name.lowercase()}"/>"""
        append("<w:r>")
        if (props.isNotEmpty()) append("<w:rPr>").append(props.entries.sortedBy { e -> RUN_ORDER.indexOf(e.key).let { if (it < 0) RUN_ORDER.size else it } }.joinToString("") { it.value }).append("</w:rPr>")
        run.text.split('\n').forEachIndexed { i, line ->
            if (i > 0) append("<w:br/>")
            line.split('\t').forEachIndexed { k, part ->
                if (k > 0) append("<w:tab/>")
                if (part.isNotEmpty()) append("""<w:t xml:space="preserve">${escapeXml(part)}</w:t>""")
            }
        }
        append("</w:r>")
    }

    private fun turnOf(img: WordImageMeta): Long = (((img.rotation % 360) + 360) % 360 * 60_000).toLong()

    /** How far a turned picture reaches past its own frame, sideways and up and down. */
    private fun spare(img: WordImageMeta): Pair<Long, Long> {
        val a = Math.toRadians(img.rotation.toDouble()); val c = abs(cos(a)); val s = abs(sin(a))
        val w = (img.widthEmu ?: 3_810_000L).toDouble(); val h = (img.heightEmu ?: 2_540_000L).toDouble()
        return ((w * c + h * s - w) / 2).toLong().coerceAtLeast(0) to ((w * s + h * c - h) / 2).toLong().coerceAtLeast(0)
    }

    private fun drawing(img: WordImageMeta): String? {
        val reach = spare(img).let { if (img.rotation == 0f) "" else """<wp:effectExtent l="${it.first}" t="${it.second}" r="${it.first}" b="${it.second}"/>""" }
        val turn = if (img.rotation == 0f) "" else """ rot="${turnOf(img)}""""
        val rid = pictureRelationship(img) ?: return null
        val cx = img.widthEmu ?: 3_810_000L; val cy = img.heightEmu ?: 2_540_000L
        val id = nextId++
        val name = escapeXml(img.description.ifBlank { "Picture $id" })
        val cut = img.crop?.let { """<a:srcRect l="${(it.left * 100_000).toInt()}" t="${(it.top * 100_000).toInt()}" r="${(it.right * 100_000).toInt()}" b="${(it.bottom * 100_000).toInt()}"/>""" }.orEmpty()
        return """<w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="$cx" cy="$cy"/>$reach<wp:docPr id="$id" name="$name" descr="${escapeXml(img.description)}"/><a:graphic><a:graphicData uri="$PIC"><pic:pic><pic:nvPicPr><pic:cNvPr id="$id" name="$name"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="$rid"/>$cut<a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm$turn><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>"""
    }

    // ---- tables ---------------------------------------------------------------------------------

    private fun cellParagraphs(cell: WordTableCell): List<List<TextRun>> {
        val out = arrayListOf(ArrayList<TextRun>())
        for (run in cell.runs) run.text.split('\n').forEachIndexed { i, t -> if (i > 0) out += ArrayList<TextRun>(); if (t.isNotEmpty()) out.last() += run.copy(text = t) }
        return out
    }

    private fun freshTable(table: WordTable): Element {
        val columns = table.rows.maxOfOrNull { r -> r.sumOf { it.span } }?.coerceAtLeast(1) ?: 1
        val width = (doc.pageWidthTwips - doc.marginTwips * 2).coerceAtLeast(columns * 200)
        val shares = table.columnShares.takeIf { it.size == columns } ?: List(columns) { 1f }
        val grid = shares.map { (it / shares.sum() * width).toInt() }
        return one(buildString {
            append("""<w:tbl><w:tblPr><w:tblW w:w="5000" w:type="pct"/><w:tblBorders>""")
            for (side in listOf("top", "left", "bottom", "right", "insideH", "insideV")) append("""<w:$side w:val="single" w:sz="4" w:space="0" w:color="A6A6A6"/>""")
            append("</w:tblBorders></w:tblPr><w:tblGrid>")
            grid.forEach { append("""<w:gridCol w:w="$it"/>""") }
            append("</w:tblGrid>")
            table.rows.forEachIndexed { r, row ->
                append("<w:tr>")
                var c = 0
                for (cell in row) {
                    append("""<w:tc><w:tcPr><w:tcW w:w="${(c until minOf(c + cell.span, columns)).sumOf { grid[it] }}" w:type="dxa"/>""")
                    if (cell.span > 1) append("""<w:gridSpan w:val="${cell.span}"/>""")
                    if (cell.mergedAbove) append("<w:vMerge/>") else if (table.rows.getOrNull(r + 1)?.let { at(it, c) }?.mergedAbove == true) append("""<w:vMerge w:val="restart"/>""")
                    cell.fillArgb?.let { append("""<w:shd w:val="clear" w:color="auto" w:fill="${hexRgb(it)}"/>""") }
                    append("</w:tcPr>")
                    val align = jc(cell.alignment)?.let { "<w:pPr><w:jc w:val=\"$it\"/></w:pPr>" }.orEmpty()
                    val pictures = cell.imageIds.mapNotNull { images[it] }.mapNotNull(::drawing)
                    if (cell.text.isNotEmpty() || pictures.isEmpty()) cellParagraphs(cell).forEach { runs -> append("<w:p>$align${runs.joinToString("") { run -> runXml(run) }}</w:p>") }
                    pictures.forEach { append("<w:p>$align$it</w:p>") }
                    append("</w:tc>")
                    c += cell.span
                }
                append("</w:tr>")
            }
            append("</w:tbl>")
        })
    }

    private fun at(row: List<WordTableCell>, column: Int): WordTableCell? { var c = 0; for (cell in row) { if (c == column) return cell; c += cell.span }; return null }

    private fun patchTable(tbl: Element, was: WordTable, now: WordTable): Element {
        if (was.copy(afterBlockIndex = 0) == now.copy(afterBlockIndex = 0)) return tbl
        val trs = tbl.kids("tr").filter { it.kid("tc") != null }
        val from = arrayOfNulls<Int>(now.rows.size) // Which old row each new row continues.
        if (was.rows.size == now.rows.size) now.rows.indices.forEach { from[it] = it } else {
            var a = 0; while (a < was.rows.size && a < now.rows.size && was.rows[a] == now.rows[a]) { from[a] = a; a++ }
            var z = 0; while (z < was.rows.size - a && z < now.rows.size - a && was.rows[was.rows.lastIndex - z] == now.rows[now.rows.lastIndex - z]) { from[now.rows.lastIndex - z] = was.rows.lastIndex - z; z++ }
            for (k in a until now.rows.size - z) if (k < was.rows.size - z) from[k] = k
        }
        var model = 0
        val plan = now.rows.mapIndexed { r, row -> model = from[r] ?: model; Triple(row, model, from[r] != null) }
        if (trs.size != was.rows.size || plan.any { (row, m, _) -> row.map { it.span } != was.rows[m].map { it.span } }) return freshTable(now)
        val rows = plan.map { (row, m, own) ->
            (if (own) trs[m] else trs[m].cloneNode(true) as Element).also { tr ->
                tr.kids("tc").forEachIndexed { c, tc ->
                    // A copied row only lends its look.
                    val old = was.rows[m][c]
                    if (!own) { tc.kids("p").drop(1).forEach(tc::removeChild); tc.kid("p")?.let { p -> p.kids().filter { it.localName != "pPr" }.forEach(p::removeChild) }; tc.at("tcPr", "vMerge")?.let { it.parentNode!!.removeChild(it) } }
                    if (!own || row[c] != old) patchCell(tc, if (own) old else old.copy(runs = emptyList(), imageIds = emptyList()), row[c])
                }
            }
        }
        tbl.kids("tr").forEach(tbl::removeChild)
        rows.forEach(tbl::appendChild)
        return tbl
    }

    private fun patchCell(tc: Element, was: WordTableCell, now: WordTableCell) {
        if (was.runs != now.runs) {
            val lines = cellParagraphs(now)
            val ps = tc.kids("p").toMutableList()
            while (ps.size < lines.size) {
                val p = one("<w:p/>")
                ps.lastOrNull()?.kid("pPr")?.let { p.appendChild(it.cloneNode(true)) }
                tc.insertBefore(p, ps.lastOrNull()?.nextSibling); ps += p
            }
            ps.forEachIndexed { i, p -> if (i < lines.size) setRuns(p, lines[i]) else if (pieces(p).none { it is Piece.Item }) tc.removeChild(p) else setRuns(p, emptyList()) }
        }
        if (was.alignment != now.alignment) tc.kids("p").forEach { setProperties(it, WordBlock(alignment = was.alignment), WordBlock(alignment = now.alignment)) }
        if (was.fillArgb != now.fillArgb) {
            val pr = tc.kid("tcPr") ?: one("<w:tcPr/>").also { tc.insertBefore(it, tc.firstChild) }
            pr.kid("shd")?.let(pr::removeChild)
            now.fillArgb?.let { f -> pr.insertBefore(one("""<w:shd w:val="clear" w:color="auto" w:fill="${hexRgb(f)}"/>"""), pr.kids().firstOrNull { it.localName in setOf("noWrap", "tcMar", "textDirection", "tcFitText", "vAlign", "hideMark") }) }
        }
        for (id in now.imageIds - was.imageIds.toSet()) images[id]?.let(::drawing)?.let { tc.appendChild(one("<w:p>$it</w:p>")) }
    }

    // ---- shared parts ---------------------------------------------------------------------------

    private fun relationship(type: String, target: String, external: Boolean = false): String {
        val full = "$REL/$type"
        val list = relsDoc.documentElement.kids("Relationship")
        list.firstOrNull { it.getAttribute("Type") == full && it.getAttribute("Target") == target }?.let { return it.getAttribute("Id") }
        val used = list.map { it.getAttribute("Id") }.toSet()
        val id = generateSequence(list.size + 1) { it + 1 }.map { "rId$it" }.first { it !in used }
        relsDoc.documentElement.appendChild(relsDoc.createElementNS(PKG_REL, "Relationship").apply {
            setAttribute("Id", id); setAttribute("Type", full); setAttribute("Target", target); if (external) setAttribute("TargetMode", "External")
        })
        return id
    }

    private fun pictureRelationship(img: WordImageMeta): String? {
        val known = PartRels("word", relsDoc.toBytes()).list.firstOrNull { it.type.endsWith("/image") && it.target == img.targetPath }
        if (known != null && img.targetPath in parts) return known.id
        val bytes = doc.embeddedMedia[img.targetPath] ?: return null
        val ext = img.targetPath.substringAfterLast('.', "png").lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.ifEmpty { "png" }
        val path = img.targetPath.takeIf { Regex("word/media/[A-Za-z0-9._-]+").matches(it) } ?: "word/media/${UUID.randomUUID()}.$ext"
        parts[path] = bytes
        contentDefault(ext, img.contentType.ifBlank { DocxReader.imageType(path) })
        return relationship("image", path.removePrefix("word/"))
    }

    private fun contentDefault(ext: String, type: String) {
        val root = types.documentElement
        if (root.kids("Default").any { it.getAttribute("Extension").equals(ext, true) }) return
        root.insertBefore(types.createElementNS(CT, "Default").apply { setAttribute("Extension", ext); setAttribute("ContentType", type) }, root.firstChild)
    }

    private fun contentOverride(part: String, kind: String) {
        val root = types.documentElement
        if (root.kids("Override").any { it.getAttribute("PartName") == "/$part" }) return
        root.appendChild(types.createElementNS(CT, "Override").apply { setAttribute("PartName", "/$part"); setAttribute("ContentType", "application/vnd.openxmlformats-officedocument.wordprocessingml.$kind+xml") })
    }

    private fun styleId(style: BlockStyle): String? = addedStyles.getOrPut(style) {
        val (names, id) = when (style) {
            BlockStyle.BODY -> return@getOrPut null
            BlockStyle.TITLE -> listOf("Title") to "Title"
            BlockStyle.HEADING_1 -> listOf("heading 1") to "Heading1"
            BlockStyle.HEADING_2 -> listOf("heading 2") to "Heading2"
            BlockStyle.HEADING_3 -> listOf("heading 3") to "Heading3"
            BlockStyle.QUOTE -> listOf("Quote") to "Quote"
            BlockStyle.BULLET, BlockStyle.NUMBERED -> listOf("List Paragraph") to "ListParagraph"
        }
        styles.idNamed(*names.toTypedArray()) ?: run {
            val ours = SafeXml.parse(DEFAULT_STYLES.toByteArray(), "Internal styles").documentElement.kids("style").first { it.w("styleId") == id }
            val copy = stylesDoc.importNode(ours, true) as Element
            val taken = stylesDoc.documentElement.kids("style").map { it.w("styleId") }.toSet()
            val free = if (id in taken) "Kite$id" else id
            copy.setAttributeNS(W, "w:styleId", free)
            val normal = stylesDoc.documentElement.kids("style").firstOrNull { it.w("type") == "paragraph" && it.w("default") == "1" }?.w("styleId")
            copy.kid("basedOn")?.let { b -> if (normal == null) copy.removeChild(b) else b.setAttributeNS(W, "w:val", normal) }
            stylesDoc.documentElement.appendChild(copy)
            free
        }
    }

    /** A list of its own, counting from one. */
    private fun newList(style: BlockStyle): String {
        val d = numberingDoc ?: SafeXml.parse(parts["word/numbering.xml"] ?: """<w:numbering xmlns:w="$W"/>""".toByteArray(), "Damaged numbering").also { d ->
            numberingDoc = d
            val root = d.documentElement
            var next = (root.kids("abstractNum").mapNotNull { it.w("abstractNumId").toIntOrNull() }.maxOrNull() ?: -1) + 1
            val firstNum = root.kids().firstOrNull { it.localName != "abstractNum" && it.localName != "numPicBullet" }
            fun abstract(numbered: Boolean): String {
                val id = "${next++}"
                val xml = buildString {
                    append("""<w:abstractNum xmlns:w="$W" w:abstractNumId="$id"><w:multiLevelType w:val="hybridMultilevel"/>""")
                    for (level in 0..MAX_INDENT) {
                        val format = if (numbered) listOf("decimal", "lowerLetter", "lowerRoman")[level % 3] else "bullet"
                        append("""<w:lvl w:ilvl="$level"><w:start w:val="1"/><w:numFmt w:val="$format"/><w:lvlText w:val="${if (numbered) "%${level + 1}." else listOf("•", "◦", "▪")[level % 3]}"/><w:lvlJc w:val="left"/><w:pPr><w:ind w:left="${INDENT_TWIPS * (level + 1)}" w:hanging="360"/></w:pPr></w:lvl>""")
                    }
                    append("</w:abstractNum>")
                }
                root.insertBefore(d.importNode(SafeXml.parse(xml.toByteArray(), "Internal").documentElement, true), firstNum)
                return id
            }
            bulletNum = abstract(false); countingAbstract = abstract(true)
        }
        val root = d.documentElement
        val id = "${(root.kids("num").mapNotNull { it.w("numId").toIntOrNull() }.maxOrNull() ?: 0) + 1}"
        val counting = style == BlockStyle.NUMBERED
        val restart = if (counting) (0..MAX_INDENT).joinToString("") { """<w:lvlOverride w:ilvl="$it"><w:startOverride w:val="1"/></w:lvlOverride>""" } else ""
        val num = SafeXml.parse("""<w:num xmlns:w="$W" w:numId="$id"><w:abstractNumId w:val="${if (counting) countingAbstract else bulletNum}"/>$restart</w:num>""".toByteArray(), "Internal").documentElement
        root.insertBefore(d.importNode(num, true), root.kids().lastOrNull { it.localName == "num" }?.nextSibling ?: root.kids().firstOrNull { it.localName !in setOf("abstractNum", "numPicBullet") })
        return id
    }

    private fun section(existing: Element?) {
        val sect = existing ?: one("<w:sectPr/>")
        body.appendChild(sect)
        val hf = doc.headerFooter; val old = source.headerFooter
        fun part(kind: String, tag: String, text: String?, number: Boolean) {
            sect.kids("${kind}Reference").filter { it.w("type").ifBlank { "default" } == "default" }.forEach(sect::removeChild)
            if (text == null && !number) return
            val path = "word/kite-$kind.xml"
            val pageField = if (number) """<w:r><w:t xml:space="preserve">${if (text == null) "" else "   "}</w:t></w:r><w:fldSimple w:instr=" PAGE "><w:r><w:t>1</w:t></w:r></w:fldSimple>""" else ""
            val lines = text.orEmpty().split('\n')
            parts[path] = ("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:$tag xmlns:w="$W">""" + lines.withIndex().joinToString("") { (i, l) ->
                """<w:p><w:r><w:t xml:space="preserve">${escapeXml(l)}</w:t></w:r>${if (i == lines.lastIndex) pageField else ""}</w:p>"""
            } + "</w:$tag>").toByteArray()
            contentOverride(path, kind)
            sect.insertBefore(one("""<w:${kind}Reference w:type="default" r:id="${relationship(kind, "kite-$kind.xml")}"/>"""), sect.firstChild)
        }
        if (hf.footerText != old.footerText || hf.hasPageNumbers != old.hasPageNumbers) part("footer", "ftr", hf.footerText, hf.hasPageNumbers)
        if (hf.headerText != old.headerText) part("header", "hdr", hf.headerText, false)
        val (w, h, m) = source.page
        val sections = body.deep("sectPr")
        if (sect.kid("pgSz") == null || doc.pageWidthTwips != w || doc.pageHeightTwips != h) for (s in sections) {
            val e = s.kid("pgSz") ?: one("<w:pgSz/>").also { s.insertBefore(it, s.kids().firstOrNull { k -> k.localName !in SECTION_START }) }
            e.setAttributeNS(W, "w:w", "${doc.pageWidthTwips}"); e.setAttributeNS(W, "w:h", "${doc.pageHeightTwips}")
            if (doc.pageWidthTwips > doc.pageHeightTwips) e.setAttributeNS(W, "w:orient", "landscape") else e.removeAttributeNS(W, "orient")
        }
        if (sect.kid("pgMar") == null || doc.marginTwips != m) for (s in sections) {
            val e = s.kid("pgMar") ?: one("""<w:pgMar w:header="720" w:footer="720" w:gutter="0"/>""").also { s.insertBefore(it, s.kid("pgSz")?.nextSibling) }
            for (side in listOf("top", "right", "bottom", "left")) e.setAttributeNS(W, "w:$side", "${doc.marginTwips}")
        }
    }

    private fun save(): ByteArray {
        parts[MAIN] = main.toBytes()
        if (addedStyles.values.any { it != null }) { parts["word/styles.xml"] = stylesDoc.toBytes(); relationship("styles", "styles.xml"); contentOverride("word/styles.xml", "styles") }
        numberingDoc?.let { parts["word/numbering.xml"] = it.toBytes(); relationship("numbering", "numbering.xml"); contentOverride("word/numbering.xml", "numbering") }
        // A picture that was deleted should not stay hidden inside the file.
        val used = HashSet<String>()
        fun collect(e: Element) { for (i in 0 until e.attributes.length) e.attributes.item(i).let { if (it.namespaceURI == REL) used += it.nodeValue }; e.kids().forEach(::collect) }
        collect(main.documentElement)
        for (r in relsDoc.documentElement.kids("Relationship")) if (r.getAttribute("Type").substringAfterLast('/') in setOf("image", "header", "footer") && r.getAttribute("Id") !in used) relsDoc.documentElement.removeChild(r)
        parts[relsPath] = relsDoc.toBytes()
        parts["[Content_Types].xml"] = types.toBytes()
        val reached = parts.keys.filter { it.endsWith(".rels") }.flatMap { path ->
            val owner = path.replace("_rels/", "").removeSuffix(".rels")
            PartRels(owner.substringBeforeLast('/', ""), parts[path]).list.filter { !it.external }.map { it.target }
        }.toSet()
        parts.keys.filter { it.startsWith("word/media/") && it !in reached }.forEach(parts::remove)
        return ZipIo.write(parts.entries.sortedBy { if (it.key == "[Content_Types].xml") 0 else 1 }.map { it.key to it.value })
    }

    companion object {
        private val PARAGRAPH_ORDER = listOf("pStyle", "keepNext", "keepLines", "pageBreakBefore", "framePr", "widowControl", "numPr", "suppressLineNumbers", "pBdr", "shd", "tabs", "suppressAutoHyphens", "kinsoku", "wordWrap", "overflowPunct", "topLinePunct", "autoSpaceDE", "autoSpaceDN", "bidi", "adjustRightInd", "snapToGrid", "spacing", "ind", "contextualSpacing", "mirrorIndents", "suppressOverlap", "jc", "textDirection", "textAlignment", "textboxTightWrap", "outlineLvl", "divId", "cnfStyle", "rPr", "sectPr", "pPrChange")
        private val RUN_ORDER = listOf("rStyle", "rFonts", "b", "bCs", "i", "iCs", "caps", "smallCaps", "strike", "dstrike", "outline", "shadow", "emboss", "imprint", "noProof", "snapToGrid", "vanish", "webHidden", "color", "spacing", "w", "kern", "position", "sz", "szCs", "highlight", "u", "effect", "bdr", "shd", "fitText", "vertAlign", "rtl", "cs", "em", "lang", "eastAsianLayout", "specVanish", "oMath")
        private val SECTION_START = setOf("headerReference", "footerReference", "footnotePr", "endnotePr", "type")

        private fun blank(doc: WordDocument): Map<String, ByteArray> = linkedMapOf(
            "[Content_Types].xml" to """<Types xmlns="$CT"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/><Override PartName="/docProps/core.xml" ContentType="application/vnd.openxmlformats-package.core-properties+xml"/></Types>""".toByteArray(),
            "_rels/.rels" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="$PKG_REL"><Relationship Id="rId1" Type="$REL/officeDocument" Target="word/document.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties" Target="docProps/core.xml"/></Relationships>""".toByteArray(),
            MAIN to """<w:document xmlns:w="$W" xmlns:r="$REL" xmlns:wp="$WP" xmlns:a="$DML" xmlns:pic="$PIC"><w:body/></w:document>""".toByteArray(),
            "word/_rels/document.xml.rels" to """<Relationships xmlns="$PKG_REL"><Relationship Id="rId1" Type="$REL/styles" Target="styles.xml"/></Relationships>""".toByteArray(),
            "word/styles.xml" to DEFAULT_STYLES.toByteArray(),
            "docProps/core.xml" to """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><cp:coreProperties xmlns:cp="http://schemas.openxmlformats.org/package/2006/metadata/core-properties" xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>${escapeXml(doc.title)}</dc:title><dc:creator>Kite</dc:creator></cp:coreProperties>""".toByteArray(),
        )

        private fun style(id: String, name: String, pPr: String, rPr: String) =
            """<w:style w:type="paragraph" w:styleId="$id"><w:name w:val="$name"/><w:basedOn w:val="Normal"/><w:qFormat/><w:pPr>$pPr</w:pPr><w:rPr>$rPr</w:rPr></w:style>"""
        private val DEFAULT_STYLES = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:styles xmlns:w="$W"><w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/><w:qFormat/><w:pPr><w:spacing w:after="120" w:line="276" w:lineRule="auto"/></w:pPr><w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Calibri"/><w:sz w:val="22"/></w:rPr></w:style>""" +
            style("Title", "Title", """<w:spacing w:after="240" w:line="240" w:lineRule="auto"/>""", """<w:b/><w:sz w:val="52"/>""") +
            style("Heading1", "heading 1", """<w:keepNext/><w:spacing w:before="320" w:after="120" w:line="240" w:lineRule="auto"/><w:outlineLvl w:val="0"/>""", """<w:b/><w:sz w:val="34"/>""") +
            style("Heading2", "heading 2", """<w:keepNext/><w:spacing w:before="240" w:after="80" w:line="240" w:lineRule="auto"/><w:outlineLvl w:val="1"/>""", """<w:b/><w:sz w:val="28"/>""") +
            style("Heading3", "heading 3", """<w:keepNext/><w:spacing w:before="200" w:after="60" w:line="240" w:lineRule="auto"/><w:outlineLvl w:val="2"/>""", """<w:b/><w:sz w:val="24"/>""") +
            style("Quote", "Quote", """<w:ind w:left="720" w:right="720"/>""", """<w:i/><w:color w:val="555555"/>""") +
            style("ListParagraph", "List Paragraph", """<w:ind w:left="720"/><w:contextualSpacing/>""", "") + "</w:styles>"
    }
}
