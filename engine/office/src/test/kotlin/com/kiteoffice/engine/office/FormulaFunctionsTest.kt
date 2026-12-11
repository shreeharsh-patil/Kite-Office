package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.LocalDate
import javax.xml.parsers.SAXParser
import javax.xml.parsers.SAXParserFactory

class FormulaFunctionsTest {
    /** A small sales table; results below were worked out by hand or from Excel's documentation. */
    private val book: Workbook = run {
        val rows = listOf(
            listOf("Region", "Rep", "Units", "Price", "Date"),
            listOf("East", "Asha", "10", "2.5", "2026-01-15"),
            listOf("West", "Ben", "20", "3", "2026-02-10"),
            listOf("East", "Chen", "30", "4", "2026-02-28"),
            listOf("North", "Dee", "40", "5", "2026-03-31"),
        )
        var wb = Workbook("t", listOf(Sheet("Data")))
        rows.forEachIndexed { r, row -> row.forEachIndexed { c, v -> wb = wb.updateCell(0, r, c, v) } }
        wb
    }

    private fun eval(formula: String, wb: Workbook = book): String {
        val next = wb.updateCell(0, 50, 20, "=$formula")
        return next.display(0, 50, 20)
    }

    private fun check(vararg cases: Pair<String, String>) = cases.forEach { (f, expected) -> assertEquals(f, expected, eval(f)) }

    @Test fun `lookup functions`() = check(
        "VLOOKUP(\"Chen\",B2:E5,2,FALSE)" to "30",
        "VLOOKUP(\"chen\",B2:E5,3,FALSE)" to "4",
        "VLOOKUP(\"Zed\",B2:E5,2,FALSE)" to "#N/A",
        "VLOOKUP(\"Chen\",B2:E5,9,FALSE)" to "#REF!",
        "VLOOKUP(25,C2:D5,2)" to "3",
        "HLOOKUP(\"Units\",A1:E5,3,FALSE)" to "20",
        "INDEX(A1:E5,3,2)" to "Ben",
        "INDEX(C2:C5,MATCH(\"North\",A2:A5,0))" to "40",
        "MATCH(35,C2:C5,1)" to "3",
        "SUM(INDEX(A1:E5,0,3))" to "100",
        "XLOOKUP(\"Dee\",B2:B5,A2:A5)" to "North",
        "XLOOKUP(\"Zed\",B2:B5,A2:A5,\"none\")" to "none",
        "XLOOKUP(\"East\",A2:A5,B2:B5,\"\",0,-1)" to "Chen",
        "XLOOKUP(25,C2:C5,B2:B5,\"\",1)" to "Chen",
        "LOOKUP(25,C2:C5,B2:B5)" to "Ben",
        "CHOOSE(2,\"a\",\"b\")" to "b",
        "INDIRECT(\"C\"&3)" to "20",
        "ROWS(A1:E5)&\"x\"&COLUMNS(A1:E5)" to "5x5",
        "ROW()" to "51",
        "COLUMN(C1)" to "3",
    )

    @Test fun `conditional totals`() = check(
        "SUMIF(A2:A5,\"East\",C2:C5)" to "40",
        "SUMIFS(C2:C5,A2:A5,\"East\",D2:D5,\">3\")" to "30",
        "COUNTIFS(A2:A5,\"East\",C2:C5,\">=10\")" to "2",
        "COUNTIF(B2:B5,\"*e*\")" to "3",
        "COUNTIF(A2:A5,\"<>East\")" to "2",
        "COUNTIF(E2:E5,\">=2026-02-28\")" to "2",
        "AVERAGEIF(A2:A5,\"East\",C2:C5)" to "20",
        "AVERAGEIFS(C2:C5,A2:A5,\"South\")" to "#DIV/0!",
        "MAXIFS(D2:D5,A2:A5,\"East\")" to "4",
        "SUMPRODUCT(C2:C5,D2:D5)" to "405",
        "SUMPRODUCT((A2:A5=\"East\")*C2:C5)" to "40",
        "SUM(IF(C2:C5>15,C2:C5,0))" to "90",
        "SUM(C:C)" to "100",
        "SUBTOTAL(9,C2:C5)" to "100",
    )

