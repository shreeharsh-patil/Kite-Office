package com.kiteoffice.feature.word

import java.util.IdentityHashMap
import com.kiteoffice.core.design.Pose
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import androidx.compose.ui.text.font.FontFamily
import com.kiteoffice.engine.office.BlockAlignment
import com.kiteoffice.engine.office.BlockStyle
import com.kiteoffice.engine.office.TextRun
import com.kiteoffice.engine.office.TextScript
import com.kiteoffice.engine.office.WordBlock
import com.kiteoffice.engine.office.WordDocument
import com.kiteoffice.engine.office.WordImageMeta
import com.kiteoffice.engine.office.WordTable
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/** Lays a document out on pages with Android's own text engine, for printing and PDF. */
internal object WordPrintHelper {
    fun print(context: Context, jobName: String, document: WordDocument, headerText: String, footerText: String, showPageNumbers: Boolean, lineSpacingMultiplier: Float, pageBreakIds: Set<String>): Boolean {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val wide = document.pageWidthTwips > document.pageHeightTwips
        val a4 = minOf(document.pageWidthTwips, document.pageHeightTwips) in 11800..12000
        val media = (if (a4) PrintAttributes.MediaSize.ISO_A4 else PrintAttributes.MediaSize.NA_LETTER).let { if (wide) it.asLandscape() else it }
        val attrs = PrintAttributes.Builder().setMediaSize(media).setMinMargins(PrintAttributes.Margins.NO_MARGINS).build()
        manager.print(jobName.ifBlank { "Kite document" }, Adapter(jobName, Payload(document, headerText, footerText, showPageNumbers, lineSpacingMultiplier, pageBreakIds)), attrs)
        return true
    }

