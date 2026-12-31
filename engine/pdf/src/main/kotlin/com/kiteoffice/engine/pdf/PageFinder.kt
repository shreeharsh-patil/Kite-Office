package com.kiteoffice.engine.pdf

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** Corners of a sheet of paper as fractions of the picture: top left, top right, bottom right, bottom left. */
data class PageCorners(val x: FloatArray, val y: FloatArray, val certainty: Float = 1f) {
    fun farthest(other: PageCorners): Float = (0..3).maxOf { hypot(x[it] - other.x[it], y[it] - other.y[it]) }

    /** Share of the picture that lies inside. */
    val area: Float get() { var sum = 0f; for (i in 0..3) { val j = (i + 1) % 4; sum += x[i] * y[j] - x[j] * y[i] }; return abs(sum) / 2 }

    fun towards(other: PageCorners, share: Float) = PageCorners(
        FloatArray(4) { x[it] + (other.x[it] - x[it]) * share }, FloatArray(4) { y[it] + (other.y[it] - y[it]) * share }, other.certainty,
    )

    /** False when the corners cross over or fold in, which cannot be straightened. */
    val usable: Boolean
        get() = area > .01f && (0..3).all { i ->
            val a = (i + 1) % 4; val b = (i + 2) % 4
            (x[a] - x[i]) * (y[b] - y[a]) - (y[a] - y[i]) * (x[b] - x[a]) > .0005f
        }

    override fun equals(other: Any?) = other is PageCorners && x.contentEquals(other.x) && y.contentEquals(other.y)
    override fun hashCode() = x.contentHashCode() * 31 + y.contentHashCode()

    companion object {
        val WHOLE = PageCorners(floatArrayOf(0f, 1f, 1f, 0f), floatArrayOf(0f, 0f, 1f, 1f), 0f)
    }
}

/**
 * Finds the outline of a sheet of paper in a small grey picture (about 240 pixels on the long side).
 * It collects straight edges, then looks for the four that enclose the largest well supported sheet.
 */
object PageFinder {
    private const val ANGLES = 90
    private const val STEP = Math.PI / ANGLES
    private val COS = FloatArray(ANGLES) { cos(it * STEP).toFloat() }
    private val SIN = FloatArray(ANGLES) { sin(it * STEP).toFloat() }

    private class Line(val angle: Int, val rho: Float, val votes: Float) { val c = COS[angle]; val s = SIN[angle] }

    fun find(grey: IntArray, w: Int, h: Int): PageCorners? {
        if (w < 40 || h < 40 || grey.size < w * h) return null
        val soft = blur(blur(grey, w, h), w, h)
        val gx = FloatArray(w * h); val gy = FloatArray(w * h); val mag = FloatArray(w * h)
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            val dx = soft[i - w + 1] + 2 * soft[i + 1] + soft[i + w + 1] - soft[i - w - 1] - 2 * soft[i - 1] - soft[i + w - 1]
            val dy = soft[i + w - 1] + 2 * soft[i + w] + soft[i + w + 1] - soft[i - w - 1] - 2 * soft[i - w] - soft[i - w + 1]
            gx[i] = dx.toFloat(); gy[i] = dy.toFloat(); mag[i] = hypot(gx[i], gy[i])
        }
        val sorted = mag.copyOf().also { it.sort() }
        // A page full of print has many strong edges; the limit keeps its faint border in the running.
        val floor = sorted[(sorted.size * .80f).toInt()].coerceIn(14f, 44f)
        // Strong print must not drown out a faint paper edge, so every edge counts about the same.
        val cap = floor * 2.5f

        val reach = hypot(w.toFloat(), h.toFloat())
        val bins = (reach * 2 / RHO).toInt() + 3
        val votes = FloatArray(ANGLES * bins)
        for (y in 2 until h - 2) for (x in 2 until w - 2) {
            val i = y * w + x; val m = mag[i]
            if (m < floor) continue
            val ux = gx[i] / m; val uy = gy[i] / m
            val ox = ux.roundToInt(); val oy = uy.roundToInt()
            if (mag[i + oy * w + ox] > m || mag[i - oy * w - ox] >= m) continue
            var a = atan2(uy, ux).toDouble(); if (a < 0) a += Math.PI
            val mid = (a / STEP).roundToInt()
            for (d in -3..3) {
                val t = ((mid + d) % ANGLES + ANGLES) % ANGLES
                votes[t * bins + ((x * COS[t] + y * SIN[t] + reach) / RHO).roundToInt()] += minOf(m, cap) * (1f - abs(d) * .15f)
            }
        }

