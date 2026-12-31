package com.kiteoffice.engine.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.hypot

class PageFinderTest {
    private val w = 180
    private val h = 240

    /** Draws a sheet with lines of print on a desk, with noise and light that falls off to one side. */
    private fun scene(x: FloatArray, y: FloatArray, paper: Int, desk: Int, noise: Int = 6, print: Boolean = true, grain: Boolean = false, seed: Long = 1): IntArray {
        val r = Random(seed)
        return IntArray(w * h) { i ->
            var sum = 0f
            for (s in 0..3) {
                val px = i % w + (s % 2) * .5f; val py = i / w + (s / 2) * .5f
                var inside = true
                for (k in 0..3) { val n = (k + 1) % 4; if ((x[n] - x[k]) * w * (py - y[k] * h) - (y[n] - y[k]) * h * (px - x[k] * w) < 0) inside = false }
                val left = x[0] * w; val top = y[0] * h
                sum += if (!inside) desk + (if (grain && (i / w / 6) % 2 == 0) 14f else 0f)
                else if (print && (py - top).toInt() % 9 in 3..5 && px - left > 14 && x[1] * w - px > 14 && (px * 7).toInt() % 5 != 0) paper - 110f else paper.toFloat()
            }
            (sum / 4 * (1f - .25f * (i % w) / w) + r.nextInt(noise * 2 + 1) - noise).toInt().coerceIn(0, 255)
        }
    }

    private fun check(x: FloatArray, y: FloatArray, picture: IntArray, within: Float = .03f) {
        val found = PageFinder.find(picture, w, h)
        assertNotNull("no page found", found)
        for (k in 0..3) assertTrue("corner $k is at ${found!!.x[k]}, ${found.y[k]} and not ${x[k]}, ${y[k]}", hypot(found.x[k] - x[k], found.y[k] - y[k]) < within)
    }

    @Test fun `finds a page lying straight`() {
        val x = floatArrayOf(.14f, .86f, .86f, .14f); val y = floatArrayOf(.12f, .12f, .88f, .88f)
        check(x, y, scene(x, y, 225, 90))
    }

    @Test fun `finds a page seen at an angle`() {
        val x = floatArrayOf(.24f, .78f, .92f, .08f); val y = floatArrayOf(.18f, .20f, .86f, .82f)
        check(x, y, scene(x, y, 215, 80))
    }

    @Test fun `finds a turned page`() {
        val x = floatArrayOf(.30f, .90f, .72f, .12f); val y = floatArrayOf(.12f, .24f, .86f, .74f)
        check(x, y, scene(x, y, 210, 100))
    }

    @Test fun `finds a page on a light desk`() {
        val x = floatArrayOf(.15f, .85f, .88f, .12f); val y = floatArrayOf(.15f, .14f, .87f, .88f)
        check(x, y, scene(x, y, 225, 185, noise = 4))
    }

    @Test fun `finds a page on a striped desk`() {
        val x = floatArrayOf(.15f, .85f, .88f, .12f); val y = floatArrayOf(.15f, .14f, .87f, .88f)
        check(x, y, scene(x, y, 215, 110, grain = true))
    }

    @Test fun `does not join two sheets into one`() {
        val x = floatArrayOf(.12f, .62f, .62f, .12f); val y = floatArrayOf(.10f, .10f, .56f, .56f)
        val below = floatArrayOf(.16f, .66f, .66f, .16f); val low = floatArrayOf(.66f, .66f, .94f, .94f)
        val first = scene(x, y, 225, 90); val second = scene(below, low, 225, 90)
        check(x, y, IntArray(w * h) { if (it / w < h * .6f) first[it] else second[it] })
    }

    @Test fun `sees no page on an empty desk or in noise`() {
        val away = floatArrayOf(-2f, -1.9f, -1.9f, -2f); val y = floatArrayOf(-2f, -2f, -1.9f, -1.9f)
        for (seed in 1L..8L) assertNull(PageFinder.find(scene(away, y, 200, 120, noise = 12, seed = seed), w, h))
    }

    @Test fun `is quick enough for a live picture`() {
        val x = floatArrayOf(.24f, .78f, .92f, .08f); val y = floatArrayOf(.18f, .20f, .86f, .82f)
        val picture = scene(x, y, 215, 80, grain = true)
        repeat(20) { PageFinder.find(picture, w, h) }
        val start = System.nanoTime(); repeat(20) { PageFinder.find(picture, w, h) }
        val each = (System.nanoTime() - start) / 20 / 1_000_000
        println("page finder: $each ms a picture")
        assertTrue("$each ms", each < 60)
    }

    @Test fun `takes a steady page once and then waits for the next`() {
        val page = PageCorners(floatArrayOf(.1f, .9f, .9f, .1f), floatArrayOf(.1f, .1f, .9f, .9f))
        fun moved(d: Float) = PageCorners(FloatArray(4) { page.x[it] + d }, page.y)
        val steady = SteadyPage(900); val look = IntArray(100) { it % 40 + 100 }; val other = IntArray(100) { (it * 37) % 90 + 100 }
        var t = 0L
        fun step(p: PageCorners?, l: IntArray = look): SteadyPage.Hint { t += 100; return steady.see(p, l, t) }
        assertEquals(SteadyPage.Hint.LOOKING, step(null))
        repeat(6) { assertEquals(SteadyPage.Hint.HOLD, step(moved(it * .05f))) }
        repeat(5) { step(page) }
        step(null) // one frame without a page does not matter
        assertTrue((1..12).any { step(moved(.004f * (it % 2))) == SteadyPage.Hint.TAKE })
        steady.taken(look)
        repeat(30) { assertEquals(SteadyPage.Hint.NEXT, step(page)) }
        assertTrue("a new sheet in the same place is taken", (1..15).any { step(page, other) == SteadyPage.Hint.TAKE })
        steady.taken(other)
        repeat(8) { step(null) }
        assertTrue("the page is taken again after it was lifted", (1..15).any { step(page, other) == SteadyPage.Hint.TAKE })
    }
}
