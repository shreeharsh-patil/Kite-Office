package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentException
import java.nio.charset.Charset

/**
 * Word 97-2003. The text is found through the piece table; paragraph properties give table rows, headings,
 * lists and alignment. Character formatting, pictures, headers and footnotes are not read.
 */
internal class DocReader(private val file: CompoundFile, private val title: String) {
    private class Piece(val cpStart: Int, val cpEnd: Int, val fc: Int, val compressed: Boolean)
    private class Para(val fcStart: Int, val fcEnd: Int, val style: Int, val inTable: Boolean, val rowEnd: Boolean, val list: Boolean, val align: Int)

    private var truncated = false

    fun read(): Read<WordDocument> = guarded {
        val main = file.stream("WordDocument") ?: throw damaged()
        if (main.size < 512 || u16(main, 0) != 0xA5EC) throw damaged()
        val flags = u16(main, 10)
        if (flags and 0x0100 != 0) throw LegacyOffice.protectedFile()
        if (u16(main, 2) < 0x00C1) throw DocumentException("This document was made by Word 95 or older, which Kite cannot read.")
        val table = file.stream(if (flags and 0x0200 != 0) "1Table" else "0Table") ?: throw damaged()

        var at = 32
        at += 2 + u16(main, at) * 2
        val longs = u16(main, at)
        val longsAt = at + 2
        at = longsAt + longs * 4
        val pairs = u16(main, at)
        val pairsAt = at + 2
        if (longs < 4 || pairs < 34) throw damaged()
        val textLength = u32(main, longsAt + 12)
        if (textLength < 0) throw damaged()
        fun pair(index: Int): Pair<Int, Int> {
            val fc = u32(main, pairsAt + index * 8)
            val lcb = u32(main, pairsAt + index * 8 + 4)
            if (fc < 0 || lcb < 0 || fc.toLong() + lcb > table.size) throw damaged()
            return fc to lcb
        }
        val pieces = pieces(table, pair(33))
        val paragraphs = paragraphs(main, table, pair(13))
        Read(document(main, pieces, paragraphs, textLength), truncated)
    }

    private fun pieces(table: ByteArray, clx: Pair<Int, Int>): List<Piece> {
        var at = clx.first
        val end = at + clx.second
        while (at < end && u8(table, at) == 1) at += 3 + u16(table, at + 1)
        if (at + 5 > end || u8(table, at) != 2) throw damaged()
        val length = u32(table, at + 1)
        at += 5
        if (length < 4 || length > end - at) throw damaged()
        val count = (length - 4) / 12
        return (0 until count).map { i ->
            val from = u32(table, at + i * 4)
            val to = u32(table, at + i * 4 + 4)
            val fc = u32(table, at + (count + 1) * 4 + i * 8 + 2)
            if (from < 0 || to < from) throw damaged()
            val compressed = fc and 0x40000000 != 0
            Piece(from, to, if (compressed) (fc and 0x3FFFFFFF) / 2 else fc and 0x3FFFFFFF, compressed)
        }
    }

    /** The runs of paragraph properties, kept in 512 byte pages of the main stream, sorted by where they are. */
    private fun paragraphs(main: ByteArray, table: ByteArray, plc: Pair<Int, Int>): List<Para> {
        val (start, length) = plc
        if (length < 12) return emptyList()
        val pages = (length - 4) / 8
        val out = ArrayList<Para>()
        val seen = HashSet<Int>()
        for (i in 0 until pages) {
            val page = u32(table, start + (pages + 1) * 4 + i * 4) and 0x3FFFFF
            val base = page.toLong() * 512
            if (base + 512 > main.size || !seen.add(page)) continue
            val at = base.toInt()
            val runs = u8(main, at + 511)
            if (runs == 0 || (runs + 1) * 4 + runs * 13 > 511) continue
            for (r in 0 until runs) {
                val where = u8(main, at + (runs + 1) * 4 + r * 13) * 2
                var style = 0
                var inTable = false
                var rowEnd = false
                var list = false
                var align = 0
                if (where > 0) {
                    var p = at + where
                    var size = u8(main, p++) * 2 - 1
                    if (size < 0) size = u8(main, p++) * 2
                    val stop = minOf(p + size, at + 511)
                    if (p + 2 <= stop) {
                        style = u16(main, p)
                        p += 2
                        while (p + 2 <= stop) {
                            val sprm = u16(main, p)
                            p += 2
                            val operand = when (sprm ushr 13) {
                                0, 1 -> 1
                                2, 4, 5 -> 2
                                3 -> 4
                                7 -> 3
                                else -> if (p >= stop) break else if (sprm == 0xD608) u16(main, p) + 1 else u8(main, p) + 1
                            }
                            if (p + operand > stop) break
                            when (sprm) {
                                0x2416 -> inTable = u8(main, p) != 0
                                0x2417 -> rowEnd = u8(main, p) != 0
                                0x460B -> list = u16(main, p) != 0
                                0x2403, 0x2461 -> align = u8(main, p)
                            }
                            p += operand
                        }
                    }
                }
                out += Para(u32(main, at + r * 4), u32(main, at + r * 4 + 4), style, inTable, rowEnd, list, align)
            }
        }
        out.sortBy { it.fcStart }
        return out
    }

