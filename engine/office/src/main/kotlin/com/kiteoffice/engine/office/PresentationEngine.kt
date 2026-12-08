package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentEngine
import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.core.document.EngineCapability
import com.kiteoffice.core.document.Limits
import com.kiteoffice.engine.office.xml.Element
import java.nio.charset.StandardCharsets
import java.util.Locale

class PresentationEngine : DocumentEngine<Deck> {
    override val name = "Kite native slide engine"

    override fun capabilities() = listOf(
        EngineCapability("pptx", true, true, "text, pictures, shapes, tables, charts, backgrounds and speaker notes; anything Kite cannot edit, such as animations and SmartArt, stays in the file"),
        EngineCapability("odp", true, true, "text, pictures, shapes, backgrounds and speaker notes; tables, charts and animations are left out on save"),
    )

    override fun create(kind: DocumentKind, title: String): Deck {
        val theme = SlideThemes.themes.first()
        return Deck(
            title = title,
            themeName = theme.name,
            slides = listOf(
                Slide(
                    backgroundArgb = theme.backgroundArgb,
                    layoutName = "Title",
                    blocks = listOf(
                        SlideBlock(text = title, x = 0.08f, y = 0.24f, width = 0.84f, height = 0.25f, fontSizeSp = 54f, bold = true, colorArgb = theme.titleColorArgb, placeholderType = "ctrTitle"),
                        SlideBlock(text = "", x = 0.08f, y = 0.52f, width = 0.84f, height = 0.16f, fontSizeSp = 26f, colorArgb = theme.bodyColorArgb, placeholderType = "subTitle"),
                    ),
                ),
            ),
        )
    }

    override fun open(extension: String, bytes: ByteArray): Deck = when (extension.lowercase(Locale.ROOT)) {
        "pptx" -> readPptx(bytes)
        "odp" -> readOdp(bytes)
        "ppt" -> throw DocumentException("Legacy binary .ppt is not supported. Convert it to .pptx in PowerPoint or LibreOffice, then import it.")
        else -> throw DocumentException("Unsupported presentation format: .$extension")
    }

    override fun save(extension: String, document: Deck): ByteArray = when (extension.lowercase(Locale.ROOT)) {
        "pptx" -> writePptx(document)
        "odp" -> writeOdp(document)
        else -> throw DocumentException("Unsupported presentation export: .$extension")
    }

    // ---- PPTX reader ----------------------------------------------------------------------
    private fun readPptx(bytes: ByteArray): Deck = PptxReader(ZipIo.read(bytes)).read()

    // ---- PPTX writer ----------------------------------------------------------------------
    private fun writePptx(deck: Deck): ByteArray = PptxWriter(deck) { blankPackage(deck) }.write()

