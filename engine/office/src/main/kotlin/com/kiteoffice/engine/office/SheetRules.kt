package com.kiteoffice.engine.office

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** How a rule makes a cell look. [bar] is the filled part of the cell, 0 to 1. */
data class RuleLook(val fill: Int? = null, val text: Int? = null, val bold: Boolean = false, val bar: Float? = null, val barColor: Int = 0) {
    fun on(style: CellStyle) = style.copy(backgroundArgb = fill ?: style.backgroundArgb, foregroundArgb = text ?: style.foregroundArgb, bold = bold || style.bold)
    internal fun over(o: RuleLook?) = if (o == null) this else RuleLook(fill ?: o.fill, text ?: o.text, bold || o.bold, bar ?: o.bar, if (bar != null) barColor else o.barColor)
}

/** A point of a colour scale or an end of a data bar: `min`, `max`, `num`, `percent`, `percentile` or `formula`. */
data class ScaleStop(val type: String, val value: String? = null, val color: Int = 0)

/** Colours cells by what is in them. The kinds and their names are those of the file format. */
data class ColorRule(
    val areas: List<CellRange>,
    val type: String,
    val operator: String? = null,
    /** Written for the top left cell of the first area; other cells shift them. */
    val formulas: List<String> = emptyList(),
    val look: RuleLook = RuleLook(),
    val stops: List<ScaleStop> = emptyList(),
    val text: String? = null,
    val rank: Int = 10,
    val percent: Boolean = false,
    val bottom: Boolean = false,
    val above: Boolean = true,
    val orEqual: Boolean = false,
    val stop: Boolean = false,
    val priority: Int = 1,
    /** Its place in the opened file; null for a rule made here. */
    val origin: Int? = null,
) {
    val described: String get() {
        val a = formulas.firstOrNull()?.trim('"').orEmpty(); val b = formulas.getOrNull(1)?.trim('"').orEmpty()
        return when (type) {
            "cellIs" -> when (operator) {
                "greaterThan" -> "More than $a"; "lessThan" -> "Less than $a"; "greaterThanOrEqual" -> "$a or more"; "lessThanOrEqual" -> "$a or less"
                "equal" -> "Equal to $a"; "notEqual" -> "Not $a"; "between" -> "From $a to $b"; else -> "Not from $a to $b"
            }
            "containsText" -> "Contains “${text.orEmpty()}”"; "notContainsText" -> "Does not contain “${text.orEmpty()}”"
            "beginsWith" -> "Starts with “${text.orEmpty()}”"; "endsWith" -> "Ends with “${text.orEmpty()}”"
            "containsBlanks" -> "Empty cells"; "notContainsBlanks" -> "Cells that are not empty"; "containsErrors" -> "Errors"; "notContainsErrors" -> "No errors"
            "duplicateValues" -> "Values that repeat"; "uniqueValues" -> "Values that occur once"
            "top10" -> (if (bottom) "Lowest " else "Highest ") + rank + if (percent) "%" else ""
            "aboveAverage" -> if (above) "Above average" else "Below average"
            "colorScale" -> "Colour scale"; "dataBar" -> "Data bars"; "timePeriod" -> "By date"
            else -> "Formula: ${formulas.firstOrNull().orEmpty()}"
        }
    }
    val shown: Boolean get() = type != "iconSet"
}

/** Cells that offer a list to choose from. [source] is `"a,b,c"` in quotes or a range. */
data class ListRule(val areas: List<CellRange>, val source: String, val origin: Int? = null) {
    /** The same list for the cells outside [cut]. */
    fun without(cut: CellRange): ListRule? {
        if (origin == FAR || areas.none(cut::touches)) return this
        val left = areas.flatMap { a ->
            if (!a.touches(cut)) listOf(a) else buildList {
                if (cut.top > a.top) add(a.copy(bottom = cut.top - 1))
                if (cut.bottom < a.bottom) add(a.copy(top = cut.bottom + 1))
                val top = maxOf(a.top, cut.top); val bottom = minOf(a.bottom, cut.bottom)
                if (cut.left > a.left) add(CellRange(top, a.left, bottom, cut.left - 1))
                if (cut.right < a.right) add(CellRange(top, cut.right + 1, bottom, a.right))
            }
        }.ifEmpty { return null }
        val was = areas.first(); val now = left.first()
        return ListRule(left, if (source.startsWith("\"")) source else FormulaRefs.shift(source, now.top - was.top, now.left - was.left))
    }
}

object SheetRules {
    private const val MAX_CELLS = 60_000
    private val byFormula = setOf("expression", "containsText", "notContainsText", "beginsWith", "endsWith", "containsBlanks", "notContainsBlanks", "containsErrors", "notContainsErrors", "timePeriod")

