package com.kiteoffice.engine.office

import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.document.Limits
import java.util.UUID

data class CellRange(val top: Int, val left: Int, val bottom: Int, val right: Int) {
    operator fun contains(key: CellKey) = key.row in top..bottom && key.col in left..right
    fun touches(o: CellRange) = top <= o.bottom && bottom >= o.top && left <= o.right && right >= o.left
    val text: String get() = name(top, left).let { a -> if (top == bottom && left == right) a else "$a:${name(bottom, right)}" }
    val absolute: String get() = "${'$'}${TextFormats.columnName(left)}${'$'}${top + 1}" + if (top == bottom && left == right) "" else ":${'$'}${TextFormats.columnName(right)}${'$'}${bottom + 1}"

    companion object {
        private val PATTERN = Regex("^\\$?([A-Za-z]{1,3})\\$?(\\d{1,7})(?::\\$?([A-Za-z]{1,3})\\$?(\\d{1,7}))?$")
        fun name(row: Int, col: Int) = TextFormats.columnName(col) + (row + 1)
        fun parse(text: String): CellRange? {
            val (c1, r1, c2, r2) = PATTERN.matchEntire(text.trim())?.destructured ?: return null
            val a = TextFormats.columnIndex(c1); val b = r1.toInt() - 1
            val c = if (c2.isEmpty()) a else TextFormats.columnIndex(c2); val d = if (r2.isEmpty()) b else r2.toInt() - 1
            return CellRange(minOf(b, d), minOf(a, c), maxOf(b, d), maxOf(a, c)).takeIf { it.top >= 0 }
        }
    }
}

/** Where a chart series takes its name, labels and numbers from, such as `Sheet1!$B$2:$B$9`. */
data class ChartRef(val name: String?, val categories: String?, val values: String?)

/** A picture, chart or drawing lying on the grid. Its corner is fixed to a cell; distances are in EMU (9525 to a pixel). */
data class SheetObject(
    val row: Int,
    val col: Int,
    val dx: Long = 0,
    val dy: Long = 0,
    val widthEmu: Long,
    val heightEmu: Long,
    /** Key into [Workbook.media]. */
    val image: String? = null,
    val chart: SlideChart? = null,
    val refs: List<ChartRef> = emptyList(),
    /** The words of a drawing that is kept in the file but cannot be edited here. */
    val label: String? = null,
    val crop: SlideCrop? = null,
    val sourceKey: Int? = null,
    /** Degrees, clockwise, around the middle. Place and size are those before turning. */
    val rotation: Float = 0f,
    val id: String = UUID.randomUUID().toString(),
)

/** One row or column put in or taken out, remembered so the rest of the file can be moved along when saving. */
data class GridEdit(val rows: Boolean, val at: Int, val insert: Boolean) {
    fun index(i: Int): Int? = if (insert) (if (i >= at) i + 1 else i) else if (i == at) null else if (i > at) i - 1 else i
    fun span(from: Int, to: Int): IntRange? {
        if (insert) return (if (from >= at) from + 1 else from)..(if (to >= at) to + 1 else to)
        if (from == at && to == at) return null
        return (if (from > at) from - 1 else from)..(if (to >= at) to - 1 else to)
    }
    fun range(r: CellRange): CellRange? = if (rows) span(r.top, r.bottom)?.let { r.copy(top = it.first, bottom = it.last) } else span(r.left, r.right)?.let { r.copy(left = it.first, right = it.last) }
    fun key(k: CellKey): CellKey? = if (rows) index(k.row)?.let { k.copy(row = it) } else index(k.col)?.let { k.copy(col = it) }
}

/** Puts in or takes out a row or column and moves everything that points past it: formulas on every sheet, names, merges, pictures and charts. */
fun Workbook.edit(sheetIndex: Int, edit: GridEdit): Workbook {
    val target = sheets.getOrNull(sheetIndex) ?: return this
    fun move(o: SheetObject): SheetObject = if (edit.rows) o.copy(row = edit.index(o.row) ?: o.row) else o.copy(col = edit.index(o.col) ?: o.col)
    fun <V> Map<Int, V>.shift() = entries.mapNotNull { (k, v) -> edit.index(k)?.let { it to v } }.toMap()
    val updated = sheets.mapIndexed { i, sheet ->
        val own = i == sheetIndex
        fun Cell.adjusted() = if (formula == null) this else FormulaRefs.adjust(formula, own, target.name, edit).let { if (it == formula) this else copy(formula = it) }
        val cells = LinkedHashMap<CellKey, Cell>(sheet.cells.size * 2)
        for ((key, cell) in sheet.cells) {
            val at = if (own) edit.key(key) ?: continue else key
            if (at.row < Limits.MAX_SHEET_ROWS && at.col < Limits.MAX_SHEET_COLUMNS) cells[at] = cell.adjusted()
        }
        val objects = sheet.objects.map { o -> (if (own) move(o) else o).copy(refs = o.refs.map { it.map { f -> FormulaRefs.adjust(f, false, target.name, edit) } }) }
        val rules = with(SheetRules) { sheet.rules.mapNotNull { it.moved(own, target.name, edit) } }
        val lists = with(SheetRules) { sheet.lists.mapNotNull { it.moved(own, target.name, edit) } }
        if (!own) sheet.copy(cells = cells, objects = objects, rules = rules, lists = lists) else sheet.copy(
            cells = cells, objects = objects, rules = rules, lists = lists,
            columnWidths = if (edit.rows) sheet.columnWidths else sheet.columnWidths.shift(),
            rowHeights = if (edit.rows) sheet.rowHeights.shift() else sheet.rowHeights,
            hiddenRows = if (edit.rows) sheet.hiddenRows.mapNotNull(edit::index).toSet() else sheet.hiddenRows,
            hiddenCols = if (edit.rows) sheet.hiddenCols else sheet.hiddenCols.mapNotNull(edit::index).toSet(),
            merges = sheet.merges.mapNotNull(edit::range).filter { it.top != it.bottom || it.left != it.right },
            edits = sheet.edits + edit,
        )
    }
    return copy(sheets = updated, namedRanges = namedRanges.map { it.copy(reference = FormulaRefs.adjust(it.reference, it.sheetIndex == sheetIndex || (it.sheetIndex == null && sheets.size == 1), target.name, edit)) })
}

