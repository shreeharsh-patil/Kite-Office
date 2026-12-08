package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.Limits
import com.kiteoffice.engine.office.xml.Document
import com.kiteoffice.engine.office.xml.Element
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

/**
 * Reads .pptx the way PowerPoint lays it out: a shape takes whatever it does not state itself from its layout
 * placeholder, then the master, then the theme.
 */
internal class PptxReader(private val zip: Map<String, ByteArray>) {
    /** Maps a coordinate inside nested groups to the slide: slide = scale * value + shift. */
    data class Frame(val sx: Double = 1.0, val dx: Double = 0.0, val sy: Double = 1.0, val dy: Double = 0.0)
    class SourceShape(val block: SlideBlock, val element: Element, val frame: Frame)
    class SourceSlide(val slide: Slide, val xml: Document, val shapes: List<SourceShape>)

    private val media = LinkedHashMap<String, ByteArray>()
    private val themes = HashMap<String, Theme>()
    private val parts = HashMap<String, Document?>()

    val presentation: Document = doc("ppt/presentation.xml") ?: throw DocumentException("This is not a PowerPoint file: ppt/presentation.xml is missing")
    val presRels = PartRels.of(zip, "ppt/presentation.xml")
    val cx: Double
    val cy: Double

    private class Theme(val name: String?, val colors: Map<String, Int>)
    private class Context(val layout: Document?, val layoutRels: PartRels?, val master: Document?, val masterRels: PartRels?, val theme: Theme, val map: Map<String, String>)

    init {
        val size = presentation.documentElement.kid("sldSz")
        cx = size?.attr("cx")?.toDoubleOrNull()?.takeIf { it > 1000 } ?: 12_192_000.0
        cy = size?.attr("cy")?.toDoubleOrNull()?.takeIf { it > 1000 } ?: 6_858_000.0
    }

    fun read(): Deck {
        val slides = slidePaths().take(Limits.MAX_SLIDES).mapNotNull { path -> readSlide(path)?.slide }
        val masterTheme = presRels.ofType("slideMaster")?.let { PartRels.of(zip, it).ofType("theme") } ?: presRels.ofType("theme")
        return Deck(
            title = "Untitled",
            slides = slides.ifEmpty { listOf(Slide(blocks = listOf(SlideBlock(text = "Untitled", x = .1f, y = .35f, width = .8f, height = .25f, fontSizeSp = 36f, bold = true)))) },
            themeName = masterTheme?.let { theme(it).name },
            media = media,
            widthPt = (cx / 12700).toFloat(),
            heightPt = (cy / 12700).toFloat(),
            source = zip.takeIf { slides.isNotEmpty() },
        )
    }

    fun slidePaths(): List<String> =
        presentation.documentElement.kid("sldIdLst")?.kids("sldId").orEmpty().mapNotNull { presRels.target(it.relId("id")) }.filter { it in zip }

