package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.Limits
import com.kiteoffice.engine.office.xml.Document
import com.kiteoffice.engine.office.xml.Element
import com.kiteoffice.engine.office.xml.Node
import java.util.Locale

/**
 * Writes a deck as .pptx. A deck that was opened from a file is saved by changing that file's own parts: only shapes
 * the person edited are touched, so animations, SmartArt, videos, fonts and masters stay as they were.
 */
internal class PptxWriter(private val deck: Deck, blank: () -> Map<String, ByteArray>) {
    private val parts = LinkedHashMap(deck.source ?: blank())
    private val sourceReader = deck.source?.let(::PptxReader)
    private val types = parse("[Content_Types].xml")
    private val presentation = parse("ppt/presentation.xml")
    private val presRels = Rels("ppt/presentation.xml")
    private val w: Double
    private val h: Double
    private val placedMedia = HashMap<String, String>()
    private val layouts: Map<String, String>

    private inner class Rels(val part: String) {
        private val path = PartRels.pathFor(part)
        val list = PartRels.of(parts, part).list.toMutableList()
        fun add(type: String, target: String): String {
            list.firstOrNull { it.type.endsWith("/$type") && it.target == target && !it.external }?.let { return it.id }
            var n = list.size + 1
            while (list.any { it.id == "rId$n" }) n++
            list += PartRels.Rel("rId$n", "$REL/$type", target, false)
            return "rId$n"
        }
        fun ofType(type: String) = list.firstOrNull { it.type.endsWith("/$type") && !it.external }
        fun store() {
            parts[path] = buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="$PKG_REL">""")
                for (r in list) append("""<Relationship Id="${r.id}" Type="${escapeXml(r.type)}" Target="${if (r.external) escapeXml(r.target) else "/" + escapeXml(r.target)}"${if (r.external) " TargetMode=\"External\"" else ""}/>""")
                append("</Relationships>")
            }.toByteArray()
        }
    }

    init {
        if (deck.slides.isEmpty()) throw DocumentException("A presentation needs at least one slide")
        if (deck.slides.size > Limits.MAX_SLIDES) throw DocumentException("This presentation has too many slides")
        val size = presentation.documentElement.kid("sldSz")
        w = size?.attr("cx")?.toDoubleOrNull()?.takeIf { it > 1000 } ?: 12_192_000.0
        h = size?.attr("cy")?.toDoubleOrNull()?.takeIf { it > 1000 } ?: 6_858_000.0
        layouts = parts.keys.filter { it.matches(Regex("ppt/slideLayouts/[^/]+\\.xml")) }.sorted()
            .associateBy { SafeXml.parse(parts.getValue(it), "Damaged layout").documentElement.kid("cSld")?.attr("name").orEmpty() }
    }

    fun write(): ByteArray {
        val before = sourceReader?.slidePaths().orEmpty()
        val used = HashSet<String>()
        val finished = deck.slides.map { slide ->
            val origin = slide.sourcePath?.takeIf { it in before }
            val path = if (origin != null && used.add(origin)) origin else freePath("ppt/slides/slide", ".xml")
            if (origin != null) updateSlide(slide, origin, path) else newSlide(slide, path)
            path
        }
        // Rebuild the running order, keeping the ids of slides that were already there.
        val root = presentation.documentElement
        val oldIds = root.kid("sldIdLst")?.kids("sldId").orEmpty().associate { presRels.list.firstOrNull { r -> r.id == it.relId("id") }?.target to it.getAttribute("id") }
        var nextId = maxOf(255L, oldIds.values.mapNotNull { it.toLongOrNull() }.maxOrNull() ?: 255L)
        for (gone in before - finished.toSet()) removeSlide(gone)
        val ids = finished.joinToString("") { """<p:sldId id="${oldIds[it] ?: ++nextId}" r:id="${presRels.add("slide", it)}"/>""" }
        put(root, presentation.fragment("<p:sldIdLst>$ids</p:sldIdLst>"), listOf("sldMasterIdLst", "notesMasterIdLst", "handoutMasterIdLst", "sldIdLst", "sldSz", "notesSz"))
        if (finished != before) root.kid("extLst")?.kids()?.filter { it.deep("sectionLst").isNotEmpty() }?.forEach { it.parentNode!!.removeChild(it) }
        presRels.store()
        parts["ppt/presentation.xml"] = presentation.toBytes()
        parts["[Content_Types].xml"] = types.toBytes()
        return ZipIo.write(parts.entries.sortedBy { if (it.key == "[Content_Types].xml") 0 else 1 }.map { it.key to it.value })
    }

    private fun removeSlide(path: String) {
        val notes = PartRels.of(parts, path).ofType("notesSlide")
        for (p in listOfNotNull(path, notes)) {
            parts.remove(p); parts.remove(PartRels.pathFor(p))
            types.documentElement.kids("Override").filter { it.getAttribute("PartName") == "/$p" }.forEach { it.parentNode!!.removeChild(it) }
        }
        presRels.list.removeAll { it.target == path }
    }

    // ---- slides ----------------------------------------------------------------------------

    private fun newSlide(slide: Slide, path: String) {
        val rels = Rels(path)
        val layout = layouts[slide.layoutName] ?: layouts["Blank"] ?: layouts.values.lastOrNull()
        layout?.let { rels.add("slideLayout", it) }
        val doc = SafeXml.parse(
            """<p:sld xmlns:a="$DML" xmlns:r="$REL" xmlns:p="$PML"><p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/></p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>""".toByteArray(), "Internal slide",
        )
        // Slides pasted from elsewhere, or saved from another format, bring their fixed artwork with them.
        if (slide.underlay.isNotEmpty() || deck.source != null) doc.documentElement.setAttribute("showMasterSp", "0")
        setBackground(doc, slide, rels)
        val tree = doc.documentElement.at("cSld", "spTree")!!
        for (block in slide.underlay + slide.blocks) blockXml(block, nextShapeId(tree), rels)?.let { tree.appendChild(doc.fragment(it)) }
        if (slide.notes.isNotBlank()) setNotes(slide.notes, path, rels)
        finish(path, doc, rels)
    }

    private fun updateSlide(slide: Slide, origin: String, path: String) {
        val source = sourceReader!!.readSlide(origin) ?: return newSlide(slide.copy(sourcePath = null), path)
        val same = slide.blocks.size == source.shapes.size && slide.blocks.zip(source.shapes).all { (a, b) -> a.sameAs(b.block) }
        val sameBackground = slide.backgroundArgb == source.slide.backgroundArgb && slide.backgroundMedia == source.slide.backgroundMedia && slide.backgroundEndArgb == source.slide.backgroundEndArgb
        val sameNotes = slide.notes == source.slide.notes
        if (path == origin && same && sameBackground && sameNotes) return

        if (path != origin) sourceReader.let { deck.source!![PartRels.pathFor(origin)]?.let { parts[PartRels.pathFor(path)] = it } }
        // Relationship targets are read relative to the slide folder, which is the same for the copy.
        val rels = Rels(path)
        if (path != origin) {
            rels.list.removeAll { r -> listOf("notesSlide", "comments").any { r.type.endsWith("/$it") } }
            ownCopies(rels)
        }
        val doc = source.xml
        if (!sameBackground) setBackground(doc, slide, rels)
        if (!same) updateShapes(doc, source, slide, rels)
        if (path != origin && slide.notes.isNotBlank() || path == origin && !sameNotes) setNotes(slide.notes, path, rels)
        finish(path, doc, rels)
    }

    /** Charts and SmartArt belong to one slide only, so a duplicated slide gets its own. Pictures can be shared. */
    private fun ownCopies(rels: Rels) {
        rels.list.replaceAll { r ->
            if (r.external || r.target !in parts || SHARED.any { r.type.endsWith("/$it") }) return@replaceAll r
            val number = Regex("\\d*(\\.[^./]+)$").find(r.target) ?: return@replaceAll r
            val copy = freePath(r.target.substring(0, number.range.first), number.groupValues[1])
            parts[copy] = parts.getValue(r.target)
            types.documentElement.kids("Override").firstOrNull { it.getAttribute("PartName") == "/${r.target}" }?.let { override(copy, it.getAttribute("ContentType")) }
            if (PartRels.pathFor(r.target) in parts) {
                parts[PartRels.pathFor(copy)] = parts.getValue(PartRels.pathFor(r.target))
                Rels(copy).apply { ownCopies(this); store() }
            }
            r.copy(target = copy)
        }
    }

    private fun finish(path: String, doc: Document, rels: Rels) {
        parts[path] = doc.toBytes()
        rels.store()
        override(path, "application/vnd.openxmlformats-officedocument.presentationml.slide+xml")
    }

    private fun SlideBlock.sameAs(other: SlideBlock) = copy(id = other.id) == other

    private fun updateShapes(doc: Document, source: PptxReader.SourceSlide, slide: Slide, rels: Rels) {
        val tree = doc.documentElement.at("cSld", "spTree")!!
        val byKey = source.shapes.associateBy { it.block.sourceKey }
        val taken = HashSet<String>()
        val order = ArrayList<Element>()
        fun top(el: Element): Element { var n = el; while (n.parentNode !== tree) n = n.parentNode as Element; return n }
        for (block in slide.blocks) {
            val from = block.sourceKey?.let(byKey::get)
            if (from == null) {
                blockXml(block, nextShapeId(tree), rels)?.let { order += tree.appendChild(doc.fragment(it)) as Element }
                continue
            }
            if (taken.add(block.sourceKey!!)) {
                if (!block.sameAs(from.block)) change(doc, from.element, from.block, block, from.frame, rels)
                order += top(from.element)
            } else {
                val copy = from.element.cloneNode(true) as Element
                copy.kids().firstOrNull()?.kid("cNvPr")?.setAttribute("id", "${nextShapeId(tree)}")
                tree.appendChild(copy)
                change(doc, copy, from.block, block, PptxReader.Frame(), rels, forcePlace = true)
                order += copy
            }
        }
        val removed = source.shapes.filter { it.block.sourceKey !in taken }
        val timing = doc.documentElement.kid("timing")
        for (shape in removed) {
            val id = shape.element.kids().firstOrNull()?.kid("cNvPr")?.attr("id")
            if (timing != null && timing.parentNode != null && timing.deep("spTgt").any { it.attr("spid") == id }) doc.documentElement.removeChild(timing)
            var n: Node = shape.element
            // Take away a group or a compatibility wrapper once nothing is left inside it.
            while (n.parentNode !== tree) {
                val parent = n.parentNode as Element
                val alone = parent.localName in setOf("Fallback", "Choice", "AlternateContent") || parent.kids().count { it.localName in SHAPES } == 1
                if (!alone) break
                n = parent
            }
            n.parentNode?.removeChild(n)
        }
        val wanted = order.distinct().filter { it.parentNode === tree }
        val current = tree.kids().filter { it in wanted }
        if (wanted != current) {
            val ext = tree.kid("extLst")
            wanted.forEach { tree.insertBefore(it, ext) }
        }
    }

    private fun setBackground(doc: Document, slide: Slide, rels: Rels) {
        val cSld = doc.documentElement.kid("cSld")!!
        cSld.kid("bg")?.let { cSld.removeChild(it) }
        val media = slide.backgroundMedia?.let { place(it, rels) }
        val fill = when {
            media != null -> """<a:blipFill><a:blip r:embed="$media"/><a:stretch><a:fillRect/></a:stretch></a:blipFill>"""
            slide.backgroundEndArgb != null -> """<a:gradFill><a:gsLst><a:gs pos="0">${rgb(slide.backgroundArgb ?: -1)}</a:gs><a:gs pos="100000">${rgb(slide.backgroundEndArgb)}</a:gs></a:gsLst><a:lin ang="5400000" scaled="0"/></a:gradFill>"""
            else -> solid(slide.backgroundArgb ?: SlideThemes.themes.firstOrNull { it.name.equals(deck.themeName, true) }?.backgroundArgb ?: -1)
        }
        cSld.insertBefore(doc.fragment("<p:bg><p:bgPr>$fill<a:effectLst/></p:bgPr></p:bg>"), cSld.firstChild)
    }

    private fun setNotes(text: String, slidePath: String, rels: Rels) {
        val body = text.split('\n').joinToString("") { "<a:p>${if (it.isEmpty()) "" else "<a:r><a:rPr lang=\"en-US\"/><a:t>${escapeXml(it)}</a:t></a:r>"}</a:p>" }
        val existing = rels.ofType("notesSlide")?.target
        if (existing != null) {
            val doc = parse(existing)
            val shape = doc.documentElement.at("cSld", "spTree")?.kids("sp")?.firstOrNull { it.kids().firstOrNull()?.at("nvPr", "ph")?.attr("type") == "body" }
            if (shape != null) {
                shape.kid("txBody")?.let { old -> shape.replaceChild(doc.fragment("<p:txBody><a:bodyPr/><a:lstStyle/>$body</p:txBody>"), old) }
                parts[existing] = doc.toBytes()
                return
            }
        }
        val master = notesMaster()
        val path = freePath("ppt/notesSlides/notesSlide", ".xml")
        parts[path] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><p:notes xmlns:a="$DML" xmlns:r="$REL" xmlns:p="$PML"><p:cSld><p:spTree>$GROUP<p:sp><p:nvSpPr><p:cNvPr id="2" name="Slide image"/><p:cNvSpPr><a:spLocks noGrp="1" noRot="1" noChangeAspect="1"/></p:cNvSpPr><p:nvPr><p:ph type="sldImg"/></p:nvPr></p:nvSpPr><p:spPr/></p:sp><p:sp><p:nvSpPr><p:cNvPr id="3" name="Notes"/><p:cNvSpPr><a:spLocks noGrp="1"/></p:cNvSpPr><p:nvPr><p:ph type="body" idx="1"/></p:nvPr></p:nvSpPr><p:spPr/><p:txBody><a:bodyPr/><a:lstStyle/>$body</p:txBody></p:sp></p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:notes>""".toByteArray()
        override(path, "application/vnd.openxmlformats-officedocument.presentationml.notesSlide+xml")
        Rels(path).apply { add("notesMaster", master); add("slide", slidePath); store() }
        rels.add("notesSlide", path)
    }

    private fun notesMaster(): String {
        presRels.ofType("notesMaster")?.let { return it.target }
        val path = "ppt/notesMasters/notesMaster1.xml"
        fun shape(id: Int, name: String, ph: String, x: Long, y: Long, cx: Long, cy: Long, text: String) =
            """<p:sp><p:nvSpPr><p:cNvPr id="$id" name="$name"/><p:cNvSpPr><a:spLocks noGrp="1"/></p:cNvSpPr><p:nvPr><p:ph $ph/></p:nvPr></p:nvSpPr><p:spPr><a:xfrm><a:off x="$x" y="$y"/><a:ext cx="$cx" cy="$cy"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>$text</p:sp>"""
        parts[path] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><p:notesMaster xmlns:a="$DML" xmlns:r="$REL" xmlns:p="$PML"><p:cSld><p:bg><p:bgPr><a:solidFill><a:srgbClr val="FFFFFF"/></a:solidFill><a:effectLst/></p:bgPr></p:bg><p:spTree>$GROUP${shape(2, "Slide image", "type=\"sldImg\" idx=\"2\"", 685800, 1143000, 5486400, 3086100, "")}${shape(3, "Notes", "type=\"body\" sz=\"quarter\" idx=\"3\"", 685800, 4400550, 5486400, 3600450, "<p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang=\"en-US\"/><a:t>Notes</a:t></a:r></a:p></p:txBody>")}</p:spTree></p:cSld><p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/></p:notesMaster>""".toByteArray()
        val theme = freePath("ppt/theme/theme", ".xml")
        parts[theme] = parts.entries.first { it.key.startsWith("ppt/theme/theme") }.value
        override(path, "application/vnd.openxmlformats-officedocument.presentationml.notesMaster+xml")
        override(theme, "application/vnd.openxmlformats-officedocument.theme+xml")
        Rels(path).apply { add("theme", theme); store() }
        val id = presRels.add("notesMaster", path)
        put(presentation.documentElement, presentation.fragment("""<p:notesMasterIdLst><p:notesMasterId r:id="$id"/></p:notesMasterIdLst>"""), listOf("sldMasterIdLst", "notesMasterIdLst", "handoutMasterIdLst", "sldIdLst", "sldSz"))
        return path
    }

    // ---- changing a shape that came from the file ------------------------------------------

    private fun change(doc: Document, el: Element, old: SlideBlock, new: SlideBlock, frame: PptxReader.Frame, rels: Rels, forcePlace: Boolean = false) {
        val moved = old.x != new.x || old.y != new.y || old.width != new.width || old.height != new.height || old.rotation != new.rotation || old.flipH != new.flipH || old.flipV != new.flipV
        val graphic = el.localName == "graphicFrame"
        if (moved || forcePlace) {
            val x = (new.x * w - frame.dx) / frame.sx; val y = (new.y * h - frame.dy) / frame.sy
            val cx = new.width * w / frame.sx; val cy = new.height * h / frame.sy
            val tag = if (graphic) "p" else "a"
            val xfrm = doc.fragment("""<$tag:xfrm${orientation(new)}><a:off x="${x.toLong()}" y="${y.toLong()}"/><a:ext cx="${cx.toLong().coerceAtLeast(0)}" cy="${cy.toLong().coerceAtLeast(0)}"/></$tag:xfrm>""")
            if (graphic) el.replaceChild(xfrm, el.kid("xfrm")!!) else spPr(doc, el)?.let { put(it, xfrm, SP_PR) }
        }
        if (graphic) {
            if (new.table != null && new.table != old.table) changeTable(doc, el, old.table, new)
            if (new.chart != null && new.chart != old.chart) blockXml(new, el.kids().first().kid("cNvPr")?.attr("id")?.toIntOrNull() ?: 99, rels)?.let { el.parentNode!!.replaceChild(doc.fragment(it), el) }
            return
        }
        val sp = spPr(doc, el)
        if (sp != null) {
            if (new.shapeType != old.shapeType) {
                sp.kid("custGeom")?.let { sp.removeChild(it) }
                put(sp, doc.fragment("""<a:prstGeom prst="${escapeXml(new.shapeType)}"><a:avLst/></a:prstGeom>"""), SP_PR)
            }
            if (new.fillArgb != old.fillArgb && el.localName == "sp") {
                sp.kids().filter { it.localName in FILLS }.forEach { sp.removeChild(it) }
                put(sp, doc.fragment(new.fillArgb?.let(::solid) ?: "<a:noFill/>"), SP_PR)
            }
            if (new.strokeArgb != old.strokeArgb || new.strokeWidthPt != old.strokeWidthPt) {
                val ln = sp.kid("ln") ?: put(sp, doc.fragment("<a:ln/>"), SP_PR)
                ln.setAttribute("w", "${(new.strokeWidthPt * 12700).toLong()}")
                ln.kids().filter { it.localName in FILLS }.forEach { ln.removeChild(it) }
                ln.insertBefore(doc.fragment(new.strokeArgb?.let(::solid) ?: "<a:noFill/>"), ln.firstChild)
            }
        }
        val blip = el.kid("blipFill") ?: sp?.kid("blipFill")
        if (blip != null) {
            if (new.mediaPath != null && new.mediaPath != old.mediaPath) place(new.mediaPath, rels)?.let { id ->
                // The old picture's extension list may hold an SVG original that would still be shown instead.
                val tag = blip.kid("blip")!!
                tag.kid("extLst")?.let { tag.removeChild(it) }
                tag.setAttributeNS(REL, "r:embed", id)
            }
            if (new.crop != old.crop) {
                blip.kid("srcRect")?.let { blip.removeChild(it) }
                new.crop?.let { blip.insertBefore(doc.fragment(cropXml(it)), blip.kid("blip")!!.nextSibling) }
            }
        }
        if (el.localName == "sp") changeText(doc, el, old, new)
    }

    private fun spPr(doc: Document, el: Element): Element? = el.kid("spPr") ?: el.kids().firstOrNull()?.let { nv -> el.insertBefore(doc.fragment("<p:spPr/>"), nv.nextSibling) as Element }

    private fun changeText(doc: Document, el: Element, old: SlideBlock, new: SlideBlock) {
        val styled = old.copy(text = new.text, fontSizeSp = new.fontSizeSp, bold = new.bold, italic = new.italic, underline = new.underline, colorArgb = new.colorArgb, align = new.align, anchor = new.anchor)
        if (styled == old) return
        var body = el.kid("txBody")
        if (body == null) {
            if (new.text.isEmpty()) return
            body = el.appendChild(doc.fragment("""<p:txBody><a:bodyPr wrap="square"/><a:lstStyle/><a:p/></p:txBody>""")) as Element
        }
        if (new.text != old.text) changeLines(doc, body, old.text, new.text)
        if (new.anchor != old.anchor) body.kid("bodyPr")?.setAttribute("anchor", when (new.anchor) { SlideAnchor.MIDDLE -> "ctr"; SlideAnchor.BOTTOM -> "b"; else -> "t" })
        if (new.align != old.align) body.kids("p").forEach { p -> pPr(doc, p).setAttribute("algn", algn(new.align)) }
        val fresh = old.text.isEmpty()
        if (new.fontSizeSp != old.fontSizeSp) body.at("bodyPr", "normAutofit")?.removeAttribute("fontScale")
        val runs = body.kids("p").flatMap { p ->
            p.kids().filter { it.localName in setOf("r", "fld", "br") }.map { r -> r.kid("rPr") ?: r.insertBefore(doc.fragment("""<a:rPr lang="en-US"/>"""), r.firstChild) as Element } + listOfNotNull(p.kid("endParaRPr"))
        }
        for (r in runs) {
            if (fresh || new.fontSizeSp != old.fontSizeSp) r.setAttribute("sz", "${(new.fontSizeSp * 100).toInt()}")
            if (fresh || new.bold != old.bold) r.setAttribute("b", if (new.bold) "1" else "0")
            if (fresh || new.italic != old.italic) r.setAttribute("i", if (new.italic) "1" else "0")
            if (fresh || new.underline != old.underline) r.setAttribute("u", if (new.underline) "sng" else "none")
            if ((fresh || new.colorArgb != old.colorArgb) && new.colorArgb != null) {
                r.kids().filter { it.localName in FILLS }.forEach { r.removeChild(it) }
                r.insertBefore(doc.fragment(solid(new.colorArgb)), r.kids().firstOrNull { it.localName != "ln" })
            }
        }
    }

    /** Replaces only the lines that changed, so formatting inside the other paragraphs survives. */
    private fun changeLines(doc: Document, body: Element, before: String, after: String) {
        val old = before.split('\n'); val new = after.split('\n')
        val paragraphs = body.kids("p")
        var head = 0
        while (head < old.size && head < new.size && old[head] == new[head]) head++
        var tail = 0
        while (tail < old.size - head && tail < new.size - head && old[old.lastIndex - tail] == new[new.lastIndex - tail]) tail++
        val changed = paragraphs.subList(head.coerceAtMost(paragraphs.size), (old.size - tail).coerceIn(head.coerceAtMost(paragraphs.size), paragraphs.size)).toList()
        val following = paragraphs.getOrNull(old.size - tail)
        val fallbackIndex = (head - 1).coerceAtLeast(0)
        for (i in head until new.size - tail) {
            val index = if (i - head < changed.size) i else if (changed.isNotEmpty()) head + changed.lastIndex else fallbackIndex
            val template = paragraphs.getOrNull(index)
            val p = (template?.cloneNode(true) ?: doc.fragment("<a:p/>")) as Element
            val rPr = (p.kids("r") + p.kids("fld")).firstNotNullOfOrNull { it.kid("rPr") }?.cloneNode(true) as Element? ?: p.kid("endParaRPr")?.let { e ->
                (doc.fragment("<a:rPr/>")).also { r -> for (a in 0 until e.attributes.length) r.setAttribute(e.attributes.item(a).nodeName, e.attributes.item(a).nodeValue); e.kids().forEach { c -> r.appendChild(c.cloneNode(true)) } }
            }
            p.kids().filter { it.localName != "pPr" && it.localName != "endParaRPr" }.forEach { p.removeChild(it) }
            val wasMarked = old.getOrNull(index)?.let { MARK.containsMatchIn(it) } == true
            val mark = MARK.find(new[i])
            if (mark != null && !wasMarked) {
                val props = pPr(doc, p)
                props.kids().filter { it.localName in BULLETS }.forEach { props.removeChild(it) }
                props.setAttribute("marL", "285750"); props.setAttribute("indent", "-285750")
                val next = props.kids().firstOrNull { it.localName in setOf("tabLst", "defRPr", "extLst") }
                doc.fragment("<a:pPr>${bullet(mark.value, first = true)}</a:pPr>").kids().forEach { props.insertBefore(it, next) }
            } else if (mark == null && wasMarked && new[i].isNotBlank()) {
                val props = pPr(doc, p)
                props.kids().filter { it.localName in BULLETS }.forEach { props.removeChild(it) }
                props.setAttribute("marL", "0"); props.setAttribute("indent", "0")
                props.insertBefore(doc.fragment("<a:buNone/>"), props.kids().firstOrNull { it.localName in setOf("tabLst", "defRPr", "extLst") })
            }
            val content = if (mark != null) new[i].substring(mark.range.last + 1) else new[i]
            val end = p.kid("endParaRPr")
            content.split('\u000B').forEachIndexed { n, piece ->
                if (n > 0) p.insertBefore(doc.fragment("<a:br/>"), end)
                if (piece.isNotEmpty()) p.insertBefore(doc.fragment("<a:r><a:t>${escapeXml(piece)}</a:t></a:r>").also { r -> rPr?.let { r.insertBefore(it.cloneNode(true), r.firstChild) } }, end)
            }
            body.insertBefore(p, following)
        }
        changed.forEach { body.removeChild(it) }
        if (body.kid("p") == null) body.appendChild(doc.fragment("<a:p/>"))
    }

    private fun pPr(doc: Document, p: Element): Element = p.kid("pPr") ?: p.insertBefore(doc.fragment("<a:pPr/>"), p.firstChild) as Element

    private fun changeTable(doc: Document, frame: Element, old: SlideTable?, block: SlideBlock) {
        val new = block.table!!
        val data = frame.at("graphic", "graphicData") ?: return
        val tbl = data.kid("tbl") ?: return
        val sameShape = old != null && old.rows.map { it.size } == new.rows.map { it.size } && old.columnShares == new.columnShares && old.rowShares == new.rowShares
        if (!sameShape) { data.replaceChild(doc.fragment(tableXml(block)), tbl); return }
        tbl.kids("tr").forEachIndexed { r, tr ->
            tr.kids("tc").forEachIndexed { c, tc ->
                val a = old!!.rows[r][c]; val b = new.rows[r][c]
                if (a == b) return@forEachIndexed
                if (a.copy(text = b.text) == b) {
                    changeLines(doc, tc.kid("txBody") ?: return@forEachIndexed, a.text, b.text)
                } else tr.replaceChild(doc.fragment(cellXml(b)), tc)
            }
        }
    }

    // ---- new shapes ------------------------------------------------------------------------

    private fun blockXml(b: SlideBlock, id: Int, rels: Rels): String? {
        val x = (b.x * w).toLong(); val y = (b.y * h).toLong()
        val cx = (b.width * w).toLong().coerceAtLeast(0); val cy = (b.height * h).toLong().coerceAtLeast(0)
        val box = """<a:off x="$x" y="$y"/><a:ext cx="$cx" cy="$cy"/>"""
        val xfrm = "<a:xfrm${orientation(b)}>$box</a:xfrm>"
        val line = b.strokeArgb?.let { """<a:ln w="${(b.strokeWidthPt * 12700).toLong()}">${solid(it)}</a:ln>""" } ?: if (b.shapeType == "line") "" else "<a:ln><a:noFill/></a:ln>"
        fun frame(name: String, uri: String, inner: String) =
            """<p:graphicFrame><p:nvGraphicFramePr><p:cNvPr id="$id" name="$name $id"/><p:cNvGraphicFramePr/><p:nvPr/></p:nvGraphicFramePr><p:xfrm>$box</p:xfrm><a:graphic><a:graphicData uri="$uri">$inner</a:graphicData></a:graphic></p:graphicFrame>"""
        return when {
            b.table != null -> frame("Table", "http://schemas.openxmlformats.org/drawingml/2006/table", tableXml(b))
            b.chart != null -> {
                val path = freePath("ppt/charts/chart", ".xml")
                parts[path] = ChartXml.write(b.chart).toByteArray()
                override(path, "application/vnd.openxmlformats-officedocument.drawingml.chart+xml")
                frame("Chart", CHT, """<c:chart r:id="${rels.add("chart", path)}"/>""")
            }
            b.isPicture -> place(b.mediaPath!!, rels)?.let { rid ->
                """<p:pic><p:nvPicPr><p:cNvPr id="$id" name="Picture $id"/><p:cNvPicPr><a:picLocks noChangeAspect="1"/></p:cNvPicPr><p:nvPr/></p:nvPicPr><p:blipFill><a:blip r:embed="$rid"/>${b.crop?.let(::cropXml).orEmpty()}<a:stretch><a:fillRect/></a:stretch></p:blipFill><p:spPr>$xfrm<a:prstGeom prst="${escapeXml(b.shapeType)}">${adjustXml(b)}</a:prstGeom>$line</p:spPr></p:pic>"""
            }
            b.unsupported != null -> null
            b.shapeType == "line" -> """<p:cxnSp><p:nvCxnSpPr><p:cNvPr id="$id" name="Line $id"/><p:cNvCxnSpPr/><p:nvPr/></p:nvCxnSpPr><p:spPr>$xfrm<a:prstGeom prst="line"><a:avLst/></a:prstGeom>${line.ifEmpty { "<a:ln w=\"12700\">${solid(b.colorArgb ?: 0xFF1A1D16.toInt())}</a:ln>" }}</p:spPr></p:cxnSp>"""
            else -> {
                val picture = b.mediaPath?.let { place(it, rels) }
                val fill = if (picture != null) """<a:blipFill><a:blip r:embed="$picture"/>${b.crop?.let(::cropXml).orEmpty()}<a:stretch><a:fillRect/></a:stretch></a:blipFill>""" else b.fillArgb?.let(::solid) ?: "<a:noFill/>"
                val geom = if (b.outline.isEmpty()) """<a:prstGeom prst="${escapeXml(b.shapeType)}">${adjustXml(b)}</a:prstGeom>""" else outlineXml(b.outline)
                val ph = b.placeholderType?.takeIf { it in PLACEHOLDERS }?.let { """<p:ph type="$it"/>""" }.orEmpty()
                val anchor = when (b.anchor) { SlideAnchor.MIDDLE -> "ctr"; SlideAnchor.BOTTOM -> "b"; SlideAnchor.TOP -> "t"; SlideAnchor.AUTO -> if (b.centred()) "ctr" else "t" }
                """<p:sp><p:nvSpPr><p:cNvPr id="$id" name="${if (b.fillArgb == null) "Text" else "Shape"} $id"/><p:cNvSpPr${if (b.fillArgb == null && ph.isEmpty()) " txBox=\"1\"" else ""}/><p:nvPr>$ph</p:nvPr></p:nvSpPr><p:spPr>$xfrm$geom$fill$line</p:spPr><p:txBody><a:bodyPr wrap="square" lIns="91440" rIns="91440" tIns="45720" bIns="45720" anchor="$anchor"><a:noAutofit/></a:bodyPr><a:lstStyle/>${paragraphs(b)}</p:txBody></p:sp>"""
            }
        }
    }

    private fun SlideBlock.centred() = align == SlideAlign.CENTER || (align == SlideAlign.AUTO && (placeholderType == "ctrTitle" || (fillArgb != null && shapeType !in setOf("rect", "roundRect"))))

    private fun paragraphs(b: SlideBlock): String {
        val align = algn(if (b.align == SlideAlign.AUTO && b.centred()) SlideAlign.CENTER else b.align)
        val props = """lang="en-US" sz="${(b.fontSizeSp * 100).toInt()}" b="${if (b.bold) 1 else 0}" i="${if (b.italic) 1 else 0}" u="${if (b.underline) "sng" else "none"}""""
        val color = solid(b.colorArgb ?: 0xFF1A1D16.toInt())
        var numbering = false
        return b.text.split('\n').joinToString("") { line ->
            val mark = MARK.find(line)
            val numbered = mark?.value?.trim()?.firstOrNull()?.isDigit() == true
            val level = ((mark?.value?.takeWhile { it == ' ' }?.length ?: 0) / 4).coerceIn(0, 8)
            val pPr = if (mark == null) """<a:pPr marL="0" indent="0" algn="$align"><a:buNone/></a:pPr>""" else """<a:pPr marL="${285750L * (level + 1)}" lvl="$level" indent="-285750" algn="$align">${bullet(mark.value, !numbering)}</a:pPr>"""
            numbering = numbered
            val runs = line.substring(mark?.range?.last?.plus(1) ?: 0).split('\u000B').joinToString("<a:br/>") { if (it.isEmpty()) "" else "<a:r><a:rPr $props>$color</a:rPr><a:t>${escapeXml(it)}</a:t></a:r>" }
            "<a:p>$pPr$runs<a:endParaRPr $props>$color</a:endParaRPr></a:p>"
        }
    }

    private fun bullet(mark: String, first: Boolean): String {
        val n = mark.trim().trimEnd('.').toIntOrNull() ?: return """<a:buFont typeface="Arial"/><a:buChar char="&#8226;"/>"""
        return """<a:buFont typeface="+mj-lt"/><a:buAutoNum type="arabicPeriod"${if (first && n > 1) " startAt=\"$n\"" else ""}/>"""
    }

    private fun tableXml(b: SlideBlock): String {
        val t = b.table!!
        val columns = t.rows.maxOf { it.size }
        fun size(shares: List<Float>, i: Int, n: Int, total: Double) = ((shares.getOrNull(i) ?: (1f / n)) * total).toLong()
        return buildString {
            append("""<a:tbl><a:tblPr/><a:tblGrid>""")
            repeat(columns) { append("""<a:gridCol w="${size(t.columnShares, it, columns, b.width * w)}"/>""") }
            append("</a:tblGrid>")
            t.rows.forEachIndexed { r, row -> append("""<a:tr h="${size(t.rowShares, r, t.rows.size, b.height * h)}">"""); row.forEach { append(cellXml(it, t.borderArgb)) }; append("</a:tr>") }
            append("</a:tbl>")
        }
    }

    private fun cellXml(c: SlideTableCell, border: Int? = null): String {
        val span = (if (c.colSpan > 1) " gridSpan=\"${c.colSpan}\"" else "") + (if (c.rowSpan > 1) " rowSpan=\"${c.rowSpan}\"" else "") + (if (c.hidden) " hMerge=\"1\"" else "")
        val props = """lang="en-US" sz="${(c.fontSizeSp * 100).toInt()}" b="${if (c.bold) 1 else 0}""""
        val text = c.text.split('\n').joinToString("") { """<a:p><a:pPr algn="${algn(c.align)}"/>${if (it.isEmpty()) "" else "<a:r><a:rPr $props>${solid(c.colorArgb ?: 0xFF1A1D16.toInt())}</a:rPr><a:t>${escapeXml(it)}</a:t></a:r>"}<a:endParaRPr $props/></a:p>""" }
        val edge = solid(border ?: 0xFFBFBFBF.toInt())
        return """<a:tc$span><a:txBody><a:bodyPr/><a:lstStyle/>$text</a:txBody><a:tcPr anchor="ctr">${listOf("lnL", "lnR", "lnT", "lnB").joinToString("") { "<a:$it w=\"9525\">$edge</a:$it>" }}${c.fillArgb?.let(::solid) ?: "<a:noFill/>"}</a:tcPr></a:tc>"""
    }

    private fun outlineXml(ops: List<OutlineOp>): String = buildString {
        append("""<a:custGeom><a:avLst/><a:gdLst/><a:ahLst/><a:cxnLst/><a:rect l="0" t="0" r="r" b="b"/><a:pathLst><a:path w="100000" h="100000">""")
        for (op in ops) {
            val pts = op.points.chunked(2).joinToString("") { """<a:pt x="${(it[0] * 100000).toInt()}" y="${(it[1] * 100000).toInt()}"/>""" }
            append(when (op.op) { 'M' -> "<a:moveTo>$pts</a:moveTo>"; 'L' -> "<a:lnTo>$pts</a:lnTo>"; 'C' -> "<a:cubicBezTo>$pts</a:cubicBezTo>"; 'Q' -> "<a:quadBezTo>$pts</a:quadBezTo>"; else -> "<a:close/>" })
        }
        append("</a:path></a:pathLst></a:custGeom>")
    }

    // ---- package helpers -------------------------------------------------------------------

    /** Puts a picture in the package once and returns this part's relationship id for it. */
    private fun place(key: String, rels: Rels): String? {
        val path = placedMedia.getOrPut(key) {
            if (key in parts) return@getOrPut key
            val bytes = deck.media[key] ?: return null
            val ext = key.substringAfterLast('.', "png").lowercase(Locale.ROOT)
            freePath("ppt/media/image", ".$ext").also { path ->
                parts[path] = bytes
                val mime = MIME[ext] ?: "image/$ext"
                if (types.documentElement.kids("Default").none { it.getAttribute("Extension").equals(ext, true) }) {
                    val el = types.createElementNS(types.documentElement.namespaceURI, "Default")
                    el.setAttribute("Extension", ext); el.setAttribute("ContentType", mime)
                    types.documentElement.insertBefore(el, types.documentElement.firstChild)
                }
            }
        }
        return rels.add("image", path)
    }

    private fun override(path: String, type: String) {
        if (types.documentElement.kids("Override").any { it.getAttribute("PartName") == "/$path" }) return
        val el = types.createElementNS(types.documentElement.namespaceURI, "Override")
        el.setAttribute("PartName", "/$path"); el.setAttribute("ContentType", type)
        types.documentElement.appendChild(el)
    }

    private fun freePath(prefix: String, suffix: String): String {
        var n = 1
        // Numbers used in the opened file stay reserved, so a slide that is only moved never gets overwritten.
        while ("$prefix$n$suffix".let { it in parts || deck.source?.containsKey(it) == true }) n++
        return "$prefix$n$suffix"
    }

    private fun nextShapeId(tree: Element): Int = (tree.deep("cNvPr").maxOfOrNull { it.attr("id")?.toIntOrNull() ?: 0 } ?: 1) + 1
    private fun parse(path: String): Document = SafeXml.parse(parts[path] ?: throw DocumentException("This presentation is missing $path"), "The presentation XML is malformed")

    /** Inserts a child where the schema expects it, replacing one with the same name. */
    private fun put(parent: Element, child: Element, order: List<String>): Element {
        parent.kid(child.localName)?.let { parent.removeChild(it) }
        val rank = order.indexOf(child.localName)
        val next = parent.kids().firstOrNull { k -> order.indexOf(k.localName).let { it > rank || it < 0 } }
        return parent.insertBefore(child, next) as Element
    }

    private fun orientation(b: SlideBlock) = (if (b.rotation != 0f) " rot=\"${(b.rotation * 60000).toLong()}\"" else "") + (if (b.flipH) " flipH=\"1\"" else "") + (if (b.flipV) " flipV=\"1\"" else "")
    private fun rgb(argb: Int): String { val a = argb ushr 24; return if (a == 255) """<a:srgbClr val="${hexRgb(argb)}"/>""" else """<a:srgbClr val="${hexRgb(argb)}"><a:alpha val="${a * 100000 / 255}"/></a:srgbClr>""" }
    private fun solid(argb: Int) = "<a:solidFill>${rgb(argb)}</a:solidFill>"
    private fun cropXml(c: SlideCrop) = """<a:srcRect l="${(c.left * 100000).toInt()}" t="${(c.top * 100000).toInt()}" r="${(c.right * 100000).toInt()}" b="${(c.bottom * 100000).toInt()}"/>"""
    private fun adjustXml(b: SlideBlock) = b.adjust?.takeIf { b.shapeType == "roundRect" }?.let { """<a:avLst><a:gd name="adj" fmla="val ${(it * 100000).toInt()}"/></a:avLst>""" } ?: "<a:avLst/>"
    private fun algn(a: SlideAlign) = when (a) { SlideAlign.CENTER -> "ctr"; SlideAlign.RIGHT -> "r"; SlideAlign.JUSTIFY -> "just"; else -> "l" }

    companion object {
        /** A bullet or number typed at the start of a line, with four spaces for each level. */
        val MARK = Regex("^ *(?:\u2022|\\d{1,2}\\.) ")
        private const val GROUP = """<p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>"""
        private val SHAPES = setOf("sp", "pic", "cxnSp", "grpSp", "graphicFrame", "AlternateContent", "contentPart")
        private val SHARED = setOf("slideLayout", "slide", "image", "media", "video", "audio", "font", "theme")
        private val FILLS = setOf("noFill", "solidFill", "gradFill", "blipFill", "pattFill", "grpFill")
        private val BULLETS = setOf("buClrTx", "buClr", "buSzTx", "buSzPct", "buSzPts", "buFontTx", "buFont", "buNone", "buAutoNum", "buChar", "buBlip")
        private val SP_PR = listOf("xfrm", "custGeom", "prstGeom", "noFill", "solidFill", "gradFill", "blipFill", "pattFill", "grpFill", "ln", "effectLst", "effectDag", "scene3d", "sp3d", "extLst")
        private val PLACEHOLDERS = setOf("title", "ctrTitle", "subTitle", "body")
        private val MIME = mapOf("jpg" to "image/jpeg", "jpeg" to "image/jpeg", "png" to "image/png", "gif" to "image/gif", "webp" to "image/webp", "bmp" to "image/bmp", "svg" to "image/svg+xml", "emf" to "image/x-emf", "wmf" to "image/x-wmf")
    }
}
