package com.kiteoffice.core.design

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.kiteoffice.engine.office.ChartKind
import com.kiteoffice.engine.office.SlideChart
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow

/** Draws a chart the same way in slides and sheets. */
object ChartPainter {
    fun draw(canvas: Canvas, chart: SlideChart, w: Float, h: Float, k: Float, ink: Int) {
        val round = chart.kind == ChartKind.PIE || chart.kind == ChartKind.DOUGHNUT
        val palette = chart.palette.ifEmpty { PALETTE }
        val label = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = min(12f * k, h / 14); color = ink }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val gap = label.textSize * .6f
        var top = gap
        var bottom = h - gap
        if (chart.title.isNotBlank()) {
            val title = TextPaint(label).apply { textSize = label.textSize * 1.35f; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
            canvas.drawText(TextUtils.ellipsize(chart.title, title, w, TextUtils.TruncateAt.END).toString(), w / 2, top + title.textSize, title)
            top += title.textSize * 1.6f
        }
        fun seriesColor(i: Int) = chart.series[i].colorArgb ?: palette[i % palette.size]
        val legend = if (round) chart.categories.mapIndexed { i, c -> c to palette[i % palette.size] } else if (chart.series.size > 1) chart.series.mapIndexed { i, s -> s.name to seriesColor(i) } else emptyList()
        if (legend.isNotEmpty()) {
            val box = label.textSize * .7f
            val widths = legend.map { box + gap * .6f + label.measureText(it.first) + gap * 2 }
            var x = ((w - widths.sum()) / 2).coerceAtLeast(gap)
            legend.forEachIndexed { i, (name, color) ->
                fill.color = color
                if (x < w) { canvas.drawRect(x, bottom - box, x + box, bottom, fill); canvas.drawText(name, x + box + gap * .6f, bottom, label) }
                x += widths[i]
            }
            bottom -= label.textSize * 1.8f
        }
        if (round) {
            val values = chart.series.firstOrNull()?.values.orEmpty().map { (it ?: 0f).coerceAtLeast(0f) }
            val total = values.sum()
            if (total <= 0f) return
            val radius = min(w - 2 * gap, bottom - top) / 2
            val oval = RectF(w / 2 - radius, (top + bottom) / 2 - radius, w / 2 + radius, (top + bottom) / 2 + radius)
            var angle = -90f
            values.forEachIndexed { i, v ->
                val sweep = 360f * v / total
                fill.color = palette[i % palette.size]
                if (chart.kind == ChartKind.PIE) canvas.drawArc(oval, angle, sweep, true, fill)
                else {
                    fill.style = Paint.Style.STROKE; fill.strokeWidth = radius * .4f
                    canvas.drawArc(RectF(oval).apply { inset(radius * .2f, radius * .2f) }, angle, sweep, false, fill)
                    fill.style = Paint.Style.FILL
                }
                angle += sweep
            }
            return
        }
        val n = chart.categories.size.coerceAtLeast(1)
        val stacks = if (chart.stacked) (0 until n).map { i -> chart.series.sumOf { (it.values.getOrNull(i) ?: 0f).toDouble() }.toFloat() } else chart.series.flatMap { it.values.filterNotNull() }
        val (lo, hi, step) = axis(min(0f, stacks.minOrNull() ?: 0f), maxOf(0f, stacks.maxOrNull() ?: 1f))
        val ticks = generateSequence(lo) { it + step }.takeWhile { it <= hi + step / 2 }.toList()
        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = (ink and 0xFFFFFF) or 0x2A000000; strokeWidth = maxOf(.75f * k, .6f) }
        val flat = chart.kind == ChartKind.BAR
        val tickWidth = ticks.maxOf { label.measureText(number(it)) }
        val catWidth = min(chart.categories.maxOfOrNull { label.measureText(it) } ?: 0f, w * .3f)
        val left = gap * 2 + if (flat) catWidth else tickWidth
        val right = w - gap * 2
        val floor = bottom - label.textSize * 1.6f
        fun pos(v: Float) = if (flat) left + (v - lo) / (hi - lo) * (right - left) else floor - (v - lo) / (hi - lo) * (floor - top)
        for (t in ticks) {
            val p = pos(t)
            if (flat) { canvas.drawLine(p, top, p, floor, grid); label.textAlign = Paint.Align.CENTER; canvas.drawText(number(t), p, bottom, label) }
            else { canvas.drawLine(left, p, right, p, grid); label.textAlign = Paint.Align.RIGHT; canvas.drawText(number(t), left - gap * .7f, p + label.textSize * .35f, label) }
        }
        val slot = (if (flat) floor - top else right - left) / n
        val every = if (flat) ceil(label.textSize * 1.3f / slot).toInt().coerceAtLeast(1) else ceil((catWidth + gap) / slot).toInt().coerceIn(1, n)
        chart.categories.forEachIndexed { i, c ->
            if (i % every != 0 && catWidth > slot) return@forEachIndexed
            val text = TextUtils.ellipsize(c, label, maxOf(slot * every, catWidth).let { if (flat) catWidth else it }, TextUtils.TruncateAt.END).toString()
            if (flat) { label.textAlign = Paint.Align.RIGHT; canvas.drawText(text, left - gap * .7f, top + slot * (i + .5f) + label.textSize * .35f, label) }
            else { label.textAlign = Paint.Align.CENTER; canvas.drawText(text, left + slot * (i + .5f), bottom, label) }
        }
        label.textAlign = Paint.Align.LEFT
        if (chart.kind == ChartKind.COLUMN || flat) {
            val lanes = if (chart.stacked) 1 else chart.series.size.coerceAtLeast(1)
            val bar = slot * .62f / lanes
            for (i in 0 until n) {
                var base = 0f
                chart.series.forEachIndexed { s, series ->
                    val v = series.values.getOrNull(i) ?: return@forEachIndexed
                    fill.color = if (chart.series.size == 1 && chart.varyColors) palette[i % palette.size] else seriesColor(s)
                    val start = slot * i + slot * .19f + if (chart.stacked) 0f else s * bar
                    val a = pos(base); val b = pos(base + v)
                    if (flat) canvas.drawRect(min(a, b), top + start, maxOf(a, b), top + start + bar, fill) else canvas.drawRect(left + start, min(a, b), left + start + bar, maxOf(a, b), fill)
                    if (chart.stacked) base += v
                }
            }
        } else {
            val floorAt = FloatArray(n)
            chart.series.forEachIndexed { s, series ->
                val path = Path(); var open = false
                val points = (0 until n).mapNotNull { i -> series.values.getOrNull(i)?.let { v -> val y = v + if (chart.stacked) floorAt[i] else 0f; if (chart.stacked) floorAt[i] = y; (left + slot * (i + .5f)) to pos(y) } }
                points.forEach { (x, y) -> if (open) path.lineTo(x, y) else path.moveTo(x, y); open = true }
                fill.color = seriesColor(s)
                if (chart.kind == ChartKind.AREA && points.isNotEmpty()) { path.lineTo(points.last().first, pos(0f)); path.lineTo(points.first().first, pos(0f)); path.close(); fill.alpha = 200 }
                else { fill.style = Paint.Style.STROKE; fill.strokeWidth = 2.25f * k; fill.strokeJoin = Paint.Join.ROUND }
                canvas.drawPath(path, fill)
                fill.style = Paint.Style.FILL; fill.alpha = 255
            }
        }
    }

    private fun axis(min: Float, max: Float): Triple<Float, Float, Float> {
        val span = (max - min).takeIf { it > 0f } ?: 1f
        val raw = span / 5
        val magnitude = 10.0.pow(floor(log10(raw.toDouble()))).toFloat()
        val step = listOf(1f, 2f, 5f, 10f).map { it * magnitude }.first { it >= raw * .999f }
        return Triple(floor(min / step) * step, ceil(max / step - .001f) * step, step)
    }

    private fun number(v: Float): String = if (abs(v - Math.round(v)) < .0005f) String.format(Locale.getDefault(), "%,d", Math.round(v)) else String.format(Locale.getDefault(), "%.2f", v).trimEnd('0')

    val PALETTE = listOf(0xFFC8452B.toInt(), 0xFF2F6B4F.toInt(), 0xFFB9770E.toInt(), 0xFF34495E.toInt(), 0xFF8A5A83.toInt(), 0xFF7A7A72.toInt())
}
