package com.kiteoffice.engine.office

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Decks written here land in build/docs, where they can be opened in Word. */
class DocxTest {
    private val engine = WordEngine()
    private fun load(name: String) = javaClass.getResourceAsStream("/$name")!!.readBytes()
    private fun open(name: String) = engine.open("docx", load(name))
    private fun save(name: String, doc: WordDocument): WordDocument {
        val bytes = engine.save("docx", doc)
        File("build/docs").apply { mkdirs() }.resolve("$name.docx").writeBytes(bytes)
        return engine.open("docx", bytes)
    }
    private fun shape(d: WordDocument) = d.blocks.map { b -> when { b.imageId != null -> "[picture]"; b.note != null -> "[note ${b.note}]"; b.tableId != null -> "[table] ${b.text}"; else -> "${b.style} ${b.text}" } }
    private fun WordDocument.edit(text: String, change: (WordBlock) -> WordBlock) = copy(blocks = blocks.map { if (it.text == text) change(it) else it })
    private fun retext(text: String) = { b: WordBlock -> b.copy(runs = listOf(b.runs.first().copy(text = text))) }

    @Test fun `pictures in lines, in text and in tables are found with their size`() {
        val doc = open("pictures.docx")
        assertEquals(3, doc.images.size)
        assertEquals(2, doc.blocks.count { it.imageId != null })
        doc.images.forEach { assertNotNull(doc.bytesFor(it)); assertTrue(it.widthEmu!! > 0) }
        assertEquals(4 * 914_400L, doc.images[0].widthEmu)
        assertEquals(1, doc.tables.single().rows[0][1].imageIds.size)
        assertEquals("After the picture, with a logo inline: ", doc.blocks[doc.blocks.indexOfFirst { it.text.startsWith("After") }].text)
    }

    @Test fun `saving without changes keeps every part`() {
        for (name in listOf("pictures.docx", "word-made.docx")) {
            val doc = open(name)
            val saved = engine.save("docx", doc)
            val before = ZipIo.read(load(name)); val after = ZipIo.read(saved)
            assertEquals(before.keys, after.keys)
            for (part in before.keys - setOf("[Content_Types].xml", "word/document.xml", "word/_rels/document.xml.rels")) assertArrayEquals(part, before[part], after[part])
            // Word wants a line after a table that ends the document.
            assertEquals(shape(doc), shape(save("untouched-$name".removeSuffix(".docx"), doc)).let { if (it.last() == "BODY " && shape(doc).last() != "BODY ") it.dropLast(1) else it })
        }
    }

    @Test fun `a document made in Word is read in full`() {
        val doc = open("word-made.docx")
        val s = shape(doc)
        assertTrue(s.toString(), s.containsAll(listOf("TITLE Quarterly review", "HEADING_1 Where we stand", "NUMBERED First", "NUMBERED Second", "BULLET Dot one", "BODY Second page.", "[note Words in a box]", "[picture]")))
        assertEquals("a text box must not be read twice", 1, s.count { "Words in a box" in it })
        assertEquals("https://example.org/", doc.blocks.first { it.text.startsWith("Plain") }.runs.first { it.text == "web link" }.link)
        assertEquals(2, doc.tables.single().rows[0][0].span)
        assertNotNull(doc.tables.single().columnShares.takeIf { it.size == 3 })
        assertEquals("Confidential", doc.headerFooter.headerText)
        assertTrue(doc.headerFooter.hasPageNumbers)
    }

