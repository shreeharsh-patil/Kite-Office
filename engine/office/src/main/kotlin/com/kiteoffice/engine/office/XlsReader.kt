package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.Limits

/**
 * Excel 97-2003 (BIFF8). Values, shared strings, the last results of formulas, merged cells, number and date
 * formats and simple cell looks. Formulas themselves, charts, pictures and colours are not read.
 */
internal class XlsReader(private val file: CompoundFile, private val title: String) {
    private class Record(val type: Int, val at: Int, val length: Int)
    private class BoundSheet(val name: String, val position: Int)
    private class Font(val bold: Boolean, val italic: Boolean, val underline: Boolean, val strike: Boolean)

    private lateinit var data: ByteArray
    private var strings: List<String> = emptyList()
    private val fonts = ArrayList<Font>()
    private val formats = HashMap<Int, String>()
    private val rawStyles = ArrayList<ByteArray>()
    private var styles: List<CellStyle> = emptyList()
    private var date1904 = false
    private var cellCount = 0
    private var charCount = 0L
    private var truncated = false

    fun read(): Read<Workbook> = guarded {
        data = file.stream("Workbook") ?: run {
            if (file.has("Book")) throw DocumentException("This spreadsheet was made by Excel 95 or older, which Kite cannot read.")
            throw damaged()
        }
        val boundSheets = globals()
        styles = rawStyles.map(::style)
        val sheets = ArrayList<Sheet>()
        val names = HashSet<String>()
        for (bound in boundSheets.take(255)) {
            var name = xmlSafe(bound.name).filterNot { it in "[]:*?/\\" }.take(31).ifBlank { "Sheet ${sheets.size + 1}" }
            var n = 2
            while (!names.add(name.lowercase())) name = "${name.take(27)} ${n++}"
            sheets += sheet(name, bound.position)
        }
        if (sheets.isEmpty()) sheets += Sheet("Sheet 1")
        Read(Workbook(title, sheets), truncated)
    }

    private fun record(at: Int): Record? {
        if (at < 0 || at + 4 > data.size) return null
        val length = u16(data, at + 2)
        if (at + 4 + length > data.size) throw damaged()
        return Record(u16(data, at), at + 4, length)
    }

    private fun globals(): List<BoundSheet> {
        var r = record(0) ?: throw damaged()
        if (r.type != BOF || r.length < 4) throw damaged()
        if (u16(data, r.at) != 0x0600) throw DocumentException("This spreadsheet was made by Excel 95 or older, which Kite cannot read.")
        val sheets = ArrayList<BoundSheet>()
        while (true) {
            r = record(r.at + r.length) ?: break
            when (r.type) {
                EOF -> break
                FILEPASS -> throw LegacyOffice.protectedFile()
                DATEMODE -> date1904 = u16(data, r.at) == 1
                BOUNDSHEET -> if (r.length >= 8 && u8(data, r.at + 5) == 0 && sheets.size < 256) {
                    val count = u8(data, r.at + 6)
                    val wide = u8(data, r.at + 7) and 1 == 1
                    if (8 + count * (if (wide) 2 else 1) > r.length) throw damaged()
                    sheets += BoundSheet(chars(r.at + 8, count, wide), u32(data, r.at))
                }
                FONT -> if (r.length >= 14 && fonts.size < 4096) {
                    val bits = u16(data, r.at + 2)
                    fonts += Font(u16(data, r.at + 6) >= 600, bits and 2 != 0, u8(data, r.at + 10) != 0, bits and 8 != 0)
                }
                FORMAT -> if (r.length >= 5 && formats.size < 4096) formats[u16(data, r.at)] = string(r.at + 2, r.at + r.length)
                XF -> if (r.length >= 20 && rawStyles.size < 8192) rawStyles += data.copyOfRange(r.at, r.at + 20)
                SST -> {
                    val parts = arrayListOf(r)
                    while (true) {
                        val after = record(parts.last().at + parts.last().length)
                        if (after?.type != CONTINUE) break
                        parts += after
                    }
                    strings = sharedStrings(parts)
                    r = parts.last()
                }
            }
        }
        return sheets
    }

    /** Characters stored one byte each (the first 256 of Unicode) or two. */
    private fun chars(at: Int, count: Int, wide: Boolean): String =
        String(data, at, count * (if (wide) 2 else 1), if (wide) Charsets.UTF_16LE else Charsets.ISO_8859_1)

