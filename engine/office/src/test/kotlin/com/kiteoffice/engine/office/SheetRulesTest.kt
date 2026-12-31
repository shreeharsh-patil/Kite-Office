package com.kiteoffice.engine.office

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** `excel-rules.xlsx` was made by Excel, and `excel-rules.txt` lists the colours Excel itself showed. */
class SheetRulesTest {
    private val engine = SpreadsheetEngine()
    private fun open() = engine.open("xlsx", javaClass.getResourceAsStream("/excel-rules.xlsx")!!.readBytes())
    private fun save(name: String, book: Workbook): Workbook {
        val out = engine.save("xlsx", book)
        File("build/sheets").mkdirs(); File("build/sheets/$name.xlsx").writeBytes(out)
        return engine.open("xlsx", out)
    }
    private fun looks(book: Workbook) = SheetRules.looks(book, 0, FormulaEvaluator(book))
    private fun key(ref: String) = CellRange.parse(ref)!!.let { CellKey(it.top, it.left) }
    private fun options(book: Workbook, ref: String) = SheetRules.options(book, 0, key(ref), FormulaEvaluator(book))
    private fun fill(book: Workbook, ref: String) = looks(book)[key(ref)]?.fill?.let { "%06X".format(it and 0xFFFFFF) }

    @Test fun `shows the colours Excel shows`() {
        val looks = looks(open()); val wrong = ArrayList<String>()
        for (line in javaClass.getResourceAsStream("/excel-rules.txt")!!.reader().readLines().filter { it.isNotBlank() }) {
            val (ref, want) = line.split(' ')
            val got = looks[key(ref)]?.fill
            fun part(shift: Int) = kotlin.math.abs(((got!! shr shift) and 255) - ((want.toInt(16) shr shift) and 255))
            // Excel rounds the shades of a scale in its own way, so those may be a step apart.
            if (if (want == "none") got != null else got == null || listOf(0, 8, 16).any { part(it) > 2 }) wrong += "$ref: Excel $want, Kite ${got?.let { "%06X".format(it and 0xFFFFFF) }}"
        }
        assertEquals(emptyList<String>(), wrong)
        assertEquals(1f, looks.getValue(key("H7")).bar)
    }

    @Test fun `offers the choices of a list`() {
        assertEquals(listOf("Yes", "No", "Maybe"), options(open(), "K3"))
        assertEquals(listOf("Open", "Done", "On hold"), options(open(), "L8"))
        assertNull(options(open(), "A2"))
    }

    @Test fun `a list keeps the cells that were not changed`() {
        val rule = ListRule(listOf(CellRange.parse("B2:D8")!!), "\"a,b\"", 0)
        val left = rule.without(CellRange.parse("C4:C5")!!)!!
        val cells = left.areas.sumOf { (it.bottom - it.top + 1) * (it.right - it.left + 1) }
        assertEquals(21 - 2, cells); assertTrue(left.areas.none { CellKey(3, 2) in it })
        assertNull(rule.without(CellRange.parse("A1:Z9")!!)); assertSame(rule, rule.without(CellRange.parse("A1")!!))
    }

    @Test fun `rules can be added and taken out`() {
        val book = open(); val sheet = book.sheets[0]
        val red = RuleLook(fill = 0xFFF6C6BD.toInt(), text = 0xFF8C1D0B.toInt(), bold = true)
        val changed = sheet.copy(
            rules = sheet.rules.filter { it.type !in setOf("dataBar", "duplicateValues") } + listOf(
                ColorRule(listOf(CellRange.parse("C2:C8")!!), "cellIs", "greaterThan", listOf("30"), red, priority = 20),
                ColorRule(listOf(CellRange.parse("H2:H8")!!), "dataBar", look = RuleLook(barColor = 0xFF2F7D5B.toInt()), stops = listOf(ScaleStop("min"), ScaleStop("max")), priority = 21),
            ),
            lists = sheet.lists.filter { it.origin == FAR } + ListRule(listOf(CellRange.parse("B2:B8")!!), "\"Low,High\""),
        )
        val back = save("rules", book.copy(sheets = listOf(changed) + book.sheets.drop(1)))
        assertEquals("F6C6BD", fill(back, "C4")); assertNull(fill(back, "C3"))
        assertEquals(red, looks(back)[key("C4")])
        assertEquals(sheet.rules.size, back.sheets[0].rules.size)
        assertEquals(listOf("Low", "High"), options(back, "B4")); assertNull(options(back, "K3")); assertNotNull(options(back, "L3"))
        assertEquals("FF0000", fill(back, "A2"))
    }

    @Test fun `rules keep to their cells when rows are put in`() {
        val moved = save("rules-moved", open().edit(0, GridEdit(rows = true, at = 0, insert = true)))
        assertNull(fill(moved, "B3")); assertEquals("00FF00", fill(moved, "B4")); assertEquals("FF8080", fill(moved, "J3"))
        assertEquals(listOf("Yes", "No", "Maybe"), options(moved, "K9"))
        // The rule in F colours even rows, so it alone lands on other cells.
        assertEquals(looks(open()).keys.filter { it.col != 5 }.map { it.copy(row = it.row + 1) }.toSet(), looks(moved).keys.filter { it.col != 5 }.toSet())
        assertEquals(listOf("Open", "Done", "On hold"), options(moved, "L9")); assertNull(options(moved, "L2"))
    }

    @Test fun `printed amounts become numbers and codes stay text`() {
        fun shown(text: String): Pair<String, Boolean> {
            val book = Workbook("x", listOf(Sheet("One", mapOf(CellKey(0, 0) to PrintedCell.of(text)))))
            return book.display(0, 0, 0) to (FormulaEvaluator(book).value(0, 0, 0) is EvalValue.Num)
        }
        for (amount in listOf("1,250.00", "84.20", "12", "₹1,20,000.50".replace("1,20,000", "120,000"), "12.5%")) assertEquals(amount to true, shown(amount))
        assertEquals("-45.10" to true, shown("(45.10)"))
        for (words in listOf("00123", "03 Mar", "=SUM(A1)", "TRUE", "12/03/2026", "Rent")) assertEquals(words to false, shown(words))
    }

    @Test fun `a new workbook can have rules`() {
        val cells = (0..5).associate { CellKey(it, 0) to Cell("${it * 10}") }
        val at = listOf(CellRange(0, 0, 5, 0))
        val rules = listOf(
            ColorRule(at, "top10", look = RuleLook(fill = 0xFFCFE8D8.toInt()), rank = 1, priority = 1),
            ColorRule(at, "colorScale", stops = listOf(ScaleStop("min", color = 0xFFFFFFFF.toInt()), ScaleStop("max", color = 0xFFC8452B.toInt())), priority = 2),
        )
        val back = save("rules-new", Workbook("x", listOf(Sheet("One", cells, rules = rules, lists = listOf(ListRule(at, "\"10,20\""))))))
        assertEquals("CFE8D8", fill(back, "A6")); assertEquals("FFFFFF", fill(back, "A1")); assertEquals(listOf("10", "20"), options(back, "A2"))
    }
}
