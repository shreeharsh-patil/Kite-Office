package com.kiteoffice.engine.pdf

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.IOException

/**
 * Thread-safe wrapper around Android's native [PdfRenderer].
 *
 * PdfRenderer is NOT thread-safe and allows only one open [PdfRenderer.Page] at a time;
 * every native call is serialized with [renderMutex]. Cache lookups happen lock-free so
 * visible pages return immediately during fast scrolling, and offscreen requests check
 * coroutine cancellation before and after acquiring the mutex.
 */
class PdfPageRenderer(
    val cache: PdfBitmapCache = PdfBitmapCache(),
) : Closeable {
    private val renderMutex = Mutex()
    private var descriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var currentFile: File? = null
    private var docKey: String = ""
    private var docVersion: Long = 0L

    @Volatile
    private var cachedPageCount: Int = 0

    @Volatile
    private var cachedPageSizes: List<PdfPageInfo> = emptyList()

    val pageCount: Int get() = cachedPageCount
    val pageSizes: List<PdfPageInfo> get() = cachedPageSizes

    init {
        PdfMemoryRegistry.register(cache)
    }

    suspend fun open(file: File, version: Long = file.lastModified()): List<PdfPageInfo> =
        withContext(Dispatchers.IO) {
            renderMutex.withLock {
                closeLocked()
                if (!file.isFile) throw PdfException.IoFailure("PDF file not found: ${file.name}")
                val pfd = try {
                    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                } catch (e: IOException) {
                    throw PdfException.IoFailure("Could not open ${file.name}.", e)
                }
                val nativeRenderer = try {
                    PdfRenderer(pfd)
                } catch (e: SecurityException) {
                    runCatching { pfd.close() }
                    throw PdfException.PasswordRequired("This PDF is password-protected. Enter a password to unlock it.", e)
                } catch (e: IOException) {
                    runCatching { pfd.close() }
                    throw PdfException.Malformed("This PDF cannot be rendered because it is malformed or unsupported.", e)
                } catch (e: Exception) {
                    runCatching { pfd.close() }
                    throw PdfException.Malformed("Failed to open PDF for rendering: ${e.message ?: "unknown error"}", e)
                }

                descriptor = pfd
                renderer = nativeRenderer
                currentFile = file
                docKey = file.absolutePath
                docVersion = version
                cachedPageCount = nativeRenderer.pageCount

                val sizes = ArrayList<PdfPageInfo>(cachedPageCount)
                for (i in 0 until cachedPageCount) {
                    currentCoroutineContext().ensureActive()
                    try {
                        nativeRenderer.openPage(i).use { page ->
                            sizes.add(
                                PdfPageInfo(
                                    index = i,
                                    widthPt = page.width.toFloat().coerceAtLeast(1f),
                                    heightPt = page.height.toFloat().coerceAtLeast(1f),
                                    rotationDegrees = 0, // PdfRenderer applies PDF rotation directly.
                                ),
                            )
                        }
                    } catch (e: CancellationException) {
                        closeLocked()
                        throw e
                    } catch (e: Exception) {
                        sizes.add(PdfPageInfo(index = i, widthPt = 612f, heightPt = 792f, rotationDegrees = 0))
                    }
                }
                cachedPageSizes = sizes
                sizes
            }
        }

    fun getCachedBitmap(pageIndex: Int, targetWidthPx: Int): Bitmap? {
        if (docKey.isEmpty()) return null
        val key = PdfCacheBudget.buildKey(docKey, docVersion, pageIndex, targetWidthPx)
        return cache.get(key)
    }

    suspend fun renderPage(
        pageIndex: Int,
        targetWidthPx: Int,
        bypassCache: Boolean = false,
    ): Bitmap = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val key = PdfCacheBudget.buildKey(docKey, docVersion, pageIndex, targetWidthPx)
        if (!bypassCache && docKey.isNotEmpty()) {
            cache.get(key)?.let { return@withContext it }
        }

        renderMutex.withLock {
            currentCoroutineContext().ensureActive()
            if (!bypassCache && docKey.isNotEmpty()) {
                cache.get(key)?.let { return@withLock it }
            }
            val nativeRenderer = renderer
                ?: throw PdfException.IoFailure("PDF renderer is not open.")
            if (pageIndex !in 0 until cachedPageCount) {
                throw PdfException.InvalidPageRange("Page ${pageIndex + 1} is out of bounds (1-$cachedPageCount).")
            }

            try {
                nativeRenderer.openPage(pageIndex).use { page ->
                    currentCoroutineContext().ensureActive()
                    val (bmpW, bmpH) = PdfCacheBudget.computeRenderSize(
                        pageWidthPt = page.width.toFloat(),
                        pageHeightPt = page.height.toFloat(),
                        requestedWidthPx = targetWidthPx,
                    )
                    val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    currentCoroutineContext().ensureActive()
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    if (!bypassCache && docKey.isNotEmpty()) {
                        cache.put(key, bitmap)
                    }
                    bitmap
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                cache.evictAll()
                throw PdfException.Oversized()
            } catch (e: Exception) {
                throw PdfException.Malformed("Failed to render page ${pageIndex + 1}: ${e.message ?: "error"}", e)
            }
        }
    }

    fun invalidateCurrentDocument() {
        if (docKey.isNotEmpty()) {
            cache.evictDocument(docKey)
        }
    }

    fun trimMemory(level: Int) {
        cache.trimMemory(level)
    }

    private fun closeLocked() {
        if (docKey.isNotEmpty()) {
            cache.evictDocument(docKey)
        }
        runCatching { renderer?.close() }
        renderer = null
        runCatching { descriptor?.close() }
        descriptor = null
        currentFile = null
        cachedPageCount = 0
        cachedPageSizes = emptyList()
    }

    override fun close() {
        PdfMemoryRegistry.unregister(cache)
        runCatching { renderer?.close() }
        renderer = null
        runCatching { descriptor?.close() }
        descriptor = null
        cache.evictAll()
        currentFile = null
        cachedPageCount = 0
        cachedPageSizes = emptyList()
    }
}
