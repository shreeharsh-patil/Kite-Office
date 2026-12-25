package com.kiteoffice.feature.slides

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.engine.office.Deck
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal object SlideExportUtils {
    private const val PNG_WIDTH = 1920

    /**
     * Renders every slide to a 1920 pixel wide PNG inside cacheDir/exports.
     * Single-slide decks return the PNG directly; multi-slide decks return a ZIP containing all PNGs.
     */
    fun exportSlidesToImages(
        context: Context,
        displayName: String,
        deck: Deck,
        defaultBackgroundArgb: Int,
    ): Pair<File, String> {
        val safe = TextFormats.safeFileName(displayName, "Presentation")
        val exportRoot = File(context.cacheDir, "exports").apply { mkdirs() }
        val slidesDir = File(exportRoot, "${safe}_slides").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        val renderedFiles = ArrayList<File>(deck.slides.size)
        deck.slides.forEachIndexed { index, slide ->
            val bitmap = SlidePainter.bitmap(deck, slide, PNG_WIDTH, defaultBackgroundArgb)
            try {
                val outName = if (deck.slides.size == 1) {
                    "$safe.png"
                } else {
                    String.format(Locale.ROOT, "%s_slide_%02d.png", safe, index + 1)
                }
                val file = File(slidesDir, outName)
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
                    out.flush()
                }
                renderedFiles += file
            } finally {
                bitmap.recycle()
            }
        }

        if (renderedFiles.size == 1) {
            val singleDest = File(exportRoot, "${safe}.png")
            renderedFiles.first().copyTo(singleDest, overwrite = true)
            slidesDir.deleteRecursively()
            return singleDest to "image/png"
        }

        val zipFile = File(exportRoot, "${safe}_slides.zip")
        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zip ->
            for (img in renderedFiles) {
                zip.putNextEntry(ZipEntry(img.name))
                img.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            zip.flush()
        }
        slidesDir.deleteRecursively()
        return zipFile to "application/zip"
    }

    /** One page for each slide, the size of the slide. */
    fun exportPdf(context: Context, displayName: String, deck: Deck, defaultBackgroundArgb: Int): File {
        val pdf = PdfDocument()
        try {
            val w = Math.round(deck.widthPt); val h = Math.round(deck.heightPt)
            deck.slides.forEachIndexed { i, slide ->
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(w, h, i + 1).create())
                SlidePainter.draw(page.canvas, w.toFloat(), h.toFloat(), deck, slide, defaultBackgroundArgb, wait = true)
                pdf.finishPage(page)
            }
            val file = File(File(context.cacheDir, "exports").apply { mkdirs() }, "${TextFormats.safeFileName(displayName, "Presentation")}.pdf")
            FileOutputStream(file).use(pdf::writeTo)
            return file
        } finally {
            pdf.close()
        }
    }

    /**
     * Launches Android's system PrintManager with a real multi-page landscape PdfDocument adapter.
     */
    fun printDeck(
        context: Context,
        displayName: String,
        deck: Deck,
        defaultBackgroundArgb: Int,
    ): Boolean {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val jobName = TextFormats.safeFileName(displayName, "Presentation")
        val adapter = DeckPrintAdapter(jobName, deck, defaultBackgroundArgb)
        val attrs = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.NA_LETTER.asLandscape())
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        printManager.print(jobName, adapter, attrs)
        return true
    }

    private class DeckPrintAdapter(
        private val docName: String,
        private val deck: Deck,
        private val defaultBackgroundArgb: Int,
    ) : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?,
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder("$docName.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(deck.slides.size)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback,
        ) {
            val pdf = PdfDocument()
            try {
                // US Letter landscape in PostScript points (72 dpi): 792 x 612
                val pageW = 792
                val pageH = 612
                val margin = 24f
                val maxSlideW = pageW - margin * 2f
                val maxSlideH = pageH - margin * 2f
                val slideW: Float
                val slideH: Float
                if (maxSlideW / maxSlideH > deck.aspectRatio) {
                    slideH = maxSlideH
                    slideW = slideH * deck.aspectRatio
                } else {
                    slideW = maxSlideW
                    slideH = slideW / deck.aspectRatio
                }
                val offsetX = (pageW - slideW) * 0.5f
                val offsetY = (pageH - slideH) * 0.5f

                deck.slides.forEachIndexed { idx, slide ->
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        return
                    }
                    val pageInfo = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                    val page = pdf.startPage(pageInfo)
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    canvas.save()
                    canvas.translate(offsetX, offsetY)
                    val clipRect = RectF(0f, 0f, slideW, slideH)
                    canvas.clipRect(clipRect)
                    SlidePainter.draw(canvas, slideW, slideH, deck, slide, defaultBackgroundArgb, wait = true)
                    canvas.restore()
                    pdf.finishPage(page)
                }

                FileOutputStream(destination.fileDescriptor).use { out ->
                    pdf.writeTo(out)
                    out.flush()
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.message ?: "Print failed")
            } finally {
                pdf.close()
            }
        }
    }
}
