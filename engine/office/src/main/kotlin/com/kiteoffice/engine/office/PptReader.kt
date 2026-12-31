package com.kiteoffice.engine.office

import com.kiteoffice.core.document.Limits

/** PowerPoint 97-2003: the text of each slide, roughly where it stood. Pictures, shapes, themes and notes are not read. */
internal class PptReader(private val file: CompoundFile, private val title: String) {
    private class Head(val version: Int, val instance: Int, val type: Int, val at: Int, val length: Int) {
        val end get() = at + length
    }
    /** Text kept in the document's outline for one slide, with what kind of text it is. */
    private class Outline(val kind: Int, var text: String = "")
    private class Listed(val persist: Int, val texts: MutableList<Outline> = ArrayList())
    private class Box(val left: Float, val top: Float, val right: Float, val bottom: Float)
    /** Maps the coordinates inside a group to those of the slide. */
    private class Frame(val from: Box, val to: Box) {
        fun map(b: Box): Box {
            val sx = (to.right - to.left) / (from.right - from.left).let { if (it == 0f) 1f else it }
            val sy = (to.bottom - to.top) / (from.bottom - from.top).let { if (it == 0f) 1f else it }
            return Box(to.left + (b.left - from.left) * sx, to.top + (b.top - from.top) * sy, to.left + (b.right - from.left) * sx, to.top + (b.bottom - from.top) * sy)
        }
    }
    private class Text(val kind: Int, val text: String, val box: Box?)

    private lateinit var data: ByteArray
    private var records = 0
    private var characters = 0
    private var truncated = false

    fun read(): Read<Deck> = guarded {
        data = file.stream("PowerPoint Document") ?: throw damaged()
        val user = file.stream("Current User") ?: throw damaged()
        if (user.size < 20) throw damaged()
        val token = u32(user, 12)
        if (token == 0xF3D1C4DF.toInt()) throw LegacyOffice.protectedFile()

        // Each save adds a table of where things now are; the newest one wins.
        val where = HashMap<Int, Int>()
        var edit = u32(user, 16)
        var documentId = -1
        val seen = HashSet<Int>()
        while (edit != 0 && seen.add(edit) && seen.size <= 1000) {
            val atom = head(edit, data.size) ?: throw damaged()
            if (atom.type != USER_EDIT || atom.length < 28) throw damaged()
            if (atom.length >= 32 && documentId < 0 && u32(data, atom.at + 28) != 0) throw LegacyOffice.protectedFile()
            if (documentId < 0) documentId = u32(data, atom.at + 16)
            directory(u32(data, atom.at + 12), where)
            edit = u32(data, atom.at + 8)
        }
        val document = where[documentId]?.let { head(it, data.size) }?.takeIf { it.type == DOCUMENT } ?: throw damaged()

        var width = 5760f
        var height = 4320f
        val listed = ArrayList<Listed>()
        for (child in children(document)) {
            if (child.type == DOCUMENT_ATOM && child.length >= 8) {
                width = u32(data, child.at).toFloat().takeIf { it in 500f..100_000f } ?: width
                height = u32(data, child.at + 4).toFloat().takeIf { it in 500f..100_000f } ?: height
            }
            // Instance 0 lists the slides; the others list masters and notes.
            if (child.type == SLIDE_LIST && child.instance == 0) {
                var kind = 4
                var current: Outline? = null
                for (item in children(child)) when (item.type) {
                    SLIDE_PERSIST -> if (item.length >= 4) { listed += Listed(u32(data, item.at)); current = null; kind = 4 }
                    TEXT_HEADER -> { kind = u32(data, item.at); current = Outline(kind).also { listed.lastOrNull()?.texts?.add(it) } }
                    TEXT_CHARS, TEXT_BYTES -> current?.text = text(item)
                }
            }
        }

        val theme = SlideThemes.themes.first()
        if (listed.size > Limits.MAX_SLIDES) truncated = true
        val slides = listed.take(Limits.MAX_SLIDES).map { entry ->
            val found = ArrayList<Text>()
            where[entry.persist]?.let { head(it, data.size) }?.takeIf { it.type == SLIDE }?.let { walk(it, entry, null, found, 0) }
            // Outline text that no shape pointed at is still the slide's text.
            if (found.isEmpty()) entry.texts.filter { it.text.isNotBlank() }.forEach { found += Text(it.kind, it.text, null) }
            slide(found.filter { it.text.isNotBlank() }, width, height, theme)
        }.ifEmpty { listOf(Slide(backgroundArgb = theme.backgroundArgb)) }
        Read(Deck(title = title, slides = slides, themeName = theme.name, widthPt = width / 8f, heightPt = height / 8f), truncated)
    }