    /** A string with a two byte length, as in labels, formats and formula results. */
    private fun string(at: Int, end: Int): String {
        if (at + 3 > end) return ""
        val count = u16(data, at)
        val flags = u8(data, at + 2)
        val wide = flags and 1 == 1
        var from = at + 3
        if (flags and 8 != 0) from += 2
        if (flags and 4 != 0) from += 4
        val fits = ((end - from) / if (wide) 2 else 1).coerceAtLeast(0)
        return if (fits == 0) "" else chars(from, minOf(count, fits), wide)
    }

    /** The shared string table, which runs on into CONTINUE records, even in the middle of a string. */
    private fun sharedStrings(parts: List<Record>): List<String> {
        var part = 0
        var at = parts[0].at
        var end = at + parts[0].length
        fun more(): Boolean {
            while (at >= end) {
                if (part + 1 >= parts.size) return false
                part++
                at = parts[part].at
                end = at + parts[part].length
            }
            return true
        }
        fun byte(): Int { if (!more()) throw damaged(); return u8(data, at++) }
        fun short(): Int = byte() or (byte() shl 8)
        fun int(): Int = short() or (short() shl 16)
        fun skip(n: Long) {
            var left = n
            while (left > 0) {
                if (!more()) return
                val step = minOf(left, (end - at).toLong()).toInt()
                at += step
                left -= step
            }
        }

        int()
        val unique = int()
        val out = ArrayList<String>()
        var total = 0L
        while (out.size < unique && more()) {
            if (out.size >= MAX_STRINGS || total > MAX_TEXT) { truncated = true; break }
            val count = short()
            val flags = byte()
            var wide = flags and 1 == 1
            val runs = if (flags and 8 != 0) short() else 0
            val extra = if (flags and 4 != 0) int().toLong() and 0xFFFFFFFFL else 0L
            val text = StringBuilder(count)
            while (text.length < count) {
                if (at >= end) {
                    if (!more()) throw damaged()
                    // Where the characters carry on, a new byte says how wide they now are.
                    wide = byte() and 1 == 1
                    continue
                }
                val step = minOf(count - text.length, (end - at) / if (wide) 2 else 1)
                if (step <= 0) throw damaged()
                text.append(chars(at, step, wide))
                at += step * if (wide) 2 else 1
            }
            skip(runs * 4L + extra)
            total += text.length
            out += xmlSafe(text.toString())
        }
        return out
    }

    private fun style(xf: ByteArray): CellStyle {
        var index = u16(xf, 0)
        // Font number 4 is never written, so those after it sit one place earlier.
        if (index > 4) index--
        val font = fonts.getOrNull(index)
        val id = u16(xf, 2)
        val format = formats[id] ?: BUILTIN[id]
        val align = u8(xf, 6)
        val lines = u16(xf, 10)
        return CellStyle(
            bold = font?.bold == true, italic = font?.italic == true, underline = font?.underline == true, strike = font?.strike == true,
            align = when (align and 7) { 1 -> CellAlign.LEFT; 2, 6 -> CellAlign.CENTER; 3 -> CellAlign.RIGHT; else -> CellAlign.AUTO },
            wrap = align and 8 != 0,
            vertical = when ((align shr 4) and 7) { 0 -> CellVertical.TOP; 1 -> CellVertical.MIDDLE; else -> CellVertical.BOTTOM },
            numberFormat = format?.takeIf { it.isNotBlank() && !it.equals("General", true) }?.let(::xmlSafe),
            borders = (if (lines and 0x000F != 0) 1 else 0) or (if (lines and 0x00F0 != 0) 4 else 0) or
                (if (lines and 0x0F00 != 0) 2 else 0) or (if (lines and 0xF000 != 0) 8 else 0),
        )
    }

    private fun isDate(format: String): Boolean {
        val bare = format.replace(Regex("\"[^\"]*\"|\\\\.|\\[[^]]*]"), "").lowercase()
        return bare.any { it in "ymd" }
    }

