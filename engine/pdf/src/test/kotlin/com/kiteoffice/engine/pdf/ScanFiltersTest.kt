package com.kiteoffice.engine.pdf

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanFiltersTest {
    private val w = 240
    private val h = 240

    /** Paper lit from the left, falling into shadow on the right, with a column of ink strokes every 20 pixels. */
    private fun shadowedPage() = IntArray(w * h) { i ->
        val x = i % w; val y = i / w
        val light = 235 - x * 110 / w
        val v = if (y % 20 < 3 && x % 12 < 8) light / 5 else light
        (255 shl 24) or (v shl 16) or (v shl 8) or v
    }

    @Test
    fun shadowIsRemovedAndInkStaysDark() {
        for (look in listOf(ScanLook.CLEAN, ScanLook.GREY, ScanLook.INK)) {
            val px = shadowedPage()
            ScanFilters.apply(px, w, h, look)
            val litPaper = px[10 * w + 10] and 255
            val darkPaper = px[10 * w + 230] and 255
            assertTrue("$look lit paper $litPaper", litPaper > 240)
            assertTrue("$look shadowed paper $darkPaper", darkPaper > 240)
            assertTrue("$look ink", (px[101 * w + 218] and 255) < 60)
        }
    }

    @Test
    fun originalIsUntouched() {
        val px = shadowedPage()
        ScanFilters.apply(px, w, h, ScanLook.ORIGINAL)
        assertArrayEquals(shadowedPage(), px)
    }

    @Test
    fun ocrTextKeepsParagraphs() {
        val line = { t: String -> OcrLine(t, 0f, 0f, 1f, 1f) }
        assertEquals("a\nb\n\nc", OcrPage(listOf(listOf(line("a"), line("b")), listOf(line("c")))).text)
        assertTrue(OcrPage(listOf(listOf(line(" ")))).isEmpty)
    }
}