    fun readSlide(path: String): SourceSlide? {
        val xml = zip[path]?.let { SafeXml.parse(it, "A slide in this presentation is damaged") } ?: return null
        val rels = PartRels.of(zip, path)
        val layoutPath = rels.ofType("slideLayout")
        val layout = layoutPath?.let(::doc)
        val layoutRels = layoutPath?.let { PartRels.of(zip, it) }
        val masterPath = layoutRels?.ofType("slideMaster")
        val master = masterPath?.let(::doc)
        val masterRels = masterPath?.let { PartRels.of(zip, it) }
        val themePath = masterRels?.ofType("theme") ?: "ppt/theme/theme1.xml"
        val override = xml.documentElement.at("clrMapOvr", "overrideClrMapping") ?: layout?.documentElement?.at("clrMapOvr", "overrideClrMapping")
        val clrMap = (override ?: master?.documentElement?.kid("clrMap"))?.attributes?.let { a -> (0 until a.length).associate { a.item(it).nodeName to a.item(it).nodeValue } }.orEmpty()
        val ctx = Context(layout, layoutRels, master, masterRels, theme(themePath), clrMap)

        val shapes = ArrayList<SourceShape>()
        xml.documentElement.at("cSld", "spTree")?.let { walk(it, rels, ctx, Frame(), shapes, decorationOnly = false) }
        val underlay = ArrayList<SourceShape>()
        val showLayout = xml.documentElement.attr("showMasterSp") !in setOf("0", "false")
        val showMaster = showLayout && layout?.documentElement?.attr("showMasterSp") !in setOf("0", "false")
        if (showMaster && master != null && masterRels != null) master.documentElement.at("cSld", "spTree")?.let { walk(it, masterRels, ctx, Frame(), underlay, decorationOnly = true) }
        if (showLayout && layout != null && layoutRels != null) layout.documentElement.at("cSld", "spTree")?.let { walk(it, layoutRels, ctx, Frame(), underlay, decorationOnly = true) }

        var bgColor: Int? = null
        var bgEnd: Int? = null
        var bgMedia: String? = null
        for ((part, partRels) in listOf(xml to rels, layout to layoutRels, master to masterRels)) {
            val bg = part?.documentElement?.at("cSld", "bg") ?: continue
            val props = bg.kid("bgPr")
            val fill = props?.kids()?.firstOrNull { it.localName.endsWith("Fill") }
            when (fill?.localName) {
                "solidFill" -> bgColor = color(fill, ctx)
                "gradFill" -> fill.at("gsLst")?.kids("gs").orEmpty().mapNotNull { color(it, ctx) }.let { bgColor = it.firstOrNull(); bgEnd = it.lastOrNull() }
                "blipFill" -> bgMedia = blipPath(fill, partRels)
                else -> bg.kid("bgRef")?.let { bgColor = color(it, ctx) }
            }
            break
        }
        val notes = rels.ofType("notesSlide")?.let(::doc)?.let(::notesText).orEmpty()
        val slide = Slide(
            blocks = shapes.map { it.block },
            backgroundArgb = bgColor ?: 0xFFFFFFFF.toInt(),
            notes = notes,
            layoutName = layout?.documentElement?.kid("cSld")?.attr("name")?.takeIf { it.isNotBlank() } ?: "Blank",
            underlay = underlay.map { it.block.copy(sourceKey = null) },
            backgroundMedia = bgMedia,
            backgroundEndArgb = bgEnd.takeIf { it != bgColor },
            sourcePath = path,
        )
        return SourceSlide(slide, xml, shapes)
    }

    // ---- shapes ----------------------------------------------------------------------------

    private fun walk(parent: Element, rels: PartRels, ctx: Context, frame: Frame, out: MutableList<SourceShape>, decorationOnly: Boolean) {
        for (el in parent.kids()) {
            if (el.kids().firstOrNull()?.kid("cNvPr")?.attr("hidden") in setOf("1", "true")) continue
            when (el.localName) {
                "sp", "cxnSp" -> if (!decorationOnly || placeholder(el) == null) add(shape(el, rels, ctx, frame, out.size), el, frame, out)
                "pic" -> if (!decorationOnly || placeholder(el) == null) add(picture(el, rels, ctx, frame, out.size), el, frame, out)
                "graphicFrame" -> if (!decorationOnly) add(graphic(el, rels, ctx, frame, out.size), el, frame, out)
                "grpSp" -> walk(el, rels, ctx, inside(el, frame), out, decorationOnly)
                "AlternateContent" -> (el.kid("Fallback")?.takeIf { it.kids().isNotEmpty() } ?: el.kid("Choice"))?.let { walk(it, rels, ctx, frame, out, decorationOnly) }
            }
        }
    }

    private fun add(block: SlideBlock?, el: Element, frame: Frame, out: MutableList<SourceShape>) {
        // The key is the position in reading order, which is the same each time the same file is read.
        if (block != null) out += SourceShape(block.copy(sourceKey = "s${out.size}"), el, frame)
    }

    private fun inside(group: Element, f: Frame): Frame {
        val x = group.at("grpSpPr", "xfrm") ?: return f
        fun v(child: String, attr: String) = x.kid(child)?.attr(attr)?.toDoubleOrNull() ?: 0.0
        val kx = v("chExt", "cx").let { if (it > 0) v("ext", "cx") / it else 1.0 }
        val ky = v("chExt", "cy").let { if (it > 0) v("ext", "cy") / it else 1.0 }
        return Frame(f.sx * kx, f.sx * (v("off", "x") - v("chOff", "x") * kx) + f.dx, f.sy * ky, f.sy * (v("off", "y") - v("chOff", "y") * ky) + f.dy)
    }

