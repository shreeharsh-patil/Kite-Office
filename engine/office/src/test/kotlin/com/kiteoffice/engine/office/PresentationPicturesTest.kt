package com.kiteoffice.engine.office

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PresentationPicturesTest {
    private val engine = PresentationEngine()
    private val original = javaClass.getResourceAsStream("/pictures.pptx")!!.readBytes()
    private fun open(bytes: ByteArray = original) = engine.open("pptx", bytes)
    private fun save(name: String, deck: Deck) = engine.save("pptx", deck).also { bytes ->
        // Kept so the same files can also be opened in PowerPoint.
        File("build/decks").apply { mkdirs() }.resolve("$name.pptx").writeBytes(bytes)
    }
    private fun Deck.edit(slide: Int, change: (Slide) -> Slide) = copy(slides = slides.mapIndexed { i, s -> if (i == slide) change(s) else s })

    @Test fun `pictures groups tables and charts are read`() {
        val deck = open()
        assertEquals(3, deck.slides.size)
        val pictures = deck.slides[0].blocks.filter { it.isPicture }
        assertEquals(3, pictures.size)
        assertTrue(pictures.all { deck.media[it.mediaPath]!!.isNotEmpty() })
        assertEquals(1f / 13.333f, pictures[0].x, .001f)
        assertEquals(6f / 13.333f, pictures[0].width, .001f)
        assertEquals(.4f, pictures[2].crop!!.left, .001f)
        val second = deck.slides[1].blocks
        assertEquals(1f / 13.333f, second.first { it.isPicture }.x, .001f)
        assertEquals("R2C3", second.first { it.table != null }.table!!.rows[1][2].text)
        val chart = second.first { it.chart != null }.chart!!
        assertEquals(listOf("Q1", "Q2", "Q3"), chart.categories)
        assertEquals(listOf(3f, 5f, 8f), chart.series[0].values)
        assertNotNull(deck.slides[2].blocks.first().fillArgb)
    }

    @Test fun `an untouched file keeps every part`() {
        val before = ZipIo.read(original); val after = ZipIo.read(save("untouched", open()))
        assertEquals(before.keys, after.keys)
        for ((name, bytes) in before) if (name.startsWith("ppt/slides/slide") || name.startsWith("ppt/media") || name.startsWith("ppt/charts")) assertArrayEquals(name, bytes, after[name])
    }

    @Test fun `editing one slide keeps the pictures and the other slides`() {
        val deck = open()
        val changed = deck.edit(0) { s -> s.copy(blocks = s.blocks.map { b -> if (b.isPicture) b else b.copy(text = "New title\n\u2022 With a point", colorArgb = 0xFFAA2200.toInt(), align = SlideAlign.RIGHT) }) }
            .edit(1) { s -> s.copy(blocks = s.blocks.map { b -> if (b.isPicture) b.copy(x = .3f, y = .4f) else if (b.table != null) b.copy(table = b.table!!.copy(rows = b.table!!.rows.map { r -> r.map { c -> c.copy(text = c.text.lowercase()) } })) else b }) }
            .edit(2) { it.copy(notes = "Remember to smile", backgroundArgb = 0xFFEEF2DD.toInt()) }
        val again = open(save("edited", changed))
        assertEquals("New title\n\u2022 With a point", again.slides[0].blocks.first { !it.isPicture }.text)
        assertEquals(0xFFAA2200.toInt(), again.slides[0].blocks.first { !it.isPicture }.colorArgb)
        assertEquals(SlideAlign.RIGHT, again.slides[0].blocks.first { !it.isPicture }.align)
        assertEquals(3, again.slides[0].blocks.count { it.isPicture })
        val moved = again.slides[1].blocks.first { it.isPicture }
        assertEquals(.3f, moved.x, .002f); assertEquals(.4f, moved.y, .002f)
        assertEquals("r1c1", again.slides[1].blocks.first { it.table != null }.table!!.rows[0][0].text)
        assertEquals("Remember to smile", again.slides[2].notes)
        assertEquals(0xFFEEF2DD.toInt(), again.slides[2].backgroundArgb)
    }

    @Test fun `slides can be added copied moved and removed`() {
        val deck = open()
        val logo = deck.slides[0].blocks[2]
        val fresh = Slide(blocks = listOf(
            SlideBlock(text = "Added\n1. One\n2. Two", x = .1f, y = .1f, width = .5f, height = .3f, underline = true),
            logo.copy(id = "n1", sourceKey = null, x = .6f),
            SlideBlock(id = "n2", x = .1f, y = .5f, width = .4f, height = .3f, table = SlideTable(listOf(listOf(SlideTableCell("a"), SlideTableCell("b")), listOf(SlideTableCell("c"), SlideTableCell("d"))))),
            SlideBlock(id = "n3", x = .5f, y = .5f, width = .4f, height = .4f, chart = SlideChart(ChartKind.PIE, listOf("x", "y"), listOf(ChartSeries("s", listOf(1f, 2f))), palette = listOf(0xFF112233.toInt(), 0xFF445566.toInt()))),
            SlideBlock(id = "n4", x = .1f, y = .9f, width = .8f, height = 0f, shapeType = "line", strokeArgb = 0xFF333333.toInt(), strokeWidthPt = 3f),
        ), notes = "Hello")
        val copy = deck.slides[1].copy(id = "copy", blocks = deck.slides[1].blocks.map { it.copy(id = it.id + "c") })
        val again = open(save("rearranged", deck.copy(slides = listOf(fresh, deck.slides[1], copy, deck.slides[0]))))
        // One file for each kind of addition, so a file PowerPoint refuses points at its cause.
        fresh.blocks.forEachIndexed { i, b -> save("only-$i", deck.copy(slides = listOf(fresh.copy(blocks = listOf(b), notes = "")) + deck.slides)) }
        save("only-notes", deck.copy(slides = listOf(fresh.copy(blocks = emptyList())) + deck.slides))
        save("only-copy", deck.copy(slides = deck.slides + copy))
        for (kind in ChartKind.entries) save("chart-$kind", Deck("c", listOf(Slide(blocks = listOf(SlideBlock(x = .1f, y = .1f, width = .8f, height = .8f, chart = SlideChart(kind, listOf("Jan", "Feb", "Mar"), listOf(ChartSeries("A", listOf(3f, 5f, 4f), 0xFFB5482E.toInt()), ChartSeries("B", listOf(2f, 6f, 7f), 0xFF2F6B4F.toInt())), title = "Sales", palette = listOf(0xFFB5482E.toInt(), 0xFF2F6B4F.toInt(), 0xFFB06A10.toInt()))))))))
        assertEquals(4, again.slides.size)
        assertEquals("Added\n1. One\n2. Two", again.slides[0].blocks[0].text)
        assertTrue(again.slides[0].blocks[0].underline)
        assertTrue(again.slides[0].blocks[1].isPicture)
        assertEquals("d", again.slides[0].blocks[2].table!!.rows[1][1].text)
        assertEquals(ChartKind.PIE, again.slides[0].blocks[3].chart!!.kind)
        assertEquals("line", again.slides[0].blocks[4].shapeType)
        assertEquals("Hello", again.slides[0].notes)
        assertEquals(again.slides[1].blocks.size, again.slides[2].blocks.size)
        assertEquals(3, again.slides[3].blocks.count { it.isPicture })
    }

    @Test fun `shapes can be deleted reordered and duplicated`() {
        val deck = open()
        val b = deck.slides[0].blocks
        val again = open(save("shapes", deck.edit(0) { it.copy(blocks = listOf(b[2], b[0], b[2].copy(id = "d", x = .02f))) }.edit(1) { it.copy(blocks = it.blocks.filterNot { x -> x.isPicture }) }))
        assertEquals(listOf(true, false, true), again.slides[0].blocks.map { it.isPicture })
        assertEquals(.02f, again.slides[0].blocks[2].x, .002f)
        assertFalse(again.slides[1].blocks.any { it.isPicture })
    }

    @Test fun `new decks and odp files keep pictures`() {
        val media = mapOf("kite/logo.png" to open().let { d -> d.media.entries.first { it.key.endsWith("png") }.value })
        val deck = Deck("t", listOf(Slide(blocks = listOf(SlideBlock(text = "Hi", fontSizeSp = 30f), SlideBlock(id = "p", mediaPath = "kite/logo.png", x = .5f, y = .5f, width = .2f, height = .3f)), notes = "n")), media = media)
        for (ext in listOf("pptx", "odp")) {
            val again = engine.open(ext, if (ext == "pptx") save("new", deck) else engine.save(ext, deck))
            val picture = again.slides[0].blocks.first { it.isPicture }
            assertArrayEquals(media.values.first(), again.media[picture.mediaPath])
            assertEquals(.5f, picture.x, .002f); assertEquals(.3f, picture.height, .002f)
        }
    }
}
