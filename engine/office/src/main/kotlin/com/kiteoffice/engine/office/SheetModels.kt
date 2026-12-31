package com.kiteoffice.engine.office

import com.kiteoffice.core.common.TextFormats
import java.util.Locale

data class CellKey(val row: Int, val col: Int)

enum class CellVertical { TOP, MIDDLE, BOTTOM }

enum class CellAlign { AUTO, LEFT, CENTER, RIGHT }

data class CellStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val backgroundArgb: Int? = null,
    val foregroundArgb: Int? = null,
    val align: CellAlign = CellAlign.AUTO,
    val numberFormat: String? = null,
    val strike: Boolean = false,
    val wrap: Boolean = false,
    /** Points; null is the workbook's normal size. */
    val fontSize: Float? = null,
    val vertical: CellVertical = CellVertical.BOTTOM,
    /** Lines around the cell: 1 left, 2 top, 4 right, 8 bottom. */
    val borders: Int = 0,
    /** The style in the opened file this one started from, so that whatever Kite does not show is kept. */
    val base: Int? = null,
)

data class Cell(
    /** Raw literal text when there is no formula. */
    val input: String = "",
    /** Formula expression without the leading '='. */
    val formula: String? = null,
    val style: CellStyle = CellStyle(),
    /** Where the cell's hyperlink goes. Read from the file, which keeps it when saving. */
    val link: String? = null,
) {
    val isBlank: Boolean get() = input.isEmpty() && formula == null && style == CellStyle()
    val editorText: String get() = formula?.let { "=$it" } ?: input
}

data class Sheet(
    val name: String,
    val cells: Map<CellKey, Cell> = emptyMap(),
    val columnWidths: Map<Int, Float> = emptyMap(),
    val rowHeights: Map<Int, Float> = emptyMap(),
    val frozenRows: Int = 0,
    val frozenCols: Int = 0,
    val merges: List<CellRange> = emptyList(),
    val hiddenRows: Set<Int> = emptySet(),
    val hiddenCols: Set<Int> = emptySet(),
    val objects: List<SheetObject> = emptyList(),
    /** The part of the opened file this sheet came from. */
    val part: String? = null,
    val edits: List<GridEdit> = emptyList(),
    val rules: List<ColorRule> = emptyList(),
    val lists: List<ListRule> = emptyList(),
) {
    fun cell(row: Int, col: Int): Cell = cells[CellKey(row, col)] ?: Cell()
    fun withCell(row: Int, col: Int, cell: Cell): Sheet {
        val updated = LinkedHashMap(cells)
        val key = CellKey(row, col)
        if (cell.isBlank) updated.remove(key) else updated[key] = cell
        return copy(cells = updated)
    }
    val usedRows: Int get() = cells.keys.maxOfOrNull { it.row }?.plus(1) ?: 0
    val usedCols: Int get() = cells.keys.maxOfOrNull { it.col }?.plus(1) ?: 0
    val nonEmptyCount: Int get() = cells.values.count { it.formula != null || it.input.isNotBlank() }
}

data class NamedRange(val name: String, val reference: String, val sheetIndex: Int? = null) {
    /** Names Excel makes for itself, such as print areas. */
    val internal: Boolean get() = name.startsWith("_xlnm") || name.startsWith("_xl")
}

