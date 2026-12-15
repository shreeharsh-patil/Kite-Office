package com.kiteoffice.engine.pdf

import android.graphics.Bitmap
import com.tom_roush.pdfbox.cos.COSBase
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.util.IdentityHashMap
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

enum class PageNumberPosition { BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT }

/** Geometry for page furniture, kept free of PDFBox and Android so it can be unit tested. */
object PageFurniture {
    data class Placement(val x: Float, val y: Float, val fontSize: Float, val angleRadians: Double)

    /** Centres text of [unitWidth] (width at 1pt) along the page diagonal, filling at most 72% of it. */
    fun diagonal(pageW: Float, pageH: Float, unitWidth: Float): Placement {
        val angle = atan2(pageH.toDouble(), pageW.toDouble())
        val diagonal = hypot(pageW, pageH)
        val size = min(diagonal * 0.72f / unitWidth.coerceAtLeast(0.1f), min(pageW, pageH) * 0.2f)
        val half = unitWidth * size / 2f
        val drop = size * 0.33f
        val x = pageW / 2f - (half * Math.cos(angle)).toFloat() + (drop * Math.sin(angle)).toFloat()
        val y = pageH / 2f - (half * Math.sin(angle)).toFloat() - (drop * Math.cos(angle)).toFloat()
        return Placement(x, y, size, angle)
    }

    fun numberX(pageW: Float, textW: Float, position: PageNumberPosition, margin: Float = 36f): Float = when (position) {
        PageNumberPosition.BOTTOM_LEFT -> margin
        PageNumberPosition.BOTTOM_CENTER -> (pageW - textW) / 2f
        PageNumberPosition.BOTTOM_RIGHT -> pageW - margin - textW
    }

    /** Scaled size with the longest side at most [maxSide], or null when it already fits. */
    fun downscale(width: Int, height: Int, maxSide: Int): Pair<Int, Int>? {
        val longest = maxOf(width, height)
        if (longest <= maxSide) return null
        val f = maxSide.toFloat() / longest
        return (width * f).roundToInt().coerceAtLeast(1) to (height * f).roundToInt().coerceAtLeast(1)
    }
}

