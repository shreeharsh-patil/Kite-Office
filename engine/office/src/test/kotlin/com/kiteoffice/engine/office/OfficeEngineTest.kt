package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class OfficeEngineTest {
    private val word = WordEngine()
    private val sheets = SpreadsheetEngine()
    private val slides = PresentationEngine()

    @Test fun `docx round trip keeps paragraphs styles and inline formatting`() {
        val original = WordDocument(
            title = "Quarterly note",
            blocks = listOf(
                WordBlock(style = BlockStyle.TITLE, runs = listOf(TextRun("Quarterly note"))),
                WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Highlights", bold = true))),
                WordBlock(runs = listOf(TextRun("We grew "), TextRun("42%", bold = true, italic = true, underline = true, colorArgb = 0xFFFF6B4A.toInt()), TextRun(" this quarter.")), alignment = BlockAlignment.CENTER),
                WordBlock(style = BlockStyle.BULLET, runs = listOf(TextRun("Ship the mobile app"))),
            ),
        )
        val bytes = word.save("docx", original)
        val reopened = word.open("docx", bytes)
        assertEquals(4, reopened.blocks.size)
        assertEquals(BlockStyle.TITLE, reopened.blocks[0].style)
        assertEquals(BlockStyle.HEADING_1, reopened.blocks[1].style)
        assertEquals(BlockStyle.BULLET, reopened.blocks[3].style)
        assertEquals(BlockAlignment.CENTER, reopened.blocks[2].alignment)
        assertEquals("We grew 42% this quarter.", reopened.blocks[2].text)
        val styled = reopened.blocks[2].runs.first { it.text == "42%" }
        assertTrue(styled.bold && styled.italic && styled.underline)
        assertEquals(0xFFFF6B4A.toInt(), styled.colorArgb)
        assertEquals("Quarterly note", LocalAssistant.summarize(reopened.plainText, 1).take(14))
    }

    @Test fun `odt markdown rtf and txt round trip`() {
        val doc = WordDocument("Formats", listOf(WordBlock(style = BlockStyle.HEADING_1, runs = listOf(TextRun("Title"))), WordBlock(runs = listOf(TextRun("Some "), TextRun("bold", bold = true), TextRun(" text")))))
        val odt = word.open("odt", word.save("odt", doc))
        assertEquals(BlockStyle.HEADING_1, odt.blocks.first().style)
        assertEquals("Some bold text", odt.blocks[1].text)
        val md = word.open("md", word.save("md", doc))
        assertEquals(BlockStyle.HEADING_1, md.blocks.first().style)
        assertTrue(md.blocks[1].runs.any { it.bold && it.text == "bold" })
        val rtf = word.open("rtf", word.save("rtf", doc))
        assertEquals("Some bold text", rtf.blocks.last().text)
        assertTrue(rtf.blocks.last().runs.any { it.bold })
        val txt = word.open("txt", "Hello\r\n\r\nWorld".toByteArray())
        assertEquals("Hello\nWorld", txt.plainText)
    }

    @Test fun `legacy doc fails with actionable message`() {
        try { word.open("doc", byteArrayOf(1, 2, 3)); fail("expected failure") } catch (e: DocumentException) { assertTrue(e.message!!.contains("docx")) }
    }

    private fun sampleWorkbook(): Workbook {
        var wb = Workbook("Budget", listOf(Sheet("Plan")))
        wb = wb.updateCell(0, 0, 0, "Units").updateCell(0, 0, 1, "Price").updateCell(0, 0, 2, "Total")
        wb = wb.updateCell(0, 1, 0, "4").updateCell(0, 1, 1, "12.5").updateCell(0, 1, 2, "=A2*B2")
        wb = wb.updateCell(0, 2, 0, "6").updateCell(0, 2, 1, "9.5").updateCell(0, 2, 2, "=A3*B3")
        wb = wb.updateCell(0, 3, 2, "=SUM(C2:C3)")
        wb = wb.updateCell(0, 4, 2, "=IF(C4>100,\"Over\",\"Under\")")
        wb = wb.updateCell(0, 5, 2, "=ROUND(AVERAGE(C2:C3),1)")
        val plan = wb.sheets[0]
        val styled = plan.withCell(0, 0, plan.cell(0, 0).copy(style = CellStyle(bold = true, backgroundArgb = 0xFFCBEF6B.toInt(), align = CellAlign.CENTER)))
        wb = wb.copy(sheets = listOf(styled.copy(columnWidths = mapOf(2 to 140f), frozenRows = 1)), namedRanges = listOf(NamedRange("UnitsTotal", "A2:A3")))
        return wb
    }

    @Test fun `formula engine evaluates arithmetic functions comparison and errors`() {
        val wb = sampleWorkbook()
        val ev = FormulaEvaluator(wb)
        assertEquals("50", wb.display(0, 1, 2, ev))
        assertEquals("57", wb.display(0, 2, 2, ev))
        assertEquals("107", wb.display(0, 3, 2, ev))
        assertEquals("Over", wb.display(0, 4, 2, ev))
        assertEquals("53.5", wb.display(0, 5, 2, ev))
        var f = Workbook("f", listOf(Sheet("S")))
        f = f.updateCell(0, 0, 0, "=1/0").updateCell(0, 0, 1, "=UNKNOWN(1)").updateCell(0, 0, 2, "=B2+1").updateCell(0, 0, 3, "=IFERROR(A1,42)")
        f = f.updateCell(0, 1, 0, "=1+1").updateCell(0, 2, 0, "=40+2")
        f = f.copy(namedRanges = listOf(NamedRange("UnitsTotal", "A2:A3"))).updateCell(0, 0, 4, "=SUM(UnitsTotal)")
        val fe = FormulaEvaluator(f)
        assertEquals("#DIV/0!", f.display(0, 0, 0, fe))
        assertEquals("#NAME?", f.display(0, 0, 1, fe))
        assertEquals("42", f.display(0, 0, 3, fe))
        assertEquals("44", f.display(0, 0, 4, fe))
        // A5 references B5, B5 references A5.
        f = f.updateCell(0, 4, 0, "=B5+1").updateCell(0, 4, 1, "=A5+1")
        assertEquals("#CYCLE!", f.display(0, 4, 0, FormulaEvaluator(f)))
    }

    @Test fun `xlsx round trip keeps formulas styles panes and named ranges`() {
        val original = sampleWorkbook()
        val bytes = sheets.save("xlsx", original)
        val reopened = sheets.open("xlsx", bytes)
        assertEquals("Plan", reopened.sheets[0].name)
        assertEquals("A2*B2", reopened.cell(0, 1, 2).formula)
        assertEquals("107", reopened.display(0, 3, 2))
        assertEquals("Over", reopened.display(0, 4, 2))
        assertTrue(reopened.cell(0, 0, 0).style.bold)
        assertEquals(0xFFCBEF6B.toInt(), reopened.cell(0, 0, 0).style.backgroundArgb)
        assertEquals(1, reopened.sheets[0].frozenRows)
        assertEquals(140f, reopened.sheets[0].columnWidths[2]!!, 0.5f)
        assertEquals("UnitsTotal", reopened.namedRanges.single().name)
        // Multi-sheet and string literal round trip.
        val multi = original.newSheet().updateCell(1, 0, 0, "Hello, \"Kite\"").updateCell(1, 0, 1, "=SUM(Plan!A1:A2)")
        val reopenedMulti = sheets.open("xlsx", sheets.save("xlsx", multi))
        assertEquals(2, reopenedMulti.sheets.size)
        assertEquals("Hello, \"Kite\"", reopenedMulti.sheets[1].cell(0, 0).input)
        assertEquals("Sheet 2", reopenedMulti.sheets[1].name)
    }

    @Test fun `ods and csv round trip`() {
        val wb = sampleWorkbook()
        val ods = sheets.open("ods", sheets.save("ods", wb))
        assertEquals("Plan", ods.sheets[0].name)
        assertEquals("SUM(C2:C3)", ods.cell(0, 3, 2).formula)
        assertEquals("107", ods.display(0, 3, 2))
        assertEquals("Over", ods.display(0, 4, 2))
        val csv = sheets.open("csv", sheets.save("csv", wb))
        assertEquals("Units", csv.cell(0, 0, 0).input)
        assertEquals("107", csv.cell(0, 3, 2).input)
        val quoted = sheets.open("csv", "name,note\r\nKite,\"hello, \"\"world\"\"\"\r\n".toByteArray())
        assertEquals("hello, \"world\"", quoted.cell(0, 1, 1).input)
        assertEquals("name", quoted.cell(0, 0, 0).input)
    }

    @Test fun `pptx and odp round trip slide text geometry and background`() {
        val deck = Deck("Pitch", listOf(
            Slide(backgroundArgb = 0xFFDBF58D.toInt(), blocks = listOf(SlideBlock(text = "Kite Office", x = 0.1f, y = 0.2f, width = 0.8f, height = 0.2f, fontSizeSp = 40f, bold = true, colorArgb = 0xFF1A1D16.toInt()), SlideBlock(text = "Line one\nLine two", x = 0.1f, y = 0.5f, width = 0.8f, height = 0.25f, fontSizeSp = 20f))),
            Slide(blocks = listOf(SlideBlock(text = "Second slide", x = 0.08f, y = 0.3f, width = 0.84f, height = 0.2f))),
        ))
        val pptxBytes = slides.save("pptx", deck)
        val reopened = slides.open("pptx", pptxBytes)
        assertEquals(2, reopened.slides.size)
        assertEquals("Kite Office", reopened.slides[0].blocks[0].text)
        assertEquals("Line one\nLine two", reopened.slides[0].blocks[1].text)
        assertEquals(40f, reopened.slides[0].blocks[0].fontSizeSp)
        assertTrue(reopened.slides[0].blocks[0].bold)
        assertTrue(reopened.slides[0].backgroundArgb != null)
        assertEquals(0.2f, reopened.slides[0].blocks[0].y, 0.02f)
        val odp = slides.open("odp", slides.save("odp", deck))
        assertEquals(2, odp.slides.size)
        assertEquals("Second slide", odp.slides[1].blocks[0].text)
        assertTrue(ZipIo.read(pptxBytes).containsKey("ppt/slides/slide2.xml"))
    }

    @Test fun `zip reader blocks traversal and damaged input`() {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("../escape.txt")); zip.write("nope".toByteArray()); zip.closeEntry()
        }
        try { ZipIo.read(out.toByteArray()); fail("expected traversal rejection") } catch (e: DocumentException) { assertTrue(e.message!!.contains("Unsafe")) }
        try { sheets.open("xlsx", byteArrayOf(1, 2, 3, 4)); fail("expected damaged input rejection") } catch (_: DocumentException) { }
    }

    @Test fun `local assistant is extractive and tightening keeps facts`() {
        val text = "Kite Office works offline. In order to keep documents private, Kite Office never uploads files. The engine is fast. Kite Office saves drafts automatically. The design is calm."
        val summary = LocalAssistant.summarize(text, 2)
        assertTrue(summary.contains("Kite Office"))
        assertFalse(summary.contains("uploads files. The engine is fast. Kite Office saves drafts automatically. The design is calm."))
        assertEquals("Kite office works offline.", LocalAssistant.tighten("  kite   office works offline.  "))
        assertTrue(LocalAssistant.tighten("In order to save time, we test.").startsWith("To save time"))
        assertTrue(LocalAssistant.outline(text, 3).startsWith("# "))
    }
}