data class Workbook(
    val title: String,
    val sheets: List<Sheet> = listOf(Sheet("Sheet 1")),
    val activeIndex: Int = 0,
    val namedRanges: List<NamedRange> = emptyList(),
    val media: Map<String, ByteArray> = emptyMap(),
    val source: XlsxSource? = null,
) {
    val activeSheet: Sheet get() = sheets.getOrElse(activeIndex.coerceIn(0, sheets.lastIndex)) { sheets.first() }

    fun display(sheetIndex: Int, row: Int, col: Int, evaluator: FormulaEvaluator = FormulaEvaluator(this)): String =
        formulaDisplay(evaluator.value(sheetIndex, row, col), cell(sheetIndex, row, col).style.numberFormat)

    fun cell(sheetIndex: Int, row: Int, col: Int): Cell = sheets.getOrNull(sheetIndex)?.cell(row, col) ?: Cell()

    fun updateCell(sheetIndex: Int, row: Int, col: Int, editorText: String): Workbook {
        val sheet = sheets.getOrNull(sheetIndex) ?: return this
        val existing = sheet.cell(row, col)
        val trimmed = editorText.trimStart()
        val cell = if (trimmed.startsWith("=")) existing.copy(input = "", formula = trimmed.drop(1).trimStart().ifBlank { null })
        else existing.copy(input = editorText, formula = null)
        val updated = sheets.toMutableList().also { it[sheetIndex] = sheet.withCell(row, col, cell) }
        return copy(sheets = updated)
    }

    fun newSheet(): Workbook {
        val names = sheets.map { it.name }.toSet()
        var index = sheets.size + 1
        var name = "Sheet $index"
        while (name in names) { index++; name = "Sheet $index" }
        return copy(sheets = sheets + Sheet(name), activeIndex = sheets.size)
    }

    fun deleteSheet(index: Int): Workbook {
        if (sheets.size <= 1) return this
        val updated = sheets.toMutableList().also { it.removeAt(index) }
        val names = namedRanges.mapNotNull { n -> val i = n.sheetIndex; if (i == null) n else if (i == index) null else n.copy(sheetIndex = if (i > index) i - 1 else i) }
        return copy(sheets = updated, activeIndex = activeIndex.coerceIn(0, updated.lastIndex), namedRanges = names)
    }

    fun renameSheet(index: Int, name: String): Workbook {
        val clean = TextFormats.safeFileName(name).take(31).ifBlank { "Sheet" }
        if (sheets.withIndex().any { it.index != index && it.value.name.equals(clean, true) }) return this
        val old = sheets[index].name
        val updated = sheets.mapIndexed { i, sheet ->
            val cells = sheet.cells.mapValues { (_, c) -> if (c.formula?.contains(old, true) == true) c.copy(formula = FormulaRefs.rename(c.formula, old, clean)) else c }
            sheet.copy(name = if (i == index) clean else sheet.name, cells = cells, objects = sheet.objects.map { o -> o.copy(refs = o.refs.map { it.map { f -> FormulaRefs.rename(f, old, clean) } }) },
                rules = sheet.rules.map { r -> r.copy(formulas = r.formulas.map { FormulaRefs.rename(it, old, clean) }) }, lists = sheet.lists.map { it.copy(source = FormulaRefs.rename(it.source, old, clean)) })
        }
        return copy(sheets = updated, namedRanges = namedRanges.map { it.copy(reference = FormulaRefs.rename(it.reference, old, clean)) })
    }
}

data class SheetSuggestion(val title: String, val insertText: String, val detail: String)

object FormulaSuggestions {
    /** Every function the engine evaluates, grouped for a function picker. */
    val categories: List<Pair<String, List<SheetSuggestion>>> get() = FunctionCatalog.categories
    private val catalog = FunctionCatalog.categories.flatMap { it.second }.distinctBy { it.title }.map { Triple(it.title, it.insertText, it.detail) }

    fun suggest(query: String, hasSelection: Boolean = false, selectionRange: String = "A1:A10"): List<SheetSuggestion> {
        val q = query.trim().trimStart('=').uppercase(Locale.ROOT)
        return catalog.filter { q.isEmpty() || it.first.contains(q) }
            .sortedBy { if (it.first.startsWith(q)) 0 else 1 }
            .take(12)
            .map { (name, example, detail) ->
                val text = if (hasSelection && name in setOf("SUM", "AVERAGE", "MIN", "MAX", "COUNTIF")) {
                    example.replace("A1:A10", selectionRange)
                } else example
                SheetSuggestion(name, text, detail)
            }
    }
}

// ---- Formula AST and parser ---------------------------------------------------------------
sealed interface EvalValue {
    /** [format] is a display hint (such as a date code) used only when the cell has no number format of its own. */
    data class Num(val value: Double, val format: String? = null) : EvalValue
    data class Str(val value: String) : EvalValue
    data class BoolValue(val value: Boolean) : EvalValue
    data class Err(val code: String) : EvalValue
    data object Empty : EvalValue
    /** Row-major values; [cols] keeps the shape that lookup functions need. */
    data class Range(val values: List<EvalValue>, val cols: Int = 1) : EvalValue {
        val rows: Int get() = if (cols <= 0) 0 else values.size / cols
        fun at(row: Int, col: Int): EvalValue = values.getOrElse(row * cols + col) { Empty }
    }
}

internal sealed interface Expr {
    data class Literal(val value: EvalValue) : Expr
    data class Ref(val row: Int, val col: Int, val sheetName: String? = null) : Expr
    data class RangeRef(val start: Ref, val end: Ref) : Expr
    data class Name(val name: String) : Expr
    data class Unary(val op: Char, val operand: Expr) : Expr
    data class Binary(val op: String, val left: Expr, val right: Expr) : Expr
    data class Call(val name: String, val args: List<Expr>) : Expr

    companion object { const val OPEN_END = Int.MAX_VALUE }
}

internal class FormulaParser(private val source: String) {
    private var pos = 0
    private var depth = 0

    fun parse(): Expr {
        if (source.length > 4096) error("Formula is too long")
        val expr = parseCompare()
        skipSpace()
        if (pos != source.length) error("Unexpected '${source[pos]}'")
        return expr
    }