    private fun sheet(name: String, position: Int): Sheet {
        val cells = LinkedHashMap<CellKey, Cell>()
        val widths = LinkedHashMap<Int, Float>()
        val heights = LinkedHashMap<Int, Float>()
        val hiddenRows = HashSet<Int>()
        val hiddenCols = HashSet<Int>()
        val merges = ArrayList<CellRange>()
        var frozen = false
        var frozenRows = 0
        var frozenCols = 0
        var waiting: Pair<CellKey, CellStyle>? = null
        var r = record(position) ?: throw damaged()
        if (r.type != BOF) throw damaged()
        // Charts placed on a sheet have records of their own, between a second BOF and its EOF.
        var depth = 0

        fun put(row: Int, col: Int, input: String, style: CellStyle) {
            if (input.isEmpty() && style == CellStyle()) return
            if (row >= Limits.MAX_SHEET_ROWS || col >= Limits.MAX_SHEET_COLUMNS || cellCount >= MAX_CELLS || charCount > MAX_TEXT) {
                truncated = true
                return
            }
            cellCount++
            charCount += input.length
            cells[CellKey(row, col)] = Cell(input, null, style)
        }
        fun styleOf(index: Int) = styles.getOrElse(index) { CellStyle() }
        fun number(row: Int, col: Int, xf: Int, value: Double) {
            var style = styleOf(xf)
            var v = value
            val format = style.numberFormat
            if (date1904 && format != null && isDate(format)) v += 1462
            if (!v.isFinite()) return
            val text = if (v == Math.rint(v) && Math.abs(v) < 1e15) v.toLong().toString() else v.toString()
            put(row, col, text, style)
        }
        fun words(row: Int, col: Int, style: CellStyle, text: String) {
            val value = FormulaEvaluator.literal(text)
            // Text that looks like a number or a formula keeps the apostrophe that says it is text.
            val kept = text.startsWith("'") || text.trimStart().startsWith("=") || (value !is EvalValue.Str && value !is EvalValue.Empty)
            put(row, col, if (kept) "'$text" else text, style)
        }
        fun rk(bits: Int): Double {
            var v = if (bits and 2 != 0) (bits shr 2).toDouble() else java.lang.Double.longBitsToDouble((bits and 3.inv()).toLong() shl 32)
            if (bits and 1 != 0) v /= 100
            return v
        }

        while (true) {
            r = record(r.at + r.length) ?: break
            val at = r.at
            if (r.type == BOF) { depth++; continue }
            if (r.type == EOF) { if (depth == 0) break; depth--; continue }
            if (depth > 0) continue
            when (r.type) {
                FILEPASS -> throw LegacyOffice.protectedFile()
                LABELSST -> words(u16(data, at), u16(data, at + 2), styleOf(u16(data, at + 4)), strings.getOrElse(u32(data, at + 6)) { "" })
                LABEL, RSTRING -> words(u16(data, at), u16(data, at + 2), styleOf(u16(data, at + 4)), xmlSafe(string(at + 6, at + r.length)))
                NUMBER -> number(u16(data, at), u16(data, at + 2), u16(data, at + 4), java.lang.Double.longBitsToDouble(u64(data, at + 6)))
                RK -> number(u16(data, at), u16(data, at + 2), u16(data, at + 4), rk(u32(data, at + 6)))
                MULRK -> {
                    val row = u16(data, at)
                    val first = u16(data, at + 2)
                    for (i in 0 until (r.length - 6) / 6) number(row, first + i, u16(data, at + 4 + i * 6), rk(u32(data, at + 6 + i * 6)))
                }
                BOOLERR -> put(u16(data, at), u16(data, at + 2), if (u8(data, at + 7) == 0) bool(u8(data, at + 6)) else error(u8(data, at + 6)), styleOf(u16(data, at + 4)))
                BLANK -> put(u16(data, at), u16(data, at + 2), "", styleOf(u16(data, at + 4)))
                MULBLANK -> {
                    val row = u16(data, at)
                    val first = u16(data, at + 2)
                    for (i in 0 until (r.length - 6) / 2) put(row, first + i, "", styleOf(u16(data, at + 4 + i * 2)))
                }
                FORMULA -> {
                    val row = u16(data, at)
                    val col = u16(data, at + 2)
                    val xf = u16(data, at + 4)
                    if (u16(data, at + 12) != 0xFFFF) number(row, col, xf, java.lang.Double.longBitsToDouble(u64(data, at + 6)))
                    else when (u8(data, at + 6)) {
                        0 -> waiting = CellKey(row, col) to styleOf(xf)
                        1 -> put(row, col, bool(u8(data, at + 8)), styleOf(xf))
                        2 -> put(row, col, error(u8(data, at + 8)), styleOf(xf))
                        else -> put(row, col, "", styleOf(xf))
                    }
                }
                STRING -> waiting?.let { (key, style) -> words(key.row, key.col, style, xmlSafe(string(at, at + r.length))); waiting = null }
                MERGEDCELLS -> for (i in 0 until minOf(u16(data, at), (r.length - 2) / 8)) {
                    val p = at + 2 + i * 8
                    val range = CellRange(u16(data, p), u16(data, p + 4), u16(data, p + 2), u16(data, p + 6))
                    if (range.top <= range.bottom && range.left <= range.right && range.bottom < Limits.MAX_SHEET_ROWS && range.right < Limits.MAX_SHEET_COLUMNS && merges.size < 5000) merges += range
                }
                COLINFO -> {
                    val hidden = u16(data, at + 8) and 1 != 0
                    val width = (u16(data, at + 4) / 256f * 7f + 6f).coerceIn(24f, 480f)
                    val first = u16(data, at)
                    val last = minOf(u16(data, at + 2), Limits.MAX_SHEET_COLUMNS - 1)
                    // One record over the whole sheet only states the normal width.
                    if (u16(data, at + 2) - first < Limits.MAX_SHEET_COLUMNS) for (c in first..last) if (hidden) hiddenCols += c else widths[c] = width
                }
                ROW -> {
                    val row = u16(data, at)
                    val options = u16(data, at + 12)
                    if (row < Limits.MAX_SHEET_ROWS) {
                        if (options and 0x20 != 0) hiddenRows += row
                        else if (options and 0x40 != 0) heights[row] = ((u16(data, at + 6) and 0x7FFF) / 15f).coerceIn(12f, 540f)
                    }
                }
                WINDOW2 -> frozen = u16(data, at) and 8 != 0
                PANE -> if (frozen) {
                    frozenCols = u16(data, at).coerceIn(0, 20)
                    frozenRows = u16(data, at + 2).coerceIn(0, 20)
                }
            }
        }
        return Sheet(name, cells, widths, heights, frozenRows, frozenCols, merges = merges, hiddenRows = hiddenRows, hiddenCols = hiddenCols)
    }