    private fun placeholder(el: Element): Element? = el.kids().firstOrNull()?.at("nvPr", "ph")

    private fun matching(ph: Element, part: Document?, byIndex: Boolean): Element? {
        val tree = part?.documentElement?.at("cSld", "spTree") ?: return null
        val candidates = tree.kids("sp").mapNotNull { sp -> placeholder(sp)?.let { it to sp } }
        val type = ph.attr("type") ?: "obj"
        if (byIndex) ph.attr("idx")?.let { idx -> candidates.firstOrNull { it.first.attr("idx") == idx }?.let { return it.second } }
        fun family(t: String) = when (t) { "title", "ctrTitle" -> "title"; "dt", "ftr", "sldNum" -> t; else -> "body" }
        return (candidates.firstOrNull { (it.first.attr("type") ?: "obj") == type } ?: candidates.firstOrNull { family(it.first.attr("type") ?: "obj") == family(type) })?.second
    }

    private fun place(block: SlideBlock, xfrm: Element?, f: Frame): SlideBlock? {
        val off = xfrm?.kid("off") ?: return null
        val ext = xfrm.kid("ext") ?: return null
        val x = f.sx * (off.attr("x")?.toDoubleOrNull() ?: 0.0) + f.dx
        val y = f.sy * (off.attr("y")?.toDoubleOrNull() ?: 0.0) + f.dy
        val w = f.sx * (ext.attr("cx")?.toDoubleOrNull() ?: 0.0)
        val h = f.sy * (ext.attr("cy")?.toDoubleOrNull() ?: 0.0)
        return block.copy(
            x = (x / cx).toFloat(), y = (y / cy).toFloat(), width = (w / cx).toFloat(), height = (h / cy).toFloat(),
            rotation = (xfrm.attr("rot")?.toFloatOrNull() ?: 0f) / 60000f,
            flipH = xfrm.attr("flipH") in setOf("1", "true"), flipV = xfrm.attr("flipV") in setOf("1", "true"),
        )
    }