    fun looks(book: Workbook, index: Int, ev: FormulaEvaluator): Map<CellKey, RuleLook> {
        val sheet = book.sheets.getOrNull(index)?.takeIf { it.rules.isNotEmpty() } ?: return emptyMap()
        val lastRow = sheet.usedRows - 1; val lastCol = sheet.usedCols - 1
        val out = HashMap<CellKey, RuleLook>(); val stopped = HashSet<CellKey>()
        var left = MAX_CELLS
        for (rule in sheet.rules.sortedBy { it.priority }) {
            val keys = LinkedHashSet<CellKey>()
            fill@ for (a in rule.areas) for (r in a.top..minOf(a.bottom, lastRow)) for (c in a.left..minOf(a.right, lastCol)) { if (left-- <= 0) break@fill; keys += CellKey(r, c) }
            if (keys.isEmpty()) continue
            val test = tester(rule, index, keys, ev) ?: continue
            for (key in keys) {
                if (key in stopped) continue
                val look = test(key) ?: continue
                // Rules nearer the top win, and the others fill in what is left.
                out[key] = out[key]?.over(look) ?: look
                if (rule.stop) stopped += key
            }
        }
        return out
    }

    private fun tester(rule: ColorRule, index: Int, keys: Set<CellKey>, ev: FormulaEvaluator): ((CellKey) -> RuleLook?)? {
        val first = rule.areas.firstOrNull() ?: return null
        fun at(key: CellKey) = ev.value(index, key.row, key.col)
        fun formula(i: Int, key: CellKey): EvalValue? = rule.formulas.getOrNull(i)?.let { ev.evaluate(index, key, FormulaRefs.shift(it, key.row - first.top, key.col - first.left)) }
        fun only(yes: (CellKey) -> Boolean): (CellKey) -> RuleLook? = { if (yes(it)) rule.look else null }
        val numbers by lazy { keys.mapNotNull { (at(it) as? EvalValue.Num)?.value }.sorted() }
        fun place(s: ScaleStop): Double? = when (s.type) {
            "min" -> numbers.firstOrNull(); "max" -> numbers.lastOrNull()
            "percent" -> s.value?.toDoubleOrNull()?.let { p -> numbers.firstOrNull()?.let { it + (numbers.last() - it) * p / 100 } }
            "percentile" -> s.value?.toDoubleOrNull()?.takeIf { numbers.isNotEmpty() }?.let { p -> val x = (numbers.size - 1) * p.coerceIn(0.0, 100.0) / 100; val lo = numbers[floor(x).toInt()]; lo + (numbers[ceil(x).toInt()] - lo) * (x - floor(x)) }
            else -> s.value?.let { (ev.evaluate(index, CellKey(first.top, first.left), it) as? EvalValue.Num)?.value }
        }
        return when (rule.type) {
            in byFormula -> only { key -> when (val v = formula(0, key)) { is EvalValue.BoolValue -> v.value; is EvalValue.Num -> v.value != 0.0; else -> false } }
            "cellIs" -> only { key ->
                val v = at(key); val a = formula(0, key)
                if (v is EvalValue.Err || a == null || a is EvalValue.Err) return@only false
                val c = compare(v, a)
                when (rule.operator) {
                    "greaterThan" -> c > 0; "lessThan" -> c < 0; "greaterThanOrEqual" -> c >= 0; "lessThanOrEqual" -> c <= 0; "equal" -> c == 0; "notEqual" -> c != 0
                    else -> { val b = formula(1, key) ?: return@only false; val low = if (compare(a, b) <= 0) a else b; val high = if (low === a) b else a; (compare(v, low) >= 0 && compare(v, high) <= 0) == (rule.operator == "between") }
                }
            }
            "duplicateValues", "uniqueValues" -> {
                fun id(key: CellKey) = when (val v = at(key)) { is EvalValue.Num -> v.value; is EvalValue.Str -> v.value.lowercase().ifEmpty { null }; is EvalValue.BoolValue -> v.value; else -> null }
                val count = keys.mapNotNull(::id).groupingBy { it }.eachCount()
                only { key -> id(key)?.let { count.getValue(it) > 1 } == (rule.type == "duplicateValues") && id(key) != null }
            }
            "top10" -> {
                if (numbers.isEmpty()) return null
                val n = (if (rule.percent) numbers.size * rule.rank / 100 else rule.rank).coerceIn(1, numbers.size)
                val edge = if (rule.bottom) numbers[n - 1] else numbers[numbers.size - n]
                only { key -> (at(key) as? EvalValue.Num)?.value?.let { if (rule.bottom) it <= edge else it >= edge } == true }
            }
            "aboveAverage" -> {
                if (numbers.isEmpty()) return null
                val mean = numbers.average()
                only { key -> (at(key) as? EvalValue.Num)?.value?.let { (if (rule.above) it > mean else it < mean) || (rule.orEqual && it == mean) } == true }
            }
            "colorScale" -> {
                val stops = rule.stops.map { (place(it) ?: return null) to it.color }.sortedBy { it.first }
                if (stops.size < 2) return null
                return { key ->
                    (at(key) as? EvalValue.Num)?.value?.let { v ->
                        val i = stops.indexOfLast { it.first <= v }.coerceIn(0, stops.size - 2)
                        val (lo, from) = stops[i]; val (hi, to) = stops[i + 1]
                        RuleLook(fill = mix(from, to, if (hi > lo) ((v - lo) / (hi - lo)).coerceIn(0.0, 1.0).toFloat() else 0f))
                    }
                }
            }
            "dataBar" -> {
                if (rule.stops.size < 2 || numbers.isEmpty()) return null
                val lo = (place(rule.stops[0]) ?: return null).let { if (rule.stops[0].type == "min") minOf(it, 0.0) else it }
                val hi = place(rule.stops[1]) ?: return null
                return { key -> (at(key) as? EvalValue.Num)?.value?.let { RuleLook(bar = if (hi > lo) ((it - lo) / (hi - lo)).coerceIn(0.0, 1.0).toFloat() else 0f, barColor = rule.look.barColor) } }
            }
            else -> null
        }
    }

