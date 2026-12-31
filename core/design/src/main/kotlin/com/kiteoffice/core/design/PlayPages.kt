package com.kiteoffice.core.design

import android.app.Activity
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PAGE_WIDTH = 1600

/**
 * Full screen reading for study: one page at a time, turned by swiping, by tapping an edge or by itself, and
 * read out if wanted. The screen stays on while it is open.
 */
@Composable
fun PlayPages(
    count: Int,
    start: Int,
    render: suspend (page: Int, widthPx: Int) -> Bitmap?,
    textOf: suspend (page: Int) -> String,
    onDismiss: (page: Int) -> Unit,
) {
    if (count <= 0) return
    val pager = rememberPagerState(initialPage = start.coerceIn(0, count - 1)) { count }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val reader = remember { ReadAloud(context) }
    DisposableEffect(reader) { onDispose { reader.close() } }
    var controls by remember { mutableStateOf(true) }
    var every by remember { mutableIntStateOf(0) }
    var reading by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var zoomed by remember { mutableStateOf(false) }

    fun turn(by: Int) = scope.launch { pager.animateScrollToPage((pager.currentPage + by).coerceIn(0, count - 1)) }

    // Turning by itself waits while the voice is reading or a page is zoomed in.
    LaunchedEffect(pager.settledPage, every, reading, zoomed) {
        if (every > 0 && !reading && !zoomed && pager.settledPage < count - 1) {
            delay(every * 1000L)
            pager.animateScrollToPage(pager.settledPage + 1)
        }
    }
    LaunchedEffect(reading, pager.settledPage) {
        if (!reading) return@LaunchedEffect
        val page = pager.settledPage
        val text = textOf(page)
        val end = if (text.isBlank()) ReadAloud.End.FINISHED else reader.say(text)
        if (end == ReadAloud.End.NO_VOICE) { note = "No reading voice is set up on this phone"; reading = false }
        else if (end == ReadAloud.End.FINISHED) {
            if (page < count - 1) pager.animateScrollToPage(page + 1) else reading = false
        }
    }

    Dialog(onDismissRequest = { onDismiss(pager.currentPage) }, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window ?: (view.context as? Activity)?.window
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), userScrollEnabled = !zoomed) { page ->
                val bitmap by produceState<Bitmap?>(null, page) { value = runCatching { render(page, PAGE_WIDTH) }.getOrNull() }
                var scale by remember { mutableFloatStateOf(1f) }
                var shift by remember { mutableStateOf(Offset.Zero) }
                if (pager.settledPage != page) { scale = 1f; shift = Offset.Zero }
                if (pager.settledPage == page) LaunchedEffect(scale > 1f) { zoomed = scale > 1f }
                Box(
                    Modifier.fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onDoubleTap = { scale = if (scale > 1f) 1f else 2.5f; shift = Offset.Zero },
                                onTap = { at ->
                                    when {
                                        scale == 1f && at.x < size.width * .25f -> turn(-1)
                                        scale == 1f && at.x > size.width * .75f -> turn(1)
                                        else -> controls = !controls
                                    }
                                },
                            )
                        }
                        // Only a zoomed page takes drags; otherwise they belong to the pager.
                        .then(
                            if (scale > 1f) Modifier.pointerInput(Unit) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    scale = (scale * zoom).coerceIn(1f, 5f)
                                    val x = size.width * (scale - 1) / 2
                                    val y = size.height * (scale - 1) / 2
                                    shift = if (scale == 1f) Offset.Zero else Offset((shift.x + pan.x).coerceIn(-x, x), (shift.y + pan.y).coerceIn(-y, y))
                                }
                            } else Modifier,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    val shown = bitmap
                    if (shown == null) CircularProgressIndicator()
                    else Image(
                        shown.asImageBitmap(), "Page ${page + 1}",
                        Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = shift.x; translationY = shift.y },
                        contentScale = ContentScale.Fit,
                    )
                }
            }
            if (controls) {
                Row(
                    Modifier.fillMaxWidth().background(Color(0xCC000000)).systemBarsPadding().padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton({ onDismiss(pager.currentPage) }) { Text("Close", color = Color.White) }
                    Text("${pager.currentPage + 1} / $count", color = Color.White)
                }
                Row(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0xCC000000)).systemBarsPadding().padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton({ every = when (every) { 0 -> 10; 10 -> 30; 30 -> 60; else -> 0 } }) {
                        Text(if (every == 0) "Auto turn: off" else "Auto turn: $every s", color = Color.White)
                    }
                    TextButton({ note = null; if (reading) { reading = false; reader.stop() } else reading = true }) {
                        Text(if (reading) "Stop reading" else "Read aloud", color = Color.White)
                    }
                }
            }
            note?.let { Text(it, color = Color.White, modifier = Modifier.align(Alignment.Center).background(Color(0xDD000000)).padding(16.dp)) }
        }
    }
}
