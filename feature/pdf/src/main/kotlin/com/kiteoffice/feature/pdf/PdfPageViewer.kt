package com.kiteoffice.feature.pdf

import com.kiteoffice.engine.pdf.PdfLink
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.offset
import com.kiteoffice.engine.pdf.PdfCoordinateMapper
import com.kiteoffice.core.design.objectGestures
import com.kiteoffice.core.design.Pose
import com.kiteoffice.core.design.PdfRed
import com.kiteoffice.core.design.ObjectHost
import com.kiteoffice.core.design.Grips
import com.kiteoffice.core.design.Grip
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kiteoffice.engine.pdf.PdfAnnotationDraft
import com.kiteoffice.engine.pdf.PdfNormalizedRect
import com.kiteoffice.engine.pdf.PdfPageInfo
import com.kiteoffice.engine.pdf.PdfPageRenderer
import com.kiteoffice.engine.pdf.PdfPoint
import kotlinx.coroutines.CancellationException
import kotlin.math.roundToInt

/**
 * Visible-page-first PDF viewer backed by Android PdfRenderer + bounded LRU cache.
 * Supports pinch-to-zoom, horizontal pan when zoomed, double-tap zoom toggle, and
 * live interactive overlays for highlights, ink strokes, text notes, and signature stamps.
 */
@Composable
fun PdfPageViewer(
    pages: List<PdfPageInfo>,
    renderer: PdfPageRenderer,
    renderVersion: Int,
    listState: LazyListState,
    toolMode: PdfToolMode,
    pendingAnnotations: List<PdfAnnotationDraft>,
    highlightColorArgb: Int,
    inkColorArgb: Int,
    zoom: Float,
    onZoomChange: (Float) -> Unit,
    onHighlightAdded: (Int, PdfNormalizedRect) -> Unit,
    onInkStrokeAdded: (Int, List<PdfPoint>) -> Unit,
    onTextNoteRequested: (Int, PdfPoint) -> Unit,
    onSignatureRequested: (Int, PdfPoint) -> Unit,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onChangeStart: () -> Unit,
    onChange: (PdfAnnotationDraft) -> Unit,
    modifier: Modifier = Modifier,
    links: Map<Int, List<PdfLink>> = emptyMap(),
    onLink: (PdfLink) -> Unit = {},
) {
    var panX by remember { mutableFloatStateOf(0f) }
    val currentZoom by rememberUpdatedState(zoom)
    val isDarkCanvas = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val readingBackdrop = if (isDarkCanvas) Color(0xFF0C0C0C) else Color(0xFFE9E8E5)

    val changeZoom by rememberUpdatedState(onZoomChange)
    val held by rememberUpdatedState(selectedId)

    LaunchedEffect(zoom) {
        if (zoom <= 1.01f) panX = 0f
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(readingBackdrop)
            .clipToBounds()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    // What lay between the fingers when they came down stays between them.
                    var anchor: ZoomAnchor? = null
                    var apart = 1f
                    while (true) {
                        var event = awaitPointerEvent(PointerEventPass.Initial)
                        // Two fingers on selected markup turn and resize that instead.
                        if (held != null && anchor == null) {
                            event = awaitPointerEvent(PointerEventPass.Main)
                            if (event.changes.any { it.isConsumed }) { if (event.changes.none { it.pressed }) break; continue }
                        }
                        val on = event.changes.filter { it.pressed }
                        if (on.isEmpty()) break
                        if (on.size < 2) { if (anchor != null) event.changes.forEach { it.consume() }; continue }
                        val middle = (on[0].position + on[1].position) / 2f
                        val distance = (on[0].position - on[1].position).getDistance().coerceAtLeast(1f)
                        val a = anchor ?: ZoomAnchor.at(listState, middle, currentZoom, panX, size.width.toFloat()).also { anchor = it; apart = distance }
                        val next = (a.zoom * distance / apart).coerceIn(1f, 5f)
                        changeZoom(next)
                        panX = a.place(listState, middle, next, size.width.toFloat())
                        event.changes.forEach { it.consume() }
                    }
                }
            },
    ) {
        val density = LocalDensity.current
        val availableWidthPx = with(density) { (maxWidth - 24.dp).toPx().roundToInt().coerceAtLeast(240) }
        val viewWidth = constraints.maxWidth.toFloat()
        val sideways = rememberScrollableState { d -> val most = (currentZoom - 1f) * viewWidth / 2; val next = (panX + d).coerceIn(-most, most); val used = next - panX; panX = next; used }
        val rawRenderWidth = (availableWidthPx * zoom.coerceAtMost(2.2f)).roundToInt().coerceIn(320, 2200)
        // Quantize render width to 256 px buckets so smooth pinch zooming does not spam PdfRenderer.
        val renderBucketWidthPx = (((rawRenderWidth + 127) / 256) * 256).coerceIn(320, 2200)

        LazyColumn(
            state = listState,
            userScrollEnabled = toolMode == PdfToolMode.VIEW,
            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 76.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .scrollable(sideways, Orientation.Horizontal, enabled = toolMode == PdfToolMode.VIEW && zoom > 1.01f),
        ) {
            itemsIndexed(
                items = pages,
                key = { index, info -> "$index-${info.widthPt}-${info.heightPt}" },
            ) { pageIndex, pageInfo ->
                val pageAnnotations = pendingAnnotations.filter { it.pageIndex == pageIndex }
                val cardWidth = (maxWidth - 20.dp) * zoom
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Box(Modifier.wrapContentWidth(Alignment.CenterHorizontally, unbounded = true).offset { IntOffset(panX.roundToInt(), 0) }.width(cardWidth)) {
                PdfPageCard(
                    pageIndex = pageIndex,
                    pageInfo = pageInfo,
                    renderer = renderer,
                    renderVersion = renderVersion,
                    targetWidthPx = renderBucketWidthPx,
                    toolMode = toolMode,
                    annotations = pageAnnotations,
                    highlightColorArgb = highlightColorArgb,
                    inkColorArgb = inkColorArgb,
                    isDarkCanvas = isDarkCanvas,
                    onDoubleTap = {
                        val next = if (currentZoom > 1.2f) 1f else 2f
                        val middle = Offset(viewWidth / 2, listState.layoutInfo.viewportSize.height / 2f)
                        val a = ZoomAnchor.at(listState, middle, currentZoom, panX, viewWidth)
                        onZoomChange(next)
                        panX = a.place(listState, middle, next, viewWidth)
                    },
                    onHighlightAdded = { rect -> onHighlightAdded(pageIndex, rect) },
                    onInkStrokeAdded = { pts -> onInkStrokeAdded(pageIndex, pts) },
                    onTextNoteRequested = { pt -> onTextNoteRequested(pageIndex, pt) },
                    onSignatureRequested = { pt -> onSignatureRequested(pageIndex, pt) },
                    selectedId = selectedId,
                    onSelect = onSelect,
                    onChangeStart = onChangeStart,
                    onChange = onChange,
                    links = links[pageIndex].orEmpty(),
                    onLink = onLink,
                )
                }
                }
            }
        }
    }
}

