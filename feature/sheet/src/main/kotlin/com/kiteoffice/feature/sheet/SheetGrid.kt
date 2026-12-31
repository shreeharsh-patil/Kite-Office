package com.kiteoffice.feature.sheet

import androidx.compose.ui.geometry.Size
import com.kiteoffice.core.design.Pose
import com.kiteoffice.core.design.Grips
import com.kiteoffice.core.design.Grip
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.LruCache
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.design.ChartPainter
import com.kiteoffice.core.design.Manrope
import com.kiteoffice.core.design.SheetGreen
import com.kiteoffice.core.design.readableArgb
import com.kiteoffice.engine.office.CellAlign
import com.kiteoffice.engine.office.CellKey
import com.kiteoffice.engine.office.CellRange
import com.kiteoffice.engine.office.CellVertical
import com.kiteoffice.engine.office.FormulaEvaluator
import com.kiteoffice.engine.office.SheetObject
import com.kiteoffice.engine.office.SlideChart
import com.kiteoffice.engine.office.liveChart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot

private const val EMU = 9525f

/** Where the grid is scrolled to and how large it is shown. */
internal class GridView {
    var x by mutableFloatStateOf(0f)
    var y by mutableFloatStateOf(0f)
    var zoom by mutableFloatStateOf(1f)
    var reveal by mutableStateOf<CellKey?>(null)
}

/** Edges of rows and columns, in pixels. */
private class Edges(val cols: FloatArray, val rows: IntArray, val rowEdges: FloatArray, val frozenCols: Int, val frozenRows: Int, val head: Float, val top: Float) {
    val fixedX = cols[frozenCols]
    val fixedY = rowEdges[frozenRows]
    val place = HashMap<Int, Int>(rows.size * 2).apply { rows.forEachIndexed { i, r -> put(r, i) } }

    fun x(col: Int, v: GridView) = head + cols[col] - if (col >= frozenCols) v.x else 0f
    fun y(index: Int, v: GridView) = top + rowEdges[index] - if (index >= frozenRows) v.y else 0f
    private fun find(edges: FloatArray, at: Float): Int { val i = edges.binarySearch(at); return (if (i >= 0) i else -i - 2).coerceIn(0, edges.size - 2) }
    fun colAt(px: Float, v: GridView): Int { val p = px - head; return find(cols, if (p < fixedX) p.coerceAtLeast(0f) else p + v.x).let { c -> (c until cols.size - 1).firstOrNull { cols[it + 1] > cols[it] } ?: c } }
    fun rowAt(py: Float, v: GridView): Int { val p = py - top; return find(rowEdges, if (p < fixedY) p.coerceAtLeast(0f) else p + v.y) }
    /** The row that starts at or after a row a filter hides. */
    fun index(row: Int): Int = place[row] ?: rows.indexOfFirst { it >= row }.let { if (it < 0) rows.size - 1 else it }
}

private object SheetPictures {
    private val cache = object : LruCache<String, Bitmap>(48 * 1024) { override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024 }
    private fun key(path: String, bytes: ByteArray) = "$path#${System.identityHashCode(bytes)}"
    fun get(path: String, bytes: ByteArray): Bitmap? = cache.get(key(path, bytes))
    fun load(path: String, bytes: ByteArray): Boolean {
        if (get(path, bytes) != null) return true
        val info = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, info)
        if (info.outWidth <= 0) return false
        var sample = 1
        while (maxOf(info.outWidth, info.outHeight) / sample > 1600) sample *= 2
        val bitmap = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) }.getOrNull() ?: return false
        cache.put(key(path, bytes), bitmap)
        return true
    }
}

private class Ink(val paper: Int, val text: Int, val muted: Int, val grid: Int, val header: Int, val headerOn: Int, val accent: Int, val accentText: Int, val error: Int)

