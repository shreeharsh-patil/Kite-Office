package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import kotlin.random.Random

/** The files were saved by Word, Excel and PowerPoint in their 97-2003 formats. */
class LegacyOfficeTest {
    private fun load(name: String) = javaClass.getResourceAsStream("/$name")!!.readBytes()

    private val latin = "Caf\u00E9 na\u00EFve \u20AC5 \u2013 \u201Cquoted\u201D"
    private val hindi = "\u0928\u092E\u0938\u094D\u0924\u0947"
    private val chinese = "\u4E2D\u6587\u6D4B\u8BD5"
    private val greek = "\u0395\u03BB\u03BB\u03B7\u03BD\u03B9\u03BA\u03AC"

    private fun convert(name: String, extension: String): LegacyOffice.Converted {
        val result = LegacyOffice.convert(extension, load(name), "Sample")
        assertTrue(result.notice!!.contains("unchanged"))
        return result
    }

    @Test fun `doc keeps text headings lists and table rows`() {
        val result = convert("legacy.doc", "doc")
        assertEquals("docx", result.extension)
        val doc = WordEngine().open("docx", result.bytes)
        val lines = doc.blocks.map { it.text }
        fun block(text: String) = doc.blocks.first { it.text == text }
        assertEquals(BlockStyle.HEADING_1, block("Study notes").style)
        assertEquals(BlockStyle.HEADING_2, block("Second level").style)
        assertTrue("Plain: $latin" in lines)
        assertTrue("Hindi $hindi Chinese $chinese Greek $greek" in lines)
        assertEquals(BlockAlignment.CENTER, block("Centred line").alignment)
        assertEquals(BlockStyle.BULLET, block("First bullet").style)
        assertEquals(BlockStyle.BULLET, block("Second bullet").style)
        val table = lines.indexOf("Name\tMarks\tGrade")
        assertTrue(table > 0)
        assertEquals(listOf("Asha\t91", "Ravi\t\tB"), lines.subList(table + 1, table + 3).map { it.trimEnd('\t') })
        assertTrue("See the example site" in lines)
        assertTrue(lines.none { "HYPERLINK" in it })
        assertEquals(600, lines.count { it.startsWith("Paragraph ") && it.endsWith(greek) })
        assertTrue("THE LAST LINE" in lines)
        assertEquals(lines.filter { it.isNotEmpty() }, WordEngine().open("doc", load("legacy.doc")).blocks.map { it.text }.filter { it.isNotEmpty() })
    }

    @Test fun `xls keeps values strings formula results merges and formats`() {
        val result = convert("legacy.xls", "xls")
        assertEquals("xlsx", result.extension)
        val book = SpreadsheetEngine().open("xlsx", result.bytes)
        assertEquals(listOf("Marks", "Big $greek"), book.sheets.map { it.name })
        val s = book.sheets[0]
        fun input(ref: String) = CellRange.parse(ref)!!.let { s.cell(it.top, it.left).input }
        assertEquals("Title across three", input("A1"))
        assertTrue(s.cell(0, 0).style.bold)
        assertEquals(CellAlign.CENTER, s.cell(0, 0).style.align)
        assertEquals(listOf(CellRange(0, 0, 0, 2)), s.merges)
        assertEquals(listOf(latin, hindi, chinese), listOf(input("A2"), input("B2"), input("C2")))
        assertEquals(listOf("42", "3.14159", "-1234567.5"), listOf(input("A3"), input("B3"), input("C3")))
        assertEquals(listOf("TRUE", "FALSE"), listOf(input("A4"), input("B4")))
        assertEquals(listOf("84", "joined $latin", "#DIV/0!", "TRUE"), listOf(input("A5"), input("B5"), input("C5"), input("D5")))
        assertEquals("", input("E5"))
        assertEquals("2024-01-01", book.display(0, 5, 0))
        assertEquals("25.6%", book.display(0, 5, 1))
        assertEquals("1,234.50", book.display(0, 5, 2))
        assertEquals("00123", book.display(0, 6, 0))
        assertEquals(listOf("7", "7", "7"), listOf(input("A8"), input("A9"), input("A10")))
        assertEquals(listOf("5", "5", "5", "5", "5"), (1..5).map { s.cell(7, it).input })
        assertTrue(s.columnWidths.getValue(1) > 150f)
        assertEquals(1, s.frozenRows)

        val big = book.sheets[1]
        for (i in 0 until 1500) {
            assertEquals("row $i " + "abcdefghij".repeat(1 + i % 7), big.cell(i, 0).input)
            assertEquals("$chinese $i " + hindi.repeat(1 + i % 5), big.cell(i, 1).input)
            assertEquals(i * 1.5, big.cell(i, 2).input.toDouble(), 0.0)
        }
        assertEquals("long " + "x".repeat(20000) + " end", big.cell(0, 3).input)
    }

