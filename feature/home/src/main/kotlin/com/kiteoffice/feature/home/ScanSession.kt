package com.kiteoffice.feature.home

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

    fun add(uris: List<Uri>, look: ScanLook = ScanLook.ORIGINAL, onError: (String) -> Unit) {
        job = scope.launch {
            var failed = 0
            for (uri in uris.take(60)) {
                val page = withContext(Dispatchers.IO) {
                    runCatching {
                        val bitmap = HomeTemplates.loadUpright(context, uri, 2400) ?: error("unreadable")
                        val id = UUID.randomUUID().toString()
                        val source = File(dir, "$id-src.jpg")
                        source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                        bitmap.recycle()
                        ScanPage(id = id, source = source, shown = source, look = look)
                    }.getOrNull()
                }
                if (page == null) { failed++; continue }
                state.update { it + page }
                if (look == ScanLook.ORIGINAL) read(page.id) else render(page.id)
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
                if (page.look == ScanLook.ORIGINAL && page.quarterTurns == 0) return@runCatching page.source
                var bitmap = BitmapFactory.decodeFile(page.source.path) ?: return@runCatching page.source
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
        state.update { list -> list.map { if (it.id == id && it.look == page.look && it.quarterTurns == page.quarterTurns) it.copy(shown = shown, revision = it.revision + 1) else it } }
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
        state.update { list -> list.map { if (it.id == id && it.look == page.look && it.quarterTurns == page.quarterTurns) it.copy(ocr = ocr, reading = false) else it } }
    }
}
