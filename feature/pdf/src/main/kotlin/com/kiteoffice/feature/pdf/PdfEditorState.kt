package com.kiteoffice.feature.pdf

import com.kiteoffice.engine.pdf.PdfLinks
import com.kiteoffice.engine.pdf.PdfLink
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.DocumentEntity
import com.kiteoffice.core.data.DocumentRepository
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.core.document.Limits
import com.kiteoffice.core.storage.WorkspaceStore
import com.kiteoffice.engine.pdf.PageRangeParser
import com.kiteoffice.engine.pdf.PdfAnnotationDraft
import com.kiteoffice.engine.pdf.PdfEngine
import com.kiteoffice.engine.pdf.PdfException
import com.kiteoffice.engine.pdf.PdfFormField
import com.kiteoffice.engine.pdf.PdfMetadata
import com.kiteoffice.engine.pdf.PdfNormalizedRect
import com.kiteoffice.engine.pdf.PdfPageInfo
import com.kiteoffice.engine.pdf.PdfPageRenderer
import com.kiteoffice.engine.pdf.PdfPoint
import com.kiteoffice.engine.pdf.PdfSearchHit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class PdfToolMode(val label: String) {
    VIEW("View"),
    HIGHLIGHT("Highlight"),
    DRAW("Draw"),
    TEXT_NOTE("Note"),
    SIGNATURE("Sign"),
}

enum class PdfSaveState {
    CLEAN,
    DIRTY,
    SAVING,
    ERROR,
}

enum class PdfSideTab(val label: String) {
    PAGES("Pages"),
    SEARCH("Search"),
    FORM("Form"),
    NOTES("Markup"),
}

enum class PdfDockTab(val label: String) {
    ANNOTATE("Annotate"),
    PAGES("Pages"),
    FORMS("Forms"),
    EXPORT("Export"),
}

enum class PdfDrawerTab(val label: String) {
    FILE("File"),
    VIEW("View"),
}

data class PendingNoteAnchor(
    val pageIndex: Int,
    val anchor: PdfPoint,
)