    @Test fun `maths and statistics`() = check(
        "ROUND(-2.5,0)" to "-3", "ROUND(1.005,2)" to "1.01", "ROUNDUP(2.1,0)" to "3", "ROUNDDOWN(-2.9,0)" to "-2",
        "MOD(-3,2)" to "1", "QUOTIENT(-7,2)" to "-3", "CEILING(7,5)" to "10", "FLOOR(7,5)" to "5", "MROUND(7,5)" to "5", "ODD(2)" to "3", "EVEN(3)" to "4",
        "COMBIN(10,3)" to "120", "FACT(5)" to "120", "GCD(12,18)" to "6", "LCM(4,6)" to "12", "MEDIAN(C2:C5)" to "25", "LARGE(C2:C5,2)" to "30",
        "ROUND(STDEV(C2:C5),4)" to "12.9099", "VARP(C2:C5)" to "125", "RANK(30,C2:C5)" to "2", "PERCENTILE(C2:C5,0.5)" to "25", "QUARTILE(C2:C5,1)" to "17.5",
        "ROUND(CORREL(C2:C5,D2:D5),4)" to "0.9898", "10%*50" to "5", "1+2&\"a\"" to "3a", "SQRT(-1)" to "#NUM!", "LOG(8,2)" to "3",
    )

    @Test fun `text and logic`() = check(
        "LEFT(\"Kite\",2)&RIGHT(\"Kite\",1)&MID(\"Kite\",2,2)" to "Kieit", "PROPER(\"o'neil and co\")" to "O'Neil And Co",
        "SUBSTITUTE(\"a-b-c\",\"-\",\"+\",2)" to "a-b+c", "REPLACE(\"abcdef\",2,3,\"X\")" to "aXef", "SEARCH(\"B?D\",\"abcd\")" to "2", "FIND(\"z\",\"abc\")" to "#VALUE!",
        "TEXTJOIN(\", \",TRUE,B2:B5)" to "Asha, Ben, Chen, Dee", "TEXT(1234.5,\"#,##0.00\")" to "1,234.50", "VALUE(\"1,250\")" to "1250",
        "IFS(1>2,\"a\",2>1,\"b\")" to "b", "SWITCH(3,1,\"x\",3,\"y\",\"z\")" to "y", "SWITCH(9,1,\"x\",\"z\")" to "z", "IFNA(NA(),\"gone\")" to "gone",
        "XOR(TRUE,TRUE)" to "FALSE", "AND(1>0,2>1)" to "TRUE", "ISBLANK(Z99)" to "TRUE", "ISERROR(1/0)" to "TRUE", "IF(TRUE,,5)" to "", "\"abc\"=\"ABC\"" to "TRUE",
    )

    @Test fun `dates show as dates and count as days`() {
        check(
            "DATE(2026,1,31)" to "2026-01-31", "EDATE(DATE(2026,1,31),1)" to "2026-02-28", "EOMONTH(E3,0)" to "2026-02-28", "DATE(2026,2,1)+30" to "2026-03-03",
            "DATE(2026,3,1)-DATE(2026,2,1)" to "28", "DAYS(E3,E2)" to "26", "DATEDIF(\"2000-02-29\",\"2026-02-28\",\"Y\")" to "25",
            "NETWORKDAYS(\"2026-01-01\",\"2026-01-31\")" to "22", "WORKDAY(\"2026-01-02\",1)" to "2026-01-05", "WEEKDAY(\"2026-01-04\")" to "1", "ISOWEEKNUM(\"2026-01-01\")" to "1",
            "TEXT(DATE(2026,1,5),\"dddd, d mmmm yyyy\")" to "Monday, 5 January 2026", "TEXT(TIME(15,5,0),\"h:mm AM/PM\")" to "3:05 PM", "HOUR(\"15:45\")" to "15", "YEAR(E2)" to "2026",
        )
        assertEquals(LocalDate.now().toString(), eval("TODAY()"))
        assertEquals(46_022.0, DateSerial.of(LocalDate.of(2025, 12, 31)), 0.0)
    }

    @Test fun `finance matches reference results`() = check(
        "ROUND(PMT(5%/12,60,20000),2)" to "-377.42", "ROUND(FV(6%/12,10,-200,-500,1),2)" to "2581.4", "ROUND(PV(8%/12,240,500),2)" to "-59777.15",
        "ROUND(NPER(1%,-100,-1000,10000),2)" to "60.08", "ROUND(RATE(48,-200,8000)*100,2)" to "0.77", "ROUND(IPMT(10%/12,1,36,8000),2)" to "-66.67",
        "ROUND(IPMT(5%/12,3,60,20000)+PPMT(5%/12,3,60,20000)-PMT(5%/12,60,20000),6)" to "0", "SLN(30000,7500,10)" to "2250",
    )

    @Test fun `irr and npv`() {
        var wb = book
        listOf("-70000", "12000", "15000", "18000", "21000", "26000").forEachIndexed { i, v -> wb = wb.updateCell(0, i, 8, v) }
        assertEquals("8.66", eval("ROUND(IRR(I1:I6)*100,2)", wb))
        assertEquals("1188.44", eval("ROUND(NPV(10%,-10000,3000,4200,6800),2)", wb))
    }