    private fun parseConcat(): Expr {
        var left = parseAdd()
        while (true) {
            skipSpace()
            if (peek() == '&') { pos++; left = Expr.Binary("&", left, parseAdd()) } else return left
        }
    }

    private fun parseCompare(): Expr {
        var left = parseConcat()
        while (true) {
            skipSpace()
            val op = when {
                source.startsWith("<>", pos) -> "<>"
                source.startsWith("<=", pos) -> "<="
                source.startsWith(">=", pos) -> ">="
                peek() in listOf('=', '<', '>') -> peek().toString()
                else -> null
            } ?: return left
            pos += op.length
            left = Expr.Binary(op, left, parseConcat())
        }
    }

    private fun parseAdd(): Expr {
        var left = parseMul()
        while (true) {
            skipSpace()
            val ch = peek()
            if (ch == '+' || ch == '-') { pos++; left = Expr.Binary(ch.toString(), left, parseMul()) } else return left
        }
    }

    private fun parseMul(): Expr {
        var left = parsePower()
        while (true) {
            skipSpace()
            val ch = peek()
            if (ch == '*' || ch == '/') { pos++; left = Expr.Binary(ch.toString(), left, parsePower()) } else return left
        }
    }

    private fun parsePower(): Expr {
        var left = parseUnary()
        while (true) {
            skipSpace()
            if (peek() == '^') { pos++; left = Expr.Binary("^", left, parseUnary()) } else return left
        }
    }

    private fun parseUnary(): Expr {
        skipSpace()
        val ch = peek()
        if (ch == '-' || ch == '+') { pos++; return Expr.Unary(ch, parseUnary()) }
        var operand = parsePrimary()
        while (true) {
            skipSpace()
            if (peek() != '%') return operand
            pos++
            operand = Expr.Binary("/", operand, Expr.Literal(EvalValue.Num(100.0)))
        }
    }

    private fun parsePrimary(): Expr {
        skipSpace()
        if (pos >= source.length) error("Formula ends early")
        val ch = source[pos]
        when {
            ch == '(' -> {
                pos++; depth++; if (depth > 64) error("Formula is nested too deeply")
                val inner = parseCompare(); skipSpace()
                if (peek() != ')') error("Missing ')'")
                pos++; depth--; return inner
            }
            ch == '"' -> {
                pos++
                val sb = StringBuilder()
                while (pos < source.length) {
                    val c = source[pos++]
                    if (c == '"') {
                        if (peek() == '"') { sb.append('"'); pos++ } else return Expr.Literal(EvalValue.Str(sb.toString()))
                    } else sb.append(c)
                }
                error("Unclosed text")
            }
            ch == '\'' -> {
                val sheetName = parseQuotedSheetName()
                if (peek() != '!') error("Expected '!' after sheet name")
                pos++
                return parseQualifiedRefOrRange(sheetName)
            }
            ch == '#' -> {
                val start = pos; pos++
                while (pos < source.length && (source[pos].isLetterOrDigit() || source[pos] in "/!?")) pos++
                return Expr.Literal(EvalValue.Err(source.substring(start, pos).uppercase(Locale.ROOT)))
            }
            ch.isDigit() || (ch == '.' && pos + 1 < source.length && source[pos + 1].isDigit()) -> {
                val start = pos
                while (pos < source.length && (source[pos].isDigit() || source[pos] == '.')) pos++
                if (pos < source.length && (source[pos] == 'e' || source[pos] == 'E')) {
                    pos++
                    if (peek() == '+' || peek() == '-') pos++
                    while (pos < source.length && source[pos].isDigit()) pos++
                }
                val number = source.substring(start, pos).toDoubleOrNull() ?: error("Bad number")
                return Expr.Literal(EvalValue.Num(number))
            }
            ch.isLetter() || ch == '_' || ch == '$' -> {
                val start = pos
                while (pos < source.length && (source[pos].isLetterOrDigit() || source[pos] == '_' || source[pos] == '$' || source[pos] == '.')) pos++
                val word = source.substring(start, pos)
                if (peek() == '!') {
                    pos++
                    return parseQualifiedRefOrRange(word)
                }
                skipSpace()
                if (peek() == '(') {
                    pos++
                    val args = ArrayList<Expr>()
                    skipSpace()
                    if (peek() == ')') pos++ else {
                        while (true) {
                            skipSpace()
                            // An omitted argument, as in IF(A1,,"no"), is an empty value.
                            args += if (peek() == ',' || peek() == ')') Expr.Literal(EvalValue.Empty) else parseCompare()
                            skipSpace()
                            when (peek()) {
                                ',' -> pos++
                                ')' -> { pos++; break }
                                else -> error("Expected ',' or ')'")
                            }
                        }
                    }
                    if (args.size > 64) error("Too many arguments")
                    return Expr.Call(word.uppercase(Locale.ROOT).removePrefix("_XLFN.").removePrefix("_XLWS."), args)
                }
                if (word.equals("TRUE", true)) return Expr.Literal(EvalValue.BoolValue(true))
                if (word.equals("FALSE", true)) return Expr.Literal(EvalValue.BoolValue(false))
                val ref = parseRef(word) ?: return parseColumnRange(word, null) ?: Expr.Name(word)
                return maybeRange(ref)
            }
            else -> error("Unexpected '$ch'")
        }
    }

