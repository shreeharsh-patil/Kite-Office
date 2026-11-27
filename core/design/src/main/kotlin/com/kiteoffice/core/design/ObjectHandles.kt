package com.kiteoffice.core.design

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Where an object lies: its centre, its size before turning, and its angle in degrees, clockwise. */
data class Pose(val cx: Float, val cy: Float, val w: Float, val h: Float, val angle: Float = 0f) {
    val centre get() = Offset(cx, cy)
    val left get() = cx - w / 2
    val top get() = cy - h / 2

    /** A point seen from the centre, with the turn undone. */
    fun local(p: Offset) = turned(p - centre, -angle)
    fun at(x: Float, y: Float) = centre + turned(Offset(x, y), angle)
    fun contains(p: Offset, slack: Float = 0f) = local(p).let { abs(it.x) <= maxOf(w / 2, slack) && abs(it.y) <= maxOf(h / 2, slack) }

    /** The upright box around the turned object. */
    val bounds: Rect
        get() {
            val a = Math.toRadians(angle.toDouble()); val c = abs(cos(a)).toFloat(); val s = abs(sin(a)).toFloat()
            val bw = w * c + h * s; val bh = w * s + h * c
            return Rect(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2)
        }

    companion object {
        fun of(left: Float, top: Float, w: Float, h: Float, angle: Float = 0f) = Pose(left + w / 2, top + h / 2, w, h, angle)
        fun turned(p: Offset, degrees: Float): Offset { val a = Math.toRadians(degrees.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat(); return Offset(p.x * c - p.y * s, p.x * s + p.y * c) }
        fun normal(degrees: Float): Float { val d = ((degrees % 360) + 360) % 360; return if (d > 180) d - 360 else d }
        /** Sticks to straight and diagonal angles when the finger is close to one. */
        fun snapped(degrees: Float): Float { val near = (degrees / 45).roundToInt() * 45f; return normal(if (abs(degrees - near) < 3.5f) near else degrees) }
    }
}

enum class Grip(val x: Int, val y: Int) { MOVE(0, 0), TURN(0, 0), TOP_LEFT(-1, -1), TOP_RIGHT(1, -1), BOTTOM_LEFT(-1, 1), BOTTOM_RIGHT(1, 1); val corner get() = x != 0 }

/** Handles for moving, resizing and turning an object. Every editor uses these, so they all feel the same. */
object Grips {
    private val SIDES = listOf(0 to -1, 0 to 1, 1 to 0, -1 to 0)

    /** The side with room for the round turning handle. */
    fun side(p: Pose, area: Size, density: Float): Int = SIDES.indices.firstOrNull { i -> turnAt(p, i, density).let { it.x > 12 * density && it.y > 12 * density && it.x < area.width - 12 * density && it.y < area.height - 12 * density } } ?: -1

    fun turnAt(p: Pose, side: Int, density: Float): Offset {
        val gap = 30 * density
        val (x, y) = SIDES.getOrNull(side) ?: return p.at(0f, -p.h / 2 + gap.coerceAtMost(p.h * .3f))
        return p.at(x * (p.w / 2 + gap), y * (p.h / 2 + gap))
    }

    fun hit(p: Pose, at: Offset, area: Size, density: Float, turn: Boolean, resize: Boolean): Grip? {
        val reach = 22 * density
        if (turn && (turnAt(p, side(p, area, density), density) - at).getDistance() < reach) return Grip.TURN
        val inside = p.contains(at, 14 * density)
        if (resize) {
            // On a small object the corners would cover everything and leave nothing to move it by.
            val near = if (inside) minOf(reach, maxOf(minOf(p.w, p.h) * .3f, 6 * density)) else reach
            Grip.entries.filter { it.corner }.minByOrNull { (corner(p, it) - at).getDistance() }?.let { if ((corner(p, it) - at).getDistance() < near) return it }
        }
        return if (inside) Grip.MOVE else null
    }

    fun corner(p: Pose, g: Grip) = p.at(g.x * p.w / 2, g.y * p.h / 2)

    /** The pose after dragging a handle from [start] to [now]. */
    fun drag(from: Pose, grip: Grip, start: Offset, now: Offset, keepRatio: Boolean, least: Float): Pose {
        val by = now - start
        if (grip == Grip.MOVE) return from.copy(cx = from.cx + by.x, cy = from.cy + by.y)
        if (grip == Grip.TURN) {
            fun angle(o: Offset) = Math.toDegrees(atan2(o.y - from.cy, o.x - from.cx).toDouble()).toFloat()
            return from.copy(angle = Pose.snapped(from.angle + angle(now) - angle(start)))
        }
        val d = Pose.turned(by, -from.angle)
        var w = from.w + d.x * grip.x; var h = from.h + d.y * grip.y
        if (keepRatio && from.w > 0 && from.h > 0) { val f = maxOf(w / from.w, h / from.h, least / minOf(from.w, from.h).coerceAtLeast(1f)); w = from.w * f; h = from.h * f }
        else { w = w.coerceAtLeast(minOf(least, from.w)); h = h.coerceAtLeast(minOf(least, from.h)) }
        // The opposite corner stays where it is, also when the object is turned.
        val c = from.centre + Pose.turned(Offset((w - from.w) / 2 * grip.x, (h - from.h) / 2 * grip.y), from.angle)
        return Pose(c.x, c.y, w, h, from.angle)
    }