    private fun slide(texts: List<Text>, width: Float, height: Float, theme: SlideThemes.Theme): Slide {
        // Text with no known place is stacked down the slide.
        val loose = texts.count { it.box == null && !isTitle(it.kind) }
        var next = 0
        val blocks = texts.map { t ->
            val heading = isTitle(t.kind)
            val box = t.box
            val x: Float; val y: Float; val w: Float; val h: Float
            if (box != null) {
                x = (box.left / width).coerceIn(0f, 0.95f)
                y = (box.top / height).coerceIn(0f, 0.95f)
                w = ((box.right - box.left) / width).coerceIn(0.05f, 1f - x)
                h = ((box.bottom - box.top) / height).coerceIn(0.05f, 1f - y)
            } else if (heading) {
                x = 0.08f; y = 0.08f; w = 0.84f; h = 0.16f
            } else {
                x = 0.08f; w = 0.84f; h = 0.66f / loose.coerceAtLeast(1); y = 0.28f + h * next++
            }
            val size = fit(t.text, w * width / 8f, h * height / 8f, if (heading) 36f else 20f)
            SlideBlock(
                text = t.text, x = x, y = y, width = w, height = h, fontSizeSp = size, bold = heading,
                colorArgb = if (heading) theme.titleColorArgb else theme.bodyColorArgb,
                placeholderType = if (heading) "title" else null,
                align = if (t.kind == 5 || t.kind == 6) SlideAlign.CENTER else SlideAlign.AUTO,
            )
        }
        return Slide(blocks = blocks, backgroundArgb = theme.backgroundArgb, layoutName = "Blank")
    }

    private fun isTitle(kind: Int) = kind == 0 || kind == 6

    /** Lowers the size until the words are likely to fit their box. */
    private fun fit(text: String, width: Float, height: Float, start: Float): Float {
        var size = start
        val lines = text.split('\n')
        while (size > 8f && lines.sumOf { (it.length * size * 0.52f / width.coerceAtLeast(1f)).toInt() + 1 } * size * 1.25f > height) size -= 2f
        return size
    }

    private fun head(at: Int, limit: Int): Head? {
        if (at < 0 || at > limit - 8) return null
        if (++records > MAX_RECORDS) throw damaged()
        val options = u16(data, at)
        val length = u32(data, at + 4)
        if (length < 0 || length > limit - at - 8) throw damaged()
        return Head(options and 0x0F, options shr 4, u16(data, at + 2), at + 8, length)
    }

    private fun children(parent: Head): Sequence<Head> = generateSequence(head(parent.at, parent.end)) { head(it.end, parent.end) }

    private fun directory(at: Int, where: HashMap<Int, Int>) {
        val atom = head(at, data.size) ?: throw damaged()
        if (atom.type != PERSIST_DIRECTORY) throw damaged()
        var p = atom.at
        while (p + 4 <= atom.end) {
            val entry = u32(data, p)
            val first = entry and 0xFFFFF
            val count = entry ushr 20
            p += 4
            for (i in 0 until count) {
                if (p + 4 > atom.end) return
                where.putIfAbsent(first + i, u32(data, p))
                p += 4
            }
        }
    }

