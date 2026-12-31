package com.kiteoffice.feature.word

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.kiteoffice.core.design.Grip
import com.kiteoffice.core.design.Grips
import com.kiteoffice.core.design.ObjectHost
import com.kiteoffice.core.design.Pose
import com.kiteoffice.core.design.objectGestures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/** Paper is white in both themes, so what lies on it needs its own marking colour. */
private val MARK = Color(0xFFC8452B)

private class PageInput(val document: com.kiteoffice.engine.office.WordDocument, val header: String, val footer: String, val numbers: Boolean, val spacing: Float, val breaks: Set<String>)

/** The document as it prints: real pages with margins, headers and page ends. A tap opens the paragraph for writing, and the page follows. */
@Composable
internal fun WordPageView(state: WordEditorState, readOnly: Boolean, target: String?, onReached: () -> Unit, onReplacePicture: () -> Unit, modifier: Modifier) {
    var pages by remember(state) { mutableStateOf<WordPrintHelper.Pages?>(null) }
    LaunchedEffect(state) {
        val cache = WordPrintHelper.Cache()
        snapshotFlow { PageInput(state.document, state.effectiveHeaderText, state.effectiveFooterText, state.showPageNumbers, state.meta.lineSpacing.multiplier, state.meta.pageBreakIds) }.collectLatest { i ->
            if (pages != null) delay(40)
            pages = withContext(Dispatchers.Default) { WordPrintHelper.pages(i.document, i.header, i.footer, i.numbers, i.spacing, i.breaks, cache) }
        }
    }
    var open by remember(state) { mutableStateOf(false) }
    val chosen = state.selectedBlockId.takeIf { open && !readOnly }
    Column(modifier) {
        val shown = pages
        if (shown == null) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = com.kiteoffice.core.design.DocInk) }
        else PageList(state, shown, chosen, readOnly, target, onReached, { open = it }, Modifier.weight(1f).fillMaxWidth())
        if (chosen != null) EditCard(state, chosen, onReplacePicture) { open = false }
    }
}