    @Test fun `ppt keeps the text of every slide`() {
        val result = convert("legacy.ppt", "ppt")
        assertEquals("pptx", result.extension)
        val deck = PresentationEngine().open("pptx", result.bytes)
        assertEquals(3, deck.slides.size)
        val texts = deck.slides.map { slide -> slide.blocks.map { it.text }.filter { it.isNotBlank() } }
        assertEquals(listOf("Kite legacy deck", "$latin $hindi"), texts[0])
        assertEquals(listOf("Points, edited", "First point\nSecond point $chinese\nThird point"), texts[1])
        for (expected in listOf("Loose box $greek", "Grouped one", "Grouped two", "Cell A", "Cell D")) assertTrue(expected, expected in texts[2])
        // Shapes stay roughly where they were: the grouped pair side by side, low on the right.
        val one = deck.slides[2].blocks.first { it.text == "Grouped one" }
        val two = deck.slides[2].blocks.first { it.text == "Grouped two" }
        assertEquals(420f / 960f, one.x, 0.02f)
        assertEquals(540f / 960f, two.x, 0.02f)
        assertEquals(300f / 540f, one.y, 0.02f)
    }

    private fun refused(extension: String, bytes: ByteArray): String = try {
        LegacyOffice.convert(extension, bytes, "Sample")
        fail("expected a refusal")
        ""
    } catch (e: DocumentException) {
        e.message!!
    }

    @Test fun `password protected files say so`() {
        for (ext in listOf("doc", "xls", "ppt")) assertTrue(ext, "password" in refused(ext, load("legacy-locked.$ext")))
    }

    @Test fun `files under the wrong name are recognised`() {
        assertEquals("doc", LegacyOffice.detect(load("legacy.doc")))
        assertEquals("xls", LegacyOffice.detect(load("legacy.xls")))
        assertEquals("ppt", LegacyOffice.detect(load("legacy.ppt")))
        assertNull(LegacyOffice.detect(byteArrayOf(1, 2, 3)))
        assertTrue(LegacyOffice.needsConversion("docx", load("legacy.doc")))
        // The contents decide, whatever the name says.
        assertEquals("xlsx", LegacyOffice.convert("doc", load("legacy.xls"), "Sample").extension)
        val rtf = "{\\rtf1 hello}".toByteArray()
        assertEquals("rtf", LegacyOffice.convert("doc", rtf, "Sample").extension)
        val docx = load("word-made.docx")
        assertEquals("docx", LegacyOffice.convert("doc", docx, "Sample").extension)
        assertTrue("web page" in refused("xls", "<html><table></table></html>".toByteArray()))
        assertTrue(refused("ppt", ByteArray(0)).isNotBlank())
    }

    @Test(timeout = 120_000) fun `damaged files give a message and never crash or hang`() {
        val random = Random(7)
        for (ext in listOf("doc", "xls", "ppt")) {
            val good = load("legacy.$ext")
            fun attempt(bytes: ByteArray) {
                try {
                    LegacyOffice.convert(ext, bytes, "Sample")
                } catch (_: DocumentException) {
                }
            }
            for (length in listOf(8, 100, 511, 512, 1024, 4096, good.size / 2, good.size - 700)) attempt(good.copyOf(length))
            repeat(150) { round ->
                val bad = good.copyOf()
                repeat(1 + round % 12) {
                    val at = if (round % 3 == 0) random.nextInt(8, 512) else random.nextInt(8, bad.size - 4)
                    val value = listOf(0, -1, 1, 0x7FFFFFFF, 0x10000, random.nextInt())[random.nextInt(6)]
                    for (i in 0 until 4) bad[at + i] = (value shr (8 * i)).toByte()
                }
                attempt(bad)
            }
        }
    }
}