    private fun parseQuotedSheetName(): String {
        pos++ // opening '
        val sb = StringBuilder()
        while (pos < source.length) {
            val c = source[pos++]
            if (c == '\'') {
                if (peek() == '\'') { sb.append('\''); pos++ } else return sb.toString()
            } else sb.append(c)
        }
        error("Unclosed sheet name")
    }

    private fun parseQualifiedRefOrRange(sheetName: String): Expr {
        val refToken = readRefToken()
        val ref = parseRef(refToken, sheetName) ?: return parseColumnRange(refToken, sheetName) ?: error("Bad cell reference")
        return maybeRange(ref)
    }

    /** Whole columns such as A:C; the open end is trimmed to the used rows during evaluation. */
    private fun parseColumnRange(token: String, sheetName: String?): Expr? {
        val column = Regex("^\\$?([A-Za-z]{1,3})$")
        val first = column.matchEntire(token) ?: return null
        skipSpace()
        if (peek() != ':') return null
        pos++
        val second = column.matchEntire(readRefToken()) ?: error("Bad range")
        fun index(m: MatchResult) = com.kiteoffice.core.common.TextFormats.columnIndex(m.groupValues[1])
        return Expr.RangeRef(Expr.Ref(0, index(first), sheetName), Expr.Ref(Expr.OPEN_END, index(second), sheetName))
    }

    private fun maybeRange(first: Expr.Ref): Expr {
        skipSpace()
        if (peek() != ':') return first
        pos++
        skipSpace()
        val second: Expr.Ref = when {
            peek() == '\'' -> {
                val secondSheet = parseQuotedSheetName()
                if (peek() != '!') error("Expected '!' after sheet name")
                pos++
                parseRef(readRefToken(), secondSheet) ?: error("Bad range")
            }
            else -> {
                val start = pos
                while (pos < source.length && (source[pos].isLetterOrDigit() || source[pos] == '$' || source[pos] == '_' || source[pos] == '.')) pos++
                val token = source.substring(start, pos)
                if (peek() == '!') {
                    pos++
                    parseRef(readRefToken(), token) ?: error("Bad range")
                } else {
                    parseRef(token, first.sheetName) ?: error("Bad range")
                }
            }
        }
        return Expr.RangeRef(first, second)
    }

    private fun readRefToken(): String {
        skipSpace()
        val start = pos
        while (pos < source.length && (source[pos].isLetterOrDigit() || source[pos] == '$')) pos++
        return source.substring(start, pos)
    }

    private fun parseRef(token: String, sheetName: String? = null): Expr.Ref? {
        val m = Regex("^\\$?([A-Za-z]{1,3})\\$?(\\d{1,7})$").matchEntire(token) ?: return null
        val col = com.kiteoffice.core.common.TextFormats.columnIndex(m.groupValues[1])
        val row = m.groupValues[2].toIntOrNull()?.minus(1) ?: return null
        if (row < 0 || col < 0) return null
        return Expr.Ref(row, col, sheetName)
    }

    private fun peek(): Char = if (pos < source.length) source[pos] else '\u0000'
    private fun skipSpace() { while (pos < source.length && source[pos].isWhitespace()) pos++ }
}

/** Evaluates formulas with cycle detection and per-instance memoization. */
class FormulaEvaluator(val workbook: Workbook) {
    private val cache = HashMap<Triple<Int, Int, Int>, EvalValue>()
    private val visiting = HashSet<Triple<Int, Int, Int>>()
    private val visitingNames = HashSet<String>()
    private val usedRows = HashMap<Int, Int>()
    private var visitingCell: CellKey? = null
    private val functions = FormulaFunctions(this)