    /** The master, theme and layouts for a deck that did not come from a .pptx file. */
    private fun blankPackage(deck: Deck): Map<String, ByteArray> {
        val parts = LinkedHashMap<String, ByteArray>()
        val overrides = StringBuilder()
        fun relationships(inner: String) = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="$PKG_REL_NS">$inner</Relationships>""".toUtf8()
        fun relation(id: Int, type: String, target: String) = """<Relationship Id="rId$id" Type="$OFFICE_REL_NS/$type" Target="$target"/>"""
        val names = (listOf("Blank") + deck.slides.map { it.layoutName.ifBlank { "Blank" } }).distinct()
        val masterRels = StringBuilder()
        val layoutIds = StringBuilder()
        names.forEachIndexed { i, name ->
            val n = i + 1
            parts["ppt/slideLayouts/slideLayout$n.xml"] = slideLayout(name).toUtf8()
            parts["ppt/slideLayouts/_rels/slideLayout$n.xml.rels"] = relationships(relation(1, "slideMaster", "../slideMasters/slideMaster1.xml"))
            overrides.append("""<Override PartName="/ppt/slideLayouts/slideLayout$n.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>""")
            masterRels.append(relation(n, "slideLayout", "../slideLayouts/slideLayout$n.xml"))
            layoutIds.append("""<p:sldLayoutId id="${2147483648L + n}" r:id="rId$n"/>""")
        }
        masterRels.append(relation(names.size + 1, "theme", "../theme/theme1.xml"))
        parts["[Content_Types].xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/><Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/><Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>$overrides</Types>""".toUtf8()
        parts["_rels/.rels"] = relationships(relation(1, "officeDocument", "ppt/presentation.xml"))
        parts["ppt/presentation.xml"] = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><p:presentation xmlns:a="$A_NS" xmlns:r="$OFFICE_REL_NS" xmlns:p="$P_NS" saveSubsetFonts="1"><p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rId1"/></p:sldMasterIdLst><p:sldSz cx="${(deck.widthPt * 12700).toLong()}" cy="${(deck.heightPt * 12700).toLong()}"/><p:notesSz cx="6858000" cy="9144000"/><p:defaultTextStyle><a:defPPr><a:defRPr lang="en-US"/></a:defPPr></p:defaultTextStyle></p:presentation>""".toUtf8()
        parts["ppt/_rels/presentation.xml.rels"] = relationships(relation(1, "slideMaster", "slideMasters/slideMaster1.xml") + relation(2, "theme", "theme/theme1.xml"))
        parts["ppt/slideMasters/slideMaster1.xml"] = slideMaster(layoutIds.toString()).toUtf8()
        parts["ppt/slideMasters/_rels/slideMaster1.xml.rels"] = relationships(masterRels.toString())
        parts["ppt/theme/theme1.xml"] = themeXml(deck.themeName).toUtf8()
        return parts
    }

    private fun slideMaster(layoutIdList: String): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><p:sldMaster xmlns:a="$A_NS" xmlns:r="$OFFICE_REL_NS" xmlns:p="$P_NS"><p:cSld><p:bg><p:bgRef idx="1001"><a:schemeClr val="bg1"/></p:bgRef></p:bg><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr></p:spTree></p:cSld><p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/><p:sldLayoutIdLst>$layoutIdList</p:sldLayoutIdLst><p:txStyles><p:titleStyle><a:lvl1pPr algn="l"><a:defRPr sz="3600" b="1"><a:solidFill><a:schemeClr val="tx1"/></a:solidFill><a:latin typeface="+mj-lt"/></a:defRPr></a:lvl1pPr></p:titleStyle><p:bodyStyle><a:lvl1pPr algn="l"><a:defRPr sz="2000"><a:solidFill><a:schemeClr val="tx1"/></a:solidFill><a:latin typeface="+mn-lt"/></a:defRPr></a:lvl1pPr></p:bodyStyle><p:otherStyle><a:defPPr><a:defRPr lang="en-US"/></a:defPPr></p:otherStyle></p:txStyles></p:sldMaster>"""

    private fun slideLayout(name: String): String {
        val layoutType = when {
            name.equals("Title", true) -> "title"
            name.equals("Blank", true) -> "blank"
            else -> "obj"
        }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><p:sldLayout xmlns:a="$A_NS" xmlns:r="$OFFICE_REL_NS" xmlns:p="$P_NS" type="$layoutType" preserve="1"><p:cSld name="${esc(name)}"><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr></p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>"""
    }

    private fun themeXml(requestedName: String?): String {
        val theme = SlideThemes.themes.firstOrNull { it.name.equals(requestedName, ignoreCase = true) }
        val name = requestedName?.takeIf { it.isNotBlank() } ?: theme?.name ?: "Kite"
        val dk1 = hex6(theme?.titleColorArgb ?: 0xFF1A1D16.toInt())
        val lt1 = hex6(theme?.backgroundArgb ?: 0xFFFCF9F3.toInt())
        val accent1 = hex6(theme?.accentArgb ?: 0xFFFF6B4A.toInt())
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><a:theme xmlns:a="$A_NS" name="${esc(name)}"><a:themeElements><a:clrScheme name="${esc(name)}"><a:dk1><a:srgbClr val="$dk1"/></a:dk1><a:lt1><a:srgbClr val="$lt1"/></a:lt1><a:dk2><a:srgbClr val="31421A"/></a:dk2><a:lt2><a:srgbClr val="F3EFE6"/></a:lt2><a:accent1><a:srgbClr val="$accent1"/></a:accent1><a:accent2><a:srgbClr val="CBEF6B"/></a:accent2><a:accent3><a:srgbClr val="8BD3F7"/></a:accent3><a:accent4><a:srgbClr val="41552F"/></a:accent4><a:accent5><a:srgbClr val="E6B85C"/></a:accent5><a:accent6><a:srgbClr val="77766D"/></a:accent6><a:hlink><a:srgbClr val="28627D"/></a:hlink><a:folHlink><a:srgbClr val="6A4C93"/></a:folHlink></a:clrScheme><a:fontScheme name="${esc(name)}"><a:majorFont><a:latin typeface="Aptos Display"/><a:ea typeface=""/><a:cs typeface=""/></a:majorFont><a:minorFont><a:latin typeface="Aptos"/><a:ea typeface=""/><a:cs typeface=""/></a:minorFont></a:fontScheme><a:fmtScheme name="${esc(name)}"><a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"><a:tint val="50000"/></a:schemeClr></a:solidFill><a:solidFill><a:schemeClr val="phClr"><a:shade val="50000"/></a:schemeClr></a:solidFill></a:fillStyleLst><a:lnStyleLst><a:ln w="9525" cap="flat" cmpd="sng" algn="ctr"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:prstDash val="solid"/></a:ln><a:ln w="19050" cap="flat" cmpd="sng" algn="ctr"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:prstDash val="solid"/></a:ln><a:ln w="28575" cap="flat" cmpd="sng" algn="ctr"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:prstDash val="solid"/></a:ln></a:lnStyleLst><a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst><a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"><a:tint val="95000"/></a:schemeClr></a:solidFill><a:solidFill><a:schemeClr val="phClr"><a:shade val="90000"/></a:schemeClr></a:solidFill></a:bgFillStyleLst></a:fmtScheme></a:themeElements><a:objectDefaults/><a:extraClrSchemeLst/></a:theme>"""
    }

    // ---- ODP reader/writer ----------------------------------------------------------------
    private data class OdpTextStyle(val bold: Boolean = false, val italic: Boolean = false, val fontSizeSp: Float? = null, val colorArgb: Int? = null)

    private fun readOdp(bytes: ByteArray): Deck {
        val zip = ZipIo.read(bytes)
        val xml = zip["content.xml"]?.let(::parseXml) ?: throw DocumentException("This is not an OpenDocument presentation")
        val themeName = zip["meta.xml"]?.let(::parseXml)?.let { meta ->
            meta.getElementsByTagNameNS(META_NS, "user-defined").asElements()
                .firstOrNull { it.getAttributeNS(META_NS, "name") == "theme" }?.textContent?.trim()?.takeIf { it.isNotBlank() }
        }
        val pageBg = HashMap<String, Int>()
        val graphicFill = HashMap<String, Int>()
        val textStyles = HashMap<String, OdpTextStyle>()
        xml.getElementsByTagNameNS(STYLE_NS, "style").asElements().forEach { styleEl ->
            val name = styleEl.getAttributeNS(STYLE_NS, "name")
            when (styleEl.getAttributeNS(STYLE_NS, "family")) {
                "drawing-page" -> {
                    val props = styleEl.childElements().firstOrNull { it.localName == "drawing-page-properties" }
                    if (props?.getAttributeNS(DRAW_NS, "fill") == "solid") {
                        props.getAttributeNS(DRAW_NS, "fill-color").let(::parseHexColor)?.let { pageBg[name] = it }
                    }
                }
                "graphic" -> {
                    val props = styleEl.childElements().firstOrNull { it.localName == "graphic-properties" }
                    if (props?.getAttributeNS(DRAW_NS, "fill") == "solid") {
                        props.getAttributeNS(DRAW_NS, "fill-color").let(::parseHexColor)?.let { graphicFill[name] = it }
                    }
                }
                "text" -> {
                    val props = styleEl.childElements().firstOrNull { it.localName == "text-properties" }
                    textStyles[name] = OdpTextStyle(
                        bold = props?.getAttributeNS(FO_NS, "font-weight").equals("bold", true),
                        italic = props?.getAttributeNS(FO_NS, "font-style").equals("italic", true),
                        fontSizeSp = props?.getAttributeNS(FO_NS, "font-size")?.let(::parsePtSize),
                        colorArgb = props?.getAttributeNS(FO_NS, "color")?.let(::parseHexColor),
                    )
                }
            }
        }
        val pageProps = zip["styles.xml"]?.let(::parseXml)?.let { st ->
            val used = st.getElementsByTagNameNS(STYLE_NS, "master-page").asElements().firstOrNull()?.getAttributeNS(STYLE_NS, "page-layout-name")
            st.getElementsByTagNameNS(STYLE_NS, "page-layout").asElements().firstOrNull { it.getAttributeNS(STYLE_NS, "name") == used }?.childElements()?.firstOrNull { it.localName == "page-layout-properties" }
        }
        val pageW = pageProps?.getAttributeNS(FO_NS, "page-width")?.let(::parseLengthCm)?.takeIf { it > 1f } ?: 28f
        val pageH = pageProps?.getAttributeNS(FO_NS, "page-height")?.let(::parseLengthCm)?.takeIf { it > 1f } ?: 15.75f
        val media = LinkedHashMap<String, ByteArray>()
        val slides = ArrayList<Slide>()
        for (page in xml.getElementsByTagNameNS(DRAW_NS, "page").asElements()) {
            if (slides.size >= Limits.MAX_SLIDES) break
            val bg = pageBg[page.getAttributeNS(DRAW_NS, "style-name")]
            val layoutName = page.getAttributeNS(PRES_NS, "presentation-page-layout-name").ifBlank { "Blank" }
            val blocks = ArrayList<SlideBlock>()
            var stackY = 0.1f
            fun flatten(el: Element): List<Element> = el.childElements().flatMap { if (it.localName == "g") flatten(it) else listOf(it) }
            val frames = flatten(page).filter { it.localName in setOf("frame", "custom", "custom-shape", "rect", "ellipse") }
            for (frame in frames) {
                val ps = frame.getElementsByTagNameNS(TEXT_NS, "p").asElements()
                val text = ps.joinToString("\n") { it.textContent }
                val fill = graphicFill[frame.getAttributeNS(DRAW_NS, "style-name")]
                val picture = frame.childElements().filter { it.localName == "image" }.map { it.getAttributeNS(XLINK_NS, "href").removePrefix("./") }.firstOrNull { it in zip }
                if (picture != null) media[picture] = zip.getValue(picture)
                if (text.isBlank() && fill == null && picture == null) continue
                val shapeType = if (frame.localName == "ellipse") "ellipse" else frame.childElements().firstOrNull { it.localName == "enhanced-geometry" }?.getAttributeNS(DRAW_NS, "type")?.takeIf { it.isNotBlank() } ?: "rect"
                val phType = frame.getAttributeNS(PRES_NS, "class").takeIf { it.isNotBlank() }
                val firstSpanStyle = ps.firstNotNullOfOrNull { p ->
                    p.getElementsByTagNameNS(TEXT_NS, "span").asElements().firstOrNull()?.getAttributeNS(TEXT_NS, "style-name")?.let { textStyles[it] }
                }
                val x = parseLengthCm(frame.getAttributeNS(SVG_NS, "x"))?.div(pageW)
                val y = parseLengthCm(frame.getAttributeNS(SVG_NS, "y"))?.div(pageH)
                val w = parseLengthCm(frame.getAttributeNS(SVG_NS, "width"))?.div(pageW)
                val h = parseLengthCm(frame.getAttributeNS(SVG_NS, "height"))?.div(pageH)
                blocks += SlideBlock(
                    text = if (picture != null) "" else text,
                    mediaPath = picture,
                    x = x ?: 0.08f, y = y ?: stackY, width = w ?: 0.84f, height = h ?: 0.2f,
                    fontSizeSp = firstSpanStyle?.fontSizeSp ?: 24f,
                    bold = firstSpanStyle?.bold ?: (stackY < 0.2f),
                    colorArgb = firstSpanStyle?.colorArgb ?: 0xFF1A1D16.toInt(),
                    shapeType = shapeType,
                    fillArgb = fill,
                    italic = firstSpanStyle?.italic ?: false,
                    placeholderType = phType,
                )
                stackY = ((y ?: stackY) + (h ?: 0.2f) + 0.04f).coerceAtMost(0.88f)
            }
            val notes = page.childElements().firstOrNull { it.localName == "notes" }
                ?.getElementsByTagNameNS(TEXT_NS, "p")?.asElements()
                ?.joinToString("\n") { it.textContent }?.trim().orEmpty()
            slides += Slide(blocks = blocks, backgroundArgb = bg, notes = notes, layoutName = layoutName)
        }
        if (slides.isEmpty()) slides += Slide(blocks = listOf(SlideBlock(text = "Untitled")))
        return Deck("Untitled", slides, themeName = themeName, media = media, widthPt = pageW * 72f / 2.54f, heightPt = pageH * 72f / 2.54f)
    }

    private fun writeOdp(deck: Deck): ByteArray {
        if (deck.slides.isEmpty()) throw DocumentException("A presentation needs at least one slide")
        if (deck.slides.size > Limits.MAX_SLIDES) throw DocumentException("This presentation has too many slides")
        val pageStyles = LinkedHashMap<Int?, String>()
        val graphicStyles = LinkedHashMap<Int?, String>()
        val textStyles = LinkedHashMap<OdpTextStyle, String>()
        val body = StringBuilder()
        val pageW = deck.widthPt * 2.54f / 72f
        val pageH = deck.heightPt * 2.54f / 72f
        val pictures = LinkedHashMap<String, String>()
        val mediaOut = LinkedHashMap<String, ByteArray>()

        fun pageStyleName(bg: Int?): String = pageStyles.getOrPut(bg) { "dp${pageStyles.size + 1}" }
        fun graphicStyleName(fill: Int?): String = graphicStyles.getOrPut(fill) { "gr${graphicStyles.size + 1}" }
        fun textStyleName(st: OdpTextStyle): String = textStyles.getOrPut(st) { "T${textStyles.size + 1}" }

        for ((index, slide) in deck.slides.withIndex()) {
            val dp = pageStyleName(slide.backgroundArgb)
            val layoutAttr = slide.layoutName.takeIf { it.isNotBlank() }?.let { """ presentation:presentation-page-layout-name="${esc(it)}"""" }.orEmpty()
            body.append("""<draw:page draw:name="Slide ${index + 1}" draw:style-name="$dp" draw:master-page-name="Default"$layoutAttr>""")
            for (block in slide.underlay + slide.blocks) {
                val x = fmt(block.x * pageW) + "cm"
                val y = fmt(block.y * pageH) + "cm"
                val w = fmt(block.width * pageW) + "cm"
                val h = fmt(block.height * pageH) + "cm"
                if (block.isPicture) {
                    val bytes = deck.media[block.mediaPath] ?: continue
                    val name = pictures.getOrPut(block.mediaPath!!) { "Pictures/image${pictures.size + 1}.${block.mediaPath.substringAfterLast('.', "png")}".also { mediaOut[it] = bytes } }
                    body.append("""<draw:frame draw:style-name="${graphicStyleName(null)}" draw:layer="layout" svg:x="$x" svg:y="$y" svg:width="$w" svg:height="$h"><draw:image xlink:href="$name" xlink:type="simple" xlink:show="embed" xlink:actuate="onLoad"/></draw:frame>""")
                    continue
                }
                if (block.text.isEmpty() && block.fillArgb == null) continue
                val gr = graphicStyleName(block.fillArgb)
                val ts = textStyleName(OdpTextStyle(block.bold, block.italic, block.fontSizeSp, block.colorArgb ?: 0xFF1A1D16.toInt()))
                val phAttr = block.placeholderType?.takeIf { it.isNotBlank() }?.let { """ presentation:class="${esc(it)}"""" }.orEmpty()
                val shape = safeShape(block.shapeType)
                if (shape != "rect") {
                    body.append("""<draw:custom-shape draw:style-name="$gr" draw:layer="layout"$phAttr svg:x="$x" svg:y="$y" svg:width="$w" svg:height="$h">""")
                    for (line in block.text.split('\n')) body.append("""<text:p><text:span text:style-name="$ts">${esc(line)}</text:span></text:p>""")
                    body.append("""<draw:enhanced-geometry draw:type="$shape"/></draw:custom-shape>""")
                } else {
                    body.append("""<draw:frame draw:style-name="$gr" draw:layer="layout"$phAttr svg:x="$x" svg:y="$y" svg:width="$w" svg:height="$h"><draw:text-box>""")
                    for (line in block.text.split('\n')) body.append("""<text:p><text:span text:style-name="$ts">${esc(line)}</text:span></text:p>""")
                    body.append("</draw:text-box></draw:frame>")
                }
            }
            if (slide.notes.isNotBlank()) {
                body.append("""<presentation:notes><draw:frame draw:layer="layout"><draw:text-box>""")
                for (line in slide.notes.split('\n')) body.append("<text:p>").append(esc(line)).append("</text:p>")
                body.append("""</draw:text-box></draw:frame></presentation:notes>""")
            }
            body.append("</draw:page>")
        }

        val autoStyles = buildString {
            append("<office:automatic-styles>")
            for ((bg, name) in pageStyles) {
                val color = hex6(bg ?: 0xFFFCF9F3.toInt())
                append("""<style:style style:name="$name" style:family="drawing-page"><style:drawing-page-properties presentation:background-visible="true" presentation:background-solid="true" draw:fill="solid" draw:fill-color="#$color"/></style:style>""")
            }
            for ((fill, name) in graphicStyles) {
                val fillAttrs = if (fill != null) """draw:fill="solid" draw:fill-color="#${hex6(fill)}"""" else """draw:fill="none""""
                append("""<style:style style:name="$name" style:family="graphic"><style:graphic-properties draw:stroke="none" $fillAttrs draw:auto-grow-height="false"/></style:style>""")
            }
            for ((st, name) in textStyles) {
                append("""<style:style style:name="$name" style:family="text"><style:text-properties""")
                if (st.bold) append(""" fo:font-weight="bold"""")
                if (st.italic) append(""" fo:font-style="italic"""")
                st.fontSizeSp?.let { append(""" fo:font-size="${fmt(it)}pt"""") }
                st.colorArgb?.let { append(""" fo:color="#${hex6(it)}"""") }
                append("/></style:style>")
            }
            append("</office:automatic-styles>")
        }
        val content = """<?xml version="1.0" encoding="UTF-8"?><office:document-content xmlns:office="$OFFICE_NS" xmlns:style="$STYLE_NS" xmlns:draw="$DRAW_NS" xmlns:presentation="$PRES_NS" xmlns:text="$TEXT_NS" xmlns:svg="$SVG_NS" xmlns:fo="$FO_NS" xmlns:xlink="$XLINK_NS" office:version="1.3">$autoStyles<office:body><office:presentation>$body</office:presentation></office:body></office:document-content>"""
        val styles = """<?xml version="1.0" encoding="UTF-8"?><office:document-styles xmlns:office="$OFFICE_NS" xmlns:style="$STYLE_NS" xmlns:fo="$FO_NS" xmlns:draw="$DRAW_NS" xmlns:presentation="$PRES_NS" office:version="1.3"><office:styles><style:style style:name="Default" style:family="drawing-page"><style:drawing-page-properties presentation:display-footer="false" presentation:display-page-number="false"/></style:style></office:styles><office:automatic-styles><style:page-layout style:name="PM1"><style:page-layout-properties fo:margin-top="0cm" fo:margin-bottom="0cm" fo:margin-left="0cm" fo:margin-right="0cm" fo:page-width="${fmt(pageW)}cm" fo:page-height="${fmt(pageH)}cm" style:print-orientation="landscape"/></style:page-layout></office:automatic-styles><office:master-styles><style:master-page style:name="Default" style:page-layout-name="PM1"/></office:master-styles></office:document-styles>"""
        val meta = buildString {
            append("""<?xml version="1.0" encoding="UTF-8"?><office:document-meta xmlns:office="$OFFICE_NS" xmlns:meta="$META_NS" office:version="1.3"><office:meta>""")
            deck.themeName?.takeIf { it.isNotBlank() }?.let { append("""<meta:user-defined meta:name="theme">${esc(it)}</meta:user-defined>""") }
            append("</office:meta></office:document-meta>")
        }
        val manifest = """<?xml version="1.0" encoding="UTF-8"?><manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.3"><manifest:file-entry manifest:full-path="/" manifest:media-type="application/vnd.oasis.opendocument.presentation"/><manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/><manifest:file-entry manifest:full-path="styles.xml" manifest:media-type="text/xml"/><manifest:file-entry manifest:full-path="meta.xml" manifest:media-type="text/xml"/>${mediaOut.keys.joinToString("") { "<manifest:file-entry manifest:full-path=\"$it\" manifest:media-type=\"image/${it.substringAfterLast('.').replace("jpg", "jpeg")}\"/>" }}</manifest:manifest>"""
        return ZipIo.write(
            listOf(
                "mimetype" to "application/vnd.oasis.opendocument.presentation".toByteArray(StandardCharsets.US_ASCII),
                "content.xml" to content.toUtf8(),
                "styles.xml" to styles.toUtf8(),
                "meta.xml" to meta.toUtf8(),
                "META-INF/manifest.xml" to manifest.toUtf8(),
            ) + mediaOut.toList(),
            stored = setOf("mimetype"),
        )
    }

    private fun parseLengthCm(value: String): Float? {
        val m = Regex("^\\s*(-?[0-9.]+)\\s*(cm|mm|in|pt|pc)?\\s*$").matchEntire(value) ?: return null
        val n = m.groupValues[1].toFloatOrNull() ?: return null
        return when (m.groupValues[2]) {
            "mm" -> n / 10f
            "in" -> n * 2.54f
            "pt" -> n * 2.54f / 72f
            "pc" -> n * 2.54f / 6f
            else -> n
        }
    }

    private fun parseHexColor(raw: String): Int? {
        val hex = raw.trim().removePrefix("#")
        if (hex.length != 6) return null
        return hex.toIntOrNull(16)?.let { 0xFF000000.toInt() or it }
    }

    private fun parsePtSize(raw: String): Float? {
        val m = Regex("^\\s*([0-9.]+)\\s*(pt|px)?\\s*$", RegexOption.IGNORE_CASE).matchEntire(raw) ?: return null
        return m.groupValues[1].toFloatOrNull()?.coerceIn(8f, 96f)
    }

    private fun safeShape(raw: String): String =
        if (raw in ALLOWED_SHAPES) raw else "rect"

    // ---- helpers --------------------------------------------------------------------------
    private fun parseXml(bytes: ByteArray): com.kiteoffice.engine.office.xml.Document = SafeXml.parse(bytes, "The presentation XML is malformed")

    private fun Element.childElements(): List<Element> {
        val out = ArrayList<Element>()
        for (i in 0 until childNodes.length) (childNodes.item(i) as? Element)?.let(out::add)
        return out
    }
    private fun com.kiteoffice.engine.office.xml.NodeList?.asElements(): List<Element> = if (this == null) emptyList() else (0 until length).mapNotNull { item(it) as? Element }
    private fun String.toUtf8(): ByteArray = toByteArray(StandardCharsets.UTF_8)
    private fun hex6(argb: Int): String = String.format(Locale.ROOT, "%06X", argb and 0xFFFFFF)
    private fun fmt(v: Float): String = String.format(Locale.ROOT, "%.3f", v).trimEnd('0').trimEnd('.')
    private fun esc(text: String): String = buildString(text.length) {
        for (ch in text) when (ch) {
            '&' -> append("&amp;"); '<' -> append("&lt;"); '>' -> append("&gt;"); '"' -> append("&quot;")
            else -> if (ch.code >= 32 || ch == '\t' || ch == '\n') append(ch)
        }
    }

    companion object {
        private const val A_NS = "http://schemas.openxmlformats.org/drawingml/2006/main"
        private const val P_NS = "http://schemas.openxmlformats.org/presentationml/2006/main"
        private const val OFFICE_REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        private const val PKG_REL_NS = "http://schemas.openxmlformats.org/package/2006/relationships"
        private const val DRAW_NS = "urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
        private const val TEXT_NS = "urn:oasis:names:tc:opendocument:xmlns:text:1.0"
        private const val SVG_NS = "urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0"
        private const val OFFICE_NS = "urn:oasis:names:tc:opendocument:xmlns:office:1.0"
        private const val STYLE_NS = "urn:oasis:names:tc:opendocument:xmlns:style:1.0"
        private const val PRES_NS = "urn:oasis:names:tc:opendocument:xmlns:presentation:1.0"
        private const val FO_NS = "urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0"
        private const val XLINK_NS = "http://www.w3.org/1999/xlink"
        private const val META_NS = "urn:oasis:names:tc:opendocument:xmlns:meta:1.0"

        private val ALLOWED_SHAPES = setOf(
            "rect", "roundRect", "ellipse", "triangle", "rtTriangle", "diamond",
            "parallelogram", "trapezoid", "hexagon", "pentagon", "octagon",
            "rightArrow", "leftArrow", "upArrow", "downArrow", "star5", "cloud",
        )
    }
}
