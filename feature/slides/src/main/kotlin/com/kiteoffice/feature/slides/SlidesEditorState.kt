package com.kiteoffice.feature.slides

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.DocumentRepository
import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.core.document.EngineCapability
import com.kiteoffice.core.document.Limits
import com.kiteoffice.core.document.MimeTypes
import com.kiteoffice.core.storage.FileFingerprint
import com.kiteoffice.core.storage.ImportedPicture
import com.kiteoffice.core.storage.PictureImport
import com.kiteoffice.core.storage.StorageConflict
import com.kiteoffice.core.storage.WorkspaceStore
import com.kiteoffice.core.design.ChartPainter
import com.kiteoffice.engine.office.ChartKind
import com.kiteoffice.engine.office.ChartSeries
import com.kiteoffice.engine.office.Deck
import com.kiteoffice.engine.office.PresentationEngine
import com.kiteoffice.engine.office.Slide
import com.kiteoffice.engine.office.SlideBlock
import com.kiteoffice.engine.office.SlideChart
import com.kiteoffice.engine.office.SlideCrop
import com.kiteoffice.engine.office.SlideTable
import com.kiteoffice.engine.office.SlideTableCell
import com.kiteoffice.engine.office.SlideThemes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

internal enum class SlidesSaveStatus(val label: String) {
    LOADING("Loading"),
    SAVED("Saved"),
    UNSAVED("Unsaved"),
    SAVING("Saving…"),
    DRAFT_SAVED("Draft saved"),
    CONFLICT("Conflict"),
    ERROR("Save failed"),
}

private data class SlidesSnapshot(
    val deck: Deck,
    val selectedSlideIndex: Int,
    val selectedBlockId: String?,
)