    /** Excel's order: numbers, then text without regard to case, then TRUE and FALSE. An empty cell counts as zero or as no text. */
    private fun compare(a: EvalValue, b: EvalValue): Int {
        fun rank(v: EvalValue) = when (v) { is EvalValue.Str -> 1; is EvalValue.BoolValue -> 2; else -> 0 }
        if (a is EvalValue.Empty && b is EvalValue.Str) return if (b.value.isEmpty()) 0 else -1
        val r = rank(a).compareTo(rank(b)); if (r != 0) return r
        return when (a) {
            is EvalValue.Str -> a.value.compareTo((b as EvalValue.Str).value, true)
            is EvalValue.BoolValue -> a.value.compareTo((b as EvalValue.BoolValue).value)
            else -> ((a as? EvalValue.Num)?.value ?: 0.0).compareTo((b as? EvalValue.Num)?.value ?: 0.0)
        }
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        fun part(shift: Int) = (((a shr shift) and 255) + (((b shr shift) and 255) - ((a shr shift) and 255)) * t).roundToInt()
        return (0xFF shl 24) or (part(16) shl 16) or (part(8) shl 8) or part(0)
    }

    /** What the cell offers to choose from, or null when it has no list. */
    fun options(book: Workbook, index: Int, key: CellKey, ev: FormulaEvaluator): List<String>? {
        val rule = book.sheets.getOrNull(index)?.lists?.lastOrNull { r -> r.areas.any { key in it } } ?: return null
        val source = rule.source.trim()
        if (source.startsWith("\"")) return source.removeSurrounding("\"").replace("\"\"", "\"").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val first = rule.areas.first()
        val values = when (val v = ev.evaluate(index, key, FormulaRefs.shift(source, key.row - first.top, key.col - first.left))) { is EvalValue.Range -> v.values; is EvalValue.Err -> return null; else -> listOf(v) }
        return values.filter { it !is EvalValue.Empty }.map { FormulaEvaluator.display(it, null) }.filter { it.isNotEmpty() }.take(200)
    }

    internal fun ColorRule.moved(own: Boolean, sheet: String, edit: GridEdit): ColorRule? {
        val to = if (own) areas.mapNotNull(edit::range).ifEmpty { return null } else areas
        return copy(areas = to, formulas = formulas.map { FormulaRefs.adjust(it, own, sheet, edit) })
    }

    internal fun ListRule.moved(own: Boolean, sheet: String, edit: GridEdit): ListRule? {
        val to = if (own) areas.mapNotNull(edit::range).ifEmpty { return null } else areas
        return copy(areas = to, source = if (source.startsWith("\"")) source else FormulaRefs.adjust(source, own, sheet, edit))
    }
}

/** Turns printed text into a cell: amounts become numbers that look the same, and everything else stays text. */
object PrintedCell {
    private val AMOUNT = Regex("""^(\()?\s*(-)?\s*([₹$€£])?\s*(-)?\s*(\d{1,3}(?:,\d{2,3})+|\d{1,14})(\.\d{1,4})?\s*(%)?(\))?$""")

    fun of(printed: String): Cell {
        val text = printed.trim()
        if (text.isEmpty()) return Cell()
        val g = AMOUNT.matchEntire(text)?.groupValues
        // A number with zeros in front is a code, not an amount.
        val code = g != null && g[5].length > 1 && g[5].startsWith("0")
        if (g == null || code || g[1].isEmpty() != g[8].isEmpty()) {
            return Cell(if (text[0] in "='" || FormulaEvaluator.literal(text) !is EvalValue.Str) "'$text" else text)
        }
        val minus = if (g[1].isNotEmpty() || g[2].isNotEmpty() || g[4].isNotEmpty()) "-" else ""
        val number = g[5].replace(",", "") + g[6]
        val decimals = if (g[6].isEmpty()) "" else "." + "0".repeat(g[6].length - 1)
        val whole = if (',' in g[5] || g[3].isNotEmpty()) "#,##0" else "0"
        if (g[7].isNotEmpty()) return Cell(java.math.BigDecimal(minus + number).movePointLeft(2).toPlainString(), style = CellStyle(numberFormat = "0$decimals%"))
        val format = (if (g[3].isEmpty()) "" else "\"${g[3]}\"") + whole + decimals
        return Cell(minus + number, style = CellStyle(numberFormat = format.takeIf { it != "0" }))
    }
}
