package com.kiteoffice.feature.word

import androidx.compose.runtime.snapshots.Snapshot
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.snapshotFlow
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.DocumentRepository
import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.core.document.MimeTypes
import com.kiteoffice.core.storage.ImportedPicture
import com.kiteoffice.core.storage.OpenTabsRegistry
import com.kiteoffice.core.storage.PictureImport
import com.kiteoffice.core.storage.WorkspaceStore
import com.kiteoffice.engine.office.BlockAlignment
import com.kiteoffice.engine.office.BlockStyle
import com.kiteoffice.engine.office.TextRun
import com.kiteoffice.engine.office.TextScript
import com.kiteoffice.engine.office.WordBlock
import com.kiteoffice.engine.office.WordDocument
import com.kiteoffice.engine.office.WordEngine
import com.kiteoffice.engine.office.WordHeaderFooterMeta
import com.kiteoffice.engine.office.WordImageMeta
import com.kiteoffice.engine.office.WordTable
import com.kiteoffice.engine.office.WordTableCell
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.ceil

enum class WordSaveStatus(val label: String) {
    LOADING("Loading"),
    SAVED("Saved"),
    UNSAVED("Unsaved"),
    SAVING("Saving…"),
    DRAFT_SAVED("Draft saved"),
    ERROR("Save failed"),
}

enum class WordParagraphSpacing(val label: String, val extraDp: Float) {
    COMPACT("Compact", 4f),
    NORMAL("Normal", 10f),
    RELAXED("Relaxed", 18f),
}

enum class WordLineSpacing(val label: String, val multiplier: Float) {
    SINGLE("1.0×", 1.0f),
    COMFORT("1.25×", 1.25f),
    ONE_HALF("1.5×", 1.5f),
    DOUBLE("2.0×", 2.0f),
}

enum class WordPagePreset(val label: String, val widthTwips: Int, val heightTwips: Int) {
    LETTER("US Letter", 12240, 15840),
    A4("A4", 11906, 16838),
}

private val SENTENCE_END = Regex("(?<=[.!?])\\s+")

data class WordSidecarMeta(
    val headerText: String = "",
    val footerText: String = "",
    val spacing: WordParagraphSpacing = WordParagraphSpacing.NORMAL,
    val lineSpacing: WordLineSpacing = WordLineSpacing.COMFORT,
    val pageBreakIds: Set<String> = emptySet(),
)

data class WordSnapshot(
    val document: WordDocument,
    val selectedBlockId: String?,
    val meta: WordSidecarMeta,
)

data class WordMatch(val blockIndex: Int, val blockId: String, val start: Int, val end: Int)

data class WordOutlineItem(val blockIndex: Int, val blockId: String, val style: BlockStyle, val text: String)

/** A request to put the cursor somewhere, once that paragraph is on screen. */
data class WordFocus(val blockId: String, val at: Int, val stamp: Long = System.nanoTime())

data class WordCell(val tableId: String, val row: Int, val column: Int)

