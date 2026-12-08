package com.kiteoffice.engine.office

import java.util.UUID

data class SlideBlock(
    val id: String = UUID.randomUUID().toString(),
    val text: String = "",
    val x: Float = 0.08f,
    val y: Float = 0.12f,
    val width: Float = 0.84f,
    val height: Float = 0.24f,
    val fontSizeSp: Float = 28f,
    val bold: Boolean = false,
    val colorArgb: Int? = null,
    val shapeType: String = "rect",
    val fillArgb: Int? = null,
    val italic: Boolean = false,
    val placeholderType: String? = null,
    val underline: Boolean = false,
    val align: SlideAlign = SlideAlign.AUTO,
    val anchor: SlideAnchor = SlideAnchor.AUTO,
    val rotation: Float = 0f,
    /** Outline. Also the line itself when [shapeType] is "line". */
    val strokeArgb: Int? = null,
    val strokeWidthPt: Float = 1f,
    /** Key into [Deck.media]: a picture, or a picture used to fill the shape. */
    val mediaPath: String? = null,
    val crop: SlideCrop? = null,
    val table: SlideTable? = null,
    val chart: SlideChart? = null,
    /** Free-form outline in fractions of the block, used instead of [shapeType] when present. */
    val outline: List<OutlineOp> = emptyList(),
    /** First adjustment of a preset shape, such as how round the corners are. */
    val adjust: Float? = null,
    val flipH: Boolean = false,
    val flipV: Boolean = false,
    /** Name of something Kite keeps in the file but cannot draw, such as SmartArt or a video. */
    val unsupported: String? = null,
    /** Which shape of the opened file this came from, so saving can change that shape instead of replacing it. */
    val sourceKey: String? = null,
) {
    val isPicture: Boolean get() = mediaPath != null && text.isEmpty() && table == null
}

enum class SlideAlign { AUTO, LEFT, CENTER, RIGHT, JUSTIFY }
enum class SlideAnchor { AUTO, TOP, MIDDLE, BOTTOM }

/** Fractions cut away from each edge of a picture. */
data class SlideCrop(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f)

data class SlideTableCell(
    val text: String = "",
    val fillArgb: Int? = null,
    val colorArgb: Int? = null,
    val bold: Boolean = false,
    val fontSizeSp: Float = 14f,
    val align: SlideAlign = SlideAlign.AUTO,
    val colSpan: Int = 1,
    val rowSpan: Int = 1,
    /** Covered by a merged neighbour. */
    val hidden: Boolean = false,
)

data class SlideTable(val rows: List<List<SlideTableCell>>, val columnShares: List<Float> = emptyList(), val rowShares: List<Float> = emptyList(), val borderArgb: Int? = null)

enum class ChartKind(val label: String) { COLUMN("Column"), BAR("Bar"), LINE("Line"), AREA("Area"), PIE("Pie"), DOUGHNUT("Doughnut") }
data class ChartSeries(val name: String, val values: List<Float?>, val colorArgb: Int? = null)
data class SlideChart(val kind: ChartKind, val categories: List<String>, val series: List<ChartSeries>, val title: String = "", val stacked: Boolean = false, val varyColors: Boolean = false, val palette: List<Int> = emptyList())

/** M, L, Q, C or Z with its points in x, y order. */
data class OutlineOp(val op: Char, val points: List<Float> = emptyList())

data class Slide(
    val id: String = UUID.randomUUID().toString(),
    val blocks: List<SlideBlock> = emptyList(),
    val backgroundArgb: Int? = null,
    val notes: String = "",
    val layoutName: String = "Blank",
    /** Artwork from the layout and master, drawn behind [blocks] and not editable here. */
    val underlay: List<SlideBlock> = emptyList(),
    val backgroundMedia: String? = null,
    /** Second colour when the background is a top to bottom gradient. */
    val backgroundEndArgb: Int? = null,
    val sourcePath: String? = null,
)

data class Deck(
    val title: String,
    val slides: List<Slide> = listOf(),
    val themeName: String? = null,
    val media: Map<String, ByteArray> = emptyMap(),
    val widthPt: Float = 960f,
    val heightPt: Float = 540f,
    /** Every part of the opened .pptx. Saving starts from these, so parts Kite does not understand are kept. */
    val source: Map<String, ByteArray>? = null,
) {
    val aspectRatio: Float get() = (widthPt / heightPt).coerceIn(0.4f, 4f)
    val plainText: String get() = slides.joinToString("\n\n") { slide -> slide.blocks.joinToString("\n") { it.text } }
}

object SlideThemes {
    data class Theme(val name: String, val backgroundArgb: Int, val titleColorArgb: Int, val bodyColorArgb: Int, val accentArgb: Int)
    val themes = listOf(
        Theme("Porcelain", 0xFFFCF9F3.toInt(), 0xFF1A1D16.toInt(), 0xFF56574D.toInt(), 0xFFFF6B4A.toInt()),
        Theme("Night Study", 0xFF151812.toInt(), 0xFFF3EFE6.toInt(), 0xFFC9C7BA.toInt(), 0xFFCBEF6B.toInt()),
        Theme("Lime Paper", 0xFFDBF58D.toInt(), 0xFF1A1D16.toInt(), 0xFF31421A.toInt(), 0xFFFF6B4A.toInt()),
        Theme("Sky Draft", 0xFFD8EEF9.toInt(), 0xFF122936.toInt(), 0xFF385362.toInt(), 0xFF1A6B94.toInt()),
    )
}
