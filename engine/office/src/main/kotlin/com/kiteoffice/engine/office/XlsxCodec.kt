package com.kiteoffice.engine.office

import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.Limits
import com.kiteoffice.engine.office.xml.Document
import com.kiteoffice.engine.office.xml.Element
import java.util.Locale
import kotlin.math.abs

private const val SML = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
private const val XDR = "http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing"
private const val PX = 9525L

/** The package a workbook was opened from. Saving changes only what was changed and leaves the rest of the file alone. */
class XlsxSource internal constructor(internal val parts: Map<String, ByteArray>, internal val sheets: Map<String, Sheet>, internal val styles: List<CellStyle>, internal val names: List<NamedRange>)

private val BUILTIN_NUM_FMTS = mapOf(
    0 to "General", 1 to "0", 2 to "0.00", 3 to "#,##0", 4 to "#,##0.00", 9 to "0%", 10 to "0.00%", 11 to "0.00E+00",
    14 to "mm-dd-yy", 15 to "d-mmm-yy", 16 to "d-mmm", 17 to "mmm-yy", 18 to "h:mm AM/PM", 19 to "h:mm:ss AM/PM", 20 to "h:mm", 21 to "h:mm:ss", 22 to "m/d/yy h:mm", 49 to "@",
)
/** Marks a list that Kite shows but does not change. */
internal const val FAR = -1
private val CELL_REF = Regex("^([A-Za-z]{1,3})(\\d+)$")
private fun xml(bytes: ByteArray): Document = SafeXml.parse(bytes, "The workbook XML is malformed")
private fun on(e: Element?): Boolean = e != null && e.attr("val").let { it == null || (it != "0" && !it.equals("false", true) && it != "none") }

/** Sizes of rows and columns as the file has them, in pixels. */
private class Metrics(sheet: Element) {
    private val format = sheet.kid("sheetFormatPr")
    private val defaultCol = format?.attr("defaultColWidth")?.toFloatOrNull()?.let { it * 7 } ?: 64f
    private val defaultRow = format?.attr("defaultRowHeight")?.toFloatOrNull()?.let { it * 4 / 3 } ?: 20f
    private val cols = sheet.kid("cols")?.kids().orEmpty().map { Triple(it.attr("min")?.toIntOrNull() ?: 0, it.attr("max")?.toIntOrNull() ?: 0, if (it.attr("hidden") == "1") 0f else (it.attr("width")?.toFloatOrNull()?.times(7) ?: 64f)) }
    private val rows = sheet.kid("sheetData")?.kids().orEmpty().mapNotNull { r -> (r.attr("r")?.toIntOrNull() ?: return@mapNotNull null) to (if (r.attr("hidden") == "1") 0f else r.attr("ht")?.toFloatOrNull()?.times(4)?.div(3) ?: return@mapNotNull null) }.toMap()
    fun col(i: Int) = cols.firstOrNull { i + 1 in it.first..it.second }?.third ?: defaultCol
    fun row(i: Int) = rows[i + 1] ?: defaultRow
}

internal class XlsxReader(private val zip: Map<String, ByteArray>) {
    private val media = LinkedHashMap<String, ByteArray>()
    private var theme: Map<String, Int> = emptyMap()