/** The whole sheet drawn on one canvas: cells, merges, borders, frozen panes, pictures and charts. */
@Composable
internal fun SheetGrid(state: SheetEditorState, view: GridView, readOnly: Boolean, onEditCell: () -> Unit, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val resolver = LocalFontFamilyResolver.current
    val regular = remember(resolver) { resolver.resolve(Manrope, FontWeight.Normal).value as? Typeface ?: Typeface.DEFAULT }
    val bold = remember(resolver) { resolver.resolve(Manrope, FontWeight.Bold).value as? Typeface ?: Typeface.DEFAULT_BOLD }
    val soft = sheetGreenSoftBg().toArgb()
    val ink = Ink(cs.surface.toArgb(), cs.onSurface.toArgb(), cs.onSurfaceVariant.toArgb(), cs.outlineVariant.toArgb(), cs.surfaceVariant.toArgb(), soft, SheetGreen.toArgb(), sheetGreenAccentText().toArgb(), cs.error.toArgb())
    val sheet = state.activeSheet
    val k = density * view.zoom

    val edges = remember(state.displayRows, state.columnWidths.toMap(), state.rowHeights.toMap(), sheet.hiddenCols, state.frozenRows, state.frozenCols, state.visibleColCount, k) {
        val cols = FloatArray(state.visibleColCount + 1)
        for (c in 0 until state.visibleColCount) cols[c + 1] = cols[c] + if (c in sheet.hiddenCols) 0f else (state.columnWidths[c] ?: SheetEditorState.DEFAULT_COL_WIDTH_DP) * k
        val rows = state.displayRows.toIntArray().let { if (it.isEmpty()) intArrayOf(0) else it }
        val rowEdges = FloatArray(rows.size + 1)
        for (i in rows.indices) rowEdges[i + 1] = rowEdges[i] + (state.rowHeights[rows[i]] ?: SheetEditorState.DEFAULT_ROW_HEIGHT_DP) * k
        Edges(cols, rows, rowEdges, state.frozenCols.coerceAtMost(state.visibleColCount - 1), rows.count { it < state.frozenRows }.coerceAtMost(rows.size - 1), SheetEditorState.ROW_HEADER_WIDTH_DP * k.coerceIn(density * .8f, density * 1.2f), 28f * k.coerceIn(density * .8f, density * 1.2f))
    }
    val now by rememberUpdatedState(edges)
    val locked by rememberUpdatedState(readOnly)
    var width by remember { mutableIntStateOf(0) }
    var height by remember { mutableIntStateOf(0) }
    fun clamp() {
        view.x = view.x.coerceIn(0f, (now.cols.last() - (width - now.head)).coerceAtLeast(0f))
        view.y = view.y.coerceIn(0f, (now.rowEdges.last() + 40 * density - (height - now.top)).coerceAtLeast(0f))
    }

    // Decoding happens off the main thread; the canvas is drawn again when a picture is ready.
    var pictures by remember { mutableIntStateOf(0) }
    LaunchedEffect(sheet.objects.mapNotNull { it.image }, state.workbook.media) {
        for (path in sheet.objects.mapNotNull { it.image }.distinct()) {
            val bytes = state.workbook.media[path] ?: continue
            if (withContext(Dispatchers.Default) { SheetPictures.load(path, bytes) }) pictures++
        }
    }
    val charts: Map<String, SlideChart> = remember(state.workbook, state.activeSheetIndex) {
        val withCharts = sheet.objects.filter { it.chart != null }
        if (withCharts.isEmpty()) emptyMap() else FormulaEvaluator(state.workbook).let { e -> withCharts.associate { it.id to (state.workbook.liveChart(it, e) ?: it.chart!!) } }
    }
    LaunchedEffect(view.reveal, edges, width, height) {
        val key = view.reveal ?: return@LaunchedEffect
        if (width == 0 || key.col >= edges.cols.size - 1) return@LaunchedEffect
        val i = edges.index(key.row)
        if (key.col >= edges.frozenCols) {
            val room = width - edges.head - edges.fixedX
            val left = edges.cols[key.col] - edges.fixedX
            val right = edges.cols[key.col + 1] - edges.fixedX
            if (left < view.x) view.x = left else if (right > view.x + room) view.x = minOf(left, right - room)
        }
        if (i >= edges.frozenRows) {
            val room = height - edges.top - edges.fixedY
            val above = edges.rowEdges[i] - edges.fixedY
            val below = edges.rowEdges[i + 1] - edges.fixedY
            if (above < view.y) view.y = above else if (below > view.y + room) view.y = minOf(above, below - room)
        }
        clamp()
        view.reveal = null
    }

    fun objectRect(o: SheetObject): RectF {
        val e = now
        val x = if (o.col < e.cols.size - 1) e.x(o.col, view) else e.head + e.cols.last() - view.x
        val y = if (o.row <= e.rows.last()) e.y(e.index(o.row), view) else e.top + e.rowEdges.last() - view.y
        val scale = density * view.zoom / EMU
        return RectF(x + o.dx * scale, y + o.dy * scale, x + (o.dx + o.widthEmu) * scale, y + (o.dy + o.heightEmu) * scale)
    }

    fun pose(o: SheetObject): Pose = objectRect(o).let { Pose.of(it.left, it.top, it.width(), it.height(), o.rotation) }

    /** Fixes an object's corner to the cell that is now under it. */
    fun drop(o: SheetObject, to: Pose): SheetObject {
        val e = now
        val left = to.left; val top = to.top
        val col = e.colAt(left.coerceAtLeast(e.head), view); val i = e.rowAt(top.coerceAtLeast(e.top), view)
        val scale = EMU / (density * view.zoom)
        return o.copy(widthEmu = (to.w * scale).toLong(), heightEmu = (to.h * scale).toLong(), rotation = to.angle, row = e.rows[i], col = col, dx = ((left - e.x(col, view)).coerceAtLeast(0f) * scale).toLong(), dy = ((top - e.y(i, view)).coerceAtLeast(0f) * scale).toLong())
    }

    val painter = remember { CellPainter() }
    var side by remember { mutableStateOf<Int?>(null) }
    val described = "${state.selectionRangeText}: ${state.cellStates[state.selectedKey]?.display.orEmpty().ifEmpty { "empty" }}"
    androidx.compose.foundation.Canvas(
        modifier.fillMaxSize().background(cs.surface).clipToBounds().semantics { contentDescription = "Sheet, $described" }
            .pointerInput(state) {
                val slop = viewConfiguration.touchSlop
                val decay = splineBasedDecay<Float>(this)
                var fling: Job? = null
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val downAt = android.os.SystemClock.uptimeMillis()
                    val moving = fling?.isActive == true
                    fling?.cancel()
                    val e = now
                    val start = down.position
                    val touch = 22 * density
                    fun keyAt(p: Offset) = CellKey(e.rows[e.rowAt(p.y.coerceAtLeast(e.top), view)], e.colAt(p.x.coerceAtLeast(e.head), view))
                    val area = state.selectedArea
                    val endCorner = Offset(e.x(area.right, view) + e.cols[area.right + 1] - e.cols[area.right], e.index(area.bottom).let { e.y(it, view) + e.rowEdges[it + 1] - e.rowEdges[it] })
                    val picked = state.activeSheet.objects.firstOrNull { it.id == state.selectedObject }
                    val inHead = start.x < e.head; val inTop = start.y < e.top

                    var mode = "scroll"
                    var grip: Grip? = null
                    var pair: Pair<Offset, Offset>? = null
                    var line = -1
                    if (!locked && !inHead && !inTop && picked != null) {
                        grip = Grips.hit(pose(picked), start, Size(size.width.toFloat(), size.height.toFloat()), density, picked.image != null, true)
                        if (grip != null) mode = "object"
                    }
                    if (!locked && mode == "scroll" && picked == null && !inHead && !inTop && hypot(start.x - endCorner.x, start.y - endCorner.y) < touch) mode = "range"
                    if (!locked && inTop && !inHead) { // A column's right edge can be dragged.
                        val c = e.colAt(start.x, view)
                        line = listOf(c, c - 1).firstOrNull { it >= 0 && abs(e.x(it, view) + e.cols[it + 1] - e.cols[it] - start.x) < 11 * density } ?: -1
                        if (line >= 0) mode = "column"
                    } else if (!locked && inHead && !inTop) {
                        val i = e.rowAt(start.y, view)
                        line = listOf(i, i - 1).firstOrNull { it >= 0 && abs(e.y(it, view) + e.rowEdges[it + 1] - e.rowEdges[it] - start.y) < 9 * density } ?: -1
                        if (line >= 0) mode = "row"
                    }

                    val tracker = VelocityTracker()
                    tracker.addPosition(down.uptimeMillis, start)
                    var dragging = false
                    var pinching = false
                    var last = start
                    val origin = picked?.let(::pose)
                    var size = 0f
                    var held = false
                    while (true) {
                        val event = if (!dragging && !pinching && !held && mode == "scroll" && !inHead && !inTop) {
                            // Counted from the first touch: a finger that trembles sends events all the time.
                            try { withTimeout((downAt + viewConfiguration.longPressTimeoutMillis - android.os.SystemClock.uptimeMillis()).coerceAtLeast(1)) { awaitPointerEvent() } } catch (_: PointerEventTimeoutCancellationException) {
                                held = true
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                keyAt(start).let { key -> if (key !in state.selectedArea) state.tapCell(key) }
                                state.showCellMenu = true
                                mode = if (locked) "scroll" else "range"
                                continue
                            }
                        } else awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size > 1) {
                            // Two fingers on the selected picture turn and resize it; anywhere else they zoom the sheet.
                            if (!locked && origin != null && (pair != null || (!pinching && origin.contains((pressed[0].position + pressed[1].position) / 2f, touch)))) {
                                if (pair == null) { pair = pressed[0].position to pressed[1].position; if (!dragging) state.beginObjectChange(); pinching = true }
                                state.changeObject(drop(picked, Grips.pinch(origin, pair.first, pair.second, pressed[0].position, pressed[1].position, picked.image != null, true, touch)))
                                event.changes.forEach { it.consume() }
                                continue
                            }
                            pinching = true
                            val factor = event.calculateZoom()
                            val centre = event.calculateCentroid()
                            if (centre != Offset.Unspecified && factor != 1f) {
                                val before = view.zoom
                                view.zoom = (before * factor).coerceIn(.5f, 2.5f)
                                val r = view.zoom / before
                                view.x = (view.x + centre.x - e.head) * r - (centre.x - e.head)
                                view.y = (view.y + centre.y - e.top) * r - (centre.y - e.top)
                                clamp()
                            }
                            event.changes.forEach { it.consume() }
                            continue
                        }
                        val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.first()
                        if (!change.pressed) break
                        if (pinching) { last = change.position; continue }
                        val p = change.position
                        if (!dragging && (p - start).getDistance() > slop) {
                            dragging = true
                            when (mode) {
                                "object" -> { state.beginObjectChange(); side = Grips.side(origin!!, Size(this@pointerInput.size.width.toFloat(), this@pointerInput.size.height.toFloat()), density) }
                                "column" -> { size = e.cols[line + 1] - e.cols[line]; state.beginSizeChange() }
                                "row" -> { size = e.rowEdges[line + 1] - e.rowEdges[line]; state.beginSizeChange() }
                            }
                        }
                        if (dragging) {
                            change.consume()
                            val by = p - last
                            when (mode) {
                                "scroll" -> { tracker.addPosition(change.uptimeMillis, p); if (!inHead) view.x -= by.x; if (!inTop) view.y -= by.y; clamp() }
                                "range" -> {
                                    if (p.x > this.size.width - touch) view.x += 10 * density else if (p.x < e.head + e.fixedX + touch && p.x < last.x) view.x -= 10 * density
                                    if (p.y > this.size.height - touch) view.y += 10 * density else if (p.y < e.top + e.fixedY + touch && p.y < last.y) view.y -= 10 * density
                                    clamp()
                                    state.selectCell(keyAt(p).row, keyAt(p).col, extendRange = true)
                                }
                                "object" -> if (origin != null) state.changeObject(drop(picked, Grips.drag(origin, grip!!, start, p, picked.image != null, touch / 2)))
                                "column" -> state.dragColumnWidth(line, (size + p.x - start.x) / (density * view.zoom))
                                "row" -> state.dragRowHeight(e.rows[line], (size + p.y - start.y) / (density * view.zoom))
                            }
                            last = p
                        }
                    }
                    if (dragging && mode == "scroll") {
                        val v = tracker.calculateVelocity()
                        fling = scope.launch {
                            launch { if (!inHead) { var was = 0f; AnimationState(0f, -v.x).animateDecay(decay) { view.x += value - was; was = value; clamp() } } }
                            launch { if (!inTop) { var was = 0f; AnimationState(0f, -v.y).animateDecay(decay) { view.y += value - was; was = value; clamp() } } }
                        }
                    }
                    side = null
                    if (dragging || pinching || held || moving) return@awaitEachGesture
                    // A tap.
                    val hit = if (inHead || inTop) null else state.activeSheet.objects.lastOrNull { pose(it).contains(start) }
                    when {
                        inHead && inTop -> state.selectAll()
                        inTop -> state.selectColumn(e.colAt(start.x, view))
                        inHead -> state.selectRow(e.rows[e.rowAt(start.y, view)])
                        hit != null && !locked -> state.pickObject(hit.id)
                        else -> {
                            val key = keyAt(start)
                            val again = key == state.selectedKey && state.rangeEndKey == null
                            state.tapCell(key)
                            if (again && !locked) onEditCell()
                        }
                    }
                }
            },
    ) {
        width = size.width.toInt(); height = size.height.toInt()
        pictures // read so that a decoded picture causes a redraw
        drawIntoCanvas { c ->
            painter.draw(c.nativeCanvas, state, edges, view, size.width, size.height, k, density, ink, regular, bold, !readOnly)
            val canvas = c.nativeCanvas
            for (o in sheet.objects) {
                val r = objectRect(o)
                if (o.rotation == 0f) if (r.right < 0 || r.bottom < 0 || r.left > size.width || r.top > size.height) continue
                canvas.save()
                canvas.clipRect(if (o.col < edges.frozenCols) edges.head else edges.head + edges.fixedX, if (edges.index(o.row) < edges.frozenRows) edges.top else edges.top + edges.fixedY, size.width, size.height)
                canvas.save()
                canvas.rotate(o.rotation, r.centerX(), r.centerY())
                painter.item(canvas, o, r, k, o.image?.let { p -> state.workbook.media[p]?.let { SheetPictures.get(p, it) } }, charts[o.id], ink, regular)
                canvas.restore()
                canvas.restore()
            }
            // The handles lie on top of everything, also of a chart that covers part of the picture.
            if (!readOnly) sheet.objects.firstOrNull { it.id == state.selectedObject }?.let { o -> with(Grips) { pose(o).let { p -> drawGrips(p, SheetGreen, o.image != null, true, side ?: Grips.side(p, this@Canvas.size, density)) } } }
        }
    }
}