        val lines = peaks(votes, bins, reach, floor * minOf(w, h) * .16f)
        if (lines.size < 4) return null
        fun strong(x: Float, y: Float, l: Line): Boolean {
            for (k in -2..2) {
                val px = (x + l.c * k).roundToInt(); val py = (y + l.s * k).roundToInt()
                if (px !in 1 until w - 1 || py !in 1 until h - 1) continue
                val i = py * w + px
                if (mag[i] >= floor * .8f && abs(gx[i] * l.c + gy[i] * l.s) > mag[i] * .88f) return true
            }
            return false
        }
        fun light(x: Float, y: Float) = soft[y.roundToInt().coerceIn(0, h - 1) * w + x.roundToInt().coerceIn(0, w - 1)]

        val pairs = ArrayList<IntArray>()
        for (i in lines.indices) for (j in i + 1 until lines.size) {
            val turn = abs(lines[i].angle - lines[j].angle).let { minOf(it, ANGLES - it) }
            if (turn <= 13) pairs += intArrayOf(i, j)
        }
        var best: PageCorners? = null; var bestScore = 0f
        val qx = FloatArray(4); val qy = FloatArray(4)
        for (p in pairs.indices) for (q in p + 1 until pairs.size) {
            val a = lines[pairs[p][0]]; val b = lines[pairs[p][1]]; val c = lines[pairs[q][0]]; val d = lines[pairs[q][1]]
            if (a === c || a === d || b === c || b === d) continue
            if (abs(a.c * c.c + a.s * c.s) > .5f || abs(b.c * d.c + b.s * d.s) > .5f) continue
            val ring = arrayOf(a to c, c to b, b to d, d to a)
            var fits = true
            for (k in 0..3) {
                val (l, m) = ring[k]; val det = l.c * m.s - l.s * m.c
                if (abs(det) < .3f) { fits = false; break }
                qx[k] = (l.rho * m.s - m.rho * l.s) / det; qy[k] = (l.c * m.rho - m.c * l.rho) / det
                if (qx[k] < -w * .04f || qx[k] > w * 1.04f || qy[k] < -h * .04f || qy[k] > h * 1.04f) { fits = false; break }
            }
            if (!fits) continue
            var area = 0f; var shortest = Float.MAX_VALUE
            for (k in 0..3) { val n = (k + 1) % 4; area += qx[k] * qy[n] - qx[n] * qy[k]; shortest = minOf(shortest, hypot(qx[n] - qx[k], qy[n] - qy[k])) }
            area = abs(area) / 2 / (w * h)
            if (area < .1f || shortest < minOf(w, h) * .18f || area.pow(.25f) * 1.25f < bestScore) continue
            val mx = qx.average().toFloat(); val my = qy.average().toFloat()
            var least = 1f; var sum = 0f; var brighter = 0; var asked = 0
            // Side k runs from corner k to corner k+1, along the line both corners share.
            for (k in 0..3) {
                val n = (k + 1) % 4; val l = ring[k].second
                var on = 0
                for (t in 1..SAMPLES) {
                    val f = t / (SAMPLES + 1f)
                    val x = qx[k] + (qx[n] - qx[k]) * f; val y = qy[k] + (qy[n] - qy[k]) * f
                    if (strong(x, y, l)) on++
                    val inward = if ((mx - x) * l.c + (my - y) * l.s > 0) 5f else -5f
                    asked++; if (light(x + l.c * inward, y + l.s * inward) > light(x - l.c * inward, y - l.s * inward) + 2) brighter++
                }
                val share = on / SAMPLES.toFloat(); least = minOf(least, share); sum += share
            }
            if (least < .5f || sum < 2.8f) continue
            val inside = brighter / asked.toFloat()
            // Unbroken sides count for more than size: two sheets side by side must not become one.
            val score = area.pow(.25f) * (sum / 4).pow(2.5f) * (.75f + .5f * inside)
            if (score > bestScore) { bestScore = score; best = ordered(qx, qy, w, h, sum / 4 * (.6f + .4f * inside)) }
        }
        return best?.takeIf { it.usable }
    }

    private fun peaks(votes: FloatArray, bins: Int, reach: Float, least: Float): List<Line> {
        val found = ArrayList<Line>()
        val copy = votes
        // Upright and level edges have their own quota, so a striped table cannot crowd out the sides of the page.
        val left = intArrayOf(16, 16)
        while (left[0] + left[1] > 0) {
            var top = -1
            for (t in 0 until ANGLES) {
                if (left[if (t in ANGLES / 4 until ANGLES * 3 / 4) 0 else 1] == 0) continue
                for (i in t * bins until (t + 1) * bins) if (top < 0 || copy[i] > copy[top]) top = i
            }
            if (top < 0 || copy[top] < least) break
            val angle = top / bins; val bin = top % bins
            left[if (angle in ANGLES / 4 until ANGLES * 3 / 4) 0 else 1]--
            // The middle of the bump is finer than one bin.
            var sum = 0f; var moment = 0f
            for (d in -1..1) if (bin + d in 0 until bins) { val v = copy[angle * bins + bin + d]; sum += v; moment += v * d }
            found += Line(angle, (bin + moment / sum) * RHO - reach, copy[top])
            for (da in -5..5) {
                val raw = angle + da; val t = (raw % ANGLES + ANGLES) % ANGLES
                // Past the end of the half circle the same line has its distance negated.
                val centre = if (raw in 0 until ANGLES) bin else (2 * reach / RHO).roundToInt() - bin
                for (db in -4..4) if (centre + db in 0 until bins) copy[t * bins + centre + db] = 0f
            }
        }
        return found
    }

    private fun ordered(qx: FloatArray, qy: FloatArray, w: Int, h: Int, certainty: Float): PageCorners {
        val mx = qx.average(); val my = qy.average()
        val ring = (0..3).sortedBy { atan2(qy[it] - my, qx[it] - mx) }
        // Clockwise on the screen, starting with the corner nearest to the top left.
        val first = (0..3).minBy { qx[ring[it]] / w + qy[ring[it]] / h }
        val order = IntArray(4) { ring[(first + it) % 4] }
        return PageCorners(FloatArray(4) { (qx[order[it]] / w).coerceIn(0f, 1f) }, FloatArray(4) { (qy[order[it]] / h).coerceIn(0f, 1f) }, certainty.coerceIn(0f, 1f))
    }

    private fun blur(src: IntArray, w: Int, h: Int): IntArray {
        val out = src.copyOf()
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val i = y * w + x
            out[i] = (src[i - w - 1] + src[i - w] * 2 + src[i - w + 1] + src[i - 1] * 2 + src[i] * 4 + src[i + 1] * 2 + src[i + w - 1] + src[i + w] * 2 + src[i + w + 1] + 8) shr 4
        }
        return out
    }

    private const val RHO = 1.5f
    private const val SAMPLES = 32
}