/** Watermarks, page numbers and size reduction. Every operation rewrites [File] atomically. */
object PdfMarkup {
    fun watermark(file: File, text: String, opacity: Float = 0.16f, password: String? = null): File {
        val safe = PdfTextSanitizer.toWinAnsiSafe(text).trim()
        if (safe.isEmpty()) throw PdfException.IoFailure("Enter the watermark text first.")
        return PdfEngine.loadFile(file, password).use { doc ->
            val font = PDType1Font.HELVETICA_BOLD
            val unit = font.getStringWidth(safe) / 1000f
            for (page in doc.pages) stamp(doc, page) { cs, w, h ->
                val p = PageFurniture.diagonal(w, h, unit)
                cs.setGraphicsStateParameters(PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = opacity.coerceIn(0.05f, 0.9f) })
                cs.setNonStrokingColor(0.25f, 0.25f, 0.24f)
                cs.beginText()
                cs.setFont(font, p.fontSize)
                cs.setTextMatrix(Matrix.getRotateInstance(p.angleRadians, p.x, p.y))
                cs.showText(safe)
                cs.endText()
            }
            PdfEngine.saveAtomically(doc, file)
        }
    }

    fun pageNumbers(file: File, position: PageNumberPosition, firstNumber: Int = 1, showTotal: Boolean = false, password: String? = null): File =
        PdfEngine.loadFile(file, password).use { doc ->
            val font = PDType1Font.HELVETICA
            val size = 10f
            val last = firstNumber + doc.numberOfPages - 1
            doc.pages.forEachIndexed { index, page ->
                val label = if (showTotal) "${firstNumber + index} / $last" else "${firstNumber + index}"
                stamp(doc, page) { cs, w, _ ->
                    val textW = font.getStringWidth(label) / 1000f * size
                    cs.setNonStrokingColor(0.2f, 0.2f, 0.2f)
                    cs.beginText()
                    cs.setFont(font, size)
                    cs.newLineAtOffset(PageFurniture.numberX(w, textW, position), 24f)
                    cs.showText(label)
                    cs.endText()
                }
            }
            PdfEngine.saveAtomically(doc, file)
        }

    /**
     * Re-encodes large embedded pictures at a lower resolution. Text and drawings are untouched.
     * Returns how many pictures were replaced; zero means there was nothing worth shrinking.
     */
    fun compress(file: File, maxSide: Int = 1400, quality: Float = 0.62f, password: String? = null): Int =
        PdfEngine.loadFile(file, password).use { doc ->
            val done = IdentityHashMap<COSBase, PDImageXObject>()
            var replaced = 0
            for (page in doc.pages) replaced += shrink(doc, page.resources ?: continue, maxSide, quality, done, 0)
            PdfEngine.saveAtomically(doc, file)
            replaced
        }

    private fun shrink(doc: PDDocument, res: PDResources, maxSide: Int, quality: Float, done: IdentityHashMap<COSBase, PDImageXObject>, depth: Int): Int {
        if (depth > 4) return 0
        var count = 0
        for (name in res.xObjectNames.toList()) {
            val x = runCatching { res.getXObject(name) }.getOrNull() ?: continue
            if (x is PDFormXObject) {
                count += shrink(doc, x.resources ?: continue, maxSide, quality, done, depth + 1)
                continue
            }
            // Transparent pictures would turn opaque as JPEG, and stencils are already tiny.
            if (x !is PDImageXObject || x.isStencil || x.softMask != null || x.mask != null) continue
            done[x.cosObject]?.let { res.put(name, it); return@let }
            if (done.containsKey(x.cosObject)) continue
            val originalBytes = x.cosObject.length
            if (originalBytes < 40_000L) continue
            val bitmap = runCatching { x.image }.getOrNull() ?: continue
            val target = PageFurniture.downscale(bitmap.width, bitmap.height, maxSide)
            val scaled = if (target != null) Bitmap.createScaledBitmap(bitmap, target.first, target.second, true) else bitmap
            val jpeg = runCatching { JPEGFactory.createFromImage(doc, scaled, quality) }.getOrNull()
            if (scaled !== bitmap) scaled.recycle()
            if (jpeg != null && jpeg.cosObject.length in 1 until (originalBytes * 9 / 10)) {
                res.put(name, jpeg)
                done[x.cosObject] = jpeg
                count++
            }
        }
        return count
    }

    /** Runs [draw] in upright page space, whatever /Rotate and crop box the page carries. */
    internal fun stamp(doc: PDDocument, page: PDPage, draw: (PDPageContentStream, Float, Float) -> Unit) {
        val (w, h) = uprightSize(page)
        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            val m = upright(page)
            cs.transform(Matrix(m[0], m[1], m[2], m[3], m[4], m[5]))
            draw(cs, w, h)
        }
    }

    /** Page size as it is seen, after the page's own rotation. */
    internal fun uprightSize(page: PDPage): Pair<Float, Float> = page.cropBox.let { if (((page.rotation % 180) + 180) % 180 == 90) it.height to it.width else it.width to it.height }

    /** a, b, c, d, e, f of the transform from the page as it is seen to the page as it is stored. */
    internal fun upright(page: PDPage): FloatArray {
        val box = page.cropBox
        return when (((page.rotation % 360) + 360) % 360) {
            90 -> floatArrayOf(0f, 1f, -1f, 0f, box.lowerLeftX + box.width, box.lowerLeftY)
            180 -> floatArrayOf(-1f, 0f, 0f, -1f, box.lowerLeftX + box.width, box.lowerLeftY + box.height)
            270 -> floatArrayOf(0f, -1f, 1f, 0f, box.lowerLeftX, box.lowerLeftY + box.height)
            else -> floatArrayOf(1f, 0f, 0f, 1f, box.lowerLeftX, box.lowerLeftY)
        }
    }

    /** A rectangle on the page as it is seen, as the page stores it. */
    internal fun stored(page: PDPage, x: Float, y: Float, w: Float, h: Float): PDRectangle {
        val m = upright(page)
        val xs = listOf(m[0] * x + m[2] * y + m[4], m[0] * (x + w) + m[2] * (y + h) + m[4]); val ys = listOf(m[1] * x + m[3] * y + m[5], m[1] * (x + w) + m[3] * (y + h) + m[5])
        return PDRectangle(xs.min(), ys.min(), xs.max() - xs.min(), ys.max() - ys.min())
    }
}

/** Rebuilds paragraphs from the line-broken text that PDFs store. */
object PdfParagraphs {
    private val listStart = Regex("""^(\u2022|\u2023|\u25AA|\u25CF|-|\*|\d{1,3}[.)])\s+.*""")

    fun rebuild(pageText: String): List<String> {
        val lines = pageText.replace("\r", "").split('\n').map { it.trimEnd() }
        val longest = lines.maxOfOrNull { it.trim().length } ?: 0
        val out = mutableListOf<String>()
        val current = StringBuilder()
        fun flush() {
            if (current.isNotBlank()) out += current.toString().trim()
            current.clear()
        }
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty()) { flush(); continue }
            if (listStart.matches(line)) flush()
            if (current.isEmpty()) current.append(line)
            else if (current.endsWith("-") && line.first().isLowerCase()) { current.setLength(current.length - 1); current.append(line) }
            else current.append(' ').append(line)
            // A line that stops well short of the right margin ends its paragraph.
            if (line.length < longest * 0.72f) flush()
        }
        flush()
        return out
    }
}