    fun value(sheetIndex: Int, row: Int, col: Int): EvalValue {
        if (sheetIndex !in workbook.sheets.indices) return EvalValue.Err("#REF!")
        if (row !in 0 until com.kiteoffice.core.document.Limits.MAX_SHEET_ROWS || col !in 0 until com.kiteoffice.core.document.Limits.MAX_SHEET_COLUMNS) return EvalValue.Err("#REF!")
        val key = Triple(sheetIndex, row, col)
        cache[key]?.let { return it }
        if (!visiting.add(key)) return EvalValue.Err("#CYCLE!")
        val cell = workbook.sheets[sheetIndex].cell(row, col)
        val outerCell = visitingCell
        visitingCell = CellKey(row, col)
        val result = try {
            val formulaText = cell.formula?.trim()?.removePrefix("=")
            val raw = if (!formulaText.isNullOrEmpty()) {
                eval(FormulaParser(formulaText).parse(), sheetIndex).let { if (it is EvalValue.Range) EvalValue.Err("#VALUE!") else it }
            } else literal(cell.input)
            // Keep a date looking like a date when another formula refers to this cell.
            if (raw is EvalValue.Num && NumberFormats.isDateFormat(cell.style.numberFormat)) raw.copy(format = cell.style.numberFormat) else raw
        } catch (e: StackOverflowError) {
            EvalValue.Err("#CYCLE!")
        } catch (e: Exception) {
            EvalValue.Err("#VALUE!")
        }
        visitingCell = outerCell
        visiting.remove(key)
        cache[key] = result
        return result
    }

    /** The value of a formula that is not in a cell, as if it stood in [at]. */
    fun evaluate(sheetIndex: Int, at: CellKey, formula: String): EvalValue {
        val outerCell = visitingCell
        visitingCell = at
        return try { eval(FormulaParser(formula.trim().removePrefix("=")).parse(), sheetIndex) } catch (e: StackOverflowError) { EvalValue.Err("#CYCLE!") } catch (e: Exception) { EvalValue.Err("#VALUE!") } finally { visitingCell = outerCell }
    }

    private fun resolveSheet(sheetName: String?, currentSheet: Int): Int? {
        if (sheetName == null) return currentSheet
        val idx = workbook.sheets.indexOfFirst { it.name.equals(sheetName, ignoreCase = true) }
        return if (idx >= 0) idx else null
    }

    private fun eval(expr: Expr, sheet: Int): EvalValue = when (expr) {
        is Expr.Literal -> expr.value
        is Expr.Ref -> {
            val targetSheet = resolveSheet(expr.sheetName, sheet) ?: return EvalValue.Err("#REF!")
            value(targetSheet, expr.row, expr.col)
        }
        is Expr.RangeRef -> {
            if (expr.end.sheetName != null && expr.start.sheetName != null && !expr.end.sheetName.equals(expr.start.sheetName, ignoreCase = true)) {
                EvalValue.Err("#REF!")
            } else {
                val targetSheet = resolveSheet(expr.start.sheetName ?: expr.end.sheetName, sheet) ?: return EvalValue.Err("#REF!")
                val r1 = minOf(expr.start.row, expr.end.row)
                val r2 = maxOf(expr.start.row, expr.end.row).let { if (it == Expr.OPEN_END) usedRows.getOrPut(targetSheet) { workbook.sheets[targetSheet].usedRows }.coerceAtLeast(1) - 1 else it }
                val c1 = minOf(expr.start.col, expr.end.col); val c2 = maxOf(expr.start.col, expr.end.col)
                if ((r2 - r1 + 1).toLong() * (c2 - c1 + 1) > 200_000) EvalValue.Err("#REF!")
                else {
                    val list = ArrayList<EvalValue>()
                    for (r in r1..r2) for (c in c1..c2) list += value(targetSheet, r, c)
                    EvalValue.Range(list, c2 - c1 + 1)
                }
            }
        }
        is Expr.Name -> {
            val named = workbook.namedRanges.firstOrNull { it.sheetIndex == sheet && it.name.equals(expr.name, true) }
                ?: workbook.namedRanges.firstOrNull { it.sheetIndex == null && it.name.equals(expr.name, true) }
                ?: workbook.namedRanges.firstOrNull { it.name.equals(expr.name, true) }
            if (named == null) EvalValue.Err("#NAME?")
            else {
                val nameKey = "${named.sheetIndex ?: "*"}:${named.name.uppercase(Locale.ROOT)}"
                if (!visitingNames.add(nameKey)) EvalValue.Err("#CYCLE!")
                else try {
                    val refText = named.reference.trim().removePrefix("=")
                    eval(FormulaParser(refText).parse(), named.sheetIndex ?: sheet)
                } catch (_: Exception) {
                    EvalValue.Err("#NAME?")
                } finally {
                    visitingNames.remove(nameKey)
                }
            }
        }
        is Expr.Unary -> spread(eval(expr.operand, sheet)) { v ->
            if (v is EvalValue.Err) v
            else asNumber(v)?.let { EvalValue.Num(if (expr.op == '-') -it else it) } ?: EvalValue.Err("#VALUE!")
        }
        is Expr.Binary -> binary(expr, sheet)
        is Expr.Call -> call(expr, sheet)
    }

