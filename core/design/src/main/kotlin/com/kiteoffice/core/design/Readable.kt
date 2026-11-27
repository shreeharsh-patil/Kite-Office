package com.kiteoffice.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

/** Dark ink on a dark page (or white on white) is moved towards [ink] until it can be read; the file keeps its own colour. */
fun Color.readableOn(paper: Color, ink: Color): Color {
    fun contrast(a: Color): Float { val x = a.luminance() + .05f; val y = paper.luminance() + .05f; return maxOf(x, y) / minOf(x, y) }
    var c = this
    var step = 0
    while (contrast(c) < 3f && step++ < 8) c = Color(c.red + (ink.red - c.red) * .3f, c.green + (ink.green - c.green) * .3f, c.blue + (ink.blue - c.blue) * .3f)
    return c
}

fun readableArgb(argb: Int, paper: Int, ink: Int): Int = Color(argb).readableOn(Color(paper), Color(ink)).toArgb()