/** The spot of the document under the fingers: a page, how far down it, and how far from the middle. */
private class ZoomAnchor(val zoom: Float, private val page: Int, private val down: Float, private val tall: Float, private val aside: Float) {
    /** Scrolls so that the spot lies at [to] again, and returns the sideways shift that belongs to it. */
    fun place(list: LazyListState, to: Offset, next: Float, width: Float): Float {
        val top = to.y - list.layoutInfo.beforeContentPadding - down * tall * next / zoom
        list.requestScrollToItem(page, -top.roundToInt())
        val most = (next - 1f) * width / 2
        return (to.x - width / 2 - aside * next / zoom).coerceIn(-most, most)
    }

    companion object {
        fun at(list: LazyListState, at: Offset, zoom: Float, pan: Float, width: Float): ZoomAnchor {
            val info = list.layoutInfo
            val y = at.y - info.beforeContentPadding
            val item = info.visibleItemsInfo.lastOrNull { it.offset <= y } ?: info.visibleItemsInfo.firstOrNull() ?: return ZoomAnchor(zoom, 0, 0f, 1f, 0f)
            return ZoomAnchor(zoom, item.index, (y - item.offset) / item.size.coerceAtLeast(1), item.size.toFloat(), at.x - width / 2 - pan)
        }
    }
}