    private fun find(runs: List<Para>, fc: Int): Para? {
        var low = 0
        var high = runs.lastIndex
        while (low <= high) {
            val mid = (low + high) ushr 1
            val run = runs[mid]
            if (fc < run.fcStart) high = mid - 1 else if (fc >= run.fcEnd) low = mid + 1 else return run
        }
        return null
    }

    private fun document(main: ByteArray, pieces: List<Piece>, paragraphs: List<Para>, textLength: Int): WordDocument {
        val blocks = ArrayList<WordBlock>()
        val text = StringBuilder()
        val row = StringBuilder()
        var rowStarted = false
        var total = 0
        // One entry per open field: true while still in its instruction, which is not part of the text.
        val fields = ArrayList<Boolean>()
        var hidden = 0
        val western = Charset.forName("windows-1252")

        fun add(value: String, style: BlockStyle = BlockStyle.BODY, align: BlockAlignment = BlockAlignment.START) {
            if (blocks.size >= MAX_BLOCKS) truncated = true
            else blocks += WordBlock(style = style, runs = listOf(TextRun(xmlSafe(value))), alignment = align)
        }
        fun endRow() {
            if (rowStarted) add(row.toString().trimEnd('\t'))
            row.clear()
            rowStarted = false
        }
        fun endParagraph(mark: Char, fc: Int) {
            val para = find(paragraphs, fc)
            val value = text.toString()
            text.clear()
            if (mark == '\u0007') {
                // The empty mark that closes a row is told apart by its property; without one, by following another mark.
                val closes = para?.rowEnd ?: (value.isEmpty() && rowStarted)
                if (closes) {
                    endRow()
                } else {
                    row.append(value).append('\t')
                    rowStarted = true
                }
                return
            }
            if (para?.inTable == true) {
                // A paragraph inside a cell that has more than one.
                row.append(value).append(' ')
                rowStarted = true
                return
            }
            endRow()
            val style = when {
                para?.style == 1 -> BlockStyle.HEADING_1
                para?.style == 2 -> BlockStyle.HEADING_2
                para != null && para.style in 3..9 -> BlockStyle.HEADING_3
                para?.list == true && value.isNotBlank() -> BlockStyle.BULLET
                else -> BlockStyle.BODY
            }
            val align = when (para?.align) { 1 -> BlockAlignment.CENTER; 2 -> BlockAlignment.END; 3 -> BlockAlignment.JUSTIFY; else -> BlockAlignment.START }
            add(value, style, align)
        }

        var next = 0
        loop@ for (piece in pieces) {
            if (piece.cpStart >= textLength) break
            if (piece.cpStart != next) throw damaged()
            next = piece.cpEnd
            val width = if (piece.compressed) 1 else 2
            val count = minOf(piece.cpEnd, textLength) - piece.cpStart
            if (count < 0 || piece.fc < 0 || piece.fc + count.toLong() * width > main.size) throw damaged()
            val take = minOf(count, MAX_CHARS - total)
            if (take < count) truncated = true
            total += take
            val chars = String(main, piece.fc, take * width, if (piece.compressed) western else Charsets.UTF_16LE)
            for (i in chars.indices) {
                val c = chars[i]
                when (c) {
                    '\u0013' -> if (fields.size < 64) { fields.add(true); hidden++ }
                    '\u0014' -> if (fields.isNotEmpty() && fields.last()) { fields[fields.lastIndex] = false; hidden-- }
                    '\u0015' -> if (fields.isNotEmpty()) { if (fields.removeAt(fields.lastIndex)) hidden-- }
                    else -> if (hidden == 0) when (c) {
                        '\r', '\u0007' -> endParagraph(c, piece.fc + i * width)
                        '\u000C' -> {
                            if (text.isNotEmpty()) endParagraph('\r', piece.fc + i * width)
                            endRow()
                            add(PAGE_BREAK_TEXT)
                        }
                        '\u000B' -> text.append('\n')
                        '\u001E' -> text.append('-')
                        '\t' -> text.append(c)
                        else -> if (c >= ' ') text.append(c)
                    }
                }
            }
            if (truncated) break@loop
        }
        if (text.isNotEmpty()) endParagraph('\r', -1)
        endRow()
        return WordDocument(title = title, blocks = blocks.ifEmpty { listOf(WordBlock()) })
    }

    private companion object {
        const val MAX_CHARS = 2_000_000
        const val MAX_BLOCKS = 30_000
    }
}
