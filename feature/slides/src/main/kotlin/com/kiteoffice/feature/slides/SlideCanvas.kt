package com.kiteoffice.feature.slides

import androidx.compose.ui.graphics.drawscope.clipRect
import com.kiteoffice.core.design.objectGestures
import com.kiteoffice.core.design.Pose
import com.kiteoffice.core.design.ObjectHost
import com.kiteoffice.core.design.Grips
import com.kiteoffice.core.design.Grip
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kiteoffice.core.design.SlidesOrange
import com.kiteoffice.engine.office.Deck
import com.kiteoffice.engine.office.Slide
import com.kiteoffice.engine.office.SlideBlock
import kotlin.math.abs

internal const val SLIDE_ASPECT_RATIO = 16f / 9f

/** A slide that cannot be edited: reading view, thumbnails and the slideshow. */
@Composable
internal fun SlidePreviewSurface(
    deck: Deck,
    slide: Slide,
    defaultBackgroundArgb: Int,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
) {
    val loaded by SlideImages.version.collectAsState()
    val description = remember(slide) { slide.blocks.joinToString(". ") { it.text }.take(400) }
    Canvas(modifier.aspectRatio(deck.aspectRatio).clip(RoundedCornerShape(cornerRadius)).semantics { contentDescription = description }) {
        loaded // read here so that the slide is drawn again
        drawIntoCanvas { SlidePainter.draw(it.nativeCanvas, size.width, size.height, deck, slide, defaultBackgroundArgb) }
    }
}

@Composable
internal fun InteractiveSlideCanvas(
    deck: Deck,
    slide: Slide,
    defaultBackgroundArgb: Int,
    selectedBlockId: String?,
    onSelectBlock: (String?) -> Unit,
    onOpenBlock: (String) -> Unit,
    onDragStart: () -> Unit,
    onPlaceBlock: (id: String, x: Float, y: Float, width: Float, height: Float, angle: Float, snap: Boolean) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val loaded by SlideImages.version.collectAsState()
    var moving by remember { mutableStateOf<String?>(null) }
    val current by rememberUpdatedState(slide)
    val selectedId by rememberUpdatedState(selectedBlockId)
    val select by rememberUpdatedState(onSelectBlock)
    val open by rememberUpdatedState(onOpenBlock)
    val start by rememberUpdatedState(onDragStart)
    val place by rememberUpdatedState(onPlaceBlock)
    val end by rememberUpdatedState(onDragEnd)

    Box(
        modifier
            .aspectRatio(deck.aspectRatio)
            .shadow(6.dp, RoundedCornerShape(4.dp), clip = false, ambientColor = Color.Black.copy(alpha = .16f), spotColor = Color.Black.copy(alpha = .2f))
            .background(Color(slide.backgroundArgb ?: defaultBackgroundArgb))
            .border(.5.dp, Color.Black.copy(alpha = .12f)),
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .semantics { contentDescription = "Slide" }
                .pointerInput(Unit) {
                    val host = object : ObjectHost {
                        var id: String? = null
                        val w get() = size.width.toFloat(); val h get() = size.height.toFloat()
                        fun chosen() = current.blocks.firstOrNull { it.id == (id ?: selectedId) }
                        fun find(at: Offset) = hit(current.blocks, at, w, h, 12.dp.toPx())
                        override fun selected(): Pose? { id = null; return chosen()?.pose(w, h) }
                        override val turn get() = chosen()?.canTurn == true
                        override val keepRatio get() = chosen()?.isPicture == true
                        override val least get() = .03f * w
                        override fun grab(at: Offset) = find(at)?.let { select(it.id); id = it.id; it.pose(w, h) }
                        override fun tap(at: Offset) {
                            val found = find(at)
                            // A second tap on the same thing opens it, as does the first tap on an empty title or text box.
                            if (found != null && (found.id == selectedId || (found.placeholderType != null && found.text.isEmpty()))) { select(found.id); open(found.id) } else select(found?.id)
                        }
                        override fun doubleTap(at: Offset) { find(at)?.let { select(it.id); open(it.id) } }
                        override fun begin(grip: Grip) { if (grip == Grip.MOVE) moving = id ?: selectedId; start() }
                        override fun change(pose: Pose, grip: Grip) { place(id ?: selectedId ?: return, pose.left / w, pose.top / h, pose.w / w, pose.h / h, pose.angle, grip == Grip.MOVE) }
                        override fun end() { end.invoke(); id = null; moving = null }
                    }
                    objectGestures { host }
                },
        ) {
            loaded // read here so that the slide is drawn again
            // The slide ends at its edge; the handles of what reaches over it stay visible.
            clipRect { drawIntoCanvas { SlidePainter.draw(it.nativeCanvas, size.width, size.height, deck, slide, defaultBackgroundArgb, editing = true) } }
            slide.blocks.firstOrNull { it.id == moving }?.let { b ->
                val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                if (abs(b.x + b.width / 2 - .5f) < .002f) drawLine(SlidesOrange, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.5.dp.toPx(), pathEffect = dash)
                if (abs(b.y + b.height / 2 - .5f) < .002f) drawLine(SlidesOrange, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.5.dp.toPx(), pathEffect = dash)
            }
            slide.blocks.firstOrNull { it.id == selectedBlockId }?.let { b -> with(Grips) { drawGrips(b.pose(size.width, size.height), SlidesOrange, b.canTurn, true) } }
        }
    }
}

private val SlideBlock.canTurn get() = table == null && chart == null
private fun SlideBlock.pose(w: Float, h: Float) = Pose.of(x * w, y * h, width * w, height * h, if (canTurn) rotation else 0f)

/** The front-most block under a finger. Thin things such as lines get some room around them. */
private fun hit(blocks: List<SlideBlock>, point: Offset, w: Float, h: Float, slack: Float): SlideBlock? = blocks.lastOrNull { b ->
    b.pose(w, h).contains(point, slack)
}

@Composable
internal fun ShapeGlyph(shapeType: String, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = android.graphics.Color.argb(color.alpha, color.red, color.green, color.blue)
            if (shapeType == "line") { style = android.graphics.Paint.Style.STROKE; strokeWidth = 2.dp.toPx() }
        }
        drawIntoCanvas { it.nativeCanvas.drawPath(ShapePaths.path(shapeType, size.width, size.height), paint) }
    }
}

/** The object under a double tap in the reading view, so that editing starts with it selected. */
internal fun blockAt(slide: Slide, at: Offset, w: Float, h: Float): String? = hit(slide.blocks, at, w, h, 24f)?.id