    private fun shape(el: Element, rels: PartRels, ctx: Context, frame: Frame, order: Int): SlideBlock? {
        val ph = placeholder(el)
        val onLayout = ph?.let { matching(it, ctx.layout, byIndex = true) }
        val onMaster = ph?.let { p -> matching(onLayout?.let(::placeholder) ?: p, ctx.master, byIndex = false) }
        val sources = listOfNotNull(el, onLayout, onMaster)
        val type = ph?.attr("type") ?: if (ph != null) "body" else null
        val body = el.kid("txBody")
        val text = body?.let { readText(it, el, onLayout, onMaster, ctx, type) }
        // Footers, dates and slide numbers count only when the slide really has them.
        if (ph != null && (text == null || text.text.isBlank()) && type !in setOf("title", "ctrTitle", "subTitle", "body", "obj")) return null

        var fill: Int? = null
        var picture: String? = null
        var crop: SlideCrop? = null
        var decided = false
        for (src in sources) {
            val spPr = src.kid("spPr") ?: continue
            val f = spPr.kids().firstOrNull { it.localName.endsWith("Fill") && it.localName != "effectFill" } ?: continue
            decided = true
            when (f.localName) {
                "solidFill" -> fill = color(f, ctx)
                "gradFill" -> fill = f.kid("gsLst")?.kids("gs").orEmpty().mapNotNull { color(it, ctx) }.let { c -> if (c.isEmpty()) null else blend(c.first(), c.last()) }
                "pattFill" -> fill = f.kid("fgClr")?.let { color(it, ctx) }
                "blipFill" -> { picture = blipPath(f, rels); crop = cropOf(f) }
            }
            break
        }
        val style = el.kid("style")
        if (!decided) style?.kid("fillRef")?.takeIf { (it.attr("idx")?.toIntOrNull() ?: 0) > 0 }?.let { fill = color(it, ctx) }
        val ln = sources.firstNotNullOfOrNull { it.at("spPr", "ln") }
        val lineColor = when {
            ln?.kid("noFill") != null -> null
            ln?.kid("solidFill") != null -> color(ln.kid("solidFill")!!, ctx)
            else -> style?.kid("lnRef")?.takeIf { (it.attr("idx")?.toIntOrNull() ?: 0) > 0 }?.let { color(it, ctx) }
        }
        val geometry = sources.firstNotNullOfOrNull { s -> s.at("spPr")?.let { p -> p.kid("prstGeom") ?: p.kid("custGeom") } }
        val preset = if (el.localName == "cxnSp") "line" else geometry?.attr("prst") ?: "rect"
        val outline = geometry?.takeIf { it.localName == "custGeom" }?.let(::outline).orEmpty()
        val block = SlideBlock(
            text = text?.text.orEmpty(),
            fontSizeSp = text?.size ?: 18f,
            bold = text?.bold ?: false,
            italic = text?.italic ?: false,
            underline = text?.underline ?: false,
            colorArgb = text?.color ?: style?.kid("fontRef")?.let { color(it, ctx) } ?: scheme("tx1", ctx),
            align = text?.align ?: SlideAlign.AUTO,
            anchor = text?.anchor ?: SlideAnchor.AUTO,
            shapeType = if (preset in setOf("straightConnector1", "bentConnector3", "curvedConnector3")) "line" else preset,
            fillArgb = fill,
            strokeArgb = lineColor,
            strokeWidthPt = (ln?.attr("w")?.toFloatOrNull() ?: 9525f) / 12700f,
            mediaPath = picture,
            crop = crop,
            outline = outline,
            adjust = adjustOf(geometry),
            placeholderType = type,
        )
        val xfrm = sources.firstNotNullOfOrNull { it.at("spPr", "xfrm")?.takeIf { x -> x.kid("off") != null } }
        val inherited = el.at("spPr", "xfrm", "off") == null
        return place(block, xfrm, if (inherited) Frame() else frame) ?: block.copy(x = .08f, y = (.1f + order * .14f).coerceAtMost(.8f), width = .84f, height = .16f)
    }

    private fun picture(el: Element, rels: PartRels, ctx: Context, frame: Frame, order: Int): SlideBlock? {
        val fill = el.kid("blipFill")
        val path = fill?.let { blipPath(it, rels) }
        val clip = el.at("nvPicPr", "nvPr")?.kids()?.any { it.localName in setOf("videoFile", "audioFile", "wavAudioFile") } == true
        val ln = el.at("spPr", "ln")
        val block = SlideBlock(
            text = "", mediaPath = path, crop = fill?.let(::cropOf),
            shapeType = el.at("spPr", "prstGeom")?.attr("prst") ?: "rect",
            adjust = adjustOf(el.at("spPr", "prstGeom")),
            strokeArgb = ln?.kid("solidFill")?.let { color(it, ctx) }, strokeWidthPt = (ln?.attr("w")?.toFloatOrNull() ?: 9525f) / 12700f,
            unsupported = if (clip) "Video or sound" else if (path == null) "Linked picture" else null,
        )
        val ph = placeholder(el)
        val xfrm = el.at("spPr", "xfrm") ?: ph?.let { matching(it, ctx.layout, true)?.at("spPr", "xfrm") }
        return place(block, xfrm, frame) ?: block.copy(x = .2f, y = .2f + order * .01f, width = .5f, height = .5f)
    }

    private fun graphic(el: Element, rels: PartRels, ctx: Context, frame: Frame, order: Int): SlideBlock? {
        val data = el.at("graphic", "graphicData") ?: return null
        val table = data.kid("tbl")
        val chartPath = data.kid("chart")?.relId("id")?.let(rels::target)
        val base = when {
            table != null -> SlideBlock(table = readTable(table, ctx))
            chartPath != null -> doc(chartPath)?.let { ChartXml.read(it, (1..6).mapNotNull { n -> scheme("accent$n", ctx) }) { e -> color(e, ctx) } }?.let { SlideBlock(chart = it) } ?: SlideBlock(unsupported = "Chart")
            data.attr("uri").orEmpty().endsWith("/diagram") -> SlideBlock(unsupported = "SmartArt")
            else -> data.deep("pic").firstOrNull()?.kid("blipFill")?.let { blipPath(it, rels) }?.let { SlideBlock(mediaPath = it) } ?: SlideBlock(unsupported = "Embedded object")
        }
        return place(base, el.kid("xfrm"), frame) ?: base.copy(x = .1f, y = .2f + order * .01f, width = .8f, height = .5f)
    }

