package com.kiteoffice.feature.home

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.engine.pdf.PageCorners
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Corners of the page, set by hand on the untouched picture. A magnifier shows what the finger covers. */
@Composable
internal fun ScanCrop(page: ScanPage, onCancel: () -> Unit, onUse: (PageCorners?) -> Unit) {
    val scope = rememberCoroutineScope()
    val image by produceState<ImageBitmap?>(null, page.source) {
        value = withContext(Dispatchers.IO) { runCatching { BitmapFactory.decodeFile(page.source.path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap() }.getOrNull() }
    }
    var corners by remember(page.id) { mutableStateOf(page.corners ?: PageCorners.WHOLE) }
    var grabbed by remember { mutableIntStateOf(-1) }
    var note by remember { mutableStateOf("Drag the corners onto the page") }
    BackHandler(onBack = onCancel)

    Column(Modifier.fillMaxSize().background(Color(0xFF111110)).pointerInput(Unit) { awaitEachGesture { awaitFirstDown() } }.statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            KiteIconButton(Icons.Rounded.Close, "Cancel", onCancel, tint = Color.White)
            Text(note, style = MaterialTheme.typography.titleSmall, color = Color.White, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
            KiteButton("Use", { onUse(corners.takeIf { it != PageCorners.WHOLE }) }, container = Color.White, content = Color.Black, compact = true)
        }
        Box(Modifier.weight(1f).fillMaxWidth().padding(22.dp), contentAlignment = Alignment.Center) {
            val picture = image
            if (picture == null) CircularProgressIndicator(Modifier.size(30.dp), color = Color.White) else {
                Canvas(
                    Modifier.aspectRatio(picture.width / picture.height.toFloat()).pointerInput(picture) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            fun at(i: Int) = Offset(corners.x[i] * size.width, corners.y[i] * size.height)
                            val near = (0..3).minBy { (at(it) - down.position).getDistance() }
                            if ((at(near) - down.position).getDistance() > 72.dp.toPx()) return@awaitEachGesture
                            down.consume(); grabbed = near
                            val offset = at(near) - down.position
                            drag(down.id) { change ->
                                change.consume()
                                val to = change.position + offset
                                val x = corners.x.copyOf(); val y = corners.y.copyOf()
                                x[near] = (to.x / size.width).coerceIn(0f, 1f); y[near] = (to.y / size.height).coerceIn(0f, 1f)
                                PageCorners(x, y).takeIf { it.usable }?.let { corners = it }
                            }
                            grabbed = -1
                        }
                    },
                ) {
                    drawImage(picture, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
                    val c = corners
                    fun at(i: Int) = Offset(c.x[i] * size.width, c.y[i] * size.height)
                    val shape = Path().apply { for (i in 0..3) at(i).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }; close() }
                    drawPath(Path().apply { op(Path().apply { addRect(Rect(Offset.Zero, size)) }, shape, PathOperation.Difference) }, Color.Black.copy(alpha = .5f))
                    drawPath(shape, Color.White, style = Stroke(2.dp.toPx()))
                    for (i in 0..3) { drawCircle(Color.White, 11.dp.toPx(), at(i)); drawCircle(Color(0xFFC8452B), 7.dp.toPx(), at(i)) }
                    if (grabbed >= 0) {
                        val spot = at(grabbed); val r = 54.dp.toPx()
                        val centre = Offset(if (spot.x < size.width / 2) size.width - r else r, r)
                        val part = (r / 2.4f / size.width * picture.width).roundToInt().coerceAtLeast(4)
                        val px = c.x[grabbed] * picture.width; val py = c.y[grabbed] * picture.height
                        clipPath(Path().apply { addOval(Rect(centre, r)) }) {
                            drawRect(Color.Black)
                            val left = (px - part).roundToInt().coerceAtLeast(0); val top = (py - part).roundToInt().coerceAtLeast(0)
                            val right = (px + part).roundToInt().coerceAtMost(picture.width); val bottom = (py + part).roundToInt().coerceAtMost(picture.height)
                            val zoom = r / part
                            if (right > left && bottom > top) drawImage(picture, IntOffset(left, top), IntSize(right - left, bottom - top),
                                IntOffset((centre.x + (left - px) * zoom).roundToInt(), (centre.y + (top - py) * zoom).roundToInt()), IntSize(((right - left) * zoom).roundToInt(), ((bottom - top) * zoom).roundToInt()))
                            for (n in listOf((grabbed + 1) % 4, (grabbed + 3) % 4)) { val way = at(n) - spot; drawLine(Color.White, centre, centre + way / way.getDistance().coerceAtLeast(1f) * r, 1.5.dp.toPx()) }
                        }
                        drawCircle(Color.White, r, centre, style = Stroke(2.dp.toPx()))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            KiteButton("Find the page", {
                val picture = image ?: return@KiteButton
                scope.launch {
                    val found = withContext(Dispatchers.Default) { PageDetect.inBitmap(picture.asAndroidBitmap()) }
                    if (found != null) { corners = found; note = "Drag the corners onto the page" } else note = "No clear page edges here. Drag the corners."
                }
            }, modifier = Modifier.weight(1f), container = Color.White.copy(alpha = .14f), content = Color.White)
            KiteButton("Whole picture", { corners = PageCorners.WHOLE }, modifier = Modifier.weight(1f), container = Color.White.copy(alpha = .14f), content = Color.White)
        }
    }
}
