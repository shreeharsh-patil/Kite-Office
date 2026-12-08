package com.kiteoffice.engine.office

import com.kiteoffice.engine.office.xml.Document
import com.kiteoffice.engine.office.xml.Element
import java.util.Locale

/** DrawingML charts, which are the same part in presentations and workbooks. */
internal object ChartXml {
    fun read(xml: Document, accents: List<Int>, color: (Element) -> Int?): SlideChart? {
        val chart = xml.documentElement.kid("chart") ?: return null
        val plot = plot(xml) ?: return null
        val kind = when (plot.localName) {
            "barChart", "bar3DChart" -> if (plot.kid("barDir")?.attr("val") == "bar") ChartKind.BAR else ChartKind.COLUMN
            "lineChart", "line3DChart", "scatterChart", "stockChart", "radarChart" -> ChartKind.LINE
            "areaChart", "area3DChart" -> ChartKind.AREA
            "pieChart", "pie3DChart", "ofPieChart" -> ChartKind.PIE
            "doughnutChart" -> ChartKind.DOUGHNUT
            else -> return null
        }
        fun points(src: Element?): Map<Int, String> = src?.deep("pt").orEmpty().associate { (it.attr("idx")?.toIntOrNull() ?: 0) to it.kid("v")?.textContent.orEmpty() }
        val sers = plot.kids("ser").take(12)
        val cats = points(sers.firstOrNull()?.let { it.kid("cat") ?: it.kid("xVal") })
        val series = sers.mapIndexed { i, ser ->
            val values = points(ser.kid("val") ?: ser.kid("yVal"))
            val sp = ser.kid("spPr")
            ChartSeries(
                name = ser.kid("tx")?.deep("v")?.firstOrNull()?.textContent ?: "Series ${i + 1}",
                values = (0..(maxOf(values.keys.maxOrNull() ?: -1, cats.keys.maxOrNull() ?: -1)).coerceAtMost(200)).map { values[it]?.toFloatOrNull() },
                colorArgb = (sp?.kid("solidFill") ?: sp?.at("ln", "solidFill"))?.let(color) ?: accents.getOrNull(i % accents.size.coerceAtLeast(1)),
            )
        }
        val n = series.maxOfOrNull { it.values.size } ?: return null
        return SlideChart(
            kind, (0 until n).map { cats[it] ?: "${it + 1}" }, series,
            title = chart.kid("title")?.deep("t")?.joinToString("") { it.textContent }.orEmpty(),
            stacked = plot.kid("grouping")?.attr("val") in setOf("stacked", "percentStacked"),
            varyColors = plot.kid("varyColors")?.attr("val") in setOf("1", "true"),
            palette = accents,
        )
    }

    private fun plot(xml: Document) = xml.documentElement.at("chart", "plotArea")?.kids()?.firstOrNull { it.localName.endsWith("Chart") }

    fun refs(xml: Document): List<ChartRef> {
        fun f(e: Element?) = e?.deep("f")?.firstOrNull()?.textContent?.trim()?.takeIf { it.isNotEmpty() }
        return plot(xml)?.kids("ser").orEmpty().take(12).map { ChartRef(f(it.kid("tx")), f(it.kid("cat") ?: it.kid("xVal")), f(it.kid("val") ?: it.kid("yVal"))) }
    }

    private fun solid(argb: Int) = """<a:solidFill><a:srgbClr val="${hexRgb(argb)}"/></a:solidFill>"""