    private fun blipPath(fill: Element, rels: PartRels?): String? {
        val path = rels?.target(fill.kid("blip")?.relId("embed")) ?: return null
        val bytes = zip[path] ?: return null
        media[path] = bytes
        return path
    }

    private fun adjustOf(geometry: Element?): Float? = geometry?.kid("avLst")?.kids("gd")?.firstOrNull()?.attr("fmla")?.removePrefix("val ")?.toFloatOrNull()?.div(100000f)

    private fun cropOf(fill: Element): SlideCrop? {
        val r = fill.kid("srcRect") ?: return null
        fun v(n: String) = ((r.attr(n)?.toFloatOrNull() ?: 0f) / 100000f).coerceIn(0f, .98f)
        return SlideCrop(v("l"), v("t"), v("r"), v("b")).takeIf { it != SlideCrop() }
    }

    private fun outline(geom: Element): List<OutlineOp> = buildList {
        for (path in geom.kid("pathLst")?.kids("path").orEmpty()) {
            val w = path.attr("w")?.toFloatOrNull()?.takeIf { it > 0 } ?: continue
            val h = path.attr("h")?.toFloatOrNull()?.takeIf { it > 0 } ?: continue
            var lx = 0f; var ly = 0f
            for (cmd in path.kids()) {
                // A guide name instead of a number cannot be resolved here, so the preset box is used for the shape.
                val pts = cmd.kids("pt").flatMap { listOf(it.attr("x")?.toFloatOrNull() ?: return emptyList(), it.attr("y")?.toFloatOrNull() ?: return emptyList()) }
                val norm = pts.mapIndexed { i, v -> if (i % 2 == 0) v / w else v / h }
                when (cmd.localName) {
                    "moveTo" -> add(OutlineOp('M', norm))
                    "lnTo" -> add(OutlineOp('L', norm))
                    "cubicBezTo" -> if (norm.size == 6) add(OutlineOp('C', norm))
                    "quadBezTo" -> if (norm.size == 4) add(OutlineOp('Q', norm))
                    "close" -> add(OutlineOp('Z'))
                    "arcTo" -> {
                        val rx = cmd.attr("wR")?.toFloatOrNull() ?: return emptyList()
                        val ry = cmd.attr("hR")?.toFloatOrNull() ?: return emptyList()
                        val start = (cmd.attr("stAng")?.toDoubleOrNull() ?: 0.0) / 60000 * Math.PI / 180
                        val sweep = (cmd.attr("swAng")?.toDoubleOrNull() ?: 0.0) / 60000 * Math.PI / 180
                        val mx = lx - rx * cos(start); val my = ly - ry * sin(start)
                        for (i in 1..12) {
                            val a = start + sweep * i / 12
                            val px = (mx + rx * cos(a)).toFloat(); val py = (my + ry * sin(a)).toFloat()
                            add(OutlineOp('L', listOf(px / w, py / h)))
                            if (i == 12) { lx = px; ly = py }
                        }
                    }
                }
                if (pts.size >= 2) { lx = pts[pts.size - 2]; ly = pts.last() }
            }
        }
    }

    // ---- text ------------------------------------------------------------------------------

    private class TextInfo(val text: String, val size: Float, val bold: Boolean, val italic: Boolean, val underline: Boolean, val color: Int?, val align: SlideAlign, val anchor: SlideAnchor)

