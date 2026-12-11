package com.kiteoffice.engine.office

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** `excel-made.xlsx` was written by Excel. The files saved here land in build/sheets, where real Excel can open them too. */
class XlsxTest {
    private val engine = SpreadsheetEngine()
    private val bytes = javaClass.getResourceAsStream("/excel-made.xlsx")!!.readBytes()
    private fun open() = engine.open("xlsx", bytes)
    private fun save(name: String, book: Workbook): Workbook {
        val out = engine.save("xlsx", book)
        File("build/sheets").mkdirs(); File("build/sheets/$name.xlsx").writeBytes(out)
        return engine.open("xlsx", out)
    }
    private fun Workbook.shown(sheet: Int, ref: String) = CellRange.parse(ref)!!.let { display(sheet, it.top, it.left) }
    private fun part(name: String, path: String) = String(ZipIo.read(File("build/sheets/$name.xlsx").readBytes()).getValue(path))

    @Test fun `reads pictures charts merges and styles`() {
        val sheet = open().sheets[0]
        assertEquals(listOf("A1:E1"), sheet.merges.map { it.text })
        val picture = sheet.objects.first { it.image != null }
        assertEquals(1 to 6, picture.row to picture.col)
        assertTrue(picture.widthEmu.toFloat() / picture.heightEmu in 1.3f..1.6f)
        val chart = sheet.objects.first { it.chart != null }
        assertEquals("By region", chart.chart!!.title)
        assertEquals(listOf("North", "South", "East", "West"), chart.chart!!.categories)
        assertEquals(listOf("Q1", "Q2"), chart.chart!!.series.map { it.name })
        val head = sheet.cell(2, 0).style
        assertTrue(head.bold && head.borders == 15 && head.backgroundArgb != null)
        assertEquals("'00123", sheet.cell(3, 4).input)
        assertEquals("00123", open().shown(0, "E4"))
        assertEquals(18f, sheet.cell(0, 0).style.fontSize)
        assertTrue(sheet.cell(9, 0).style.wrap)
        assertEquals(3, sheet.frozenRows)
    }

    @Test fun `an edited cell leaves the rest of the file alone`() {
        val back = save("edited", open().updateCell(0, 3, 1, "500"))
        assertEquals("640.00", back.shown(0, "D4"))
        assertEquals(500f, back.liveChart(back.sheets[0].objects.first { it.chart != null }, FormulaEvaluator(back))!!.series[0].values[0])
        val xml = part("edited", "xl/worksheets/sheet1.xml")
        for (kept in listOf("conditionalFormatting", "dataValidation", "hyperlink", "mergeCell", "legacyDrawing", "drawing")) assertTrue(kept, "<$kept" in xml)
        assertTrue("_xlfn._xlws.FILTER" in part("edited", "xl/worksheets/sheet2.xml"))
        assertEquals(open().sheets[0].objects.map { it.copy(id = "") }, back.sheets[0].objects.map { it.copy(id = "") })
    }

    @Test fun `rows put in and taken out carry everything along`() {
        var book = open().edit(0, GridEdit(rows = true, at = 1, insert = true)).edit(0, GridEdit(rows = false, at = 0, insert = true))
        assertEquals("=C5+D5", book.sheets[0].cell(4, 4).editorText)
        assertEquals("=SUM('Sales 2026'!E5:E8)", book.sheets[1].cell(0, 4).editorText)
        book = save("moved", book.edit(0, GridEdit(rows = true, at = 5, insert = false)))
        assertEquals("'Sales 2026'!\$E\$5:\$E\$7", book.namedRanges.first { it.name == "Totals" }.reference)
        assertEquals(listOf("B1:F1"), book.sheets[0].merges.map { it.text })
        val chart = book.sheets[0].objects.first { it.chart != null }
        assertEquals("'Sales 2026'!\$C\$5:\$C\$7", chart.refs[0].values)
        assertEquals(listOf("North", "East", "West"), book.liveChart(chart, FormulaEvaluator(book))!!.categories)
        val xml = part("moved", "xl/worksheets/sheet1.xml")
        assertTrue("sqref=\"C5:C7\"" in xml && "sqref=\"B5:B7\"" in xml)
    }