private class CellPainter {
    private val fill = Paint()
    private val line = Paint().apply { style = Paint.Style.STROKE }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val round = Paint(Paint.ANTI_ALIAS_FLAG)
    private val image = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    fun draw(canvas: Canvas, state: SheetEditorState, e: Edges, v: GridView, w: Float, h: Float, k: Float, density: Float, ink: Ink, regular: Typeface, bold: Typeface, editing: Boolean) {
        val firstRow = e.rowAt(e.top + e.fixedY + 1, v).coerceAtLeast(e.frozenRows); val lastRow = e.rowAt(h, v)
        val firstCol = e.colAt(e.head + e.fixedX + 1, v).coerceAtLeast(e.frozenCols); val lastCol = e.colAt(w, v)
        val body = firstRow..lastRow; val side = 0 until e.frozenRows
        val across = firstCol..lastCol; val left = 0 until e.frozenCols
        val fx = e.head + e.fixedX; val fy = e.top + e.fixedY
        fun pane(l: Float, t: Float, r: Float, b: Float, rows: IntRange, cols: IntRange) {
            if (r <= l || b <= t || rows.isEmpty() || cols.isEmpty()) return
            canvas.save(); canvas.clipRect(l, t, r, b); cells(canvas, state, e, v, rows, cols, k, density, ink, regular, bold, editing); canvas.restore()
        }
        pane(fx, fy, w, h, body, across)
        pane(fx, e.top, w, fy, side, across)
        pane(e.head, fy, fx, h, body, left)
        pane(e.head, e.top, fx, fy, side, left)
        line.strokeWidth = 1.5f * density; line.color = ink.accent
        if (e.frozenRows > 0) canvas.drawLine(0f, fy, w, fy, line)
        if (e.frozenCols > 0) canvas.drawLine(fx, 0f, fx, h, line)

        // Headers.
        val area = state.selectedArea
        text.typeface = bold; text.textSize = 11 * k.coerceIn(density * .8f, density * 1.2f); text.textAlign = Paint.Align.CENTER; text.isUnderlineText = false; text.isStrikeThruText = false; text.textSkewX = 0f
        line.strokeWidth = maxOf(1f, density * .5f); line.color = ink.grid
        val base = (text.descent() + text.ascent()) / 2
        fill.color = ink.paper; canvas.drawRect(0f, 0f, w, e.top, fill); canvas.drawRect(0f, 0f, e.head, h, fill)
        fill.color = ink.header; canvas.drawRect(0f, 0f, w, e.top, fill); canvas.drawRect(0f, e.top, e.head, h, fill)
        fun heads(cols: IntRange, clip: Float) { canvas.save(); canvas.clipRect(clip, 0f, w, e.top); for (c in cols) { val x = e.x(c, v); val x2 = x + e.cols[c + 1] - e.cols[c]; if (x2 <= x) continue
            val on = c in area.left..area.right
            if (on) { fill.color = ink.headerOn; canvas.drawRect(x, 0f, x2, e.top, fill) }
            canvas.drawLine(x2, 0f, x2, e.top, line); text.color = if (on) ink.accentText else ink.muted; canvas.drawText(TextFormats.columnName(c), (x + x2) / 2, e.top / 2 - base, text) }; canvas.restore() }
        fun rows(items: IntRange, clip: Float) { canvas.save(); canvas.clipRect(0f, clip, e.head, h); for (i in items) { val y = e.y(i, v); val y2 = y + e.rowEdges[i + 1] - e.rowEdges[i]
            val on = e.rows[i] in area.top..area.bottom
            if (on) { fill.color = ink.headerOn; canvas.drawRect(0f, y, e.head, y2, fill) }
            canvas.drawLine(0f, y2, e.head, y2, line); text.color = if (on) ink.accentText else ink.muted; canvas.drawText("${e.rows[i] + 1}", e.head / 2, (y + y2) / 2 - base, text) }; canvas.restore() }
        heads(across, fx); heads(left, e.head); rows(body, fy); rows(side, e.top)
        line.color = ink.grid; canvas.drawLine(0f, e.top, w, e.top, line); canvas.drawLine(e.head, 0f, e.head, h, line)
    }