    fun read(): Workbook {
        val book = zip["xl/workbook.xml"]?.let(::xml)?.documentElement ?: throw DocumentException("This is not an Excel workbook: xl/workbook.xml is missing")
        val rels = PartRels.of(zip, "xl/workbook.xml")
        theme = rels.ofType("theme")?.let { zip[it] }?.let(::xml)?.documentElement?.at("themeElements", "clrScheme")?.kids().orEmpty()
            .mapNotNull { c -> c.kids().firstOrNull()?.let { v -> (v.attr("lastClr") ?: v.attr("val"))?.toIntOrNull(16)?.let { c.localName to (it or 0xFF000000.toInt()) } } }.toMap()
        val shared = (rels.ofType("sharedStrings") ?: "xl/sharedStrings.xml").let { zip[it] }?.let(::xml)?.documentElement?.kids("si").orEmpty().map(::plain)
        val styles = (rels.ofType("styles") ?: "xl/styles.xml").let { zip[it] }?.let(::xml)?.also { looks = looks(it) }?.let(::styles).orEmpty()
        val sheets = ArrayList<Sheet>()
        for ((i, node) in book.kid("sheets")?.kids("sheet").orEmpty().withIndex()) {
            val name = node.getAttribute("name").ifBlank { "Sheet ${i + 1}" }
            val part = rels.target(node.relId("id")) ?: "xl/worksheets/sheet${i + 1}.xml"
            val root = zip[part]?.let(::xml)?.documentElement
            sheets += if (root == null || root.localName != "worksheet") Sheet(name, part = part) else worksheet(name, part, root, shared, styles)
        }
        if (sheets.isEmpty()) sheets += Sheet("Sheet 1")
        val names = book.kid("definedNames")?.kids("definedName").orEmpty().mapNotNull { el ->
            val name = el.attr("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            NamedRange(name, el.textContent.trim().removePrefix("="), el.attr("localSheetId")?.toIntOrNull()?.takeIf { it in sheets.indices })
        }
        val active = book.kid("bookViews")?.kid("workbookView")?.attr("activeTab")?.toIntOrNull() ?: 0
        val source = XlsxSource(zip, sheets.mapNotNull { s -> s.part?.let { it to s } }.toMap(), styles, names)
        return Workbook("Untitled", sheets, active.coerceIn(0, sheets.lastIndex), names, media, source)
    }

    /** The words of a text item, without the phonetic hints East Asian files add. */
    private fun plain(si: Element): String = si.kids().joinToString("") { k -> when (k.localName) { "t" -> k.textContent; "r" -> k.kid("t")?.textContent.orEmpty(); else -> "" } }

    private fun color(e: Element?): Int? {
        if (e == null || e.attr("auto") == "1") return null
        val base = e.attr("rgb")?.takeLast(6)?.toIntOrNull(16)?.or(0xFF000000.toInt())
            ?: e.attr("theme")?.toIntOrNull()?.let { theme[THEME.getOrNull(it)] }
            ?: e.attr("indexed")?.toIntOrNull()?.let { INDEXED.getOrNull(if (it < 8) it + 8 else it)?.or(0xFF000000.toInt()) } ?: return null
        val tint = e.attr("tint")?.toFloatOrNull() ?: 0f
        return if (tint == 0f) base else DmlColors.hsl(base) { h, s, l -> Triple(h, s, if (tint < 0) l * (1 + tint) else l * (1 - tint) + tint) }
    }

    private class Font(val bold: Boolean, val italic: Boolean, val underline: Boolean, val strike: Boolean, val size: Float?, val color: Int?)

    private var looks: List<RuleLook> = emptyList()

    /** The looks that colour rules give to cells. */
    private fun looks(doc: Document): List<RuleLook> = doc.documentElement.kid("dxfs")?.kids("dxf").orEmpty().map { d ->
        val fill = d.at("fill", "patternFill")?.takeUnless { it.attr("patternType") == "none" }
        RuleLook(fill?.let { color(it.kid("bgColor")) ?: color(it.kid("fgColor")) }, color(d.at("font", "color")), on(d.at("font", "b")))
    }

    private fun areas(text: String?): List<CellRange> = text.orEmpty().split(' ').mapNotNull { if (it.isEmpty()) null else CellRange.parse(it) }

    private fun rules(root: Element): List<ColorRule> = root.kids("conditionalFormatting").flatMap { box -> box.kids("cfRule").map { box to it } }.mapIndexedNotNull { i, (box, el) ->
        val at = areas(box.attr("sqref")).ifEmpty { return@mapIndexedNotNull null }
        val scale = el.kid("colorScale") ?: el.kid("dataBar")
        val colors = scale?.kids("color").orEmpty().map { color(it) ?: 0 }
        fun yes(name: String) = el.attr(name) in setOf("1", "true")
        ColorRule(
            at, el.attr("type") ?: return@mapIndexedNotNull null, el.attr("operator"), el.kids("formula").map { FormulaRefs.removeExcelPrefixes(it.textContent.trim()) },
            look = (el.attr("dxfId")?.toIntOrNull()?.let(looks::getOrNull) ?: RuleLook()).let { if (el.kid("dataBar") != null) it.copy(barColor = colors.firstOrNull() ?: 0) else it },
            stops = scale?.kids("cfvo").orEmpty().mapIndexed { n, v -> ScaleStop(v.attr("type") ?: "min", v.attr("val"), colors.getOrElse(n) { 0 }) },
            text = el.attr("text"), rank = el.attr("rank")?.toIntOrNull() ?: 10, percent = yes("percent"), bottom = yes("bottom"),
            above = el.attr("aboveAverage") !in setOf("0", "false"), orEqual = yes("equalAverage"), stop = yes("stopIfTrue"), priority = el.attr("priority")?.toIntOrNull() ?: (i + 1), origin = i,
        )
    }

    private fun lists(root: Element): List<ListRule> {
        val own = root.kid("dataValidations")?.kids("dataValidation").orEmpty().mapIndexedNotNull { i, el ->
            if (el.attr("type") != "list") null else ListRule(areas(el.attr("sqref")).ifEmpty { return@mapIndexedNotNull null }, el.kid("formula1")?.textContent?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapIndexedNotNull null, i)
        }
        // Lists that take their choices from another sheet may sit in Excel's extension block.
        val far = root.kid("extLst")?.deep("dataValidation").orEmpty().mapNotNull { el ->
            if (el.attr("type") != "list") null else ListRule(areas(el.deep("sqref").firstOrNull()?.textContent).ifEmpty { return@mapNotNull null }, el.deep("f").firstOrNull()?.textContent?.trim() ?: return@mapNotNull null, FAR)
        }
        return far + own
    }

    private fun styles(doc: Document): List<CellStyle> {
        val root = doc.documentElement
        val formats = HashMap(BUILTIN_NUM_FMTS)
        root.kid("numFmts")?.kids().orEmpty().forEach { el -> el.attr("numFmtId")?.toIntOrNull()?.let { id -> formats[id] = el.getAttribute("formatCode") } }
        val fonts = root.kid("fonts")?.kids("font").orEmpty().map { f ->
            // Theme colour 1 is the normal text colour, which follows light and dark here.
            Font(on(f.kid("b")), on(f.kid("i")), on(f.kid("u")), on(f.kid("strike")), f.kid("sz")?.attr("val")?.toFloatOrNull(), f.kid("color")?.takeUnless { it.attr("theme") == "1" && !it.hasAttribute("tint") }?.let(::color))
        }
        val fills = root.kid("fills")?.kids("fill").orEmpty().map { f ->
            val p = f.kid("patternFill")
            when {
                p != null -> if (p.attr("patternType").let { it == null || it == "none" }) null else if (p.attr("patternType") == "solid") color(p.kid("fgColor")) ?: color(p.kid("bgColor")) else color(p.kid("bgColor"))
                else -> f.kid("gradientFill")?.kid("stop")?.kid("color")?.let(::color)
            }
        }
        val borders = root.kid("borders")?.kids("border").orEmpty().map { b -> listOf("left" to 1, "top" to 2, "right" to 4, "bottom" to 8).sumOf { (n, bit) -> if (b.kid(n)?.attr("style").let { it != null && it != "none" }) bit else 0 } }
        val normal = fonts.firstOrNull()?.size
        return root.kid("cellXfs")?.kids("xf").orEmpty().mapIndexed { i, xf ->
            if (i == 0) return@mapIndexed CellStyle()
            fun id(name: String) = xf.attr(name)?.toIntOrNull() ?: 0
            val font = fonts.getOrNull(id("fontId"))
            val align = xf.kid("alignment")
            CellStyle(
                bold = font?.bold ?: false, italic = font?.italic ?: false, underline = font?.underline ?: false,
                backgroundArgb = fills.getOrNull(id("fillId")), foregroundArgb = font?.color,
                align = when (align?.attr("horizontal")) { "left" -> CellAlign.LEFT; "center", "centerContinuous" -> CellAlign.CENTER; "right" -> CellAlign.RIGHT; else -> CellAlign.AUTO },
                numberFormat = formats[id("numFmtId")]?.takeIf { it.isNotBlank() && !it.equals("General", true) },
                strike = font?.strike ?: false, wrap = align?.attr("wrapText") in setOf("1", "true"),
                fontSize = font?.size?.takeIf { it != normal },
                vertical = when (align?.attr("vertical")) { "top" -> CellVertical.TOP; "center" -> CellVertical.MIDDLE; else -> CellVertical.BOTTOM },
                borders = borders.getOrElse(id("borderId")) { 0 }, base = i,
            )
        }
    }

    private fun worksheet(name: String, part: String, root: Element, shared: List<String>, styles: List<CellStyle>): Sheet {
        val cells = LinkedHashMap<CellKey, Cell>()
        val widths = LinkedHashMap<Int, Float>(); val heights = LinkedHashMap<Int, Float>()
        val hiddenRows = HashSet<Int>(); val hiddenCols = HashSet<Int>()
        val pane = root.at("sheetViews", "sheetView", "pane")?.takeIf { it.attr("state")?.startsWith("frozen") == true }
        fun frozen(attr: String) = pane?.attr(attr)?.toDoubleOrNull()?.toInt()?.coerceIn(0, 20) ?: 0
        for (col in root.kid("cols")?.kids("col").orEmpty()) {
            val min = col.attr("min")?.toIntOrNull() ?: continue; val max = col.attr("max")?.toIntOrNull() ?: min
            for (c in min - 1 until minOf(max, Limits.MAX_SHEET_COLUMNS)) {
                if (col.attr("hidden") == "1") hiddenCols += c
                else if (max - min < Limits.MAX_SHEET_COLUMNS) col.attr("width")?.toFloatOrNull()?.let { widths[c] = (it * 7f + 6f).coerceIn(24f, 480f) }
            }
        }
        val formulas = HashMap<String, Pair<CellKey, String>>()
        var nextRow = 0
        for (rowEl in root.kid("sheetData")?.kids("row").orEmpty()) {
            val row = (rowEl.attr("r")?.toIntOrNull()?.minus(1) ?: nextRow).coerceAtLeast(0)
            nextRow = row + 1
            if (row >= Limits.MAX_SHEET_ROWS) break
            if (rowEl.attr("hidden") == "1") hiddenRows += row
            else rowEl.attr("ht")?.toFloatOrNull()?.let { if (rowEl.attr("customHeight") == "1" || it > 30f) heights[row] = (it * 1.333f).coerceIn(12f, 540f) }
            var nextCol = 0
            for (c in rowEl.kids("c")) {
                val col = c.attr("r")?.let { CELL_REF.matchEntire(it) }?.let { TextFormats.columnIndex(it.groupValues[1]) } ?: nextCol
                nextCol = col + 1
                if (col !in 0 until Limits.MAX_SHEET_COLUMNS) continue
                val f = c.kid("f"); val v = c.kid("v")?.textContent
                val own = f?.textContent?.trim()?.removePrefix("=")?.trim()?.takeIf { it.isNotEmpty() }?.let(FormulaRefs::removeExcelPrefixes)
                val sharedId = f?.takeIf { it.attr("t") == "shared" }?.attr("si").orEmpty()
                if (own != null && sharedId.isNotEmpty()) formulas[sharedId] = CellKey(row, col) to own
                // Excel stores a filled-down formula once; the other cells only point at it.
                val formula = own ?: formulas[sharedId]?.let { (origin, text) -> FormulaRefs.shift(text, row - origin.row, col - origin.col) }
                val input = if (formula != null) "" else when (c.attr("t")) {
                    "s" -> literal(v?.trim()?.toIntOrNull()?.let(shared::getOrNull).orEmpty())
                    "inlineStr" -> literal(c.kid("is")?.let(::plain).orEmpty())
                    "str" -> literal(v.orEmpty())
                    "b" -> if (v == "1") "TRUE" else "FALSE"
                    else -> v.orEmpty()
                }
                val cell = Cell(input, formula, styles.getOrElse(c.attr("s")?.toIntOrNull() ?: 0) { CellStyle() })
                if (!cell.isBlank) cells[CellKey(row, col)] = cell
            }
        }
        val rels = PartRels.of(zip, part)
        for (link in root.kid("hyperlinks")?.kids("hyperlink").orEmpty()) {
            val target = rels.list.firstOrNull { it.id == link.relId("id") && it.external }?.target ?: continue
            val ref = link.attr("ref")?.substringBefore(':')?.let { CELL_REF.matchEntire(it) } ?: continue
            val key = CellKey((ref.groupValues[2].toIntOrNull() ?: continue) - 1, TextFormats.columnIndex(ref.groupValues[1]))
            cells[key]?.let { cells[key] = it.copy(link = target) }
        }
        return Sheet(
            name, cells, widths, heights, frozen("ySplit"), frozen("xSplit"),
            merges = root.kid("mergeCells")?.kids().orEmpty().mapNotNull { it.attr("ref")?.let(CellRange::parse) },
            hiddenRows = hiddenRows, hiddenCols = hiddenCols,
            objects = root.kid("drawing")?.relId("id")?.let(rels::target)?.let { objects(it, Metrics(root)) }.orEmpty(), part = part,
            rules = rules(root), lists = lists(root),
        )
    }

    /** Text that would otherwise be taken for a number or a formula keeps the apostrophe Excel uses for the same purpose. */
    private fun literal(text: String): String {
        val value = FormulaEvaluator.literal(text)
        return if (text.startsWith("'") || text.trimStart().startsWith("=") || (value !is EvalValue.Str && value !is EvalValue.Empty)) "'$text" else text
    }

    private fun objects(part: String, metrics: Metrics): List<SheetObject> {
        val rels = PartRels.of(zip, part)
        return zip[part]?.let(::xml)?.documentElement?.kids().orEmpty().mapIndexedNotNull { i, anchor ->
            val from = anchor.kid("from"); val to = anchor.kid("to")
            fun Element.n(name: String) = kid(name)?.textContent?.trim()?.toLongOrNull() ?: 0
            var row = from?.n("row")?.toInt() ?: 0; var col = from?.n("col")?.toInt() ?: 0
            val dx = from?.n("colOff") ?: anchor.kid("pos")?.attr("x")?.toLongOrNull() ?: 0; val dy = from?.n("rowOff") ?: anchor.kid("pos")?.attr("y")?.toLongOrNull() ?: 0
            row = row.coerceIn(0, 1_048_575); col = col.coerceIn(0, 16_383)
            val ext = anchor.kid("ext")
            val width = if (to != null) (col until to.n("col").toInt().coerceAtMost(col + 2000)).sumOf { metrics.col(it).toDouble() }.toLong() * PX - dx + to.n("colOff") else ext?.attr("cx")?.toLongOrNull() ?: (200 * PX)
            val height = if (to != null) (row until to.n("row").toInt().coerceAtMost(row + 5000)).sumOf { metrics.row(it).toDouble() }.toLong() * PX - dy + to.n("rowOff") else ext?.attr("cy")?.toLongOrNull() ?: (120 * PX)
            val content = anchor.kids().firstOrNull { it.localName in setOf("pic", "graphicFrame", "sp", "grpSp", "cxnSp", "AlternateContent") } ?: return@mapIndexedNotNull null
            val base = SheetObject(row, col, dx, dy, width.coerceAtLeast(PX), height.coerceAtLeast(PX), sourceKey = i)
            fun words() = content.let { it.kid("Choice") ?: it }.deep("t").joinToString(" ") { it.textContent }.trim()
            when (content.localName) {
                "pic" -> {
                    val fill = content.kid("blipFill"); val path = fill?.kid("blip")?.getAttributeNS(REL, "embed")?.let(rels::target)
                    val bytes = path?.let(zip::get) ?: return@mapIndexedNotNull base.copy(label = "Linked picture")
                    media[path] = bytes
                    val cut = fill.kid("srcRect")?.let { r -> fun e(n: String): Float { return (r.attr(n)?.toFloatOrNull() ?: 0f) / 100_000f }
                        SlideCrop(e("l"), e("t"), e("r"), e("b")) }
                    val turn = (content.at("spPr", "xfrm")?.attr("rot")?.toFloatOrNull() ?: 0f) / 60_000f
                    val o = base.copy(image = path, crop = cut, rotation = turn)
                    if (!sideways(turn)) o else {
                        // Excel anchors a picture that lies on its side by the box it fills on screen.
                        var x = dx + (o.widthEmu - o.heightEmu) / 2; var y = dy + (o.heightEmu - o.widthEmu) / 2; var c = col; var r = row
                        while (x < 0 && c > 0) x += (metrics.col(--c) * PX).toLong()
                        while (y < 0 && r > 0) y += (metrics.row(--r) * PX).toLong()
                        o.copy(row = r, col = c, dx = x.coerceAtLeast(0), dy = y.coerceAtLeast(0), widthEmu = o.heightEmu, heightEmu = o.widthEmu)
                    }
                }
                "graphicFrame" -> {
                    val chart = content.deep("chart").firstOrNull()?.relId("id")?.let(rels::target)?.let(zip::get)?.let(::xml)
                    val read = chart?.let { ChartXml.read(it, (1..6).mapNotNull { n -> theme["accent$n"] }) { e -> DmlColors.resolve(e) { n -> theme[SCHEME[n] ?: n] } } }
                    if (read == null) base.copy(label = "Chart") else base.copy(chart = read, refs = ChartXml.refs(chart))
                }
                else -> base.copy(label = words().ifEmpty { "Drawing" })
            }
        }
    }

    private companion object {
        val THEME = listOf("lt1", "dk1", "lt2", "dk2", "accent1", "accent2", "accent3", "accent4", "accent5", "accent6", "hlink", "folHlink")
        val SCHEME = mapOf("tx1" to "dk1", "bg1" to "lt1", "tx2" to "dk2", "bg2" to "lt2")
        val INDEXED = List(8) { 0 } + listOf(
            0x000000, 0xFFFFFF, 0xFF0000, 0x00FF00, 0x0000FF, 0xFFFF00, 0xFF00FF, 0x00FFFF, 0x800000, 0x008000, 0x000080, 0x808000, 0x800080, 0x008080, 0xC0C0C0, 0x808080,
            0x9999FF, 0x993366, 0xFFFFCC, 0xCCFFFF, 0x660066, 0xFF8080, 0x0066CC, 0xCCCCFF, 0x000080, 0xFF00FF, 0xFFFF00, 0x00FFFF, 0x800080, 0x800000, 0x008080, 0x0000FF,
            0x00CCFF, 0xCCFFFF, 0xCCFFCC, 0xFFFF99, 0x99CCFF, 0xFF99CC, 0xCC99FF, 0xFFCC99, 0x3366FF, 0x33CCCC, 0x99CC00, 0xFFCC00, 0xFF9900, 0xFF6600, 0x666699, 0x969696,
            0x003366, 0x339966, 0x003300, 0x333300, 0x993300, 0x993366, 0x333399, 0x333333,
        )
    }
}

/** Turned so far that Excel swaps the sides of the frame it stores. */
private fun sideways(degrees: Float): Boolean = (((degrees % 180) + 180) % 180).let { it >= 45f && it < 135f }

internal class XlsxWriter(private val book: Workbook) {
    private val source = book.source
    private val parts = LinkedHashMap(source?.parts ?: blank())
    private val evaluator = FormulaEvaluator(book)
    private val stylesPath = PartRels.of(parts, WORKBOOK).ofType("styles") ?: "xl/styles.xml".also { parts[it] = STYLES.toByteArray(); addRel(WORKBOOK, "styles", it); type(it, "$SPREADSHEET.styles+xml") }
    private val styles = xml(parts.getValue(stylesPath))
    private val styleIds = HashMap<CellStyle, Int>()
    private val sharedIds: Map<String, Int> by lazy {
        val out = HashMap<String, Int>()
        PartRels.of(parts, WORKBOOK).ofType("sharedStrings")?.let(parts::get)?.let(::xml)?.documentElement?.kids("si")?.forEachIndexed { i, si -> out.putIfAbsent(si.kids().joinToString("") { k -> when (k.localName) { "t" -> k.textContent; "r" -> k.kid("t")?.textContent.orEmpty(); else -> "" } }, i) }
        out
    }
    private val prefixes = HashMap<String, String>()