    fun renderPdfBytes(document: WordDocument, headerText: String, footerText: String, showPageNumbers: Boolean, lineSpacingMultiplier: Float, pageBreakIds: Set<String>): ByteArray {
        val payload = Payload(document, headerText, footerText, showPageNumbers, lineSpacingMultiplier, pageBreakIds)
        val width = (document.pageWidthTwips / 20f).roundToInt().coerceIn(200, 2400)
        val height = (document.pageHeightTwips / 20f).roundToInt().coerceIn(200, 2400)
        val pdf = PdfDocument()
        try {
            val pages = paginate(payload, width, height)
            pages.forEachIndexed { i, items ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(width, height, i + 1).create())
                drawPage(page.canvas, payload, items, i + 1, pages.size, width, height)
                pdf.finishPage(page)
            }
            return ByteArrayOutputStream().also(pdf::writeTo).toByteArray()
        } finally {
            pdf.close()
        }
    }

    /** Layouts of paragraphs that did not change are used again, so that typing in a long document stays quick. */
    class Cache { internal var texts = IdentityHashMap<WordBlock, Pair<String, Any>>() }

    fun pages(document: WordDocument, headerText: String, footerText: String, showPageNumbers: Boolean, lineSpacingMultiplier: Float, pageBreakIds: Set<String>, cache: Cache): Pages {
        val payload = Payload(document, headerText, footerText, showPageNumbers, lineSpacingMultiplier, pageBreakIds)
        val width = (document.pageWidthTwips / 20f).roundToInt().coerceIn(200, 2400)
        val height = (document.pageHeightTwips / 20f).roundToInt().coerceIn(200, 2400)
        return Pages(payload, width, height, paginate(payload, width, height, cache))
    }

    /** Where something is: the page and the place on it, in points. */
    class Place(val page: Int, val left: Float, val top: Float, val right: Float, val bottom: Float)
    class Hit(val block: String, val at: Int, val picture: Boolean, val row: Int = -1, val column: Int = -1)

    /** The finished pages, to be drawn on screen. */
    class Pages internal constructor(private val payload: Any, val width: Int, val height: Int, private val content: List<List<Any>>) {
        private val p get() = payload as Payload
        private fun items(i: Int) = content[i].map { it as Item }
        val document get() = p.document
        val count get() = content.size
        val left get() = p.margin
        val textWidth get() = width - p.margin * 2
        fun draw(canvas: Canvas, i: Int) = drawPage(canvas, p, items(i), i + 1, count, width, height)

        private inline fun each(i: Int, use: (Item, Float) -> Unit) { var y = p.margin + p.headerBand; for (item in items(i)) { use(item, y); y += item.height } }

        fun hit(i: Int, x: Float, y: Float): Hit? {
            var found: Pair<Item, Float>? = null
            each(i) { item, top -> if (item.block != null && (found == null || top <= y)) found = item to top }
            val (item, top) = found ?: return null
            val inner = x - p.margin
            return when (item) {
                is Item.Text -> { val line = item.layout.getLineForVertical((y - top + item.top).toInt()).coerceIn(item.from, item.to - 1); Hit(item.block, item.layout.getOffsetForHorizontal(line, inner - item.x), false) }
                is Item.Picture -> Hit(item.block, 0, true)
                is Item.Row -> { val c = item.cells.indexOfLast { it.x <= inner }.coerceAtLeast(0); Hit(item.block, 0, false, item.index, c) }
                is Item.Gap -> null
            }
        }

        /** The blocks that have something on page [i], in reading order. */
        fun blocksOn(i: Int): List<String> = items(i).mapNotNull { it.block }.distinct()

        fun places(block: String): List<Place> = buildList {
            for (i in 0 until count) each(i) { item, top ->
                if (item.block == block) add(if (item is Item.Picture) Place(i, p.margin + item.x, top, p.margin + item.x + item.width, top + item.tall) else Place(i, p.margin, top, width - p.margin, top + item.height))
            }
        }

        fun caret(block: String, at: Int): Place? {
            for (i in 0 until count) each(i) { item, top ->
                if (item is Item.Text && item.block == block) {
                    val line = item.layout.getLineForOffset(at.coerceIn(0, item.layout.text.length))
                    if (line in item.from until item.to) {
                        val x = p.margin + item.x + item.layout.getPrimaryHorizontal(at.coerceIn(0, item.layout.text.length))
                        return Place(i, x, top + item.layout.getLineTop(line) - item.top, x, top + item.layout.getLineBottom(line) - item.top)
                    }
                }
            }
            return null
        }

        /** The block before which something dropped at this height lands, and the height of that gap. */
        fun gap(i: Int, y: Float, moved: String): Pair<Int, Float>? {
            val order = document.blocks.withIndex().associate { it.value.id to it.index }
            val own = order[moved] ?: return null
            var last: Pair<Int, Float>? = null
            each(i) { item, top ->
                val at = item.block?.let(order::get)
                if (at != null && at != own) {
                    if (at < own && y < top + item.height) return at to top
                    if (at > own && y < top) return at to top
                    last = at + 1 to top + item.height
                } else if (at == own) last = own to top
            }
            return last
        }
    }

    private class Payload(val document: WordDocument, val header: String, val footer: String, val numbers: Boolean, val spacing: Float, val breaks: Set<String>) {
        val margin = (document.marginTwips / 20f).coerceIn(18f, 144f)
        val headerBand = if (header.isBlank()) 0f else 12f + header.lines().size * 11f
        val footerBand = if (footer.isBlank() && !numbers) 0f else 12f + max(1, footer.lines().size) * 11f
    }

    /** One thing on a page. Text that crosses a page end becomes two of these. */
    private sealed interface Item {
        val height: Float
        val block: String?

        class Text(override val block: String, val layout: StaticLayout, val from: Int, val to: Int, val x: Float, val label: String?, val labelX: Float, val quote: Boolean, val after: Float) : Item {
            val top = layout.getLineTop(from)
            override val height = layout.getLineBottom(to - 1) - top + after
        }
        class Cell(val x: Float, val width: Float, val layout: StaticLayout, val fill: Int?, val pictures: List<Picture>, val joined: Boolean)
        class Row(override val block: String, val index: Int, val cells: List<Cell>, override val height: Float) : Item
        class Picture(override val block: String, val bitmap: Bitmap, val image: WordImageMeta, val x: Float, val width: Float, val tall: Float, val after: Float, val scale: Float) : Item { override val height = tall + after }
        class Gap(override val height: Float) : Item { override val block: String? get() = null }
    }

    private class Adapter(private val jobName: String, private val payload: Payload) : PrintDocumentAdapter() {
        private var width = 612
        private var height = 792
        private var pages: List<List<Item>> = emptyList()

        override fun onLayout(oldAttributes: PrintAttributes?, newAttributes: PrintAttributes, signal: CancellationSignal?, callback: LayoutResultCallback, extras: Bundle?) {
            if (signal?.isCanceled == true) return callback.onLayoutCancelled()
            newAttributes.mediaSize?.let { width = (it.widthMils * 72f / 1000f).roundToInt(); height = (it.heightMils * 72f / 1000f).roundToInt() }
            pages = paginate(payload, width, height)
            callback.onLayoutFinished(PrintDocumentInfo.Builder(jobName.ifBlank { "document.pdf" }).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).setPageCount(pages.size).build(), true)
        }

        override fun onWrite(ranges: Array<out PageRange>, destination: ParcelFileDescriptor, signal: CancellationSignal?, callback: WriteResultCallback) {
            val pdf = PdfDocument()
            try {
                val written = ArrayList<PageRange>()
                pages.forEachIndexed { i, items ->
                    if (signal?.isCanceled == true) return callback.onWriteCancelled()
                    if (ranges.none { it == PageRange.ALL_PAGES || i in it.start..it.end }) return@forEachIndexed
                    val page = pdf.startPage(PdfDocument.PageInfo.Builder(width, height, i + 1).create())
                    drawPage(page.canvas, payload, items, i + 1, pages.size, width, height)
                    pdf.finishPage(page)
                    written += PageRange(i, i)
                }
                FileOutputStream(destination.fileDescriptor).use(pdf::writeTo)
                callback.onWriteFinished(written.toTypedArray())
            } catch (e: Exception) {
                callback.onWriteFailed(e.message ?: "The document could not be printed.")
            } finally {
                pdf.close()
            }
        }
    }

    private fun paginate(p: Payload, pageWidth: Int, pageHeight: Int, cache: Cache = Cache()): List<List<Item>> {
        val kept = IdentityHashMap<WordBlock, Pair<String, Any>>()
        val doc = p.document
        val width = (pageWidth - p.margin * 2).coerceAtLeast(100f)
        val height = (pageHeight - p.margin * 2 - p.headerBand - p.footerBand).coerceAtLeast(120f)
        val labels = listLabels(doc.blocks)
        val pages = arrayListOf(ArrayList<Item>())
        var y = 0f
        fun turn() { pages += ArrayList<Item>(); y = 0f }
        fun put(item: Item, visible: Float = item.height) { if (y > 0 && y + visible > height) turn(); pages.last() += item; y += item.height }
        val tables = HashSet<String>()
        val byId = doc.tables.associateBy { it.id }
        for ((i, block) in doc.blocks.withIndex()) {
            val table = block.tableId?.let(byId::get)
            when {
                block.id in p.breaks || (block.style == BlockStyle.BODY && block.text == WordEditorState.PAGE_BREAK_MARKER && block.tableId == null) -> turn()
                block.tableId != null -> if (table != null && tables.add(table.id)) { rows(doc, table, width, height, block.id).forEach(::put); put(Item.Gap(9f), 0f) }
                block.imageId != null -> picture(doc, doc.imageFor(block), width, height, block.alignment, 8f, block.id)?.let { put(it, it.tall) }
                block.note != null -> Unit
                else -> {
                    val key = "${labels[block.id]}|$width|${p.spacing}"
                    val item = cache.texts[block]?.takeIf { it.first == key }?.second as? Item.Text ?: text(block, labels[block.id], width, p.spacing)
                    kept[block] = key to item
                    val room = height - y
                    // A heading moves along with the first lines of what follows it.
                    val heading = block.style in setOf(BlockStyle.TITLE, BlockStyle.HEADING_1, BlockStyle.HEADING_2, BlockStyle.HEADING_3)
                    if (heading && y > 0 && i < doc.blocks.lastIndex && item.height + 26f > room) turn()
                    var from = 0
                    while (from < item.to) {
                        var to = from
                        while (to < item.to && item.layout.getLineBottom(to) - item.layout.getLineTop(from) <= height - y + .5f) to++
                        if (to == from) { if (y > 0) { turn(); continue }; to = from + 1 }
                        val part = Item.Text(block.id, item.layout, from, to, item.x, item.label.takeIf { from == 0 }, item.labelX, item.quote, if (to == item.to) item.after else 0f)
                        pages.last() += part; y += part.height
                        from = to
                        if (from < item.to) turn()
                    }
                }
            }
        }
        cache.texts = kept
        return pages
    }

    private fun align(a: BlockAlignment) = when (a) { BlockAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER; BlockAlignment.END -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_NORMAL }

    private fun text(block: WordBlock, label: String?, width: Float, spacing: Float): Item.Text {
        val heading = block.style in setOf(BlockStyle.TITLE, BlockStyle.HEADING_1, BlockStyle.HEADING_2, BlockStyle.HEADING_3)
        val size = defaultSizeForStyle(block.style)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
            textSize = size
            color = if (block.style == BlockStyle.QUOTE) 0xFF55534E.toInt() else 0xFF16150F.toInt()
            typeface = Typeface.create(Typeface.DEFAULT, if (heading) Typeface.BOLD else if (block.style == BlockStyle.QUOTE) Typeface.ITALIC else Typeface.NORMAL)
        }
        val labelX = block.indent * 22f
        val x = labelX + when { label != null -> 22f; block.style == BlockStyle.QUOTE -> 16f; else -> 0f }
        val text = spans(block.runs, size)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, (width - x).roundToInt().coerceAtLeast(40))
            .setAlignment(align(block.alignment)).setLineSpacing(0f, spacing.coerceIn(1f, 2f) * if (heading) 1f else 1.08f).setIncludePad(false)
            .apply { if (block.alignment == BlockAlignment.JUSTIFY) setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD) }.build()
        return Item.Text(block.id, layout, 0, layout.lineCount, x, label, labelX, block.style == BlockStyle.QUOTE, when (block.style) { BlockStyle.TITLE -> 12f; BlockStyle.HEADING_1 -> 8f; BlockStyle.BULLET, BlockStyle.NUMBERED -> 3f; else -> 6f })
    }

    private fun picture(doc: WordDocument, image: WordImageMeta?, width: Float, height: Float, a: BlockAlignment, after: Float, block: String): Item.Picture? {
        val bitmap = image?.let { WordPictures.bitmap(doc, it) } ?: return null
        var w = (image.widthEmu ?: 3_810_000L) / 12_700f; var h = (image.heightEmu ?: 2_540_000L) / 12_700f
        val box = Pose(0f, 0f, w, h, image.rotation).bounds
        val fit = minOf(1f, width / box.width, (height - after) / box.height)
        // The space it takes is that of the turned picture.
        w = box.width * fit; h = box.height * fit
        return Item.Picture(block, bitmap, image, when (a) { BlockAlignment.CENTER -> (width - w) / 2; BlockAlignment.END -> width - w; else -> 0f }, w, h, after, fit)
    }

    private fun rows(doc: WordDocument, table: WordTable, width: Float, height: Float, block: String): List<Item.Row> {
        val columns = table.rows.maxOfOrNull { r -> r.sumOf { it.span } }?.coerceAtLeast(1) ?: return emptyList()
        val shares = table.columnShares.takeIf { it.size == columns } ?: List(columns) { 1f }
        val unit = width / shares.sum()
        return table.rows.mapIndexed { index, row ->
            var column = 0; var x = 0f; var tall = 14f
            val cells = row.map { cell ->
                val w = (column until minOf(column + cell.span, columns)).sumOf { (shares[it] * unit).toDouble() }.toFloat()
                val light = cell.fillArgb?.let { (Color.red(it) * 3 + Color.green(it) * 6 + Color.blue(it)) / 10 > 130 } ?: true
                val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { textSize = 10f; color = if (light) 0xFF16150F.toInt() else Color.WHITE }
                val text = if (cell.mergedAbove) "" else spans(cell.runs, 11f)
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, (w - 10f).roundToInt().coerceAtLeast(12)).setAlignment(align(cell.alignment)).setLineSpacing(0f, 1.1f).setIncludePad(false).build()
                val pictures = cell.imageIds.mapNotNull { picture(doc, doc.image(it), w - 10f, height * .8f, cell.alignment, 4f, block) }
                tall = max(tall, (if (cell.text.isEmpty() && pictures.isNotEmpty()) 0f else layout.height.toFloat()) + pictures.sumOf { it.height.toDouble() }.toFloat() + 10f)
                Item.Cell(x, w, layout, cell.fillArgb, pictures, cell.mergedAbove).also { x += w; column += cell.span }
            }
            Item.Row(block, index, cells, tall)
        }
    }

    private fun spans(runs: List<TextRun>, base: Float): CharSequence {
        val out = SpannableStringBuilder()
        for (run in runs) {
            val from = out.length
            out.append(run.text)
            if (from == out.length) continue
            fun add(span: Any) = out.setSpan(span, from, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (run.bold || run.italic) add(StyleSpan(if (run.bold && run.italic) Typeface.BOLD_ITALIC else if (run.bold) Typeface.BOLD else Typeface.ITALIC))
            if (run.underline || run.link != null) add(UnderlineSpan())
            if (run.strike) add(StrikethroughSpan())
            run.colorArgb?.let { add(ForegroundColorSpan(it)) }
            run.highlightArgb?.let { add(BackgroundColorSpan(it)) }
            run.fontSizeSp?.let { add(RelativeSizeSpan(it / base)) }
            when (run.script) { TextScript.SUPERSCRIPT -> { add(SuperscriptSpan()); add(RelativeSizeSpan(.65f)) }; TextScript.SUBSCRIPT -> { add(SubscriptSpan()); add(RelativeSizeSpan(.65f)) }; TextScript.NORMAL -> Unit }
            when (familyOf(run.fontFamily)) { FontFamily.Serif -> add(TypefaceSpan("serif")); FontFamily.Monospace -> add(TypefaceSpan("monospace")); else -> Unit }
        }
        return out
    }

    private fun drawPage(canvas: Canvas, p: Payload, items: List<Item>, number: Int, total: Int, width: Int, height: Int) {
        canvas.drawColor(Color.WHITE)
        val small = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply { textSize = 8.5f; color = 0xFF6B6862.toInt() }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB9B5AC.toInt(); strokeWidth = .6f; style = Paint.Style.STROKE }
        val filter = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        val m = p.margin
        var y = m
        if (p.headerBand > 0) { p.header.lines().forEachIndexed { i, l -> canvas.drawText(l, m, y + 8.5f + i * 11f, small) }; y += p.headerBand }
        fun draw(pic: Item.Picture, x: Float, top: Float) {
            val cx = x + pic.x + pic.width / 2; val cy = top + pic.tall / 2
            val w = (pic.image.widthEmu ?: 3_810_000L) / 12_700f * pic.scale; val h = (pic.image.heightEmu ?: 2_540_000L) / 12_700f * pic.scale
            canvas.save(); canvas.rotate(pic.image.rotation, cx, cy)
            canvas.drawBitmap(pic.bitmap, WordPictures.visible(pic.bitmap, pic.image), RectF(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2), filter)
            canvas.restore()
        }
        for (item in items) {
            when (item) {
                is Item.Text -> {
                    val shown = item.height - item.after
                    if (item.quote) canvas.drawRect(m + item.x - 12f, y, m + item.x - 10f, y + shown, Paint().apply { color = 0xFFB9B5AC.toInt() })
                    item.label?.let { canvas.drawText(it, m + item.labelX + 4f, y + item.layout.getLineBaseline(0), TextPaint(item.layout.paint)) }
                    canvas.save()
                    canvas.clipRect(0f, y - 2f, width.toFloat(), y + shown + 2f)
                    canvas.translate(m + item.x, y - item.top)
                    item.layout.draw(canvas)
                    canvas.restore()
                }
                is Item.Picture -> draw(item, m, y)
                is Item.Row -> for (cell in item.cells) {
                    val left = m + cell.x
                    cell.fill?.let { canvas.drawRect(left, y, left + cell.width, y + item.height, Paint().apply { color = it }) }
                    canvas.drawLine(left, y, left, y + item.height, line); canvas.drawLine(left + cell.width, y, left + cell.width, y + item.height, line)
                    canvas.drawLine(left, y + item.height, left + cell.width, y + item.height, line)
                    if (!cell.joined) canvas.drawLine(left, y, left + cell.width, y, line)
                    canvas.save(); canvas.translate(left + 5f, y + 5f); cell.layout.draw(canvas); canvas.restore()
                    var top = y + 5f + if (cell.layout.text.isEmpty()) 0 else cell.layout.height
                    cell.pictures.forEach { draw(it, left + 5f, top); top += it.height }
                }
                is Item.Gap -> Unit
            }
            y += item.height
        }
        if (p.footerBand > 0) {
            val base = height - m - p.footerBand + 20f
            p.footer.lines().forEachIndexed { i, l -> canvas.drawText(l, m, base + i * 11f, small) }
            if (p.numbers) "$number / $total".let { canvas.drawText(it, width - m - small.measureText(it), base, small) }
        }
    }
}