    private fun cells(canvas: Canvas, state: SheetEditorState, e: Edges, v: GridView, rows: IntRange, cols: IntRange, k: Float, density: Float, ink: Ink, regular: Typeface, bold: Typeface, editing: Boolean) {
        val merges = state.activeSheet.merges.filter { m -> m.top <= e.rows[rows.last] && m.bottom >= e.rows[rows.first] && m.left <= cols.last && m.right >= cols.first }
        fun merged(row: Int, col: Int) = merges.firstOrNull { row in it.top..it.bottom && col in it.left..it.right }
        fun right(c: Int) = e.x(c, v) + e.cols[c + 1] - e.cols[c]
        fun bottom(i: Int) = e.y(i, v) + e.rowEdges[i + 1] - e.rowEdges[i]
        fun box(m: CellRange): RectF { val c2 = m.right.coerceAtMost(e.cols.size - 2); return RectF(e.x(m.left, v), e.y(e.index(m.top), v), right(c2), bottom(e.index(m.bottom))) }
        // Fills first, then grid lines, then words, so that long text can run over empty neighbours.
        for (i in rows) for (c in cols) state.cellStates[CellKey(e.rows[i], c)]?.style?.backgroundArgb?.let { fill.color = it; canvas.drawRect(e.x(c, v), e.y(i, v), right(c), bottom(i), fill) }
        for (i in rows) for (c in cols) state.cellStates[CellKey(e.rows[i], c)]?.let { cell -> val part = cell.bar ?: return@let; val x = e.x(c, v) + 2 * k; fill.color = cell.barColor; canvas.drawRect(x, e.y(i, v) + 3 * k, x + (right(c) - x - 2 * k) * part, bottom(i) - 3 * k, fill) }
        line.strokeWidth = maxOf(1f, density * .5f); line.color = ink.grid
        for (i in rows) canvas.drawLine(e.x(cols.first, v), bottom(i), right(cols.last), bottom(i), line)
        for (c in cols) canvas.drawLine(right(c), e.y(rows.first, v), right(c), bottom(rows.last), line)
        for (m in merges) { val r = box(m); fill.color = state.cellStates[CellKey(m.top, m.left)]?.style?.backgroundArgb ?: ink.paper; canvas.drawRect(r.left + 1, r.top + 1, r.right, r.bottom, fill); line.color = ink.grid; canvas.drawRect(r, line) }
        val area = state.selectedArea
        val many = state.rangeEndKey != null
        if (many) { fill.color = (ink.accent and 0xFFFFFF) or 0x24000000; canvas.drawRect(box(area), fill) }
        for (i in rows) for (c in (cols.first - 8).coerceAtLeast(0)..cols.last) {
            val key = CellKey(e.rows[i], c)
            val cell = state.cellStates[key] ?: continue
            if (e.cols[c + 1] == e.cols[c]) continue
            if (c < cols.first && (cell.isNumeric || cell.style.wrap)) continue
            if (merged(key.row, c) != null) continue
            write(canvas, cell, RectF(e.x(c, v), e.y(i, v), right(c), bottom(i)), k, ink, regular, bold) { x2 ->
                // Room to the right while the cells there are empty.
                var n = c + 1; var x = x2
                while (n < e.cols.size - 1 && n < c + 9 && state.cellStates[CellKey(key.row, n)]?.display.isNullOrEmpty() && merged(key.row, n) == null) { x = right(n); n++ }
                x
            }
        }
        for (m in merges) state.cellStates[CellKey(m.top, m.left)]?.let { write(canvas, it, box(m), k, ink, regular, bold) { x -> x } }
        // Borders drawn in the file.
        line.strokeWidth = maxOf(1.5f, density)
        for (i in rows) for (c in cols) {
            val style = state.cellStates[CellKey(e.rows[i], c)]?.style ?: continue
            if (style.borders == 0) continue
            line.color = readableArgb(0xFF16150F.toInt(), style.backgroundArgb ?: ink.paper, ink.text)
            val l = e.x(c, v); val t = e.y(i, v); val r = right(c); val b = bottom(i)
            val m = merged(e.rows[i], c)
            if (style.borders and 1 != 0 && (m == null || m.left == c)) canvas.drawLine(l, t, l, b, line)
            if (style.borders and 2 != 0 && (m == null || m.top == e.rows[i])) canvas.drawLine(l, t, r, t, line)
            if (style.borders and 4 != 0 && (m == null || m.right == c)) canvas.drawLine(r, t, r, b, line)
            if (style.borders and 8 != 0 && (m == null || m.bottom == e.rows[i])) canvas.drawLine(l, b, r, b, line)
        }
        if (state.selectedObject != null) return
        state.pointedRange?.let { p -> line.strokeWidth = 1.5f * density; line.color = 0xFFC8452B.toInt(); canvas.drawRect(box(p), line) }
        val r = box(area)
        line.strokeWidth = 2 * density; line.color = ink.accent
        canvas.drawRect(r, line)
        if (editing) { round.color = ink.paper; canvas.drawCircle(r.right, r.bottom, 6 * density, round); round.color = ink.accent; canvas.drawCircle(r.right, r.bottom, 4.5f * density, round) }
    }