    private fun bool(value: Int) = if (value != 0) "TRUE" else "FALSE"

    private fun error(code: Int) = when (code) {
        0x00 -> "#NULL!"; 0x07 -> "#DIV/0!"; 0x0F -> "#VALUE!"; 0x17 -> "#REF!"; 0x1D -> "#NAME?"; 0x24 -> "#NUM!"; else -> "#N/A"
    }

    private companion object {
        const val BOF = 0x0809
        const val EOF = 0x000A
        const val FILEPASS = 0x002F
        const val CONTINUE = 0x003C
        const val DATEMODE = 0x0022
        const val BOUNDSHEET = 0x0085
        const val FONT = 0x0031
        const val FORMAT = 0x041E
        const val XF = 0x00E0
        const val SST = 0x00FC
        const val LABELSST = 0x00FD
        const val LABEL = 0x0204
        const val RSTRING = 0x00D6
        const val NUMBER = 0x0203
        const val RK = 0x027E
        const val MULRK = 0x00BD
        const val BOOLERR = 0x0205
        const val BLANK = 0x0201
        const val MULBLANK = 0x00BE
        const val FORMULA = 0x0006
        const val STRING = 0x0207
        const val MERGEDCELLS = 0x00E5
        const val COLINFO = 0x007D
        const val ROW = 0x0208
        const val WINDOW2 = 0x023E
        const val PANE = 0x0041

        const val MAX_CELLS = 200_000
        const val MAX_STRINGS = 200_000
        const val MAX_TEXT = 4_000_000L

        /** Formats that Excel knows by number and does not write into the file. */
        val BUILTIN = mapOf(
            1 to "0", 2 to "0.00", 3 to "#,##0", 4 to "#,##0.00", 9 to "0%", 10 to "0.00%", 11 to "0.00E+00",
            14 to "mm-dd-yy", 15 to "d-mmm-yy", 16 to "d-mmm", 17 to "mmm-yy", 18 to "h:mm AM/PM", 19 to "h:mm:ss AM/PM", 20 to "h:mm", 21 to "h:mm:ss", 22 to "m/d/yy h:mm",
            37 to "#,##0;(#,##0)", 38 to "#,##0;[Red](#,##0)", 39 to "#,##0.00;(#,##0.00)", 40 to "#,##0.00;[Red](#,##0.00)",
            45 to "mm:ss", 46 to "[h]:mm:ss", 47 to "mm:ss.0", 48 to "##0.0E+0", 49 to "@",
        )
    }
}
