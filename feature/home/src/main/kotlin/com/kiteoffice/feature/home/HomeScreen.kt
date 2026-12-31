package com.kiteoffice.feature.home

import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import com.kiteoffice.engine.pdf.ScanLook
import com.kiteoffice.core.document.MimeTypes
import com.kiteoffice.core.common.TextFormats
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.core.content.FileProvider
import android.Manifest
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteDockItem
import com.kiteoffice.core.design.KiteDock
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedContent
import androidx.activity.compose.BackHandler
import android.net.Uri
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kiteoffice.core.data.DocumentEntity
import com.kiteoffice.core.design.KiteAction
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.core.design.KiteMark
import com.kiteoffice.core.design.Manrope
import com.kiteoffice.core.design.isExpandedWidth
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.core.storage.FileFingerprint
import com.kiteoffice.core.storage.OpenTabsRegistry
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenDocument: (DocumentEntity) -> Unit,
    onImportDocument: () -> Unit,
    onExportDocument: (DocumentEntity) -> Unit,
    onShareDocuments: (List<DocumentEntity>) -> Unit,
    onPickExternalFolder: () -> Unit,
    onImportExternalEntry: (ExternalEntry) -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val expanded = isExpandedWidth()
    val snackbarHostState = remember { SnackbarHostState() }

    var showCreateSheet by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf<Pair<DocumentKind, String?>?>(null) }
    var showDocConverterDialog by remember { mutableStateOf(false) }
    var showPdfInsightsDialog by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showActivitySheet by remember { mutableStateOf(false) }
    var activePdfTool by remember { mutableStateOf<PdfToolKind?>(null) }
    var renameTarget by remember { mutableStateOf<DocumentEntity?>(null) }
    var moveTargets by remember { mutableStateOf<List<DocumentEntity>?>(null) }
    var deleteTargets by remember { mutableStateOf<List<DocumentEntity>?>(null) }
    var infoTarget by remember { mutableStateOf<Pair<DocumentEntity, FileFingerprint?>?>(null) }
    var showNewFolderDialog by remember { mutableStateOf(false) }

    val mergeExternalPdfsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (!uris.isNullOrEmpty()) viewModel.mergePdfUris(uris, "Merged PDF")
    }

    LaunchedEffect(Unit) {
        OpenTabsRegistry.pendingCreateSheet.collect { open ->
            if (open) {
                showCreateSheet = true
                OpenTabsRegistry.consumeCreateSheet()
            }
        }
    }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.consumeError()
        }
    }

    val openSettings = {
        viewModel.refreshStorageStats()
        showSettingsSheet = true
    }

    var pickPhotosRef: () -> Unit = {}
    val handleTemplateClick: (DocTemplate) -> Unit = { template ->
        if (template.id == TemplateId.PDF_FROM_IMAGES) {
            pickPhotosRef()
        } else {
            viewModel.createFromTemplate(template, onOpenDocument)
        }
    }

    // Scanning with Kite's own camera screen. A page chosen for retaking is replaced by the next picture.
    var cameraOpen by rememberSaveable { mutableStateOf(false) }
    var retaking by rememberSaveable { mutableStateOf<String?>(null) }
    val startScan: () -> Unit = { retaking = null; cameraOpen = true }
    val scanPhotosLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) { viewModel.addScans(uris, findPage = cameraOpen); cameraOpen = false }
    }
    val pickPhotos = { scanPhotosLauncher.launch("image/*") }
    pickPhotosRef = pickPhotos
    val scanPages by viewModel.scan.pages.collectAsStateWithLifecycle()

    // Everything on the phone.
    val library by viewModel.library.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        viewModel.refreshLibrary()
        onPauseOrDispose { }
    }
    val readPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.refreshLibrary() }
    val allowAccess: () -> Unit = {
        val intents = PhoneStorage.accessIntents(context)
        if (intents.isEmpty()) readPermission.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        else if (intents.none { intent -> runCatching { context.startActivity(intent) }.isSuccess }) {
            Toast.makeText(context, "Open Settings, then Apps, Kite, Permissions, and allow all files", Toast.LENGTH_LONG).show()
        }
    }
    val entries = remember(library, state.documents) { PhoneStorage.combine(library, state.documents) }
    // Tools list phone files next to Kite's own. A negative id marks a file that is read where it is.
    val allToolDocs = remember(entries) {
        entries.mapIndexedNotNull { i, e ->
            when (e) {
                is LibraryItem.InKite -> e.doc
                is LibraryItem.OnPhone -> e.copy ?: if (!e.file.canOpen) null else DocumentEntity(
                    id = -(i + 2L), fileName = e.file.path, displayName = e.file.title, extension = e.file.extension,
                    kind = MimeTypes.kindForExtension(e.file.extension).name, sizeBytes = e.file.sizeBytes, modifiedAt = e.file.modifiedAt,
                )
            }
        }
    }
    // A tool started from a file's own menu begins with that file.
    var toolFor by remember { mutableStateOf<String?>(null) }
    val toolDocs = remember(allToolDocs, toolFor) { if (toolFor == null) allToolDocs else allToolDocs.sortedBy { it.fileName != toolFor } }
    val toolPdfs = remember(toolDocs) { toolDocs.filter { it.extension.equals("pdf", true) } }
    var place by remember { mutableStateOf<LibraryPlace?>(null) }
    var saveBack by remember { mutableStateOf<Pair<PhoneFile, DocumentEntity>?>(null) }
    var phoneDetails by remember { mutableStateOf<PhoneFile?>(null) }
    var phoneRename by remember { mutableStateOf<PhoneFile?>(null) }
    var phoneDelete by remember { mutableStateOf<PhoneFile?>(null) }
    // Edits are made in Kite's copy. Coming back from an edited phone file, offer to update the original.
    val scope = rememberCoroutineScope()
    var offeredUpTo by rememberSaveable { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(entries) {
        val item = entries.filterIsInstance<LibraryItem.OnPhone>().filter { it.edited && (it.copy?.modifiedAt ?: 0L) > offeredUpTo }.maxByOrNull { it.copy?.modifiedAt ?: 0L } ?: return@LaunchedEffect
        val copy = item.copy ?: return@LaunchedEffect
        if (!copy.extension.equals(item.file.extension, true)) return@LaunchedEffect
        offeredUpTo = copy.modifiedAt
        scope.launch {
            val answer = snackbarHostState.showSnackbar("Your changes to ${item.file.title} are in Kite", actionLabel = "Update original", duration = SnackbarDuration.Long)
            if (answer == SnackbarResult.ActionPerformed) saveBack = item.file to copy
        }
    }
    val sendPhoneFile: (PhoneFile, Boolean) -> Unit = { file, share ->
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file.file())
            val mime = MimeTypes.mime(file.extension).let { if (file.extension == "ppt") "application/vnd.ms-powerpoint" else it }
            val intent = if (share) Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
            else Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(intent, if (share) "Share" else "Open with"))
        }.onFailure { Toast.makeText(context, "Could not hand over ${file.name}", Toast.LENGTH_SHORT).show() }
    }

    var showDuplicates by rememberSaveable { mutableStateOf(false) }
    val startTool: (String) -> Unit = { key ->
        when (key) {
            "camera" -> startScan()
            "scan", "phototext" -> pickPhotos()
            "searchable" -> activePdfTool = PdfToolKind.SEARCHABLE
            "toimages" -> activePdfTool = PdfToolKind.PDF_TO_IMAGES
            "towords" -> activePdfTool = PdfToolKind.TO_WORD
            "toexcel" -> activePdfTool = PdfToolKind.TO_EXCEL
            "merge" -> activePdfTool = PdfToolKind.MERGE
            "split" -> activePdfTool = PdfToolKind.SPLIT
            "rotate" -> activePdfTool = PdfToolKind.ROTATE
            "extract" -> activePdfTool = PdfToolKind.EXTRACT
            "numbers" -> activePdfTool = PdfToolKind.PAGE_NUMBERS
            "watermark" -> activePdfTool = PdfToolKind.WATERMARK
            "compress" -> activePdfTool = PdfToolKind.COMPRESS
            "sign" -> activePdfTool = PdfToolKind.SIGN_FORMS
            "protect" -> activePdfTool = PdfToolKind.PROTECT
            "unlock" -> activePdfTool = PdfToolKind.UNLOCK
            "convert" -> showDocConverterDialog = true
            "duplicates" -> showDuplicates = true
            "insight" -> { viewModel.consumePdfInsightResult(); showPdfInsightsDialog = true }
        }
    }

    val runTool: (String) -> Unit = { key -> toolFor = null; startTool(key) }
    val phoneActions = PhoneActions(
        onOpen = { viewModel.openPhoneFile(it, onOpenDocument) },
        onOpenElsewhere = { sendPhoneFile(it, false) },
        onShare = { sendPhoneFile(it, true) },
        onSaveBack = { file, copy -> saveBack = file to copy },
        onDetails = { phoneDetails = it },
        onRename = { phoneRename = it },
        onDelete = { phoneDelete = it },
        onTool = { item, key -> toolFor = item.copy?.fileName ?: item.file.path; startTool(key) },
    )
    val actions = DocActions(
        onTool = { doc, key -> toolFor = doc.fileName; startTool(key) },
        onOpen = onOpenDocument,
        onPin = viewModel::togglePinned,
        onFavorite = viewModel::toggleFavorite,
        onRename = { renameTarget = it },
        onCopy = viewModel::copyDocument,
        onMove = { moveTargets = listOf(it) },
        onExport = onExportDocument,
        onShare = { onShareDocuments(listOf(it)) },
        onInfo = { infoTarget = it to viewModel.fingerprintOf(it) },
        onDelete = { deleteTargets = listOf(it) },
    )
    val openActivity = { showActivitySheet = true }
    val selectTab: (HomeTab) -> Unit = { tab ->
        if (tab == HomeTab.FILES) viewModel.refreshStorageStats()
        place = null
        viewModel.selectTab(tab)
    }
    BackHandler(enabled = place != null) { place = null }
    BackHandler(enabled = place == null && state.activeTab == HomeTab.FILES && state.filesBrowserOpen) {
        if (state.selectedIds.isNotEmpty()) viewModel.clearSelection() else viewModel.closeFilesBrowser()
    }
    BackHandler(enabled = place == null && state.activeTab != HomeTab.RECENT && !state.filesBrowserOpen) { selectTab(HomeTab.RECENT) }

    val copyToClipboard: (String, String) -> Unit = { label, text ->
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }

    val shareExtraFiles: (List<File>, String) -> Unit = { files, mime ->
        val uris = ArrayList(files.mapNotNull { viewModel.shareUriForFile(it) })
        if (uris.isEmpty()) {
            Toast.makeText(context, "No files available to share", Toast.LENGTH_SHORT).show()
        } else {
            runCatching {
                val intent = if (uris.size == 1) {
                    Intent(Intent.ACTION_SEND).apply {
                        type = mime
                        putExtra(Intent.EXTRA_STREAM, uris.first())
                    }
                } else {
                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = mime
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    }
                }.apply { addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                context.startActivity(Intent.createChooser(intent, "Share via"))
            }.onFailure { Toast.makeText(context, it.message ?: "Could not share file", Toast.LENGTH_SHORT).show() }
        }
    }

    val openExtraFile: (File, String) -> Unit = { file, mime ->
        val uri = viewModel.shareUriForFile(file)
        if (uri == null) {
            Toast.makeText(context, "Could not open file", Toast.LENGTH_SHORT).show()
        } else {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, "Open with"))
            }.onFailure { Toast.makeText(context, "No viewer installed for $mime", Toast.LENGTH_SHORT).show() }
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxSize()) {
            if (expanded) {
                HomeRail(state.activeTab, selectTab) { showCreateSheet = true }
            }
            AnimatedContent(
                targetState = state.activeTab,
                transitionSpec = { (fadeIn(tween(200, 60)) + slideInVertically(tween(260)) { it / 40 }) togetherWith fadeOut(tween(90)) },
                label = "tab",
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) { tab ->
                when (tab) {
                    HomeTab.RECENT -> RecentTabContent(
                        state = state,
                        onOpenActivity = openActivity,
                        onOpenSettings = openSettings,
                        onQueryChange = viewModel::setQuery,
                        onScan = startScan,
                        onSubTabChange = viewModel::setRecentSubTab,
                        onLayoutChange = viewModel::setRecentLayoutMode,
                        onFilterChange = viewModel::setRecentFilter,
                        onOpenDocument = onOpenDocument,
                        onImport = onImportDocument,
                        onTriggerTool = runTool,
                        entries = entries,
                        library = library,
                        onAllowAccess = allowAccess,
                        phoneActions = phoneActions,
                        actions = actions,
                    )

                    HomeTab.FILES -> if (place != null) {
                        LibraryBrowser(place ?: LibraryPlace("Files"), entries, library, state.draftFileNames, { place = null }, allowAccess, onOpenDocument, actions, phoneActions)
                    } else if (!state.filesBrowserOpen) {
                        FilesHubOverview(
                            state = state,
                            onOpenActivity = openActivity,
                            onOpenSettings = openSettings,
                            onOpenLocation = viewModel::openFilesBrowser,
                            onImport = onImportDocument,
                            onPickExternalFolder = onPickExternalFolder,
                            entries = entries,
                            library = library,
                            onAllowAccess = allowAccess,
                            onOpenPlace = { place = it },
                        )
                    } else {
                        FilesBrowserView(
                            state = state,
                            onBack = viewModel::closeFilesBrowser,
                            onFilterChange = viewModel::setFilter,
                            onLayoutModeChange = viewModel::setFilesLayoutMode,
                            onFolderChange = viewModel::setSelectedFolder,
                            onNewFolder = { showNewFolderDialog = true },
                            onSortChange = viewModel::setSortOrder,
                            onImport = onImportDocument,
                            onPickExternalFolder = onPickExternalFolder,
                            onRefreshExternal = viewModel::refreshExternalTree,
                            onImportExternalEntry = onImportExternalEntry,
                            onOpenDocument = onOpenDocument,
                            onToggleSelect = viewModel::toggleSelect,
                            onSelectAll = viewModel::selectAllVisible,
                            onClearSelection = viewModel::clearSelection,
                            onRenameSelected = { viewModel.selectedEntities().singleOrNull()?.let { renameTarget = it } },
                            onCopySelected = viewModel::copySelected,
                            onMoveSelected = { moveTargets = viewModel.selectedEntities() },
                            onShareSelected = { onShareDocuments(viewModel.selectedEntities()) },
                            onDeleteSelected = { deleteTargets = viewModel.selectedEntities() },
                            onQueryChange = viewModel::setQuery,
                            actions = actions,
                        )
                    }

                    HomeTab.DISCOVER -> TemplatesTabContent(state, openActivity, openSettings, handleTemplateClick)

                    HomeTab.SUITE -> ToolsTabContent(state, openActivity, openSettings, runTool)
                }
            }
        }

        if (!expanded && state.selectedIds.isEmpty() && !WindowInsets.isImeVisible) {
            KiteDock(
                items = DockItems,
                selectedIndex = state.activeTab.ordinal,
                onSelect = { selectTab(HomeTab.entries[it]) },
                onCreate = { showCreateSheet = true },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (expanded) 12.dp else 88.dp))

        if (scanPages.isNotEmpty()) {
            ScanScreen(
                pages = scanPages,
                session = viewModel.scan,
                onAddFromCamera = startScan,
                onAddFromPhotos = pickPhotos,
                onRetake = { retaking = it; cameraOpen = true },
                onSave = { name, output -> viewModel.saveScan(name, output, onOpenDocument) },
                onCopyText = { copyToClipboard("Scanned text", it) },
            )
        }

        if (cameraOpen) {
            ScanCamera(
                pageCount = scanPages.size,
                single = retaking != null,
                newFile = viewModel.scan::newShot,
                onPage = { shot -> viewModel.addShot(shot, retaking); if (retaking != null) { retaking = null; cameraOpen = false } },
                onCard = { sides -> viewModel.addCard(sides); cameraOpen = false },
                onPhotos = pickPhotos,
                onDone = { retaking = null; cameraOpen = false },
                onClose = { retaking = null; cameraOpen = false },
            )
        }

        if (state.busy) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = 0.7f)).clickable(enabled = false) {},
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp) }
        }
    }

    // ---- Modal Sheets & Dialogs ------------------------------------------------------------

    if (showCreateSheet) {
        ModalBottomSheet(
            onDismissRequest = { showCreateSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = hubSurface(),
        ) {
            CreateSheetContent(
                onNew = { kind, ext -> showCreateSheet = false; showCreateDialog = kind to ext },
                onScan = { showCreateSheet = false; startScan() },
                onPhotos = { showCreateSheet = false; pickPhotos() },
                onImport = { showCreateSheet = false; onImportDocument() },
                onTemplates = { showCreateSheet = false; selectTab(HomeTab.DISCOVER) },
            )
        }
    }

    saveBack?.let { (file, copy) ->
        AlertDialog(
            onDismissRequest = { saveBack = null },
            containerColor = hubDropdownBg(),
            title = { Text("Save over the original?") },
            text = { Text("${file.name} in ${file.folder} will be replaced with your edited version. This cannot be undone. Complex formatting that Kite does not support may be lost.") },
            confirmButton = { TextButton(onClick = { saveBack = null; viewModel.saveOverOriginal(file, copy) }) { Text("Replace", fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { saveBack = null }) { Text("Cancel") } },
        )
    }
    phoneRename?.let { file -> RenameDialog(file.title, file.extension, { phoneRename = null }) { name -> phoneRename = null; viewModel.renamePhoneFile(file, name) } }
    phoneDelete?.let { file ->
        AlertDialog(
            onDismissRequest = { phoneDelete = null },
            containerColor = hubDropdownBg(),
            title = { Text("Delete ${file.name}?") },
            text = { Text("The file is removed from ${file.folder} on this phone. This cannot be undone.") },
            confirmButton = { TextButton(onClick = { phoneDelete = null; viewModel.deletePhoneFile(file) }) { Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { phoneDelete = null }) { Text("Cancel") } },
        )
    }
    phoneDetails?.let { file ->
        AlertDialog(
            onDismissRequest = { phoneDetails = null },
            containerColor = hubDropdownBg(),
            title = { Text(file.name) },
            text = { Text("${TextFormats.bytes(file.sizeBytes)}\nChanged ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(file.modifiedAt))}\n\n${file.path}") },
            confirmButton = { TextButton(onClick = { phoneDetails = null }) { Text("Close") } },
        )
    }

    if (showDuplicates) {
        DuplicatesScreen(
            hasAccess = library.hasAccess,
            scanning = library.scanning,
            fileCount = library.files.size,
            cached = viewModel.foundDuplicates,
            onAllowAccess = allowAccess,
            find = viewModel::findDuplicates,
            binItems = viewModel::binItems,
            moveToBin = viewModel::moveDuplicatesToBin,
            restore = viewModel::restoreFromBin,
            emptyBin = viewModel::emptyBin,
            onView = { chosen ->
                library.files.firstOrNull { it.path == chosen.absolutePath }?.let { file ->
                    // Anything Kite cannot take in goes to another app.
                    if (file.canOpen && file.sizeBytes <= com.kiteoffice.core.document.Limits.MAX_DOCUMENT_BYTES) viewModel.openPhoneFile(file, onOpenDocument)
                    else sendPhoneFile(file, false)
                }
            },
            onDismiss = { showDuplicates = false; viewModel.forgetDuplicates() },
        )
    }

    if (showSettingsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = hubSurface(),
        ) {
            SettingsSheetContent(
                state = state,
                onThemeChange = viewModel::setThemeMode,
                onAutosaveChange = viewModel::setAutosaveSeconds,
                onClearCache = viewModel::clearTempCache,
            )
        }
    }

    if (showActivitySheet) {
        ModalBottomSheet(
            onDismissRequest = { showActivitySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = hubSurface(),
        ) {
            ActivitySheetContent(
                activity = state.activity,
                documents = state.documents,
                onOpenById = { id ->
                    showActivitySheet = false
                    state.documents.firstOrNull { it.id == id }?.let(onOpenDocument)
                },
                onClear = viewModel::clearActivityLog,
            )
        }
    }

    if (showDocConverterDialog) {
        DocConverterDialog(
            documents = toolDocs,
            onDismiss = { showDocConverterDialog = false },
            onConvert = viewModel::convertDocumentFormat,
        )
    }

    if (showPdfInsightsDialog) {
        PdfInsightsDialog(
            pdfDocs = toolPdfs,
            busy = state.pdfInsightBusy,
            result = state.pdfInsightResult,
            onInspect = viewModel::runPdfInsights,
            onCopyText = { text -> copyToClipboard("PDF Insights", text) },
            onClearResult = viewModel::consumePdfInsightResult,
            onDismiss = { showPdfInsightsDialog = false; viewModel.consumePdfInsightResult() },
        )
    }

    when (val tool = activePdfTool) {
        PdfToolKind.MERGE -> MergePdfDialog(
            pdfDocs = toolPdfs,
            onDismiss = { activePdfTool = null },
            onMergeWorkspace = { docs, name -> viewModel.mergeWorkspacePdfs(docs, name) },
            onPickExternalPdfs = { mergeExternalPdfsLauncher.launch(arrayOf("application/pdf")) },
        )

        PdfToolKind.SPLIT,
        PdfToolKind.ROTATE,
        PdfToolKind.EXTRACT,
        PdfToolKind.PDF_TO_IMAGES,
        PdfToolKind.PROTECT,
        PdfToolKind.UNLOCK,
        PdfToolKind.SIGN_FORMS,
        PdfToolKind.WATERMARK,
        PdfToolKind.PAGE_NUMBERS,
        PdfToolKind.COMPRESS,
        PdfToolKind.TO_WORD,
        PdfToolKind.TO_EXCEL,
        PdfToolKind.SEARCHABLE,
        -> SinglePdfToolDialog(
            tool = tool,
            pdfDocs = toolPdfs,
            onInspectPageCount = viewModel::inspectPdfPageCount,
            onIsEncrypted = viewModel::isPdfEncrypted,
            onDismiss = { activePdfTool = null },
            onSplit = viewModel::splitPdf,
            onRotate = viewModel::rotatePdf,
            onExtract = viewModel::extractPdfPages,
            onPdfToImages = viewModel::exportPdfToImages,
            onProtect = viewModel::protectPdf,
            onUnlock = viewModel::unlockPdf,
            onOpenForSignForms = { viewModel.openAny(it, onOpenDocument) },
            onWatermark = viewModel::watermarkPdf,
            onPageNumbers = viewModel::numberPdfPages,
            onCompress = viewModel::compressPdf,
            onToWord = viewModel::pdfToWord,
            onToExcel = viewModel::pdfToExcel,
            onSearchable = viewModel::makeSearchable,
        )

        else -> Unit
    }

    state.toolProgressMessage?.let { msg -> ToolProgressDialog(message = msg) }

    state.toolResult?.let { result ->
        ToolResultDialog(
            result = result,
            onDismiss = viewModel::consumeToolResult,
            onOpenDocument = onOpenDocument,
            onShareDocuments = onShareDocuments,
            onOpenExtraFile = openExtraFile,
            onShareExtraFiles = shareExtraFiles,
        )
    }

    showCreateDialog?.let { (initialKind, initialExt) ->
        CreateDocumentDialog(
            initialKind = initialKind,
            initialExtension = initialExt,
            initialFolder = state.selectedFolder.orEmpty(),
            onDismiss = { showCreateDialog = null },
            onCreate = { kind, ext, name, folder ->
                showCreateDialog = null
                viewModel.createBlank(kind, ext, name, folder, onOpenDocument)
            },
        )
    }

    renameTarget?.let { doc ->
        RenameDialog(doc.displayName, doc.extension, onDismiss = { renameTarget = null }) { name ->
            renameTarget = null
            viewModel.renameDocument(doc, name)
        }
    }

    moveTargets?.let { docs ->
        MoveToFolderDialog(docs.size, state.folders, docs.singleOrNull()?.folder.orEmpty(), onDismiss = { moveTargets = null }) { folder ->
            moveTargets = null
            viewModel.moveDocuments(docs, folder)
        }
    }

    deleteTargets?.let { docs ->
        AlertDialog(
            onDismissRequest = { deleteTargets = null },
            containerColor = hubDropdownBg(),
            title = { Text(if (docs.size == 1) "Delete document?" else "Delete ${docs.size} documents?") },
            text = {
                Text(
                    if (docs.size == 1) "\"${docs.first().displayName}\" and its recovery draft will be permanently removed."
                    else "These ${docs.size} files and their recovery drafts will be permanently removed.",
                )
            },
            confirmButton = {
                TextButton(onClick = { deleteTargets = null; viewModel.deleteDocuments(docs) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = { TextButton(onClick = { deleteTargets = null }) { Text("Cancel") } },
        )
    }

    infoTarget?.let { (doc, fingerprint) ->
        DocumentInfoDialog(doc, doc.fileName in state.draftFileNames, fingerprint) { infoTarget = null }
    }

    if (showNewFolderDialog) {
        NewFolderDialog(onDismiss = { showNewFolderDialog = false }) { name ->
            showNewFolderDialog = false
            viewModel.createFolder(name)
        }
    }
}

private val DockItems = listOf(
    KiteDockItem("Home", Icons.Outlined.Home, Icons.Rounded.Home),
    KiteDockItem("Files", Icons.Outlined.Folder, Icons.Rounded.Folder),
    KiteDockItem("Templates", Icons.Outlined.Dashboard, Icons.Rounded.Dashboard),
    KiteDockItem("Tools", Icons.Outlined.Handyman, Icons.Rounded.Handyman),
)

/** Side navigation for tablets and unfolded screens. */
@Composable
private fun HomeRail(activeTab: HomeTab, onSelectTab: (HomeTab) -> Unit, onCreate: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    NavigationRail(
        containerColor = cs.surface,
        header = {
            Column(Modifier.padding(top = 14.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                KiteMark(size = 38.dp, light = isDarkUi())
                Spacer(Modifier.height(18.dp))
                KiteButton("New", onCreate, compact = true)
            }
        },
        modifier = Modifier.fillMaxHeight(),
    ) {
        HomeTab.entries.forEachIndexed { index, tab ->
            val selected = activeTab == tab
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = { Icon(if (selected) DockItems[index].selectedIcon else DockItems[index].icon, null) },
                label = { Text(tab.label, maxLines = 1) },
            )
        }
    }
}