/** Decides when the camera has been held still over a page for long enough to take the picture by itself. */
class SteadyPage(private val holdMs: Long = 900) {
    enum class Hint { LOOKING, CLOSER, HOLD, TAKE, NEXT }

    /** The outline to draw; it follows the page without trembling. */
    var outline: PageCorners? = null; private set
    var progress = 0f; private set
    private var still: PageCorners? = null
    private var since = 0L
    private var frames = 0
    private var missed = 0
    private var taken: PageCorners? = null
    private var takenLook: IntArray? = null

    fun see(found: PageCorners?, look: IntArray, now: Long): Hint {
        if (found == null) {
            // One bad frame does not start the count again.
            if (++missed > 3) { outline = null; restart(null, now); if (missed > 5) taken = null }
            return if (taken != null) Hint.NEXT else if (outline != null) Hint.HOLD else Hint.LOOKING
        }
        missed = 0
        outline = outline?.takeIf { it.farthest(found) < .15f }?.towards(found, .45f) ?: found
        taken?.let { t -> if (t.farthest(found) > .09f || differs(look)) taken = null else { progress = 0f; restart(found, now); return Hint.NEXT } }
        if (found.area < .16f) { restart(found, now); return Hint.CLOSER }
        val anchor = still
        if (anchor == null || anchor.farthest(found) > .03f) { restart(found, now); return Hint.HOLD }
        still = anchor.towards(found, .2f); frames++
        progress = ((now - since).toFloat() / holdMs).coerceIn(0f, 1f)
        return if (progress >= 1f && frames >= 4) Hint.TAKE else Hint.HOLD
    }

    /** After a picture the same page is not taken again until it is moved or swapped for another. */
    fun taken(look: IntArray) { taken = outline ?: still; takenLook = look; restart(null, 0) }

    private fun restart(from: PageCorners?, now: Long) { still = from; since = now; frames = 0; progress = 0f }

    /** Compares coarse pictures of the frame, with overall brightness taken out. */
    private fun differs(look: IntArray): Boolean {
        val old = takenLook ?: return true
        if (old.size != look.size) return true
        val shift = look.average() - old.average()
        return look.indices.sumOf { abs(look[it] - old[it] - shift) } / look.size > 9.0
    }
}