    private fun write(canvas: Canvas, cell: RenderedCell, r: RectF, k: Float, ink: Ink, regular: Typeface, bold: Typeface, room: (Float) -> Float) {
        val shown = cell.display
        if (shown.isEmpty()) return
        val style = cell.style
        val paper = style.backgroundArgb ?: ink.paper
        text.typeface = if (style.bold) bold else regular
        text.textSize = 13f * k * (style.fontSize ?: 11f) / 11f
        text.textSkewX = if (style.italic) -.2f else 0f
        text.isUnderlineText = style.underline; text.isStrikeThruText = style.strike
        text.textAlign = Paint.Align.LEFT
        val auto = if (style.backgroundArgb == null) ink.text else if (light(paper)) 0xFF16150F.toInt() else -1
        text.color = if (cell.isError) ink.error else style.foregroundArgb?.let { readableArgb(it, paper, auto) } ?: auto
        val pad = 5 * k
        val inner = (r.width() - pad * 2).coerceAtLeast(1f)
        val align = when (style.align) { CellAlign.AUTO -> if (cell.isError) CellAlign.CENTER else if (cell.isNumeric) CellAlign.RIGHT else CellAlign.LEFT; else -> style.align }
        val long = style.wrap || '\n' in shown
        canvas.save()
        if (long && !cell.isNumeric) {
            canvas.clipRect(r)
            val layout = StaticLayout.Builder.obtain(shown, 0, shown.length, text, inner.toInt().coerceAtLeast(1)).setIncludePad(false)
                .setAlignment(when (align) { CellAlign.CENTER -> Layout.Alignment.ALIGN_CENTER; CellAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE; else -> Layout.Alignment.ALIGN_NORMAL }).build()
            val y = when (style.vertical) { CellVertical.TOP -> r.top + 3 * k; CellVertical.MIDDLE -> r.centerY() - layout.height / 2f; CellVertical.BOTTOM -> r.bottom - layout.height - 3 * k }
            canvas.translate(r.left + pad, maxOf(y, r.top + 2 * k)); layout.draw(canvas)
        } else {
            val need = text.measureText(shown)
            val right = if (align == CellAlign.LEFT && need > inner && !cell.isNumeric && !cell.isError) room(r.right) else r.right
            canvas.clipRect(r.left, r.top, right, r.bottom)
            // Digits must never be cut off, because half a number reads as another number.
            val value = if (cell.isNumeric && need > inner) "#".repeat((inner / text.measureText("#")).toInt().coerceAtLeast(1)) else if (need > right - r.left - pad * 2) TextUtils.ellipsize(shown, text, right - r.left - pad * 2, TextUtils.TruncateAt.END).toString() else shown
            val wide = text.measureText(value)
            val x = when (align) { CellAlign.CENTER -> r.centerX() - wide / 2; CellAlign.RIGHT -> r.right - pad - wide; else -> r.left + pad }
            val tall = text.descent() - text.ascent()
            val y = when {
                r.height() < 44 * k || style.vertical == CellVertical.MIDDLE -> r.centerY() - (text.descent() + text.ascent()) / 2
                style.vertical == CellVertical.TOP -> r.top + 3 * k - text.ascent()
                else -> r.bottom - 5 * k - text.descent()
            }
            canvas.drawText(value, x, if (tall > r.height()) r.bottom - text.descent() else y, text)
        }
        canvas.restore()
    }