    private fun readText(body: Element, el: Element, onLayout: Element?, onMaster: Element?, ctx: Context, type: String?): TextInfo {
        val styles = ctx.master?.documentElement?.kid("txStyles")
        val chain = listOfNotNull(
            body.kid("lstStyle"), onLayout?.at("txBody", "lstStyle"), onMaster?.at("txBody", "lstStyle"),
            when (type) { "title", "ctrTitle" -> styles?.kid("titleStyle"); null, "dt", "ftr", "sldNum" -> styles?.kid("otherStyle"); else -> styles?.kid("bodyStyle") },
            presentation.documentElement.kid("defaultTextStyle"),
        )
        fun levels(level: Int) = chain.mapNotNull { it.kid("lvl${level + 1}pPr") }
        val counters = IntArray(9)
        val lines = body.kids("p").map { p ->
            val pPr = p.kid("pPr")
            val level = (pPr?.attr("lvl")?.toIntOrNull() ?: 0).coerceIn(0, 8)
            val content = p.kids().joinToString("") { when (it.localName) { "r", "fld" -> it.kid("t")?.textContent.orEmpty(); "br" -> "\u000B"; else -> "" } }
            val bullet = (listOfNotNull(pPr) + levels(level)).firstNotNullOfOrNull { s -> s.kids().firstOrNull { it.localName in setOf("buNone", "buChar", "buAutoNum", "buBlip") } }
            for (i in level + 1..8) counters[i] = 0
            val mark = when {
                content.isBlank() -> ""
                bullet?.localName == "buAutoNum" -> {
                    if (counters[level] == 0) counters[level] = (bullet.attr("startAt")?.toIntOrNull() ?: 1) - 1
                    "${++counters[level]}. "
                }
                bullet?.localName == "buChar" || bullet?.localName == "buBlip" -> "\u2022 "
                else -> ""
            }
            if (mark.isEmpty() || bullet?.localName != "buAutoNum") counters[level] = 0
            (if (mark.isEmpty()) "" else "    ".repeat(level)) + mark + content
        }
        val first = body.kids("p").firstOrNull { p -> p.kids("r").isNotEmpty() || p.kids("fld").isNotEmpty() } ?: body.kids("p").firstOrNull()
        val level = (first?.at("pPr")?.attr("lvl")?.toIntOrNull() ?: 0).coerceIn(0, 8)
        val run = (first?.kids("r").orEmpty() + first?.kids("fld").orEmpty()).firstOrNull()?.kid("rPr") ?: first?.kid("endParaRPr")
        val props = listOfNotNull(run, first?.at("pPr", "defRPr")) + levels(level).mapNotNull { it.kid("defRPr") }
        fun flag(name: String) = props.firstNotNullOfOrNull { it.attr(name) }
        val bodies = listOfNotNull(body, onLayout?.kid("txBody"), onMaster?.kid("txBody")).mapNotNull { it.kid("bodyPr") }
        val shrink = body.at("bodyPr", "normAutofit")?.attr("fontScale")?.toFloatOrNull()?.div(100000f) ?: 1f
        val align = (listOfNotNull(first?.kid("pPr")) + levels(level)).firstNotNullOfOrNull { it.attr("algn") }
        return TextInfo(
            text = lines.joinToString("\n").trimEnd(),
            size = ((flag("sz")?.toFloatOrNull() ?: 1800f) / 100f * shrink).coerceIn(4f, 400f),
            bold = flag("b") in setOf("1", "true"),
            italic = flag("i") in setOf("1", "true"),
            underline = (flag("u") ?: "none") != "none",
            // A shape's own style colour outranks the inherited default, so that step is left to the caller.
            color = props.firstOrNull { it.kid("solidFill") != null && (el.kid("style") == null || it === run) }?.let { color(it.kid("solidFill")!!, ctx) },
            align = when (align) { "ctr" -> SlideAlign.CENTER; "r" -> SlideAlign.RIGHT; "just", "dist" -> SlideAlign.JUSTIFY; else -> SlideAlign.LEFT },
            anchor = when (bodies.firstNotNullOfOrNull { it.attr("anchor") }) { "ctr" -> SlideAnchor.MIDDLE; "b" -> SlideAnchor.BOTTOM; else -> SlideAnchor.TOP },
        )
    }

    private fun notesText(notes: Document): String = notes.documentElement.at("cSld", "spTree")?.kids("sp").orEmpty()
        .filter { placeholder(it)?.attr("type") !in setOf("sldImg", "sldNum", "hdr", "ftr", "dt") }
        .map { sp -> sp.kid("txBody")?.kids("p").orEmpty().joinToString("\n") { p -> p.deep("t").joinToString("") { it.textContent } }.trim() }
        .filter { it.isNotEmpty() }.joinToString("\n")

