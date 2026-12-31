package com.kiteoffice.feature.home

import kotlinx.coroutines.flow.first
import com.kiteoffice.engine.office.Workbook
import com.kiteoffice.engine.office.Sheet
import com.kiteoffice.engine.office.PrintedCell
import com.kiteoffice.engine.office.CellKey
import com.kiteoffice.engine.office.Cell
import com.kiteoffice.engine.pdf.PlacedWord
import com.kiteoffice.engine.pdf.PdfTables
import kotlinx.coroutines.isActive
import kotlinx.coroutines.Job
import com.kiteoffice.engine.pdf.ScannedPage
import com.kiteoffice.engine.pdf.ScanLook
import com.kiteoffice.engine.pdf.PdfOcr
import com.kiteoffice.engine.pdf.OcrPage
import android.os.SystemClock
import android.media.MediaScannerConnection
import android.graphics.BitmapFactory
import com.kiteoffice.engine.office.PAGE_BREAK_TEXT
import com.kiteoffice.engine.office.TextRun
import com.kiteoffice.engine.office.BlockStyle
import com.kiteoffice.engine.office.WordDocument
import com.kiteoffice.engine.office.WordBlock
import com.kiteoffice.engine.pdf.PageNumberPosition
import com.kiteoffice.engine.pdf.PdfParagraphs
import com.kiteoffice.engine.pdf.PdfMarkup
import android.content.Context
import android.net.Uri
import android.os.StatFs
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.ActivityEntity
import com.kiteoffice.core.data.DocumentEntity
import com.kiteoffice.core.data.DocumentRepository
import com.kiteoffice.core.design.ThemeMode
import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.core.document.Limits
import com.kiteoffice.core.document.MimeTypes
import com.kiteoffice.core.storage.FileFingerprint
import com.kiteoffice.core.storage.StorageStats
import com.kiteoffice.core.storage.WorkspaceStore
import com.kiteoffice.engine.office.PresentationEngine
import com.kiteoffice.engine.office.LegacyOffice
import android.widget.Toast
import com.kiteoffice.engine.office.SpreadsheetEngine
import com.kiteoffice.engine.office.WordEngine
import com.kiteoffice.engine.pdf.PageRangeParser
import com.kiteoffice.engine.pdf.PdfEngine
import com.kiteoffice.engine.pdf.PdfException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

data class HomeUiState(
    val activeTab: HomeTab = HomeTab.RECENT,
    val recentSubTab: RecentSubTab = RecentSubTab.ALL,
    val query: String = "",
    val recentFilter: FileFilter = FileFilter.ALL,
    val recentLayoutMode: FilesLayoutMode = FilesLayoutMode.LIST,
    val filesBrowserOpen: Boolean = false,
    val filter: FileFilter = FileFilter.ALL,
    val viewMode: FileViewMode = FileViewMode.WORKSPACE,
    val filesLayoutMode: FilesLayoutMode = FilesLayoutMode.LIST,
    val templateCategory: TemplateCategory = TemplateCategory.ALL,
    val showAllTemplates: Boolean = true,
    val selectedFolder: String? = null,
    val sortOrder: SortOrder = SortOrder.RECENT,
    val selectedIds: Set<Long> = emptySet(),
    val documents: List<DocumentEntity> = emptyList(),
    val recentDocuments: List<DocumentEntity> = emptyList(),
    val filteredDocuments: List<DocumentEntity> = emptyList(),
    val pdfDocuments: List<DocumentEntity> = emptyList(),
    val pinnedDocuments: List<DocumentEntity> = emptyList(),
    val favoriteDocuments: List<DocumentEntity> = emptyList(),
    val folders: List<String> = emptyList(),
    val activity: List<ActivityEntity> = emptyList(),
    val externalTreeUri: Uri? = null,
    val externalEntries: List<ExternalEntry> = emptyList(),
    val externalLoading: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val autosaveSeconds: Int = 15,
    val storageStats: StorageStats = StorageStats(0, 0, 0, 0),
    val deviceStorage: DeviceStorageInfo = DeviceStorageInfo(0, 0, 0),
    val draftFileNames: Set<String> = emptySet(),
    val busy: Boolean = false,
    val toolProgressMessage: String? = null,
    val toolResult: PdfToolResult? = null,
    val pdfInsightBusy: Boolean = false,
    val pdfInsightResult: PdfInsightResult? = null,
    val message: String? = null,
    val error: String? = null,
)

private data class HomeControlState(
    val activeTab: HomeTab = HomeTab.RECENT,
    val recentSubTab: RecentSubTab = RecentSubTab.ALL,
    val query: String = "",
    val recentFilter: FileFilter = FileFilter.ALL,
    val recentLayoutMode: FilesLayoutMode = FilesLayoutMode.LIST,
    val filesBrowserOpen: Boolean = false,
    val filter: FileFilter = FileFilter.ALL,
    val viewMode: FileViewMode = FileViewMode.WORKSPACE,
    val filesLayoutMode: FilesLayoutMode = FilesLayoutMode.LIST,
    val templateCategory: TemplateCategory = TemplateCategory.ALL,
    val showAllTemplates: Boolean = true,
    val selectedFolder: String? = null,
    val customFolders: Set<String> = emptySet(),
    val sortOrder: SortOrder = SortOrder.RECENT,
    val selectedIds: Set<Long> = emptySet(),
    val externalTreeUri: Uri? = null,
    val externalEntries: List<ExternalEntry> = emptyList(),
    val externalLoading: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val autosaveSeconds: Int = 15,
    val storageStats: StorageStats = StorageStats(0, 0, 0, 0),
    val deviceStorage: DeviceStorageInfo = DeviceStorageInfo(0, 0, 0),
    val draftFileNames: Set<String> = emptySet(),
    val busy: Boolean = false,
    val toolProgressMessage: String? = null,
    val toolResult: PdfToolResult? = null,
    val pdfInsightBusy: Boolean = false,
    val pdfInsightResult: PdfInsightResult? = null,
    val message: String? = null,
    val error: String? = null,
)