    @Test fun `an error inside a range is reported instead of being skipped`() {
        val wb = book.updateCell(0, 6, 2, "=1/0")
        assertEquals("#DIV/0!", eval("SUM(C2:C7)", wb))
        assertEquals("4", eval("COUNT(C2:C7)", wb))
    }

    @Test fun `text that only looks numeric to a parser stays text`() {
        val wb = book.updateCell(0, 0, 9, "5d").updateCell(0, 1, 9, "1,00,000").updateCell(0, 2, 9, "1,2")
        assertEquals("5d", wb.display(0, 0, 9)); assertEquals("100000", wb.display(0, 1, 9)); assertEquals("1,2", wb.display(0, 2, 9))
    }

    @Test fun `number formats follow spreadsheet codes`() {
        mapOf("#,##0.00" to "-1,234.57", "$#,##0" to "-\$1,235", "0.0%" to "-123456.7%", "#,##0;(#,##0)" to "(1,235)", "\"Rs \"0" to "-Rs 1235", "[Red]0" to "-1235", "[\$₹-4009]#,##0" to "-₹1,235")
            .forEach { (code, expected) -> assertEquals(code, expected, NumberFormats.format(-1234.567, code)) }
        assertEquals("15 Jan 2026", NumberFormats.format(46_037.0, "d mmm yyyy"))
        assertEquals("27:30", NumberFormats.format(1.1458333333, "[h]:mm"))
        assertTrue(NumberFormats.isDateFormat("dd/mm/yyyy")); assertFalse(NumberFormats.isDateFormat("#,##0.00")); assertFalse(NumberFormats.isDateFormat("[Red]0.00"))
    }

    @Test fun `every catalogued function is implemented`() {
        val all = FunctionCatalog.categories.flatMap { it.second }
        assertTrue("only ${all.size}", all.size >= 130)
        val missing = all.filter { eval(it.insertText) == "#NAME?" }.map { it.title }
        assertEquals(emptyList<String>(), missing)
        val unimplemented = FormulaFunctions.NAMES.filter { eval("$it(1,1,1)") == "#NAME?" }
        assertEquals(emptyList<String>(), unimplemented)
    }

    @Test fun `xlsx keeps new functions and calculated dates readable by Excel`() {
        val engine = SpreadsheetEngine()
        val wb = Workbook("x", listOf(Sheet("S"))).updateCell(0, 0, 0, "=IFS(1>0,\"_xlfn.keep\")").updateCell(0, 0, 1, "=DATE(2026,1,5)")
        val bytes = engine.save("xlsx", wb)
        assertTrue(ZipIo.read(bytes).getValue("xl/worksheets/sheet1.xml").decodeToString().contains("<f>_xlfn.IFS("))
        val back = engine.open("xlsx", bytes)
        assertEquals("IFS(1>0,\"_xlfn.keep\")", back.cell(0, 0, 0).formula)
        assertEquals("yyyy-mm-dd", back.cell(0, 0, 1).style.numberFormat)
        assertEquals("2026-01-05", back.display(0, 0, 1))
    }

    @Test fun `shifting a formula respects locks strings and sheet names`() {
        assertEquals("SUM(B2:B3)+\$A\$1&\"A1\"+'A1 x'!B2+LOG10(B2)", FormulaRefs.shift("SUM(A1:A2)+\$A\$1&\"A1\"+'A1 x'!A1+LOG10(A1)", 1, 1))
        assertEquals("#REF!+1", FormulaRefs.shift("A1+1", -1, 0))
    }

    /** Mirrors Android's factory, which throws for XInclude and for every unknown feature. */
    @Test fun `xml parsing works on a platform that rejects hardening switches`() {
        val real = SAXParserFactory.newInstance()
        val android = object : SAXParserFactory() {
            override fun newSAXParser(): SAXParser = real.newSAXParser()
            override fun setFeature(name: String?, value: Boolean) = throw javax.xml.parsers.ParserConfigurationException(name)
            override fun getFeature(name: String?): Boolean = throw javax.xml.parsers.ParserConfigurationException(name)
            override fun setXIncludeAware(state: Boolean) = throw UnsupportedOperationException("This parser does not support specification \"Unknown\" version \"0.0\"")
        }
        SafeXml.newFactory(android)
        val evil = "<?xml version=\"1.0\"?><!-- x --><!DOCTYPE a [<!ENTITY e SYSTEM \"file:///etc/hosts\">]><a>&e;</a>"
        listOf(evil.toByteArray(), evil.toByteArray(Charsets.UTF_16)).forEach {
            try { SafeXml.parse(it, "bad"); fail("DOCTYPE must be rejected") } catch (e: DocumentException) { assertTrue(e.message!!.contains("blocked")) }
        }
        assertEquals("ok", SafeXml.parse("<a>ok</a>".toByteArray(), "bad").documentElement.textContent)
    }
}