    @Test fun `new pictures charts styles and sheets are written`() {
        val source = open()
        val picture = source.sheets[0].objects.first { it.image != null }
        val png = source.media.getValue(picture.image!!)
        fun build(start: Workbook, at: Int): Workbook {
            var b = start
            val sheet = b.sheets[at]
            val (chart, refs) = b.chartFrom(at, CellRange(0, 0, 2, 1), ChartKind.PIE)!!
            val ext = picture.image!!.substringAfterLast('.')
            val style = CellStyle(bold = true, strike = true, wrap = true, borders = 15, fontSize = 16f, foregroundArgb = 0xFFC8452B.toInt(), backgroundArgb = 0xFFF3EFE6.toInt(), vertical = CellVertical.MIDDLE, align = CellAlign.CENTER, numberFormat = "0.0%")
            b = b.copy(media = b.media + ("xl/media/kite-1.$ext" to png), sheets = b.sheets.toMutableList().also {
                it[at] = sheet.withCell(5, 0, Cell("0.25", style = style)).copy(
                    objects = sheet.objects + SheetObject(8, 0, 9525, 9525, 1_500_000, 1_000_000, image = "xl/media/kite-1.$ext") + SheetObject(8, 4, widthEmu = 3_000_000, heightEmu = 2_000_000, chart = chart, refs = refs),
                    merges = sheet.merges + CellRange(6, 0, 6, 2), columnWidths = sheet.columnWidths + (1 to 200f), rowHeights = mapOf(5 to 60f), frozenRows = 1,
                )
            })
            return b
        }
        var fresh = Workbook("New", listOf(Sheet("Data")))
        listOf("Item" to "Cost", "Tea" to "20", "Milk" to "35").forEachIndexed { r, (a, b) -> fresh = fresh.updateCell(0, r, 0, a).updateCell(0, r, 1, b) }
        for ((name, book, at) in listOf(Triple("new", build(fresh, 0), 0), Triple("added", build(source, 1).newSheet().updateCell(2, 0, 0, "=Stock!B2*2"), 1))) {
            val back = save(name, book)
            val sheet = back.sheets[at]
            assertEquals(2, sheet.objects.size)
            assertNotNull(sheet.objects.first { it.image != null }.image?.let(back.media::get))
            assertEquals(ChartKind.PIE, sheet.objects.first { it.chart != null }.chart!!.kind)
            val s = sheet.cell(5, 0).style
            assertTrue(s.bold && s.strike && s.wrap && s.borders == 15 && s.fontSize == 16f && s.numberFormat == "0.0%" && s.vertical == CellVertical.MIDDLE)
            assertEquals("A7:C7", sheet.merges.last().text)
        }
        assertEquals("20", engine.open("xlsx", File("build/sheets/added.xlsx").readBytes()).shown(2, "A1"))
    }

    @Test fun `turned pictures keep their place size and angle`() {
        val source = open()
        val path = source.sheets[0].objects.first { it.image != null }.image!!
        val angles = listOf(0f, 30f, 60f, 90f, 180f, 215f, 300f)
        val put = angles.mapIndexed { i, a -> SheetObject(6 + i * 12, 3, 9525, 9525, 1_905_000, 952_500, image = "xl/media/kite-1.png", rotation = a) }
        val book = Workbook("Turned", listOf(Sheet("Data", objects = put)), media = mapOf("xl/media/kite-1.png" to source.media.getValue(path)))
        var back = save("turned", book)
        fun check(now: List<SheetObject>, want: List<Float>) = now.forEachIndexed { i, o ->
            assertEquals(want[i], o.rotation, .01f)
            assertEquals("width at ${want[i]}", 1_905_000f, o.widthEmu.toFloat(), 9600f); assertEquals("height at ${want[i]}", 952_500f, o.heightEmu.toFloat(), 9600f)
            // Default cells are 64 by 20 pixels.
            assertEquals("left at ${want[i]}", 193f, o.col * 64 + o.dx / 9525f, 1.1f); assertEquals("top at ${want[i]}", (6 + i * 12) * 20 + 1f, o.row * 20 + o.dy / 9525f, 1.1f)
        }
        check(back.sheets[0].objects, angles)
        // Turned again in a file that already exists.
        val more = angles.map { (it + 90) % 360 }
        back = save("turned-again", back.copy(sheets = listOf(back.sheets[0].let { s -> s.copy(objects = s.objects.mapIndexed { i, o -> o.copy(rotation = more[i]) }) })))
        check(back.sheets[0].objects, more)
    }

    @Test fun `pictures can be moved and deleted and sheets renamed or removed`() {
        var book = open()
        val sheet = book.sheets[0]
        val moved = sheet.objects.filter { it.image != null }.map { it.copy(row = 12, col = 0, widthEmu = it.widthEmu * 2, heightEmu = it.heightEmu * 2) }
        book = book.copy(sheets = listOf(sheet.copy(objects = moved)) + book.sheets.drop(1)).renameSheet(0, "Results")
        val back = save("rearranged", book)
        assertEquals(1, back.sheets[0].objects.size)
        assertEquals(12 to 0, back.sheets[0].objects[0].let { it.row to it.col })
        assertEquals("=SUM(Results!D4:D7)", back.sheets[1].cell(0, 4).editorText)
        val one = save("one-sheet", open().deleteSheet(0))
        assertEquals(listOf("Stock"), one.sheets.map { it.name })
        assertFalse(ZipIo.read(File("build/sheets/one-sheet.xlsx").readBytes()).keys.any { "media" in it || "chart" in it })
    }

    @Test fun `references follow edits only where they should`() {
        val put = GridEdit(rows = true, at = 2, insert = true); val cut = GridEdit(rows = true, at = 2, insert = false); val col = GridEdit(rows = false, at = 1, insert = true)
        fun a(f: String, e: GridEdit, own: Boolean = true) = FormulaRefs.adjust(f, own, "My Sheet", e)
        assertEquals("A1+\$A\$4+SUM(B2:B6)&\"A3\"", a("A1+\$A\$3+SUM(B2:B5)&\"A3\"", put))
        assertEquals("SUM(A1:A2)+#REF!", a("SUM(A1:A3)+A3", cut))
        assertEquals("SUM(A:C)+LOG10(D4)", a("SUM(A:B)+LOG10(C4)", col))
        assertEquals("'My Sheet'!A5+Other!A4+A4", a("'My Sheet'!A4+Other!A4+A4", put, own = false))
        assertEquals("SUM(1:4)", a("SUM(1:3)", put))
        assertEquals("Results!A1+'Old 2'!A1", FormulaRefs.rename("Old!A1+'Old 2'!A1", "Old", "Results"))
        assertEquals("'New name'!A1", FormulaRefs.rename("'Old'!A1", "Old", "New name"))
    }
}