    private inline fun spread(value: EvalValue, transform: (EvalValue) -> EvalValue): EvalValue =
        if (value is EvalValue.Range) EvalValue.Range(value.values.map(transform), value.cols) else transform(value)

    /** Operators work element by element when a side is a range, so SUMPRODUCT((A1:A9="x")*B1:B9) works. */
    private fun binary(expr: Expr.Binary, sheet: Int): EvalValue {
        val left = eval(expr.left, sheet)
        val right = eval(expr.right, sheet)
        if (left is EvalValue.Range && right is EvalValue.Range) {
            if (left.values.size == 1) return spread(right) { operate(expr.op, left.values[0], it) }
            if (right.values.size == 1) return spread(left) { operate(expr.op, it, right.values[0]) }
            if (left.rows != right.rows || left.cols != right.cols) return EvalValue.Err("#VALUE!")
            return EvalValue.Range(left.values.indices.map { operate(expr.op, left.values[it], right.values[it]) }, left.cols)
        }
        if (left is EvalValue.Range) return spread(left) { operate(expr.op, it, right) }
        return spread(right) { operate(expr.op, left, it) }
    }

    private fun operate(op: String, left: EvalValue, right: EvalValue): EvalValue {
        if (left is EvalValue.Err) return left
        if (right is EvalValue.Err) return right
        if (op == "&") return EvalValue.Str(plain(left) + plain(right))
        if (op in setOf("=", "<>", "<", ">", "<=", ">=")) return compare(op, left, right)
        val a = asNumber(left) ?: return EvalValue.Err("#VALUE!")
        val b = asNumber(right) ?: return EvalValue.Err("#VALUE!")
        // Date plus or minus days is a date; date minus date is a number of days.
        val lf = dateHint(left); val rf = dateHint(right)
        val format = when { lf != null && rf == null && (op == "+" || op == "-") -> lf; lf == null && rf != null && op == "+" -> rf; else -> null }
        return when (op) {
            "+" -> EvalValue.Num(a + b, format)
            "-" -> EvalValue.Num(a - b, format)
            "*" -> EvalValue.Num(a * b)
            "/" -> if (b == 0.0) EvalValue.Err("#DIV/0!") else EvalValue.Num(a / b)
            "^" -> {
                val result = Math.pow(a, b)
                if (result.isFinite()) EvalValue.Num(result) else EvalValue.Err("#NUM!")
            }
            else -> EvalValue.Err("#VALUE!")
        }
    }

    private fun dateHint(v: EvalValue): String? = when (v) {
        is EvalValue.Num -> v.format
        is EvalValue.Str -> if (parseNumber(v.value) == null && DateSerial.parse(v.value) != null) DateSerial.DATE_FORMAT else null
        else -> null
    }

    /** Spreadsheet ordering: numbers, then text (ignoring case), then logical values. */
    internal fun order(left: EvalValue, right: EvalValue): Int {
        if (left is EvalValue.Empty && right is EvalValue.Empty) return 0
        if (left is EvalValue.Empty) return order(blankLike(right), right)
        if (right is EvalValue.Empty) return order(left, blankLike(left))
        if (left is EvalValue.Str && right is EvalValue.Str) return left.value.compareTo(right.value, ignoreCase = true)
        if (left is EvalValue.BoolValue && right is EvalValue.BoolValue) return left.value.compareTo(right.value)
        if (left is EvalValue.BoolValue || right is EvalValue.BoolValue) return if (left is EvalValue.BoolValue) 1 else -1
        val a = asNumber(left); val b = asNumber(right)
        if (a != null && b != null) return a.compareTo(b)
        return if (left is EvalValue.Str) 1 else -1
    }

    private fun blankLike(other: EvalValue): EvalValue = when (other) {
        is EvalValue.Str -> EvalValue.Str("")
        is EvalValue.BoolValue -> EvalValue.BoolValue(false)
        else -> EvalValue.Num(0.0)
    }

    private fun compare(op: String, left: EvalValue, right: EvalValue): EvalValue {
        val cmp = order(left, right)
        return EvalValue.BoolValue(when (op) {
            "=" -> cmp == 0; "<>" -> cmp != 0; "<" -> cmp < 0; ">" -> cmp > 0; "<=" -> cmp <= 0; ">=" -> cmp >= 0
            else -> false
        })
    }

