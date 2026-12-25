package com.kiteoffice.feature.slides

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.LeadingMarginSpan
import android.util.LruCache
import com.kiteoffice.core.design.ChartPainter
import com.kiteoffice.engine.office.Deck
import com.kiteoffice.engine.office.OutlineOp
import com.kiteoffice.engine.office.Slide
import com.kiteoffice.engine.office.SlideAlign
import com.kiteoffice.engine.office.SlideAnchor
import com.kiteoffice.engine.office.SlideBlock
import com.kiteoffice.engine.office.SlideCrop
import com.kiteoffice.engine.office.SlideTable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Decoded pictures, shared by the editor, thumbnails, slideshow and export. */
internal object SlideImages {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val busy = Collections.synchronizedSet(HashSet<String>())
    private val unreadable = Collections.synchronizedSet(HashSet<String>())
    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 6).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    /**
     * Changes when a picture finishes loading, so anything drawn with it is drawn again. This is a flow and not Compose
     * state on purpose: state first read and then changed within one frame does not announce the change.
     */
    val version = MutableStateFlow(0)

    private fun id(key: String, bytes: ByteArray) = "$key@${System.identityHashCode(bytes)}"
    fun isUnreadable(key: String, bytes: ByteArray) = id(key, bytes) in unreadable

    fun get(key: String, bytes: ByteArray, wait: Boolean): Bitmap? {
        val id = id(key, bytes)
        cache.get(id)?.let { return it }
        if (id in unreadable) return null
        if (wait) return decode(bytes)?.also { cache.put(id, it) }
        if (busy.add(id)) scope.launch {
            val bitmap = runCatching { decode(bytes) }.getOrNull()
            if (bitmap != null) cache.put(id, bitmap) else unreadable.add(id)
            busy.remove(id)
            version.update { it + 1 }
        }
        return null
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        if (size.outWidth <= 0) return null
        var sample = 1
        while (maxOf(size.outWidth, size.outHeight) / sample > 2200) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}

/**
 * Draws a slide. The editor, thumbnails, slideshow, picture export, PDF and printing all come through here, so what is
 * on screen is what comes out.
 */
internal object SlidePainter {
    private val MARK = Regex("^( *)(\u2022|\\d{1,2}\\.) ")