class HomeViewModel(
    private val appContext: Context,
    private val store: WorkspaceStore,
    private val repository: DocumentRepository,
    private val preferences: KitePreferences,
) : ViewModel() {

    private val controls = MutableStateFlow(
        HomeControlState(
            externalTreeUri = preferences.loadExternalTreeUri(),
            themeMode = preferences.loadThemeMode(),
            autosaveSeconds = preferences.loadAutosaveSeconds(),
        ),
    )

    val uiState: StateFlow<HomeUiState> = combine(
        repository.documents,
        repository.folders,
        repository.observeRecentActivity(60),
        controls,
    ) { docs, dbFolders, activity, ctrl ->
        val pinned = docs.filter { it.pinned }
        val favorites = docs.filter { it.favorite }
        val pdfs = docs.filter { it.kind == DocumentKind.PDF.name || it.extension.equals("pdf", ignoreCase = true) }
        val allFolders = (dbFolders + ctrl.customFolders).map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
        val recentDocs = filterForRecent(docs, ctrl.recentSubTab, ctrl.recentFilter, ctrl.query)
        val filtered = filterAndSort(docs, activity, ctrl)
        val validSelection = ctrl.selectedIds.intersect(docs.map { it.id }.toSet())
        HomeUiState(
            activeTab = ctrl.activeTab,
            recentSubTab = ctrl.recentSubTab,
            query = ctrl.query,
            recentFilter = ctrl.recentFilter,
            recentLayoutMode = ctrl.recentLayoutMode,
            filesBrowserOpen = ctrl.filesBrowserOpen,
            filter = ctrl.filter,
            viewMode = ctrl.viewMode,
            filesLayoutMode = ctrl.filesLayoutMode,
            templateCategory = ctrl.templateCategory,
            showAllTemplates = ctrl.showAllTemplates,
            selectedFolder = ctrl.selectedFolder,
            sortOrder = ctrl.sortOrder,
            selectedIds = validSelection,
            documents = docs,
            recentDocuments = recentDocs,
            filteredDocuments = filtered,
            pdfDocuments = pdfs,
            pinnedDocuments = pinned,
            favoriteDocuments = favorites,
            folders = allFolders,
            activity = activity,
            externalTreeUri = ctrl.externalTreeUri,
            externalEntries = ctrl.externalEntries,
            externalLoading = ctrl.externalLoading,
            themeMode = ctrl.themeMode,
            autosaveSeconds = ctrl.autosaveSeconds,
            storageStats = ctrl.storageStats,
            deviceStorage = ctrl.deviceStorage,
            draftFileNames = ctrl.draftFileNames,
            busy = ctrl.busy,
            toolProgressMessage = ctrl.toolProgressMessage,
            toolResult = ctrl.toolResult,
            pdfInsightBusy = ctrl.pdfInsightBusy,
            pdfInsightResult = ctrl.pdfInsightResult,
            message = ctrl.message,
            error = ctrl.error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    init {
        viewModelScope.launch {
            syncWorkspace()
            refreshStorageStats()
            controls.value.externalTreeUri?.let { loadExternalTree(it) }
        }
    }

    // ---- Documents on the phone ----------------------------------------------------------------

    private val _library = MutableStateFlow(PhoneLibrary(links = preferences.loadPhoneLinks()))
    val library: StateFlow<PhoneLibrary> = _library
    private var libraryJob: Job? = null
    private var scannedAt = 0L

    /** Called whenever Kite comes to the front, so new downloads show up without any action. */
    fun refreshLibrary(force: Boolean = false) {
        val access = PhoneStorage.hasAccess(appContext)
        val gained = access && !_library.value.hasAccess
        _library.update { it.copy(hasAccess = access, files = if (access) it.files else emptyList()) }
        if (!access || libraryJob?.isActive == true) return
        if (!force && !gained && SystemClock.elapsedRealtime() - scannedAt < 20_000) return
        libraryJob = viewModelScope.launch(Dispatchers.IO) {
            _library.update { it.copy(scanning = true) }
            val first = _library.value.files.isEmpty()
            val files = PhoneStorage.scan(
                PhoneStorage.roots(appContext),
                onProgress = { partial -> if (first) _library.update { it.copy(files = partial) } },
                isActive = { isActive },
            )
            scannedAt = SystemClock.elapsedRealtime()
            _library.update { it.copy(files = files, scanning = false) }
        }
    }

    private fun link(path: String, link: PhoneLink) {
        _library.update { it.copy(links = it.links + (path to link)) }
        preferences.savePhoneLinks(_library.value.links)
    }

    /** Opens Kite's working copy of a phone file, making one if there is none or the phone file has changed since. */
    fun openPhoneFile(file: PhoneFile, onOpened: (DocumentEntity) -> Unit) {
        viewModelScope.launch {
            controls.update { it.copy(busy = true, error = null) }
            runCatching {
                val source = file.file()
                if (!source.isFile) throw DocumentException("That file has been moved or deleted")
                val known = _library.value.links[file.path]
                val existing = known?.let { repository.find(it.documentId) }?.takeIf { store.exists(it.fileName) }
                if (existing != null && known.phoneModifiedAt == source.lastModified() && existing.extension.lowercase(Locale.ROOT) !in PhoneStorage.legacy) return@runCatching existing
                if (source.length() > Limits.MAX_DOCUMENT_BYTES) throw DocumentException("This file is larger than 64 MB")
                if (MimeTypes.kindForExtension(file.extension) == DocumentKind.UNKNOWN) throw DocumentException("Kite cannot open .${file.extension} files")
                val stamp = source.lastModified()
                val original = withContext(Dispatchers.IO) { source.readBytes() }
                // Old Office files become a new-format copy; the file on the phone is only ever read.
                val converted = fromLegacy(file.extension, original, file.title)
                val extension = converted?.extension ?: file.extension
                val kind = MimeTypes.kindForExtension(extension)
                val name = store.uniqueFileName(file.title, extension)
                val saved = store.writeAtomic(name, converted?.bytes ?: original)
                val entity = repository.register(
                    fileName = name,
                    displayName = file.title,
                    extension = extension,
                    kind = kind.name,
                    sizeBytes = saved.length(),
                    modifiedAt = saved.lastModified(),
                    opened = true,
                )
                link(file.path, PhoneLink(entity.id, stamp, entity.modifiedAt))
                converted?.notice?.let(::announce)
                entity
            }.onSuccess { entity ->
                controls.update { it.copy(busy = false) }
                onOpened(entity)
            }.onFailure { e -> controls.update { it.copy(busy = false, error = e.message ?: "Could not open this file") } }
        }
    }

    private suspend fun fromLegacy(extension: String, bytes: ByteArray, title: String): LegacyOffice.Converted? =
        if (!LegacyOffice.needsConversion(extension, bytes)) null
        else withContext(Dispatchers.Default) {
            try {
                LegacyOffice.convert(extension, bytes, title)
            } catch (e: OutOfMemoryError) {
                throw DocumentException("This file is too large to open on this phone")
            }
        }

    /** The editor covers this screen at once, so this has to be said in a way that stays visible over it. */
    private fun announce(notice: String) = Toast.makeText(appContext, notice, Toast.LENGTH_LONG).show()

    /** An old-format file that is already in Kite is opened as a new copy, so that nothing is ever saved into it. */
    fun openLegacyDocument(doc: DocumentEntity, onOpened: (DocumentEntity) -> Unit) {
        viewModelScope.launch {
            controls.update { it.copy(busy = true, error = null) }
            runCatching {
                val key = "kite:${doc.id}:${doc.modifiedAt}"
                existingCopy(key)?.let { return@runCatching it }
                val converted = fromLegacy(doc.extension, store.read(doc.fileName), doc.displayName)
                    ?: throw DocumentException("Kite cannot open .${doc.extension} files")
                val entity = registerCopy(doc.displayName, converted.extension, converted.bytes, doc.folder)
                link(key, PhoneLink(entity.id, 0L, entity.modifiedAt))
                converted.notice?.let(::announce)
                entity
            }.onSuccess { entity ->
                controls.update { it.copy(busy = false) }
                onOpened(entity)
            }.onFailure { e -> controls.update { it.copy(busy = false, error = e.message ?: "Could not open this file") } }
        }
    }

    private suspend fun existingCopy(key: String): DocumentEntity? =
        _library.value.links[key]?.let { repository.find(it.documentId) }
            ?.takeIf { store.exists(it.fileName) && it.extension.lowercase(Locale.ROOT) !in PhoneStorage.legacy }

    private suspend fun registerCopy(title: String, extension: String, bytes: ByteArray, folder: String): DocumentEntity {
        val name = store.uniqueFileName(title, extension)
        val saved = store.writeAtomic(name, bytes)
        return repository.register(
            fileName = name,
            displayName = TextFormats.title(name),
            extension = extension,
            kind = MimeTypes.kindForExtension(extension).name,
            sizeBytes = saved.length(),
            modifiedAt = saved.lastModified(),
            opened = true,
            folder = folder,
        )
    }

    /** Replaces the phone file with the edited copy. The write goes to a temporary neighbour first. */
    fun saveOverOriginal(file: PhoneFile, copy: DocumentEntity) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    val target = file.file()
                    // A .docx written into a .doc would leave a file that nothing can open.
                    if (file.extension in PhoneStorage.legacy || !copy.extension.equals(file.extension, true)) {
                        throw DocumentException("${file.name} is in a different format from Kite's copy, so it was left unchanged")
                    }
                    val temp = File(target.parentFile, ".${target.name}.kite-tmp")
                    try {
                        store.fileFor(copy.fileName).copyTo(temp, overwrite = true)
                        if (!temp.renameTo(target)) throw DocumentException("Android did not allow changes in ${file.folder}")
                    } finally {
                        temp.delete()
                    }
                    link(file.path, PhoneLink(copy.id, target.lastModified(), copy.modifiedAt))
                    MediaScannerConnection.scanFile(appContext, arrayOf(target.path), null, null)
                }
            }.onSuccess {
                controls.update { it.copy(message = "${file.name} updated") }
                refreshLibrary(force = true)
            }.onFailure { e -> controls.update { it.copy(error = e.message ?: "Could not update the original") } }
        }
    }

    fun renamePhoneFile(file: PhoneFile, title: String) = changePhone("Could not rename ${file.name}") {
        val target = File(file.file().parentFile, "${TextFormats.safeFileName(title, file.title)}.${file.name.substringAfterLast('.')}")
        if (target.path == file.path) return@changePhone null
        if (target.exists()) throw DocumentException("There is already a file called ${target.name} in ${file.folder}")
        if (!file.file().renameTo(target)) throw DocumentException("Android did not allow changes in ${file.folder}")
        _library.update { lib ->
            val moved = lib.links[file.path]
            lib.copy(files = lib.files.map { if (it.path == file.path) it.copy(path = target.path, name = target.name) else it }, links = if (moved == null) lib.links else lib.links - file.path + (target.path to moved))
        }
        MediaScannerConnection.scanFile(appContext, arrayOf(file.path, target.path), null, null)
        "Renamed to ${target.name}"
    }

    fun deletePhoneFile(file: PhoneFile) = changePhone("Could not delete ${file.name}") {
        if (!file.file().delete()) throw DocumentException("Android did not allow changes in ${file.folder}")
        _library.update { lib -> lib.copy(files = lib.files.filterNot { it.path == file.path }, links = lib.links - file.path) }
        MediaScannerConnection.scanFile(appContext, arrayOf(file.path), null, null)
        "${file.name} deleted"
    }

    // ---- Duplicate files -----------------------------------------------------------------------

    private fun bins() = PhoneStorage.roots(appContext).map { DuplicateBin(it) }

    /** What the last search found, kept while the screen is open so that looking at a file does not repeat it. */
    var foundDuplicates: List<DuplicateGroup>? = null
        private set

    fun forgetDuplicates() { foundDuplicates = null }

    suspend fun findDuplicates(onProgress: (Int, Int) -> Unit): List<DuplicateGroup> = withContext(Dispatchers.IO) {
        foundDuplicates?.let { return@withContext it }
        val job = coroutineContext[Job]
        val documents = _library.value.files.filterNot { PhoneStorage.matches(it.extension, FileFilter.OTHER) }.map { it.file() }
        Duplicates.find(documents, isActive = { job?.isActive != false }, onProgress = onProgress).also { if (job?.isActive != false) foundDuplicates = it }
    }

    suspend fun binItems(): List<Binned> = withContext(Dispatchers.IO) { bins().flatMap { it.removeOlderThan(30); it.items() } }

    suspend fun moveDuplicatesToBin(groups: List<DuplicateGroup>, chosen: Set<String>): String {
        foundDuplicates = null
        val roots = PhoneStorage.roots(appContext)
        val moved = withContext(Dispatchers.IO) {
            Duplicates.safeToRemove(groups, chosen).filter { file ->
                val root = roots.firstOrNull { file.absolutePath.startsWith(it.absolutePath + "/") }
                root != null && DuplicateBin(root).put(file)
            }.map { it.absolutePath }
        }
        // Kite's own copy of a file that just left would otherwise show up as a new document. Edited copies stay.
        val unedited = moved.mapNotNull { path ->
            val link = _library.value.links[path] ?: return@mapNotNull null
            repository.find(link.documentId)?.takeIf { it.modifiedAt <= link.copyModifiedAt + 1000 }
        }
        runCatching {
            unedited.forEach { store.delete(it.fileName) }
            repository.removeMany(unedited)
        }
        _library.update { lib -> lib.copy(files = lib.files.filterNot { it.path in moved }, links = lib.links - moved.toSet()) }
        preferences.savePhoneLinks(_library.value.links)
        if (moved.isNotEmpty()) MediaScannerConnection.scanFile(appContext, moved.toTypedArray(), null, null)
        val left = chosen.size - moved.size
        return "Moved ${moved.size} to the bin" + if (left > 0) ". $left were left alone because they changed or could not be moved." else ""
    }

    suspend fun restoreFromBin(items: List<Binned>): String {
        foundDuplicates = null
        val back = withContext(Dispatchers.IO) {
            val all = bins()
            items.mapNotNull { item -> all.firstOrNull { bin -> bin.items().any { it.stored == item.stored } }?.restore(item)?.absolutePath }
        }
        if (back.isNotEmpty()) MediaScannerConnection.scanFile(appContext, back.toTypedArray(), null, null)
        refreshLibrary(force = true)
        return "Restored ${back.size} of ${items.size}"
    }

    suspend fun emptyBin(items: List<Binned>): String = withContext(Dispatchers.IO) {
        val chosen = items.map { it.stored }.toSet()
        bins().forEach { bin -> bin.remove(bin.items().filter { it.stored in chosen }) }
        "Bin emptied"
    }

    private fun changePhone(problem: String, work: () -> String?) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { work().also { preferences.savePhoneLinks(_library.value.links) } } }
                .onSuccess { done -> if (done != null) controls.update { it.copy(message = done) } }
                .onFailure { e -> controls.update { it.copy(error = e.message ?: problem) } }
        }
    }

    /** Tools can read phone files in place: those are passed around with a negative id and their path as the name. */
    private fun sourceFile(doc: DocumentEntity): File = if (doc.id < 0) File(doc.fileName) else store.fileFor(doc.fileName)

    private suspend fun readSource(doc: DocumentEntity): ByteArray =
        if (doc.id < 0) withContext(Dispatchers.IO) { sourceFile(doc).also { if (it.length() > Limits.MAX_DOCUMENT_BYTES) throw DocumentException("This file is larger than 64 MB") }.readBytes() }
        else store.read(doc.fileName)

    /** Turns a phone file picked in a tool into a real Kite document when an editor needs one. */
    fun openAny(doc: DocumentEntity, onOpened: (DocumentEntity) -> Unit) {
        if (doc.id >= 0) return onOpened(doc)
        _library.value.files.firstOrNull { it.path == doc.fileName }?.let { openPhoneFile(it, onOpened) }
    }

    // ---- Scanning ------------------------------------------------------------------------------

    val scan = ScanSession(appContext, viewModelScope)

    fun addScans(uris: List<Uri>, look: ScanLook = ScanLook.ORIGINAL, findPage: Boolean = false) =
        scan.add(uris, look, findPage) { problem -> controls.update { it.copy(error = problem) } }

    internal fun addShot(shot: Shot, replacing: String?) = scan.addShot(shot, replacing) { problem -> controls.update { it.copy(error = problem) } }
    internal fun addCard(sides: List<Shot>) = scan.addCard(sides) { problem -> controls.update { it.copy(error = problem) } }

    internal fun saveScan(name: String, output: ScanOutput, onOpen: (DocumentEntity) -> Unit) {
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Saving your scan…", error = null) }
            runCatching {
                val pages = scan.settled()
                if (output == ScanOutput.IMAGES) {
                    val files = withContext(Dispatchers.IO) {
                        val dir = File(appContext.cacheDir, "exports").apply { mkdirs() }
                        pages.mapIndexed { i, p -> p.shown.copyTo(File(dir, "${TextFormats.safeFileName(name, "Scan")} ${i + 1}.jpg"), overwrite = true) }
                    }
                    controls.update {
                        it.copy(toolResult = PdfToolResult("Pictures ready", "${files.size} page${if (files.size == 1) "" else "s"} saved as JPG.", extraFiles = files, extraMimeType = "image/jpeg"))
                    }
                    return@runCatching null
                }
                val word = output == ScanOutput.WORD
                if (word && pages.all { it.ocr?.isEmpty != false }) throw DocumentException("No text was found on these pages, so there is nothing to put in a Word document")
                val ext = if (word) "docx" else "pdf"
                val fileName = store.uniqueFileName(TextFormats.safeFileName(name, "Scan"), ext)
                val saved = withContext(Dispatchers.IO) {
                    if (word) {
                        store.writeAtomic(fileName, WordEngine().save("docx", WordDocument(title = name, blocks = ocrBlocks(pages.map { it.ocr ?: OcrPage() }))))
                    } else {
                        PdfEngine.ensureInitialized(appContext)
                        PdfOcr.scansToPdf(pages.map { ScannedPage(it.shown, it.ocr.takeIf { output == ScanOutput.SEARCHABLE_PDF }) }, store.fileFor(fileName))
                    }
                }
                val entity = repository.register(
                    fileName = fileName,
                    displayName = TextFormats.title(fileName),
                    extension = ext,
                    kind = (if (word) DocumentKind.WORD else DocumentKind.PDF).name,
                    sizeBytes = saved.length(),
                    modifiedAt = saved.lastModified(),
                    opened = true,
                )
                repository.log("Scanned", "${entity.displayName} (${pages.size} page${if (pages.size == 1) "" else "s"})", entity.id)
                entity
            }.onSuccess { entity ->
                controls.update { it.copy(toolProgressMessage = null) }
                scan.clear()
                refreshStorageStats()
                if (entity != null) onOpen(entity)
            }.onFailure { e -> controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, "Could not save the scan")) } }
        }
    }

    private fun ocrBlocks(pages: List<OcrPage>): List<WordBlock> = buildList {
        pages.forEachIndexed { i, page ->
            if (i > 0) add(WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun(PAGE_BREAK_TEXT))))
            page.paragraphs.forEach { p ->
                val text = PdfParagraphs.rebuild(p.joinToString("\n") { it.text }).joinToString("\n")
                if (text.isNotBlank()) add(WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun(text))))
            }
        }
        if (isEmpty()) add(WordBlock())
    }

    /** Draws a PDF page and reads the words in the picture. */
    private suspend fun recognise(file: File, page: Int, password: String?): OcrPage {
        val png = File(appContext.cacheDir, "ocr-page.png")
        val unlocked = File(appContext.cacheDir, "ocr-unlocked.pdf")
        return try {
            val plain = if (password.isNullOrEmpty()) file else PdfEngine.decryptToTempCopy(file, password, unlocked)
            PdfEngine.exportPageToPng(plain, page, png, 1800)
            val bitmap = BitmapFactory.decodeFile(png.path) ?: return OcrPage()
            try { TextReader.read(bitmap) } finally { bitmap.recycle() }
        } finally {
            png.delete()
            unlocked.delete()
        }
    }

    fun makeSearchable(doc: DocumentEntity, password: String?) =
        runOnPdfCopy(doc, "Recognising the text…", "Searchable", "PDF is now searchable", "Could not recognise this PDF") { copy, src ->
            val count = PdfEngine.inspect(src, password).first.pageCount
            val pages = LinkedHashMap<Int, OcrPage>()
            for (i in 0 until count) {
                controls.update { it.copy(toolProgressMessage = "Reading page ${i + 1} of $count…") }
                if (PdfEngine.extractText(src, i, password).count(Char::isLetterOrDigit) > 12) continue
                recognise(src, i, password).takeUnless { it.isEmpty }?.let { pages[i] = it }
            }
            if (pages.isEmpty()) throw DocumentException("Every page already has text, or no printed words were found.")
            PdfOcr.addTextLayer(copy, pages, password)
            "Text was recognised on ${pages.size} page${if (pages.size == 1) "" else "s"}. You can now search and copy it."
        }

    private fun filterForRecent(
        docs: List<DocumentEntity>,
        subTab: RecentSubTab,
        filter: FileFilter,
        query: String,
    ): List<DocumentEntity> {
        val q = query.trim().lowercase(Locale.ROOT)
        val filtered = docs.filter { doc ->
            val subOk = if (subTab == RecentSubTab.STARRED) (doc.favorite || doc.pinned) else true
            val filterOk = matchesFilter(doc, filter)
            val queryOk = q.isEmpty() ||
                doc.displayName.lowercase(Locale.ROOT).contains(q) ||
                doc.extension.lowercase(Locale.ROOT).contains(q) ||
                doc.folder.lowercase(Locale.ROOT).contains(q)
            subOk && filterOk && queryOk
        }
        return filtered.sortedWith(
            compareByDescending<DocumentEntity> { it.pinned }
                .thenByDescending { it.lastOpenedAt ?: it.modifiedAt },
        )
    }

    private fun filterAndSort(
        docs: List<DocumentEntity>,
        activity: List<ActivityEntity>,
        ctrl: HomeControlState,
    ): List<DocumentEntity> {
        val receivedIds = if (ctrl.viewMode == FileViewMode.RECEIVED) {
            activity.filter { it.action.equals("Imported", true) || it.action.equals("Exported", true) }
                .mapNotNull { it.documentId }
                .toSet()
        } else {
            emptySet()
        }
        val q = ctrl.query.trim().lowercase(Locale.ROOT)
        val matched = docs.filter { doc ->
            val modeOk = when (ctrl.viewMode) {
                FileViewMode.WORKSPACE, FileViewMode.DEVICE -> true
                FileViewMode.RECEIVED -> doc.id in receivedIds
                FileViewMode.EXTERNAL -> true
            }
            val folderOk = ctrl.selectedFolder == null || doc.folder.equals(ctrl.selectedFolder, ignoreCase = true)
            val filterOk = matchesFilter(doc, ctrl.filter)
            val queryOk = q.isEmpty() ||
                doc.displayName.lowercase(Locale.ROOT).contains(q) ||
                doc.extension.lowercase(Locale.ROOT).contains(q) ||
                doc.folder.lowercase(Locale.ROOT).contains(q)
            modeOk && folderOk && filterOk && queryOk
        }
        return when (ctrl.sortOrder) {
            SortOrder.RECENT -> matched.sortedByDescending { it.lastOpenedAt ?: it.modifiedAt }
            SortOrder.MODIFIED -> matched.sortedByDescending { it.modifiedAt }
            SortOrder.NAME_ASC -> matched.sortedBy { it.displayName.lowercase(Locale.ROOT) }
            SortOrder.NAME_DESC -> matched.sortedByDescending { it.displayName.lowercase(Locale.ROOT) }
            SortOrder.SIZE_DESC -> matched.sortedByDescending { it.sizeBytes }
            SortOrder.TYPE -> matched.sortedWith(compareBy({ it.extension }, { it.displayName.lowercase(Locale.ROOT) }))
        }
    }

    private fun matchesFilter(doc: DocumentEntity, filter: FileFilter): Boolean {
        val ext = doc.extension.lowercase(Locale.ROOT)
        return when (filter) {
            FileFilter.ALL -> true
            FileFilter.STARRED -> doc.favorite || doc.pinned
            FileFilter.WORD -> ext in setOf("doc", "docx", "odt")
            FileFilter.SHEET -> doc.kind == DocumentKind.SHEET.name || ext in setOf("xls", "xlsx", "ods", "csv", "tsv")
            FileFilter.SLIDES -> doc.kind == DocumentKind.SLIDES.name || ext in setOf("ppt", "pptx", "odp")
            FileFilter.PDF -> doc.kind == DocumentKind.PDF.name || ext == "pdf"
            FileFilter.TXT -> ext in setOf("txt", "md", "markdown", "rtf")
            FileFilter.OTHER -> ext !in setOf("doc", "docx", "odt", "xls", "xlsx", "ods", "csv", "tsv", "ppt", "pptx", "odp", "pdf", "txt", "md", "markdown", "rtf")
        }
    }

    suspend fun syncWorkspace() {
        runCatching {
            val files = store.listFiles()
            for (file in files) {
                if (repository.findByFileName(file.name) == null) {
                    val ext = TextFormats.extension(file.name)
                    val kind = MimeTypes.kindForExtension(ext)
                    if (kind != DocumentKind.UNKNOWN) {
                        repository.register(
                            fileName = file.name,
                            displayName = TextFormats.title(file.name),
                            extension = ext,
                            kind = kind.name,
                            sizeBytes = file.length(),
                            modifiedAt = file.lastModified(),
                        )
                    }
                }
            }
        }
    }

    fun selectTab(tab: HomeTab) = controls.update {
        it.copy(
            activeTab = tab,
            selectedIds = emptySet(),
            filesBrowserOpen = if (tab != HomeTab.FILES) false else it.filesBrowserOpen,
        )
    }

    fun setRecentSubTab(subTab: RecentSubTab) = controls.update { it.copy(recentSubTab = subTab) }
    fun setQuery(query: String) = controls.update { it.copy(query = query) }
    fun setRecentFilter(filter: FileFilter) = controls.update { it.copy(recentFilter = filter) }
    fun setRecentLayoutMode(mode: FilesLayoutMode) = controls.update { it.copy(recentLayoutMode = mode) }
    fun setFilter(filter: FileFilter) = controls.update { it.copy(filter = filter) }
    fun setViewMode(mode: FileViewMode) = controls.update { it.copy(viewMode = mode, selectedIds = emptySet()) }
    fun setFilesLayoutMode(mode: FilesLayoutMode) = controls.update { it.copy(filesLayoutMode = mode) }
    fun openFilesBrowser(mode: FileViewMode, filter: FileFilter = FileFilter.ALL) = controls.update {
        it.copy(
            activeTab = HomeTab.FILES,
            filesBrowserOpen = true,
            viewMode = mode,
            filter = filter,
            selectedIds = emptySet(),
        )
    }
    fun closeFilesBrowser() = controls.update { it.copy(filesBrowserOpen = false, selectedIds = emptySet(), selectedFolder = null) }
    fun setTemplateCategory(category: TemplateCategory) = controls.update {
        it.copy(templateCategory = category, showAllTemplates = category == TemplateCategory.ALL)
    }
    fun toggleShowAllTemplates() = controls.update {
        val next = !it.showAllTemplates
        it.copy(showAllTemplates = next, templateCategory = if (next) TemplateCategory.ALL else TemplateCategory.RESUME)
    }
    fun setSelectedFolder(folder: String?) = controls.update { it.copy(selectedFolder = folder, selectedIds = emptySet()) }
    fun createFolder(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        controls.update {
            it.copy(
                customFolders = it.customFolders + clean,
                selectedFolder = clean,
                selectedIds = emptySet(),
                message = "Folder \"$clean\" ready",
            )
        }
    }
    fun setSortOrder(order: SortOrder) = controls.update { it.copy(sortOrder = order) }
    fun consumeMessage() = controls.update { it.copy(message = null) }
    fun consumeError() = controls.update { it.copy(error = null) }
    fun consumeToolResult() = controls.update { it.copy(toolResult = null) }
    fun consumePdfInsightResult() = controls.update { it.copy(pdfInsightResult = null) }

    fun toggleSelect(docId: Long) = controls.update { state ->
        val next = if (docId in state.selectedIds) state.selectedIds - docId else state.selectedIds + docId
        state.copy(selectedIds = next)
    }

    fun selectAllVisible() = controls.update { state ->
        val ids = uiState.value.filteredDocuments.map { it.id }.toSet()
        state.copy(selectedIds = if (state.selectedIds == ids) emptySet() else ids)
    }

    fun clearSelection() = controls.update { it.copy(selectedIds = emptySet()) }

    fun setThemeMode(mode: ThemeMode) {
        preferences.saveThemeMode(mode)
        controls.update { it.copy(themeMode = mode) }
    }

    fun setAutosaveSeconds(seconds: Int) {
        preferences.saveAutosaveSeconds(seconds)
        controls.update { it.copy(autosaveSeconds = seconds) }
    }

    fun refreshStorageStats() {
        viewModelScope.launch {
            val stats = runCatching { store.stats() }.getOrDefault(StorageStats(0, 0, 0, 0))
            val drafts = runCatching { withContext(Dispatchers.IO) { store.listDraftFileNames().toSet() } }.getOrDefault(emptySet())
            val device = withContext(Dispatchers.IO) {
                runCatching {
                    val fs = StatFs(appContext.filesDir.absolutePath)
                    val total = fs.totalBytes.coerceAtLeast(0L)
                    val free = fs.availableBytes.coerceAtLeast(0L)
                    DeviceStorageInfo(usedBytes = (total - free).coerceAtLeast(0L), totalBytes = total, freeBytes = free)
                }.getOrDefault(DeviceStorageInfo(0, 0, 0))
            }
            controls.update { it.copy(storageStats = stats, draftFileNames = drafts, deviceStorage = device) }
        }
    }

    fun clearTempCache() {
        viewModelScope.launch {
            runCatching {
                val before = store.stats().exportCacheBytes
                store.clearExportCache()
                withContext(Dispatchers.IO) { store.cleanupStaleTemps(0L) }
                refreshStorageStats()
                before
            }.onSuccess { before ->
                val msg = if (before > 0L) "Cleared ${TextFormats.bytes(before)} of temporary cache" else "Temporary cache cleared"
                controls.update { it.copy(message = msg) }
            }.onFailure { e ->
                controls.update { it.copy(error = e.message ?: "Could not clear cache") }
            }
        }
    }

    // ---- Document Creation & Conversion ----------------------------------------------------

    fun createBlank(kind: DocumentKind, extension: String, displayName: String, folder: String = "", onCreated: (DocumentEntity) -> Unit) {
        viewModelScope.launch {
            controls.update { it.copy(busy = true, error = null) }
            runCatching {
                val title = TextFormats.safeFileName(displayName, "Untitled ${kind.label}")
                val ext = extension.lowercase(Locale.ROOT).trimStart('.')
                val bytes = withContext(Dispatchers.Default) { HomeTemplates.generateBlank(kind, ext, title) }
                val fileName = store.uniqueFileName(title, ext)
                val saved = store.writeAtomic(fileName, bytes)
                val entity = repository.register(
                    fileName = fileName,
                    displayName = TextFormats.title(fileName),
                    extension = ext,
                    kind = kind.name,
                    sizeBytes = saved.length(),
                    modifiedAt = saved.lastModified(),
                    opened = true,
                    folder = folder.trim(),
                )
                repository.log("Created", entity.displayName, entity.id)
                refreshStorageStats()
                entity
            }.onSuccess { entity ->
                controls.update { it.copy(busy = false) }
                onCreated(entity)
            }.onFailure { e ->
                controls.update { it.copy(busy = false, error = e.message ?: "Could not create document") }
            }
        }
    }

    fun createFromTemplate(template: DocTemplate, onCreated: (DocumentEntity) -> Unit) {
        viewModelScope.launch {
            controls.update { it.copy(busy = true, error = null) }
            runCatching {
                val title = template.title
                val bytes = withContext(Dispatchers.Default) { HomeTemplates.generateTemplate(template, title) }
                val fileName = store.uniqueFileName(title, template.extension)
                val saved = store.writeAtomic(fileName, bytes)
                val entity = repository.register(
                    fileName = fileName,
                    displayName = TextFormats.title(fileName),
                    extension = template.extension,
                    kind = template.kind.name,
                    sizeBytes = saved.length(),
                    modifiedAt = saved.lastModified(),
                    opened = true,
                    folder = controls.value.selectedFolder.orEmpty(),
                )
                repository.log("Created", "${entity.displayName} (template)", entity.id)
                refreshStorageStats()
                entity
            }.onSuccess { entity ->
                controls.update { it.copy(busy = false) }
                onCreated(entity)
            }.onFailure { e ->
                controls.update { it.copy(busy = false, error = e.message ?: "Could not create template") }
            }
        }
    }

    fun convertDocumentFormat(doc: DocumentEntity, targetExtension: String) {
        val ext = targetExtension.lowercase(Locale.ROOT).trimStart('.')
        if (ext == doc.extension.lowercase(Locale.ROOT)) {
            controls.update { it.copy(error = "Pick a different target format.") }
            return
        }
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Converting \"${doc.displayName}\" to .${ext.uppercase(Locale.ROOT)}…", error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    val bytes = readSource(doc)
                    val outBytes = when (doc.kind) {
                        DocumentKind.WORD.name -> {
                            val engine = WordEngine()
                            engine.save(ext, engine.open(doc.extension, bytes))
                        }
                        DocumentKind.SHEET.name -> {
                            val engine = SpreadsheetEngine()
                            engine.save(ext, engine.open(doc.extension, bytes))
                        }
                        DocumentKind.SLIDES.name -> {
                            val engine = PresentationEngine()
                            engine.save(ext, engine.open(doc.extension, bytes))
                        }
                        else -> throw DocumentException("Choose a Word, Spreadsheet, or Slides document to convert.")
                    }
                    val outName = store.uniqueFileName(doc.displayName, ext)
                    val saved = store.writeAtomic(outName, outBytes)
                    val entity = repository.register(
                        fileName = outName,
                        displayName = TextFormats.title(outName),
                        extension = ext,
                        kind = doc.kind,
                        sizeBytes = saved.length(),
                        modifiedAt = saved.lastModified(),
                        opened = false,
                        folder = doc.folder,
                    )
                    repository.log("Converted", "${doc.displayName} → .${ext.uppercase(Locale.ROOT)}", entity.id)
                    entity
                }
            }.onSuccess { entity ->
                refreshStorageStats()
                controls.update {
                    it.copy(
                        toolProgressMessage = null,
                        toolResult = PdfToolResult(
                            title = "Converted to .${ext.uppercase(Locale.ROOT)}",
                            summary = "Saved \"${entity.displayName}.${entity.extension}\" (${TextFormats.bytes(entity.sizeBytes)}) locally.",
                            documents = listOf(entity),
                        ),
                    )
                }
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, "Conversion failed")) }
            }
        }
    }

    fun createPdfFromImages(uris: List<Uri>, onCreated: (DocumentEntity) -> Unit) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Converting ${uris.size} image${if (uris.size == 1) "" else "s"} to PDF…", error = null) }
            runCatching {
                val bytes = withContext(Dispatchers.IO) { HomeTemplates.createPdfFromImages(appContext, uris) }
                val fileName = store.uniqueFileName("Scanned Images", "pdf")
                val saved = store.writeAtomic(fileName, bytes)
                val entity = repository.register(
                    fileName = fileName,
                    displayName = TextFormats.title(fileName),
                    extension = "pdf",
                    kind = DocumentKind.PDF.name,
                    sizeBytes = saved.length(),
                    modifiedAt = saved.lastModified(),
                    opened = true,
                )
                repository.log("Created", "${entity.displayName} (${uris.size} image${if (uris.size == 1) "" else "s"})", entity.id)
                refreshStorageStats()
                entity
            }.onSuccess { entity ->
                controls.update { it.copy(toolProgressMessage = null) }
                onCreated(entity)
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = e.message ?: "Could not build PDF from images") }
            }
        }
    }

    fun createPdfFromImagesTool(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Building PDF from ${uris.size} image${if (uris.size == 1) "" else "s"}…", error = null) }
            runCatching {
                val bytes = withContext(Dispatchers.IO) { HomeTemplates.createPdfFromImages(appContext, uris) }
                val fileName = store.uniqueFileName("Scanned PDF", "pdf")
                val saved = store.writeAtomic(fileName, bytes)
                val entity = repository.register(
                    fileName = fileName,
                    displayName = TextFormats.title(fileName),
                    extension = "pdf",
                    kind = DocumentKind.PDF.name,
                    sizeBytes = saved.length(),
                    modifiedAt = saved.lastModified(),
                    opened = false,
                    folder = controls.value.selectedFolder.orEmpty(),
                )
                repository.log("Created", "${entity.displayName} (${uris.size} images)", entity.id)
                refreshStorageStats()
                entity
            }.onSuccess { entity ->
                controls.update {
                    it.copy(
                        toolProgressMessage = null,
                        toolResult = PdfToolResult(
                            title = "PDF created from images",
                            summary = "Combined ${uris.size} image${if (uris.size == 1) "" else "s"} into \"${entity.displayName}\" (${TextFormats.bytes(entity.sizeBytes)}).",
                            documents = listOf(entity),
                        ),
                    )
                }
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = e.message ?: "Could not build PDF from images") }
            }
        }
    }

    fun runPdfInsights(doc: DocumentEntity, password: String? = null) {
        viewModelScope.launch {
            controls.update { it.copy(pdfInsightBusy = true, error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(appContext)
                    val file = sourceFile(doc)
                    val pwd = password?.takeIf { it.isNotEmpty() }
                    val meta = PdfEngine.inspect(file, pwd).first
                    val sampled = meta.pageCount.coerceAtMost(10)
                    val extracted = buildString {
                        for (i in 0 until sampled) {
                            val pageText = runCatching { PdfEngine.extractText(file, i, pwd) }.getOrDefault("")
                            if (pageText.isNotBlank()) {
                                appendLine(pageText.trim())
                                appendLine()
                            }
                        }
                    }.trim()
                    PdfInsightResult(
                        doc = doc,
                        pageCount = meta.pageCount,
                        sampledPages = sampled,
                        wordCount = TextFormats.words(extracted),
                        charCount = TextFormats.characters(extracted),
                        isEncrypted = meta.isEncrypted,
                        fileSizeBytes = meta.fileSizeBytes,
                        titleMeta = meta.title,
                        authorMeta = meta.author,
                        sampleText = extracted.ifBlank { "No embedded selectable text found (may be a scanned image PDF)." }.take(4000),
                    )
                }
            }.onSuccess { result ->
                controls.update { it.copy(pdfInsightBusy = false, pdfInsightResult = result) }
            }.onFailure { e ->
                controls.update { it.copy(pdfInsightBusy = false, error = friendlyPdfError(e, "Could not inspect PDF")) }
            }
        }
    }

    // ---- Real PDF Tools powered by :engine:pdf ---------------------------------------------

    suspend fun inspectPdfPageCount(doc: DocumentEntity, password: String? = null): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                PdfEngine.ensureInitialized(appContext)
                val file = sourceFile(doc)
                PdfEngine.inspect(file, password?.takeIf { it.isNotEmpty() }).first.pageCount
            }
        }

    suspend fun isPdfEncrypted(doc: DocumentEntity): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                PdfEngine.ensureInitialized(appContext)
                PdfEngine.isEncrypted(sourceFile(doc))
            }.getOrDefault(false)
        }

    fun mergeWorkspacePdfs(
        docs: List<DocumentEntity>,
        outputName: String,
        passwords: Map<Long, String> = emptyMap(),
    ) {
        if (docs.size < 2) {
            controls.update { it.copy(error = "Select at least 2 PDF files to merge.") }
            return
        }
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Merging ${docs.size} PDFs…", error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(appContext)
                    val sources = docs.map { sourceFile(it) }
                    val pwdByFile = docs.mapNotNull { doc ->
                        val pwd = passwords[doc.id]?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                        sourceFile(doc) to pwd
                    }.toMap()
                    val cleanBase = TextFormats.safeFileName(outputName, "Merged PDF")
                    val outName = store.uniqueFileName(cleanBase, "pdf")
                    val dest = store.fileFor(outName)
                    try {
                        PdfEngine.mergePdfs(sources, dest, pwdByFile)
                        val entity = registerGeneratedPdf(dest, outName)
                        repository.log("Merged", "${entity.displayName} (${docs.size} files)", entity.id)
                        entity
                    } catch (e: Exception) {
                        dest.delete()
                        throw e
                    }
                }
            }.onSuccess { entity ->
                refreshStorageStats()
                controls.update {
                    it.copy(
                        toolProgressMessage = null,
                        toolResult = PdfToolResult(
                            title = "PDFs merged",
                            summary = "Combined ${docs.size} files into \"${entity.displayName}\" (${TextFormats.bytes(entity.sizeBytes)}).",
                            documents = listOf(entity),
                        ),
                    )
                }
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, "Merge failed")) }
            }
        }
    }

    fun mergePdfUris(uris: List<Uri>, outputName: String) {
        if (uris.size < 2) {
            controls.update { it.copy(error = "Pick at least 2 PDF files to merge.") }
            return
        }
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Reading & merging ${uris.size} PDFs…", error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(appContext)
                    val tempDir = File(appContext.cacheDir, "pdf_merge_${System.nanoTime()}").apply { mkdirs() }
                    val cleanBase = TextFormats.safeFileName(outputName, "Merged PDF")
                    val outName = store.uniqueFileName(cleanBase, "pdf")
                    val dest = store.fileFor(outName)
                    try {
                        val tempFiles = uris.mapIndexed { idx, uri ->
                            val tmp = File(tempDir, "part_$idx.pdf")
                            val input = appContext.contentResolver.openInputStream(uri)
                                ?: throw PdfException.IoFailure("Could not read selected PDF #${idx + 1}.")
                            input.use { src ->
                                FileOutputStream(tmp).use { out ->
                                    copyBoundedToFile(src, out)
                                }
                            }
                            tmp
                        }
                        PdfEngine.mergePdfs(tempFiles, dest)
                        val entity = registerGeneratedPdf(dest, outName)
                        repository.log("Merged", "${entity.displayName} (${uris.size} external files)", entity.id)
                        entity
                    } catch (e: Exception) {
                        dest.delete()
                        throw e
                    } finally {
                        tempDir.deleteRecursively()
                    }
                }
            }.onSuccess { entity ->
                refreshStorageStats()
                controls.update {
                    it.copy(
                        toolProgressMessage = null,
                        toolResult = PdfToolResult(
                            title = "PDFs merged",
                            summary = "Combined ${uris.size} PDFs into \"${entity.displayName}\" (${TextFormats.bytes(entity.sizeBytes)}).",
                            documents = listOf(entity),
                        ),
                    )
                }
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, "Merge failed")) }
            }
        }
    }

    fun splitPdf(
        doc: DocumentEntity,
        mode: SplitMode,
        rangeSpec: String,
        password: String? = null,
    ) {
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Splitting \"${doc.displayName}\"…", error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(appContext)
                    val src = sourceFile(doc)
                    val pwd = password?.takeIf { it.isNotEmpty() }
                    val pageCount = PdfEngine.inspect(src, pwd).first.pageCount
                    val tempDir = File(appContext.cacheDir, "pdf_split_${System.nanoTime()}").apply { mkdirs() }
                    try {
                        val generated = when (mode) {
                            SplitMode.RANGES -> {
                                val groups = PageRangeParser.parseGroups(rangeSpec, pageCount)
                                PdfEngine.splitByRanges(src, groups, tempDir, doc.displayName, pwd)
                            }
                            SplitMode.SINGLE_PAGES -> {
                                if (pageCount > 50) {
                                    throw PdfException.InvalidPageRange("Use page ranges to split documents over 50 pages.")
                                }
                                PdfEngine.splitSinglePages(src, tempDir, doc.displayName, pwd)
                            }
                        }
                        val entities = generated.map { tempFile ->
                            val targetName = store.uniqueFileName(tempFile.nameWithoutExtension, "pdf")
                            val target = store.fileFor(targetName)
                            if (!tempFile.renameTo(target)) {
                                tempFile.copyTo(target, overwrite = true)
                                tempFile.delete()
                            }
                            registerGeneratedPdf(target, targetName)
                        }
                        repository.log("Split", "${doc.displayName} → ${entities.size} PDFs", doc.id)
                        entities
                    } finally {
                        tempDir.deleteRecursively()
                    }
                }
            }.onSuccess { entities ->
                refreshStorageStats()
                controls.update {
                    it.copy(
                        toolProgressMessage = null,
                        toolResult = PdfToolResult(
                            title = "Split complete",
                            summary = "Created ${entities.size} PDF file${if (entities.size == 1) "" else "s"} from \"${doc.displayName}\".",
                            documents = entities,
                        ),
                    )
                }
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, "Split failed")) }
            }
        }
    }

    fun rotatePdf(
        doc: DocumentEntity,
        deltaDegrees: Int,
        pageSpec: String,
        password: String? = null,
    ) {
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Rotating \"${doc.displayName}\"…", error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(appContext)
                    val src = sourceFile(doc)
                    val pwd = password?.takeIf { it.isNotEmpty() }
                    val pageCount = PdfEngine.inspect(src, pwd).first.pageCount
                    val indices = if (pageSpec.isBlank()) {
                        (0 until pageCount).toSet()
                    } else {
                        PageRangeParser.parse(pageSpec, pageCount).toSet()
                    }
                    val outName = store.uniqueFileName("${doc.displayName} Rotated", "pdf")
                    val dest = store.fileFor(outName)
                    try {
                        src.copyTo(dest, overwrite = true)
                        PdfEngine.rotatePages(dest, indices, deltaDegrees, pwd)
                        val entity = registerGeneratedPdf(dest, outName)
                        repository.log("Rotated", "${entity.displayName} ($deltaDegrees°)", entity.id)
                        entity to indices.size
                    } catch (e: Exception) {
                        dest.delete()
                        throw e
                    }
                }
            }.onSuccess { (entity, count) ->
                refreshStorageStats()
                controls.update {
                    it.copy(
                        toolProgressMessage = null,
                        toolResult = PdfToolResult(
                            title = "PDF rotated",
                            summary = "Rotated $count page${if (count == 1) "" else "s"} by $deltaDegrees° into \"${entity.displayName}\".",
                            documents = listOf(entity),
                        ),
                    )
                }
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, "Rotate failed")) }
            }
        }
    }

    /** Runs [work] on a copy, so the original PDF is never changed, then registers and reports the result. */
    private fun runOnPdfCopy(
        doc: DocumentEntity,
        progress: String,
        nameSuffix: String,
        title: String,
        failure: String,
        work: suspend (copy: File, original: File) -> String,
    ) {
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = progress, error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(appContext)
                    val src = sourceFile(doc)
                    val outName = store.uniqueFileName("${doc.displayName} $nameSuffix", "pdf")
                    val dest = store.fileFor(outName)
                    try {
                        src.copyTo(dest, overwrite = true)
                        val summary = work(dest, src)
                        val entity = registerGeneratedPdf(dest, outName)
                        repository.log(title, entity.displayName, entity.id)
                        entity to summary
                    } catch (e: Exception) {
                        dest.delete()
                        throw e
                    }
                }
            }.onSuccess { (entity, summary) ->
                refreshStorageStats()
                controls.update { it.copy(toolProgressMessage = null, toolResult = PdfToolResult(title, summary, listOf(entity))) }
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, failure)) }
            }
        }
    }

    fun watermarkPdf(doc: DocumentEntity, text: String, opacity: Float, password: String?) =
        runOnPdfCopy(doc, "Adding the watermark…", "Watermarked", "Watermark added", "Could not add the watermark") { copy, _ ->
            PdfMarkup.watermark(copy, text, opacity, password)
            "\"${text.trim()}\" is printed across every page. Your original is unchanged."
        }

    fun numberPdfPages(doc: DocumentEntity, position: PageNumberPosition, first: Int, showTotal: Boolean, password: String?) =
        runOnPdfCopy(doc, "Numbering the pages…", "Numbered", "Page numbers added", "Could not number the pages") { copy, _ ->
            PdfMarkup.pageNumbers(copy, position, first, showTotal, password)
            "Numbering starts at $first. Your original is unchanged."
        }

    fun compressPdf(doc: DocumentEntity, smallest: Boolean, password: String?) =
        runOnPdfCopy(doc, "Making the PDF smaller…", "Small", "PDF made smaller", "Could not make this PDF smaller") { copy, src ->
            val replaced = PdfMarkup.compress(copy, if (smallest) 1000 else 1600, if (smallest) 0.45f else 0.68f, password)
            val before = src.length()
            val after = copy.length()
            if (replaced == 0 || after >= before) {
                throw DocumentException("This PDF is already about as small as it can be. It has no large pictures to shrink.")
            }
            "${TextFormats.bytes(before)} is now ${TextFormats.bytes(after)}, ${100 - (after * 100 / before)}% smaller. Your original is unchanged."
        }

    /** Pages whose tables have the same number of columns continue on one sheet, as in a bank statement. */
    fun pdfToExcel(doc: DocumentEntity, password: String?) {
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Looking for tables…", error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(appContext)
                    val src = sourceFile(doc)
                    val pages = PdfEngine.inspect(src, password).first.pageCount
                    val sheets = ArrayList<ArrayList<List<String>>>()
                    var scanned = false
                    for (page in 0 until pages) {
                        controls.update { it.copy(toolProgressMessage = "Reading page ${page + 1} of $pages…") }
                        val words = PdfTables.words(src, page, password).ifEmpty {
                            scanned = true
                            recognise(src, page, password).lines.map { PlacedWord(it.text, it.left, it.top, it.right, it.bottom) }
                        }
                        val rows = PdfTables.rows(words)
                        if (rows.isEmpty()) continue
                        val last = sheets.lastOrNull()
                        if (last != null && last.first().size == rows.first().size && last.size + rows.size < Limits.MAX_SHEET_ROWS) last += rows else sheets += ArrayList(rows)
                    }
                    if (sheets.isEmpty()) throw DocumentException("No text was found in this PDF.")
                    val tables = sheets.count { it.first().size > 1 }
                    val book = Workbook(doc.displayName, sheets.mapIndexed { n, rows ->
                        val cells = LinkedHashMap<CellKey, Cell>()
                        rows.take(Limits.MAX_SHEET_ROWS).forEachIndexed { r, row -> row.take(Limits.MAX_SHEET_COLUMNS).forEachIndexed { c, text -> PrintedCell.of(text).takeUnless { it.isBlank }?.let { cells[CellKey(r, c)] = it } } }
                        // Titles over a table may run past their column, so they do not decide its width.
                        val full = rows.filter { row -> row.count(String::isNotEmpty) > 1 }.ifEmpty { rows }
                        val widths = full.first().indices.associateWith { c -> (full.maxOf { it[c].length } * 7.5f + 18f).coerceIn(56f, 320f) }
                        Sheet(if (sheets.size == 1) "Table" else "Table ${n + 1}", cells, widths)
                    })
                    val outName = store.uniqueFileName(doc.displayName, "xlsx")
                    val saved = store.writeAtomic(outName, SpreadsheetEngine().save("xlsx", book))
                    val entity = repository.register(
                        fileName = outName, displayName = TextFormats.title(outName), extension = "xlsx", kind = DocumentKind.SHEET.name,
                        sizeBytes = saved.length(), modifiedAt = saved.lastModified(), opened = false,
                    )
                    repository.log("Converted", "${doc.displayName} to Excel", entity.id)
                    val said = if (tables == 0) "No columns were found, so each line of text is one row." else "Rows and columns from $pages page${if (pages == 1) "" else "s"} are in cells."
                    entity to said + if (scanned) " Scanned pages can contain reading mistakes, so check the figures." else ""
                }
            }.onSuccess { (entity, said) ->
                refreshStorageStats()
                controls.update { it.copy(toolProgressMessage = null, toolResult = PdfToolResult("Workbook created", said, listOf(entity))) }
            }.onFailure { e -> controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, "Could not convert this PDF")) } }
        }
    }

    fun pdfToWord(doc: DocumentEntity, password: String?) {
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Reading the text…", error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(appContext)
                    val src = sourceFile(doc)
                    val pages = PdfEngine.inspect(src, password).first.pageCount
                    val blocks = mutableListOf<WordBlock>()
                    var hasText = false
                    for (page in 0 until pages) {
                        val paragraphs = PdfParagraphs.rebuild(PdfEngine.extractText(src, page, password)).ifEmpty {
                            // A scanned page has no text of its own, so read the picture instead.
                            controls.update { it.copy(toolProgressMessage = "Recognising page ${page + 1} of $pages…") }
                            recognise(src, page, password).paragraphs.flatMap { p -> PdfParagraphs.rebuild(p.joinToString("\n") { it.text }) }
                        }
                        if (paragraphs.isNotEmpty()) hasText = true
                        if (page > 0) blocks += WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun(PAGE_BREAK_TEXT)))
                        paragraphs.forEach { blocks += WordBlock(style = BlockStyle.BODY, runs = listOf(TextRun(it))) }
                    }
                    if (!hasText) throw DocumentException("No text was found in this PDF.")
                    val bytes = WordEngine().save("docx", WordDocument(title = doc.displayName, blocks = blocks))
                    val outName = store.uniqueFileName(doc.displayName, "docx")
                    val saved = store.writeAtomic(outName, bytes)
                    val entity = repository.register(
                        fileName = outName,
                        displayName = TextFormats.title(outName),
                        extension = "docx",
                        kind = DocumentKind.WORD.name,
                        sizeBytes = saved.length(),
                        modifiedAt = saved.lastModified(),
                        opened = false,
                    )
                    repository.log("Converted", "${doc.displayName} to Word", entity.id)
                    entity to pages
                }
            }.onSuccess { (entity, pages) ->
                refreshStorageStats()
                controls.update {
                    it.copy(
                        toolProgressMessage = null,
                        toolResult = PdfToolResult("Word document created", "The text of $pages page${if (pages == 1) "" else "s"} is ready to edit. Pictures and tables were not copied.", listOf(entity)),
                    )
                }
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, "Could not convert this PDF")) }
            }
        }
    }

    /** A fresh file for the camera app to write one scanned page into. */
    fun extractPdfPages(
        doc: DocumentEntity,
        rangeSpec: String,
        outputName: String,
        password: String? = null,
    ) {
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Extracting pages from \"${doc.displayName}\"…", error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(appContext)
                    val src = sourceFile(doc)
                    val pwd = password?.takeIf { it.isNotEmpty() }
                    val pageCount = PdfEngine.inspect(src, pwd).first.pageCount
                    val indices = PageRangeParser.parse(rangeSpec, pageCount)
                    val cleanBase = TextFormats.safeFileName(outputName, "${doc.displayName} Extract")
                    val outName = store.uniqueFileName(cleanBase, "pdf")
                    val dest = store.fileFor(outName)
                    try {
                        PdfEngine.extractPages(src, indices, dest, pwd)
                        val entity = registerGeneratedPdf(dest, outName)
                        repository.log("Extracted", "${entity.displayName} (${indices.size} pages)", entity.id)
                        entity to indices.size
                    } catch (e: Exception) {
                        dest.delete()
                        throw e
                    }
                }
            }.onSuccess { (entity, count) ->
                refreshStorageStats()
                controls.update {
                    it.copy(
                        toolProgressMessage = null,
                        toolResult = PdfToolResult(
                            title = "Pages extracted",
                            summary = "Saved $count page${if (count == 1) "" else "s"} to \"${entity.displayName}\" (${TextFormats.bytes(entity.sizeBytes)}).",
                            documents = listOf(entity),
                        ),
                    )
                }
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, "Extract failed")) }
            }
        }
    }

    fun exportPdfToImages(
        doc: DocumentEntity,
        pageSpec: String,
        password: String? = null,
    ) {
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Rendering PNG pages…", error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(appContext)
                    val src = sourceFile(doc)
                    val pwd = password?.takeIf { it.isNotEmpty() }
                    val meta = PdfEngine.inspect(src, pwd).first
                    val indices = if (pageSpec.isBlank()) {
                        (0 until meta.pageCount).toList()
                    } else {
                        PageRangeParser.parse(pageSpec, meta.pageCount)
                    }
                    if (indices.size > 30) {
                        throw PdfException.InvalidPageRange("Export up to 30 pages at a time (e.g. 1-10).")
                    }
                    val exportsDir = File(appContext.cacheDir, "exports").apply { mkdirs() }
                    val safeBase = TextFormats.safeFileName(doc.displayName, "page")
                    val tempDecrypted = if (meta.isEncrypted) {
                        File(appContext.cacheDir, "pdf_dec_${System.nanoTime()}.pdf")
                    } else {
                        null
                    }
                    try {
                        val renderSrc = if (tempDecrypted != null) {
                            PdfEngine.decryptToTempCopy(src, pwd.orEmpty(), tempDecrypted)
                        } else {
                            src
                        }
                        val outFiles = indices.map { idx ->
                            val outFile = uniqueExportFile(exportsDir, "${safeBase}_p${idx + 1}", "png")
                            PdfEngine.exportPageToPng(renderSrc, idx, outFile, targetWidthPx = 1600)
                        }
                        repository.log("Exported", "${doc.displayName} → ${outFiles.size} PNG${if (outFiles.size == 1) "" else "s"}", doc.id)
                        outFiles
                    } finally {
                        tempDecrypted?.delete()
                    }
                }
            }.onSuccess { files ->
                refreshStorageStats()
                val totalBytes = files.sumOf { it.length() }
                controls.update {
                    it.copy(
                        toolProgressMessage = null,
                        toolResult = PdfToolResult(
                            title = "PNG export complete",
                            summary = "Rendered ${files.size} page${if (files.size == 1) "" else "s"} (${TextFormats.bytes(totalBytes)}) to local export cache.",
                            extraFiles = files,
                            extraMimeType = "image/png",
                        ),
                    )
                }
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, "PNG export failed")) }
            }
        }
    }

    fun protectPdf(
        doc: DocumentEntity,
        newPassword: String,
        currentPassword: String? = null,
    ) {
        if (newPassword.isEmpty()) {
            controls.update { it.copy(error = "Enter a password to protect this PDF.") }
            return
        }
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Encrypting with AES-256…", error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(appContext)
                    val src = sourceFile(doc)
                    val outName = store.uniqueFileName("${doc.displayName} Protected", "pdf")
                    val dest = store.fileFor(outName)
                    try {
                        src.copyTo(dest, overwrite = true)
                        PdfEngine.protectPdf(
                            file = dest,
                            userPassword = newPassword,
                            ownerPassword = newPassword,
                            currentPassword = currentPassword?.takeIf { it.isNotEmpty() },
                        )
                        val entity = registerGeneratedPdf(dest, outName)
                        repository.log("Protected", "${entity.displayName} (AES-256)", entity.id)
                        entity
                    } catch (e: Exception) {
                        dest.delete()
                        throw e
                    }
                }
            }.onSuccess { entity ->
                refreshStorageStats()
                controls.update {
                    it.copy(
                        toolProgressMessage = null,
                        toolResult = PdfToolResult(
                            title = "PDF protected",
                            summary = "Encrypted \"${entity.displayName}\" with AES-256 password protection.",
                            documents = listOf(entity),
                        ),
                    )
                }
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, "Could not protect PDF")) }
            }
        }
    }

    fun unlockPdf(doc: DocumentEntity, password: String) {
        viewModelScope.launch {
            controls.update { it.copy(toolProgressMessage = "Unlocking \"${doc.displayName}\"…", error = null) }
            runCatching {
                withContext(Dispatchers.IO) {
                    PdfEngine.ensureInitialized(appContext)
                    val src = sourceFile(doc)
                    val outName = store.uniqueFileName("${doc.displayName} Unlocked", "pdf")
                    val dest = store.fileFor(outName)
                    try {
                        src.copyTo(dest, overwrite = true)
                        PdfEngine.unlockPdf(dest, password)
                        val entity = registerGeneratedPdf(dest, outName)
                        repository.log("Unlocked", entity.displayName, entity.id)
                        entity
                    } catch (e: Exception) {
                        dest.delete()
                        throw e
                    }
                }
            }.onSuccess { entity ->
                refreshStorageStats()
                controls.update {
                    it.copy(
                        toolProgressMessage = null,
                        toolResult = PdfToolResult(
                            title = "PDF unlocked",
                            summary = "Saved an unlocked copy as \"${entity.displayName}\".",
                            documents = listOf(entity),
                        ),
                    )
                }
            }.onFailure { e ->
                controls.update { it.copy(toolProgressMessage = null, error = friendlyPdfError(e, "Unlock failed")) }
            }
        }
    }

    private suspend fun registerGeneratedPdf(file: File, fileName: String): DocumentEntity =
        repository.register(
            fileName = fileName,
            displayName = TextFormats.title(fileName),
            extension = "pdf",
            kind = DocumentKind.PDF.name,
            sizeBytes = file.length(),
            modifiedAt = file.lastModified(),
            opened = false,
            folder = controls.value.selectedFolder.orEmpty(),
        )

    private fun copyBoundedToFile(input: java.io.InputStream, output: FileOutputStream) {
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read < 0) break
            total += read
            if (total > Limits.MAX_DOCUMENT_BYTES) throw PdfException.Oversized()
            output.write(buf, 0, read)
        }
        output.flush()
    }

    private fun uniqueExportFile(dir: File, base: String, ext: String): File {
        var candidate = File(dir, "$base.$ext")
        var n = 2
        while (candidate.exists()) {
            candidate = File(dir, "${base}_$n.$ext")
            n++
        }
        return candidate
    }

    private fun friendlyPdfError(error: Throwable, fallback: String): String =
        error.message?.takeIf { it.isNotBlank() } ?: fallback

    // ---- Import / File Management ----------------------------------------------------------

    fun importUri(uri: Uri, onImported: (DocumentEntity) -> Unit) {
        viewModelScope.launch {
            controls.update { it.copy(busy = true, error = null) }
            runCatching {
                val imported = store.importFromUri(uri)
                // Some apps hand files over with no extension; the contents then say what they are.
                val ext = imported.extension.lowercase(Locale.ROOT).let { if (MimeTypes.kindForExtension(it) != DocumentKind.UNKNOWN) it else sniff(imported.bytes) ?: it }
                val kind = MimeTypes.kindForExtension(ext).let {
                    if (it != DocumentKind.UNKNOWN) it
                    else MimeTypes.kindForMime(appContext.contentResolver.getType(uri).orEmpty(), imported.fileName)
                }
                if (kind == DocumentKind.UNKNOWN) {
                    throw DocumentException("Unsupported file type: ${ext.ifBlank { "unknown" }}")
                }
                val resolvedExt = ext.ifBlank {
                    when (kind) {
                        DocumentKind.WORD -> "txt"
                        DocumentKind.SHEET -> "csv"
                        DocumentKind.SLIDES -> "pptx"
                        DocumentKind.PDF -> "pdf"
                        DocumentKind.UNKNOWN -> "bin"
                    }
                }
                if (LegacyOffice.needsConversion(resolvedExt, imported.bytes)) {
                    // Opening the same old file again goes back to the copy made the first time.
                    val key = "import:" + java.security.MessageDigest.getInstance("SHA-256").digest(imported.bytes).joinToString("") { "%02x".format(it) }
                    existingCopy(key)?.let { return@runCatching it }
                    val converted = fromLegacy(resolvedExt, imported.bytes, imported.displayName)!!
                    val entity = registerCopy(imported.displayName, converted.extension, converted.bytes, controls.value.selectedFolder.orEmpty())
                    link(key, PhoneLink(entity.id, 0L, entity.modifiedAt))
                    repository.log("Imported", entity.displayName, entity.id)
                    refreshStorageStats()
                    converted.notice?.let(::announce)
                    return@runCatching entity
                }
                // Opening the same file again goes back to it instead of adding "name 2".
                val again = repository.documents.first().firstOrNull { d ->
                    d.extension.equals(resolvedExt, true) && d.sizeBytes == imported.bytes.size.toLong() && d.displayName.startsWith(imported.displayName) &&
                        runCatching { store.read(d.fileName).contentEquals(imported.bytes) }.getOrDefault(false)
                }
                if (again != null) return@runCatching again
                val uniqueName = store.uniqueFileName(imported.displayName, resolvedExt)
                val saved = store.writeAtomic(uniqueName, imported.bytes)
                val entity = repository.register(
                    fileName = uniqueName,
                    displayName = TextFormats.title(uniqueName),
                    extension = resolvedExt,
                    kind = kind.name,
                    sizeBytes = saved.length(),
                    modifiedAt = saved.lastModified(),
                    opened = true,
                    folder = controls.value.selectedFolder.orEmpty(),
                )
                repository.log("Imported", entity.displayName, entity.id)
                refreshStorageStats()
                entity
            }.onSuccess { entity ->
                controls.update { it.copy(busy = false, message = "Imported ${entity.displayName}") }
                onImported(entity)
            }.onFailure { e ->
                controls.update { it.copy(busy = false, error = e.message ?: "Could not import file") }
            }
        }
    }

    private fun sniff(bytes: ByteArray): String? {
        if (bytes.size < 4) return null
        if (String(bytes, 0, 4, Charsets.US_ASCII) == "%PDF") return "pdf"
        LegacyOffice.detect(bytes)?.let { return it }
        if (bytes[0] != 'P'.code.toByte() || bytes[1] != 'K'.code.toByte()) return null
        return runCatching {
            java.util.zip.ZipInputStream(bytes.inputStream()).use { zip ->
                generateSequence { zip.nextEntry }.take(200).firstNotNullOfOrNull { entry ->
                    when {
                        entry.name.startsWith("word/") -> "docx"
                        entry.name.startsWith("xl/") -> "xlsx"
                        entry.name.startsWith("ppt/") -> "pptx"
                        else -> null
                    }
                }
            }
        }.getOrNull()
    }

    fun togglePinned(doc: DocumentEntity) {
        viewModelScope.launch { repository.togglePinned(doc) }
    }

    fun toggleFavorite(doc: DocumentEntity) {
        viewModelScope.launch { repository.toggleFavorite(doc) }
    }

    fun renameDocument(doc: DocumentEntity, newName: String) {
        val clean = TextFormats.safeFileName(newName, doc.displayName)
        viewModelScope.launch {
            runCatching {
                val newFileName = store.rename(doc.fileName, "$clean.${doc.extension}")
                repository.renameFile(doc, newFileName, TextFormats.title(newFileName))
                refreshStorageStats()
            }.onSuccess {
                controls.update { it.copy(message = "Renamed to $clean", selectedIds = emptySet()) }
            }.onFailure { e ->
                controls.update { it.copy(error = e.message ?: "Rename failed") }
            }
        }
    }

    fun copyDocument(doc: DocumentEntity) {
        viewModelScope.launch {
            runCatching {
                val copyName = store.copy(doc.fileName, "${doc.displayName} Copy")
                val copyFile = store.fileFor(copyName)
                val entity = repository.register(
                    fileName = copyName,
                    displayName = TextFormats.title(copyName),
                    extension = doc.extension,
                    kind = doc.kind,
                    sizeBytes = copyFile.length(),
                    modifiedAt = copyFile.lastModified(),
                    folder = doc.folder,
                )
                repository.log("Copied", entity.displayName, entity.id)
                refreshStorageStats()
            }.onSuccess {
                controls.update { it.copy(message = "Created copy of ${doc.displayName}") }
            }.onFailure { e ->
                controls.update { it.copy(error = e.message ?: "Copy failed") }
            }
        }
    }

    fun copySelected() {
        val docs = selectedEntities()
        if (docs.isEmpty()) return
        viewModelScope.launch {
            var count = 0
            for (doc in docs) {
                runCatching {
                    val copyName = store.copy(doc.fileName, "${doc.displayName} Copy")
                    val copyFile = store.fileFor(copyName)
                    val entity = repository.register(
                        fileName = copyName,
                        displayName = TextFormats.title(copyName),
                        extension = doc.extension,
                        kind = doc.kind,
                        sizeBytes = copyFile.length(),
                        modifiedAt = copyFile.lastModified(),
                        folder = doc.folder,
                    )
                    repository.log("Copied", entity.displayName, entity.id)
                    count++
                }
            }
            refreshStorageStats()
            controls.update { it.copy(selectedIds = emptySet(), message = "Copied $count file${if (count == 1) "" else "s"}") }
        }
    }

    fun moveDocuments(docs: List<DocumentEntity>, folder: String) {
        if (docs.isEmpty()) return
        viewModelScope.launch {
            runCatching { repository.moveMany(docs, folder) }.onSuccess {
                val clean = folder.trim()
                val dest = clean.ifBlank { "My Documents" }
                controls.update {
                    it.copy(
                        selectedIds = emptySet(),
                        customFolders = if (clean.isNotEmpty()) it.customFolders + clean else it.customFolders,
                        message = "Moved ${docs.size} item${if (docs.size == 1) "" else "s"} to $dest",
                    )
                }
            }.onFailure { e ->
                controls.update { it.copy(error = e.message ?: "Move failed") }
            }
        }
    }

    fun deleteDocuments(docs: List<DocumentEntity>) {
        if (docs.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                for (doc in docs) store.delete(doc.fileName)
                repository.removeMany(docs)
                refreshStorageStats()
            }.onSuccess {
                controls.update { it.copy(selectedIds = emptySet(), message = "Deleted ${docs.size} item${if (docs.size == 1) "" else "s"}") }
            }.onFailure { e ->
                controls.update { it.copy(error = e.message ?: "Delete failed") }
            }
        }
    }

    fun clearActivityLog() {
        viewModelScope.launch {
            runCatching { repository.clearActivity() }
                .onSuccess { controls.update { it.copy(message = "Activity history cleared") } }
        }
    }

    fun selectedEntities(): List<DocumentEntity> {
        val ids = controls.value.selectedIds
        return uiState.value.documents.filter { it.id in ids }
    }

    fun fingerprintOf(doc: DocumentEntity): FileFingerprint? = runCatching { store.fingerprint(doc.fileName) }.getOrNull()

    fun shareUriForFile(file: File): Uri? = runCatching { store.shareUri(file) }.getOrNull()

    fun setExternalTree(treeUri: Uri) {
        preferences.saveExternalTreeUri(treeUri)
        controls.update {
            it.copy(
                externalTreeUri = treeUri,
                viewMode = FileViewMode.EXTERNAL,
                filesBrowserOpen = true,
                activeTab = HomeTab.FILES,
            )
        }
        loadExternalTree(treeUri)
    }

    fun refreshExternalTree() {
        controls.value.externalTreeUri?.let { loadExternalTree(it) }
    }

    private fun loadExternalTree(treeUri: Uri) {
        viewModelScope.launch {
            controls.update { it.copy(externalLoading = true) }
            val entries = withContext(Dispatchers.IO) {
                runCatching {
                    val docId = DocumentsContract.getTreeDocumentId(treeUri)
                    val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                    val projection = arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_SIZE,
                        DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                    )
                    val list = mutableListOf<ExternalEntry>()
                    appContext.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0) ?: continue
                            val name = c.getString(1) ?: "Untitled"
                            val mime = c.getString(2).orEmpty()
                            val size = if (c.isNull(3)) 0L else c.getLong(3)
                            val modified = if (c.isNull(4)) 0L else c.getLong(4)
                            val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                            val ext = TextFormats.extension(name)
                            if (isDir || MimeTypes.kindForExtension(ext) != DocumentKind.UNKNOWN || MimeTypes.kindForMime(mime, name) != DocumentKind.UNKNOWN) {
                                list += ExternalEntry(
                                    uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id),
                                    name = name,
                                    extension = ext,
                                    sizeBytes = size,
                                    lastModified = modified,
                                    isDirectory = isDir,
                                )
                            }
                        }
                    }
                    list.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase(Locale.ROOT) }))
                }.getOrElse { emptyList() }
            }
            controls.update { it.copy(externalLoading = false, externalEntries = entries) }
        }
    }

    class Factory(
        private val context: Context,
        private val store: WorkspaceStore,
        private val repository: DocumentRepository,
        private val preferences: KitePreferences,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(context.applicationContext, store, repository, preferences) as T
        }
    }
}