    private fun call(expr: Expr.Call, sheet: Int): EvalValue {
        val args = expr.args
        fun arg(i: Int): EvalValue = eval(args[i], sheet)
        fun single(i: Int): EvalValue = scalar(arg(i))
        val badArgs = EvalValue.Err("#VALUE!")
        return when (expr.name) {
            "IF" -> {
                if (args.size !in 2..3) return badArgs
                val otherwise = { if (args.size == 3) arg(2) else EvalValue.BoolValue(false) }
                val test = arg(0)
                if (test is EvalValue.Range && test.values.size > 1) {
                    val yes = arg(1); val no = otherwise()
                    fun pick(v: EvalValue, i: Int) = if (v is EvalValue.Range) v.values.getOrElse(i) { EvalValue.Err("#N/A") } else v
                    return EvalValue.Range(test.values.mapIndexed { i, c -> if (c is EvalValue.Err) c else if (truthy(c)) pick(yes, i) else pick(no, i) }, test.cols)
                }
                val cond = scalar(test)
                if (cond is EvalValue.Err) cond else if (truthy(cond)) arg(1) else otherwise()
            }
            "IFERROR" -> { if (args.size != 2) return badArgs; val v = arg(0); if (v is EvalValue.Err) arg(1) else v }
            "IFNA" -> { if (args.size != 2) return badArgs; val v = arg(0); if (v is EvalValue.Err && v.code == "#N/A") arg(1) else v }
            "IFS" -> {
                if (args.isEmpty() || args.size % 2 != 0) return badArgs
                for (i in args.indices step 2) { val c = single(i); if (c is EvalValue.Err) return c; if (truthy(c)) return arg(i + 1) }
                EvalValue.Err("#N/A")
            }
            "SWITCH" -> {
                if (args.size < 3) return badArgs
                val key = single(0); if (key is EvalValue.Err) return key
                var i = 1
                while (i + 1 < args.size) { val c = single(i); if (c is EvalValue.Err) return c; if (order(key, c) == 0) return arg(i + 1); i += 2 }
                if (i < args.size) arg(i) else EvalValue.Err("#N/A")
            }
            "CHOOSE" -> {
                if (args.size < 2) return badArgs
                val v = single(0); if (v is EvalValue.Err) return v
                val i = asNumber(v)?.toInt() ?: return badArgs
                if (i in 1 until args.size) arg(i) else badArgs
            }
            "NA" -> EvalValue.Err("#N/A")
            "ISERROR", "ISERR", "ISNA", "ISBLANK", "ISNUMBER", "ISTEXT", "ISNONTEXT", "ISLOGICAL" -> {
                if (args.size != 1) return badArgs
                spread(arg(0)) { v ->
                    EvalValue.BoolValue(when (expr.name) {
                        "ISERROR" -> v is EvalValue.Err
                        "ISERR" -> v is EvalValue.Err && v.code != "#N/A"
                        "ISNA" -> v is EvalValue.Err && v.code == "#N/A"
                        "ISBLANK" -> v is EvalValue.Empty
                        "ISNUMBER" -> v is EvalValue.Num
                        "ISTEXT" -> v is EvalValue.Str
                        "ISNONTEXT" -> v !is EvalValue.Str
                        else -> v is EvalValue.BoolValue
                    })
                }
            }
            "ISEVEN", "ISODD" -> {
                if (args.size != 1) return badArgs
                val v = single(0); if (v is EvalValue.Err) return v
                val n = asNumber(v) ?: return badArgs
                EvalValue.BoolValue((Math.abs(n).toLong() % 2 == 0L) == (expr.name == "ISEVEN"))
            }
            "ROW", "COLUMN" -> {
                val at = when (val a = args.firstOrNull()) {
                    null -> visitingCell ?: return badArgs
                    is Expr.Ref -> CellKey(a.row, a.col)
                    is Expr.RangeRef -> CellKey(minOf(a.start.row, a.end.row), minOf(a.start.col, a.end.col))
                    else -> return badArgs
                }
                EvalValue.Num((if (expr.name == "ROW") at.row else at.col) + 1.0)
            }
            "INDIRECT" -> {
                if (args.isEmpty()) return badArgs
                val v = single(0); if (v is EvalValue.Err) return v
                val target = try { FormulaParser(plain(v)).parse() } catch (_: Exception) { return EvalValue.Err("#REF!") }
                if (target is Expr.Ref || target is Expr.RangeRef || target is Expr.Name) eval(target, sheet) else EvalValue.Err("#REF!")
            }
            else -> functions.call(expr.name, args.map { eval(it, sheet) })
        }
    }