    /** The pose after two fingers went from [a0], [b0] to [a], [b]. */
    fun pinch(from: Pose, a0: Offset, b0: Offset, a: Offset, b: Offset, turn: Boolean, resize: Boolean, least: Float): Pose {
        val was = b0 - a0; val now = b - a
        val f = if (!resize || was.getDistance() < 1f) 1f else (now.getDistance() / was.getDistance()).coerceIn(.05f, 20f).coerceAtLeast(minOf(1f, least / maxOf(from.w, from.h, 1f)))
        val d = if (!turn) 0f else Math.toDegrees((atan2(now.y, now.x) - atan2(was.y, was.x)).toDouble()).toFloat()
        val by = (a + b) / 2f - (a0 + b0) / 2f
        return Pose(from.cx + by.x, from.cy + by.y, from.w * f, from.h * f, if (turn) Pose.snapped(from.angle + d) else from.angle)
    }

    fun DrawScope.drawGrips(p: Pose, colour: Color, turn: Boolean, resize: Boolean, side: Int = side(p, size, density)) {
        // White handles would hide a white mark, as in the dark theme of the Word editor.
        val fill = if (colour.luminance() > .8f) Color(0xFF1C1B19) else Color.White
        if (turn) {
            val at = turnAt(p, side, density)
            val edge = SIDES.getOrNull(side)?.let { (x, y) -> p.at(x * p.w / 2, y * p.h / 2) } ?: at
            drawLine(colour, edge, at, 1.5.dp.toPx())
            drawCircle(fill, 11.dp.toPx(), at); drawCircle(colour, 11.dp.toPx(), at, style = Stroke(2.dp.toPx()))
            // An arrow going round.
            val r = 5.dp.toPx()
            drawArc(colour, -60f, 290f, false, at - Offset(r, r), Size(r * 2, r * 2), style = Stroke(1.8.dp.toPx()))
            val tip = at + Offset(cos(Math.toRadians(230.0)).toFloat() * r, sin(Math.toRadians(230.0)).toFloat() * r)
            drawCircle(colour, 2.4.dp.toPx(), tip)
        }
        rotate(p.angle, p.centre) { drawRect(colour, Offset(p.left, p.top), Size(p.w, p.h), style = Stroke(1.5.dp.toPx())) }
        if (resize) for (g in Grip.entries) if (g.corner) { val at = corner(p, g); drawCircle(fill, 6.5.dp.toPx(), at); drawCircle(colour, 6.5.dp.toPx(), at, style = Stroke(2.dp.toPx())) }
    }
}

/** What an editor tells [objectGestures] about its objects. Positions are in the pixels of the touched area. */
interface ObjectHost {
    /** The selected object, or null. */
    fun selected(): Pose?
    val turn: Boolean get() = true
    val resize: Boolean get() = true
    val keepRatio: Boolean get() = false
    val least: Float
    /** A finger started moving on something that is not selected. Select it and return its pose, or null to leave the touch to the page. */
    fun grab(at: Offset): Pose?
    fun tap(at: Offset)
    fun doubleTap(at: Offset) = tap(at)
    fun begin(grip: Grip) = Unit
    fun change(pose: Pose, grip: Grip)
    fun end() = Unit
}

/** One finger moves, resizes or turns; two fingers do all three at once. Touches that hit nothing are left for scrolling. */
suspend fun PointerInputScope.objectGestures(host: () -> ObjectHost) {
    var tapAt = 0L
    var tapPlace = Offset.Zero
    awaitEachGesture {
        val h = host()
        val down = awaitFirstDown(requireUnconsumed = false)
        val area = Size(size.width.toFloat(), size.height.toFloat())
        val start = down.position
        var from = h.selected()
        var grip = from?.let { Grips.hit(it, start, area, density, h.turn, h.resize) }
        var begun = false
        var pair: Pair<Offset, Offset>? = null
        var pinched = false
        try {
            while (true) {
                val event = awaitPointerEvent()
                val fingers = event.changes.filter { it.pressed }
                if (fingers.isEmpty()) break
                if (fingers.size >= 2) {
                    val a = fingers[0].position; val b = fingers[1].position
                    if (pair == null) {
                        from = h.selected()?.takeIf { p -> p.contains((a + b) / 2f, 40 * density) || p.contains(a, 20 * density) || p.contains(b, 20 * density) } ?: if (begun) from else h.grab((a + b) / 2f)
                        if (from == null) return@awaitEachGesture
                        if (!begun) { h.begin(Grip.TURN); begun = true }
                        pair = a to b; pinched = true
                    }
                    h.change(Grips.pinch(from!!, pair.first, pair.second, a, b, h.turn, h.resize, h.least), Grip.TOP_LEFT)
                    event.changes.forEach { it.consume() }
                    continue
                }
                // One finger left after a pinch: wait until it lifts, otherwise the object would jump.
                if (pinched) { event.changes.forEach { it.consume() }; continue }
                val now = event.changes.firstOrNull { it.id == down.id } ?: continue
                if (now.isConsumed && !begun) return@awaitEachGesture
                if (!begun) {
                    if ((now.position - start).getDistance() < viewConfiguration.touchSlop) continue
                    if (grip == null) { from = h.grab(start) ?: return@awaitEachGesture; grip = Grip.MOVE }
                    h.begin(grip); begun = true
                }
                now.consume()
                h.change(Grips.drag(from!!, grip!!, start, now.position, h.keepRatio, h.least), grip)
            }
            if (!begun) {
                val twice = down.uptimeMillis - tapAt < viewConfiguration.doubleTapTimeoutMillis && (tapPlace - start).getDistance() < 40 * density
                tapAt = if (twice) 0 else down.uptimeMillis; tapPlace = start
                if (twice) h.doubleTap(start) else h.tap(start)
            }
        } finally { if (begun) h.end() }
    }
}