    @Test fun `edits change only what was edited`() {
        var doc = open("word-made.docx")
        val table = doc.tables.single()
        doc = doc.edit("Second", retext("Second, edited"))
            .edit("A paragraph with a floating picture.", retext("New words beside the same picture."))
            .edit("Dot two") { it.copy(style = BlockStyle.HEADING_2) }
            .edit("Where we stand") { it.copy(alignment = BlockAlignment.CENTER) }
        val plain = doc.blocks.first { it.text.startsWith("Plain") }
        doc = doc.edit(plain.text) { it.copy(runs = listOf(TextRun("Now: ", italic = true)) + it.runs) }
        val rows = table.rows.toMutableList()
        rows[1] = rows[1].mapIndexed { c, cell -> if (c == 1) cell.copy(runs = listOf(TextRun("changed"))) else cell }
        rows += List(3) { WordTableCell(runs = listOf(TextRun("new $it"))) }
        doc = doc.copy(tables = listOf(table.copy(rows = rows)))
        val back = save("edited", doc)
        assertEquals(shape(doc).filterNot { it.startsWith("[table]") }, shape(back).filterNot { it.startsWith("[table]") })
        assertEquals("changed", back.tables.single().rows[1][1].text)
        assertEquals("new 2", back.tables.single().rows[3][2].text)
        assertTrue(back.blocks.first { it.text.startsWith("Now") }.runs.any { it.extra?.contains("smallCaps") == true })
        assertEquals("https://example.org/", back.blocks.first { it.text.startsWith("Now") }.runs.first { it.text == "web link" }.link)
        val xml = ZipIo.read(engine.save("docx", doc)).getValue("word/document.xml").decodeToString()
        assertTrue("footnote", "footnoteReference" in xml); assertTrue("text box", "Words in a box" in xml); assertTrue("table style", "tblStyle" in xml)
    }

    @Test fun `pictures can be added, resized, moved and deleted`() {
        var doc = open("pictures.docx")
        val photo = doc.images[0]; val logo = load("pictures.docx").let { ZipIo.read(it).getValue("word/media/image2.png") }
        val added = WordImageMeta(targetPath = "word/media/kite-1.png", contentType = "image/png", description = "A logo", widthEmu = 914_400, heightEmu = 914_400)
        doc = doc.copy(images = doc.images.map { if (it.id == photo.id) it.copy(widthEmu = photo.widthEmu!! / 2, heightEmu = photo.heightEmu!! / 2) else it } + added, embeddedMedia = doc.embeddedMedia + ("word/media/kite-1.png" to logo))
        doc = doc.copy(blocks = doc.blocks + WordBlock(imageId = added.id, alignment = BlockAlignment.CENTER) + WordBlock(runs = listOf(TextRun("The end"))))
        var back = save("picture-added", doc)
        assertEquals(4, back.images.size)
        assertEquals(photo.widthEmu!! / 2, back.images[0].widthEmu)
        assertEquals("A logo", back.images.last().description)
        // Moving the photo to the end keeps it.
        val moved = doc.blocks.first { it.imageId == photo.id }
        back = save("picture-moved", doc.copy(blocks = doc.blocks - moved + moved))
        assertEquals("[picture]", shape(back).last { it != "BODY " })
        // Deleting it removes its bytes from the file too.
        val gone = doc.copy(blocks = doc.blocks - moved)
        assertEquals(3, save("picture-deleted", gone).images.size)
        assertFalse("word/media/image1.jpg" in ZipIo.read(engine.save("docx", gone)))
    }

    @Test fun `turned pictures stay turned`() {
        val logo = ZipIo.read(load("pictures.docx")).getValue("word/media/image2.png")
        var doc = open("pictures.docx")
        val added = WordImageMeta(targetPath = "word/media/kite-1.png", contentType = "image/png", widthEmu = 1_828_800, heightEmu = 914_400, rotation = 90f)
        doc = doc.copy(images = doc.images.mapIndexed { i, it -> if (i == 0) it.copy(rotation = 30f) else it } + added, embeddedMedia = doc.embeddedMedia + ("word/media/kite-1.png" to logo), blocks = doc.blocks + WordBlock(imageId = added.id))
        var back = save("turned", doc)
        assertEquals(listOf(30f, 90f), back.images.map { it.rotation }.filter { it != 0f })
        assertEquals(1_828_800L, back.images.last().widthEmu)
        back = save("turned-back", back.copy(images = back.images.mapIndexed { i, it -> if (i == 0) it.copy(rotation = 0f) else it.copy(rotation = 300f) }))
        assertEquals(0f, back.images[0].rotation); assertEquals(300f, back.images.last().rotation)
    }