    fun draw(canvas: Canvas, width: Float, height: Float, deck: Deck, slide: Slide, fallbackBackground: Int, editing: Boolean = false, wait: Boolean = false) {
        val k = width / deck.widthPt
        val background = slide.backgroundArgb ?: fallbackBackground
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = background
        slide.backgroundEndArgb?.let { paint.shader = LinearGradient(0f, 0f, 0f, height, background, it, Shader.TileMode.CLAMP) }
        canvas.drawRect(0f, 0f, width, height, paint)
        slide.backgroundMedia?.let { key -> deck.media[key]?.let { SlideImages.get(key, it, wait) } }?.let {
            canvas.drawBitmap(it, null, RectF(0f, 0f, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
        }
        for (block in slide.underlay) block(canvas, width, height, k, deck, block, background, false, wait)
        for (block in slide.blocks) block(canvas, width, height, k, deck, block, background, editing, wait)
    }

    private fun block(canvas: Canvas, width: Float, height: Float, k: Float, deck: Deck, b: SlideBlock, background: Int, editing: Boolean, wait: Boolean) {
        val w = b.width * width
        val h = b.height * height
        canvas.save()
        canvas.translate(b.x * width, b.y * height)
        if (b.rotation != 0f) canvas.rotate(b.rotation, w / 2, h / 2)
        val upright = b.table != null || b.chart != null
        canvas.save()
        if (!upright && (b.flipH || b.flipV)) canvas.scale(if (b.flipH) -1f else 1f, if (b.flipV) -1f else 1f, w / 2, h / 2)
        when {
            b.table != null -> table(canvas, b.table!!, w, h, k, background)
            b.chart != null -> ChartPainter.draw(canvas, b.chart!!, w, h, k, b.colorArgb ?: contrastingTextArgb(background))
            else -> shape(canvas, b, w, h, k, deck, wait)
        }
        canvas.restore()
        if (b.unsupported != null && b.mediaPath == null) placeholder(canvas, w, h, k, "${b.unsupported} \u00B7 kept in the file", background)
        if (b.text.isNotEmpty()) text(canvas, b, w, h, k, b.colorArgb ?: contrastingTextArgb(b.fillArgb ?: background), b.text)
        else if (editing && b.placeholderType != null && b.mediaPath == null) {
            text(canvas, b, w, h, k, (contrastingTextArgb(b.fillArgb ?: background) and 0xFFFFFF) or 0x73000000, prompt(b.placeholderType!!))
            val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = k; color = (contrastingTextArgb(background) and 0xFFFFFF) or 0x40000000; pathEffect = DashPathEffect(floatArrayOf(6 * k, 5 * k), 0f) }
            canvas.drawRect(0f, 0f, w, h, dash)
        }
        canvas.restore()
    }

    private fun prompt(type: String) = when (type) { "title", "ctrTitle" -> "Tap to add a title"; "subTitle" -> "Tap to add a subtitle"; else -> "Tap to add text" }

    private fun shape(canvas: Canvas, b: SlideBlock, w: Float, h: Float, k: Float, deck: Deck, wait: Boolean) {
        val path = if (b.outline.isNotEmpty()) outline(b.outline, w, h) else ShapePaths.path(b.shapeType, w, h, b.adjust)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val key = b.mediaPath
        val bytes = key?.let { deck.media[it] }
        if (key != null && bytes != null) {
            val bitmap = SlideImages.get(key, bytes, wait)
            if (bitmap != null) {
                val crop = b.crop ?: SlideCrop()
                val src = RectF(crop.left * bitmap.width, crop.top * bitmap.height, (1 - crop.right) * bitmap.width, (1 - crop.bottom) * bitmap.height)
                paint.shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(Matrix().apply { setRectToRect(src, RectF(0f, 0f, w, h), Matrix.ScaleToFit.FILL) }) }
                canvas.drawPath(path, paint)
                paint.shader = null
            } else if (SlideImages.isUnreadable(key, bytes)) {
                placeholder(canvas, w, h, k, "${key.substringAfterLast('.').uppercase(Locale.ROOT)} picture \u00B7 can't be shown here", -1)
            } else {
                paint.color = 0x14808080
                canvas.drawPath(path, paint)
            }
        } else if (b.shapeType != "line") b.fillArgb?.let { paint.color = it; canvas.drawPath(path, paint) }
        val stroke = b.strokeArgb ?: if (b.shapeType == "line") b.colorArgb else null
        if (stroke != null) {
            paint.style = Paint.Style.STROKE
            paint.color = stroke
            paint.strokeWidth = (b.strokeWidthPt * k).coerceAtLeast(.6f)
            paint.strokeJoin = Paint.Join.ROUND
            canvas.drawPath(path, paint)
        }
    }

    private fun outline(ops: List<OutlineOp>, w: Float, h: Float) = Path().apply {
        for (op in ops) {
            val p = op.points.mapIndexed { i, v -> if (i % 2 == 0) v * w else v * h }
            when (op.op) { 'M' -> moveTo(p[0], p[1]); 'L' -> lineTo(p[0], p[1]); 'C' -> cubicTo(p[0], p[1], p[2], p[3], p[4], p[5]); 'Q' -> quadTo(p[0], p[1], p[2], p[3]); else -> close() }
        }
    }

    private fun placeholder(canvas: Canvas, w: Float, h: Float, k: Float, label: String, background: Int) {
        val ink = contrastingTextArgb(background)
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        paint.color = (ink and 0xFFFFFF) or 0x12000000
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = k; paint.color = (ink and 0xFFFFFF) or 0x50000000
        canvas.drawRect(0f, 0f, w, h, paint)
        paint.style = Paint.Style.FILL; paint.textSize = 14 * k; paint.color = (ink and 0xFFFFFF) or 0xB0000000.toInt()
        val layout = layout(label, paint, (w - 12 * k).toInt(), Layout.Alignment.ALIGN_CENTER)
        canvas.save(); canvas.translate(6 * k, ((h - layout.height) / 2).coerceAtLeast(0f)); layout.draw(canvas); canvas.restore()
    }

    // ---- text ------------------------------------------------------------------------------

