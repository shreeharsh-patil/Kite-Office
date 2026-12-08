package com.kiteoffice.engine.office

import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.document.DocumentEngine
import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.core.document.EngineCapability
import com.kiteoffice.core.document.Limits
import com.kiteoffice.engine.office.xml.Element
import java.nio.charset.StandardCharsets
import java.util.Locale

class SpreadsheetEngine : DocumentEngine<Workbook> {
    override val name = "Kite formula engine"

    override fun capabilities() = listOf(
        EngineCapability("xlsx", true, true, "values, formulas (incl. cross-sheet), named ranges, multiple sheets, cell formats, borders, merged cells, frozen panes, pictures and charts; everything else in an opened file is kept as it was"),
        EngineCapability("ods", true, true, "values, formulas (incl. cross-sheet), multiple sheets; cell styling is not exported"),
        EngineCapability("csv", true, true, "first sheet, values only; formulas are not exported"),
        EngineCapability("tsv", true, true, "first sheet, values only"),
    )

    override fun create(kind: DocumentKind, title: String): Workbook = Workbook(title, listOf(Sheet("Sheet 1")))

    override fun open(extension: String, bytes: ByteArray): Workbook = when (extension.lowercase(Locale.ROOT)) {
        "xlsx" -> XlsxReader(ZipIo.read(bytes)).read()
        "ods" -> readOds(bytes)
        "csv" -> readDelimited(bytes, ',')
        "tsv" -> readDelimited(bytes, '\t')
        "xls" -> throw DocumentException("Legacy binary .xls is not supported. Convert it to .xlsx in Excel or LibreOffice, then import it.")
        else -> throw DocumentException("Unsupported spreadsheet format: .$extension")
    }

    override fun save(extension: String, document: Workbook): ByteArray = when (extension.lowercase(Locale.ROOT)) {
        "xlsx" -> XlsxWriter(document).write()
        "ods" -> writeOds(document)
        "csv" -> writeDelimited(document, ',').toByteArray(StandardCharsets.UTF_8)
        "tsv" -> writeDelimited(document, '\t').toByteArray(StandardCharsets.UTF_8)
        else -> throw DocumentException("Unsupported spreadsheet export: .$extension")
    }

    // ---- ODS reader/writer ----------------------------------------------------------------
    private fun readOds(bytes: ByteArray): Workbook {
        val zip = ZipIo.read(bytes)
        val xmlBytes = zip["content.xml"] ?: throw DocumentException("This is not an OpenDocument spreadsheet")
        val xml = parseXml(xmlBytes)
        val sheets = ArrayList<Sheet>()
        for (table in xml.getElementsByTagNameNS(TABLE_NS, "table").asElements()) {
            if (sheets.size >= 40) break
            if (table.getAttributeNS(TABLE_NS, "name") == "NamedExpressions") continue
            val name = table.getAttributeNS(TABLE_NS, "name").ifBlank { "Sheet ${sheets.size + 1}" }.take(31)
            val cells = LinkedHashMap<CellKey, Cell>()
            var row = 0
            val rowIterator = table.childElements().filter { it.localName == "table-row" }.iterator()
            while (rowIterator.hasNext() && row < Limits.MAX_SHEET_ROWS) {
                val rowEl = rowIterator.next()
                val rowRepeat = rowEl.getAttributeNS(TABLE_NS, "number-rows-repeated").toIntOrNull()?.coerceIn(1, 10_000) ?: 1
                val rowCells = ArrayList<Pair<Int, Cell>>()
                var col = 0
                for (cellEl in rowEl.childElements()) {
                    if (cellEl.localName != "table-cell" && cellEl.localName != "covered-table-cell") continue
                    val repeat = cellEl.getAttributeNS(TABLE_NS, "number-columns-repeated").toIntOrNull()?.coerceIn(1, 10_000) ?: 1
                    if (col >= Limits.MAX_SHEET_COLUMNS) break
                    val cell = parseOdsCell(cellEl)
                    if (!cell.isBlank) rowCells += col to cell
                    col += repeat
                }
                val repeatRows = if (rowCells.isEmpty()) minOf(rowRepeat, Limits.MAX_SHEET_ROWS - row) else 1
                for (r in 0 until repeatRows) {
                    for ((colIndex, cell) in rowCells) if (colIndex in 0 until Limits.MAX_SHEET_COLUMNS) cells[CellKey(row + r, colIndex)] = cell
                }
                row += repeatRows
            }
            sheets += Sheet(name, cells)
        }
        if (sheets.isEmpty()) sheets += Sheet("Sheet 1")
        return Workbook("Untitled", sheets)
    }