/** Like detectDragGestures, but starts where the finger came down and not where it was recognised as a drag. */
private suspend fun PointerInputScope.dragsFromTouch(onStart: (Offset) -> Unit, onMove: (Offset) -> Unit, onEnd: () -> Unit, onCancel: () -> Unit) = awaitEachGesture {
    val down = awaitFirstDown()
    val first = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
    onStart(down.position)
    onMove(first.position)
    if (drag(first.id) { onMove(it.position); it.consume() }) onEnd() else onCancel()
}

@Composable
private fun PdfPageCard(
    pageIndex: Int,
    pageInfo: PdfPageInfo,
    renderer: PdfPageRenderer,
    renderVersion: Int,
    targetWidthPx: Int,
    toolMode: PdfToolMode,
    annotations: List<PdfAnnotationDraft>,
    highlightColorArgb: Int,
    inkColorArgb: Int,
    isDarkCanvas: Boolean,
    onDoubleTap: () -> Unit,
    onHighlightAdded: (PdfNormalizedRect) -> Unit,
    onInkStrokeAdded: (List<PdfPoint>) -> Unit,
    onTextNoteRequested: (PdfPoint) -> Unit,
    onSignatureRequested: (PdfPoint) -> Unit,
    selectedId: String?,
    onSelect: (String?) -> Unit,
    onChangeStart: () -> Unit,
    onChange: (PdfAnnotationDraft) -> Unit,
    links: List<PdfLink>,
    onLink: (PdfLink) -> Unit,
) {
    val areas by rememberUpdatedState(links)
    val follow by rememberUpdatedState(onLink)
    val shown by rememberUpdatedState(annotations)
    val chosen by rememberUpdatedState(selectedId)
    val select by rememberUpdatedState(onSelect)
    val changeStart by rememberUpdatedState(onChangeStart)
    val change by rememberUpdatedState(onChange)
    val info by rememberUpdatedState(pageInfo)
    // The frame while a finger is on it; a drawn line has no angle of its own to keep.
    var livePose by remember { mutableStateOf<Pose?>(null) }
    var liveSide by remember { mutableIntStateOf(0) }
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentOnHighlightAdded by rememberUpdatedState(onHighlightAdded)
    val currentOnInkStrokeAdded by rememberUpdatedState(onInkStrokeAdded)
    val currentOnTextNoteRequested by rememberUpdatedState(onTextNoteRequested)
    val currentOnSignatureRequested by rememberUpdatedState(onSignatureRequested)
    val aspect = (pageInfo.widthPt / pageInfo.heightPt.coerceAtLeast(1f)).coerceIn(0.25f, 4f)
    var bitmap by remember(pageIndex, renderVersion) {
        mutableStateOf<Bitmap?>(renderer.getCachedBitmap(pageIndex, targetWidthPx))
    }
    var renderError by remember(pageIndex, renderVersion) { mutableStateOf<String?>(null) }

    LaunchedEffect(pageIndex, renderVersion, targetWidthPx) {
        renderer.getCachedBitmap(pageIndex, targetWidthPx)?.let {
            bitmap = it
            renderError = null
            return@LaunchedEffect
        }
        try {
            renderError = null
            bitmap = renderer.renderPage(pageIndex, targetWidthPx)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            renderError = e.message ?: "Could not render page."
        }
    }

    var pageSize by remember { mutableStateOf(IntSize(1, 1)) }
    var draftRectStart by remember { mutableStateOf<PdfPoint?>(null) }
    var draftRectEnd by remember { mutableStateOf<PdfPoint?>(null) }
    var draftStroke by remember { mutableStateOf<List<PdfPoint>>(emptyList()) }

    Surface(
        shape = RoundedCornerShape(4.dp),
        color = Color.White,
        shadowElevation = if (isDarkCanvas) 8.dp else 5.dp,
        border = BorderStroke(0.5.dp, if (isDarkCanvas) Color(0xFF2C2C2B) else Color(0xFFD5D4D0)),
        modifier = Modifier.fillMaxWidth().aspectRatio(aspect),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onSizeChanged { if (it.width > 0 && it.height > 0) pageSize = it }
                .pointerInput(toolMode) {
                    when (toolMode) {
                        PdfToolMode.VIEW, PdfToolMode.TEXT_NOTE, PdfToolMode.SIGNATURE -> {
                            val host = object : ObjectHost {
                                var held: PdfAnnotationDraft? = null
                                var from: Pose? = null
                                val w get() = size.width.toFloat(); val h get() = size.height.toFloat()
                                fun find(at: Offset, any: Boolean) = shown.lastOrNull { (any || it !is PdfAnnotationDraft.Highlight) && it.touched(at, w, h, info, 16.dp.toPx()) }
                                fun hold(a: PdfAnnotationDraft?): Pose? { held = a; from = a?.pose(w, h, info); return from }
                                override fun selected() = hold(shown.firstOrNull { it.id == chosen })
                                override val turn get() = held?.canTurn == true
                                override val resize get() = held?.canResize == true
                                override val keepRatio get() = held is PdfAnnotationDraft.SignatureStamp
                                override val least get() = .03f * w
                                override fun grab(at: Offset) = hold(find(at, any = false))?.also { select(held!!.id) }
                                override fun tap(at: Offset) {
                                    val found = find(at, any = true)
                                    val x = at.x / w; val y = at.y / h
                                    val link = if (toolMode == PdfToolMode.VIEW) areas.firstOrNull { x >= it.area.left && x <= it.area.right && y >= it.area.top && y <= it.area.bottom } else null
                                    when {
                                        found != null -> select(found.id)
                                        link != null -> follow(link)
                                        toolMode == PdfToolMode.TEXT_NOTE -> currentOnTextNoteRequested(at.toNorm(size))
                                        toolMode == PdfToolMode.SIGNATURE -> currentOnSignatureRequested(at.toNorm(size))
                                        else -> select(null)
                                    }
                                }
                                override fun doubleTap(at: Offset) { if (toolMode == PdfToolMode.VIEW && find(at, any = true) == null) currentOnDoubleTap() else tap(at) }
                                override fun begin(grip: Grip) { changeStart(); from?.let { liveSide = Grips.side(it, Size(w, h), density) } }
                                override fun change(pose: Pose, grip: Grip) { val a = held ?: return; val f = from ?: return; livePose = pose; change(a.placed(f, pose, w, h)) }
                                override fun end() { livePose = null }
                            }
                            objectGestures { host }
                        }
                        PdfToolMode.HIGHLIGHT -> dragsFromTouch(
                            onStart = { offset ->
                                val pt = offset.toNorm(pageSize)
                                draftRectStart = pt
                                draftRectEnd = pt
                            },
                            onMove = { at -> draftRectEnd = at.toNorm(pageSize) },
                            onEnd = {
                                val s = draftRectStart
                                val e = draftRectEnd
                                if (s != null && e != null) {
                                    currentOnHighlightAdded(PdfNormalizedRect(s.x, s.y, e.x, e.y).normalized())
                                }
                                draftRectStart = null
                                draftRectEnd = null
                            },
                            onCancel = {
                                draftRectStart = null
                                draftRectEnd = null
                            },
                        )
                        PdfToolMode.DRAW -> dragsFromTouch(
                            onStart = { offset ->
                                draftStroke = listOf(offset.toNorm(pageSize))
                            },
                            onMove = { at -> draftStroke = draftStroke + at.toNorm(pageSize) },
                            onEnd = {
                                if (draftStroke.size >= 2) {
                                    currentOnInkStrokeAdded(draftStroke)
                                }
                                draftStroke = emptyList()
                            },
                            onCancel = { draftStroke = emptyList() },
                        )
                    }
                },
        ) {
            val currentBmp = bitmap
            when {
                currentBmp != null && !currentBmp.isRecycled -> {
                    Image(
                        bitmap = currentBmp.asImageBitmap(),
                        contentDescription = "Page ${pageIndex + 1}",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                renderError != null -> {
                    Text(
                        renderError ?: "Render error",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.align(Alignment.Center).padding(16.dp),
                    )
                }
                else -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        color = PdfRed,
                        strokeWidth = 2.5.dp,
                    )
                }
            }

            // Signature PNG bitmaps decoded lazily once per draft id.
            annotations.filterIsInstance<PdfAnnotationDraft.SignatureStamp>().forEach { stamp ->
                androidx.compose.runtime.key(stamp.id) {
                    val sigBmp = remember(stamp.id) {
                        BitmapFactory.decodeByteArray(stamp.pngBytes, 0, stamp.pngBytes.size)
                    }
                    if (sigBmp != null) {
                        Image(
                            bitmap = sigBmp.asImageBitmap(),
                            contentDescription = "Signature",
                            contentScale = ContentScale.FillBounds,
                            modifier = with(LocalDensity.current) {
                                Modifier
                                    .offset { IntOffset((stamp.rect.left * pageSize.width).roundToInt(), (stamp.rect.top * pageSize.height).roundToInt()) }
                                    .requiredSize((stamp.rect.width * pageSize.width).toDp(), (stamp.rect.height * pageSize.height).toDp())
                                    .graphicsLayer { rotationZ = stamp.rotation }
                            },
                        )
                    }
                }
            }

            // Pending vector annotations + live drag preview.
            Canvas(Modifier.fillMaxSize()) {
                for (ann in annotations) {
                    when (ann) {
                        is PdfAnnotationDraft.Highlight -> {
                            val r = ann.rect.normalized()
                            drawRect(
                                color = Color(ann.colorArgb).copy(alpha = ann.opacity),
                                topLeft = Offset(r.left * size.width, r.top * size.height),
                                size = Size(r.width * size.width, r.height * size.height),
                            )
                        }
                        is PdfAnnotationDraft.InkStroke -> {
                            if (ann.points.size >= 2) {
                                val path = Path().apply {
                                    moveTo(ann.points.first().x * size.width, ann.points.first().y * size.height)
                                    for (i in 1 until ann.points.size) {
                                        lineTo(ann.points[i].x * size.width, ann.points[i].y * size.height)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = Color(ann.colorArgb),
                                    style = Stroke(width = 2.6f * size.width / pageInfo.widthPt, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                )
                            }
                        }
                        is PdfAnnotationDraft.TextNote -> {
                            // The same label that is written into the page when it is saved.
                            val box = ann.pose(size.width, size.height, pageInfo)!!
                            val k = size.width / pageInfo.widthPt
                            drawRect(Color(ann.colorArgb), Offset(box.left, box.top), Size(box.w, box.h))
                            drawIntoCanvas {
                                val ink = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; textSize = 8.5f * k; typeface = android.graphics.Typeface.DEFAULT_BOLD }
                                it.nativeCanvas.drawText(PdfCoordinateMapper.noteLabel(ann), box.left + 6 * k, box.top + 14 * k, ink)
                            }
                        }
                        is PdfAnnotationDraft.SignatureStamp -> Unit
                    }
                }

                annotations.firstOrNull { it.id == selectedId }?.let { a ->
                    val live = livePose
                    val pose = (if (live != null && a is PdfAnnotationDraft.InkStroke) live else a.pose(size.width, size.height, pageInfo)) ?: return@let
                    // A note is a red box itself, so its frame keeps a little distance.
                    val frame = if (a is PdfAnnotationDraft.TextNote) pose.copy(w = pose.w + 10.dp.toPx(), h = pose.h + 10.dp.toPx()) else pose
                    with(Grips) { drawGrips(frame, PdfRed, a.canTurn, a.canResize, if (live != null) liveSide else Grips.side(pose, size, density)) }
                }

                // Live highlight rectangle preview
                val ds = draftRectStart
                val de = draftRectEnd
                if (ds != null && de != null) {
                    val r = PdfNormalizedRect(ds.x, ds.y, de.x, de.y).normalized()
                    drawRect(
                        color = Color(highlightColorArgb).copy(alpha = 0.35f),
                        topLeft = Offset(r.left * size.width, r.top * size.height),
                        size = Size(r.width * size.width, r.height * size.height),
                    )
                }

                // Live ink stroke preview
                if (draftStroke.size >= 2) {
                    val path = Path().apply {
                        moveTo(draftStroke.first().x * size.width, draftStroke.first().y * size.height)
                        for (i in 1 until draftStroke.size) {
                            lineTo(draftStroke[i].x * size.width, draftStroke[i].y * size.height)
                        }
                    }
                    drawPath(
                        path = path,
                        color = Color(inkColorArgb),
                        style = Stroke(width = 2.6f * size.width / pageInfo.widthPt, cap = StrokeCap.Round, join = StrokeJoin.Round),
                    )
                }
            }

            // Subtle corner page index marker
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color(0x99161616),
                modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
            ) {
                Text(
                    "${pageIndex + 1}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

private fun Offset.toNorm(size: IntSize): PdfPoint = PdfPoint(
    x = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
    y = (y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f),
)