    private fun text(atom: Head): String {
        val length = minOf(atom.length, (MAX_CHARS - characters) * 2).coerceAtLeast(0)
        if (length < atom.length) truncated = true
        val raw = if (atom.type == TEXT_CHARS) String(data, atom.at, length and 1.inv(), Charsets.UTF_16LE) else String(data, atom.at, length, Charsets.ISO_8859_1)
        characters += raw.length
        // A carriage return ends a paragraph and a vertical tab a line.
        return xmlSafe(raw.replace('\r', '\n').replace('\u000B', '\n')).trimEnd('\n')
    }

    private fun walk(parent: Head, entry: Listed, frame: ((Box) -> Box)?, found: MutableList<Text>, depth: Int) {
        if (depth > 24) throw damaged()
        for (child in children(parent)) {
            when {
                child.type == GROUP -> walk(child, entry, group(child, frame) ?: frame, found, depth + 1)
                child.type == SHAPE -> shape(child, entry, frame, found)
                child.version == 15 -> walk(child, entry, frame, found, depth + 1)
            }
        }
    }

    /** The first shape of a group says which coordinates its members use and where the group stands. */
    private fun group(parent: Head, outer: ((Box) -> Box)?): ((Box) -> Box)? {
        val own = children(parent).firstOrNull { it.type == SHAPE } ?: return null
        var inside: Box? = null
        var placed: Box? = null
        for (item in children(own)) when (item.type) {
            GROUP_BOUNDS -> if (item.length >= 16) inside = corners(item.at)
            CLIENT_ANCHOR -> placed = anchor(item)
            CHILD_ANCHOR -> if (item.length >= 16) placed = corners(item.at).let { outer?.invoke(it) ?: it }
        }
        val frame = Frame(inside ?: return null, placed ?: return null)
        return { frame.map(it) }
    }

    private fun corners(at: Int) = Box(u32(data, at).toFloat(), u32(data, at + 4).toFloat(), u32(data, at + 8).toFloat(), u32(data, at + 12).toFloat())

    /** Written as top, left, right, bottom, in two or four bytes each. */
    private fun anchor(item: Head): Box? {
        val wide = item.length >= 16
        if (!wide && item.length < 8) return null
        fun n(i: Int): Float = if (wide) u32(data, item.at + i * 4).toFloat() else u16(data, item.at + i * 2).toShort().toFloat()
        return Box(n(1), n(0), n(2), n(3))
    }

    private fun shape(shape: Head, entry: Listed, frame: ((Box) -> Box)?, found: MutableList<Text>) {
        var box: Box? = null
        var kind = 4
        var words: String? = null
        for (item in children(shape)) when (item.type) {
            CLIENT_ANCHOR -> box = anchor(item)
            CHILD_ANCHOR -> if (item.length >= 16) box = corners(item.at).let { frame?.invoke(it) ?: it }
            CLIENT_TEXTBOX -> for (atom in children(item)) when (atom.type) {
                TEXT_HEADER -> if (atom.length >= 4) kind = u32(data, atom.at)
                TEXT_CHARS, TEXT_BYTES -> words = words.orEmpty() + text(atom)
                OUTLINE_REF -> if (atom.length >= 4) entry.texts.getOrNull(u32(data, atom.at))?.let { kind = it.kind; words = it.text }
            }
        }
        val value = words ?: return
        if (found.size < 400) found += Text(kind, value, box) else truncated = true
    }

    private companion object {
        const val DOCUMENT = 1000
        const val DOCUMENT_ATOM = 1001
        const val SLIDE = 1006
        const val SLIDE_PERSIST = 1011
        const val OUTLINE_REF = 3998
        const val TEXT_HEADER = 3999
        const val TEXT_CHARS = 4000
        const val TEXT_BYTES = 4008
        const val SLIDE_LIST = 4080
        const val USER_EDIT = 4085
        const val PERSIST_DIRECTORY = 6002
        const val GROUP = 0xF003
        const val SHAPE = 0xF004
        const val GROUP_BOUNDS = 0xF009
        const val CLIENT_TEXTBOX = 0xF00D
        const val CHILD_ANCHOR = 0xF00F
        const val CLIENT_ANCHOR = 0xF010

        const val MAX_RECORDS = 500_000
        const val MAX_CHARS = 1_000_000
    }
}