internal fun ChartRef.map(f: (String) -> String) = ChartRef(name?.let(f), categories?.let(f), values?.let(f))

/** The chart with the numbers now in its cells, or as it was stored when it takes them from somewhere else. */
fun Workbook.liveChart(o: SheetObject, evaluator: FormulaEvaluator): SlideChart? {
    val chart = o.chart ?: return null
    if (o.refs.size != chart.series.size) return chart
    fun cells(ref: String?): List<EvalValue>? {
        val text = ref?.trim('(', ')') ?: return null
        val sheet = sheets.indexOfFirst { it.name.equals(text.substringBeforeLast('!', "").trim('\'').replace("''", "'"), true) }.takeIf { it >= 0 } ?: return null
        val r = CellRange.parse(text.substringAfterLast('!')) ?: return null
        if ((r.bottom - r.top + 1L) * (r.right - r.left + 1) > 2000) return null
        return (r.top..r.bottom).flatMap { row -> (r.left..r.right).map { evaluator.value(sheet, row, it) } }
    }
    val values = o.refs.map { cells(it.values) ?: return chart }
    val n = values.maxOfOrNull { it.size } ?: return chart
    val categories = cells(o.refs.firstOrNull()?.categories)?.map { FormulaEvaluator.display(it) }
    return chart.copy(
        categories = (0 until n).map { categories?.getOrNull(it) ?: chart.categories.getOrNull(it) ?: "${it + 1}" },
        series = chart.series.mapIndexed { i, s -> s.copy(name = cells(o.refs[i].name)?.joinToString(" ") { FormulaEvaluator.display(it) } ?: s.name, values = values[i].map { (it as? EvalValue.Num)?.value?.toFloat() }) },
    )
}

/** A chart of [range], reading a header row and a label column where the cells hold text. */
fun Workbook.chartFrom(sheetIndex: Int, range: CellRange, kind: ChartKind, evaluator: FormulaEvaluator = FormulaEvaluator(this)): Pair<SlideChart, List<ChartRef>>? {
    val sheet = sheets.getOrNull(sheetIndex) ?: return null
    val area = CellRange(range.top, range.left, minOf(range.bottom, sheet.usedRows - 1), minOf(range.right, sheet.usedCols - 1))
    if (area.bottom < area.top || area.right < area.left) return null
    fun number(r: Int, c: Int) = evaluator.value(sheetIndex, r, c) is EvalValue.Num
    fun blank(r: Int, c: Int) = evaluator.value(sheetIndex, r, c) is EvalValue.Empty
    val labels = area.right > area.left && (area.top..area.bottom).drop(1).ifEmpty { listOf(area.top) }.any { !number(it, area.left) && !blank(it, area.left) }
    val first = area.left + if (labels) 1 else 0
    val header = area.bottom > area.top && (first..area.right).any { !number(area.top, it) && !blank(area.top, it) }
    val start = area.top + if (header) 1 else 0
    val prefix = "'${sheet.name.replace("'", "''")}'!"
    val columns = (first..area.right).filter { c -> (start..area.bottom).any { number(it, c) } }.take(if (kind == ChartKind.PIE || kind == ChartKind.DOUGHNUT) 1 else 12)
    if (columns.isEmpty()) return null
    val refs = columns.map { c ->
        ChartRef(
            if (header) prefix + CellRange(area.top, c, area.top, c).absolute else null,
            if (labels) prefix + CellRange(start, area.left, area.bottom, area.left).absolute else null,
            prefix + CellRange(start, c, area.bottom, c).absolute,
        )
    }
    val chart = SlideChart(kind, emptyList(), columns.map { ChartSeries("Column ${TextFormats.columnName(it)}", emptyList()) })
    val live = copy().liveChart(SheetObject(0, 0, widthEmu = 1, heightEmu = 1, chart = chart, refs = refs), evaluator) ?: return null
    return live.copy(title = if (live.series.size == 1 && header) live.series[0].name else "") to refs
}
