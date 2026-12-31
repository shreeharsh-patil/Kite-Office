package com.kiteoffice.feature.home

import kotlin.math.roundToInt
import kotlin.math.hypot
import com.kiteoffice.engine.pdf.PageCorners
import android.graphics.RectF
import android.graphics.Paint
import android.graphics.Color
import android.graphics.Canvas
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.kiteoffice.engine.pdf.OcrLine
import com.kiteoffice.engine.pdf.OcrPage
import com.kiteoffice.engine.pdf.ScanFilters
import com.kiteoffice.engine.pdf.ScanLook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** [source] is the untouched picture; [shown] is what the current look and rotation produce from it. */
data class ScanPage(
    val id: String = UUID.randomUUID().toString(),
    val source: File,
    val shown: File,
    /** The page inside [source]; null keeps the whole picture. */
    val corners: PageCorners? = null,
    val look: ScanLook = ScanLook.ORIGINAL,
    val quarterTurns: Int = 0,
    val ocr: OcrPage? = null,
    val reading: Boolean = true,
    val revision: Int = 0,
)

/** On-device text recognition (Latin script). The model is inside the app, so nothing is downloaded or uploaded. */
object TextReader {
    private val client by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    suspend fun read(bitmap: Bitmap): OcrPage {
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val result = client.process(InputImage.fromBitmap(bitmap, 0)).await()
        return OcrPage(
            result.textBlocks
                .filter { it.boundingBox != null }
                .sortedWith(compareBy({ it.boundingBox!!.top / (h / 60f).toInt().coerceAtLeast(1) }, { it.boundingBox!!.left }))
                .map { block ->
                    block.lines.mapNotNull { line ->
                        val b = line.boundingBox ?: return@mapNotNull null
                        OcrLine(line.text, (b.left / w).coerceIn(0f, 1f), (b.top / h).coerceIn(0f, 1f), (b.right / w).coerceIn(0f, 1f), (b.bottom / h).coerceIn(0f, 1f))
                    }
                }
                .filter { it.isNotEmpty() },
        )
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
        addOnSuccessListener { cont.resume(it) }
        addOnFailureListener { cont.resumeWithException(it) }
        addOnCanceledListener { cont.cancel() }
    }
}

/** The pages being scanned right now. Lives in the view model, so turning the phone does not lose them. */
class ScanSession(private val context: Context, private val scope: CoroutineScope) {
    private val state = MutableStateFlow<List<ScanPage>>(emptyList())
    val pages: StateFlow<List<ScanPage>> = state
    private val work = Mutex()
    private var job: Job? = null
    private val dir get() = File(context.cacheDir, "scans").apply { mkdirs() }

    fun newShot() = File(dir, "shot-${UUID.randomUUID()}.jpg")

    /** A picture from Kite's own camera. The outline seen live is used when the sharper picture shows none. */
    internal fun addShot(shot: Shot, replacing: String?, onError: (String) -> Unit) {
        scope.launch {
            val page = withContext(Dispatchers.IO) {
                runCatching {
                    val bitmap = HomeTemplates.loadUpright(context, Uri.fromFile(shot.file), 3400) ?: error("unreadable")
                    val corners = PageDetect.inBitmap(bitmap) ?: shot.outline
                    keep(bitmap, ScanLook.CLEAN, corners)
                }.also { shot.file.delete() }.getOrNull()
            }
            if (page == null) { onError("The picture could not be read"); return@launch }
            state.update { list -> if (list.any { it.id == replacing }) list.map { if (it.id == replacing) page else it } else list + page }
            render(page.id)
        }
    }