    /** Draws the bullet or number in the margin, so wrapped lines line up with the text above them. */
    private class MarkSpan(val mark: String, val first: Int, val rest: Int) : LeadingMarginSpan {
        override fun getLeadingMargin(firstLine: Boolean) = rest
        override fun drawLeadingMargin(c: Canvas, p: Paint, x: Int, dir: Int, top: Int, baseline: Int, bottom: Int, text: CharSequence, start: Int, end: Int, firstLine: Boolean, layout: Layout) {
            if (start == (text as Spanned).getSpanStart(this)) c.drawText(mark, (x + dir * first).toFloat(), baseline.toFloat(), p)
        }
    }

    fun styled(text: String, em: Float, k: Float): CharSequence {
        if (!text.contains('\u2022') && !text.contains('\u000B') && !text.lineSequence().any { MARK.containsMatchIn(it) }) return text
        val out = SpannableStringBuilder()
        text.split('\n').forEachIndexed { i, line ->
            if (i > 0) out.append('\n')
            val mark = MARK.find(line)
            val start = out.length
            out.append((if (mark != null) line.substring(mark.range.last + 1) else line).replace('\u000B', '\n'))
            if (mark != null) {
                if (out.length == start) out.append('\u200B')
                val step = maxOf(em * 1.15f, 22.5f * k)
                val level = mark.groupValues[1].length / 4
                out.setSpan(MarkSpan(mark.groupValues[2], (level * step).toInt(), ((level + 1) * step).toInt()), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return out
    }

    private fun layout(text: CharSequence, paint: TextPaint, width: Int, align: Layout.Alignment, justify: Boolean = false): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1)).setAlignment(align).setIncludePad(false)
            .apply { if (justify) setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD) }.build()

    fun centred(b: SlideBlock) = b.align == SlideAlign.CENTER || (b.align == SlideAlign.AUTO && (b.placeholderType == "ctrTitle" || (b.fillArgb != null && b.shapeType !in setOf("rect", "roundRect"))))

    private fun text(canvas: Canvas, b: SlideBlock, w: Float, h: Float, k: Float, color: Int, content: String) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            this.color = color
            textSize = (b.fontSizeSp * k).coerceAtLeast(1f)
            typeface = Typeface.create(Typeface.SANS_SERIF, (if (b.bold) Typeface.BOLD else 0) or (if (b.italic) Typeface.ITALIC else 0))
            isUnderlineText = b.underline
        }
        // Text inside a round or pointed shape stays inside the largest upright box that fits it.
        val (sideShare, topShare) = when (b.shapeType) { "ellipse", "cloud", "octagon", "hexagon" -> .146f to .146f; "diamond", "star5" -> .25f to .25f; "triangle" -> .25f to .5f; else -> 0f to 0f }
        val left = w * sideShare + 7.2f * k
        val top = h * topShare + 3.6f * k
        val inner = w - 2 * left
        val align = if (centred(b)) Layout.Alignment.ALIGN_CENTER else if (b.align == SlideAlign.RIGHT) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL
        val layout = layout(styled(content, paint.textSize, k), paint, inner.toInt(), align, b.align == SlideAlign.JUSTIFY)
        val bottom = if (b.shapeType == "triangle") 3.6f * k else top
        val space = h - top - bottom - layout.height
        val y = top + when (b.anchor) {
            SlideAnchor.MIDDLE -> space / 2
            SlideAnchor.BOTTOM -> space
            SlideAnchor.TOP -> 0f
            SlideAnchor.AUTO -> if (centred(b)) space / 2 else 0f
        }
        canvas.save(); canvas.translate(left, y); layout.draw(canvas); canvas.restore()
    }

    // ---- tables ----------------------------------------------------------------------------

    private fun table(canvas: Canvas, t: SlideTable, w: Float, h: Float, k: Float, background: Int) {
        val columns = t.rows.maxOfOrNull { it.size } ?: return
        val colW = FloatArray(columns) { (t.columnShares.getOrNull(it) ?: (1f / columns)) * w }
        val padX = 7.2f * k; val padY = 3.6f * k
        val layouts = t.rows.map { row ->
            row.mapIndexed { c, cell ->
                if (cell.hidden) null else {
                    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = cell.colorArgb ?: contrastingTextArgb(cell.fillArgb ?: background); textSize = (cell.fontSizeSp * k).coerceAtLeast(1f); typeface = if (cell.bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
                    val width = (c until min(columns, c + cell.colSpan)).sumOf { colW[it].toDouble() }.toFloat()
                    layout(styled(cell.text, paint.textSize, k), paint, (width - 2 * padX).toInt(), when (cell.align) { SlideAlign.CENTER -> Layout.Alignment.ALIGN_CENTER; SlideAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_NORMAL })
                }
            }
        }
        // Rows grow to fit their text, as they do in PowerPoint.
        val rowH = FloatArray(t.rows.size) { r -> maxOf((t.rowShares.getOrNull(r) ?: (1f / t.rows.size)) * h, layouts[r].filterIndexed { c, _ -> t.rows[r][c].rowSpan == 1 }.maxOfOrNull { (it?.height ?: 0) + 2 * padY } ?: 0f) }
        val fill = Paint()
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = maxOf(.75f * k, .6f); color = t.borderArgb ?: 0xFFBFBFBF.toInt() }
        var y = 0f
        t.rows.forEachIndexed { r, row ->
            var x = 0f
            row.forEachIndexed { c, cell ->
                if (!cell.hidden) {
                    val cw = (c until min(columns, c + cell.colSpan)).sumOf { colW[it].toDouble() }.toFloat()
                    val ch = (r until min(t.rows.size, r + cell.rowSpan)).sumOf { rowH[it].toDouble() }.toFloat()
                    cell.fillArgb?.let { fill.color = it; canvas.drawRect(x, y, x + cw, y + ch, fill) }
                    canvas.drawRect(x, y, x + cw, y + ch, edge)
                    layouts[r][c]?.let { canvas.save(); canvas.translate(x + padX, y + padY); it.draw(canvas); canvas.restore() }
                }
                x += colW[c]
            }
            y += rowH[r]
        }
    }

    fun bitmap(deck: Deck, slide: Slide, width: Int, fallbackBackground: Int): Bitmap {
        val height = Math.round(width / deck.aspectRatio)
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { draw(Canvas(it), width.toFloat(), height.toFloat(), deck, slide, fallbackBackground, wait = true) }
    }
}