    fun item(canvas: Canvas, o: SheetObject, r: RectF, k: Float, bitmap: Bitmap?, chart: SlideChart?, ink: Ink, regular: Typeface) {
        if (o.image != null && bitmap != null) {
            val c = o.crop
            val part = if (c == null) Rect(0, 0, bitmap.width, bitmap.height) else Rect((c.left * bitmap.width).toInt(), (c.top * bitmap.height).toInt(), ((1 - c.right) * bitmap.width).toInt(), ((1 - c.bottom) * bitmap.height).toInt())
            canvas.drawBitmap(bitmap, part, r, image)
            return
        }
        fill.color = ink.paper; canvas.drawRect(r, fill)
        line.color = ink.grid; line.strokeWidth = 1.2f * k; canvas.drawRect(r, line)
        if (chart != null) {
            canvas.save(); canvas.translate(r.left, r.top); canvas.clipRect(0f, 0f, r.width(), r.height())
            ChartPainter.draw(canvas, chart, r.width(), r.height(), k, ink.text)
            canvas.restore()
            return
        }
        text.typeface = regular; text.textSize = 12 * k; text.color = if (o.label != null) ink.text else ink.muted; text.textSkewX = 0f; text.isUnderlineText = false; text.isStrikeThruText = false; text.textAlign = Paint.Align.LEFT
        val words = o.label ?: "This picture format can't be shown here. It stays in the file."
        val layout = StaticLayout.Builder.obtain(words, 0, words.length, text, (r.width() - 12 * k).toInt().coerceAtLeast(1)).setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build()
        canvas.save(); canvas.clipRect(r); canvas.translate(r.left + 6 * k, maxOf(r.top + 4 * k, r.centerY() - layout.height / 2f)); layout.draw(canvas); canvas.restore()
    }

    private fun light(argb: Int) = ((argb shr 16 and 255) * 3 + (argb shr 8 and 255) * 6 + (argb and 255)) / 10 > 130
}