class WordEditorState(
    private val context: Context,
    val documentId: String,
    val displayName: String,
    val extension: String,
    val file: File,
    private val store: WorkspaceStore,
    private val repository: DocumentRepository,
    internal val scope: CoroutineScope,
) {
    private val engine = WordEngine()
    private val metaFile: File
        get() = File(context.filesDir, "editor_meta").apply { mkdirs() }
            .let { dir -> File(dir, "word_${TextFormats.safeFileName(file.name)}.json") }

    var currentTitle by mutableStateOf(displayName)
        private set
    var document by mutableStateOf(WordDocument(title = displayName))
        private set
    var meta by mutableStateOf(WordSidecarMeta())
        private set
    var selectedBlockId by mutableStateOf<String?>(null)
    var selectionRange by mutableStateOf<Pair<Int, Int>?>(null)

    var focusRequest by mutableStateOf<WordFocus?>(null)
    var activeCell by mutableStateOf<WordCell?>(null)
    /** With the keyboard open, formatting without a selection applies to the word or to what is typed next. */
    var keyboardOpen = false
    private var cursor by mutableStateOf(0)
    val caret: Int get() = cursor
    /** A table cell that should take the cursor once it is on screen. */
    var cellFocus by mutableStateOf<WordCell?>(null)

    /** Counted a moment after typing pauses, away from the screen's own thread. */
    var words by mutableStateOf(0)
        private set
    var readMinutes by mutableStateOf(1)
        private set

    /** Pages as they print, or one long column that fits the phone. */
    private val prefs = context.getSharedPreferences("kite_word", Context.MODE_PRIVATE)
    var desktopView by mutableStateOf(prefs.getBoolean("desktop_view", false))
        private set
    fun toggleDesktopView() { desktopView = !desktopView; prefs.edit().putBoolean("desktop_view", desktopView).apply() }
    private var typing by mutableStateOf<TextRun?>(null)

    val textWidthEmu: Long get() = (document.pageWidthTwips - document.marginTwips * 2).coerceAtLeast(1440) * 635L

    var isLoading by mutableStateOf(true)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set
    var saveStatus by mutableStateOf(WordSaveStatus.LOADING)
        private set
    var message by mutableStateOf<String?>(null)
    var lastSavedAt by mutableStateOf<Long?>(null)
        private set

    var hasRecoveryDraft by mutableStateOf(false)
        private set
    var recoveryDraftTime by mutableStateOf<Long?>(null)
        private set
    private var pendingDraftBytes: ByteArray? = null

    var hasExternalConflict by mutableStateOf(false)
        private set
    private var knownDiskModifiedMs: Long = 0L
    private var conflictAcknowledged: Boolean = false

    var findQuery by mutableStateOf("")
    var replaceQuery by mutableStateOf("")
    var findMatchCase by mutableStateOf(false)
    var activeMatchIndex by mutableStateOf(0)


    private val undoStack = ArrayDeque<WordSnapshot>()
    private val redoStack = ArrayDeque<WordSnapshot>()
    private val saveMutex = Mutex()
    private var draftJob: Job? = null
    private var autosaveJob: Job? = null
    private var lastTypingUndoPushMs = 0L

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    val normalizedExt: String
        get() = extension.lowercase(Locale.ROOT).ifBlank { TextFormats.extension(file.name) }.ifBlank { "docx" }

    val isSaving: Boolean
        get() = saveStatus == WordSaveStatus.SAVING || saveStatus == WordSaveStatus.LOADING

    val isDirty: Boolean
        get() = saveStatus == WordSaveStatus.UNSAVED ||
            saveStatus == WordSaveStatus.DRAFT_SAVED ||
            saveStatus == WordSaveStatus.ERROR

    val selectedBlock: WordBlock?
        get() = document.blocks.firstOrNull { it.id == selectedBlockId } ?: document.blocks.firstOrNull()

    val selectedTable: WordTable?
        get() = selectedBlock?.tableId?.let { tid -> document.tables.firstOrNull { it.id == tid } }

    val isLandscape: Boolean
        get() = document.pageWidthTwips > document.pageHeightTwips

    val pagePreset: WordPagePreset
        get() = if (minOf(document.pageWidthTwips, document.pageHeightTwips) in 11800..12000) {
            WordPagePreset.A4
        } else {
            WordPagePreset.LETTER
        }

    val effectiveHeaderText: String
        get() = meta.headerText.ifBlank { document.headerFooter.headerText.orEmpty() }

    val effectiveFooterText: String
        get() = meta.footerText.ifBlank { document.headerFooter.footerText.orEmpty() }

    val showPageNumbers: Boolean
        get() = document.headerFooter.hasPageNumbers

    val pageBreakCount: Int
        get() = document.blocks.count(::isPageBreak)

    val estimatedPageCount: Int
        get() = maxOf(pageBreakCount + 1, ceil(document.wordCount / 350.0).toInt().coerceAtLeast(1))

    val paragraphCount: Int
        get() = document.blocks.count { !isPageBreak(it) && it.text.isNotBlank() }

    val sentenceCount: Int
        get() = document.blocks.filterNot(::isPageBreak).sumOf { b -> SENTENCE_END.split(b.text).count { it.trim().length > 1 } }

    val characterCountWithSpaces: Int
        get() = document.blocks.filterNot(::isPageBreak).sumOf { it.text.length }

    val outlineItems: List<WordOutlineItem>
        get() = document.blocks.mapIndexedNotNull { index, block ->
            if (block.style in setOf(BlockStyle.TITLE, BlockStyle.HEADING_1, BlockStyle.HEADING_2, BlockStyle.HEADING_3) && block.text.isNotBlank()) {
                WordOutlineItem(index, block.id, block.style, block.text.trim())
            } else {
                null
            }
        }

    val findMatches: List<WordMatch>
        get() {
            val query = findQuery
            if (query.isEmpty()) return emptyList()
            val out = ArrayList<WordMatch>()
            val seenTables = HashSet<String>()
            document.blocks.forEachIndexed { blockIdx, block ->
                if (isPageBreak(block)) return@forEachIndexed
                val tid = block.tableId
                if (tid != null && !seenTables.add(tid)) return@forEachIndexed
                val text = block.text
                var from = 0
                while (from <= text.length - query.length) {
                    val idx = text.indexOf(query, from, ignoreCase = !findMatchCase)
                    if (idx < 0) break
                    out += WordMatch(blockIdx, block.id, idx, idx + query.length)
                    from = idx + maxOf(1, query.length)
                }
            }
            return out
        }

    val activeMatch: WordMatch?
        get() {
            val matches = findMatches
            if (matches.isEmpty()) return null
            return matches[activeMatchIndex.coerceIn(0, matches.lastIndex)]
        }

    suspend fun keepCounting() = snapshotFlow { document }.collectLatest { doc ->
        if (words > 0) delay(500)
        val count = withContext(Dispatchers.Default) { doc.wordCount to TextFormats.readingMinutes(doc.plainText) }
        words = count.first; readMinutes = count.second
    }

    fun load() {
        scope.launch {
            isLoading = true
            loadError = null
            hasExternalConflict = false
            conflictAcknowledged = false
            try {
                val loadedMeta = withContext(Dispatchers.IO) { readMeta() }
                val bytes = withContext(Dispatchers.IO) {
                    when {
                        file.isFile -> file.readBytes()
                        store.exists(file.name) -> store.read(file.name)
                        else -> null
                    }
                }
                val loadedDoc = withContext(Dispatchers.Default) {
                    if (bytes == null || bytes.isEmpty()) {
                        engine.create(DocumentKind.WORD, currentTitle)
                    } else {
                        engine.open(normalizedExt, bytes).copy(title = currentTitle)
                    }
                }
                val normalizedDoc = if (loadedDoc.blocks.isEmpty()) {
                    loadedDoc.copy(blocks = listOf(WordBlock()))
                } else {
                    loadedDoc
                }
                val mergedMeta = loadedMeta.copy(
                    headerText = loadedMeta.headerText.ifBlank { normalizedDoc.headerFooter.headerText.orEmpty() },
                    footerText = loadedMeta.footerText.ifBlank { normalizedDoc.headerFooter.footerText.orEmpty() },
                )
                document = normalizedDoc
                meta = mergedMeta
                selectedBlockId = normalizedDoc.blocks.firstOrNull()?.id
                val diskTime = withContext(Dispatchers.IO) { file.takeIf { it.isFile }?.lastModified() ?: 0L }
                knownDiskModifiedMs = diskTime
                lastSavedAt = diskTime.takeIf { it > 0L }
                saveStatus = WordSaveStatus.SAVED
                undoStack.clear()
                redoStack.clear()
                syncHistoryFlags()

                val draftBytes = store.loadDraft(file.name)
                if (draftBytes != null) {
                    pendingDraftBytes = draftBytes
                    recoveryDraftTime = store.draftTime(file.name)
                    hasRecoveryDraft = true
                }
            } catch (e: Exception) {
                loadError = e.message ?: "Could not open this document."
                saveStatus = WordSaveStatus.ERROR
            } finally {
                isLoading = false
            }
        }
    }

    fun reloadFromDisk() {
        discardRecoveryDraft()
        load()
    }

    fun dismissConflictAndSave() {
        hasExternalConflict = false
        conflictAcknowledged = true
        saveNow(silent = false, forceOverwrite = true)
    }

    fun renameDocument(newTitle: String) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty() || trimmed == currentTitle) return
        currentTitle = trimmed
        document = document.copy(title = trimmed)
        OpenTabsRegistry.updateTitle(documentId, trimmed)
        scope.launch {
            try {
                documentId.toLongOrNull()?.let { id ->
                    repository.find(id)?.let { entity -> repository.rename(entity, trimmed) }
                }
                markDirty()
                message = "Renamed to \"$trimmed\""
            } catch (e: Exception) {
                message = "Could not rename: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun restoreRecoveryDraft() {
        val bytes = pendingDraftBytes ?: return
        scope.launch {
            try {
                val recovered = withContext(Dispatchers.Default) {
                    engine.open(draftFormat(), bytes).copy(title = currentTitle)
                }
                pushUndoSnapshot()
                document = if (recovered.blocks.isEmpty()) recovered.copy(blocks = listOf(WordBlock())) else recovered
                selectedBlockId = document.blocks.firstOrNull()?.id
                hasRecoveryDraft = false
                pendingDraftBytes = null
                saveStatus = WordSaveStatus.UNSAVED
                message = "Recovered unsaved draft"
                scheduleAutosave()
            } catch (e: Exception) {
                message = "Could not restore draft: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun discardRecoveryDraft() {
        hasRecoveryDraft = false
        pendingDraftBytes = null
        scope.launch {
            store.discardDraft(file.name)
        }
    }

    fun isPageBreak(block: WordBlock): Boolean =
        block.tableId == null && block.imageId == null && block.note == null &&
            (block.id in meta.pageBreakIds || (block.style == BlockStyle.BODY && block.text == PAGE_BREAK_MARKER))

    fun tableForBlock(block: WordBlock): WordTable? =
        block.tableId?.let { tid -> document.tables.firstOrNull { it.id == tid } }

    fun isFirstBlockOfTable(blockIndex: Int, block: WordBlock): Boolean {
        val tid = block.tableId ?: return false
        for (i in 0 until blockIndex) {
            if (document.blocks[i].tableId == tid) return false
        }
        return document.tables.any { it.id == tid }
    }

    fun saveNow(silent: Boolean = false, forceOverwrite: Boolean = false) {
        if (isLoading || loadError != null) return
        autosaveJob?.cancel()
        scope.launch {
            saveMutex.withLock {
                val diskModified = withContext(Dispatchers.IO) { file.takeIf { it.isFile }?.lastModified() ?: 0L }
                if (!forceOverwrite && !conflictAcknowledged && knownDiskModifiedMs > 0L && diskModified > knownDiskModifiedMs + 2000L) {
                    hasExternalConflict = true
                    if (!silent) message = "File changed on disk — choose Reload or Keep mine."
                    return@withLock
                }
                saveStatus = WordSaveStatus.SAVING
                try {
                    val saveExt = writableExtension()
                    val snapshotDoc = document
                    val snapshotMeta = meta
                    val bytes = withContext(Dispatchers.Default) { engine.save(saveExt, snapshotDoc) }
                    val isWorkspaceFile = withContext(Dispatchers.IO) {
                        val workspaceFile = store.fileFor(file.name)
                        file.canonicalPath == workspaceFile.canonicalPath
                    }
                    if (isWorkspaceFile) {
                        store.writeAtomic(file.name, bytes)
                        withContext(Dispatchers.IO) { writeMeta(snapshotMeta) }
                    } else {
                        withContext(Dispatchers.IO) {
                            writeSmallAtomic(file, bytes)
                            writeMeta(snapshotMeta)
                        }
                    }
                    store.discardDraft(file.name)
                    hasRecoveryDraft = false
                    pendingDraftBytes = null
                    hasExternalConflict = false
                    conflictAcknowledged = false
                    documentId.toLongOrNull()?.let { id ->
                        repository.find(id)?.let { entity -> repository.markSaved(entity, bytes.size.toLong()) }
                    }
                    val savedAt = withContext(Dispatchers.IO) { file.takeIf { it.isFile }?.lastModified() ?: System.currentTimeMillis() }
                    knownDiskModifiedMs = savedAt
                    lastSavedAt = System.currentTimeMillis()
                    saveStatus = WordSaveStatus.SAVED
                    if (!silent) message = "Saved ${TextFormats.bytes(bytes.size.toLong())}"
                } catch (e: Exception) {
                    saveStatus = WordSaveStatus.ERROR
                    message = e.message ?: "Could not save document"
                }
            }
        }
    }

    fun exportAndShare(targetExt: String, onShare: (File, String) -> Unit) {
        scope.launch {
            try {
                val ext = targetExt.lowercase(Locale.ROOT)
                val bytes = withContext(Dispatchers.Default) { engine.save(ext, document) }
                val outFile = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val safe = TextFormats.safeFileName(currentTitle, "Document")
                    val target = File(dir, "$safe.$ext")
                    writeSmallAtomic(target, bytes)
                    target
                }
                documentId.toLongOrNull()?.let { id ->
                    repository.find(id)?.let { entity -> repository.recordExport(entity, ext.uppercase(Locale.ROOT)) }
                }
                onShare(outFile, MimeTypes.mime(ext))
            } catch (e: Exception) {
                message = "Export failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun exportToUri(targetExt: String, uri: Uri) {
        scope.launch {
            try {
                val ext = targetExt.lowercase(Locale.ROOT)
                val bytes = withContext(Dispatchers.Default) { engine.save(ext, document) }
                val ok = store.exportToUri(uri, bytes)
                if (ok) {
                    documentId.toLongOrNull()?.let { id ->
                        repository.find(id)?.let { entity -> repository.recordExport(entity, ext.uppercase(Locale.ROOT)) }
                    }
                    message = "Exported .$ext"
                } else {
                    message = "Could not write to selected location"
                }
            } catch (e: Exception) {
                message = "Export failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    /** All pages under each other in one picture, for chats that show pictures but not documents. */
    fun sharePicture(onShare: (File, String) -> Unit) {
        scope.launch {
            try {
                val pages = withContext(Dispatchers.Default) { WordPrintHelper.pages(document, effectiveHeaderText, effectiveFooterText, showPageNumbers, meta.lineSpacing.multiplier, meta.pageBreakIds, WordPrintHelper.Cache()) }
                val count = minOf(pages.count, MAX_PICTURE_PAGES)
                val file = withContext(Dispatchers.Default) {
                    val k = (if (count <= 6) 1080f else 760f) / pages.width
                    val tall = (pages.height * k).toInt()
                    val gap = 12
                    val bitmap = android.graphics.Bitmap.createBitmap((pages.width * k).toInt(), (tall + gap) * count - gap, android.graphics.Bitmap.Config.RGB_565)
                    try {
                        val canvas = android.graphics.Canvas(bitmap)
                        canvas.drawColor(0xFFDEDDD6.toInt())
                        val white = android.graphics.Paint().apply { color = -1 }
                        for (i in 0 until count) {
                            canvas.save(); canvas.translate(0f, i * (tall + gap).toFloat()); canvas.drawRect(0f, 0f, bitmap.width.toFloat(), tall.toFloat(), white)
                            canvas.scale(k, k); pages.draw(canvas, i); canvas.restore()
                        }
                        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                        File(dir, "${TextFormats.safeFileName(currentTitle, "Document")}.png").also { f -> f.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
                    } finally { bitmap.recycle() }
                }
                if (pages.count > count) message = "The picture shows the first $count of ${pages.count} pages"
                onShare(file, "image/png")
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                message = "The picture could not be made"
            }
        }
    }

    fun exportPdfAndShare(onShare: (File, String) -> Unit) {
        scope.launch {
            try {
                val snapshotDoc = document
                val header = effectiveHeaderText
                val footer = effectiveFooterText
                val showNums = showPageNumbers
                val mult = meta.lineSpacing.multiplier
                val breaks = meta.pageBreakIds
                val bytes = withContext(Dispatchers.Default) {
                    WordPrintHelper.renderPdfBytes(
                        document = snapshotDoc,
                        headerText = header,
                        footerText = footer,
                        showPageNumbers = showNums,
                        lineSpacingMultiplier = mult,
                        pageBreakIds = breaks,
                    )
                }
                val outFile = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val safe = TextFormats.safeFileName(currentTitle, "Document")
                    val target = File(dir, "$safe.pdf")
                    writeSmallAtomic(target, bytes)
                    target
                }
                documentId.toLongOrNull()?.let { id ->
                    repository.find(id)?.let { entity -> repository.recordExport(entity, "PDF") }
                }
                onShare(outFile, MimeTypes.mime("pdf"))
            } catch (e: Exception) {
                message = "PDF export failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun printDocument() {
        val ok = WordPrintHelper.print(
            context = context,
            jobName = currentTitle,
            document = document,
            headerText = effectiveHeaderText,
            footerText = effectiveFooterText,
            showPageNumbers = showPageNumbers,
            lineSpacingMultiplier = meta.lineSpacing.multiplier,
            pageBreakIds = meta.pageBreakIds,
        )
        if (!ok) message = "Print service is unavailable on this device"
    }

    fun suggestedExportName(ext: String): String =
        "${TextFormats.safeFileName(currentTitle, "Document")}.${ext.lowercase(Locale.ROOT)}"

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(currentSnapshot())
        document = prev.document
        meta = prev.meta
        selectedBlockId = prev.selectedBlockId ?: document.blocks.firstOrNull()?.id
        syncHistoryFlags()
        markDirty()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(currentSnapshot())
        document = next.document
        meta = next.meta
        selectedBlockId = next.selectedBlockId ?: document.blocks.firstOrNull()?.id
        syncHistoryFlags()
        markDirty()
    }

    fun updateBlockText(blockId: String, newText: String) {
        val idx = document.blocks.indexOfFirst { it.id == blockId }
        if (idx < 0) return
        val block = document.blocks[idx]
        if (block.text == newText) return
        val now = System.currentTimeMillis()
        if (now - lastTypingUndoPushMs > 900L) {
            pushUndoSnapshot()
            lastTypingUndoPushMs = now
        }
        val updatedRuns = replaceTextPreservingRuns(block.runs, newText, typing)
        typing = null
        val blocks = document.blocks.toMutableList()
        blocks[idx] = block.copy(runs = updatedRuns)
        document = document.copy(blocks = blocks)
        markDirty()
    }

    /** Enter starts a new paragraph; pasted lines become paragraphs of their own. */
    fun typeNewLine(blockId: String, newText: String) {
        val idx = document.blocks.indexOfFirst { it.id == blockId }
        val block = document.blocks.getOrNull(idx) ?: return
        val old = block.text
        val list = block.style == BlockStyle.BULLET || block.style == BlockStyle.NUMBERED
        pushUndoSnapshot()
        lastTypingUndoPushMs = 0L
        if (old.isEmpty() && newText == "\n" && (list || block.indent > 0)) { // Enter on an empty point ends the list.
            replaceBlock(idx, if (block.indent > 0) block.copy(indent = block.indent - 1) else block.copy(style = BlockStyle.BODY))
            focusRequest = WordFocus(blockId, 0)
            return
        }
        var prefix = 0
        while (prefix < old.length && prefix < newText.length && old[prefix] == newText[prefix]) prefix++
        var suffix = 0
        while (suffix < old.length - prefix && suffix < newText.length - prefix && old[old.lastIndex - suffix] == newText[newText.lastIndex - suffix]) suffix++
        val end = newText.length - suffix
        val runs = replaceTextPreservingRuns(block.runs, newText, typing)
        typing = null
        val cuts = (prefix until end).filter { newText[it] == '\n' }
        if (cuts.isEmpty()) return
        val bounds = listOf(-1) + cuts + newText.length
        val heading = block.style in setOf(BlockStyle.TITLE, BlockStyle.HEADING_1, BlockStyle.HEADING_2, BlockStyle.HEADING_3)
        val parts = (0..cuts.size).map { k ->
            val from = bounds[k] + 1; val to = bounds[k + 1]
            val model = sliceRuns(runs, 0, from).lastOrNull() ?: runs.first()
            val slice = sliceRuns(runs, from, to).ifEmpty { listOf(model.copy(text = "", link = null)) }
            when {
                k == 0 -> block.copy(runs = slice)
                // What follows a heading is ordinary text.
                heading && from >= newText.length -> WordBlock()
                else -> block.copy(id = UUID.randomUUID().toString(), runs = slice, like = block.like ?: block.id)
            }
        }
        val blocks = document.blocks.toMutableList()
        blocks.removeAt(idx)
        blocks.addAll(idx, parts)
        document = document.copy(blocks = blocks)
        selectedBlockId = parts.last().id
        selectionRange = null
        cursor = end - cuts.last() - 1
        focusRequest = WordFocus(parts.last().id, cursor)
        markDirty()
    }

    /** Backspace at the start of a paragraph. */
    fun joinWithPrevious(blockId: String): Boolean {
        val idx = document.blocks.indexOfFirst { it.id == blockId }
        val block = document.blocks.getOrNull(idx) ?: return false
        if (block.style == BlockStyle.BULLET || block.style == BlockStyle.NUMBERED || block.indent > 0) {
            pushUndoSnapshot()
            replaceBlock(idx, if (block.indent > 0) block.copy(indent = block.indent - 1) else block.copy(style = BlockStyle.BODY))
            return true
        }
        val previous = document.blocks.getOrNull(idx - 1) ?: return false
        when {
            isPageBreak(previous) -> { deleteBlock(previous.id); selectedBlockId = blockId }
            previous.tableId != null || previous.imageId != null || previous.note != null -> {
                if (block.text.isEmpty() && idx < document.blocks.lastIndex) deleteBlock(blockId)
                selectedBlockId = previous.id
            }
            else -> {
                pushUndoSnapshot()
                val at = previous.text.length
                val merged = previous.copy(runs = coalesceRuns(previous.runs + block.runs).ifEmpty { listOf(TextRun()) })
                val blocks = document.blocks.toMutableList()
                blocks.removeAt(idx)
                blocks[idx - 1] = if (previous.text.isEmpty()) block.copy(id = previous.id) else merged
                document = document.copy(blocks = blocks)
                selectedBlockId = previous.id
                focusRequest = WordFocus(previous.id, at)
                markDirty()
            }
        }
        return true
    }

    private fun replaceBlock(index: Int, block: WordBlock) {
        document = document.copy(blocks = document.blocks.toMutableList().also { it[index] = block })
        markDirty()
    }

    fun moveCursor(start: Int, end: Int, typed: Boolean) {
        if (!typed && start != cursor) typing = null
        cursor = start
        selectionRange = if (start != end) start to end else null
    }

    // ---- Pictures ----

    fun insertPictures(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val after = selectedBlockId
        scope.launch {
            val pictures = withContext(Dispatchers.IO) { uris.mapNotNull { runCatching { PictureImport.read(context, it) }.getOrNull() } }
            if (pictures.isEmpty()) { message = "That picture could not be opened"; return@launch }
            pushUndoSnapshot()
            val blocks = document.blocks.toMutableList()
            var at = blocks.indexOfLast { b -> b.id == after || (b.tableId != null && b.tableId == blocks.firstOrNull { it.id == after }?.tableId) }.let { if (it < 0) blocks.size else it + 1 }
            for (picture in pictures) {
                val meta = store(picture)
                val block = WordBlock(imageId = meta.id, alignment = BlockAlignment.CENTER)
                blocks.add(at++, block)
                selectedBlockId = block.id
            }
            // There is always a line to type on after the picture.
            if (at == blocks.size) blocks += WordBlock()
            document = document.copy(blocks = blocks)
            activeCell = null
            markDirty()
        }
    }

    fun replacePicture(blockId: String, uri: Uri) {
        scope.launch {
            val picture = withContext(Dispatchers.IO) { runCatching { PictureImport.read(context, uri) }.getOrNull() }
            if (picture == null) { message = "That picture could not be opened"; return@launch }
            val idx = document.blocks.indexOfFirst { it.id == blockId }
            val old = document.blocks.getOrNull(idx)?.let(document::imageFor) ?: return@launch
            pushUndoSnapshot()
            val width = old.widthEmu ?: (textWidthEmu / 2)
            val meta = store(picture, width)
            replaceBlock(idx, document.blocks[idx].copy(imageId = meta.id))
        }
    }

    private fun store(picture: ImportedPicture, widthEmu: Long? = null): WordImageMeta {
        val width = widthEmu ?: minOf(textWidthEmu, picture.width * 9525L)
        val path = "word/media/kite-${UUID.randomUUID()}.${picture.extension}"
        val type = if (picture.extension == "jpg") "image/jpeg" else "image/${picture.extension}"
        val meta = WordImageMeta(targetPath = path, contentType = type, widthEmu = width, heightEmu = width * picture.height / picture.width.coerceAtLeast(1))
        document = document.copy(images = document.images + meta, embeddedMedia = document.embeddedMedia + (path to picture.bytes))
        return meta
    }

    fun beginPictureResize() = pushUndoSnapshot()

    /** The text as it is now, for fields that may have been drawn a moment ago. */
    fun textNow(blockId: String): String? = Snapshot.withoutReadObservation { document.blocks.firstOrNull { it.id == blockId }?.text }
    fun cellNow(tableId: String, row: Int, column: Int): String? = Snapshot.withoutReadObservation { document.tables.firstOrNull { it.id == tableId }?.rows?.getOrNull(row)?.getOrNull(column)?.text }

    /** Makes the picture, as it is turned, take up this share of the text width. */
    fun fitPicture(blockId: String, share: Float) {
        val img = document.blocks.firstOrNull { it.id == blockId }?.let(document::imageFor) ?: return
        val w = (img.widthEmu ?: 3_810_000L).toFloat(); val h = (img.heightEmu ?: 2_540_000L).toFloat()
        val box = com.kiteoffice.core.design.Pose(0f, 0f, w, h, img.rotation).bounds
        val pageShare = (document.pageHeightTwips - document.marginTwips * 2).coerceAtLeast(1440) * 635f / box.height
        resizePicture(blockId, minOf(share * w / box.width, pageShare * w / textWidthEmu))
    }

    /** Sets the width as a share of the text width; the height follows. */
    fun resizePicture(blockId: String, share: Float) {
        val id = document.blocks.firstOrNull { it.id == blockId }?.imageId ?: return
        document = document.copy(images = document.images.map { img ->
            if (img.id != id) img else {
                val width = (share.coerceIn(.06f, 1f) * textWidthEmu).toLong()
                img.copy(widthEmu = width, heightEmu = width * (img.heightEmu ?: 2L) / (img.widthEmu ?: 3L).coerceAtLeast(1))
            }
        })
        markDirty()
    }

    fun placePicture(blockId: String, share: Float, angle: Float) { resizePicture(blockId, share); turnPicture(blockId, angle) }

    fun turnPicture(blockId: String, angle: Float) {
        val id = document.blocks.firstOrNull { it.id == blockId }?.imageId ?: return
        document = document.copy(images = document.images.map { if (it.id == id) it.copy(rotation = com.kiteoffice.core.design.Pose.normal(angle)) else it })
        markDirty()
    }

    /** Lines a picture up left, in the middle or right, depending on where along the line it was dropped (0 to 1). */
    fun alignPicture(blockId: String, at: Float) {
        val i = document.blocks.indexOfFirst { it.id == blockId }.takeIf { it >= 0 } ?: return
        replaceBlock(i, document.blocks[i].copy(alignment = if (at < .36f) BlockAlignment.START else if (at > .64f) BlockAlignment.END else BlockAlignment.CENTER))
    }

    /** While a picture is dragged: the block it would land in front of. */
    var dropBefore by mutableStateOf<Int?>(null)

    fun moveBlockTo(blockId: String, before: Int) {
        val from = document.blocks.indexOfFirst { it.id == blockId }.takeIf { it >= 0 } ?: return
        val blocks = document.blocks.toMutableList()
        val block = blocks.removeAt(from)
        blocks.add((if (before > from) before - 1 else before).coerceIn(0, blocks.size), block)
        if (blocks == document.blocks) return
        document = document.copy(blocks = blocks)
        markDirty()
    }

    // ---- Lists, links ----

    fun changeIndent(delta: Int) = mutateSelectedBlock { it.copy(indent = (it.indent + delta).coerceIn(0, 6)) }

    fun setLink(address: String?) {
        val url = address?.trim()?.ifEmpty { null }?.let { if (Regex("(?i)[a-z][a-z0-9+.-]*:.*|#.*").matches(it)) it else if ('@' in it) "mailto:$it" else "https://$it" }
        if (url != null && selectionRange == null && (selectedBlock?.text.isNullOrEmpty() || wordAt(selectedBlock?.text.orEmpty(), cursor) == null)) {
            val block = selectedBlock ?: return
            val idx = document.blocks.indexOfFirst { it.id == block.id }
            if (idx < 0 || block.tableId != null) return
            pushUndoSnapshot()
            val at = cursor.coerceIn(0, block.text.length)
            val runs = sliceRuns(block.runs, 0, at) + TextRun(url.removePrefix("mailto:").removePrefix("https://"), link = url) + sliceRuns(block.runs, at, block.text.length)
            replaceBlock(idx, block.copy(runs = runs))
        } else transformActiveRuns(always = true) { it.copy(link = url) }
    }

    fun addBlock(style: BlockStyle = BlockStyle.BODY, initialText: String = "", afterBlockId: String? = selectedBlockId): String {
        pushUndoSnapshot()
        val newBlock = WordBlock(style = style, runs = listOf(TextRun(text = initialText)))
        val blocks = document.blocks.toMutableList()
        val insertIndex = afterBlockId?.let { id -> blocks.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }?.plus(1) ?: blocks.size
        blocks.add(insertIndex, newBlock)
        document = document.copy(blocks = blocks)
        selectedBlockId = newBlock.id
        selectionRange = null
        markDirty()
        return newBlock.id
    }

    fun insertPageBreak(afterBlockId: String? = selectedBlockId) {
        pushUndoSnapshot()
        val brk = WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun(PAGE_BREAK_MARKER)))
        val trailing = WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun("")))
        val blocks = document.blocks.toMutableList()
        val insertIndex = afterBlockId?.let { id -> blocks.indexOfFirst { it.id == id } }?.takeIf { it >= 0 }?.plus(1) ?: blocks.size
        blocks.add(insertIndex, brk)
        blocks.add(insertIndex + 1, trailing)
        document = document.copy(blocks = blocks)
        meta = meta.copy(pageBreakIds = meta.pageBreakIds + brk.id)
        selectedBlockId = trailing.id
        markDirty()
    }

    // ---- Table helpers (persisted via WordDocument.tables + <w:tbl> in WordEngine) ----

    fun insertTable(rows: Int = 3, cols: Int = 3, afterBlockId: String? = selectedBlockId) {
        val safeRows = rows.coerceIn(1, 50)
        val safeCols = cols.coerceIn(1, 12)
        pushUndoSnapshot()
        val tableRows = List(safeRows) { r ->
            List(safeCols) {
                WordTableCell(runs = listOf(TextRun(bold = r == 0)), fillArgb = if (r == 0) 0xFFEFEDE8.toInt() else null)
            }
        }
        val insertIndex = afterBlockId
            ?.let { id -> document.blocks.indexOfFirst { it.id == id } }
            ?.takeIf { it >= 0 }
            ?.plus(1)
            ?: document.blocks.size
        val table = WordTable(rows = tableRows, afterBlockIndex = (insertIndex - 1).coerceAtLeast(-1))
        val anchorBlock = WordBlock(
            style = BlockStyle.BODY,
            runs = listOf(TextRun(flattenTableSummary(table))),
            tableId = table.id,
        )
        val blocks = document.blocks.toMutableList()
        blocks.add(insertIndex, anchorBlock)
        document = document.copy(
            blocks = blocks,
            tables = document.tables + table,
        )
        selectedBlockId = anchorBlock.id
        selectionRange = null
        markDirty()
    }

    fun updateTableCell(tableId: String, rowIndex: Int, colIndex: Int, newText: String) {
        val tIdx = document.tables.indexOfFirst { it.id == tableId }
        if (tIdx < 0) return
        val table = document.tables[tIdx]
        val row = table.rows.getOrNull(rowIndex) ?: return
        val cell = row.getOrNull(colIndex) ?: return
        if (cell.text == newText) return
        val now = System.currentTimeMillis()
        if (now - lastTypingUndoPushMs > 900L) {
            pushUndoSnapshot()
            lastTypingUndoPushMs = now
        }
        val updatedRows = table.rows.mapIndexed { r, cols ->
            if (r != rowIndex) cols else cols.mapIndexed { c, existing ->
                if (c != colIndex) existing else existing.copy(runs = replaceTextPreservingRuns(existing.runs, newText, typing))
            }
        }
        typing = null
        replaceTable(tIdx, table.copy(rows = updatedRows))
    }

    fun addTableRow(tableId: String) {
        val tIdx = document.tables.indexOfFirst { it.id == tableId }
        if (tIdx < 0) return
        val table = document.tables[tIdx]
        val after = activeCell?.takeIf { it.tableId == tableId }?.row?.coerceIn(table.rows.indices) ?: table.rows.lastIndex
        val model = table.rows[after]
        pushUndoSnapshot()
        val row = model.map { WordTableCell(alignment = it.alignment, span = it.span, fillArgb = it.fillArgb.takeIf { after > 0 }) }
        replaceTable(tIdx, table.copy(rows = table.rows.toMutableList().also { it.add(after + 1, row) }))
    }

    fun addTableColumn(tableId: String) {
        val tIdx = document.tables.indexOfFirst { it.id == tableId }
        if (tIdx < 0) return
        val table = document.tables[tIdx]
        if (table.rows.maxOf { it.size } >= 20) { message = "A table can have up to 20 columns"; return }
        val after = activeCell?.takeIf { it.tableId == tableId }?.column ?: table.rows.maxOf { it.lastIndex }
        pushUndoSnapshot()
        val rows = table.rows.map { row -> val at = after.coerceAtMost(row.lastIndex); row.toMutableList().also { it.add(at + 1, WordTableCell(runs = listOf(TextRun(bold = row[at].runs.all { r -> r.bold })), alignment = row[at].alignment, fillArgb = row[at].fillArgb)) } }
        replaceTable(tIdx, table.copy(rows = rows, columnShares = emptyList()))
    }

    fun deleteTableRow(tableId: String, rowIndex: Int? = null) {
        val tIdx = document.tables.indexOfFirst { it.id == tableId }
        if (tIdx < 0) return
        val table = document.tables[tIdx]
        if (table.rows.size <= 1) {
            deleteTable(tableId)
            return
        }
        val target = (rowIndex ?: activeCell?.takeIf { it.tableId == tableId }?.row ?: table.rows.lastIndex).coerceIn(0, table.rows.lastIndex)
        pushUndoSnapshot()
        val updatedRows = table.rows.filterIndexed { i, _ -> i != target }
        replaceTable(tIdx, table.copy(rows = updatedRows))
    }

    fun deleteTableColumn(tableId: String, colIndex: Int? = null) {
        val tIdx = document.tables.indexOfFirst { it.id == tableId }
        if (tIdx < 0) return
        val table = document.tables[tIdx]
        val colCount = table.rows.firstOrNull()?.size ?: 0
        if (colCount <= 1) {
            deleteTable(tableId)
            return
        }
        val target = (colIndex ?: activeCell?.takeIf { it.tableId == tableId }?.column ?: (colCount - 1)).coerceIn(0, colCount - 1)
        if (table.rows.any { row -> row.any { it.span > 1 } }) { message = "This table has merged cells, so a column can't be removed here"; return }
        pushUndoSnapshot()
        val updatedRows = table.rows.map { row -> row.filterIndexed { i, _ -> i != target } }
        replaceTable(tIdx, table.copy(rows = updatedRows, columnShares = emptyList()))
    }

    fun deleteTable(tableId: String) {
        pushUndoSnapshot()
        val firstIdx = document.blocks.indexOfFirst { it.tableId == tableId }.coerceAtLeast(0)
        val remainingBlocks = document.blocks.filterNot { it.tableId == tableId }.toMutableList()
        if (remainingBlocks.isEmpty()) remainingBlocks += WordBlock()
        document = document.copy(
            blocks = remainingBlocks,
            tables = document.tables.filterNot { it.id == tableId },
        )
        selectedBlockId = remainingBlocks[firstIdx.coerceIn(0, remainingBlocks.lastIndex)].id
        markDirty()
    }

    private fun replaceTable(tableIndex: Int, updatedTable: WordTable) {
        val tables = document.tables.toMutableList()
        tables[tableIndex] = updatedTable
        val summary = flattenTableSummary(updatedTable)
        val blocks = ArrayList<WordBlock>(document.blocks.size)
        var anchored = false
        for (block in document.blocks) {
            if (block.tableId == updatedTable.id) {
                if (!anchored) {
                    blocks += block.copy(runs = listOf(TextRun(summary)))
                    anchored = true
                }
            } else {
                blocks += block
            }
        }
        if (!anchored) {
            blocks += WordBlock(runs = listOf(TextRun(summary)), tableId = updatedTable.id)
        }
        document = document.copy(blocks = blocks, tables = tables)
        markDirty()
    }

    fun duplicateBlock(blockId: String) {
        val idx = document.blocks.indexOfFirst { it.id == blockId }
        if (idx < 0) return
        pushUndoSnapshot()
        val src = document.blocks[idx]
        if (src.tableId != null) {
            val origTable = document.tables.firstOrNull { it.id == src.tableId }
            if (origTable != null) {
                val newTableId = UUID.randomUUID().toString()
                val newTable = origTable.copy(
                    id = newTableId,
                    rows = origTable.rows.map { r -> r.map { c -> c.copy(runs = c.runs.map { it.copy() }) } },
                )
                val copy = src.copy(id = UUID.randomUUID().toString(), tableId = newTableId, runs = src.runs.map { it.copy() })
                val blocks = document.blocks.toMutableList()
                blocks.add(idx + 1, copy)
                document = document.copy(blocks = blocks, tables = document.tables + newTable)
                selectedBlockId = copy.id
                markDirty()
                return
            }
        }
        val image = document.imageFor(src)?.copy(id = UUID.randomUUID().toString())
        if (image != null) document = document.copy(images = document.images + image)
        val copy = src.copy(id = UUID.randomUUID().toString(), imageId = image?.id, like = src.like ?: src.id)
        val blocks = document.blocks.toMutableList()
        blocks.add(idx + 1, copy)
        document = document.copy(blocks = blocks)
        if (isPageBreak(src)) meta = meta.copy(pageBreakIds = meta.pageBreakIds + copy.id)
        selectedBlockId = copy.id
        markDirty()
    }

    fun deleteBlock(blockId: String) {
        val idx = document.blocks.indexOfFirst { it.id == blockId }
        if (idx < 0) return
        val target = document.blocks[idx]
        if (target.tableId != null) {
            deleteTable(target.tableId!!)
            return
        }
        pushUndoSnapshot()
        val blocks = document.blocks.toMutableList()
        blocks.removeAt(idx)
        if (blocks.isEmpty()) blocks += WordBlock()
        document = document.copy(blocks = blocks)
        meta = meta.copy(pageBreakIds = meta.pageBreakIds - blockId)
        selectedBlockId = blocks[idx.coerceIn(0, blocks.lastIndex)].id
        selectionRange = null
        markDirty()
    }

    fun moveBlock(blockId: String, delta: Int) {
        val idx = document.blocks.indexOfFirst { it.id == blockId }
        val target = idx + delta
        if (idx < 0 || target !in document.blocks.indices) return
        pushUndoSnapshot()
        val blocks = document.blocks.toMutableList()
        val item = blocks.removeAt(idx)
        blocks.add(target, item)
        document = document.copy(blocks = blocks)
        markDirty()
    }

    fun canMoveBlock(blockId: String?, delta: Int): Boolean {
        val id = blockId ?: return false
        val idx = document.blocks.indexOfFirst { it.id == id }
        return idx >= 0 && (idx + delta) in document.blocks.indices
    }

    fun setBlockStyle(style: BlockStyle) {
        mutateSelectedBlock { it.copy(style = style) }
    }

    fun toggleBlockStyle(style: BlockStyle) {
        val current = selectedBlock?.style ?: return
        setBlockStyle(if (current == style) BlockStyle.BODY else style)
    }

    fun setBlockAlignment(alignment: BlockAlignment) {
        val cell = activeCell
        if (cell != null && selectedBlock?.tableId == cell.tableId) {
            pushUndoSnapshot()
            updateCell(cell) { it.copy(alignment = alignment) }
        } else mutateSelectedBlock { it.copy(alignment = alignment) }
    }

    fun cycleBlockAlignment() {
        val current = selectedBlock?.alignment ?: BlockAlignment.START
        val entries = BlockAlignment.entries
        val next = entries[(entries.indexOf(current) + 1) % entries.size]
        setBlockAlignment(next)
    }

    fun toggleBold() = transformActiveRuns { run -> run.copy(bold = !allSelectedMatch { it.bold }) }
    fun toggleItalic() = transformActiveRuns { run -> run.copy(italic = !allSelectedMatch { it.italic }) }
    fun toggleUnderline() = transformActiveRuns { run -> run.copy(underline = !allSelectedMatch { it.underline }) }

    fun toggleStrike() = transformActiveRuns { run -> run.copy(strike = !allSelectedMatch { it.strike }) }
    fun toggleScript(script: TextScript) = transformActiveRuns { run -> run.copy(script = if (allSelectedMatch { it.script == script }) TextScript.NORMAL else script) }
    fun setFontFamily(name: String?) = transformActiveRuns { it.copy(fontFamily = name) }
    fun clearFormatting() = transformActiveRuns(always = true) { TextRun(it.text, link = it.link) }
    fun setCellFill(argb: Int?) { val cell = activeCell ?: return; pushUndoSnapshot(); updateCell(cell) { it.copy(fillArgb = argb) } }

    fun setTextColor(argb: Int?) = transformActiveRuns { run -> run.copy(colorArgb = argb) }
    fun setHighlightColor(argb: Int?) = transformActiveRuns { run -> run.copy(highlightArgb = argb) }
    fun setFontSize(sizeSp: Float?) = transformActiveRuns { run -> run.copy(fontSizeSp = sizeSp?.coerceIn(6f, 96f)) }

    fun stepFontSize(deltaPt: Float) {
        val base = activeRunSample().fontSizeSp ?: defaultSizeForStyle(selectedBlock?.style ?: BlockStyle.BODY)
        setFontSize((base + deltaPt).coerceIn(9f, 48f))
    }

    fun updatePageSetup(
        preset: WordPagePreset,
        landscape: Boolean,
        marginTwips: Int,
        header: String,
        footer: String,
        spacing: WordParagraphSpacing,
        lineSpacing: WordLineSpacing = meta.lineSpacing,
        showPageNumbers: Boolean = document.headerFooter.hasPageNumbers,
    ) {
        pushUndoSnapshot()
        val w = if (landscape) maxOf(preset.widthTwips, preset.heightTwips) else minOf(preset.widthTwips, preset.heightTwips)
        val h = if (landscape) minOf(preset.widthTwips, preset.heightTwips) else maxOf(preset.widthTwips, preset.heightTwips)
        document = document.copy(
            pageWidthTwips = w,
            pageHeightTwips = h,
            marginTwips = marginTwips.coerceIn(360, 2880),
            headerFooter = WordHeaderFooterMeta(
                headerText = header.ifBlank { null },
                footerText = footer.ifBlank { null },
                hasPageNumbers = showPageNumbers,
            ),
        )
        meta = meta.copy(
            headerText = header,
            footerText = footer,
            spacing = spacing,
            lineSpacing = lineSpacing,
        )
        markDirty()
    }

    fun setPagePreset(preset: WordPagePreset) = updatePageSetup(
        preset = preset,
        landscape = isLandscape,
        marginTwips = document.marginTwips,
        header = effectiveHeaderText,
        footer = effectiveFooterText,
        spacing = meta.spacing,
        lineSpacing = meta.lineSpacing,
        showPageNumbers = showPageNumbers,
    )

    fun setOrientation(landscape: Boolean) = updatePageSetup(
        preset = pagePreset,
        landscape = landscape,
        marginTwips = document.marginTwips,
        header = effectiveHeaderText,
        footer = effectiveFooterText,
        spacing = meta.spacing,
        lineSpacing = meta.lineSpacing,
        showPageNumbers = showPageNumbers,
    )

    fun setMarginTwips(marginTwips: Int) {
        val clamped = marginTwips.coerceIn(360, 2880)
        if (document.marginTwips == clamped) return
        document = document.copy(marginTwips = clamped)
        markDirty()
    }

    fun setParagraphSpacing(spacing: WordParagraphSpacing) {
        if (meta.spacing == spacing) return
        pushUndoSnapshot()
        meta = meta.copy(spacing = spacing)
        markDirty()
    }

    fun setLineSpacing(lineSpacing: WordLineSpacing) {
        if (meta.lineSpacing == lineSpacing) return
        pushUndoSnapshot()
        meta = meta.copy(lineSpacing = lineSpacing)
        markDirty()
    }

    fun moveMatch(delta: Int): WordMatch? {
        val matches = findMatches
        if (matches.isEmpty()) return null
        val current = activeMatchIndex.coerceIn(0, matches.lastIndex)
        val next = (current + delta + matches.size) % matches.size
        activeMatchIndex = next
        return matches[next]
    }

    fun replaceCurrentMatch() {
        val matches = findMatches
        if (matches.isEmpty()) return
        val match = matches[activeMatchIndex.coerceIn(0, matches.lastIndex)]
        val block = document.blocks[match.blockIndex]
        if (block.tableId != null) {
            message = "Edit table matches directly or use Replace All"
            return
        }
        pushUndoSnapshot()
        val blocks = document.blocks.toMutableList()
        val replaced = block.text.replaceRange(match.start, match.end, replaceQuery)
        blocks[match.blockIndex] = block.copy(runs = replaceTextPreservingRuns(block.runs, replaced))
        document = document.copy(blocks = blocks)
        selectedBlockId = block.id
        activeMatchIndex = activeMatchIndex.coerceIn(0, (findMatches.size - 1).coerceAtLeast(0))
        markDirty()
    }

    fun replaceAllMatches() {
        val query = findQuery
        if (query.isEmpty()) return
        var count = 0
        val regex = Regex(Regex.escape(query), if (findMatchCase) emptySet() else setOf(RegexOption.IGNORE_CASE))
        val newTables = document.tables.map { table ->
            val rows = table.rows.map { row ->
                row.map { cell ->
                    val found = regex.findAll(cell.text).count()
                    if (found == 0) cell else {
                        count += found
                        val updated = regex.replace(cell.text) { replaceQuery }
                        cell.copy(runs = replaceTextPreservingRuns(cell.runs, updated))
                    }
                }
            }
            table.copy(rows = rows)
        }
        val tablesById = newTables.associateBy { it.id }
        val seenTables = HashSet<String>()
        val newBlocks = ArrayList<WordBlock>(document.blocks.size)
        for (block in document.blocks) {
            if (isPageBreak(block)) {
                newBlocks += block
                continue
            }
            val tid = block.tableId
            if (tid != null) {
                val updatedTable = tablesById[tid]
                if (updatedTable != null && seenTables.add(tid)) {
                    newBlocks += block.copy(runs = listOf(TextRun(flattenTableSummary(updatedTable))))
                } else if (updatedTable == null) {
                    newBlocks += block
                }
                continue
            }
            val found = regex.findAll(block.text).count()
            if (found == 0) {
                newBlocks += block
            } else {
                count += found
                val updated = regex.replace(block.text) { replaceQuery }
                newBlocks += block.copy(runs = replaceTextPreservingRuns(block.runs, updated))
            }
        }
        if (count == 0) {
            message = "No matches found"
            return
        }
        pushUndoSnapshot()
        document = document.copy(blocks = newBlocks, tables = newTables)
        activeMatchIndex = 0
        message = "Replaced $count occurrence${if (count == 1) "" else "s"}"
        markDirty()
    }

    private fun cellOf(at: WordCell?): WordTableCell? = at?.let { c -> document.tables.firstOrNull { it.id == c.tableId }?.rows?.getOrNull(c.row)?.getOrNull(c.column) }

    private fun updateCell(at: WordCell, change: (WordTableCell) -> WordTableCell) {
        val index = document.tables.indexOfFirst { it.id == at.tableId }
        val table = document.tables.getOrNull(index) ?: return
        replaceTable(index, table.copy(rows = table.rows.mapIndexed { r, row -> if (r != at.row) row else row.mapIndexed { c, cell -> if (c == at.column) change(cell) else cell } }))
    }

    /** The cell being edited, or else the selected paragraph. */
    private fun activeRuns(): List<TextRun>? = selectedBlock?.let { b -> if (b.tableId != null) cellOf(activeCell?.takeIf { it.tableId == b.tableId })?.runs else b.runs.takeIf { b.imageId == null && b.note == null } }

    val canFormatText: Boolean get() = activeRuns() != null

    fun activeAlignment(): BlockAlignment = cellOf(activeCell)?.takeIf { selectedBlock?.tableId == activeCell?.tableId }?.alignment ?: selectedBlock?.alignment ?: BlockAlignment.START

    fun activeRunSample(): TextRun {
        val runs = activeRuns() ?: return TextRun()
        typing?.let { return it }
        val range = selectionRange
        if (range != null) sliceRuns(runs, range.first, range.second).firstOrNull()?.let { return it }
        return sliceRuns(runs, cursor - 1, cursor).firstOrNull() ?: runs.firstOrNull() ?: TextRun()
    }

    fun clearMessage() {
        message = null
    }

    /** What formatting applies to now: the selection, the word at the cursor, or everything; null while typing between words. */
    private fun target(runs: List<TextRun>, always: Boolean = false): IntRange? {
        val text = runs.joinToString("") { it.text }
        selectionRange?.let { (a, b) -> return a.coerceIn(0, text.length) until b.coerceIn(0, text.length) }
        if (!keyboardOpen || text.isEmpty()) return text.indices
        return wordAt(text, cursor) ?: if (always) text.indices else null
    }

    private fun wordAt(text: String, at: Int): IntRange? {
        if (at <= 0 || at >= text.length || !text[at - 1].isLetterOrDigit() || !text[at].isLetterOrDigit()) return null
        var a = at; while (a > 0 && text[a - 1].isLetterOrDigit()) a--
        var b = at; while (b < text.length && text[b].isLetterOrDigit()) b++
        return a until b
    }

    private fun allSelectedMatch(predicate: (TextRun) -> Boolean): Boolean {
        val runs = activeRuns() ?: return false
        val range = target(runs) ?: return predicate(activeRunSample())
        return sliceRuns(runs, range.first, range.last + 1).ifEmpty { runs }.all(predicate)
    }

    private fun transformActiveRuns(always: Boolean = false, transform: (TextRun) -> TextRun) {
        val block = selectedBlock ?: return
        val runs = activeRuns() ?: return
        if (isPageBreak(block)) return
        val range = target(runs, always)
        if (range == null) { typing = transform(activeRunSample()).copy(text = ""); return }
        pushUndoSnapshot()
        val next = if (range.isEmpty()) runs.map(transform) else applyStyleToRange(runs, range.first, range.last + 1, transform)
        val cell = activeCell?.takeIf { it.tableId == block.tableId }
        if (cell != null) updateCell(cell) { it.copy(runs = next) } else replaceBlock(document.blocks.indexOfFirst { it.id == block.id }, block.copy(runs = next))
    }

    private fun mutateSelectedBlock(transform: (WordBlock) -> WordBlock) {
        val block = selectedBlock ?: return
        if (isPageBreak(block) || block.tableId != null) return
        val idx = document.blocks.indexOfFirst { it.id == block.id }
        if (idx < 0) return
        pushUndoSnapshot()
        val blocks = document.blocks.toMutableList()
        blocks[idx] = transform(block)
        document = document.copy(blocks = blocks)
        markDirty()
    }

    private fun currentSnapshot() = WordSnapshot(document, selectedBlockId, meta)

    private fun pushUndoSnapshot() {
        undoStack.addLast(currentSnapshot())
        while (undoStack.size > MAX_UNDO) undoStack.removeFirst()
        redoStack.clear()
        syncHistoryFlags()
    }

    private fun syncHistoryFlags() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }

    private fun markDirty() {
        saveStatus = WordSaveStatus.UNSAVED
        scheduleAutosave()
    }

    private fun scheduleAutosave() {
        draftJob?.cancel()
        draftJob = scope.launch {
            delay(1800L)
            try {
                val bytes = withContext(Dispatchers.Default) { engine.save(draftFormat(), document) }
                store.saveDraft(file.name, bytes)
                if (saveStatus == WordSaveStatus.UNSAVED) {
                    saveStatus = WordSaveStatus.DRAFT_SAVED
                }
            } catch (_: Exception) {
                // Keep unsaved state; explicit save will report any error.
            }
        }
        autosaveJob?.cancel()
        autosaveJob = scope.launch {
            delay(8000L)
            saveNow(silent = true)
        }
    }

    private fun writableExtension(): String = when (normalizedExt) {
        "docx", "odt", "rtf", "txt", "md" -> normalizedExt
        else -> "docx"
    }

    private fun draftFormat(): String = when (normalizedExt) {
        "docx", "odt", "rtf", "txt", "md" -> normalizedExt
        else -> "docx"
    }

    private fun writeSmallAtomic(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, ".${target.name}.tmp")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            if (!tmp.renameTo(target)) {
                val backup = File(target.parentFile, ".${target.name}.bak")
                if (target.isFile) target.copyTo(backup, overwrite = true)
                target.delete()
                if (!tmp.renameTo(target)) {
                    if (backup.isFile) backup.copyTo(target, overwrite = true)
                    throw DocumentException("Could not write ${target.name}")
                }
                backup.delete()
            }
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }

    private fun readMeta(): WordSidecarMeta {
        if (!metaFile.isFile) return WordSidecarMeta()
        return try {
            val json = JSONObject(metaFile.readText())
            val spacingName = json.optString("spacing", WordParagraphSpacing.NORMAL.name)
            val spacing = WordParagraphSpacing.entries.firstOrNull { it.name == spacingName } ?: WordParagraphSpacing.NORMAL
            val lineSpacingName = json.optString("lineSpacing", WordLineSpacing.COMFORT.name)
            val lineSpacing = WordLineSpacing.entries.firstOrNull { it.name == lineSpacingName } ?: WordLineSpacing.COMFORT
            val ids = HashSet<String>()
            val arr = json.optJSONArray("pageBreakIds")
            if (arr != null) {
                for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let(ids::add)
            }
            WordSidecarMeta(
                headerText = json.optString("headerText", ""),
                footerText = json.optString("footerText", ""),
                spacing = spacing,
                lineSpacing = lineSpacing,
                pageBreakIds = ids,
            )
        } catch (_: Exception) {
            WordSidecarMeta()
        }
    }

    private fun writeMeta(value: WordSidecarMeta) {
        val json = JSONObject().apply {
            put("headerText", value.headerText)
            put("footerText", value.footerText)
            put("spacing", value.spacing.name)
            put("lineSpacing", value.lineSpacing.name)
            put("pageBreakIds", JSONArray(value.pageBreakIds.toList()))
        }
        writeSmallAtomic(metaFile, json.toString().toByteArray(Charsets.UTF_8))
    }

    companion object {
        const val MAX_UNDO = 60
        private const val MAX_PICTURE_PAGES = 20
        const val PAGE_BREAK_MARKER = "---"

        private fun flattenTableSummary(table: WordTable): String =
            table.rows.mapNotNull { row ->
                row.map { it.text.trim() }.filter { it.isNotEmpty() }.joinToString("  ·  ").takeIf { it.isNotEmpty() }
            }.joinToString("\n")

        private fun replaceTextPreservingRuns(runs: List<TextRun>, newText: String, typing: TextRun? = null): List<TextRun> {
            val oldText = runs.joinToString("") { it.text }
            if (runs.isEmpty()) return listOf(TextRun(newText))
            if (runs.size == 1 && typing == null && runs[0].link == null) return listOf(runs[0].copy(text = newText))
            if (oldText == newText) return runs
            var prefix = 0
            while (prefix < oldText.length && prefix < newText.length && oldText[prefix] == newText[prefix]) prefix++
            var suffix = 0
            while (
                suffix < oldText.length - prefix &&
                suffix < newText.length - prefix &&
                oldText[oldText.lastIndex - suffix] == newText[newText.lastIndex - suffix]
            ) suffix++
            val oldEnd = oldText.length - suffix
            val inserted = newText.substring(prefix, newText.length - suffix)
            val before = if (prefix > 0) sliceRuns(runs, 0, prefix) else emptyList()
            val after = if (oldEnd < oldText.length) sliceRuns(runs, oldEnd, oldText.length) else emptyList()
            val styleRef = before.lastOrNull() ?: sliceRuns(runs, prefix, (prefix + 1).coerceAtMost(oldText.length)).firstOrNull() ?: runs.first()
            val middle = if (inserted.isNotEmpty()) listOf((typing ?: if (after.isEmpty() && styleRef.link != null) styleRef.copy(link = null, colorArgb = null, underline = false) else styleRef).copy(text = inserted)) else emptyList()
            return coalesceRuns(before + middle + after).ifEmpty { listOf(styleRef.copy(text = "")) }
        }

        private fun sliceRuns(runs: List<TextRun>, start: Int, end: Int): List<TextRun> {
            if (start >= end) return emptyList()
            val out = ArrayList<TextRun>()
            var pos = 0
            for (run in runs) {
                val rEnd = pos + run.text.length
                val lo = maxOf(pos, start)
                val hi = minOf(rEnd, end)
                if (lo < hi) out += run.copy(text = run.text.substring(lo - pos, hi - pos))
                pos = rEnd
            }
            return out
        }

        private fun applyStyleToRange(runs: List<TextRun>, start: Int, end: Int, transform: (TextRun) -> TextRun): List<TextRun> {
            val total = runs.sumOf { it.text.length }
            val before = sliceRuns(runs, 0, start)
            val mid = sliceRuns(runs, start, end).map(transform)
            val after = sliceRuns(runs, end, total)
            return coalesceRuns(before + mid + after)
        }

        private fun coalesceRuns(runs: List<TextRun>): List<TextRun> {
            val out = ArrayList<TextRun>()
            for (run in runs) {
                if (run.text.isEmpty()) continue
                val prev = out.lastOrNull()
                if (prev != null && prev.copy(text = "") == run.copy(text = "")) {
                    out[out.lastIndex] = prev.copy(text = prev.text + run.text)
                } else {
                    out += run
                }
            }
            return out
        }
    }
}