    @Test fun `new documents have lists, links, tables, pictures and headers`() {
        val logo = ZipIo.read(load("pictures.docx")).getValue("word/media/image2.png")
        val img = WordImageMeta(targetPath = "word/media/logo.png", contentType = "image/png", widthEmu = 1_000_000, heightEmu = 1_000_000, crop = SlideCrop(left = .25f))
        val table = WordTable(rows = List(2) { r -> List(2) { c -> WordTableCell(listOf(TextRun("$r$c", bold = r == 0)), fillArgb = if (r == 0) 0xFFEDEBE6.toInt() else null) } }, columnShares = listOf(1f, 3f))
        fun p(style: BlockStyle, text: String, indent: Int = 0) = WordBlock(style = style, runs = listOf(TextRun(text)), indent = indent)
        val doc = WordDocument(
            "New", listOf(
                p(BlockStyle.TITLE, "New document"), p(BlockStyle.NUMBERED, "One"), p(BlockStyle.NUMBERED, "Two"), p(BlockStyle.NUMBERED, "Two a", 1), p(BlockStyle.BODY, "Between"), p(BlockStyle.NUMBERED, "One again"),
                p(BlockStyle.BULLET, "Dot"), p(BlockStyle.QUOTE, "Said"), WordBlock(runs = listOf(TextRun("See "), TextRun("the site", link = "https://example.org/a?b=1&c=2"), TextRun(" H"), TextRun("2", script = TextScript.SUBSCRIPT), TextRun("O", strike = true, highlightArgb = 0xFFABCDEF.toInt()))),
                WordBlock(tableId = table.id), WordBlock(runs = listOf(TextRun(PAGE_BREAK_TEXT))), WordBlock(imageId = img.id),
            ),
            tables = listOf(table), images = listOf(img), embeddedMedia = mapOf("word/media/logo.png" to logo), headerFooter = WordHeaderFooterMeta("Top", "Bottom", true), pageWidthTwips = 11906, pageHeightTwips = 16838, marginTwips = 1000,
        )
        val back = save("new", doc)
        assertEquals(shape(doc).filterNot { it.startsWith("[table]") }, shape(back).filterNot { it.startsWith("[table]") || it == "BODY " })
        assertEquals(1, back.blocks.first { it.text == "Two a" }.indent)
        assertEquals("https://example.org/a?b=1&c=2", back.blocks.first { it.text.startsWith("See") }.runs[1].link)
        assertEquals(0xFFABCDEF.toInt(), back.blocks.first { it.text.startsWith("See") }.runs.last().highlightArgb)
        assertEquals(.25f, back.images.single().crop!!.left, .001f)
        assertEquals(WordHeaderFooterMeta("Top", "Bottom", true), back.headerFooter)
        assertEquals(1000, back.marginTwips)
        val xml = ZipIo.read(engine.save("docx", doc)).getValue("word/document.xml").decodeToString()
        assertEquals("each numbered list counts for itself", 3, Regex("w:numId w:val=\"(\\d+)\"").findAll(xml).map { it.groupValues[1] }.toSet().size)
        // A second save of the reopened file must not grow it.
        assertEquals(shape(back), shape(save("new-again", back)))
        for (ext in listOf("odt", "rtf", "md", "txt")) assertTrue(engine.save(ext, doc).isNotEmpty())
        val odt = engine.open("odt", engine.save("odt", doc))
        assertEquals(1, odt.images.size); assertArrayEquals(logo, odt.bytesFor(odt.images.single()))
    }
}