internal class SlidesEditorState(
    private val context: Context,
    val documentId: String,
    val displayName: String,
    val extension: String,
    val file: File,
    private val store: WorkspaceStore,
    private val repository: DocumentRepository,
    private val scope: CoroutineScope,
) {
    private val engine = PresentationEngine()
    val exportCapabilities: List<EngineCapability> = engine.capabilities().filter { it.canWrite }

    private val metaFile: File
        get() = File(context.filesDir, "editor_meta").apply { mkdirs() }
            .let { dir -> File(dir, "slides_${TextFormats.safeFileName(file.name)}.json") }

    var deck by mutableStateOf(Deck(title = displayName, slides = listOf(buildSlideForLayout(SlideLayoutPreset.TITLE, SlideThemes.themes.first(), displayName)), themeName = SlideThemes.themes.first().name))
        private set

    var selectedSlideIndex by mutableIntStateOf(0)
        private set
    var selectedBlockId by mutableStateOf<String?>(null)
    var presentationTransition by mutableStateOf(PresentationSlideTransition.FADE)

    // Read-mode viewer & reading preferences
    var isReadMode by mutableStateOf(true)
    var autoPlaySeconds by mutableStateOf<Int?>(null)
    var showNotesInPresenter by mutableStateOf(false)
    var readingBrightness by mutableStateOf<Float?>(null)
    var keepScreenOn by mutableStateOf(false)

    var isLoading by mutableStateOf(true)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set
    var saveStatus by mutableStateOf(SlidesSaveStatus.LOADING)
        private set
    var message by mutableStateOf<String?>(null)
    var lastSavedAt by mutableStateOf<Long?>(null)
        private set

    var hasRecoveryDraft by mutableStateOf(false)
        private set
    var recoveryDraftTime by mutableStateOf<Long?>(null)
        private set
    private var pendingDraftBytes: ByteArray? = null

    var activeConflict by mutableStateOf<StorageConflict?>(null)
        private set
    private var lastKnownFingerprint: FileFingerprint? = null

    private val undoStack = ArrayDeque<SlidesSnapshot>()
    private val redoStack = ArrayDeque<SlidesSnapshot>()
    private var draftJob: Job? = null
    private var autosaveJob: Job? = null
    private val saveMutex = Mutex()
    private var lastTypingUndoMs = 0L
    private var dragUndoPushed = false

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    private val normalizedExt: String
        get() = extension.lowercase().ifBlank { TextFormats.extension(file.name) }.ifBlank { "pptx" }

    val currentSlide: Slide
        get() = deck.slides.getOrElse(selectedSlideIndex.coerceIn(0, (deck.slides.lastIndex).coerceAtLeast(0))) {
            Slide(backgroundArgb = activeTheme.backgroundArgb)
        }

    val activeTheme: SlideThemes.Theme
        get() = SlideThemes.themes.firstOrNull { it.name.equals(deck.themeName, ignoreCase = true) }
            ?: SlideThemes.themes.first()

    val selectedBlock: SlideBlock?
        get() = selectedBlockId?.let { id -> currentSlide.blocks.firstOrNull { it.id == id } }

    val selectedBlockIndex: Int
        get() = selectedBlockId?.let { id -> currentSlide.blocks.indexOfFirst { it.id == id } } ?: -1

    val currentSlideBackgroundArgb: Int
        get() = currentSlide.backgroundArgb ?: activeTheme.backgroundArgb

    val hasDirtyChanges: Boolean
        get() = saveStatus == SlidesSaveStatus.UNSAVED || saveStatus == SlidesSaveStatus.DRAFT_SAVED

    fun load() {
        scope.launch {
            isLoading = true
            loadError = null
            activeConflict = null
            try {
                val loadedTransition = withContext(Dispatchers.IO) { readMeta() }
                val bytes = withContext(Dispatchers.IO) {
                    when {
                        file.isFile -> file.readBytes()
                        store.exists(file.name) -> store.read(file.name)
                        else -> null
                    }
                }
                val opened = withContext(Dispatchers.Default) {
                    if (bytes == null || bytes.isEmpty()) {
                        engine.create(DocumentKind.SLIDES, displayName)
                    } else {
                        engine.open(normalizedExt, bytes).copy(title = displayName)
                    }
                }
                val normalized = if (opened.slides.isEmpty()) {
                    opened.copy(slides = listOf(buildSlideForLayout(SlideLayoutPreset.TITLE, SlideThemes.themes.first(), displayName)))
                } else {
                    opened
                }
                val fp = withContext(Dispatchers.IO) {
                    when {
                        file.isFile -> store.fingerprintOf(file)
                        store.exists(file.name) -> store.fingerprint(file.name)
                        else -> null
                    }
                }
                deck = normalized
                presentationTransition = loadedTransition
                selectedSlideIndex = 0
                selectedBlockId = null
                lastKnownFingerprint = fp
                lastSavedAt = file.takeIf { it.isFile }?.lastModified()
                saveStatus = SlidesSaveStatus.SAVED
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
                loadError = e.message ?: "Could not open this presentation."
                saveStatus = SlidesSaveStatus.ERROR
            } finally {
                isLoading = false
            }
        }
    }

    fun reloadFromDisk() {
        activeConflict = null
        load()
        message = "Reloaded latest version from disk"
    }

    fun restoreRecoveryDraft() {
        val bytes = pendingDraftBytes ?: return
        scope.launch {
            try {
                val recovered = withContext(Dispatchers.Default) {
                    engine.open(writableExtension(), bytes).copy(title = displayName)
                }
                pushUndoSnapshot()
                deck = if (recovered.slides.isEmpty()) {
                    recovered.copy(slides = listOf(buildSlideForLayout(SlideLayoutPreset.BLANK, activeTheme)))
                } else {
                    recovered
                }
                selectedSlideIndex = selectedSlideIndex.coerceIn(0, deck.slides.lastIndex)
                selectedBlockId = null
                hasRecoveryDraft = false
                pendingDraftBytes = null
                saveStatus = SlidesSaveStatus.UNSAVED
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
        scope.launch { store.discardDraft(file.name) }
    }

    fun saveNow(silent: Boolean = false, forceOverwrite: Boolean = false, onFinished: (() -> Unit)? = null) {
        if (isLoading || loadError != null) {
            onFinished?.invoke()
            return
        }
        draftJob?.cancel()
        autosaveJob?.cancel()
        scope.launch {
            saveMutex.withLock {
                withContext(NonCancellable) {
                    performSaveLocked(silent = silent, forceOverwrite = forceOverwrite)
                }
            }
            onFinished?.invoke()
        }
    }

    fun setTransition(transition: PresentationSlideTransition) {
        presentationTransition = transition
        scope.launch(Dispatchers.IO) {
            runCatching { writeMeta(transition) }
        }
    }

    private suspend fun performSaveLocked(silent: Boolean, forceOverwrite: Boolean) {
        saveStatus = SlidesSaveStatus.SAVING
        try {
            val ext = writableExtension()
            val snapshotDeck = deck
            val snapshotTransition = presentationTransition
            val bytes = withContext(Dispatchers.Default) { engine.save(ext, snapshotDeck) }

            val isWorkspaceFile = withContext(Dispatchers.IO) {
                runCatching { file.canonicalPath == store.fileFor(file.name).canonicalPath }.getOrDefault(false)
            }

            if (isWorkspaceFile) {
                val expected = lastKnownFingerprint
                if (!forceOverwrite && expected != null) {
                    val conflict = withContext(Dispatchers.IO) { store.detectConflict(file.name, expected) }
                    if (conflict != null) {
                        activeConflict = conflict
                        saveStatus = SlidesSaveStatus.CONFLICT
                        message = "File changed on disk — review conflict before saving"
                        return
                    }
                    try {
                        store.writeAtomicIfUnchanged(file.name, bytes, expected)
                    } catch (e: DocumentException) {
                        val recheck = withContext(Dispatchers.IO) { store.detectConflict(file.name, expected) }
                        if (recheck != null) {
                            activeConflict = recheck
                            saveStatus = SlidesSaveStatus.CONFLICT
                            message = "File changed on disk — review conflict before saving"
                            return
                        }
                        throw e
                    }
                } else {
                    store.writeAtomic(file.name, bytes)
                }
            } else {
                withContext(Dispatchers.IO) { writeSmallAtomic(file, bytes) }
            }

            withContext(Dispatchers.IO) { writeMeta(snapshotTransition) }
            store.discardDraft(file.name)
            hasRecoveryDraft = false
            pendingDraftBytes = null
            activeConflict = null

            val refreshedFp = withContext(Dispatchers.IO) {
                if (isWorkspaceFile) store.fingerprint(file.name) else store.fingerprintOf(file)
            }
            lastKnownFingerprint = refreshedFp
            documentId.toLongOrNull()?.let { id ->
                runCatching {
                    repository.find(id)?.let { entity -> repository.markSaved(entity, bytes.size.toLong()) }
                }
            }
            lastSavedAt = System.currentTimeMillis()
            saveStatus = SlidesSaveStatus.SAVED
            if (!silent) message = "Saved ${TextFormats.bytes(bytes.size.toLong())}"
        } catch (e: Exception) {
            saveStatus = SlidesSaveStatus.ERROR
            message = e.message ?: "Could not save presentation"
        }
    }

    fun exportAndShare(targetExt: String, onShare: (File, String) -> Unit) {
        scope.launch {
            try {
                val ext = targetExt.lowercase()
                val snapshotDeck = deck
                val bytes = withContext(Dispatchers.Default) { engine.save(ext, snapshotDeck) }
                val outFile = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val safe = TextFormats.safeFileName(displayName, "Presentation")
                    val target = File(dir, "$safe.$ext")
                    writeSmallAtomic(target, bytes)
                    target
                }
                documentId.toLongOrNull()?.let { id ->
                    runCatching {
                        repository.find(id)?.let { entity -> repository.recordExport(entity, ext.uppercase()) }
                    }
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
                val ext = targetExt.lowercase()
                val snapshotDeck = deck
                val bytes = withContext(Dispatchers.Default) { engine.save(ext, snapshotDeck) }
                val ok = store.exportToUri(uri, bytes)
                if (ok) {
                    documentId.toLongOrNull()?.let { id ->
                        runCatching {
                            repository.find(id)?.let { entity -> repository.recordExport(entity, ext.uppercase()) }
                        }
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

    fun suggestedExportName(ext: String): String =
        "${TextFormats.safeFileName(displayName, "Presentation")}.${ext.lowercase()}"

    fun exportImagesAndShare(onShare: (File, String) -> Unit) {
        scope.launch {
            try {
                val snapshotDeck = deck
                val defaultBg = activeTheme.backgroundArgb
                val (outFile, mime) = withContext(Dispatchers.IO) {
                    SlideExportUtils.exportSlidesToImages(context, displayName, snapshotDeck, defaultBg)
                }
                documentId.toLongOrNull()?.let { id ->
                    runCatching {
                        repository.find(id)?.let { entity ->
                            repository.recordExport(entity, if (mime == "image/png") "PNG" else "PNG ZIP")
                        }
                    }
                }
                onShare(outFile, mime)
            } catch (e: Exception) {
                message = "Image export failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun exportPdf(onReady: (File) -> Unit) {
        val snapshotDeck = deck
        val background = activeTheme.backgroundArgb
        scope.launch {
            try {
                onReady(withContext(Dispatchers.IO) { SlideExportUtils.exportPdf(context, displayName, snapshotDeck, background) })
            } catch (e: Exception) {
                message = "The PDF could not be made: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun printDeck() {
        val started = runCatching {
            SlideExportUtils.printDeck(context, displayName, deck, activeTheme.backgroundArgb)
        }.getOrDefault(false)
        if (!started) {
            message = "Printing is not available on this device"
        }
    }

    fun cycleAutoPlay() {
        autoPlaySeconds = when (autoPlaySeconds) {
            null -> 3
            3 -> 5
            else -> null
        }
    }

    val fileSizeBytes: Long
        get() = file.takeIf { it.isFile }?.length() ?: 0L

    val fileModifiedAt: Long?
        get() = file.takeIf { it.isFile }?.lastModified()

    // ---- Undo / Redo ---------------------------------------------------------------------
    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(currentSnapshot())
        deck = prev.deck
        selectedSlideIndex = prev.selectedSlideIndex.coerceIn(0, deck.slides.lastIndex)
        selectedBlockId = prev.selectedBlockId?.takeIf { id -> currentSlide.blocks.any { it.id == id } }
        syncHistoryFlags()
        markDirty()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(currentSnapshot())
        deck = next.deck
        selectedSlideIndex = next.selectedSlideIndex.coerceIn(0, deck.slides.lastIndex)
        selectedBlockId = next.selectedBlockId?.takeIf { id -> currentSlide.blocks.any { it.id == id } }
        syncHistoryFlags()
        markDirty()
    }

    // ---- Slide operations ----------------------------------------------------------------
    fun selectSlide(index: Int) {
        val clamped = index.coerceIn(0, deck.slides.lastIndex)
        if (clamped != selectedSlideIndex) {
            selectedSlideIndex = clamped
            selectedBlockId = null
        }
    }

    fun addSlide(layout: SlideLayoutPreset = SlideLayoutPreset.TITLE_CONTENT) {
        if (deck.slides.size >= Limits.MAX_SLIDES) {
            message = "Slide limit reached (${Limits.MAX_SLIDES})"
            return
        }
        pushUndoSnapshot()
        val newSlide = buildSlideForLayout(layout, activeTheme)
        val slides = deck.slides.toMutableList()
        val insertAt = (selectedSlideIndex + 1).coerceIn(0, slides.size)
        slides.add(insertAt, newSlide)
        deck = deck.copy(slides = slides)
        selectedSlideIndex = insertAt
        selectedBlockId = null
        markDirty()
    }

    fun duplicateSlide(index: Int = selectedSlideIndex) {
        if (deck.slides.size >= Limits.MAX_SLIDES) {
            message = "Slide limit reached (${Limits.MAX_SLIDES})"
            return
        }
        val src = deck.slides.getOrNull(index) ?: return
        pushUndoSnapshot()
        val copiedBlocks = src.blocks.map { block ->
            block.copy(id = UUID.randomUUID().toString())
        }
        val copy = src.copy(id = UUID.randomUUID().toString(), blocks = copiedBlocks)
        val slides = deck.slides.toMutableList()
        val insertAt = (index + 1).coerceIn(0, slides.size)
        slides.add(insertAt, copy)
        deck = deck.copy(slides = slides)
        selectedSlideIndex = insertAt
        selectedBlockId = null
        markDirty()
    }

    fun deleteSlide(index: Int = selectedSlideIndex) {
        if (deck.slides.size <= 1) {
            message = "A presentation needs at least one slide"
            return
        }
        if (index !in deck.slides.indices) return
        pushUndoSnapshot()
        val slides = deck.slides.toMutableList()
        slides.removeAt(index)
        deck = deck.copy(slides = slides)
        selectedSlideIndex = index.coerceIn(0, slides.lastIndex)
        selectedBlockId = null
        markDirty()
    }

    fun moveSlide(index: Int, delta: Int) {
        val target = index + delta
        if (index !in deck.slides.indices || target !in deck.slides.indices) return
        pushUndoSnapshot()
        val slides = deck.slides.toMutableList()
        val item = slides.removeAt(index)
        slides.add(target, item)
        deck = deck.copy(slides = slides)
        selectedSlideIndex = target
        markDirty()
    }

    /** Rearranges the slide. What is already written stays: titles go to the title, text to the text boxes. */
    fun applyLayoutToCurrentSlide(layout: SlideLayoutPreset) {
        pushUndoSnapshot()
        val old = currentSlide
        val template = buildSlideForLayout(layout, activeTheme)
        val titles = ArrayDeque(old.blocks.filter { it.placeholderType in TITLE_TYPES && it.text.isNotBlank() })
        val texts = ArrayDeque(old.blocks.filter { it.placeholderType != null && it.placeholderType !in TITLE_TYPES && it.text.isNotBlank() })
        val filled = template.blocks.map { block ->
            val from = when (block.placeholderType) { null -> null; in TITLE_TYPES -> titles.removeFirstOrNull(); else -> texts.removeFirstOrNull() }
            if (from == null) block else block.copy(text = from.text)
        }
        val kept = old.blocks.filter { it.placeholderType == null && (it.text.isNotBlank() || it.isPicture || it.table != null || it.chart != null) } + titles + texts
        replaceCurrentSlide(old.copy(blocks = filled + kept, layoutName = template.layoutName))
        selectedBlockId = null
        markDirty()
    }

    // ---- Theme & background --------------------------------------------------------------
    fun applyTheme(theme: SlideThemes.Theme, applyToAllSlides: Boolean) {
        pushUndoSnapshot()
        val slides = deck.slides.mapIndexed { idx, slide ->
            if (!applyToAllSlides && idx != selectedSlideIndex) {
                slide
            } else {
                val oldBg = slide.backgroundArgb ?: activeTheme.backgroundArgb
                val updatedBlocks = slide.blocks.map { block ->
                    val isTitle = block.placeholderType in setOf("title", "ctrTitle") || block.fontSizeSp >= 30f
                    val shouldRecolorText = block.fillArgb == null && (block.colorArgb == null || block.colorArgb == activeTheme.titleColorArgb || block.colorArgb == activeTheme.bodyColorArgb || isDarkColor(oldBg) != isDarkColor(theme.backgroundArgb))
                    if (shouldRecolorText) {
                        block.copy(colorArgb = if (isTitle) theme.titleColorArgb else theme.bodyColorArgb)
                    } else {
                        block
                    }
                }
                slide.copy(backgroundArgb = theme.backgroundArgb, backgroundEndArgb = null, backgroundMedia = null, blocks = updatedBlocks)
            }
        }
        deck = deck.copy(themeName = theme.name, slides = slides)
        markDirty()
    }

    fun setSlideBackground(argb: Int?, applyToAllSlides: Boolean) {
        pushUndoSnapshot()
        val slides = deck.slides.mapIndexed { idx, slide ->
            if (!applyToAllSlides && idx != selectedSlideIndex) slide
            else slide.copy(backgroundArgb = argb, backgroundEndArgb = null, backgroundMedia = null)
        }
        deck = deck.copy(slides = slides)
        markDirty()
    }

    fun updateNotes(text: String) {
        if (currentSlide.notes == text) return
        val now = System.currentTimeMillis()
        if (now - lastTypingUndoMs > 900L) {
            pushUndoSnapshot()
            lastTypingUndoMs = now
        }
        replaceCurrentSlide(currentSlide.copy(notes = text))
        markDirty()
    }

    // ---- Block operations ----------------------------------------------------------------
    private fun insert(block: SlideBlock) {
        pushUndoSnapshot()
        replaceCurrentSlide(currentSlide.copy(blocks = currentSlide.blocks + block))
        selectedBlockId = block.id
        markDirty()
    }

    /** Each new thing lands a little lower than the last, so nothing is hidden exactly behind another. */
    private val stagger: Float get() = (currentSlide.blocks.size % 5) * 0.03f

    fun addTextBox() = insert(
        SlideBlock(text = "", x = 0.14f + stagger, y = 0.34f + stagger, width = 0.5f, height = 0.14f, fontSizeSp = 24f, colorArgb = contrastingTextArgb(currentSlideBackgroundArgb), placeholderType = "body"),
    )

    fun addPictures(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val pictures = withContext(Dispatchers.IO) { uris.mapNotNull { runCatching { PictureImport.read(context, it) }.getOrNull() } }
            if (pictures.isEmpty()) { message = "That picture could not be opened"; return@launch }
            pushUndoSnapshot()
            pictures.forEachIndexed { i, picture ->
                val key = store(picture)
                val (w, h) = fit(picture.width, picture.height, .62f, .68f)
                val block = SlideBlock(mediaPath = key, x = (1 - w) / 2 + i * .03f, y = (1 - h) / 2 + i * .03f, width = w, height = h)
                replaceCurrentSlide(currentSlide.copy(blocks = currentSlide.blocks + block))
                selectedBlockId = block.id
            }
            markDirty()
        }
    }

    fun replacePicture(blockId: String, uri: Uri) {
        scope.launch {
            val picture = withContext(Dispatchers.IO) { runCatching { PictureImport.read(context, uri) }.getOrNull() }
            if (picture == null) { message = "That picture could not be opened"; return@launch }
            pushUndoSnapshot()
            val key = store(picture)
            mutateBlock(blockId) { b ->
                val (w, h) = fit(picture.width, picture.height, b.width, b.height)
                b.copy(mediaPath = key, crop = null, unsupported = null, x = b.x + (b.width - w) / 2, y = b.y + (b.height - h) / 2, width = w, height = h)
            }
        }
    }

    private fun store(picture: ImportedPicture): String {
        val key = "kite/${UUID.randomUUID()}.${picture.extension}"
        deck = deck.copy(media = deck.media + (key to picture.bytes))
        return key
    }

    /** The largest size with the picture's own proportions inside a box given in fractions of the slide. */
    private fun fit(width: Int, height: Int, maxW: Float, maxH: Float): Pair<Float, Float> {
        val shape = width.toFloat() / height / deck.aspectRatio
        return if (maxW / maxH > shape) maxH * shape to maxH else maxW to maxW / shape
    }

    fun setCrop(blockId: String, crop: SlideCrop) {
        val block = selectedBlock?.takeIf { it.id == blockId } ?: return
        val old = block.crop ?: SlideCrop()
        recordBoundsUndoOnce()
        // The visible part keeps its scale: cutting an edge makes the frame smaller instead of stretching what is left.
        val fullW = block.width / (1 - old.left - old.right); val fullH = block.height / (1 - old.top - old.bottom)
        mutateBlock(blockId) {
            it.copy(
                crop = crop.takeIf { c -> c != SlideCrop() },
                x = it.x + (crop.left - old.left) * fullW, y = it.y + (crop.top - old.top) * fullH,
                width = fullW * (1 - crop.left - crop.right), height = fullH * (1 - crop.top - crop.bottom),
            )
        }
    }

    fun addTable(rows: Int, columns: Int) {
        val ink = contrastingTextArgb(currentSlideBackgroundArgb)
        val accent = activeTheme.accentArgb
        val cells = List(rows) { r -> List(columns) { SlideTableCell(fontSizeSp = 18f, bold = r == 0, fillArgb = if (r == 0) accent else null, colorArgb = if (r == 0) contrastingTextArgb(accent) else ink) } }
        insert(SlideBlock(table = SlideTable(cells), x = 0.1f, y = 0.28f, width = 0.8f, height = (rows * 0.09f).coerceAtMost(0.64f)))
    }

    fun updateTable(blockId: String, table: SlideTable) {
        pushUndoSnapshot()
        mutateBlock(blockId) { b -> b.copy(table = table, height = b.height * table.rows.size / (b.table?.rows?.size ?: table.rows.size)) }
    }

    fun addChart(kind: ChartKind) {
        val accent = activeTheme.accentArgb
        val palette = listOf(accent) + ChartPainter.PALETTE.filter { it != accent }
        val round = kind == ChartKind.PIE || kind == ChartKind.DOUGHNUT
        val series = if (round) listOf(ChartSeries("Share", listOf(45f, 30f, 25f))) else listOf(ChartSeries("Series 1", listOf(4f, 6f, 5f, 8f), palette[0]), ChartSeries("Series 2", listOf(3f, 4f, 6f, 5f), palette[1]))
        val names = if (round) listOf("First", "Second", "Third") else listOf("Q1", "Q2", "Q3", "Q4")
        insert(SlideBlock(chart = SlideChart(kind, names, series, palette = palette), x = 0.18f, y = 0.24f, width = 0.64f, height = 0.62f, colorArgb = contrastingTextArgb(currentSlideBackgroundArgb)))
    }

    fun updateChart(blockId: String, chart: SlideChart) {
        pushUndoSnapshot()
        val palette = chart.palette.ifEmpty { ChartPainter.PALETTE }
        mutateBlock(blockId) { it.copy(chart = chart.copy(series = chart.series.mapIndexed { i, s -> if (s.colorArgb == null) s.copy(colorArgb = palette[i % palette.size]) else s })) }
    }

    fun addShape(shapeType: String) {
        val spec = SlideShapes.specFor(shapeType)
        val fill = activeTheme.accentArgb
        val line = shapeType == "line"
        insert(
            SlideBlock(
                text = "",
                x = (0.34f + stagger).coerceAtMost(1f - spec.defaultWidth),
                y = (0.32f + stagger).coerceAtMost(1f - spec.defaultHeight),
                width = spec.defaultWidth,
                height = spec.defaultHeight,
                fontSizeSp = 24f,
                colorArgb = contrastingTextArgb(fill),
                shapeType = spec.id,
                fillArgb = if (line) null else fill,
                strokeArgb = if (line) fill else null,
                strokeWidthPt = 3f,
            ),
        )
    }

    fun duplicateBlock(blockId: String) {
        val idx = currentSlide.blocks.indexOfFirst { it.id == blockId }
        if (idx < 0) return
        pushUndoSnapshot()
        val src = currentSlide.blocks[idx]
        val newId = UUID.randomUUID().toString()
        val copy = src.copy(
            id = newId,
            x = src.x + 0.03f,
            y = src.y + 0.03f,
        )
        val blocks = currentSlide.blocks.toMutableList()
        blocks.add(idx + 1, copy)
        replaceCurrentSlide(currentSlide.copy(blocks = blocks))
        selectedBlockId = newId
        markDirty()
    }

    fun deleteBlock(blockId: String) {
        val idx = currentSlide.blocks.indexOfFirst { it.id == blockId }
        if (idx < 0) return
        pushUndoSnapshot()
        val blocks = currentSlide.blocks.toMutableList()
        blocks.removeAt(idx)
        replaceCurrentSlide(currentSlide.copy(blocks = blocks))
        selectedBlockId = null
        markDirty()
    }

    fun moveBlockZOrder(blockId: String, delta: Int) {
        val idx = currentSlide.blocks.indexOfFirst { it.id == blockId }
        val target = idx + delta
        if (idx < 0 || target !in currentSlide.blocks.indices) return
        pushUndoSnapshot()
        val blocks = currentSlide.blocks.toMutableList()
        val item = blocks.removeAt(idx)
        blocks.add(target, item)
        replaceCurrentSlide(currentSlide.copy(blocks = blocks))
        markDirty()
    }

    fun bringToFront(blockId: String) {
        val idx = currentSlide.blocks.indexOfFirst { it.id == blockId }
        if (idx < 0 || idx == currentSlide.blocks.lastIndex) return
        pushUndoSnapshot()
        val blocks = currentSlide.blocks.toMutableList()
        val item = blocks.removeAt(idx)
        blocks.add(item)
        replaceCurrentSlide(currentSlide.copy(blocks = blocks))
        markDirty()
    }

    fun sendToBack(blockId: String) {
        val idx = currentSlide.blocks.indexOfFirst { it.id == blockId }
        if (idx <= 0) return
        pushUndoSnapshot()
        val blocks = currentSlide.blocks.toMutableList()
        val item = blocks.removeAt(idx)
        blocks.add(0, item)
        replaceCurrentSlide(currentSlide.copy(blocks = blocks))
        markDirty()
    }

    fun updateBlockText(blockId: String, text: String) {
        val block = currentSlide.blocks.firstOrNull { it.id == blockId } ?: return
        if (block.text == text) return
        val now = System.currentTimeMillis()
        if (now - lastTypingUndoMs > 900L) {
            pushUndoSnapshot()
            lastTypingUndoMs = now
        }
        mutateBlock(blockId) { it.copy(text = text) }
    }

    /** Changes one thing about a block. Quick repeats, such as dragging a slider, count as one undo step. */
    fun change(blockId: String, transform: (SlideBlock) -> SlideBlock) {
        recordBoundsUndoOnce()
        mutateBlock(blockId, transform)
    }

    fun updateBlockFontSize(blockId: String, sizeSp: Float) = change(blockId) { it.copy(fontSizeSp = sizeSp.coerceIn(6f, 200f)) }
    fun toggleBlockBold(blockId: String) = change(blockId) { it.copy(bold = !it.bold) }
    fun toggleBlockItalic(blockId: String) = change(blockId) { it.copy(italic = !it.italic) }
    fun toggleBlockUnderline(blockId: String) = change(blockId) { it.copy(underline = !it.underline) }

    /** Turns the lines of a block into a bulleted or numbered list, or back into plain lines. */
    fun toggleList(blockId: String, numbered: Boolean) = change(blockId) { b -> b.copy(text = toggledList(b.text, numbered)) }

    fun setBlockTextColor(blockId: String, colorArgb: Int?) = change(blockId) { it.copy(colorArgb = colorArgb) }
    fun setBlockFillColor(blockId: String, fillArgb: Int?) = change(blockId) { it.copy(fillArgb = fillArgb) }
    fun setBlockShapeType(blockId: String, shapeType: String) = change(blockId) { it.copy(shapeType = shapeType, adjust = null) }
    fun setBlockStroke(blockId: String, colorArgb: Int?, widthPt: Float) = change(blockId) { it.copy(strokeArgb = colorArgb, strokeWidthPt = widthPt) }

    fun beginDragGesture() { dragUndoPushed = false }
    fun endDragGesture() = beginDragGesture()

    /** Moves, resizes or turns a block. One gesture is one undo step. */
    fun placeBlock(blockId: String, x: Float, y: Float, width: Float, height: Float, angle: Float, snap: Boolean) {
        if (!dragUndoPushed) { pushUndoSnapshot(); dragUndoPushed = true }
        // Some of it always stays on the slide, so it can be caught again.
        var cx = (x + width / 2).coerceIn(.02f, .98f); var cy = (y + height / 2).coerceIn(.02f, .98f)
        if (snap && kotlin.math.abs(cx - .5f) < .012f) cx = .5f
        if (snap && kotlin.math.abs(cy - .5f) < .012f) cy = .5f
        mutateBlock(blockId) { it.copy(x = cx - width / 2, y = cy - height / 2, width = width, height = height, rotation = if (it.table == null && it.chart == null) angle else it.rotation) }
    }

    fun recordBoundsUndoOnce() {
        val now = System.currentTimeMillis()
        if (now - lastTypingUndoMs > 450L) {
            pushUndoSnapshot()
            lastTypingUndoMs = now
        }
    }

    fun clearMessage() {
        message = null
    }

    // ---- Helpers -------------------------------------------------------------------------
    private fun mutateBlock(blockId: String, transform: (SlideBlock) -> SlideBlock) {
        val idx = currentSlide.blocks.indexOfFirst { it.id == blockId }
        if (idx < 0) return
        val blocks = currentSlide.blocks.toMutableList()
        blocks[idx] = transform(blocks[idx])
        replaceCurrentSlide(currentSlide.copy(blocks = blocks))
        markDirty()
    }

    private fun replaceCurrentSlide(slide: Slide) {
        val idx = selectedSlideIndex.coerceIn(0, deck.slides.lastIndex)
        val slides = deck.slides.toMutableList()
        slides[idx] = slide
        deck = deck.copy(slides = slides)
    }

    private fun currentSnapshot() = SlidesSnapshot(
        deck = deck,
        selectedSlideIndex = selectedSlideIndex,
        selectedBlockId = selectedBlockId,
    )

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
        if (saveStatus != SlidesSaveStatus.CONFLICT) {
            saveStatus = SlidesSaveStatus.UNSAVED
        }
        scheduleAutosave()
    }

    private fun scheduleAutosave() {
        draftJob?.cancel()
        draftJob = scope.launch {
            delay(1800L)
            try {
                val snapshotDeck = deck
                val bytes = withContext(Dispatchers.Default) { engine.save(writableExtension(), snapshotDeck) }
                store.saveDraft(file.name, bytes)
                if (saveStatus == SlidesSaveStatus.UNSAVED) {
                    saveStatus = SlidesSaveStatus.DRAFT_SAVED
                }
            } catch (_: Exception) {
                // Keep unsaved status; explicit save surfaces errors.
            }
        }
        autosaveJob?.cancel()
        autosaveJob = scope.launch {
            delay(8000L)
            if (activeConflict == null) {
                saveNow(silent = true)
            }
        }
    }

    private fun writableExtension(): String = when (normalizedExt) {
        "pptx", "odp" -> normalizedExt
        else -> "pptx"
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

    private fun readMeta(): PresentationSlideTransition {
        val name = runCatching { JSONObject(metaFile.readText()).optString("transition") }.getOrNull()
        return PresentationSlideTransition.entries.firstOrNull { it.name == name } ?: PresentationSlideTransition.FADE
    }

    private fun writeMeta(transition: PresentationSlideTransition) {
        writeSmallAtomic(metaFile, JSONObject().put("transition", transition.name).toString().toByteArray(Charsets.UTF_8))
    }

    companion object {
        const val MAX_UNDO = 60
        private val TITLE_TYPES = setOf("title", "ctrTitle")
        private val MARK = Regex("^( *)(?:\u2022|\\d{1,2}\\.) ")

        fun isList(text: String, numbered: Boolean) = text.lineSequence().filter { it.isNotBlank() }.let { lines -> lines.any() && lines.all { l -> MARK.find(l)?.value?.trim()?.let { (it[0].isDigit()) == numbered } == true } }

        fun toggledList(text: String, numbered: Boolean): String {
            val off = isList(text, numbered)
            var n = 0
            return text.split('\n').joinToString("\n") { line ->
                val mark = MARK.find(line)
                val body = if (mark != null) line.substring(mark.range.last + 1) else line
                val pad = mark?.groupValues?.get(1).orEmpty()
                if (off || (body.isBlank() && text.contains('\n'))) body else if (numbered) "$pad${++n}. $body" else "$pad\u2022 $body"
            }
        }
    }
}