    fun write(): ByteArray {
        if (book.sheets.isEmpty()) throw DocumentException("A workbook needs at least one sheet")
        if (book.sheets.size > 255) throw DocumentException("A workbook can have at most 255 sheets")
        val doc = xml(parts.getValue(WORKBOOK)); val root = doc.documentElement
        val rels = PartRels.of(parts, WORKBOOK)
        val list = root.kid("sheets") ?: root.put(doc.el(root, "sheets"), BOOK_ORDER)
        val entries = list.kids("sheet").associateBy { rels.target(it.relId("id")) }
        var nextId = (entries.values.maxOfOrNull { it.attr("sheetId")?.toIntOrNull() ?: 0 } ?: 0) + 1
        list.kids().forEach(list::removeChild)
        val changed = source == null || book.sheets.any { source.sheets[it.part] !== it } || book.sheets.size != source.sheets.size
        book.sheets.forEachIndexed { i, sheet ->
            val old = entries[sheet.part]
            val part = if (old != null) sheet.part!! else free("xl/worksheets/sheet", ".xml").also { parts[it] = EMPTY_SHEET.toByteArray(); type(it, "$SPREADSHEET.worksheet+xml") }
            val el = old ?: doc.el(root, "sheet").apply { setAttribute("sheetId", "${nextId++}"); setAttributeNS(REL, "r:id", addRel(WORKBOOK, "worksheet", part)) }
            el.setAttribute("name", sheet.name.take(31))
            list.appendChild(el)
            if (old == null || source?.sheets?.get(part) !== sheet || (changed && sheet.cells.values.any { it.formula != null })) worksheet(i, sheet, part)
        }
        entries.filterKeys { part -> book.sheets.none { it.part == part } }.values.forEach { it.relId("id")?.let { id -> removeRel(WORKBOOK, id) } }
        val view = root.kid("bookViews")?.kid("workbookView") ?: (root.kid("bookViews") ?: root.put(doc.el(root, "bookViews"), BOOK_ORDER)).appendChild(doc.el(root, "workbookView")) as Element
        view.setAttribute("activeTab", "${book.activeIndex.coerceIn(0, book.sheets.lastIndex)}")
        view.attr("firstSheet")?.toIntOrNull()?.let { if (it > book.sheets.lastIndex) view.removeAttribute("firstSheet") }
        names(doc, root)
        if (changed) {
            (root.kid("calcPr") ?: root.put(doc.el(root, "calcPr"), BOOK_ORDER)).setAttribute("fullCalcOnLoad", "1")
            rels.list.filter { it.type.endsWith("/calcChain") }.forEach { removeRel(WORKBOOK, it.id) }
            charts()
        }
        parts[WORKBOOK] = doc.toBytes()
        parts[stylesPath] = styles.toBytes()
        sweep()
        return ZipIo.write(parts.entries.map { it.key to it.value }.sortedBy { if (it.first == TYPES) 0 else 1 })
    }

