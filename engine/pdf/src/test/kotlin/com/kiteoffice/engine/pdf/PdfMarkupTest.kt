package com.kiteoffice.engine.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class PdfMarkupTest {
    @Test
    fun watermarkIsCentredAndStaysOnThePage() {
        for ((w, h) in listOf(612f to 792f, 842f to 595f, 200f to 900f)) for (unit in listOf(1.5f, 6f, 20f)) {
            val p = PageFurniture.diagonal(w, h, unit)
            val len = unit * p.fontSize
            val endX = p.x + (len * cos(p.angleRadians)).toFloat()
            val endY = p.y + (len * sin(p.angleRadians)).toFloat()
            assertTrue("starts on page", p.x >= 0 && p.y >= 0)
            assertTrue("ends on page", endX <= w && endY <= h)
            assertTrue(abs((p.x + endX) / 2 - w / 2) < p.fontSize)
        }
    }

    @Test
    fun pageNumbersRespectTheMargin() {
        assertEquals(36f, PageFurniture.numberX(600f, 20f, PageNumberPosition.BOTTOM_LEFT), 0.01f)
        assertEquals(290f, PageFurniture.numberX(600f, 20f, PageNumberPosition.BOTTOM_CENTER), 0.01f)
        assertEquals(544f, PageFurniture.numberX(600f, 20f, PageNumberPosition.BOTTOM_RIGHT), 0.01f)
    }

    @Test
    fun onlyOversizedPicturesAreScaled() {
        assertNull(PageFurniture.downscale(1400, 900, 1400))
        assertEquals(1400 to 700, PageFurniture.downscale(2800, 1400, 1400))
        assertEquals(1 to 1400, PageFurniture.downscale(1, 9000, 1400))
    }

    @Test
    fun paragraphsAreRejoinedAcrossLineBreaks() {
        val text = "This paragraph was broken by the page width and conti-\nnues on the following line until it finally stops here\nand ends.\nA second paragraph starts here and is quite long as well.\n\n1. First point\n2. Second point"
        assertEquals(
            listOf(
                "This paragraph was broken by the page width and continues on the following line until it finally stops here and ends.",
                "A second paragraph starts here and is quite long as well.",
                "1. First point",
                "2. Second point",
            ),
            PdfParagraphs.rebuild(text),
        )
        assertTrue(PdfParagraphs.rebuild(" \n\n").isEmpty())
    }
}
