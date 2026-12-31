package com.kiteoffice.engine.pdf

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfTablesTest {
    /** Lays words out as a page would: letters 5 wide and 10 tall. Each cell is text at a place, `right` meaning it ends there. */
    private fun line(y: Float, vararg cells: Triple<Float, String, Boolean>) = cells.flatMap { (x, text, right) ->
        var at = if (right) x - text.length * 5f else x
        text.split(' ').map { w -> PlacedWord(w, at, y, at + w.length * 5f, y + 10f).also { at += (w.length + 1) * 5f } }
    }
    private fun l(x: Float, t: String) = Triple(x, t, false)
    private fun r(x: Float, t: String) = Triple(x, t, true)

    @Test fun `finds the columns of a statement`() {
        val page = line(20f, l(40f, "Statement of account for the month of March")) +
            line(50f, l(40f, "Date"), l(110f, "Details"), r(330f, "Paid out"), r(420f, "Balance")) +
            line(70f, l(40f, "01 Mar"), l(110f, "Opening balance"), r(420f, "1,250.00")) +
            line(90f, l(40f, "03 Mar"), l(110f, "Electricity board"), r(330f, "84.20"), r(420f, "1,165.80")) +
            line(110f, l(40f, "09 Mar"), l(110f, "Rent"), r(330f, "700.00"), r(420f, "465.80"))
        assertEquals(
            listOf(
                listOf("Statement of account for the month of March", "", "", ""),
                listOf("Date", "Details", "Paid out", "Balance"),
                listOf("01 Mar", "Opening balance", "", "1,250.00"),
                listOf("03 Mar", "Electricity board", "84.20", "1,165.80"),
                listOf("09 Mar", "Rent", "700.00", "465.80"),
            ),
            PdfTables.rows(page),
        )
    }

    @Test fun `plain text stays one line per row`() {
        val page = line(20f, l(40f, "Dear neighbour")) + line(40f, l(40f, "the lift will be out of order")) + line(60f, l(40f, "until Friday"))
        assertEquals(listOf(listOf("Dear neighbour"), listOf("the lift will be out of order"), listOf("until Friday")), PdfTables.rows(page))
        assertEquals(emptyList<List<String>>(), PdfTables.rows(emptyList()))
    }

    @Test fun `words a little above or below the line stay in the row`() {
        val page = line(20f, l(40f, "Apples"), r(200f, "4")) + line(22f, r(300f, "12.00")) + line(40f, l(40f, "Pears"), r(200f, "10"), r(300f, "30.00"))
        assertEquals(listOf(listOf("Apples", "4", "12.00"), listOf("Pears", "10", "30.00")), PdfTables.rows(page))
    }
}
