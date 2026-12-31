package com.kiteoffice.engine.pdf

import org.junit.Assert.assertEquals
import org.junit.Test

class PdfLinksTest {
    @Test fun placesAreasTheWayThePageIsShown() {
        // A box in the top left corner of an upright page.
        val upright = PdfLinks.place(0f, 750f, 60f, 800f, 600f, 800f, 0)
        assertEquals(0f, upright.left, .001f); assertEquals(0f, upright.top, .001f)
        assertEquals(.1f, upright.right, .001f); assertEquals(.0625f, upright.bottom, .001f)
        // Turned a quarter clockwise, that corner is at the top right.
        val turned = PdfLinks.place(0f, 750f, 60f, 800f, 600f, 800f, 90)
        assertEquals(1f, turned.right, .001f); assertEquals(0f, turned.top, .001f)
    }
}