    // ---- tables and charts -----------------------------------------------------------------

    private fun readTable(tbl: Element, ctx: Context): SlideTable {
        val cols = tbl.kid("tblGrid")?.kids("gridCol").orEmpty().map { it.attr("w")?.toFloatOrNull() ?: 1f }
        val styled = tbl.kid("tblPr")?.kid("tableStyleId") != null
        val header = tbl.kid("tblPr")?.attr("firstRow") in setOf("1", "true")
        val banded = tbl.kid("tblPr")?.attr("bandRow") in setOf("1", "true")
        val accent = scheme("accent1", ctx) ?: 0xFF4472C4.toInt()
        val rows = tbl.kids("tr")
        return SlideTable(
            rows = rows.mapIndexed { r, tr ->
                tr.kids("tc").map { tc ->
                    val tcPr = tc.kid("tcPr")
                    val rPr = tc.deep("rPr").firstOrNull()
                    val own = tcPr?.kid("solidFill")?.let { color(it, ctx) }
                    // Without the full table style catalogue, follow the default look: accent header and light bands.
                    val fallback = if (!styled || tcPr?.kid("noFill") != null) null else if (header && r == 0) accent else if (banded) mix(accent, -1, if (r % 2 == 1) .72f else .86f) else null
                    SlideTableCell(
                        text = tc.kid("txBody")?.kids("p").orEmpty().joinToString("\n") { p -> p.deep("t").joinToString("") { it.textContent } },
                        fillArgb = own ?: fallback,
                        colorArgb = rPr?.kid("solidFill")?.let { color(it, ctx) } ?: if (styled && header && r == 0) scheme("bg1", ctx) else scheme("tx1", ctx),
                        bold = rPr?.attr("b") in setOf("1", "true") || (styled && header && r == 0 && rPr?.attr("b") == null),
                        fontSizeSp = rPr?.attr("sz")?.toFloatOrNull()?.div(100f) ?: 18f,
                        align = when (tc.deep("pPr").firstOrNull()?.attr("algn")) { "ctr" -> SlideAlign.CENTER; "r" -> SlideAlign.RIGHT; else -> SlideAlign.LEFT },
                        colSpan = tc.attr("gridSpan")?.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                        rowSpan = tc.attr("rowSpan")?.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                        hidden = tc.attr("hMerge") in setOf("1", "true") || tc.attr("vMerge") in setOf("1", "true"),
                    )
                }
            },
            columnShares = shares(cols),
            rowShares = shares(rows.map { it.attr("h")?.toFloatOrNull() ?: 1f }),
            borderArgb = if (styled) scheme("bg1", ctx) else null,
        )
    }

    private fun shares(values: List<Float>): List<Float> = values.sum().let { t -> if (t <= 0f) emptyList() else values.map { it / t } }

    // ---- colours ---------------------------------------------------------------------------

    private fun theme(path: String): Theme = themes.getOrPut(path) {
        val root = doc(path)?.documentElement
        val colors = root?.at("themeElements", "clrScheme")?.kids().orEmpty().mapNotNull { c -> c.kids().firstOrNull()?.let { v -> (v.attr("lastClr") ?: v.attr("val"))?.toIntOrNull(16)?.let { c.localName to (it or 0xFF000000.toInt()) } } }.toMap()
        Theme(root?.attr("name")?.takeIf { it.isNotBlank() }, colors)
    }

    private fun scheme(name: String, ctx: Context): Int? {
        val mapped = ctx.map[name] ?: when (name) { "tx1" -> "dk1"; "bg1" -> "lt1"; "tx2" -> "dk2"; "bg2" -> "lt2"; else -> name }
        return ctx.theme.colors[mapped]
    }

    private fun color(holder: Element, ctx: Context): Int? = DmlColors.resolve(holder) { scheme(it, ctx) }
    private fun mix(a: Int, b: Int, t: Float) = DmlColors.mix(a, b, t)
    private fun blend(a: Int, b: Int) = DmlColors.blend(a, b)

    private fun doc(path: String): Document? = parts.getOrPut(path) { zip[path]?.let { SafeXml.parse(it, "The presentation XML is malformed") } }

}