    /** [refs] ties the series to worksheet cells; without them the numbers are stored in the chart itself. */
    fun write(chart: SlideChart, refs: List<ChartRef> = emptyList()): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><c:chartSpace xmlns:c="$CHT" xmlns:a="$DML" xmlns:r="$REL"><c:roundedCorners val="0"/><c:chart>""")
        if (chart.title.isNotBlank()) append("""<c:title><c:tx><c:rich><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang="en-US" sz="${if (refs.isEmpty()) 1600 else 1200}"/><a:t>${escapeXml(chart.title)}</a:t></a:r></a:p></c:rich></c:tx><c:overlay val="0"/></c:title>""")
        append("""<c:autoTitleDeleted val="${if (chart.title.isBlank()) 1 else 0}"/><c:plotArea><c:layout/>""")
        val round = chart.kind == ChartKind.PIE || chart.kind == ChartKind.DOUGHNUT
        val tag = when (chart.kind) { ChartKind.COLUMN, ChartKind.BAR -> "barChart"; ChartKind.LINE -> "lineChart"; ChartKind.AREA -> "areaChart"; ChartKind.PIE -> "pieChart"; ChartKind.DOUGHNUT -> "doughnutChart" }
        append("<c:$tag>")
        if (tag == "barChart") append("""<c:barDir val="${if (chart.kind == ChartKind.BAR) "bar" else "col"}"/>""")
        if (!round) append("""<c:grouping val="${if (chart.stacked) "stacked" else if (tag == "barChart") "clustered" else "standard"}"/>""")
        append("""<c:varyColors val="${if (round) 1 else 0}"/>""")
        chart.series.forEachIndexed { i, s ->
            val ref = refs.getOrNull(i)
            val nameRef = if (refs.isEmpty()) "Sheet1!${'$'}${'B' + i}${'$'}1" else ref?.name
            append("""<c:ser><c:idx val="$i"/><c:order val="$i"/><c:tx>""")
            append(if (nameRef == null) "<c:v>${escapeXml(s.name)}</c:v>" else """<c:strRef><c:f>${escapeXml(nameRef)}</c:f><c:strCache><c:ptCount val="1"/><c:pt idx="0"><c:v>${escapeXml(s.name)}</c:v></c:pt></c:strCache></c:strRef>""")
            append("</c:tx>")
            val color = s.colorArgb
            if (color != null && !round) append(if (tag == "lineChart") """<c:spPr><a:ln w="28575" cap="rnd">${solid(color)}<a:round/></a:ln></c:spPr>""" else "<c:spPr>${solid(color)}</c:spPr>")
            if (tag == "lineChart") append("""<c:marker><c:symbol val="none"/></c:marker>""")
            if (tag == "barChart") append("""<c:invertIfNegative val="0"/>""")
            if (round) s.values.indices.forEach { p -> chart.palette.getOrNull(p % chart.palette.size.coerceAtLeast(1))?.let { append("""<c:dPt><c:idx val="$p"/><c:bubble3D val="0"/><c:spPr>${solid(it)}</c:spPr></c:dPt>""") } }
            val cats = """<c:ptCount val="${chart.categories.size}"/>""" + chart.categories.withIndex().joinToString("") { (n, c) -> """<c:pt idx="$n"><c:v>${escapeXml(c)}</c:v></c:pt>""" }
            if (refs.isEmpty()) append("<c:cat><c:strLit>$cats</c:strLit></c:cat>") else ref?.categories?.let { append("<c:cat><c:strRef><c:f>${escapeXml(it)}</c:f><c:strCache>$cats</c:strCache></c:strRef></c:cat>") }
            val values = """<c:formatCode>General</c:formatCode><c:ptCount val="${s.values.size}"/>""" + s.values.withIndex().joinToString("") { (n, v) -> if (v == null) "" else """<c:pt idx="$n"><c:v>$v</c:v></c:pt>""" }
            append(ref?.values?.let { "<c:val><c:numRef><c:f>${escapeXml(it)}</c:f><c:numCache>$values</c:numCache></c:numRef></c:val>" } ?: "<c:val><c:numLit>$values</c:numLit></c:val>")
            if (tag == "lineChart") append("""<c:smooth val="0"/>""")
            append("</c:ser>")
        }
        if (tag == "barChart") append("""<c:gapWidth val="80"/>${if (chart.stacked) "<c:overlap val=\"100\"/>" else ""}""")
        if (tag == "lineChart") append("""<c:marker val="1"/>""")
        if (round) append("""<c:firstSliceAng val="0"/>${if (tag == "doughnutChart") "<c:holeSize val=\"60\"/>" else ""}""") else append("""<c:axId val="111"/><c:axId val="222"/>""")
        append("</c:$tag>")
        if (!round) {
            val flat = chart.kind == ChartKind.BAR
            append("""<c:catAx><c:axId val="111"/><c:scaling><c:orientation val="${if (flat) "maxMin" else "minMax"}"/></c:scaling><c:delete val="0"/><c:axPos val="${if (flat) "l" else "b"}"/><c:numFmt formatCode="General" sourceLinked="0"/><c:majorTickMark val="none"/><c:minorTickMark val="none"/><c:tickLblPos val="low"/><c:crossAx val="222"/><c:crosses val="autoZero"/></c:catAx>""")
            append("""<c:valAx><c:axId val="222"/><c:scaling><c:orientation val="minMax"/></c:scaling><c:delete val="0"/><c:axPos val="${if (flat) "b" else "l"}"/><c:majorGridlines><c:spPr><a:ln w="6350">${solid(0xFFD9D9D9.toInt())}</a:ln></c:spPr></c:majorGridlines><c:numFmt formatCode="General" sourceLinked="0"/><c:majorTickMark val="none"/><c:minorTickMark val="none"/><c:tickLblPos val="nextTo"/><c:crossAx val="111"/><c:crosses val="${if (flat) "max" else "autoZero"}"/></c:valAx>""")
        }
        append("</c:plotArea>")
        if (chart.series.size > 1 || round) append("""<c:legend><c:legendPos val="b"/><c:overlay val="0"/></c:legend>""")
        append("""<c:plotVisOnly val="1"/><c:dispBlanksAs val="gap"/></c:chart></c:chartSpace>""")
    }
}

/** DrawingML colours: a base colour with shading steps applied in order. */
internal object DmlColors {
    fun resolve(holder: Element, scheme: (String) -> Int?): Int? {
        val c = holder.kids().firstOrNull { it.localName.endsWith("Clr") } ?: return null
        var argb = when (c.localName) {
            "srgbClr" -> c.attr("val")?.toIntOrNull(16)?.or(0xFF000000.toInt())
            "sysClr" -> (c.attr("lastClr") ?: if (c.attr("val") == "window") "FFFFFF" else "000000").toIntOrNull(16)?.or(0xFF000000.toInt())
            "schemeClr" -> scheme(c.attr("val").orEmpty())
            "prstClr" -> NAMED[c.attr("val")?.lowercase(Locale.ROOT)] ?: 0xFF808080.toInt()
            else -> null
        } ?: return null
        for (m in c.kids()) {
            val v = (m.attr("val")?.toFloatOrNull() ?: continue) / 100000f
            argb = when (m.localName) {
                "lumMod" -> hsl(argb) { h, s, l -> Triple(h, s, l * v) }
                "lumOff" -> hsl(argb) { h, s, l -> Triple(h, s, l + v) }
                "satMod" -> hsl(argb) { h, s, l -> Triple(h, s * v, l) }
                "shade" -> mix(argb, 0xFF000000.toInt(), 1 - v)
                "tint" -> mix(argb, -1, 1 - v)
                "alpha" -> (argb and 0xFFFFFF) or ((v * 255).toInt().coerceIn(0, 255) shl 24)
                else -> argb
            }
        }
        return argb
    }
    fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(s: Int) = ((a shr s and 255) * (1 - t) + (b shr s and 255) * t).toInt().coerceIn(0, 255) shl s
        return (a and 0xFF000000.toInt()) or ch(16) or ch(8) or ch(0)
    }
    fun blend(a: Int, b: Int) = mix(a, b, .5f)

    fun hsl(argb: Int, f: (Float, Float, Float) -> Triple<Float, Float, Float>): Int {
        val r = (argb shr 16 and 255) / 255f; val g = (argb shr 8 and 255) / 255f; val b = (argb and 255) / 255f
        val max = maxOf(r, g, b); val min = minOf(r, g, b); val l = (max + min) / 2; val d = max - min
        val s = if (d == 0f) 0f else d / (1 - kotlin.math.abs(2 * l - 1)).coerceAtLeast(1e-4f)
        val h = when { d == 0f -> 0f; max == r -> ((g - b) / d + 6) % 6; max == g -> (b - r) / d + 2; else -> (r - g) / d + 4 }
        val (h2, s1, l1) = f(h, s, l); val s2 = s1.coerceIn(0f, 1f); val l2 = l1.coerceIn(0f, 1f)
        val c = (1 - kotlin.math.abs(2 * l2 - 1)) * s2; val x = c * (1 - kotlin.math.abs(h2 % 2 - 1)); val m = l2 - c / 2
        val (r1, g1, b1) = when (h2.toInt()) { 0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x); 3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x) }
        fun ch(v: Float) = ((v + m) * 255 + .5f).toInt().coerceIn(0, 255)
        return (argb and 0xFF000000.toInt()) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
    }

    private val NAMED = mapOf("black" to 0xFF000000.toInt(), "white" to -1, "red" to 0xFFFF0000.toInt(), "green" to 0xFF008000.toInt(), "blue" to 0xFF0000FF.toInt(), "yellow" to 0xFFFFFF00.toInt(), "gray" to 0xFF808080.toInt(), "orange" to 0xFFFFA500.toInt())
}
