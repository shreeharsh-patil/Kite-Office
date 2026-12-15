package com.kiteoffice.engine.pdf

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.RenderingMode
import com.tom_roush.pdfbox.util.Matrix
import java.io.File

/** One recognised line. Edges are fractions of the page, measured from its top left corner. */
data class OcrLine(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float)

/** Recognised lines grouped the way the page groups them, so paragraphs survive into Word. */
data class OcrPage(val paragraphs: List<List<OcrLine>> = emptyList()) {
    val lines: List<OcrLine> get() = paragraphs.flatten()
    val text: String get() = paragraphs.joinToString("\n\n") { p -> p.joinToString("\n") { it.text } }
    val isEmpty: Boolean get() = paragraphs.all { p -> p.all { it.text.isBlank() } }
}

data class ScannedPage(val jpeg: File, val ocr: OcrPage?)

object PdfOcr {
    private const val PAGE_WIDTH = 595f

    /** Builds a PDF with one picture per page and, where text was recognised, an invisible text layer over it. */
    fun scansToPdf(pages: List<ScannedPage>, destination: File): File {
        if (pages.isEmpty()) throw PdfException.InvalidPageRange("Scan at least one page first.")
        return PDDocument().use { doc ->
            for (scan in pages) {
                val image = scan.jpeg.inputStream().use { JPEGFactory.createFromStream(doc, it) }
                val landscape = image.width > image.height
                val width = if (landscape) PDRectangle.A4.height else PAGE_WIDTH
                val height = width * image.height / image.width.coerceAtLeast(1)
                val page = PDPage(PDRectangle(width, height))
                doc.addPage(page)
                PDPageContentStream(doc, page).use { it.drawImage(image, 0f, 0f, width, height) }
                scan.ocr?.let { writeLines(doc, page, it.lines) }
            }
            PdfEngine.saveAtomically(doc, destination)
        }
    }

    /** Adds searchable text over the pages of an existing PDF. The look of the pages does not change. */
    fun addTextLayer(file: File, pages: Map<Int, OcrPage>, password: String? = null): File =
        PdfEngine.loadFile(file, password).use { doc ->
            for ((index, ocr) in pages) if (index in 0 until doc.numberOfPages) writeLines(doc, doc.getPage(index), ocr.lines)
            PdfEngine.saveAtomically(doc, file)
        }

    private fun writeLines(doc: PDDocument, page: PDPage, lines: List<OcrLine>) {
        if (lines.isEmpty()) return
        val font = PDType1Font.HELVETICA
        PdfMarkup.stamp(doc, page) { cs, w, h ->
            cs.beginText()
            cs.setRenderingMode(RenderingMode.NEITHER)
            for (line in lines) {
                val text = PdfTextSanitizer.toWinAnsiSafe(line.text).trim()
                val size = ((line.bottom - line.top) * h * 0.8f).coerceIn(2f, 200f)
                val natural = runCatching { font.getStringWidth(text) / 1000f * size }.getOrDefault(0f)
                val wanted = (line.right - line.left) * w
                if (text.isEmpty() || natural <= 0f || wanted <= 0f) continue
                cs.setFont(font, size)
                // Stretch the text to the printed width, so a selection covers the words in the picture.
                cs.setTextMatrix(Matrix(wanted / natural, 0f, 0f, 1f, line.left * w, h - line.bottom * h + size * 0.22f))
                cs.showText(text)
            }
            cs.endText()
        }
    }
}

enum class ScanLook(val label: String) { ORIGINAL("Original"), CLEAN("Clean"), GREY("Grey"), INK("Black and white") }

/** Turns a photo of paper into something that looks scanned: even white paper, dark ink. Works on ARGB pixels. */
object ScanFilters {
    private const val CELL = 24

    fun apply(pixels: IntArray, width: Int, height: Int, look: ScanLook) {
        if (look == ScanLook.ORIGINAL || width <= 0 || height <= 0) return
        val cols = (width + CELL - 1) / CELL
        val rows = (height + CELL - 1) / CELL
        val paper = smooth(smooth(paperLevels(pixels, width, height, cols, rows), cols, rows), cols, rows)
        for (y in 0 until height) {
            val gy = ((y + 0.5f) / CELL - 0.5f).coerceIn(0f, rows - 1f)
            val y0 = gy.toInt(); val y1 = minOf(y0 + 1, rows - 1); val fy = gy - y0
            for (x in 0 until width) {
                val gx = ((x + 0.5f) / CELL - 0.5f).coerceIn(0f, cols - 1f)
                val x0 = gx.toInt(); val x1 = minOf(x0 + 1, cols - 1); val fx = gx - x0
                val top = paper[y0 * cols + x0] * (1 - fx) + paper[y0 * cols + x1] * fx
                val bottom = paper[y1 * cols + x0] * (1 - fx) + paper[y1 * cols + x1] * fx
                val gain = 255f / (top * (1 - fy) + bottom * fy).coerceAtLeast(40f)
                val p = pixels[y * width + x]
                val r = (p shr 16 and 255) * gain
                val g = (p shr 8 and 255) * gain
                val b = (p and 255) * gain
                pixels[y * width + x] = when (look) {
                    ScanLook.CLEAN -> pack(curve(r, 70f, 232f), curve(g, 70f, 232f), curve(b, 70f, 232f))
                    ScanLook.GREY -> curve(0.299f * r + 0.587f * g + 0.114f * b, 50f, 235f).let { pack(it, it, it) }
                    else -> curve(0.299f * r + 0.587f * g + 0.114f * b, 135f, 195f).let { pack(it, it, it) }
                }
            }
        }
    }

    /** The brightest common level in each cell is taken to be bare paper, which is how shadows are found. */
    private fun paperLevels(px: IntArray, w: Int, h: Int, cols: Int, rows: Int): FloatArray {
        val out = FloatArray(cols * rows)
        val hist = IntArray(256)
        for (cy in 0 until rows) for (cx in 0 until cols) {
            hist.fill(0)
            var n = 0
            var y = cy * CELL
            while (y < minOf(h, (cy + 1) * CELL)) {
                var x = cx * CELL
                while (x < minOf(w, (cx + 1) * CELL)) {
                    val p = px[y * w + x]
                    hist[((p shr 16 and 255) * 77 + (p shr 8 and 255) * 150 + (p and 255) * 29) shr 8]++
                    n++; x += 2
                }
                y += 2
            }
            var left = n / 5
            var level = 255
            while (level > 0 && left >= hist[level]) { left -= hist[level]; level-- }
            out[cy * cols + cx] = level.toFloat()
        }
        // A cell filled by a picture or thick print borrows the paper level of its brighter surroundings.
        val peak = out.sorted()[(out.size * 3 / 4).coerceAtMost(out.size - 1)]
        for (i in out.indices) if (out[i] < peak * 0.45f) out[i] = peak * 0.8f
        return out
    }

    private fun smooth(src: FloatArray, cols: Int, rows: Int): FloatArray {
        val out = FloatArray(src.size)
        for (y in 0 until rows) for (x in 0 until cols) {
            var sum = 0f; var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val yy = y + dy; val xx = x + dx
                if (yy in 0 until rows && xx in 0 until cols) { sum += src[yy * cols + xx]; n++ }
            }
            out[y * cols + x] = sum / n
        }
        return out
    }

    private fun curve(v: Float, low: Float, high: Float): Int = ((v - low) / (high - low) * 255f).coerceIn(0f, 255f).toInt()
    private fun pack(r: Int, g: Int, b: Int): Int = (255 shl 24) or (r shl 16) or (g shl 8) or b
}