class PdfEditorController(
    private val context: Context,
    val documentId: String,
    val displayName: String,
    val file: File,
    private val store: WorkspaceStore,
    private val repository: DocumentRepository,
    private val scope: CoroutineScope,
) {
    val renderer = PdfPageRenderer()

    var isLoading by mutableStateOf(true)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set
    var metadata by mutableStateOf<PdfMetadata?>(null)
        private set
    var pages by mutableStateOf<List<PdfPageInfo>>(emptyList())
        private set
    var renderVersion by mutableIntStateOf(0)
        private set

    var currentPageIndex by mutableIntStateOf(0)
    var toolMode by mutableStateOf(PdfToolMode.VIEW)
    var saveState by mutableStateOf(PdfSaveState.CLEAN)
        private set
    var statusMessage by mutableStateOf<String?>(null)
        private set

    // Password protection state
    var needsPassword by mutableStateOf(false)
        private set
    var passwordError by mutableStateOf<String?>(null)
        private set
    var activePassword by mutableStateOf<String?>(null)
        private set
    var isEncryptedDocument by mutableStateOf(false)
        private set
    private var unlockedSessionFile: File? = null

    // Search state
    var searchQuery by mutableStateOf("")
    var isSearching by mutableStateOf(false)
        private set
    var searchHits by mutableStateOf<List<PdfSearchHit>>(emptyList())
        private set
    var activeHitIndex by mutableIntStateOf(-1)
        private set
    private var searchJob: Job? = null

    // Pending annotations (undoable before committing to PDF bytes)
    val pendingAnnotations = mutableStateListOf<PdfAnnotationDraft>()
    var savedSignaturePng by mutableStateOf<ByteArray?>(null)
        private set
    var pendingNoteAnchor by mutableStateOf<PendingNoteAnchor?>(null)

    // Ink / highlight color presets
    var highlightColorArgb by mutableIntStateOf(0xFFFFEB3B.toInt())
    var inkColorArgb by mutableIntStateOf(0xFF1A1D16.toInt())

    // AcroForm fields
    var formFields by mutableStateOf<List<PdfFormField>>(emptyList())
        private set
    var isLoadingForms by mutableStateOf(false)
        private set

    // Dialog / sheet visibility
    var showJumpDialog by mutableStateOf(false)
    var showSignatureDialog by mutableStateOf(false)
    var showProtectDialog by mutableStateOf(false)
    var showExtractDialog by mutableStateOf(false)
    var showSplitDialog by mutableStateOf(false)
    var showMergeDialog by mutableStateOf(false)
    var showOrganizerSheet by mutableStateOf(false)
    var showFormSheet by mutableStateOf(false)
    var showSearchBar by mutableStateOf(false)
    var showMetadataDialog by mutableStateOf(false)
    var showPdfToImagesDialog by mutableStateOf(false)
    var showTextReaderSheet by mutableStateOf(false)
    var showToolsPanel by mutableStateOf(false)
    var showQuickDrawer by mutableStateOf(false)
    var showShareSheet by mutableStateOf(false)
    var showFileTabsOverlay by mutableStateOf(false)
    var activeDockTab by mutableStateOf(PdfDockTab.ANNOTATE)
    var activeDrawerTab by mutableStateOf(PdfDrawerTab.FILE)
    var activeSideTab by mutableStateOf(PdfSideTab.PAGES)
    var readingBrightness by mutableStateOf<Float?>(null)
    var keepScreenOn by mutableStateOf(false)

    // Extracted text reader state
    var extractedText by mutableStateOf("")
        private set
    var extractedTextPageIndex by mutableIntStateOf(0)
        private set
    var isExtractingText by mutableStateOf(false)
        private set
    var extractedTextError by mutableStateOf<String?>(null)
        private set
    private var textExtractJob: Job? = null

    var isExporting by mutableStateOf(false)
        private set

    // Callback to scroll LazyColumn to a page
    var onScrollToPage: ((Int) -> Unit)? = null

    // Callback for newly generated PDFs/PNGs
    var lastExportedFile by mutableStateOf<File?>(null)
        private set

    // Optional snackbar action associated with the latest statusMessage
    var statusActionLabel by mutableStateOf<String?>(null)
        private set
    var statusAction by mutableStateOf<(() -> Unit)?>(null)
        private set

    private var documentEntity: DocumentEntity? = null

    private fun workingRenderFile(): File = unlockedSessionFile ?: file

    fun printableFile(): File = workingRenderFile()

    fun initialize() {
        scope.launch {
            isLoading = true
            loadError = null
            needsPassword = false
            try {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(context)
                    documentEntity = documentId.toLongOrNull()?.let { repository.find(it) }
                        ?: repository.findByFileName(file.name)
                }
                openInternal(password = null)
            } catch (e: PdfException.PasswordRequired) {
                isEncryptedDocument = true
                needsPassword = true
                isLoading = false
            } catch (e: Exception) {
                loadError = e.message ?: "Could not open this PDF."
                isLoading = false
            }
        }
    }

    fun submitPassword(password: String) {
        if (password.isEmpty()) {
            passwordError = "Enter a password."
            return
        }
        scope.launch {
            passwordError = null
            isLoading = true
            try {
                openInternal(password = password)
                needsPassword = false
                isEncryptedDocument = true
                activePassword = password
                showStatus("PDF unlocked for this session.")
            } catch (_: PdfException.InvalidPassword) {
                passwordError = "Incorrect password. Please try again."
                isLoading = false
            } catch (e: Exception) {
                passwordError = e.message ?: "Could not unlock this PDF."
                isLoading = false
            }
        }
    }

    var links by mutableStateOf<Map<Int, List<PdfLink>>>(emptyMap())
        private set

    private fun loadLinks(source: File, password: String?) {
        links = emptyMap()
        scope.launch { links = withContext(Dispatchers.IO) { runCatching { PdfLinks.read(source, password) }.getOrDefault(emptyMap()) } }
    }

    private suspend fun openInternal(password: String?) {
        if (password.isNullOrEmpty()) {
            // The pages come first; title, author and form fields follow while the user already reads.
            unlockedSessionFile?.delete()
            unlockedSessionFile = null
            pages = renderer.open(file, version = System.nanoTime())
            currentPageIndex = currentPageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
            renderVersion++
            isLoading = false
            loadError = null
            loadLinks(file, null)
            scope.launch {
                val meta = withContext(Dispatchers.IO) { runCatching { PdfEngine.inspect(file, null).first }.getOrNull() } ?: return@launch
                metadata = meta
                isEncryptedDocument = meta.isEncrypted
                loadForms()
            }
            return
        }
        val (meta, inspectedPages) = withContext(Dispatchers.IO) {
            PdfEngine.inspect(file, password)
        }
        isEncryptedDocument = meta.isEncrypted
        val targetForRenderer = if (meta.isEncrypted && !password.isNullOrEmpty()) {
            val sessionDir = File(context.cacheDir, "pdf_session").apply { mkdirs() }
            val temp = File(sessionDir, "unlocked_${file.name.hashCode()}_${System.nanoTime()}.pdf")
            withContext(Dispatchers.IO) {
                PdfEngine.decryptToTempCopy(file, password, temp)
            }
            unlockedSessionFile?.delete()
            unlockedSessionFile = temp
            temp
        } else {
            if (!meta.isEncrypted) {
                unlockedSessionFile?.delete()
                unlockedSessionFile = null
            }
            file
        }

        val renderedSizes = renderer.open(targetForRenderer, version = System.nanoTime())
        loadLinks(targetForRenderer, null)
        metadata = meta
        pages = if (renderedSizes.isNotEmpty()) renderedSizes else inspectedPages
        if (currentPageIndex >= pages.size) {
            currentPageIndex = (pages.size - 1).coerceAtLeast(0)
        }
        renderVersion++
        isLoading = false
        loadError = null
        loadForms()
    }

    fun reloadAfterMutation(message: String, reEncryptIfNeeded: Boolean = true) {
        scope.launch {
            try {
                val pwd = activePassword
                if (reEncryptIfNeeded && !pwd.isNullOrEmpty()) {
                    val stillEncrypted = withContext(Dispatchers.IO) { PdfEngine.isEncrypted(file) }
                    if (!stillEncrypted) {
                        withContext(Dispatchers.IO) {
                            PdfEngine.protectPdf(file, userPassword = pwd, ownerPassword = pwd, currentPassword = null)
                        }
                    }
                }
                openInternal(password = if (reEncryptIfNeeded) pwd else activePassword)
                saveState = if (pendingAnnotations.isEmpty()) PdfSaveState.CLEAN else PdfSaveState.DIRTY
                documentEntity?.let { entity ->
                    withContext(Dispatchers.IO) { repository.markSaved(entity, file.length()) }
                }
                showStatus(message)
            } catch (e: Exception) {
                saveState = PdfSaveState.ERROR
                showStatus(e.message ?: "Failed to refresh PDF.")
            }
        }
    }

    // ---- Annotations -------------------------------------------------------------------------

    fun addHighlight(pageIndex: Int, rect: PdfNormalizedRect) {
        var norm = rect.normalized()
        if (norm.width < 0.01f) return
        // A straight swipe marks the line it runs along.
        val line = 14f / (pages.getOrNull(pageIndex)?.heightPt ?: 842f)
        if (norm.height < line * .6f) { val y = (norm.top + norm.bottom) / 2; norm = PdfNormalizedRect(norm.left, y - line / 2, norm.right, y + line / 2).normalized() }
        remember()
        pendingAnnotations.add(
            PdfAnnotationDraft.Highlight(
                id = UUID.randomUUID().toString(),
                pageIndex = pageIndex,
                rect = norm,
                colorArgb = highlightColorArgb,
            ),
        )
        saveState = PdfSaveState.DIRTY
    }

    fun addInkStroke(pageIndex: Int, points: List<PdfPoint>) {
        if (points.size < 2) return
        remember()
        pendingAnnotations.add(
            PdfAnnotationDraft.InkStroke(
                id = UUID.randomUUID().toString(),
                pageIndex = pageIndex,
                points = points,
                colorArgb = inkColorArgb,
                strokeWidthPt = 2.6f,
            ),
        )
        saveState = PdfSaveState.DIRTY
    }

    fun requestTextNote(pageIndex: Int, anchor: PdfPoint) {
        pendingNoteAnchor = PendingNoteAnchor(pageIndex, anchor)
    }

    fun addTextNote(pageIndex: Int, anchor: PdfPoint, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        remember()
        pendingAnnotations.add(
            PdfAnnotationDraft.TextNote(
                id = UUID.randomUUID().toString(),
                pageIndex = pageIndex,
                anchor = anchor,
                text = trimmed,
            ),
        )
        pendingNoteAnchor = null
        selectNew()
        saveState = PdfSaveState.DIRTY
    }

    fun saveSignature(strokes: List<List<PdfPoint>>) {
        val validStrokes = strokes.filter { it.size >= 2 }
        if (validStrokes.isEmpty()) return
        val w = 640
        val h = 240
        var bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkColorArgb
            strokeWidth = 7f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (stroke in validStrokes) {
            val path = Path()
            path.moveTo(stroke.first().x * w, stroke.first().y * h)
            for (i in 1 until stroke.size) {
                path.lineTo(stroke[i].x * w, stroke[i].y * h)
            }
            canvas.drawPath(path, paint)
        }
        // Empty space around the name is cut off, so that the frame fits it closely.
        val xs = validStrokes.flatten().map { it.x * w }; val ys = validStrokes.flatten().map { it.y * h }
        val left = (xs.min() - 8).toInt().coerceIn(0, w - 2); val top = (ys.min() - 8).toInt().coerceIn(0, h - 2)
        bitmap = Bitmap.createBitmap(bitmap, left, top, ((xs.max() + 8).toInt() - left).coerceIn(2, w - left), ((ys.max() + 8).toInt() - top).coerceIn(2, h - top))
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        savedSignaturePng = out.toByteArray()
        showSignatureDialog = false
        placeSignature(currentPageIndex, PdfPoint(.5f, .5f))
    }

    fun placeSignature(pageIndex: Int, center: PdfPoint) {
        val png = savedSignaturePng
        if (png == null) {
            showSignatureDialog = true
            return
        }
        val page = pages.getOrNull(pageIndex) ?: return
        val size = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { android.graphics.BitmapFactory.decodeByteArray(png, 0, png.size, it) }
        val w = .34f; val h = w * page.widthPt / page.heightPt * size.outHeight / size.outWidth.coerceAtLeast(1)
        val left = (center.x - w / 2).coerceIn(0f, 1 - w); val top = (center.y - h / 2).coerceIn(0f, (1 - h).coerceAtLeast(0f))
        val rect = PdfNormalizedRect(left, top, left + w, top + h)
        remember()
        pendingAnnotations.add(
            PdfAnnotationDraft.SignatureStamp(
                id = UUID.randomUUID().toString(),
                pageIndex = pageIndex,
                rect = rect,
                pngBytes = png,
            ),
        )
        selectNew()
        saveState = PdfSaveState.DIRTY
    }

    // Every state of the markup before a change, so that moving and turning can be undone too.
    private val history = ArrayDeque<List<PdfAnnotationDraft>>()
    private fun remember() { history.addLast(pendingAnnotations.toList()); if (history.size > 60) history.removeFirst() }

    /** The markup that is being moved, resized or turned. Possible until it is saved into the page. */
    var selectedAnnotationId by mutableStateOf<String?>(null)
    val selectedAnnotation: PdfAnnotationDraft? get() = pendingAnnotations.firstOrNull { it.id == selectedAnnotationId }
    fun beginAnnotationChange() = remember()
    fun changeAnnotation(ann: PdfAnnotationDraft) { val i = pendingAnnotations.indexOfFirst { it.id == ann.id }; if (i >= 0) pendingAnnotations[i] = ann; saveState = PdfSaveState.DIRTY }
    fun deleteSelectedAnnotation() { val a = selectedAnnotation ?: return; remember(); pendingAnnotations.remove(a); selectedAnnotationId = null; if (pendingAnnotations.isEmpty()) saveState = PdfSaveState.CLEAN }
    fun turnSelectedAnnotation() {
        val a = selectedAnnotation ?: return
        val page = pages.getOrNull(a.pageIndex) ?: return
        val from = a.pose(page.widthPt, page.heightPt, page) ?: return
        remember()
        changeAnnotation(a.placed(from, from.copy(angle = com.kiteoffice.core.design.Pose.normal(from.angle + 90)), page.widthPt, page.heightPt))
    }

    /** What was just put on the page is selected, ready to be moved into place. */
    private fun selectNew() { selectedAnnotationId = pendingAnnotations.last().id; toolMode = PdfToolMode.VIEW }

    fun undoLastAnnotation() {
        val before = history.removeLastOrNull() ?: return
        pendingAnnotations.clear()
        pendingAnnotations.addAll(before)
        if (selectedAnnotation == null) selectedAnnotationId = null
        if (pendingAnnotations.isEmpty()) saveState = PdfSaveState.CLEAN
    }

    fun clearPendingAnnotations() {
        remember()
        pendingAnnotations.clear()
        selectedAnnotationId = null
        saveState = PdfSaveState.CLEAN
    }

    fun saveAnnotations(onSaved: (() -> Unit)? = null) {
        if (pendingAnnotations.isEmpty()) return
        val snapshot = pendingAnnotations.toList()
        scope.launch {
            saveState = PdfSaveState.SAVING
            try {
                withContext(Dispatchers.IO) {
                    PdfEngine.applyAnnotations(file, snapshot, password = activePassword)
                }
                pendingAnnotations.clear(); history.clear(); selectedAnnotationId = null
                reloadAfterMutation("Markup saved in the PDF")
                onSaved?.invoke()
            } catch (e: Exception) {
                saveState = PdfSaveState.ERROR
                showStatus(e.message ?: "Failed to save annotations.")
            }
        }
    }

    // ---- Search ------------------------------------------------------------------------------

    fun runSearch(query: String = searchQuery) {
        searchQuery = query
        searchJob?.cancel()
        if (query.isBlank()) {
            searchHits = emptyList()
            activeHitIndex = -1
            isSearching = false
            return
        }
        searchJob = scope.launch {
            isSearching = true
            try {
                val hits = withContext(Dispatchers.IO) {
                    PdfEngine.search(file, query, password = activePassword)
                }
                searchHits = hits
                activeHitIndex = if (hits.isNotEmpty()) 0 else -1
                hits.firstOrNull()?.let { hit ->
                    currentPageIndex = hit.pageIndex
                    onScrollToPage?.invoke(hit.pageIndex)
                }
            } catch (e: Exception) {
                showStatus(e.message ?: "Search failed.")
            } finally {
                isSearching = false
            }
        }
    }

    fun jumpToNextHit() {
        if (searchHits.isEmpty()) return
        activeHitIndex = (activeHitIndex + 1) % searchHits.size
        val hit = searchHits[activeHitIndex]
        currentPageIndex = hit.pageIndex
        onScrollToPage?.invoke(hit.pageIndex)
    }

    fun jumpToPrevHit() {
        if (searchHits.isEmpty()) return
        activeHitIndex = if (activeHitIndex <= 0) searchHits.lastIndex else activeHitIndex - 1
        val hit = searchHits[activeHitIndex]
        currentPageIndex = hit.pageIndex
        onScrollToPage?.invoke(hit.pageIndex)
    }

    fun jumpToPage(oneBasedPage: Int) {
        val target = (oneBasedPage - 1).coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        currentPageIndex = target
        onScrollToPage?.invoke(target)
    }

    fun clearSearch() {
        searchJob?.cancel()
        searchQuery = ""
        searchHits = emptyList()
        activeHitIndex = -1
        isSearching = false
    }

    // ---- Text extraction reader --------------------------------------------------------------

    /** The words of a page put back into whole lines, for reading out. */
    suspend fun textOf(page: Int): String = withContext(Dispatchers.IO) {
        runCatching { com.kiteoffice.engine.pdf.PdfParagraphs.rebuild(PdfEngine.extractText(file, page, activePassword)).joinToString("\n") }.getOrDefault("")
    }

    fun openTextReader(pageIndex: Int = currentPageIndex) {
        if (pages.isEmpty()) return
        showTextReaderSheet = true
        loadExtractedText(pageIndex)
    }

    fun loadExtractedText(pageIndex: Int) {
        if (pages.isEmpty()) return
        val target = pageIndex.coerceIn(0, pages.lastIndex)
        extractedTextPageIndex = target
        textExtractJob?.cancel()
        textExtractJob = scope.launch {
            isExtractingText = true
            extractedTextError = null
            try {
                val text = withContext(Dispatchers.IO) {
                    PdfEngine.extractText(file, target, password = activePassword)
                }
                extractedText = text.trim()
            } catch (e: Exception) {
                extractedText = ""
                extractedTextError = e.message ?: "Could not extract text from page ${target + 1}."
            } finally {
                isExtractingText = false
            }
        }
    }

    fun shareExtractedText(onShare: (File, String) -> Unit) {
        val text = extractedText
        if (text.isBlank()) return
        scope.launch {
            try {
                val base = TextFormats.safeFileName(TextFormats.title(displayName), "document")
                val outDir = File(context.cacheDir, "pdf_exports").apply { mkdirs() }
                val dest = File(outDir, "${base}_page${extractedTextPageIndex + 1}.txt")
                withContext(Dispatchers.IO) {
                    dest.writeText(text, Charsets.UTF_8)
                }
                lastExportedFile = dest
                showStatus("Prepared page ${extractedTextPageIndex + 1} text.")
                onShare(dest, "text/plain")
            } catch (e: Exception) {
                showStatus(e.message ?: "Could not export page text.")
            }
        }
    }

    // ---- AcroForms ---------------------------------------------------------------------------

    fun loadForms() {
        scope.launch {
            isLoadingForms = true
            try {
                formFields = withContext(Dispatchers.IO) {
                    PdfEngine.readFormFields(file, password = activePassword)
                }
            } catch (_: Exception) {
                formFields = emptyList()
            } finally {
                isLoadingForms = false
            }
        }
    }

    fun saveFormFields(textUpdates: Map<String, String>, checkboxUpdates: Map<String, Boolean>) {
        scope.launch {
            saveState = PdfSaveState.SAVING
            try {
                withContext(Dispatchers.IO) {
                    PdfEngine.fillFormFields(file, textUpdates, checkboxUpdates, password = activePassword)
                }
                showFormSheet = false
                reloadAfterMutation("Form fields saved.")
            } catch (e: Exception) {
                saveState = PdfSaveState.ERROR
                showStatus(e.message ?: "Could not save form fields.")
            }
        }
    }

    // ---- Page organizer operations -----------------------------------------------------------

    fun rotatePage(pageIndex: Int, clockwise: Boolean) {
        commitPendingThenRun("Rotate") {
            PdfEngine.rotatePages(file, setOf(pageIndex), if (clockwise) 90 else -90, password = activePassword)
        }
    }

    fun deletePage(pageIndex: Int) {
        if (pages.size <= 1) {
            showStatus("Cannot delete the only remaining page.")
            return
        }
        commitPendingThenRun("Delete page ${pageIndex + 1}") {
            PdfEngine.deletePages(file, setOf(pageIndex), password = activePassword)
        }
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        if (fromIndex !in pages.indices || toIndex !in pages.indices || fromIndex == toIndex) return
        val order = pages.indices.toMutableList()
        val moved = order.removeAt(fromIndex)
        order.add(toIndex, moved)
        commitPendingThenRun("Moved page ${fromIndex + 1} to ${toIndex + 1}") {
            PdfEngine.reorderPages(file, order, password = activePassword)
        }
    }

    fun extractRange(spec: String) {
        scope.launch {
            saveState = PdfSaveState.SAVING
            try {
                val indices = PageRangeParser.parse(spec, pages.size)
                val outName = withContext(Dispatchers.IO) {
                    store.uniqueFileName("${TextFormats.title(displayName)} extract", "pdf")
                }
                val dest = store.fileFor(outName)
                withContext(Dispatchers.IO) {
                    PdfEngine.extractPages(file, indices, dest, password = activePassword)
                    registerOutput(dest, TextFormats.title(outName))
                }
                lastExportedFile = dest
                showExtractDialog = false
                saveState = if (pendingAnnotations.isEmpty()) PdfSaveState.CLEAN else PdfSaveState.DIRTY
                showStatus("Extracted ${indices.size} page(s) to $outName.")
            } catch (e: Exception) {
                saveState = PdfSaveState.ERROR
                showStatus(e.message ?: "Extract failed.")
            }
        }
    }

    fun splitSinglePages() {
        scope.launch {
            saveState = PdfSaveState.SAVING
            try {
                val outDir = file.parentFile ?: context.filesDir
                val base = TextFormats.safeFileName(TextFormats.title(displayName), "document")
                val files = withContext(Dispatchers.IO) {
                    val created = PdfEngine.splitSinglePages(file, outDir, base, password = activePassword)
                    created.forEach { registerOutput(it, it.nameWithoutExtension) }
                    created
                }
                showSplitDialog = false
                saveState = if (pendingAnnotations.isEmpty()) PdfSaveState.CLEAN else PdfSaveState.DIRTY
                showStatus("Split into ${files.size} PDF files in workspace.")
            } catch (e: Exception) {
                saveState = PdfSaveState.ERROR
                showStatus(e.message ?: "Split failed.")
            }
        }
    }

    fun splitByRanges(spec: String) {
        scope.launch {
            saveState = PdfSaveState.SAVING
            try {
                val groups = PageRangeParser.parseGroups(spec, pages.size)
                val outDir = file.parentFile ?: context.filesDir
                val base = TextFormats.safeFileName(TextFormats.title(displayName), "document")
                val files = withContext(Dispatchers.IO) {
                    val created = PdfEngine.splitByRanges(file, groups, outDir, base, password = activePassword)
                    created.forEach { registerOutput(it, it.nameWithoutExtension) }
                    created
                }
                showSplitDialog = false
                saveState = if (pendingAnnotations.isEmpty()) PdfSaveState.CLEAN else PdfSaveState.DIRTY
                showStatus("Split into ${files.size} PDF parts in workspace.")
            } catch (e: Exception) {
                saveState = PdfSaveState.ERROR
                showStatus(e.message ?: "Split failed.")
            }
        }
    }

    fun mergeWithWorkspaceFiles(otherFiles: List<File>) {
        if (otherFiles.isEmpty()) return
        scope.launch {
            saveState = PdfSaveState.SAVING
            try {
                val outName = withContext(Dispatchers.IO) {
                    store.uniqueFileName("${TextFormats.title(displayName)} merged", "pdf")
                }
                val dest = store.fileFor(outName)
                val pwdMap = if (!activePassword.isNullOrEmpty()) mapOf(file to activePassword!!) else emptyMap()
                withContext(Dispatchers.IO) {
                    PdfEngine.mergePdfs(listOf(file) + otherFiles, dest, pwdMap)
                    registerOutput(dest, TextFormats.title(outName))
                }
                lastExportedFile = dest
                showMergeDialog = false
                saveState = if (pendingAnnotations.isEmpty()) PdfSaveState.CLEAN else PdfSaveState.DIRTY
                showStatus("Merged ${otherFiles.size + 1} PDFs into $outName.")
            } catch (e: Exception) {
                saveState = PdfSaveState.ERROR
                showStatus(e.message ?: "Merge failed.")
            }
        }
    }

    fun protectWithPassword(newPassword: String) {
        if (newPassword.length < 4) {
            showStatus("Use at least 4 characters for the PDF password.")
            return
        }
        scope.launch {
            saveState = PdfSaveState.SAVING
            try {
                withContext(Dispatchers.IO) {
                    PdfEngine.protectPdf(file, userPassword = newPassword, ownerPassword = newPassword, currentPassword = activePassword)
                }
                activePassword = newPassword
                isEncryptedDocument = true
                showProtectDialog = false
                reloadAfterMutation("Protected with AES-256 encryption.", reEncryptIfNeeded = false)
            } catch (e: Exception) {
                saveState = PdfSaveState.ERROR
                showStatus(e.message ?: "Could not encrypt PDF.")
            }
        }
    }

    fun removePasswordProtection() {
        val pwd = activePassword ?: return
        scope.launch {
            saveState = PdfSaveState.SAVING
            try {
                withContext(Dispatchers.IO) {
                    PdfEngine.unlockPdf(file, pwd)
                }
                activePassword = null
                isEncryptedDocument = false
                unlockedSessionFile?.delete()
                unlockedSessionFile = null
                reloadAfterMutation("Password protection removed.", reEncryptIfNeeded = false)
            } catch (e: Exception) {
                saveState = PdfSaveState.ERROR
                showStatus(e.message ?: "Could not remove password.")
            }
        }
    }

    fun exportPageToPng(pageIndex: Int, onShare: (File, String) -> Unit) {
        scope.launch {
            isExporting = true
            try {
                val base = TextFormats.safeFileName(TextFormats.title(displayName), "page")
                val outDir = File(context.cacheDir, "pdf_exports").apply { mkdirs() }
                val dest = File(outDir, "${base}_page${pageIndex + 1}.png")
                withContext(Dispatchers.IO) {
                    PdfEngine.exportPageToPng(workingRenderFile(), pageIndex, dest, targetWidthPx = 1800)
                }
                lastExportedFile = dest
                showStatus("Exported page ${pageIndex + 1} as PNG.")
                onShare(dest, "image/png")
            } catch (e: Exception) {
                showStatus(e.message ?: "PNG export failed.")
            } finally {
                isExporting = false
            }
        }
    }

    fun exportAllPagesToPngZip(onShare: (File, String) -> Unit) {
        if (pages.isEmpty()) return
        scope.launch {
            isExporting = true
            val base = TextFormats.safeFileName(TextFormats.title(displayName), "document")
            val outDir = File(context.cacheDir, "pdf_exports").apply { mkdirs() }
            val tempDir = File(outDir, "${base}_tmp_${System.nanoTime()}").apply { mkdirs() }
            val zipDest = File(outDir, "${base}_pages_png.zip")
            try {
                val total = pages.size
                withContext(Dispatchers.IO) {
                    val renderSrc = workingRenderFile()
                    ZipOutputStream(FileOutputStream(zipDest)).use { zos ->
                        val buf = ByteArray(16 * 1024)
                        for (idx in 0 until total) {
                            val pngFile = File(tempDir, "${base}_page${idx + 1}.png")
                            PdfEngine.exportPageToPng(renderSrc, idx, pngFile, targetWidthPx = 1400)
                            zos.putNextEntry(ZipEntry(pngFile.name))
                            FileInputStream(pngFile).use { input ->
                                while (true) {
                                    val read = input.read(buf)
                                    if (read < 0) break
                                    zos.write(buf, 0, read)
                                }
                            }
                            zos.closeEntry()
                            pngFile.delete()
                        }
                        zos.finish()
                    }
                }
                lastExportedFile = zipDest
                showStatus("Exported $total page(s) to PNG bundle.")
                onShare(zipDest, "application/zip")
            } catch (e: Exception) {
                zipDest.delete()
                showStatus(e.message ?: "PNG bundle export failed.")
            } finally {
                tempDir.deleteRecursively()
                isExporting = false
            }
        }
    }

    fun convertImagesToPdf(uris: List<Uri>, onShare: (File, String) -> Unit) {
        if (uris.isEmpty()) return
        scope.launch {
            isExporting = true
            val tempDir = File(context.cacheDir, "img_to_pdf_${System.nanoTime()}").apply { mkdirs() }
            try {
                val (dest, outName, count) = withContext(Dispatchers.IO) {
                    val resolver = context.contentResolver
                    val staged = ArrayList<File>(uris.size)
                    var totalBytes = 0L
                    for ((index, uri) in uris.withIndex()) {
                        var display = "image_${index + 1}"
                        runCatching {
                            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                                if (c.moveToFirst() && !c.isNull(0)) {
                                    display = c.getString(0) ?: display
                                }
                            }
                        }
                        val safeName = TextFormats.safeFileName("${index}_$display", "image_$index.jpg")
                        val local = File(tempDir, safeName)
                        val input = resolver.openInputStream(uri) ?: continue
                        input.use { src ->
                            FileOutputStream(local).use { out ->
                                val buf = ByteArray(16 * 1024)
                                while (true) {
                                    val read = src.read(buf)
                                    if (read < 0) break
                                    totalBytes += read
                                    if (totalBytes > Limits.MAX_DOCUMENT_BYTES) {
                                        throw PdfException.Oversized("Selected images exceed the 64 MB safety limit.")
                                    }
                                    out.write(buf, 0, read)
                                }
                                out.flush()
                            }
                        }
                        if (local.length() > 0L) staged.add(local)
                    }
                    if (staged.isEmpty()) {
                        throw PdfException.InvalidPageRange("No readable images were selected.")
                    }
                    val uniqueName = store.uniqueFileName("${TextFormats.title(displayName)} images", "pdf")
                    val outputFile = store.fileFor(uniqueName)
                    PdfEngine.imagesToPdf(staged, outputFile)
                    registerOutput(outputFile, TextFormats.title(uniqueName))
                    Triple(outputFile, uniqueName, staged.size)
                }
                lastExportedFile = dest
                showStatus(
                    message = "Created $outName from $count image(s).",
                    actionLabel = "Share",
                    action = { onShare(dest, "application/pdf") },
                )
            } catch (e: OutOfMemoryError) {
                showStatus("Images were too large to convert in memory.")
            } catch (e: Exception) {
                showStatus(e.message ?: "Image-to-PDF conversion failed.")
            } finally {
                tempDir.deleteRecursively()
                isExporting = false
            }
        }
    }

    private fun commitPendingThenRun(label: String, action: suspend () -> Unit) {
        scope.launch {
            saveState = PdfSaveState.SAVING
            try {
                withContext(Dispatchers.IO) {
                    if (pendingAnnotations.isNotEmpty()) {
                        PdfEngine.applyAnnotations(file, pendingAnnotations.toList(), password = activePassword)
                    }
                    action()
                }
                pendingAnnotations.clear(); history.clear(); selectedAnnotationId = null
                reloadAfterMutation("$label complete.")
            } catch (e: Exception) {
                saveState = PdfSaveState.ERROR
                showStatus(e.message ?: "$label failed.")
            }
        }
    }

    private suspend fun registerOutput(outFile: File, title: String) {
        repository.register(
            fileName = outFile.name,
            displayName = title,
            extension = "pdf",
            kind = DocumentKind.PDF.name,
            sizeBytes = outFile.length(),
            modifiedAt = outFile.lastModified(),
            opened = false,
        )
    }

    fun showStatus(message: String, actionLabel: String? = null, action: (() -> Unit)? = null) {
        statusMessage = message
        statusActionLabel = actionLabel
        statusAction = action
    }

    fun dismissStatus() {
        statusMessage = null
        statusActionLabel = null
        statusAction = null
    }

    fun dispose() {
        searchJob?.cancel()
        textExtractJob?.cancel()
        renderer.close()
        unlockedSessionFile?.delete()
        unlockedSessionFile = null
    }
}
