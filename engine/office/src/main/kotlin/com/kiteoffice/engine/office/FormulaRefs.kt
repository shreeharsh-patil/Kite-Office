package com.kiteoffice.engine.office

import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.document.Limits
import java.util.Locale

/** Text-level formula rewriting that leaves string literals and sheet names untouched. */
object FormulaRefs {
    private val CELL = Regex("^(\\$?)([A-Za-z]{1,3})(\\$?)(\\d{1,7})$")
    private val COLUMN = Regex("^(\\$?)([A-Za-z]{1,3})$")

    /** Moves relative references the way copy and fill do; `$` parts stay fixed. */
    fun shift(formula: String, rowDelta: Int, colDelta: Int): String {
        if (rowDelta == 0 && colDelta == 0) return formula
        return rewrite(formula) { token, before, after ->
            if (after == '(' || after == '!') return@rewrite token
            CELL.matchEntire(token)?.let { m ->
                val (colLock, colName, rowLock, rowText) = m.destructured
                val col = TextFormats.columnIndex(colName) + if (colLock.isEmpty()) colDelta else 0
                val row = rowText.toInt() - 1 + if (rowLock.isEmpty()) rowDelta else 0
                return@rewrite if (col !in 0 until Limits.MAX_SHEET_COLUMNS || row !in 0 until Limits.MAX_SHEET_ROWS) "#REF!"
                else "$colLock${TextFormats.columnName(col)}$rowLock${row + 1}"
            }
            if (before == ':' || after == ':') COLUMN.matchEntire(token)?.let { m ->
                val (lock, name) = m.destructured
                val col = TextFormats.columnIndex(name) + if (lock.isEmpty()) colDelta else 0
                return@rewrite if (col !in 0 until Limits.MAX_SHEET_COLUMNS) "#REF!" else lock + TextFormats.columnName(col)
            }
            token
        }
    }

    /** Follows a row or column being put in or taken out of [sheet]. [own] is true when the formula sits on that sheet. */
    fun adjust(formula: String, own: Boolean, sheet: String, edit: GridEdit): String = REFERENCE.replace(formula) { m ->
        val g = m.groupValues
        if (m.value.startsWith("\"")) return@replace m.value
        val qualifier = g[1].dropLast(1).trim('\'').replace("''", "'")
        if (if (qualifier.isEmpty()) !own else !qualifier.equals(sheet, true)) return@replace m.value
        fun part(text: String): Triple<String, Int, String> { // before, index, after
            val p = PART.matchEntire(text)!!.groupValues
            return if (edit.rows) Triple(p[1] + p[2] + p[3], if (p[4].isEmpty()) -1 else p[4].toInt() - 1, "") else Triple(p[1], if (p[2].isEmpty()) -1 else TextFormats.columnIndex(p[2]), p[3] + p[4])
        }
        val (a1, a, a2) = part(g[2]); val (b1, b, b2) = part(g[3].ifEmpty { g[2] })
        if (a < 0 || b < 0) return@replace m.value
        val span = edit.span(minOf(a, b), maxOf(a, b)) ?: return@replace g[1] + "#REF!"
        fun name(i: Int) = if (edit.rows) "${i + 1}" else TextFormats.columnName(i)
        val first = if (a <= b) span.first else span.last; val last = if (a <= b) span.last else span.first
        g[1] + a1 + name(first) + a2 + if (g[3].isEmpty()) "" else ":" + b1 + name(last) + b2
    }

    /** Points a formula at a sheet's new name. */
    fun rename(formula: String, old: String, new: String): String = QUALIFIER.replace(formula) { m ->
        if (m.value.startsWith("\"") || !m.value.dropLast(1).trim('\'').replace("''", "'").equals(old, true)) m.value
        else if (PLAIN_NAME.matches(new) && CELL.matchEntire(new) == null) "$new!" else "'${new.replace("'", "''")}'!"
    }

    private const val NAME = "(?:'(?:[^']|'')+'|[\\p{L}_][\\p{L}\\p{N}_.]*)!"
    private const val STRING = "\"(?:[^\"]|\"\")*\""
    private const val BEFORE = "(?<![\\p{L}\\p{N}_.$!\\]'])"
    private val REFERENCE = Regex(STRING + "|" + BEFORE + "(" + NAME + ")?(\\$?[A-Za-z]{1,3}\\$?\\d{1,7}|\\$?[A-Za-z]{1,3}(?=:\\$?[A-Za-z]{1,3}(?![\\p{L}\\p{N}_.(!$]))|\\$?\\d{1,7}(?=:\\$?\\d))(?::(\\$?[A-Za-z]{0,3}\\$?\\d{0,7})(?![\\p{L}\\p{N}_.(!]))?(?![\\p{L}\\p{N}_.(!])")
    private val PART = Regex("(\\$?)([A-Za-z]*)(\\$?)(\\d*)")
    private val QUALIFIER = Regex("$STRING|$BEFORE$NAME")
    private val PLAIN_NAME = Regex("[\\p{L}_][\\p{L}\\p{N}_.]*")

    internal fun addExcelPrefixes(formula: String): String = rewrite(formula) { token, _, after ->
        if (after == '(' && token.uppercase(Locale.ROOT) in FormulaFunctions.NEEDS_XLFN_PREFIX) "_xlfn.$token" else token
    }

    internal fun removeExcelPrefixes(formula: String): String = rewrite(formula) { token, _, after ->
        if (after == '(') token.removePrefix("_xlfn.").removePrefix("_xlws.") else token
    }

    private inline fun rewrite(formula: String, replace: (token: String, before: Char, after: Char) -> String): String {
        val out = StringBuilder(formula.length + 16)
        var i = 0
        while (i < formula.length) {
            val ch = formula[i]
            if (ch == '"' || ch == '\'') {
                val end = formula.indexOf(ch, i + 1).let { if (it < 0) formula.lastIndex else it }
                out.append(formula, i, end + 1); i = end + 1
            } else if (ch.isTokenChar()) {
                val start = i
                while (i < formula.length && formula[i].isTokenChar()) i++
                out.append(replace(formula.substring(start, i), formula.getOrElse(start - 1) { ' ' }, formula.getOrElse(i) { ' ' }))
            } else { out.append(ch); i++ }
        }
        return out.toString()
    }

    private fun Char.isTokenChar() = isLetterOrDigit() || this == '_' || this == '$' || this == '.'
}