    private fun names(doc: Document, root: Element) {
        if (source != null && source.names == book.namedRanges && source.sheets.keys.toList() == book.sheets.map { it.part }) return
        val box = root.kid("definedNames")
        val old = box?.kids().orEmpty().associateBy { it.attr("name") to it.attr("localSheetId")?.let { n -> source?.sheets?.keys?.elementAtOrNull(n.toIntOrNull() ?: -1) } }
        val next = book.namedRanges.map { n ->
            val el = (old[n.name to n.sheetIndex?.let { book.sheets.getOrNull(it)?.part }]?.cloneNode(false) as Element?) ?: doc.el(root, "definedName").apply { setAttribute("name", n.name) }
            if (n.sheetIndex in book.sheets.indices) el.setAttribute("localSheetId", "${n.sheetIndex}") else el.removeAttribute("localSheetId")
            // Excel refuses names that do not say which sheet they are on.
            val ref = n.reference.trim().removePrefix("=")
            el.textContent = CellRange.parse(ref)?.let { "'${(book.sheets.getOrNull(n.sheetIndex ?: 0) ?: book.sheets[0]).name.replace("'", "''")}'!${it.absolute}" } ?: ref
            el
        }.sortedBy { it.getAttribute("name").lowercase(Locale.ROOT) }
        box?.let(root::removeChild)
        if (next.isNotEmpty()) { val b = root.put(doc.el(root, "definedNames"), BOOK_ORDER); next.forEach(b::appendChild) }
    }

    // ---- worksheets ------------------------------------------------------------------------

    private fun worksheet(index: Int, sheet: Sheet, part: String) {
        val doc = xml(parts.getValue(part)); val root = doc.documentElement
        if (root.localName != "worksheet") return
        val old = source?.sheets?.get(part) ?: Sheet("")
        val metrics = Metrics(root)
        root.kid("dimension")?.let(root::removeChild)
        views(doc, root, sheet, old, index)
        columns(doc, root, sheet, old)
        rows(doc, root, sheet, old, index)
        if (sheet.merges != old.merges) {
            root.kid("mergeCells")?.let(root::removeChild)
            if (sheet.merges.isNotEmpty()) root.put(doc.el(root, "mergeCells"), SHEET_ORDER).let { box -> box.setAttribute("count", "${sheet.merges.size}"); sheet.merges.forEach { m -> box.appendChild(doc.el(root, "mergeCell").apply { setAttribute("ref", m.text) }) } }
        }
        val held = if (sheet.rules != old.rules || sheet.lists != old.lists) dropRules(root, sheet, old) else null
        if (sheet.edits.isNotEmpty()) follow(root, sheet, part)
        held?.let { addRules(doc, root, sheet, old, it) }
        tables(root, sheet, part, index)
        if (sheet.objects != old.objects) drawing(doc, root, sheet, old, part, metrics)
        parts[part] = doc.toBytes()
    }

    private fun views(doc: Document, root: Element, sheet: Sheet, old: Sheet, index: Int) {
        val box = root.kid("sheetViews") ?: root.put(doc.el(root, "sheetViews"), SHEET_ORDER)
        val view = box.kid("sheetView") ?: box.appendChild(doc.el(root, "sheetView").apply { setAttribute("workbookViewId", "0") }) as Element
        if (index == book.activeIndex) view.setAttribute("tabSelected", "1") else view.removeAttribute("tabSelected")
        if (sheet.frozenRows == old.frozenRows && sheet.frozenCols == old.frozenCols) return
        view.kids().filter { it.localName in setOf("pane", "selection") }.forEach(view::removeChild)
        view.removeAttribute("topLeftCell")
        val r = sheet.frozenRows; val c = sheet.frozenCols
        if (r > 0 || c > 0) view.insertBefore(doc.el(root, "pane").apply {
            if (c > 0) setAttribute("xSplit", "$c")
            if (r > 0) setAttribute("ySplit", "$r")
            setAttribute("topLeftCell", CellRange.name(r, c))
            setAttribute("activePane", if (r > 0 && c > 0) "bottomRight" else if (r > 0) "bottomLeft" else "topRight")
            setAttribute("state", "frozen")
        }, view.firstChild)
    }

    private fun columns(doc: Document, root: Element, sheet: Sheet, old: Sheet) {
        val edits = sheet.edits.filter { !it.rows }
        val before = old.copy(cells = emptyMap()).let { o -> edits.fold(o.columnWidths to o.hiddenCols) { (w, h), e -> w.mapNotNull { (k, v) -> e.index(k)?.let { it to v } }.toMap() to h.mapNotNull(e::index).toSet() } }
        if (edits.isEmpty() && sheet.columnWidths == old.columnWidths && sheet.hiddenCols == old.hiddenCols) return
        val box = root.kid("cols")
        val out = java.util.TreeMap<Int, Element>()
        for (col in box?.kids("col").orEmpty()) {
            var span: IntRange? = (col.attr("min")!!.toInt() - 1)..(col.attr("max")!!.toInt() - 1)
            for (e in edits) span = span?.let { e.span(it.first, it.last) }
            if (span == null) continue
            // Columns Kite knows are written one by one; the long tail of a full-width range stays one entry.
            for (c in span.first..minOf(span.last, Limits.MAX_SHEET_COLUMNS - 1)) out[c] = (col.cloneNode(false) as Element).apply { setAttribute("min", "${c + 1}"); setAttribute("max", "${c + 1}") }
            val tail = maxOf(span.first, Limits.MAX_SHEET_COLUMNS)
            if (span.last >= tail) out[tail] = (col.cloneNode(false) as Element).apply { setAttribute("min", "${tail + 1}"); setAttribute("max", "${minOf(span.last, 16_383) + 1}") }
        }
        for (c in 0 until Limits.MAX_SHEET_COLUMNS) {
            val width = sheet.columnWidths[c]; val hidden = c in sheet.hiddenCols
            if (width == before.first[c] && hidden == (c in before.second)) continue
            val el = out.getOrPut(c) { doc.el(root, "col").apply { setAttribute("min", "${c + 1}"); setAttribute("max", "${c + 1}"); setAttribute("width", "9.14") } }
            if (width != null && width != before.first[c]) { el.setAttribute("width", num(((width - 6f) / 7f).coerceIn(1f, 250f).toDouble())); el.setAttribute("customWidth", "1") }
            if (hidden) el.setAttribute("hidden", "1") else el.removeAttribute("hidden")
        }
        box?.let(root::removeChild)
        if (out.isNotEmpty()) root.put(doc.el(root, "cols"), SHEET_ORDER).let { b -> out.values.forEach(b::appendChild) }
    }

    private fun rows(doc: Document, root: Element, sheet: Sheet, old: Sheet, index: Int) {
        val data = root.kid("sheetData") ?: root.put(doc.el(root, "sheetData"), SHEET_ORDER)
        class Old(val el: Element, val key: CellKey)
        val rowEls = java.util.TreeMap<Int, Pair<Element, Int>>() // new row -> the row it was
        val cellEls = HashMap<CellKey, Old>()
        val outside = ArrayList<Pair<CellKey, Element>>()
        var clipped = false
        var nextRow = 0
        for (rowEl in data.kids("row")) {
            val r = rowEl.attr("r")?.toIntOrNull()?.minus(1) ?: nextRow
            nextRow = r + 1
            val to = sheet.edits.filter { it.rows }.fold(r as Int?) { a, e -> a?.let(e::index) }
            var nextCol = 0
            for (c in rowEl.kids("c")) {
                val col = c.attr("r")?.let { CELL_REF.matchEntire(it) }?.let { TextFormats.columnIndex(it.groupValues[1]) } ?: nextCol
                nextCol = col + 1
                c.kid("f")?.textContent?.let { f -> PREFIXED.findAll(f).forEach { prefixes[it.groupValues[2].uppercase(Locale.ROOT)] = it.groupValues[1] } }
                val key = sheet.edits.fold(CellKey(r, col) as CellKey?) { k, e -> k?.let(e::key) } ?: continue
                if (r >= Limits.MAX_SHEET_ROWS || col >= Limits.MAX_SHEET_COLUMNS) { clipped = true; outside += key to c } else cellEls[key] = Old(c, CellKey(r, col))
            }
            if (to != null) rowEls[to] = (rowEl.cloneNode(false) as Element).apply { setAttribute("r", "${to + 1}"); removeAttribute("spans") } to r
        }
        while (data.firstChild != null) data.removeChild(data.firstChild!!)
        val byRow = java.util.TreeMap<Int, java.util.TreeMap<Int, Element>>()
        fun place(key: CellKey, el: Element) { byRow.getOrPut(key.row) { java.util.TreeMap() }[key.col] = el.apply { setAttribute("r", CellRange.name(key.row, key.col)) } }
        for ((key, el) in outside) { val f = el.kid("f"); if (f?.attr("t") == "shared" && f.textContent.isBlank() && sheet.edits.isNotEmpty()) el.removeChild(f); place(key, el) }
        for ((key, cell) in sheet.cells) {
            if (cell.isBlank) continue
            val was = cellEls[key]
            place(key, (was?.let { kept(it.el, cell, old.cells[it.key], sheet, index, key, clipped) }) ?: fresh(doc, root, cell, index, key))
        }
        for (r in (byRow.keys + rowEls.keys + sheet.rowHeights.keys + sheet.hiddenRows).toSortedSet()) {
            val (el, from) = rowEls[r] ?: (doc.el(root, "row").apply { setAttribute("r", "${r + 1}") } to -1)
            val height = sheet.rowHeights[r]
            if (height != null && height != old.rowHeights[from]) { el.setAttribute("ht", num(height / 1.333)); el.setAttribute("customHeight", "1") }
            if ((r in sheet.hiddenRows) != (from in old.hiddenRows)) if (r in sheet.hiddenRows) el.setAttribute("hidden", "1") else el.removeAttribute("hidden")
            byRow[r]?.values?.forEach(el::appendChild)
            if (el.firstChild != null || el.attributes.length > 1) data.appendChild(el)
        }
    }

    /** An untouched cell stays as Excel wrote it; only a formula's stored result is brought up to date. */
    private fun kept(el: Element, cell: Cell, was: Cell?, sheet: Sheet, index: Int, key: CellKey, clipped: Boolean): Element? {
        if (was == null || cell.input != was.input || cell.style != was.style) return null
        if (cell.formula == null) return el.takeIf { was.formula == null }
        val expected = was.formula?.let { f -> sheet.edits.fold(f) { t, e -> FormulaRefs.adjust(t, true, sheet.name, e) } }
        val f = el.kid("f") ?: return null
        if (cell.formula != expected) return null
        val shared = f.attr("t") == "shared"
        if (shared || cell.formula != was.formula) f.textContent = stored(cell.formula)
        if (shared) listOf("t", "ref", "si").forEach(f::removeAttribute)
        else f.attr("ref")?.let { r -> move(r, sheet.edits)?.let { f.setAttribute("ref", it) } }
        val value = evaluator.value(index, key.row, key.col)
        if (clipped || (value is EvalValue.Err && el.attr("t") != "e") || '[' in cell.formula) return el
        result(el.ownerDocument!!, el, value)
        return el
    }

    private fun result(doc: Document, el: Element, value: EvalValue) {
        el.kid("v")?.let(el::removeChild)
        el.removeAttribute("t")
        val text = when (value) {
            is EvalValue.Num -> num(value.value)
            is EvalValue.BoolValue -> { el.setAttribute("t", "b"); if (value.value) "1" else "0" }
            is EvalValue.Err -> { el.setAttribute("t", "e"); value.code.takeUnless { it == "#CYCLE!" } ?: "#REF!" }
            is EvalValue.Str -> { el.setAttribute("t", "str"); value.value }
            else -> "0"
        }
        el.insertBefore(doc.el(doc.documentElement, "v").apply { textContent = clean(text) }, el.kid("extLst"))
    }

    private fun fresh(doc: Document, root: Element, cell: Cell, index: Int, key: CellKey): Element {
        val el = doc.el(root, "c")
        val value = evaluator.value(index, key.row, key.col)
        val formula = cell.formula?.trim()?.removePrefix("=")?.takeIf { it.isNotEmpty() }
        // Dates calculated without a format of their own are saved with one, or Excel would show a bare number.
        val hint = (value as? EvalValue.Num)?.format
        val style = if (formula != null && cell.style.numberFormat.isNullOrBlank() && hint != null) cell.style.copy(numberFormat = hint) else cell.style
        styleId(style).let { if (it != 0) el.setAttribute("s", "$it") }
        if (formula != null) {
            el.appendChild(doc.el(root, "f").apply { textContent = clean(stored(formula)) })
            result(doc, el, value)
        } else if (cell.input.isNotEmpty()) {
            if (value is EvalValue.Str) {
                val known = sharedIds[value.value]
                if (known != null) { el.setAttribute("t", "s"); el.appendChild(doc.el(root, "v").apply { textContent = "$known" }) } else {
                    el.setAttribute("t", "inlineStr")
                    el.appendChild(doc.el(root, "is")).appendChild(doc.el(root, "t").apply { setAttributeNS("http://www.w3.org/XML/1998/namespace", "xml:space", "preserve"); textContent = clean(value.value.take(32_767)) })
                }
            } else if (value !is EvalValue.Empty) result(doc, el, value)
        }
        return el
    }

    private fun stored(formula: String): String = FormulaRefs.addExcelPrefixes(if (prefixes.isEmpty()) formula else FUNCTION.replace(formula) { m -> prefixes[m.value.uppercase(Locale.ROOT)]?.plus(m.value) ?: m.value })

    private class Held(val rules: List<Element>, val lists: List<Element>)

    /** Takes out the rules that were removed and remembers the others by their place in the file. */
    private fun dropRules(root: Element, sheet: Sheet, old: Sheet): Held {
        val rules = root.kids("conditionalFormatting").flatMap { it.kids("cfRule") }
        val lists = root.kid("dataValidations")?.kids("dataValidation").orEmpty()
        for (r in old.rules) if (sheet.rules.none { it.origin == r.origin }) rules.getOrNull(r.origin!!)?.let { el ->
            val id = el.deep("id").firstOrNull()?.textContent?.trim()
            el.parentNode?.removeChild(el)
            // Newer data bars keep a second half in the extension block.
            if (id != null) root.kid("extLst")?.deep("cfRule").orEmpty().filter { it.attr("id") == id }.forEach { twin ->
                var gone: Element? = twin
                while (gone != null && gone.localName != "worksheet") { val up = gone.parentNode as? Element; up?.removeChild(gone); gone = up?.takeIf { u -> u.kids().none { it.localName !in setOf("sqref") } } }
            }
        }
        root.kids("conditionalFormatting").filter { it.kids("cfRule").isEmpty() }.forEach(root::removeChild)
        for (r in old.lists) if (r.origin != FAR && sheet.lists.none { it.origin == r.origin }) lists.getOrNull(r.origin!!)?.let { it.parentNode?.removeChild(it) }
        return Held(rules, lists)
    }

    private fun addRules(doc: Document, root: Element, sheet: Sheet, old: Sheet, held: Held) {
        val known = old.rules.associateBy { it.origin }; val knownLists = old.lists.filter { it.origin != FAR }.associateBy { it.origin }
        for (r in sheet.rules) {
            val was = r.origin?.let(known::get)
            if (was != null) { if (r.formulas != was.formulas) held.rules.getOrNull(r.origin)?.kids("formula")?.forEachIndexed { i, f -> r.formulas.getOrNull(i)?.let { f.textContent = stored(it) } }; continue }
            val box = root.put(doc.el(root, "conditionalFormatting"), SHEET_ORDER).apply { setAttribute("sqref", r.areas.joinToString(" ") { it.text }) }
            val el = box.appendChild(doc.el(root, "cfRule")) as Element
            el.setAttribute("type", r.type); el.setAttribute("priority", "${r.priority}")
            if (r.look.fill != null || r.look.text != null || r.look.bold) el.setAttribute("dxfId", "${lookId(r.look)}")
            r.operator?.let { el.setAttribute("operator", it) }; r.text?.let { el.setAttribute("text", clean(it)) }
            if (r.stop) el.setAttribute("stopIfTrue", "1")
            if (r.type == "top10") { el.setAttribute("rank", "${r.rank}"); if (r.percent) el.setAttribute("percent", "1"); if (r.bottom) el.setAttribute("bottom", "1") }
            if (r.type == "aboveAverage") { if (!r.above) el.setAttribute("aboveAverage", "0"); if (r.orEqual) el.setAttribute("equalAverage", "1") }
            if (r.stops.isNotEmpty()) {
                val scale = el.appendChild(doc.el(root, r.type)) as Element
                r.stops.forEach { st -> scale.appendChild(doc.el(root, "cfvo").apply { setAttribute("type", st.type); st.value?.let { setAttribute("val", it) } }) }
                (if (r.type == "dataBar") listOf(r.look.barColor) else r.stops.map { it.color }).forEach { c -> scale.appendChild(doc.el(root, "color").apply { setAttribute("rgb", "FF${hexRgb(c)}") }) }
            }
            r.formulas.forEach { f -> el.appendChild(doc.el(root, "formula").apply { textContent = stored(f) }) }
        }
        for (r in sheet.lists) {
            if (r.origin == FAR) continue
            val was = r.origin?.let(knownLists::get)
            if (was != null) { if (r.source != was.source) held.lists.getOrNull(r.origin)?.kid("formula1")?.textContent = r.source; continue }
            val box = root.kid("dataValidations") ?: root.put(doc.el(root, "dataValidations"), SHEET_ORDER)
            box.appendChild(doc.el(root, "dataValidation").apply {
                mapOf("type" to "list", "allowBlank" to "1", "showInputMessage" to "1", "showErrorMessage" to "1", "sqref" to r.areas.joinToString(" ") { it.text }).forEach(::setAttribute)
                appendChild(doc.el(root, "formula1").apply { textContent = r.source })
            })
        }
        root.kid("dataValidations")?.let { b -> if (b.kids().isEmpty()) root.removeChild(b) else b.setAttribute("count", "${b.kids().size}") }
    }

    private val lookIds = HashMap<RuleLook, Int>()
    private fun lookId(look: RuleLook): Int = lookIds.getOrPut(look) {
        val root = styles.documentElement
        val box = root.kid("dxfs") ?: root.put(styles.el(root, "dxfs"), STYLE_ORDER)
        val dxf = box.appendChild(styles.el(root, "dxf")) as Element
        if (look.bold || look.text != null) (dxf.appendChild(styles.el(root, "font")) as Element).let { f -> if (look.bold) f.appendChild(styles.el(root, "b")); look.text?.let { c -> f.appendChild(styles.el(root, "color").apply { setAttribute("rgb", "FF${hexRgb(c)}") }) } }
        look.fill?.let { c -> (dxf.appendChild(styles.el(root, "fill")).appendChild(styles.el(root, "patternFill")) as Element).appendChild(styles.el(root, "bgColor").apply { setAttribute("rgb", "FF${hexRgb(c)}") }) }
        val n = box.kids().size; box.setAttribute("count", "$n"); n - 1
    }

    private fun move(ref: String, edits: List<GridEdit>): String? {
        val out = ref.split(' ').filter { it.isNotEmpty() }.mapNotNull { r -> val range = CellRange.parse(r); if (range == null) r else edits.fold(range as CellRange?) { a, e -> a?.let(e::range) }?.text }
        return out.joinToString(" ").ifEmpty { null }
    }

    /** Rules, links, notes and filters keep to their cells when rows and columns were put in or taken out. */
    private fun follow(root: Element, sheet: Sheet, part: String) {
        fun shift(el: Element, attr: String) { val at = el.attr(attr) ?: return; move(at, sheet.edits)?.let { el.setAttribute(attr, it) } ?: el.parentNode?.removeChild(el) }
        // In the extension block the formula sits one element deeper, and that one is found by its own name below.
        fun formula(el: Element) { if (el.kids().isEmpty()) el.textContent = sheet.edits.fold(el.textContent) { t, e -> FormulaRefs.adjust(t, true, sheet.name, e) } }
        for (el in root.deep("conditionalFormatting") + root.deep("dataValidation")) { shift(el, "sqref"); listOf("formula", "formula1", "formula2").flatMap(el::deep).forEach(::formula) }
        // Excel's extension block repeats ranges as text: newer data bars, and lists that point at other sheets.
        root.kid("extLst")?.let { ext ->
            ext.deep("f").forEach(::formula)
            for (el in ext.deep("sqref")) {
                val to = move(el.textContent.trim(), sheet.edits)
                if (to != null) { el.textContent = to; continue }
                var gone: Element? = el.parentNode as? Element
                while (gone != null && gone.localName != "worksheet") { val up = gone.parentNode as? Element; up?.removeChild(gone); gone = up?.takeIf { it.kids().isEmpty() } }
            }
            ext.deep("dataValidations").forEach { b -> if (b.hasAttribute("count")) b.setAttribute("count", "${b.kids().size}") }
        }
        for (name in listOf("hyperlink", "autoFilter", "sortState", "sortCondition", "protectedRange")) root.deep(name).forEach { shift(it, if (it.hasAttribute("sqref")) "sqref" else "ref") }
        for (box in listOf("dataValidations", "hyperlinks")) root.kid(box)?.let { b -> if (b.kids().isEmpty()) root.removeChild(b) else if (b.hasAttribute("count")) b.setAttribute("count", "${b.kids().size}") }
        for (rel in PartRels.of(parts, part).list) {
            val bytes = parts[rel.target] ?: continue
            when {
                rel.type.endsWith("/comments") || rel.type.endsWith("/threadedComment") -> xml(bytes).let { d -> (d.deepAll("comment") + d.deepAll("threadedComment")).forEach { shift(it, "ref") }; parts[rel.target] = d.toBytes() }
                rel.type.endsWith("/vmlDrawing") -> {
                    fun fix(text: String, tag: String, rows: Boolean) = Regex("(<x:$tag>\\s*)(\\d+)(\\s*</x:$tag>)").replace(text) { m -> m.groupValues[1] + (sheet.edits.filter { it.rows == rows }.fold(m.groupValues[2].toInt()) { a, e -> e.index(a) ?: a }) + m.groupValues[3] }
                    parts[rel.target] = fix(fix(String(bytes), "Row", true), "Column", false).toByteArray()
                }
            }
        }
    }

    private fun Document.deepAll(name: String) = documentElement.deep(name)

    /** Excel insists that a table's stored headings match its cells. */
    private fun tables(root: Element, sheet: Sheet, part: String, index: Int) {
        val box = root.kid("tableParts") ?: return
        val rels = PartRels.of(parts, part)
        for (link in box.kids()) {
            val path = rels.target(link.relId("id")) ?: continue
            val doc = parts[path]?.let(::xml) ?: continue
            val table = doc.documentElement
            val before = CellRange.parse(table.getAttribute("ref")) ?: continue
            val now = sheet.edits.fold(before as CellRange?) { r, e -> r?.let(e::range) }
            val columns = table.kid("tableColumns")?.kids().orEmpty()
            val header = table.attr("headerRowCount") != "0"
            if (now == null || now.right - now.left + 1 != columns.size || now.bottom <= now.top) { box.removeChild(link); removeRel(part, link.relId("id")!!); continue }
            var changed = now != before
            table.setAttribute("ref", now.text)
            table.deep("autoFilter").forEach { f -> move(f.getAttribute("ref"), sheet.edits)?.let { f.setAttribute("ref", it) } }
            if (header) {
                val used = HashSet<String>()
                columns.forEachIndexed { i, c ->
                    val text = FormulaEvaluator.display(evaluator.value(index, now.top, now.left + i), sheet.cell(now.top, now.left + i).style.numberFormat)
                    var name = text.ifBlank { "Column${i + 1}" }; var n = 2
                    while (!used.add(name.lowercase(Locale.ROOT))) name = "${text.ifBlank { "Column${i + 1}" }}${n++}"
                    if (c.getAttribute("name").replace("_x000a_", "\n") != name && c.getAttribute("name") != name) { c.setAttribute("name", name.replace("\n", "_x000a_")); changed = true }
                }
            }
            if (changed) parts[path] = doc.toBytes()
        }
        if (box.kids().isEmpty()) root.removeChild(box) else box.setAttribute("count", "${box.kids().size}")
    }

    // ---- pictures and charts ---------------------------------------------------------------

    private fun drawing(doc: Document, root: Element, sheet: Sheet, old: Sheet, part: String, metrics: Metrics) {
        val path = root.kid("drawing")?.relId("id")?.let(PartRels.of(parts, part)::target) ?: free("xl/drawings/drawing", ".xml").also { p ->
            if (sheet.objects.isEmpty()) return
            parts[p] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><xdr:wsDr xmlns:xdr="$XDR" xmlns:a="$DML"/>""".toByteArray()
            type(p, "application/vnd.openxmlformats-officedocument.drawing+xml")
            root.put(doc.el(root, "drawing").apply { setAttributeNS(REL, "r:id", addRel(part, "drawing", p)) }, SHEET_ORDER)
        }
        val art = xml(parts.getValue(path)); val top = art.documentElement
        val anchors = top.kids()
        val was = old.objects.associateBy { it.sourceKey }
        for ((key, o) in was) if (sheet.objects.none { it.sourceKey == key }) anchors.getOrNull(key ?: -1)?.let(top::removeChild)
        var id = (top.deep("cNvPr").maxOfOrNull { it.attr("id")?.toIntOrNull() ?: 0 } ?: 1) + 1
        for (o in sheet.objects) {
            val before = was[o.sourceKey]?.takeIf { o.sourceKey != null }
            val existing = o.sourceKey?.let(anchors::getOrNull)
            if (before != null && existing != null) {
                if (o.image != before.image) picture(o, path)?.let { rel -> existing.deep("blip").firstOrNull()?.let { b -> b.setAttributeNS(REL, "r:embed", rel); b.kid("extLst")?.let(b::removeChild) }; existing.deep("srcRect").forEach { it.parentNode!!.removeChild(it) } }
                if (o.copy(image = null, chart = null, refs = emptyList(), crop = null, label = null, id = "") != before.copy(image = null, chart = null, refs = emptyList(), crop = null, label = null, id = "")) top.replaceChild(anchor(art, o, metrics).apply {
                    existing.kids().filter { it.localName !in setOf("from", "to", "pos", "ext") }.forEach(::appendChild)
                    deep("xfrm").firstOrNull()?.takeIf { deep("grpSp").isEmpty() }?.let { x ->
                        x.kid("ext")?.let { it.setAttribute("cx", "${o.widthEmu}"); it.setAttribute("cy", "${o.heightEmu}") }
                        if (o.image != null) { if (o.rotation == 0f) x.removeAttribute("rot") else x.setAttribute("rot", "${turnOf(o)}") }
                    }
                }, existing)
                continue
            }
            val body = if (o.image != null) picture(o, path)?.let { rel ->
                val c = o.crop; fun pct(v: Float) = (v * 100_000).toInt()
                """<xdr:pic><xdr:nvPicPr><xdr:cNvPr id="$id" name="Picture $id"/><xdr:cNvPicPr><a:picLocks noChangeAspect="1"/></xdr:cNvPicPr></xdr:nvPicPr><xdr:blipFill><a:blip r:embed="$rel"/>${if (c != null) """<a:srcRect l="${pct(c.left)}" t="${pct(c.top)}" r="${pct(c.right)}" b="${pct(c.bottom)}"/>""" else ""}<a:stretch><a:fillRect/></a:stretch></xdr:blipFill><xdr:spPr><a:xfrm${if (o.rotation == 0f) "" else " rot=\"${turnOf(o)}\""}><a:off x="0" y="0"/><a:ext cx="${o.widthEmu}" cy="${o.heightEmu}"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></xdr:spPr></xdr:pic>"""
            } else if (o.chart != null) {
                val chart = free("xl/charts/chart", ".xml")
                parts[chart] = ChartXml.write(book.liveChart(o, evaluator) ?: o.chart, o.refs).toByteArray()
                type(chart, "application/vnd.openxmlformats-officedocument.drawingml.chart+xml")
                """<xdr:graphicFrame macro=""><xdr:nvGraphicFramePr><xdr:cNvPr id="$id" name="Chart $id"/><xdr:cNvGraphicFramePr/></xdr:nvGraphicFramePr><xdr:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/></xdr:xfrm><a:graphic><a:graphicData uri="$CHT"><c:chart r:id="${addRel(path, "chart", chart)}"/></a:graphicData></a:graphic></xdr:graphicFrame>"""
            } else null
            if (body == null) continue
            id++
            top.appendChild(anchor(art, o, metrics).apply {
                val holder = SafeXml.parse("""<x xmlns:xdr="$XDR" xmlns:a="$DML" xmlns:r="$REL" xmlns:c="$CHT">$body<xdr:clientData/></x>""".toByteArray(), "Internal fragment").documentElement
                holder.kids().forEach { appendChild(art.importNode(it, true)) }
            })
        }
        parts[path] = art.toBytes()
    }

    private fun turnOf(o: SheetObject): Long = (((o.rotation % 360) + 360) % 360 * 60_000).toLong()

    private fun anchor(art: Document, placed: SheetObject, m: Metrics): Element {
        var o = placed
        if (sideways(o.rotation)) {
            var x = o.dx + (o.widthEmu - o.heightEmu) / 2; var y = o.dy + (o.heightEmu - o.widthEmu) / 2; var c = o.col; var r = o.row
            while (x < 0 && c > 0) x += (m.col(--c) * PX).toLong()
            while (y < 0 && r > 0) y += (m.row(--r) * PX).toLong()
            o = o.copy(row = r, col = c, dx = x.coerceAtLeast(0), dy = y.coerceAtLeast(0), widthEmu = o.heightEmu, heightEmu = o.widthEmu)
        }
        // An offset has to stay inside its cell in the file's own sizes.
        var col = o.col; var dx = o.dx; var row = o.row; var dy = o.dy
        while (dx >= (m.col(col) * PX).toLong().coerceAtLeast(1) && col < 16_000) dx -= (m.col(col++) * PX).toLong()
        while (dy >= (m.row(row) * PX).toLong().coerceAtLeast(1) && row < 1_000_000) dy -= (m.row(row++) * PX).toLong()
        return art.importNode(xml("""<xdr:oneCellAnchor xmlns:xdr="$XDR"><xdr:from><xdr:col>$col</xdr:col><xdr:colOff>${dx.coerceAtLeast(0)}</xdr:colOff><xdr:row>$row</xdr:row><xdr:rowOff>${dy.coerceAtLeast(0)}</xdr:rowOff></xdr:from><xdr:ext cx="${o.widthEmu}" cy="${o.heightEmu}"/></xdr:oneCellAnchor>""".toByteArray()).documentElement, true) as Element
    }

    private fun picture(o: SheetObject, drawing: String): String? {
        val key = o.image ?: return null
        if (key !in parts) {
            parts[key] = book.media[key] ?: return null
            val ext = key.substringAfterLast('.').lowercase(Locale.ROOT)
            val types = xml(parts.getValue(TYPES))
            if (types.documentElement.kids("Default").none { it.attr("Extension").equals(ext, true) }) {
                types.documentElement.insertBefore(types.createElementNS(types.documentElement.namespaceURI, "Default").apply { setAttribute("Extension", ext); setAttribute("ContentType", if (ext == "jpg") "image/jpeg" else "image/$ext") }, types.documentElement.firstChild)
                parts[TYPES] = types.toBytes()
            }
        }
        return PartRels.of(parts, drawing).list.firstOrNull { it.target == key }?.id ?: addRel(drawing, "image", key)
    }

    /** Charts name the sheets and cells they read, wherever in the workbook the chart itself is. */
    private fun charts() {
        val moved = book.sheets.mapNotNull { s -> source?.sheets?.get(s.part)?.let { it.name to s } }.filter { (name, s) -> name != s.name || s.edits.isNotEmpty() }
        if (moved.isEmpty()) return
        for ((path, bytes) in parts.entries.filter { it.key.startsWith("xl/charts/chart") && source?.parts?.containsKey(it.key) == true }.map { it.key to it.value }) {
            val doc = xml(bytes)
            doc.documentElement.deep("f").forEach { f -> for ((name, s) in moved) f.textContent = FormulaRefs.rename(s.edits.fold(f.textContent) { t, e -> FormulaRefs.adjust(t, false, name, e) }, name, s.name) }
            parts[path] = doc.toBytes()
        }
    }

    // ---- styles ----------------------------------------------------------------------------

    private fun styleId(style: CellStyle): Int = styleIds.getOrPut(style) {
        if (style == CellStyle()) return@getOrPut 0
        val known = style.base?.let { source?.styles?.getOrNull(it) }
        if (known == style) return@getOrPut style.base!!
        val was = known ?: CellStyle()
        val root = styles.documentElement
        fun add(box: String, el: Element): Int { val b = root.kid(box)!!; b.appendChild(el); val n = b.kids().size; b.setAttribute("count", "$n"); return n - 1 }
        fun copy(box: String, i: Int): Element? = root.kid(box)?.kids()?.getOrNull(i)?.cloneNode(true) as Element?
        val xfs = root.kid("cellXfs") ?: throw DocumentException("The workbook's styles are damaged")
        val xf = xfs.kids()[if (known != null) style.base!! else 0].cloneNode(true) as Element
        fun id(name: String) = xf.attr(name)?.toIntOrNull() ?: 0
        if (style.bold != was.bold || style.italic != was.italic || style.underline != was.underline || style.strike != was.strike || style.fontSize != was.fontSize || style.foregroundArgb != was.foregroundArgb) {
            val font = copy("fonts", id("fontId")) ?: styles.el(root, "font")
            fun set(name: String, on: Boolean, vararg attrs: Pair<String, String>) {
                font.kid(name)?.let(font::removeChild)
                if (on) font.put(styles.el(root, name).apply { attrs.forEach { setAttribute(it.first, it.second) } }, FONT_ORDER)
            }
            set("b", style.bold); set("i", style.italic); set("strike", style.strike)
            if (style.underline != was.underline) set("u", style.underline)
            if (style.fontSize != was.fontSize) set("sz", true, "val" to (style.fontSize?.toDouble()?.let(::num) ?: root.kid("fonts")?.kids()?.firstOrNull()?.kid("sz")?.attr("val") ?: "11"))
            if (style.foregroundArgb != was.foregroundArgb) style.foregroundArgb.let { if (it == null) set("color", false) else set("color", true, "rgb" to "FF${hexRgb(it)}") }
            xf.setAttribute("fontId", "${add("fonts", font)}"); xf.setAttribute("applyFont", "1")
        }
        if (style.backgroundArgb != was.backgroundArgb) {
            val argb = style.backgroundArgb
            xf.setAttribute("fillId", if (argb == null) "0" else "${add("fills", styles.el(root, "fill").apply { appendChild(styles.el(root, "patternFill").apply { setAttribute("patternType", "solid"); appendChild(styles.el(root, "fgColor").apply { setAttribute("rgb", "FF${hexRgb(argb)}") }); appendChild(styles.el(root, "bgColor").apply { setAttribute("indexed", "64") }) }) })}")
            xf.setAttribute("applyFill", "1")
        }
        if (style.borders != was.borders) {
            val border = copy("borders", id("borderId")) ?: styles.el(root, "border")
            listOf("left" to 1, "right" to 4, "top" to 2, "bottom" to 8).forEach { (name, bit) ->
                if ((style.borders and bit) == (was.borders and bit) && border.kid(name) != null) return@forEach
                border.kid(name)?.let(border::removeChild)
                border.put(styles.el(root, name).apply { if (style.borders and bit != 0) { setAttribute("style", "thin"); appendChild(styles.el(root, "color").apply { setAttribute("auto", "1") }) } }, BORDER_ORDER)
            }
            xf.setAttribute("borderId", "${add("borders", border)}"); xf.setAttribute("applyBorder", "1")
        }
        if (style.numberFormat != was.numberFormat) {
            val code = style.numberFormat?.trim()?.takeIf { it.isNotEmpty() && !it.equals("General", true) }
            val fmt = if (code == null) 0 else BUILTIN_NUM_FMTS.entries.firstOrNull { it.value == code }?.key ?: run {
                val box = root.kid("numFmts") ?: root.put(styles.el(root, "numFmts"), STYLE_ORDER)
                box.kids().firstOrNull { it.attr("formatCode") == code }?.attr("numFmtId")?.toInt() ?: (maxOf(163, box.kids().maxOfOrNull { it.attr("numFmtId")?.toIntOrNull() ?: 0 } ?: 0) + 1).also { n -> add("numFmts", styles.el(root, "numFmt").apply { setAttribute("numFmtId", "$n"); setAttribute("formatCode", code) }) }
            }
            xf.setAttribute("numFmtId", "$fmt"); xf.setAttribute("applyNumberFormat", "1")
        }
        if (style.align != was.align || style.wrap != was.wrap || style.vertical != was.vertical) {
            val align = xf.kid("alignment") ?: xf.insertBefore(styles.el(root, "alignment"), xf.firstChild) as Element
            fun put(name: String, v: String?) { if (v == null) align.removeAttribute(name) else align.setAttribute(name, v) }
            if (style.align != was.align) put("horizontal", when (style.align) { CellAlign.LEFT -> "left"; CellAlign.CENTER -> "center"; CellAlign.RIGHT -> "right"; CellAlign.AUTO -> null })
            if (style.vertical != was.vertical) put("vertical", when (style.vertical) { CellVertical.TOP -> "top"; CellVertical.MIDDLE -> "center"; CellVertical.BOTTOM -> null })
            if (style.wrap != was.wrap) put("wrapText", if (style.wrap) "1" else null)
            xf.setAttribute("applyAlignment", "1")
        }
        if (xfs.kids().size > 60_000) throw DocumentException("Too many distinct cell styles")
        add("cellXfs", xf)
    }

    // ---- package ---------------------------------------------------------------------------

    private fun free(prefix: String, suffix: String): String = generateSequence(1) { it + 1 }.map { "$prefix$it$suffix" }.first { it !in parts }

    private fun addRel(owner: String, type: String, target: String): String {
        val path = PartRels.pathFor(owner)
        val doc = xml(parts[path] ?: """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="$PKG_REL"/>""".toByteArray())
        val used = doc.documentElement.kids().map { it.getAttribute("Id") }.toSet()
        val id = generateSequence(1) { it + 1 }.map { "rId$it" }.first { it !in used }
        doc.documentElement.appendChild(doc.createElementNS(PKG_REL, "Relationship").apply { setAttribute("Id", id); setAttribute("Type", "$REL/$type"); setAttribute("Target", "/$target") })
        parts[path] = doc.toBytes()
        return id
    }

    private fun removeRel(owner: String, id: String) {
        val path = PartRels.pathFor(owner); val doc = xml(parts[path] ?: return)
        doc.documentElement.kids().filter { it.getAttribute("Id") == id }.forEach(doc.documentElement::removeChild)
        parts[path] = doc.toBytes()
    }

    private fun type(part: String, contentType: String) {
        val doc = xml(parts.getValue(TYPES))
        doc.documentElement.appendChild(doc.createElementNS(doc.documentElement.namespaceURI, "Override").apply { setAttribute("PartName", "/$part"); setAttribute("ContentType", contentType) })
        parts[TYPES] = doc.toBytes()
    }

    /** Drops what nothing points at any more, such as the pictures of a deleted sheet. */
    private fun sweep() {
        val seen = hashSetOf(TYPES, "_rels/.rels")
        val queue = ArrayDeque(PartRels("", parts["_rels/.rels"]).list.filter { !it.external }.map { it.target })
        while (queue.isNotEmpty()) {
            val p = queue.removeFirst()
            if (p !in parts || !seen.add(p)) continue
            val rels = PartRels.pathFor(p)
            if (rels in parts) { seen += rels; PartRels.of(parts, p).list.filter { !it.external }.forEach { queue += it.target } }
        }
        val known = source?.let { reachable(it.parts) }.orEmpty()
        parts.keys.retainAll { it in seen || (source != null && it in source.parts && it !in known) }
        val doc = xml(parts.getValue(TYPES)); val root = doc.documentElement
        root.kids("Override").filter { it.getAttribute("PartName").trimStart('/') !in parts }.forEach(root::removeChild)
        parts[TYPES] = doc.toBytes()
    }

    private fun reachable(zip: Map<String, ByteArray>): Set<String> {
        val seen = HashSet<String>(); val queue = ArrayDeque(PartRels("", zip["_rels/.rels"]).list.filter { !it.external }.map { it.target })
        while (queue.isNotEmpty()) { val p = queue.removeFirst(); if (p !in zip || !seen.add(p)) continue; seen += PartRels.pathFor(p); PartRels.of(zip, p).list.filter { !it.external }.forEach { queue += it.target } }
        return seen
    }

    private fun Document.el(like: Element, name: String): Element = createElementNS(like.namespaceURI, like.prefix?.let { "$it:$name" } ?: name)

    /** Puts [el] where the schema wants it among its siblings. */
    private fun Element.put(el: Element, order: List<String>): Element {
        val rank = order.indexOf(el.localName)
        insertBefore(el, kids().firstOrNull { k -> order.indexOf(k.localName).let { it > rank } })
        return el
    }

    private fun num(v: Double): String = if (v == v.toLong().toDouble() && abs(v) < 1e15) v.toLong().toString() else java.math.BigDecimal(v).round(java.math.MathContext(15)).stripTrailingZeros().toString()
    private fun clean(text: String) = text.filter { it.code >= 32 || it == '\t' || it == '\n' }

    private companion object {
        const val WORKBOOK = "xl/workbook.xml"
        const val TYPES = "[Content_Types].xml"
        const val SPREADSHEET = "application/vnd.openxmlformats-officedocument.spreadsheetml"
        const val HEAD = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>"""
        const val EMPTY_SHEET = """$HEAD<worksheet xmlns="$SML" xmlns:r="$REL"><sheetData/></worksheet>"""
        const val STYLES = """$HEAD<styleSheet xmlns="$SML"><fonts count="1"><font><sz val="11"/><name val="Calibri"/><family val="2"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
        val PREFIXED = Regex("(_xlfn\\.(?:_xlws\\.)?)([A-Za-z0-9.]+)")
        val FUNCTION = Regex("(?<![A-Za-z0-9_.])[A-Za-z][A-Za-z0-9.]*(?=\\()")
        val FONT_ORDER = listOf("b", "i", "strike", "condense", "extend", "outline", "shadow", "u", "vertAlign", "sz", "color", "name", "family", "charset", "scheme")
        val BORDER_ORDER = listOf("start", "left", "end", "right", "top", "bottom", "diagonal", "vertical", "horizontal")
        val STYLE_ORDER = listOf("numFmts", "fonts", "fills", "borders", "cellStyleXfs", "cellXfs", "cellStyles", "dxfs", "tableStyles", "colors", "extLst")
        val BOOK_ORDER = listOf("fileVersion", "fileSharing", "workbookPr", "AlternateContent", "revisionPtr", "absPath", "workbookProtection", "bookViews", "sheets", "functionGroups", "externalReferences", "definedNames", "calcPr", "oleSize", "customWorkbookViews", "pivotCaches", "smartTagPr", "smartTagTypes", "webPublishing", "fileRecoveryPr", "webPublishObjects", "extLst")
        val SHEET_ORDER = listOf("sheetPr", "dimension", "sheetViews", "sheetFormatPr", "cols", "sheetData", "sheetCalcPr", "sheetProtection", "protectedRanges", "scenarios", "autoFilter", "sortState", "dataConsolidate", "customSheetViews", "mergeCells", "phoneticPr", "conditionalFormatting", "dataValidations", "hyperlinks", "printOptions", "pageMargins", "pageSetup", "headerFooter", "rowBreaks", "colBreaks", "customProperties", "cellWatches", "ignoredErrors", "smartTags", "drawing", "legacyDrawing", "legacyDrawingHF", "drawingHF", "picture", "oleObjects", "controls", "AlternateContent", "webPublishItems", "tableParts", "extLst")

        fun blank(): Map<String, ByteArray> = linkedMapOf(
            TYPES to """$HEAD<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="$SPREADSHEET.sheet.main+xml"/></Types>""".toByteArray(),
            "_rels/.rels" to """$HEAD<Relationships xmlns="$PKG_REL"><Relationship Id="rId1" Type="$REL/officeDocument" Target="xl/workbook.xml"/></Relationships>""".toByteArray(),
            WORKBOOK to """$HEAD<workbook xmlns="$SML" xmlns:r="$REL"><bookViews><workbookView/></bookViews><sheets/></workbook>""".toByteArray(),
        )
    }
}
