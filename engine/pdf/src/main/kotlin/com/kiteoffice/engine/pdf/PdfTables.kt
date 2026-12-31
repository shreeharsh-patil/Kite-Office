package com.kiteoffice.engine.pdf

import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import java.io.File
import java.io.StringWriter
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** Words with their places on the page, measured from the top left. */
data class PlacedWord(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float) {
    internal val middle get() = (left + right) / 2
    internal val height get() = bottom - top
}

/** Finds the rows and columns that words on a page stand in. */
object PdfTables {
    fun words(file: File, page: Int, password: String? = null): List<PlacedWord> = PdfEngine.loadFile(file, password).use { doc ->
        val out = ArrayList<PlacedWord>()
        object : PDFTextStripper() {
            override fun writeString(text: String, places: MutableList<TextPosition>) {
                var from = 0
                fun put(to: Int) {
                    val part = places.subList(from, to); val word = part.joinToString("") { it.unicode.orEmpty() }.trim()
                    if (word.isNotEmpty()) out += PlacedWord(word, part.minOf { it.xDirAdj }, part.minOf { it.yDirAdj - it.heightDir }, part.maxOf { it.xDirAdj + it.widthDirAdj }, part.maxOf { it.yDirAdj })
                }
                for (i in places.indices) if (places[i].unicode.isNullOrBlank()) { if (i > from) put(i); from = i + 1 }
                if (places.size > from) put(places.size)
            }
        }.apply { sortByPosition = true; startPage = page + 1; endPage = page + 1 }.writeText(doc, StringWriter())
        out
    }

    /** The page as rows of cells. A page without columns gives one cell for each line. */
    fun rows(words: List<PlacedWord>): List<List<String>> {
        if (words.isEmpty()) return emptyList()
        val size = words.map { it.height }.sorted()[words.size / 2].coerceAtLeast(1f)
        val lines = ArrayList<MutableList<PlacedWord>>()
        for (w in words.sortedBy { it.bottom }) {
            val line = lines.lastOrNull()?.takeIf { l -> abs(l.map { it.bottom }.average() - w.bottom) < max(size * .55f, w.height * .4f) }
            if (line != null) line += w else lines += mutableListOf(w)
        }
        lines.forEach { l -> l.sortBy { it.left } }
        // A gap wider than the letters are tall separates cells, a smaller one separates words.
        fun parts(line: List<PlacedWord>): List<List<PlacedWord>> {
            val out = arrayListOf(arrayListOf(line.first()))
            for (w in line.drop(1)) if (w.left - out.last().maxOf { it.right } > size * 1.15f) out += arrayListOf(w) else out.last() += w
            return out
        }
        val split = lines.map(::parts)
        val table = split.filter { it.size > 1 }
        if (table.size < 2) return lines.map { l -> listOf(l.joinToString(" ") { it.text }) }
        // Columns are divided where almost no row of the table has ink.
        val from = words.minOf { it.left }; val step = max(size / 5, .5f)
        val ink = IntArray(((words.maxOf { it.right } - from) / step).toInt() + 2)
        for (line in table) {
            val seen = BooleanArray(ink.size)
            for (part in line) for (x in ((part.first().left - from) / step).toInt()..((part.maxOf { it.right } - from) / step).toInt()) seen[x.coerceIn(ink.indices)] = true
            seen.forEachIndexed { i, on -> if (on) ink[i]++ }
        }
        val few = floor(table.size * .06f).toInt()
        val columns = ArrayList<ClosedFloatingPointRange<Float>>()
        var start = -1
        for (i in 0..ink.size) {
            val on = i < ink.size && ink[i] > few
            if (on && start < 0) start = i
            if (!on && start >= 0) { columns += (from + start * step)..(from + i * step); start = -1 }
        }
        if (columns.size < 2) return lines.map { l -> listOf(l.joinToString(" ") { it.text }) }
        fun column(left: Float, right: Float): Int = columns.indices.maxByOrNull { i -> val c = columns[i]; min(right, c.endInclusive) - max(left, c.start) }!!
        return split.map { line ->
            val cells = Array(columns.size) { StringBuilder() }
            fun add(at: Int, text: String) { if (cells[at].isNotEmpty()) cells[at].append(' '); cells[at].append(text) }
            // A title over the table stays in one piece.
            if (line.size == 1) line[0].let { p -> add(column(p.first().left, p.first().right), p.joinToString(" ") { it.text }) }
            else for (part in line) {
                val spans = columns.indices.filter { i -> part.any { w -> w.middle in columns[i] } }
                if (spans.size < 2) add(column(part.first().left, part.maxOf { it.right }), part.joinToString(" ") { it.text }) else part.forEach { add(column(it.left, it.right), it.text) }
            }
            cells.map { it.toString() }
        }
    }
}