    /** Both sides of a card on one A4 page, in the size they really have. */
    internal fun addCard(sides: List<Shot>, onError: (String) -> Unit) {
        scope.launch {
            val page = withContext(Dispatchers.IO) {
                runCatching {
                    val sheet = Bitmap.createBitmap(2480, 3508, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(sheet); canvas.drawColor(Color.WHITE)
                    sides.forEachIndexed { i, shot ->
                        val bitmap = HomeTemplates.loadUpright(context, Uri.fromFile(shot.file), 3400) ?: error("unreadable")
                        val cut = (PageDetect.inBitmap(bitmap) ?: shot.outline)?.let { straighten(bitmap, it) } ?: bitmap
                        val wide = cut.width >= cut.height
                        val w = if (wide) 1011f else 638f; val h = w * cut.height / cut.width
                        val middle = 3508f * (if (i == 0) .3f else .66f)
                        canvas.drawBitmap(cut, null, RectF(1240 - w / 2, middle - h / 2, 1240 + w / 2, middle + h / 2), Paint(Paint.FILTER_BITMAP_FLAG))
                        cut.recycle(); bitmap.recycle(); shot.file.delete()
                    }
                    keep(sheet, ScanLook.ORIGINAL, null)
                }.getOrNull()
            }
            if (page == null) { onError("The card could not be read"); return@launch }
            state.update { it + page }
            read(page.id)
        }
    }

    private fun keep(bitmap: Bitmap, look: ScanLook, corners: PageCorners?): ScanPage {
        val id = UUID.randomUUID().toString()
        val source = File(dir, "$id-src.jpg")
        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bitmap.recycle()
        return ScanPage(id = id, source = source, shown = source, look = look, corners = corners)
    }

    fun setCorners(id: String, corners: PageCorners?) = change(id) { it.copy(corners = corners) }

    /** Pulls the four corners apart until the page is a rectangle, as if photographed from straight above. */
    private fun straighten(bitmap: Bitmap, c: PageCorners): Bitmap {
        val x = FloatArray(4) { c.x[it] * bitmap.width }; val y = FloatArray(4) { c.y[it] * bitmap.height }
        fun side(a: Int, b: Int) = hypot(x[a] - x[b], y[a] - y[b])
        var w = maxOf(side(0, 1), side(3, 2)); var h = maxOf(side(0, 3), side(1, 2))
        // Seen at an angle a page looks shorter than it is; something close to A4 is taken to be A4.
        val ratio = maxOf(w, h) / minOf(w, h)
        if (ratio in 1.31f..1.52f) { if (h >= w) h = w * 1.4142f else w = h * 1.4142f }
        val shrink = minOf(1f, 3200f / maxOf(w, h))
        val outW = (w * shrink).roundToInt().coerceAtLeast(16); val outH = (h * shrink).roundToInt().coerceAtLeast(16)
        val from = FloatArray(8) { if (it % 2 == 0) x[it / 2] else y[it / 2] }
        val to = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())
        val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(bitmap, Matrix().apply { setPolyToPoly(from, 0, to, 0, 4) }, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    /** With [findPage] each picture is cut to the sheet of paper in it, if there clearly is one. */
    fun add(uris: List<Uri>, look: ScanLook = ScanLook.ORIGINAL, findPage: Boolean = false, onError: (String) -> Unit) {
        job = scope.launch {
            var failed = 0
            for (uri in uris.take(60)) {
                val page = withContext(Dispatchers.IO) {
                    runCatching {
                        val bitmap = HomeTemplates.loadUpright(context, uri, 2400) ?: error("unreadable")
                        keep(bitmap, look, if (findPage) PageDetect.inBitmap(bitmap)?.takeIf { it.certainty > .8f } else null)
                    }.getOrNull()
                }
                if (page == null) { failed++; continue }
                state.update { it + page }
                if (look == ScanLook.ORIGINAL && page.corners == null) read(page.id) else render(page.id)
            }
            if (failed > 0) onError(if (failed == uris.size) "Those pictures could not be read" else "$failed pictures could not be read")
        }
    }

    fun rotate(id: String) = change(id) { it.copy(quarterTurns = (it.quarterTurns + 1) % 4) }

    fun setLook(id: String, look: ScanLook, everyPage: Boolean) {
        val targets = if (everyPage) state.value.map { it.id } else listOf(id)
        targets.forEach { t -> change(t) { it.copy(look = look) } }
    }

    private fun change(id: String, transform: (ScanPage) -> ScanPage) {
        state.update { list -> list.map { if (it.id == id) transform(it).copy(reading = true, ocr = null) else it } }
        scope.launch { render(id) }
    }

    fun move(id: String, delta: Int) = state.update { list ->
        val from = list.indexOfFirst { it.id == id }
        val to = from + delta
        if (from < 0 || to !in list.indices) list else list.toMutableList().apply { add(to, removeAt(from)) }
    }

    fun remove(id: String) = state.update { list -> list.filterNot { it.id == id } }

    fun clear() {
        job?.cancel()
        state.value = emptyList()
        scope.launch(Dispatchers.IO) { dir.listFiles()?.forEach { it.delete() } }
    }

    /** Waits until every page has been drawn and read. */
    suspend fun settled(): List<ScanPage> = state.first { list -> list.none { it.reading } }

    private suspend fun render(id: String) = work.withLock {
        val page = state.value.firstOrNull { it.id == id } ?: return@withLock
        val shown = withContext(Dispatchers.Default) {
            runCatching {
                if (page.look == ScanLook.ORIGINAL && page.quarterTurns == 0 && page.corners == null) return@runCatching page.source
                var bitmap = BitmapFactory.decodeFile(page.source.path) ?: return@runCatching page.source
                page.corners?.let { c -> val flat = straighten(bitmap, c); bitmap.recycle(); bitmap = flat }
                if (page.quarterTurns != 0) {
                    val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(90f * page.quarterTurns) }, true)
                    if (turned !== bitmap) bitmap.recycle()
                    bitmap = turned
                }
                if (page.look != ScanLook.ORIGINAL) {
                    val px = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(px, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    ScanFilters.apply(px, bitmap.width, bitmap.height, page.look)
                    val out = Bitmap.createBitmap(px, bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                    bitmap.recycle()
                    bitmap = out
                }
                val file = File(dir, "$id-${page.revision + 1}.jpg")
                file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 84, it) }
                bitmap.recycle()
                file
            }.getOrDefault(page.source)
        }
        state.update { list -> list.map { if (it.id == id && it.look == page.look && it.quarterTurns == page.quarterTurns && it.corners == page.corners) it.copy(shown = shown, revision = it.revision + 1) else it } }
        readLocked(id)
    }

    private suspend fun read(id: String) = work.withLock { readLocked(id) }

    private suspend fun readLocked(id: String) {
        val page = state.value.firstOrNull { it.id == id } ?: return
        val ocr = withContext(Dispatchers.Default) {
            runCatching {
                val bitmap = BitmapFactory.decodeFile(page.shown.path) ?: return@runCatching OcrPage()
                try { TextReader.read(bitmap) } finally { bitmap.recycle() }
            }.getOrDefault(OcrPage())
        }
        // Another change may have been queued while reading; that later pass will finish the page instead.
        state.update { list -> list.map { if (it.id == id && it.look == page.look && it.quarterTurns == page.quarterTurns && it.corners == page.corners) it.copy(ocr = ocr, reading = false) else it } }
    }
}