@Composable
private fun PageList(state: WordEditorState, pages: WordPrintHelper.Pages, chosen: String?, readOnly: Boolean, target: String?, onReached: () -> Unit, onOpen: (Boolean) -> Unit, modifier: Modifier) {
    val focus = LocalFocusManager.current
    BoxWithConstraints(modifier.background(MaterialTheme.colorScheme.background).clipToBounds()) {
        val density = LocalDensity.current.density
        val viewW = constraints.maxWidth.toFloat(); val viewH = constraints.maxHeight.toFloat()
        val pad = 12 * density
        val fit = minOf(viewW - pad * 2, 860 * density) / pages.width
        val list = rememberLazyListState()
        var zoom by remember { mutableFloatStateOf(1f) }
        var pan by remember { mutableFloatStateOf(0f) }
        val k = fit * zoom
        val pageW = pages.width * k
        val pageH = (pages.height * k).roundToInt()
        val step = pageH + pad.roundToInt()
        fun widest(scale: Float) = (pages.width * scale + pad * 2 - viewW).coerceAtLeast(0f)
        fun left(scale: Float, at: Float) = if (widest(scale) > 0) pad - at.coerceIn(0f, widest(scale)) else (viewW - pages.width * scale) / 2
        fun scrolled() = list.firstVisibleItemIndex * step.toFloat() + list.firstVisibleItemScrollOffset

        /** Zooms so that what lies under [from] ends up under [to]. */
        val zoomTo by rememberUpdatedState { wanted: Float, from: Offset, to: Offset, top: Float ->
            val low = minOf(1f, (viewH - pad * 2) / (pages.height * fit))
            val z = wanted.coerceIn(low, 5f)
            val now = fit * zoom; val next = fit * z
            val oldStep = (pages.height * now).roundToInt() + pad.roundToInt(); val newStep = (pages.height * next).roundToInt() + pad.roundToInt()
            val x = (from.x - left(now, pan)) / now
            val c = (top + from.y - pad).coerceAtLeast(0f)
            val page = (c / oldStep).toInt().coerceIn(0, pages.count - 1)
            val y = (c - page * oldStep) / now * next
            pan = (pad - (to.x - x * next)).coerceIn(0f, widest(next))
            zoom = z
            val goal = (page * newStep + y - to.y + pad).coerceAtLeast(0f)
            list.requestScrollToItem((goal / newStep).toInt().coerceIn(0, pages.count - 1), (goal % newStep).toInt())
            goal
        }
        val scrolledNow by rememberUpdatedState(::scrolled)
        val picture = chosen?.let { id -> pages.document.blocks.firstOrNull { it.id == id && it.imageId != null } }
        val pictureHeld by rememberUpdatedState(picture != null)

        // Keeps the line that is being written in sight, also when the keyboard opens.
        val caret = chosen?.takeIf { picture == null }?.let { id -> remember(pages, id, state.caret) { pages.caret(id, state.caret) ?: pages.places(id).firstOrNull() } }
        LaunchedEffect(caret, viewH) {
            if (caret == null) return@LaunchedEffect
            val y = pad + caret.page * step + caret.top * k - scrolled(); val low = y + (caret.bottom - caret.top) * k
            if (y < 24 * density) list.animateScrollBy(y - 48 * density) else if (low > viewH - 24 * density) list.animateScrollBy(low - viewH + 64 * density)
            val x = left(k, pan) + caret.left * k
            if (x < pad) pan = (pan + x - pad * 3).coerceIn(0f, widest(k)) else if (x > viewW - pad) pan = (pan + x - viewW + pad * 3).coerceIn(0f, widest(k))
        }
        LaunchedEffect(target, pages) {
            val place = target?.let { pages.places(it).firstOrNull() } ?: return@LaunchedEffect
            list.animateScrollToItem(place.page, (place.top * k - viewH / 4).roundToInt().coerceAtLeast(0))
            onReached()
        }

        val sideways = rememberScrollableState { d -> val next = (pan - d).coerceIn(0f, widest(fit * zoom)); val used = pan - next; pan = next; used }
        var drag by remember { mutableStateOf<Pair<Int, Pose>?>(null) }
        var gap by remember { mutableStateOf<Triple<Int, Int, Float>?>(null) }
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(vertical = 12.dp),
            modifier = Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var top: Float? = null
                        while (true) {
                            var event = awaitPointerEvent(PointerEventPass.Initial)
                            // Two fingers on a selected picture belong to the picture.
                            if (pictureHeld) { event = awaitPointerEvent(PointerEventPass.Main); if (event.changes.any { it.isConsumed }) { if (event.changes.none { it.pressed }) break; continue } }
                            val on = event.changes.filter { it.pressed }
                            if (on.isEmpty()) break
                            if (on.size < 2) { if (top != null) event.changes.forEach { it.consume() }; continue }
                            val a = on[0]; val b = on[1]
                            val before = (a.previousPosition - b.previousPosition).getDistance(); val after = (a.position - b.position).getDistance()
                            if (before > 1f) top = zoomTo(zoom * after / before, (a.previousPosition + b.previousPosition) / 2f, (a.position + b.position) / 2f, top ?: scrolledNow())
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
                .scrollable(sideways, Orientation.Horizontal, enabled = widest(k) > 0),
        ) {
            items(pages.count, key = { it }) { i ->
                Box(Modifier.fillMaxWidth().height((step / density).dp).zIndex(if (drag?.first == i) 1f else 0f)) {
                    val live by rememberUpdatedState(pages)
                    val scale by rememberUpdatedState(k)
                    val held by rememberUpdatedState(picture)
                    val place = Modifier.wrapContentWidth(Alignment.Start, unbounded = true).offset { IntOffset(left(k, pan).roundToInt(), 0) }.size((pageW / density).dp, (pageH / density).dp)
                    // The page itself is drawn once and only moved after that.
                    Canvas(place.background(Color.White).border(.5.dp, Color(0x33000000)).clipToBounds().semantics { contentDescription = "Page ${i + 1} of ${pages.count}" }) {
                        drawIntoCanvas { c -> c.nativeCanvas.save(); c.nativeCanvas.scale(k, k); pages.draw(c.nativeCanvas, i); c.nativeCanvas.restore() }
                    }
                    Canvas(
                        place.pointerInput(i, readOnly) {
                            val host = object : ObjectHost {
                                var from: Pose? = null
                                var grip = Grip.MOVE
                                fun pose(): Pose? {
                                    val b = held ?: return null; val at = live.places(b.id).firstOrNull { it.page == i } ?: return null; val img = live.document.imageFor(b) ?: return null
                                    val full = Pose(0f, 0f, (img.widthEmu ?: 3_810_000L) / 12_700f, (img.heightEmu ?: 2_540_000L) / 12_700f, img.rotation)
                                    val shrunk = (at.right - at.left) / full.bounds.width
                                    return Pose((at.left + at.right) / 2 * scale, (at.top + at.bottom) / 2 * scale, full.w * shrunk * scale, full.h * shrunk * scale, img.rotation)
                                }
                                override fun selected() = if (readOnly) null else pose().also { from = it }
                                override val keepRatio get() = true
                                override val least get() = 12 * density
                                override fun grab(at: Offset): Pose? = null
                                override fun tap(at: Offset) {
                                    if (readOnly) return
                                    val hit = live.hit(i, at.x / scale, at.y / scale) ?: return
                                    state.selectedBlockId = hit.block
                                    if (hit.picture) focus.clearFocus()
                                    else if (hit.row >= 0) live.document.blocks.firstOrNull { it.id == hit.block }?.tableId?.let { state.cellFocus = WordCell(it, hit.row, hit.column) }
                                    else state.focusRequest = WordFocus(hit.block, hit.at)
                                    onOpen(true)
                                }
                                override fun doubleTap(at: Offset) {
                                    // The first of the two taps already opened a paragraph; zooming is for reading.
                                    if (readOnly) { val spot = Offset(left(scale, pan) + at.x, pad + i * step + at.y - scrolled()); zoomTo(if (zoom > 1.2f) 1f else 2f, spot, spot, scrolled()) } else tap(at)
                                }
                                override fun begin(grip: Grip) { this.grip = grip }
                                override fun change(pose: Pose, grip: Grip) {
                                    drag = i to pose
                                    if (this.grip != Grip.MOVE) return
                                    val y = i * step + pose.cy
                                    val page = (y / step).toInt().coerceIn(0, live.count - 1)
                                    gap = live.gap(page, (y - page * step) / scale, held?.id ?: return)?.let { Triple(page, it.first, it.second) }
                                    val seen = pad + y - scrolled()
                                    if (seen < 60 * density) list.dispatchRawDelta(-20f) else if (seen > viewH - 60 * density) list.dispatchRawDelta(20f)
                                }
                                override fun end() {
                                    val to = drag?.second; val f = from; val id = held?.id; val spot = gap
                                    drag = null; gap = null
                                    if (to == null || f == null || id == null) return
                                    state.beginPictureResize()
                                    if (grip != Grip.MOVE) { state.placePicture(id, to.w / scale / live.textWidth, to.angle); return }
                                    if (abs(to.cx - f.cx) > 32 * density) state.alignPicture(id, (to.cx / scale - live.left) / live.textWidth)
                                    if (spot != null) state.moveBlockTo(id, spot.second)
                                }
                            }
                            objectGestures { host }
                        },
                    ) {
                        if (chosen != null && picture == null) {
                            pages.places(chosen).filter { it.page == i }.forEach { drawRect(MARK, Offset((it.left - 8) * k, it.top * k), Size(1.5.dp.toPx(), (it.bottom - it.top) * k)) }
                            caret?.takeIf { it.page == i && it.left == it.right }?.let { drawRect(MARK, Offset(it.left * k, it.top * k), Size(1.5.dp.toPx(), (it.bottom - it.top) * k)) }
                        }
                        gap?.takeIf { it.first == i }?.let { drawRect(MARK, Offset(pages.left * k, it.third * k - 1.dp.toPx()), Size(pages.textWidth * k, 2.dp.toPx())) }
                        if (picture != null) {
                            val at = pages.places(picture.id).firstOrNull { it.page == i }; val img = pages.document.imageFor(picture)
                            if (at != null && img != null) {
                                val full = Pose(0f, 0f, (img.widthEmu ?: 3_810_000L).toFloat(), (img.heightEmu ?: 2_540_000L).toFloat(), img.rotation)
                                val shrunk = (at.right - at.left) * k / full.bounds.width
                                val rest = Pose((at.left + at.right) / 2 * k, (at.top + at.bottom) / 2 * k, full.w * shrunk, full.h * shrunk, img.rotation)
                                with(Grips) { drawGrips(drag?.takeIf { it.first == i }?.second ?: rest, MARK, true, true) }
                            }
                        }
                    }
                }
            }
        }
        if (pages.document.blocks.all { it.text.isEmpty() && it.imageId == null && it.tableId == null } && chosen == null && !readOnly) {
            Text("Tap the page to write", style = MaterialTheme.typography.bodyMedium, color = Color(0xFF6B6862), modifier = Modifier.align(Alignment.TopCenter).padding(top = 96.dp))
        }
        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = .88f), contentColor = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)) {
            val page by remember(step) { androidx.compose.runtime.derivedStateOf { ((list.firstVisibleItemIndex * step.toFloat() + list.firstVisibleItemScrollOffset + viewH / 2) / step).toInt().coerceIn(0, pages.count - 1) + 1 } }
            Text("$page / ${pages.count}", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp))
        }
    }
}

/** The chosen paragraph, table or picture, large enough to write in. */
@Composable
private fun EditCard(state: WordEditorState, id: String, onReplacePicture: () -> Unit, onDone: () -> Unit) {
    val focus = LocalFocusManager.current
    val block = state.document.blocks.firstOrNull { it.id == id } ?: return
    val table = block.tableId?.let { t -> state.document.tables.firstOrNull { it.id == t } }
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).heightIn(max = 190.dp).verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 10.dp, bottom = 10.dp)) {
                    key(block.id) {
                        val image = state.document.imageFor(block)
                        when {
                            image != null -> PictureChips(state, block, image, onReplacePicture)
                            table != null -> WordTableView(state, table, block.id, selected = true, readOnly = false)
                            block.note != null -> WordNoteRow(state, block, selected = true, readOnly = false)
                            else -> WordBlockEditorRow(state, block, selected = false, label = remember(state.document.blocks) { listLabels(state.document.blocks)[block.id] }, query = "", active = null, onFocus = { state.selectedBlockId = block.id })
                        }
                    }
                }
                TextButton(onClick = { focus.clearFocus(); onDone() }) { Text("Done") }
            }
        }
    }
}