/** Outlines of the preset shapes, by their PowerPoint names. */
internal object ShapePaths {
    fun path(type: String, w: Float, h: Float, adjust: Float? = null): Path {
        val p = Path()
        fun poly(vararg v: Float) { p.moveTo(v[0] * w, v[1] * h); for (i in 2 until v.size step 2) p.lineTo(v[i] * w, v[i + 1] * h); p.close() }
        val side = min(w, h)
        when (type) {
            "line" -> { p.moveTo(0f, 0f); p.lineTo(w, h) }
            "roundRect", "flowChartAlternateProcess" -> { val r = side * (adjust ?: .16667f).coerceIn(0f, .5f); p.addRoundRect(0f, 0f, w, h, r, r, Path.Direction.CW) }
            "flowChartTerminator" -> p.addRoundRect(0f, 0f, w, h, side / 2, side / 2, Path.Direction.CW)
            "round2SameRect" -> { val r = side * (adjust ?: .16667f).coerceIn(0f, .5f); p.addRoundRect(RectF(0f, 0f, w, h), floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f), Path.Direction.CW) }
            "ellipse", "flowChartConnector" -> p.addOval(0f, 0f, w, h, Path.Direction.CW)
            "donut" -> { val t = side * (adjust ?: .25f); p.fillType = Path.FillType.EVEN_ODD; p.addOval(0f, 0f, w, h, Path.Direction.CW); p.addOval(t, t, w - t, h - t, Path.Direction.CCW) }
            "triangle", "flowChartExtract" -> poly(adjust ?: .5f, 0f, 1f, 1f, 0f, 1f)
            "rtTriangle" -> poly(0f, 0f, 1f, 1f, 0f, 1f)
            "diamond", "flowChartDecision" -> poly(.5f, 0f, 1f, .5f, .5f, 1f, 0f, .5f)
            "parallelogram", "flowChartInputOutput" -> { val s = side * (adjust ?: .25f) / w; poly(s, 0f, 1f, 0f, 1 - s, 1f, 0f, 1f) }
            "trapezoid" -> { val s = side * (adjust ?: .25f) / w; poly(s, 0f, 1 - s, 0f, 1f, 1f, 0f, 1f) }
            "hexagon" -> { val s = side * (adjust ?: .25f) / w; poly(s, 0f, 1 - s, 0f, 1f, .5f, 1 - s, 1f, s, 1f, 0f, .5f) }
            "octagon" -> { val a = side * (adjust ?: .29289f); val x = a / w; val y = a / h; poly(x, 0f, 1 - x, 0f, 1f, y, 1f, 1 - y, 1 - x, 1f, x, 1f, 0f, 1 - y, 0f, y) }
            "pentagon" -> poly(.5f, 0f, 1f, .382f, .809f, 1f, .191f, 1f, 0f, .382f)
            "homePlate" -> { val s = side * (adjust ?: .5f) / w; poly(0f, 0f, 1 - s, 0f, 1f, .5f, 1 - s, 1f, 0f, 1f) }
            "chevron" -> { val s = side * (adjust ?: .5f) / w; poly(0f, 0f, 1 - s, 0f, 1f, .5f, 1 - s, 1f, 0f, 1f, s, .5f) }
            "plus", "mathPlus" -> { val a = side * (adjust ?: .25f); val x = a / w; val y = a / h; poly(x, 0f, 1 - x, 0f, 1 - x, y, 1f, y, 1f, 1 - y, 1 - x, 1 - y, 1 - x, 1f, x, 1f, x, 1 - y, 0f, 1 - y, 0f, y, x, y) }
            "rightArrow" -> { val s = 1 - side * .5f / w; poly(0f, .25f, s, .25f, s, 0f, 1f, .5f, s, 1f, s, .75f, 0f, .75f) }
            "leftArrow" -> { val s = side * .5f / w; poly(1f, .25f, s, .25f, s, 0f, 0f, .5f, s, 1f, s, .75f, 1f, .75f) }
            "upArrow" -> { val s = side * .5f / h; poly(.25f, 1f, .25f, s, 0f, s, .5f, 0f, 1f, s, .75f, s, .75f, 1f) }
            "downArrow" -> { val s = 1 - side * .5f / h; poly(.25f, 0f, .25f, s, 0f, s, .5f, 1f, 1f, s, .75f, s, .75f, 0f) }
            "leftRightArrow" -> { val s = side * .5f / w; poly(0f, .5f, s, 0f, s, .25f, 1 - s, .25f, 1 - s, 0f, 1f, .5f, 1 - s, 1f, 1 - s, .75f, s, .75f, s, 1f) }
            "star5" -> {
                for (i in 0 until 10) {
                    val a = (-90 + i * 36) * PI / 180; val r = if (i % 2 == 0) 1.0 else .382
                    val x = (w / 2 * (1 + r * cos(a) * 1.0515)).toFloat(); val y = (h / 2 * (1.1056 + r * sin(a) * 1.1056)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
            }
            "heart" -> { p.moveTo(w / 2, h * .25f); p.cubicTo(w * .708f, -h * .333f, w * 1.52f, h * .25f, w / 2, h); p.cubicTo(-w * .52f, h * .25f, w * .292f, -h * .333f, w / 2, h * .25f); p.close() }
            "wedgeRectCallout", "wedgeRoundRectCallout" -> {
                val r = if (type == "wedgeRectCallout") 0f else side * .16667f
                p.addRoundRect(0f, 0f, w, h, r, r, Path.Direction.CW)
                p.op(Path().apply { moveTo(w * .17f, h * .96f); lineTo(w * .29f, h * 1.125f); lineTo(w * .42f, h * .96f); close() }, Path.Op.UNION)
            }
            "cloud" -> {
                p.moveTo(w * .24f, h * .92f)
                p.cubicTo(w * .02f, h * .94f, -w * .04f, h * .56f, w * .12f, h * .48f)
                p.cubicTo(w * .06f, h * .16f, w * .32f, h * .02f, w * .46f, h * .16f)
                p.cubicTo(w * .60f, -h * .08f, w * .90f, h * .06f, w * .87f, h * .36f)
                p.cubicTo(w * 1.05f, h * .46f, w * 1.0f, h * .92f, w * .78f, h * .92f)
                p.close()
            }
            else -> p.addRect(0f, 0f, w, h, Path.Direction.CW)
        }
        return p
    }
}