    private fun parseOdsCell(el: Element): Cell {
        val formulaAttr = el.getAttributeNS(TABLE_NS, "formula")
        val type = el.getAttributeNS(OFFICE_NS, "value-type")
        val text = el.getElementsByTagNameNS(TEXT_NS, "p").asElements().joinToString("\n") { it.textContent }
        val formula = formulaAttr.takeIf { it.isNotBlank() }?.let(::fromOdfFormula)?.trim()?.removePrefix("=")?.takeIf { it.isNotEmpty() }?.take(4096)
        if (formula != null) return Cell("", formula)
        val input = when (type) {
            "float", "percentage", "currency" -> el.getAttributeNS(OFFICE_NS, "value").ifBlank { text }
            "boolean" -> if (el.getAttributeNS(OFFICE_NS, "boolean-value") == "true") "TRUE" else "FALSE"
            "date" -> el.getAttributeNS(OFFICE_NS, "date-value").ifBlank { text }
            "string" -> text
            else -> text
        }
        return Cell(input)
    }

    private fun writeOds(workbook: Workbook): ByteArray {
        if (workbook.sheets.size > 40) throw DocumentException("A workbook can have at most 40 sheets")
        val evaluator = FormulaEvaluator(workbook)
        val body = StringBuilder()
        for ((sheetIndex, sheet) in workbook.sheets.withIndex()) {
            body.append("""<table:table table:name="${esc(sheet.name.take(31))}">""")
            val byRow = sheet.cells.entries.filter { it.key.row in 0 until Limits.MAX_SHEET_ROWS && it.key.col in 0 until Limits.MAX_SHEET_COLUMNS && !it.value.isBlank }.groupBy { it.key.row }.toSortedMap()
            var r = 0
            for ((row, entries) in byRow) {
                if (row > r) {
                    body.append("""<table:table-row table:number-rows-repeated="${row - r}"><table:table-cell/></table:table-row>""")
                    r = row
                }
                body.append("<table:table-row>")
                var c = 0
                for ((key, cell) in entries.sortedBy { it.key.col }) {
                    val col = key.col
                    if (col > c) body.append("""<table:table-cell table:number-columns-repeated="${col - c}"/>""")
                    val value = evaluator.value(sheetIndex, row, col)
                    body.append("<table:table-cell")
                    cell.formula?.trim()?.removePrefix("=")?.takeIf { it.isNotEmpty() }?.let { body.append(""" table:formula="of:=${esc(toOdfFormula(it))}"""") }
                    when (value) {
                        is EvalValue.Num -> body.append(""" office:value-type="float" office:value="${fmt(value.value)}"><text:p>${esc(FormulaEvaluator.display(value, cell.style.numberFormat))}</text:p>""")
                        is EvalValue.BoolValue -> body.append(""" office:value-type="boolean" office:boolean-value="${value.value}"><text:p>${if (value.value) "TRUE" else "FALSE"}</text:p>""")
                        is EvalValue.Err -> body.append(""" office:value-type="string"><text:p>${esc(value.code)}</text:p>""")
                        else -> body.append(""" office:value-type="string"><text:p>${esc(FormulaEvaluator.display(value, cell.style.numberFormat))}</text:p>""")
                    }
                    body.append("</table:table-cell>")
                    c = col + 1
                }
                body.append("</table:table-row>")
                r = row + 1
            }
            body.append("</table:table>")
        }
        val content = """<?xml version="1.0" encoding="UTF-8"?><office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0" xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" office:version="1.3"><office:body><office:spreadsheet>$body</office:spreadsheet></office:body></office:document-content>"""
        val manifest = """<?xml version="1.0" encoding="UTF-8"?><manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.3"><manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.spreadsheet"/><manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/></manifest:manifest>"""
        return ZipIo.write(
            listOf(
                "mimetype" to "application/vnd.oasis.opendocument.spreadsheet".toByteArray(StandardCharsets.US_ASCII),
                "content.xml" to content.toUtf8(),
                "META-INF/manifest.xml" to manifest.toUtf8(),
            ),
            stored = setOf("mimetype"),
        )
    }

    private fun toOdfFormula(formula: String): String {
        var f = formula.trim().removePrefix("=")
        // Sheet-qualified ranges and refs first so they are not split at '!'.
        f = Regex("('(?:[^']|'')+'|[A-Za-z_][A-Za-z0-9_.]*)!\\$?([A-Za-z]{1,3}\\$?\\d+):\\$?([A-Za-z]{1,3}\\$?\\d+)").replace(f) {
            val s = it.groupValues[1]
            "[$s.${it.groupValues[2].uppercase(Locale.ROOT)}:$s.${it.groupValues[3].uppercase(Locale.ROOT)}]"
        }
        f = Regex("('(?:[^']|'')+'|[A-Za-z_][A-Za-z0-9_.]*)!\\$?([A-Za-z]{1,3}\\$?\\d+)").replace(f) {
            "[${it.groupValues[1]}.${it.groupValues[2].uppercase(Locale.ROOT)}]"
        }
        f = Regex("(?<!\\.)\\b([A-Za-z]{1,3}\\d+):([A-Za-z]{1,3}\\d+)\\b").replace(f) { "[.${it.groupValues[1].uppercase(Locale.ROOT)}:.${it.groupValues[2].uppercase(Locale.ROOT)}]" }
        f = Regex("(?<![:.\\[!])\\b([A-Za-z]{1,3}\\d+)\\b(?!\\])").replace(f) { "[.${it.groupValues[1].uppercase(Locale.ROOT)}]" }
        val out = StringBuilder()
        var inString = false
        for (ch in f) {
            if (ch == '"') { inString = !inString; out.append(ch) }
            else if (ch == ',' && !inString) out.append(';')
            else out.append(ch)
        }
        return out.toString()
    }

    private fun fromOdfFormula(formula: String): String {
        var f = formula.trim().removePrefix("of:=").removePrefix("oooc:=").removePrefix("=")
        f = f.replace("COM.MICROSOFT.", "").replace("ORG.OPENOFFICE.", "")
        f = Regex("\\[\\$?('(?:[^']|'')+'|[^.\\]]+)\\.\\$?([A-Za-z]+)\\$?(\\d+):\\$?(?:'(?:[^']|'')+'|[^.\\]]+)\\.\\$?([A-Za-z]+)\\$?(\\d+)\\]").replace(f) {
            "${it.groupValues[1]}!${it.groupValues[2]}${it.groupValues[3]}:${it.groupValues[4]}${it.groupValues[5]}"
        }
        f = Regex("\\[\\$?('(?:[^']|'')+'|[^.\\]]+)\\.\\$?([A-Za-z]+)\\$?(\\d+)\\]").replace(f) {
            "${it.groupValues[1]}!${it.groupValues[2]}${it.groupValues[3]}"
        }
        f = Regex("\\[\\.\\$?([A-Za-z]+)\\$?(\\d+):\\.\\$?([A-Za-z]+)\\$?(\\d+)\\]").replace(f) { "${it.groupValues[1]}${it.groupValues[2]}:${it.groupValues[3]}${it.groupValues[4]}" }
        f = Regex("\\[\\.\\$?([A-Za-z]+)\\$?(\\d+)\\]").replace(f) { "${it.groupValues[1]}${it.groupValues[2]}" }
        return f.replace(';', ',')
    }

    // ---- Delimited text -------------------------------------------------------------------
    private fun readDelimited(bytes: ByteArray, delimiter: Char): Workbook {
        var text = bytes.toString(StandardCharsets.UTF_8)
        if (text.startsWith("\uFEFF")) text = text.substring(1)
        if (text.any { it.code == 0 }) throw DocumentException("This file contains binary data, not delimited text")
        val cells = LinkedHashMap<CellKey, Cell>()
        var row = 0; var col = 0
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        fun commitCell() {
            if (row < Limits.MAX_SHEET_ROWS && col < Limits.MAX_SHEET_COLUMNS && field.isNotEmpty()) cells[CellKey(row, col)] = Cell(field.toString())
            field.clear(); col++
        }
        fun commitRow() { commitCell(); row++; col = 0 }
        while (i < text.length && row < Limits.MAX_SHEET_ROWS) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') { field.append('"'); i++ } else inQuotes = false
                } else field.append(ch)
            } else when (ch) {
                '"' -> if (field.isEmpty()) inQuotes = true else field.append(ch)
                delimiter -> commitCell()
                '\r' -> { if (i + 1 < text.length && text[i + 1] == '\n') i++; commitRow() }
                '\n' -> commitRow()
                else -> field.append(ch)
            }
            i++
        }
        if (field.isNotEmpty() || col > 0) commitRow()
        return Workbook("Untitled", listOf(Sheet("Sheet 1", cells)))
    }

    private fun writeDelimited(workbook: Workbook, delimiter: Char): String {
        val sheet = workbook.activeSheet
        val evaluator = FormulaEvaluator(workbook)
        val rows = sheet.usedRows.coerceAtLeast(1)
        val cols = sheet.usedCols.coerceAtLeast(1)
        val out = StringBuilder()
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if (c > 0) out.append(delimiter)
                val text = FormulaEvaluator.display(evaluator.value(workbook.activeIndex, r, c), sheet.cell(r, c).style.numberFormat)
                if (text.any { it == delimiter || it == '"' || it == '\n' || it == '\r' }) {
                    out.append('"').append(text.replace("\"", "\"\"")).append('"')
                } else out.append(text)
            }
            out.append("\r\n")
        }
        return out.toString()
    }

    // ---- helpers --------------------------------------------------------------------------
    private fun parseXml(bytes: ByteArray): com.kiteoffice.engine.office.xml.Document = SafeXml.parse(bytes, "The workbook XML is malformed")

    private fun Element.childElements(): List<Element> {
        val out = ArrayList<Element>()
        for (i in 0 until childNodes.length) (childNodes.item(i) as? Element)?.let(out::add)
        return out
    }
    private fun com.kiteoffice.engine.office.xml.NodeList?.asElements(): List<Element> = if (this == null) emptyList() else (0 until length).mapNotNull { item(it) as? Element }
    private fun String.toUtf8(): ByteArray = toByteArray(StandardCharsets.UTF_8)
    private fun fmt(value: Float): String = String.format(Locale.ROOT, "%.3f", value).trimEnd('0').trimEnd('.')
    private fun fmt(value: Double): String = if (value == value.toLong().toDouble() && kotlin.math.abs(value) < 1e15) value.toLong().toString() else String.format(Locale.ROOT, "%.12g", value)
    private fun esc(text: String): String = buildString(text.length) {
        for (ch in text) when (ch) {
            '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;"); '"' -> append("&quot;")
            else -> if (ch.code >= 32 || ch == '\t' || ch == '\n') append(ch)
        }
    }

    companion object {
        private const val SHEET_NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        private const val OFFICE_REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        private const val PKG_REL_NS = "http://schemas.openxmlformats.org/package/2006/relationships"
        private const val TABLE_NS = "urn:oasis:names:tc:opendocument:xmlns:table:1.0"
        private const val OFFICE_NS = "urn:oasis:names:tc:opendocument:xmlns:office:1.0"
        private const val TEXT_NS = "urn:oasis:names:tc:opendocument:xmlns:text:1.0"

    }
}
