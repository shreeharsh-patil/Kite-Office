package com.kiteoffice.feature.pdf

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.kiteoffice.core.common.TextFormats
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Native Android [PrintManager] adapter that streams a local PDF file directly to the system
 * print spooler without WebView, network access, or temporary rasterization.
 */
object PdfPrintHelper {
    fun printPdf(
        context: Context,
        displayName: String,
        file: File,
        pageCount: Int,
    ): String? {
        if (!file.isFile || !file.canRead()) {
            return "Could not access PDF file for printing."
        }
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return "Print service is unavailable on this device."
        val safeTitle = TextFormats.safeFileName(TextFormats.title(displayName), "Document")
        val adapter = LocalPdfPrintAdapter(
            documentName = "$safeTitle.pdf",
            sourceFile = file,
            knownPageCount = pageCount,
        )
        return try {
            printManager.print(safeTitle, adapter, PrintAttributes.Builder().build())
            null
        } catch (e: Exception) {
            e.message ?: "Could not start print job."
        }
    }
}

private class LocalPdfPrintAdapter(
    private val documentName: String,
    private val sourceFile: File,
    private val knownPageCount: Int,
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
        val pages = if (knownPageCount > 0) knownPageCount else PrintDocumentInfo.PAGE_COUNT_UNKNOWN
        val info = PrintDocumentInfo.Builder(documentName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pages)
            .build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onWriteCancelled()
            return
        }
        try {
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(destination.fileDescriptor).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        if (cancellationSignal?.isCanceled == true) {
                            callback.onWriteCancelled()
                            return
                        }
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.message ?: "Failed to write PDF to print spooler.")
        }
    }
}