    internal fun matchesCriterion(value: EvalValue, criterion: EvalValue): Boolean {
        if (value is EvalValue.Err) return criterion is EvalValue.Str && criterion.value.removePrefix("=").equals(value.code, true)
        if (criterion !is EvalValue.Str) return if (criterion is EvalValue.Empty) value is EvalValue.Num && value.value == 0.0 else value !is EvalValue.Empty && order(value, criterion) == 0
        val m = CRITERION.matchEntire(criterion.value)
        val op = m?.groupValues?.get(1) ?: "="
        val operand = m?.groupValues?.get(2) ?: criterion.value
        if (operand.isEmpty()) return when (op) { "=" -> value is EvalValue.Empty || value is EvalValue.Str && value.value.isEmpty(); "<>" -> value !is EvalValue.Empty; else -> false }
        val number = parseNumber(operand) ?: DateSerial.parse(operand)
        if (number != null) {
            val actual = when (value) { is EvalValue.Num -> value.value; is EvalValue.Str -> asNumber(value); else -> null } ?: return op == "<>"
            return (compare(op, EvalValue.Num(actual), EvalValue.Num(number)) as EvalValue.BoolValue).value
        }
        if (op == "=" || op == "<>") {
            val text = plain(value)
            return FormulaFunctions.wildcard(operand, whole = true).matches(text) == (op == "=")
        }
        return value is EvalValue.Str && (compare(op, value, EvalValue.Str(operand)) as EvalValue.BoolValue).value
    }

    /** Text used by formulas themselves: display-only formats never leak into results. */
    internal fun plain(v: EvalValue): String = if (v is EvalValue.Num) TextFormats.compactNumber(v.value) else display(v)
    internal fun scalar(v: EvalValue): EvalValue = if (v is EvalValue.Range) v.values.firstOrNull() ?: EvalValue.Empty else v
    internal fun truthy(v: EvalValue): Boolean = when (v) {
        is EvalValue.BoolValue -> v.value
        is EvalValue.Num -> v.value != 0.0
        is EvalValue.Str -> v.value.equals("TRUE", true)
        else -> false
    }
    internal fun asNumber(v: EvalValue): Double? = when (v) {
        is EvalValue.Num -> v.value
        is EvalValue.BoolValue -> if (v.value) 1.0 else 0.0
        is EvalValue.Empty -> 0.0
        is EvalValue.Str -> parseNumber(v.value) ?: DateSerial.parse(v.value)
        else -> null
    }
    /** Numeric-only coercion used inside aggregate ranges. */
    internal fun asNumberExact(v: EvalValue): Double? = when (v) {
        is EvalValue.Num -> v.value
        else -> null
    }

    companion object {
        internal fun literal(input: String): EvalValue {
            val text = input.trim()
            if (text.isEmpty()) return EvalValue.Empty
            if (text.startsWith("'")) return EvalValue.Str(input.removePrefix("'"))
            if (text.equals("TRUE", true)) return EvalValue.BoolValue(true)
            if (text.equals("FALSE", true)) return EvalValue.BoolValue(false)
            if (text.startsWith("#") && text.uppercase(Locale.ROOT) in ERRORS) return EvalValue.Err(text.uppercase(Locale.ROOT))
            if (text.endsWith("%")) parseNumber(text.dropLast(1))?.let { return EvalValue.Num(it / 100.0) }
            parseNumber(text)?.let { return EvalValue.Num(it) }
            return EvalValue.Str(input)
        }

        val ERRORS = setOf("#DIV/0!", "#VALUE!", "#REF!", "#NAME?", "#NUM!", "#N/A", "#CYCLE!")
        fun display(v: EvalValue, numberFormat: String? = null): String = when (v) {
            is EvalValue.Num -> NumberFormats.format(v.value, numberFormat?.takeIf { it.isNotBlank() && !it.equals("General", true) } ?: v.format)
            is EvalValue.Str -> v.value
            is EvalValue.BoolValue -> if (v.value) "TRUE" else "FALSE"
            is EvalValue.Err -> v.code
            EvalValue.Empty -> ""
            is EvalValue.Range -> v.values.firstOrNull()?.let { display(it, numberFormat) } ?: ""
        }

        private val CRITERION = Regex("^(>=|<=|<>|>|<|=)(.*)$", RegexOption.DOT_MATCHES_ALL)
        // Kotlin's own parser also accepts "5d", "3f" and hex, none of which a person means as a number.
        private val PLAIN_NUMBER = Regex("^[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?$")
        private val GROUPED_NUMBER = Regex("^[+-]?\\d{1,3}(,\\d{2,3})*,\\d{3}(\\.\\d*)?$")

        internal fun parseNumber(input: String): Double? {
            val text = input.trim()
            val plain = if (PLAIN_NUMBER.matches(text)) text else if (GROUPED_NUMBER.matches(text)) text.replace(",", "") else return null
            return plain.toDoubleOrNull()?.takeIf { it.isFinite() }
        }
    }
}

private fun formulaDisplay(value: EvalValue, format: String?): String = FormulaEvaluator.display(value, format)
