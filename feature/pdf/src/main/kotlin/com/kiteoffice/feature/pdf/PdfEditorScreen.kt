package com.kiteoffice.feature.pdf

import androidx.compose.material.icons.rounded.PlayArrow
import com.kiteoffice.core.design.PlayPages
import com.kiteoffice.core.design.Links
import com.kiteoffice.core.design.LinkDialog
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import com.kiteoffice.core.design.ReadAloud
import androidx.compose.material3.AlertDialog
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.DeleteOutline
import com.kiteoffice.core.design.onTone
import com.kiteoffice.core.design.Ink
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.automirrored.rounded.CallSplit
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.automirrored.rounded.TextSnippet
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.DynamicForm
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PanTool
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kiteoffice.core.data.DocumentRepository
import com.kiteoffice.core.design.ApplyWindowReadingSettings
import com.kiteoffice.core.design.EditorBottomDock
import com.kiteoffice.core.design.EditorDrawerTabHeader
import com.kiteoffice.core.design.EditorSaveDot
import com.kiteoffice.core.design.EditorSheetFooter
import com.kiteoffice.core.design.EditorSheetMenuRow
import com.kiteoffice.core.design.EditorTabCountIcon
import com.kiteoffice.core.design.EditorToolTabBar
import com.kiteoffice.core.design.EditorToolToggle
import com.kiteoffice.core.design.EmptyState
import com.kiteoffice.core.design.FileTabItem
import com.kiteoffice.core.design.FileTabsOverlay
import com.kiteoffice.core.design.KiteBadge
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteChip
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.core.design.PdfRed
import com.kiteoffice.core.design.PdfRedSoft
import com.kiteoffice.core.design.ReadingSettingsPanel
import com.kiteoffice.core.design.ShareAsOptionsSheet
import com.kiteoffice.core.storage.OpenTabEntry
import com.kiteoffice.core.storage.OpenTabsRegistry
import com.kiteoffice.core.storage.WorkspaceStore
import com.kiteoffice.engine.pdf.PdfSearchHit
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

private val HighlightSwatches = listOf(
    0xFFFFEB3B.toInt(),
    0xFFCBEF6B.toInt(),
    0xFF8BD3F7.toInt(),
    0xFFFFAB91.toInt(),
)

private val InkSwatches = listOf(
    0xFF1A1D16.toInt(),
    0xFF1E4F9A.toInt(),
    0xFFC93434.toInt(),
    0xFF1F7A4D.toInt(),
)

private val PdfDarkBar = Color(0xFF161616)

/**
 * Full native PDF viewer & editor screen powered by Android PdfRenderer + Apache-2.0 pdfbox-android.
 * Zero WebView, zero network permissions, adaptive phone compact / tablet >= 840dp expanded layout.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfEditorScreen(
    documentId: String,
    displayName: String,
    extension: String,
    file: File,
    store: WorkspaceStore,
    repository: DocumentRepository,
    onBack: () -> Unit,
    onShare: (File, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val controller = remember(documentId, file.absolutePath) {
        PdfEditorController(
            context = context.applicationContext,
            documentId = documentId,
            displayName = displayName,
            file = file,
            store = store,
            repository = repository,
            scope = scope,
        )
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            controller.convertImagesToPdf(uris, onShare)
        }
    }
    val launchImagesToPdf: () -> Unit = { imagePicker.launch(arrayOf("image/*")) }

    val listState = rememberLazyListState()
    var zoom by remember { mutableFloatStateOf(1f) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val allDocs by repository.documents.collectAsState(initial = emptyList())
    val openTabs by OpenTabsRegistry.tabs.collectAsState()
    val mergeCandidates = remember(allDocs, file.name) {
        allDocs.filter { it.extension.equals("pdf", ignoreCase = true) && it.fileName != file.name }
    }
    val fileTabItems = remember(openTabs, documentId, displayName, extension) {
        if (openTabs.isEmpty()) {
            listOf(FileTabItem(documentId, displayName, extension))
        } else {
            openTabs.map { FileTabItem(it.id, it.displayName, it.extension) }
        }
    }
    val tabCount = fileTabItems.size.coerceAtLeast(1)

    LaunchedEffect(documentId, displayName, extension) {
        OpenTabsRegistry.openTab(OpenTabEntry(documentId, displayName, extension))
    }

    ApplyWindowReadingSettings(
        brightness = controller.readingBrightness,
        keepScreenOn = controller.keepScreenOn,
    )

    val printCurrentPdf: () -> Unit = {
        val err = PdfPrintHelper.printPdf(
            context = context,
            displayName = displayName,
            file = controller.printableFile(),
            pageCount = controller.pages.size,
        )
        if (err != null) controller.showStatus(err)
    }

    val firstVisiblePage by remember {
        derivedStateOf { listState.firstVisibleItemIndex }
    }
    LaunchedEffect(firstVisiblePage) {
        if (controller.pages.isNotEmpty() && firstVisiblePage in controller.pages.indices) {
            controller.currentPageIndex = firstVisiblePage
        }
    }

    LaunchedEffect(controller) {
        controller.onScrollToPage = { idx ->
            scope.launch {
                if (idx in controller.pages.indices) {
                    listState.animateScrollToItem(idx)
                }
            }
        }
        controller.initialize()
    }

    DisposableEffect(controller) {
        onDispose { controller.dispose() }
    }

    LaunchedEffect(controller.statusMessage) {
        val msg = controller.statusMessage ?: return@LaunchedEffect
        val actionLabel = controller.statusActionLabel
        val action = controller.statusAction
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = actionLabel,
            duration = if (actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) {
            action?.invoke()
        }
        controller.dismissStatus()
    }

    val reader = remember { ReadAloud(context) }
    DisposableEffect(reader) { onDispose { reader.close() } }
    val readAloud: () -> Unit = {
        if (reader.speaking) reader.stop() else scope.launch {
            var page = controller.currentPageIndex; var said = false
            while (page < controller.pages.size) {
                val text = controller.textOf(page)
                if (text.isNotBlank()) {
                    if (said) listState.animateScrollToItem(page)
                    said = true
                    when (reader.say(text)) {
                        ReadAloud.End.FINISHED -> Unit
                        ReadAloud.End.STOPPED -> return@launch
                        ReadAloud.End.NO_VOICE -> { controller.showStatus("No reading voice is set up on this phone"); return@launch }
                    }
                }
                page++
            }
            if (!said) controller.showStatus("There is no text to read from here on. Scanned pages can be made searchable in Tools.")
        }
    }
    var playing by remember { mutableStateOf(false) }
    if (playing) PlayPages(
        count = controller.pages.size,
        start = controller.currentPageIndex,
        render = { page, width -> controller.renderer.renderPage(page, width) },
        textOf = controller::textOf,
        onDismiss = { page -> playing = false; scope.launch { listState.scrollToItem(page) } },
    )
    var askToSave by remember { mutableStateOf(false) }
    val leave: () -> Unit = { if (controller.pendingAnnotations.isNotEmpty()) askToSave = true else onBack() }
    // Back closes what is open before it leaves the PDF.
    BackHandler {
        when {
            controller.showFileTabsOverlay -> controller.showFileTabsOverlay = false
            controller.showQuickDrawer -> controller.showQuickDrawer = false
            controller.showToolsPanel -> controller.showToolsPanel = false
            controller.showSearchBar -> { controller.showSearchBar = false; keyboardController?.hide() }
            controller.selectedAnnotationId != null -> controller.selectedAnnotationId = null
            controller.toolMode != PdfToolMode.VIEW -> controller.toolMode = PdfToolMode.VIEW
            zoom > 1.05f -> zoom = 1f
            else -> leave()
        }
    }
    if (askToSave) {
        AlertDialog(
            onDismissRequest = { askToSave = false },
            title = { Text("Save your markup?") },
            text = { Text("Your highlights, notes, drawings and signatures are not in the PDF yet.") },
            confirmButton = { TextButton(onClick = { askToSave = false; controller.saveAnnotations(onSaved = onBack) }) { Text("Save", fontWeight = FontWeight.Bold) } },
            dismissButton = {
                Row {
                    TextButton(onClick = { askToSave = false; onBack() }) { Text("Discard", color = MaterialTheme.colorScheme.error) }
                    TextButton(onClick = { askToSave = false }) { Text("Stay") }
                }
            },
        )
    }

    val pageCount = controller.pages.size
    val canUnlockPermanent = controller.isEncryptedDocument && !controller.activePassword.isNullOrEmpty()
    val subtitle = buildString {
        if (pageCount > 0) append("$pageCount ${if (pageCount == 1) "page" else "pages"}")
        else append(extension.uppercase(Locale.ROOT).ifBlank { "PDF" })
        if (controller.isEncryptedDocument) append(" · Encrypted")
        if (controller.pendingAnnotations.isNotEmpty()) append(" · ${controller.pendingAnnotations.size} unsaved")
    }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val documentReady = !controller.isLoading && controller.loadError == null && !controller.needsPassword

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val isExpanded = maxWidth >= 840.dp

        Column(Modifier.fillMaxSize()) {
            PdfTopBar(
                title = displayName,
                subtitle = subtitle,
                isDark = isDark,
                isSaving = controller.saveState == PdfSaveState.SAVING || controller.isExporting,
                isDirty = controller.saveState == PdfSaveState.DIRTY,
                searchActive = controller.showSearchBar || (isExpanded && controller.activeSideTab == PdfSideTab.SEARCH),
                canUndo = controller.pendingAnnotations.isNotEmpty(),
                tabCount = tabCount,
                overflowExpanded = showOverflowMenu,
                canRotateAndOrganize = documentReady && pageCount > 0,
                canUnlockPermanent = canUnlockPermanent,
                onBack = leave,
                onSearchClick = {
                    if (isExpanded) {
                        if (controller.activeSideTab == PdfSideTab.SEARCH && controller.showSearchBar) {
                            controller.showSearchBar = false
                            keyboardController?.hide()
                        } else {
                            controller.activeSideTab = PdfSideTab.SEARCH
                            controller.showSearchBar = true
                        }
                    } else {
                        val opening = !controller.showSearchBar
                        controller.showSearchBar = opening
                        if (!opening) {
                            keyboardController?.hide()
                        }
                    }
                },
                onUndo = { controller.undoLastAnnotation() },
                onPagesGrid = {
                    if (isExpanded) controller.activeSideTab = PdfSideTab.PAGES
                    else controller.showOrganizerSheet = true
                },
                onOpenTabs = { controller.showFileTabsOverlay = true },
                onShare = { controller.showShareSheet = true },
                onToggleOverflow = { showOverflowMenu = !showOverflowMenu },
                onDismissOverflow = { showOverflowMenu = false },
                onOpenQuickDrawer = {
                    showOverflowMenu = false
                    controller.activeDrawerTab = PdfDrawerTab.FILE
                    controller.showQuickDrawer = true
                },
                onRotateCw = {
                    showOverflowMenu = false
                    controller.rotatePage(controller.currentPageIndex, true)
                },
                onRotateCcw = {
                    showOverflowMenu = false
                    controller.rotatePage(controller.currentPageIndex, false)
                },
                onOpenPages = {
                    showOverflowMenu = false
                    if (isExpanded) controller.activeSideTab = PdfSideTab.PAGES
                    else controller.showOrganizerSheet = true
                },
                onExtract = {
                    showOverflowMenu = false
                    controller.showExtractDialog = true
                },
                onSplit = {
                    showOverflowMenu = false
                    controller.showSplitDialog = true
                },
                onMerge = {
                    showOverflowMenu = false
                    controller.showMergeDialog = true
                },
                onProtect = {
                    showOverflowMenu = false
                    controller.showProtectDialog = true
                },
                onUnlock = {
                    showOverflowMenu = false
                    controller.removePasswordProtection()
                },
                onPdfToImages = {
                    showOverflowMenu = false
                    controller.showPdfToImagesDialog = true
                },
                onImagesToPdf = {
                    showOverflowMenu = false
                    launchImagesToPdf()
                },
                onReadAloud = { showOverflowMenu = false; readAloud() },
                reading = reader.speaking,
                onExtractText = {
                    showOverflowMenu = false
                    controller.openTextReader(controller.currentPageIndex)
                },
                onPrint = {
                    showOverflowMenu = false
                    printCurrentPdf()
                },
                onDocumentInfo = {
                    showOverflowMenu = false
                    controller.showMetadataDialog = true
                },
                onJumpToPage = {
                    showOverflowMenu = false
                    controller.showJumpDialog = true
                },
            )

            // Docked search bar directly below the top bar when active
            AnimatedVisibility(
                visible = controller.showSearchBar && documentReady,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                SearchBarStrip(
                    query = controller.searchQuery,
                    isSearching = controller.isSearching,
                    hitCount = controller.searchHits.size,
                    activeIndex = controller.activeHitIndex,
                    onQueryChange = { controller.searchQuery = it },
                    onSearch = {
                        keyboardController?.hide()
                        controller.runSearch(controller.searchQuery)
                    },
                    onPrev = { controller.jumpToPrevHit() },
                    onNext = { controller.jumpToNextHit() },
                    onClose = {
                        keyboardController?.hide()
                        controller.showSearchBar = false
                        controller.clearSearch()
                    },
                )
            }

            // Main reading & side-panel area
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    when {
                        controller.isLoading -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    CircularProgressIndicator(color = PdfRed)
                                    Text(
                                        "Opening PDF…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        controller.needsPassword -> {
                            EmptyState(
                                icon = Icons.Rounded.Lock,
                                title = "Encrypted PDF",
                                message = "Enter the document password to unlock viewing, search, and editing locally.",
                            )
                        }
                        controller.loadError != null -> {
                            EmptyState(
                                icon = Icons.Rounded.ErrorOutline,
                                title = "Could not open PDF",
                                message = controller.loadError ?: "The file may be damaged or unsupported.",
                                action = {
                                    KiteButton(
                                        "Retry",
                                        onClick = { controller.initialize() },
                                        container = PdfRed,
                                        content = Color.White,
                                    )
                                },
                            )
                        }
                        else -> {
                            var asking by remember { mutableStateOf<String?>(null) }
                            val linkScope = rememberCoroutineScope()
                            asking?.let { LinkDialog(it) { asking = null } }
                            PdfPageViewer(
                                pages = controller.pages,
                                renderer = controller.renderer,
                                renderVersion = controller.renderVersion,
                                listState = listState,
                                toolMode = controller.toolMode,
                                pendingAnnotations = controller.pendingAnnotations,
                                highlightColorArgb = controller.highlightColorArgb,
                                inkColorArgb = controller.inkColorArgb,
                                zoom = zoom,
                                onZoomChange = { zoom = it },
                                onHighlightAdded = { page, rect -> controller.addHighlight(page, rect) },
                                onInkStrokeAdded = { page, pts -> controller.addInkStroke(page, pts) },
                                onTextNoteRequested = { page, pt -> controller.requestTextNote(page, pt) },
                                onSignatureRequested = { page, pt -> controller.placeSignature(page, pt) },
                                selectedId = controller.selectedAnnotationId,
                                onSelect = { controller.selectedAnnotationId = it },
                                onChangeStart = controller::beginAnnotationChange,
                                onChange = controller::changeAnnotation,
                                links = controller.links,
                                onLink = { link ->
                                    val url = link.url
                                    val page = link.page
                                    if (url != null) Links.address(url)?.let { asking = it }
                                    else if (page != null) linkScope.launch { listState.scrollToItem(page.coerceIn(0, (controller.pages.size - 1).coerceAtLeast(0))) }
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    // Floating `1 / N` page indicator pill above bottom dock (tappable to jump)
                    if (documentReady && pageCount > 0) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xE6161616),
                                contentColor = Color.White,
                                border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.16f)),
                                shadowElevation = 4.dp,
                                modifier = Modifier.clickable { controller.showJumpDialog = true },
                            ) {
                                Text(
                                    "${controller.currentPageIndex + 1} / $pageCount",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                )
                            }
                            if (reader.speaking) Surface(
                                shape = RoundedCornerShape(50), color = PdfRed, contentColor = Color.White, shadowElevation = 4.dp,
                                modifier = Modifier.clickable { reader.stop() },
                            ) { Text("Stop reading", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)) }
                            if (zoom > 1.05f) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xE6161616),
                                    contentColor = Color.White,
                                    border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.16f)),
                                    shadowElevation = 4.dp,
                                    modifier = Modifier.clickable { zoom = 1f },
                                ) {
                                    Text(
                                        "${(zoom * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                    )
                                }
                            }
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 52.dp),
                    )
                }

                if (isExpanded && documentReady) {
                    VerticalDivider()
                    TabletSidePanel(
                        controller = controller,
                        onExportPng = { idx -> controller.exportPageToPng(idx, onShare) },
                        modifier = Modifier.width(340.dp).fillMaxHeight(),
                    )
                }
            }

            // Compact pending annotations action bar above the dock
            AnimatedVisibility(
                visible = documentReady && controller.pendingAnnotations.isNotEmpty(),
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                val picked = controller.selectedAnnotation
                PendingAnnotationsBar(
                    count = controller.pendingAnnotations.size,
                    onDelete = if (picked != null) controller::deleteSelectedAnnotation else null,
                    onTurn = if (picked?.canTurn == true) controller::turnSelectedAnnotation else null,
                    isSaving = controller.saveState == PdfSaveState.SAVING,
                    isDark = isDark,
                    onUndo = { controller.undoLastAnnotation() },
                    onClear = { controller.clearPendingAnnotations() },
                    onSave = { controller.saveAnnotations() },
                )
            }

            // Integrated tabbed tools panel toggled by the bottom dock `Tools` button
            AnimatedVisibility(
                visible = documentReady && controller.showToolsPanel,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                PdfToolsPanel(
                    controller = controller,
                    isExpanded = isExpanded,
                    isDark = isDark,
                    canUnlockPermanent = canUnlockPermanent,
                    onSharePdf = { controller.showShareSheet = true },
                    onOpenQuickDrawer = { tab ->
                        controller.activeDrawerTab = tab
                        controller.showQuickDrawer = true
                    },
                    onPrint = printCurrentPdf,
                    onOpenPdfToImages = { controller.showPdfToImagesDialog = true },
                    onExportCurrentPng = { controller.exportPageToPng(controller.currentPageIndex, onShare) },
                    onExportAllPngZip = { controller.exportAllPagesToPngZip(onShare) },
                    onImagesToPdf = launchImagesToPdf,
                    onExtractText = { controller.openTextReader(controller.currentPageIndex) },
                    onOpenPagesSheet = {
                        if (isExpanded) controller.activeSideTab = PdfSideTab.PAGES
                        else controller.showOrganizerSheet = true
                    },
                    onOpenFormsSheet = {
                        if (isExpanded) controller.activeSideTab = PdfSideTab.FORM
                        else controller.showFormSheet = true
                    },
                )
            }

            // Bottom editor dock with `PdfRed` accent and integrated IME/navigation insets
            if (documentReady) {
                val selectMode: (PdfToolMode) -> Unit = { mode ->
                    if (mode == PdfToolMode.SIGNATURE && controller.savedSignaturePng == null) {
                        controller.showSignatureDialog = true
                    } else {
                        controller.toolMode = mode
                    }
                }
                EditorBottomDock(
                    toolsActive = controller.showToolsPanel,
                    onToggleTools = { controller.showToolsPanel = !controller.showToolsPanel },
                    accentColor = PdfRed,
                    onDismissKeyboard = if (controller.showSearchBar) {
                        { keyboardController?.hide() }
                    } else {
                        null
                    },
                ) {
                    EditorToolToggle(
                        icon = Icons.Rounded.PlayArrow,
                        label = "Play",
                        selected = false,
                        onClick = { reader.stop(); playing = true },
                        accentColor = PdfRed,
                    )
                    EditorToolToggle(
                        icon = Icons.Rounded.PanTool,
                        label = "View",
                        selected = controller.toolMode == PdfToolMode.VIEW,
                        onClick = { selectMode(PdfToolMode.VIEW) },
                        accentColor = PdfRed,
                    )
                    EditorToolToggle(
                        icon = Icons.Rounded.Highlight,
                        label = "Highlight",
                        selected = controller.toolMode == PdfToolMode.HIGHLIGHT,
                        onClick = { selectMode(PdfToolMode.HIGHLIGHT) },
                        accentColor = PdfRed,
                    )
                    EditorToolToggle(
                        icon = Icons.AutoMirrored.Rounded.StickyNote2,
                        label = "Note",
                        selected = controller.toolMode == PdfToolMode.TEXT_NOTE,
                        onClick = { selectMode(PdfToolMode.TEXT_NOTE) },
                        accentColor = PdfRed,
                    )
                    EditorToolToggle(
                        icon = Icons.Rounded.Draw,
                        label = "Draw",
                        selected = controller.toolMode == PdfToolMode.DRAW,
                        onClick = { selectMode(PdfToolMode.DRAW) },
                        accentColor = PdfRed,
                    )
                    EditorToolToggle(
                        icon = Icons.Rounded.Gesture,
                        label = "Sign",
                        selected = controller.toolMode == PdfToolMode.SIGNATURE,
                        onClick = {
                            if (controller.toolMode == PdfToolMode.SIGNATURE) {
                                controller.showSignatureDialog = true
                            } else {
                                selectMode(PdfToolMode.SIGNATURE)
                            }
                        },
                        accentColor = PdfRed,
                    )
                    EditorToolToggle(
                        icon = Icons.Rounded.DynamicForm,
                        label = if (controller.formFields.isNotEmpty()) "Form (${controller.formFields.size})" else "Form",
                        selected = controller.showFormSheet ||
                            (controller.showToolsPanel && controller.activeDockTab == PdfDockTab.FORMS) ||
                            (isExpanded && controller.activeSideTab == PdfSideTab.FORM),
                        onClick = {
                            if (isExpanded) controller.activeSideTab = PdfSideTab.FORM
                            else controller.showFormSheet = true
                        },
                        accentColor = PdfRed,
                    )
                    EditorToolToggle(
                        icon = Icons.Rounded.Layers,
                        label = "Pages",
                        selected = controller.showOrganizerSheet ||
                            (controller.showToolsPanel && controller.activeDockTab == PdfDockTab.PAGES) ||
                            (isExpanded && controller.activeSideTab == PdfSideTab.PAGES && !controller.showToolsPanel),
                        onClick = {
                            if (isExpanded) controller.activeSideTab = PdfSideTab.PAGES
                            else controller.showOrganizerSheet = true
                        },
                        accentColor = PdfRed,
                    )
                }
            }
        }

        // Quick File / View bottom drawer overlay matching reference viewer chrome
        AnimatedVisibility(
            visible = documentReady && controller.showQuickDrawer,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.48f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { controller.showQuickDrawer = false },
                    ),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateEnterExit(
                            enter = slideInVertically(initialOffsetY = { it / 2 }),
                            exit = slideOutVertically(targetOffsetY = { it / 2 }),
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        ),
                ) {
                    PdfQuickDrawer(
                        controller = controller,
                        isDark = isDark,
                        pageCount = pageCount,
                        canUnlockPermanent = canUnlockPermanent,
                        onShareOptions = {
                            controller.showQuickDrawer = false
                            controller.showShareSheet = true
                        },
                        onExportImages = {
                            controller.showQuickDrawer = false
                            controller.showPdfToImagesDialog = true
                        },
                        onExtractPages = {
                            controller.showQuickDrawer = false
                            controller.showExtractDialog = true
                        },
                        onMergePdfs = {
                            controller.showQuickDrawer = false
                            controller.showMergeDialog = true
                        },
                        onToggleEncryption = { enable ->
                            if (enable) {
                                controller.showQuickDrawer = false
                                controller.showProtectDialog = true
                            } else if (canUnlockPermanent) {
                                controller.showQuickDrawer = false
                                controller.removePasswordProtection()
                            } else {
                                controller.showStatus("Re-open this PDF with its password to remove encryption.")
                            }
                        },
                        onPrint = {
                            controller.showQuickDrawer = false
                            printCurrentPdf()
                        },
                        onFileInfo = {
                            controller.showQuickDrawer = false
                            controller.showMetadataDialog = true
                        },
                        onOpenPagesGrid = {
                            controller.showQuickDrawer = false
                            if (isExpanded) controller.activeSideTab = PdfSideTab.PAGES
                            else controller.showOrganizerSheet = true
                        },
                        onExtractText = {
                            controller.showQuickDrawer = false
                            controller.openTextReader(controller.currentPageIndex)
                        },
                        onJumpToPage = {
                            controller.showQuickDrawer = false
                            controller.showJumpDialog = true
                        },
                        onDismiss = { controller.showQuickDrawer = false },
                    )
                }
            }
        }

        // Open File Tabs overlay anchored at the top edge
        if (controller.showFileTabsOverlay) {
            FileTabsOverlay(
                tabs = fileTabItems,
                activeId = documentId,
                accentColor = PdfRed,
                onSelectTab = { id ->
                    controller.showFileTabsOverlay = false
                    if (id != documentId) OpenTabsRegistry.requestSwitch(id)
                },
                onCloseTab = { id ->
                    OpenTabsRegistry.closeTab(id)
                    if (id == documentId) {
                        controller.showFileTabsOverlay = false
                        onBack()
                    }
                },
                onHome = {
                    controller.showFileTabsOverlay = false
                    OpenTabsRegistry.requestGoHome()
                },
                onCreateNew = {
                    controller.showFileTabsOverlay = false
                    OpenTabsRegistry.requestCreateNew()
                },
                onDismiss = { controller.showFileTabsOverlay = false },
            )
        }
    }

    // ---- Dialogs & modal sheets --------------------------------------------------------------

    if (controller.showShareSheet) {
        ShareAsOptionsSheet(
            fileName = displayName,
            formatExtension = extension.ifBlank { "pdf" },
            onShareFile = {
                controller.showShareSheet = false
                onShare(file, "application/pdf")
            },
            onDismiss = { controller.showShareSheet = false },
            onExportImages = if (pageCount > 0) {
                {
                    controller.showShareSheet = false
                    controller.showPdfToImagesDialog = true
                }
            } else {
                null
            },
            onExportPdf = null,
            onExportAlternate = if (pageCount > 0) {
                {
                    controller.showShareSheet = false
                    controller.openTextReader(controller.currentPageIndex)
                }
            } else {
                null
            },
            alternateLabel = "Text only",
            onPrint = if (pageCount > 0) {
                {
                    controller.showShareSheet = false
                    printCurrentPdf()
                }
            } else {
                null
            },
        )
    }

    if (controller.needsPassword) {
        PasswordUnlockDialog(
            errorMessage = controller.passwordError,
            onUnlock = { controller.submitPassword(it) },
            onCancel = onBack,
        )
    }

    if (controller.showJumpDialog && pageCount > 0) {
        JumpToPageDialog(
            currentPage = controller.currentPageIndex,
            pageCount = pageCount,
            onJump = { controller.jumpToPage(it) },
            onDismiss = { controller.showJumpDialog = false },
        )
    }

    controller.pendingNoteAnchor?.let { anchor ->
        TextNoteDialog(
            pageNumber = anchor.pageIndex + 1,
            onConfirm = { text -> controller.addTextNote(anchor.pageIndex, anchor.anchor, text) },
            onDismiss = { controller.pendingNoteAnchor = null },
        )
    }

    if (controller.showSignatureDialog) {
        SignaturePadDialog(
            strokeColorArgb = controller.inkColorArgb,
            onSave = { controller.saveSignature(it) },
            onDismiss = { controller.showSignatureDialog = false },
        )
    }

    if (controller.showExtractDialog && pageCount > 0) {
        ExtractRangeDialog(
            pageCount = pageCount,
            onExtract = { controller.extractRange(it) },
            onDismiss = { controller.showExtractDialog = false },
        )
    }

    if (controller.showSplitDialog && pageCount > 0) {
        SplitPdfDialog(
            pageCount = pageCount,
            onSplitSingle = { controller.splitSinglePages() },
            onSplitGroups = { controller.splitByRanges(it) },
            onDismiss = { controller.showSplitDialog = false },
        )
    }

    if (controller.showProtectDialog) {
        ProtectPdfDialog(
            onProtect = { controller.protectWithPassword(it) },
            onDismiss = { controller.showProtectDialog = false },
        )
    }

    if (controller.showMergeDialog) {
        MergeWorkspaceDialog(
            availablePdfs = mergeCandidates,
            onMerge = { docs ->
                val files = docs.map { store.fileFor(it.fileName) }
                controller.mergeWithWorkspaceFiles(files)
            },
            onDismiss = { controller.showMergeDialog = false },
        )
    }

    if (controller.showPdfToImagesDialog) {
        PdfToImagesDialog(
            currentPageNumber = controller.currentPageIndex + 1,
            pageCount = pageCount,
            isExporting = controller.isExporting,
            onExportCurrentPage = {
                controller.showPdfToImagesDialog = false
                controller.exportPageToPng(controller.currentPageIndex, onShare)
            },
            onExportAllPagesZip = {
                controller.showPdfToImagesDialog = false
                controller.exportAllPagesToPngZip(onShare)
            },
            onDismiss = { controller.showPdfToImagesDialog = false },
        )
    }

    if (controller.showMetadataDialog) {
        PdfMetadataDialog(
            displayName = displayName,
            extension = extension,
            metadata = controller.metadata,
            pageCount = pageCount,
            fileSizeBytes = file.length(),
            isEncrypted = controller.isEncryptedDocument,
            formFieldCount = controller.formFields.size,
            onDismiss = { controller.showMetadataDialog = false },
        )
    }

    if (controller.showOrganizerSheet) {
        ModalBottomSheet(
            onDismissRequest = { controller.showOrganizerSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            PageOrganizerPanel(
                pages = controller.pages,
                currentPageIndex = controller.currentPageIndex,
                isEncrypted = controller.isEncryptedDocument,
                hasActivePassword = !controller.activePassword.isNullOrEmpty(),
                onJump = {
                    controller.jumpToPage(it)
                    controller.showOrganizerSheet = false
                },
                onRotate = { idx, cw -> controller.rotatePage(idx, cw) },
                onDelete = { idx -> controller.deletePage(idx) },
                onMove = { from, to -> controller.movePage(from, to) },
                onExtract = {
                    controller.showOrganizerSheet = false
                    controller.showExtractDialog = true
                },
                onSplit = {
                    controller.showOrganizerSheet = false
                    controller.showSplitDialog = true
                },
                onMerge = {
                    controller.showOrganizerSheet = false
                    controller.showMergeDialog = true
                },
                onProtect = {
                    controller.showOrganizerSheet = false
                    controller.showProtectDialog = true
                },
                onUnlockPermanent = {
                    controller.showOrganizerSheet = false
                    controller.removePasswordProtection()
                },
                onExportPng = { idx ->
                    controller.showOrganizerSheet = false
                    controller.exportPageToPng(idx, onShare)
                },
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    if (controller.showFormSheet) {
        ModalBottomSheet(
            onDismissRequest = { controller.showFormSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            AcroFormPanel(
                fields = controller.formFields,
                isLoading = controller.isLoadingForms,
                onSave = { textUpdates, checkUpdates -> controller.saveFormFields(textUpdates, checkUpdates) },
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    if (controller.showTextReaderSheet && pageCount > 0) {
        ModalBottomSheet(
            onDismissRequest = { controller.showTextReaderSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            ExtractTextReaderPanel(
                pageIndex = controller.extractedTextPageIndex,
                pageCount = pageCount,
                text = controller.extractedText,
                isLoading = controller.isExtractingText,
                errorMessage = controller.extractedTextError,
                onPrevPage = { controller.loadExtractedText(controller.extractedTextPageIndex - 1) },
                onNextPage = { controller.loadExtractedText(controller.extractedTextPageIndex + 1) },
                onCopy = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("PDF Page Text", controller.extractedText))
                    controller.showStatus("Copied page ${controller.extractedTextPageIndex + 1} text.")
                },
                onShareText = { controller.shareExtractedText(onShare) },
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PdfTopBar(
    title: String,
    subtitle: String,
    isDark: Boolean,
    isSaving: Boolean,
    isDirty: Boolean,
    searchActive: Boolean,
    canUndo: Boolean,
    tabCount: Int,
    overflowExpanded: Boolean,
    canRotateAndOrganize: Boolean,
    canUnlockPermanent: Boolean,
    onBack: () -> Unit,
    onSearchClick: () -> Unit,
    onUndo: () -> Unit,
    onPagesGrid: () -> Unit,
    onOpenTabs: () -> Unit,
    onShare: () -> Unit,
    onToggleOverflow: () -> Unit,
    onDismissOverflow: () -> Unit,
    onOpenQuickDrawer: () -> Unit,
    onRotateCw: () -> Unit,
    onRotateCcw: () -> Unit,
    onOpenPages: () -> Unit,
    onExtract: () -> Unit,
    onSplit: () -> Unit,
    onMerge: () -> Unit,
    onProtect: () -> Unit,
    onUnlock: () -> Unit,
    onPdfToImages: () -> Unit,
    onImagesToPdf: () -> Unit,
    onReadAloud: () -> Unit,
    reading: Boolean,
    onExtractText: () -> Unit,
    onPrint: () -> Unit,
    onDocumentInfo: () -> Unit,
    onJumpToPage: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val barColor = if (isDark) PdfDarkBar else cs.surface
    val fgColor = cs.onSurface
    val subColor = cs.onSurfaceVariant
    val dividerColor = cs.outlineVariant

    Surface(color = barColor, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KiteIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    description = "Back",
                    onClick = onBack,
                    tint = fgColor,
                    modifier = Modifier.size(34.dp),
                )
                Spacer(Modifier.width(2.dp))
                Column(Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = fgColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        EditorSaveDot(isSaving = isSaving, isDirty = isDirty)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = subColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                KiteIconButton(
                    icon = Icons.Rounded.Search,
                    description = "Search PDF",
                    onClick = onSearchClick,
                    tint = if (searchActive) PdfRed else fgColor,
                    modifier = Modifier.size(34.dp),
                )
                if (canUndo) {
                    KiteIconButton(
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        description = "Undo annotation",
                        onClick = onUndo,
                        tint = fgColor,
                        modifier = Modifier.size(32.dp),
                    )
                }
                KiteIconButton(
                    icon = Icons.Rounded.GridView,
                    description = "Pages overview",
                    onClick = onPagesGrid,
                    tint = fgColor,
                    enabled = canRotateAndOrganize,
                    modifier = Modifier.size(34.dp),
                )
                EditorTabCountIcon(
                    count = tabCount,
                    onClick = onOpenTabs,
                    modifier = Modifier.size(34.dp),
                    tint = fgColor,
                )
                KiteIconButton(
                    icon = Icons.Rounded.Share,
                    description = "Share PDF",
                    onClick = onShare,
                    tint = fgColor,
                    modifier = Modifier.size(34.dp),
                )
                Box {
                    KiteIconButton(
                        icon = Icons.Rounded.MoreVert,
                        description = "More options",
                        onClick = onToggleOverflow,
                        tint = fgColor,
                        modifier = Modifier.size(34.dp),
                    )
                    DropdownMenu(
                        expanded = overflowExpanded,
                        onDismissRequest = onDismissOverflow,
                    ) {
                        OverflowMenuItem("File and view", Icons.Rounded.Tune, enabled = canRotateAndOrganize, onClick = onOpenQuickDrawer)
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        OverflowMenuItem("Rotate right", Icons.AutoMirrored.Rounded.RotateRight, enabled = canRotateAndOrganize, onClick = onRotateCw)
                        OverflowMenuItem("Rotate left", Icons.AutoMirrored.Rounded.RotateLeft, enabled = canRotateAndOrganize, onClick = onRotateCcw)
                        OverflowMenuItem("Pages", Icons.Rounded.Layers, enabled = canRotateAndOrganize, onClick = onOpenPages)
                        OverflowMenuItem("Extract", Icons.Rounded.ContentCut, enabled = canRotateAndOrganize, onClick = onExtract)
                        OverflowMenuItem("Split", Icons.AutoMirrored.Rounded.CallSplit, enabled = canRotateAndOrganize, onClick = onSplit)
                        OverflowMenuItem("Merge", Icons.AutoMirrored.Rounded.CallMerge, enabled = canRotateAndOrganize, onClick = onMerge)
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        OverflowMenuItem("Protect", Icons.Rounded.Lock, enabled = canRotateAndOrganize, onClick = onProtect)
                        OverflowMenuItem("Unlock", Icons.Rounded.LockOpen, enabled = canUnlockPermanent, onClick = onUnlock)
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        OverflowMenuItem("PDF to pictures", Icons.Rounded.Image, enabled = canRotateAndOrganize, onClick = onPdfToImages)
                        OverflowMenuItem("Photos to PDF", Icons.Rounded.AddPhotoAlternate, enabled = true, onClick = onImagesToPdf)
                        OverflowMenuItem(if (reading) "Stop reading" else "Read aloud", Icons.AutoMirrored.Rounded.VolumeUp, enabled = canRotateAndOrganize, onClick = onReadAloud)
                        OverflowMenuItem("Copy text", Icons.AutoMirrored.Rounded.TextSnippet, enabled = canRotateAndOrganize, onClick = onExtractText)
                        OverflowMenuItem("Print", Icons.Rounded.Print, enabled = canRotateAndOrganize, onClick = onPrint)
                        HorizontalDivider(Modifier.padding(vertical = 4.dp))
                        OverflowMenuItem("Details", Icons.Rounded.Info, enabled = true, onClick = onDocumentInfo)
                        OverflowMenuItem("Go to page", Icons.Rounded.FindInPage, enabled = canRotateAndOrganize, onClick = onJumpToPage)
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
        }
    }
}

@Composable
private fun PdfQuickDrawer(
    controller: PdfEditorController,
    isDark: Boolean,
    pageCount: Int,
    canUnlockPermanent: Boolean,
    onShareOptions: () -> Unit,
    onExportImages: () -> Unit,
    onExtractPages: () -> Unit,
    onMergePdfs: () -> Unit,
    onToggleEncryption: (Boolean) -> Unit,
    onPrint: () -> Unit,
    onFileInfo: () -> Unit,
    onOpenPagesGrid: () -> Unit,
    onExtractText: () -> Unit,
    onJumpToPage: () -> Unit,
    onDismiss: () -> Unit,
) {
    val hasPending = controller.pendingAnnotations.isNotEmpty()
    val isSaving = controller.saveState == PdfSaveState.SAVING
    val drawerBg = MaterialTheme.colorScheme.surface
    val drawerFg = MaterialTheme.colorScheme.onSurface
    val mutedFg = MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        color = drawerBg,
        contentColor = drawerFg,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            EditorDrawerTabHeader(
                tabs = PdfDrawerTab.entries.map { it.label },
                selectedIndex = controller.activeDrawerTab.ordinal,
                onSelect = { controller.activeDrawerTab = PdfDrawerTab.entries[it] },
                onCollapse = onDismiss,
                accentColor = PdfRed,
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                when (controller.activeDrawerTab) {
                    PdfDrawerTab.FILE -> {
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.Save,
                            label = if (isSaving) "Saving…" else "Save",
                            onClick = {
                                onDismiss()
                                controller.saveAnnotations()
                            },
                            enabled = hasPending && !isSaving,
                            trailingText = if (hasPending) "${controller.pendingAnnotations.size} unsaved" else "Up to date",
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.Share,
                            label = "Share",
                            onClick = onShareOptions,
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.Image,
                            label = "Save as pictures",
                            onClick = onExportImages,
                            enabled = pageCount > 0,
                            trailingText = if (pageCount > 1) "PNG / ZIP" else "PNG",
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.ContentCut,
                            label = "Extract pages",
                            onClick = onExtractPages,
                            enabled = pageCount > 0,
                        )
                        EditorSheetMenuRow(
                            icon = Icons.AutoMirrored.Rounded.CallMerge,
                            label = "Merge PDFs",
                            onClick = onMergePdfs,
                            enabled = pageCount > 0,
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.Lock,
                            label = "Password",
                            onClick = { onToggleEncryption(!controller.isEncryptedDocument) },
                            trailingContent = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = when {
                                            !controller.isEncryptedDocument -> "Off"
                                            canUnlockPermanent -> "Unlocked"
                                            else -> "On"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = mutedFg,
                                    )
                                    Switch(
                                        checked = controller.isEncryptedDocument,
                                        onCheckedChange = onToggleEncryption,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = onTone(PdfRed),
                                            checkedTrackColor = PdfRed,
                                        ),
                                    )
                                }
                            },
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.Print,
                            label = "Print",
                            onClick = onPrint,
                            enabled = pageCount > 0,
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.Info,
                            label = "Details",
                            onClick = onFileInfo,
                            trailingText = if (pageCount > 0) "$pageCount p." else null,
                        )
                    }
                    PdfDrawerTab.VIEW -> {
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.GridView,
                            label = "Arrange pages",
                            onClick = onOpenPagesGrid,
                            enabled = pageCount > 0,
                        )
                        EditorSheetMenuRow(
                            icon = Icons.AutoMirrored.Rounded.TextSnippet,
                            label = "Copy text",
                            onClick = onExtractText,
                            enabled = pageCount > 0,
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.FindInPage,
                            label = "Go to page",
                            onClick = onJumpToPage,
                            enabled = pageCount > 0,
                            trailingText = if (pageCount > 0) "${controller.currentPageIndex + 1} / $pageCount" else null,
                        )
                        Spacer(Modifier.height(6.dp))
                        ReadingSettingsPanel(
                            brightness = controller.readingBrightness,
                            onBrightnessChange = { controller.readingBrightness = it },
                            keepScreenOn = controller.keepScreenOn,
                            onKeepScreenOnChange = { controller.keepScreenOn = it },
                            accentColor = PdfRed,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                }
                EditorSheetFooter()
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun OverflowMenuItem(
    text: String,
    icon: ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp)) },
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
private fun PendingAnnotationsBar(
    count: Int,
    onDelete: (() -> Unit)?,
    onTurn: (() -> Unit)?,
    isSaving: Boolean,
    isDark: Boolean,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onSave: () -> Unit,
) {
    val bg = PdfRedSoft
    Surface(color = bg, modifier = Modifier.fillMaxWidth()) {
        Column {
            HorizontalDivider(thickness = 0.5.dp, color = PdfRed.copy(alpha = 0.25f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    if (onDelete != null) "Drag to move" else "$count not saved yet",
                    style = MaterialTheme.typography.labelMedium,
                    color = PdfRed,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (onTurn != null) KiteIconButton(Icons.AutoMirrored.Rounded.RotateRight, "Turn 90°", onTurn)
                if (onDelete != null) KiteIconButton(Icons.Rounded.DeleteOutline, "Delete", onDelete)
                TextButton(
                    onClick = onUndo,
                    enabled = !isSaving,
                ) {
                    Text("Undo", style = MaterialTheme.typography.labelMedium, color = PdfRed)
                }
                if (onDelete == null) TextButton(
                    onClick = onClear,
                    enabled = !isSaving,
                ) {
                    Text("Clear", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                KiteButton(
                    text = if (isSaving) "Saving…" else "Save",
                    onClick = onSave,
                    icon = Icons.Rounded.Save,
                    container = PdfRed,
                    content = Color.White,
                    enabled = !isSaving,
                    compact = true,
                )
            }
        }
    }
}

@Composable
private fun SearchBarStrip(
    query: String,
    isSearching: Boolean,
    hitCount: Int,
    activeIndex: Int,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(color = cs.surface, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = cs.surfaceVariant.copy(alpha = 0.75f),
                    border = BorderStroke(0.5.dp, cs.outlineVariant),
                    modifier = Modifier.weight(1f).height(38.dp),
                ) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    "Search text in PDF…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = onQueryChange,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = cs.onSurface),
                                cursorBrush = SolidColor(PdfRed),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (query.isNotEmpty()) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Clear query",
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onQueryChange("") },
                            )
                        }
                    }
                }
                if (isSearching) {
                    CircularProgressIndicator(
                        modifier = Modifier.padding(horizontal = 6.dp).size(18.dp),
                        strokeWidth = 2.dp,
                        color = PdfRed,
                    )
                } else {
                    if (query.isNotBlank()) {
                        Text(
                            if (hitCount > 0) "${activeIndex + 1}/$hitCount" else "0",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hitCount > 0) cs.onSurface else cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    KiteIconButton(Icons.Rounded.KeyboardArrowUp, "Previous match", onPrev, enabled = hitCount > 0, modifier = Modifier.size(34.dp))
                    KiteIconButton(Icons.Rounded.KeyboardArrowDown, "Next match", onNext, enabled = hitCount > 0, modifier = Modifier.size(34.dp))
                }
                KiteIconButton(Icons.Rounded.Close, "Close search", onClose, modifier = Modifier.size(34.dp))
            }
            HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant)
        }
    }
}

@Composable
private fun PdfToolsPanel(
    controller: PdfEditorController,
    isExpanded: Boolean,
    isDark: Boolean,
    canUnlockPermanent: Boolean,
    onSharePdf: () -> Unit,
    onOpenQuickDrawer: (PdfDrawerTab) -> Unit,
    onPrint: () -> Unit,
    onOpenPdfToImages: () -> Unit,
    onExportCurrentPng: () -> Unit,
    onExportAllPngZip: () -> Unit,
    onImagesToPdf: () -> Unit,
    onExtractText: () -> Unit,
    onOpenPagesSheet: () -> Unit,
    onOpenFormsSheet: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val tabs = remember { PdfDockTab.entries.map { it.label } }
    val pageCount = controller.pages.size
    val currentIdx = controller.currentPageIndex

    Surface(color = cs.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant)
            EditorToolTabBar(
                tabs = tabs,
                selectedIndex = controller.activeDockTab.ordinal,
                onSelect = { controller.activeDockTab = PdfDockTab.entries[it] },
                accentColor = PdfRed,
            )
            when (controller.activeDockTab) {
                PdfDockTab.ANNOTATE -> {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            EditorToolToggle(Icons.Rounded.PanTool, "Pan", controller.toolMode == PdfToolMode.VIEW, { controller.toolMode = PdfToolMode.VIEW }, PdfRed)
                            EditorToolToggle(Icons.Rounded.Highlight, "Highlight", controller.toolMode == PdfToolMode.HIGHLIGHT, { controller.toolMode = PdfToolMode.HIGHLIGHT }, PdfRed)
                            EditorToolToggle(Icons.AutoMirrored.Rounded.StickyNote2, "Note", controller.toolMode == PdfToolMode.TEXT_NOTE, { controller.toolMode = PdfToolMode.TEXT_NOTE }, PdfRed)
                            EditorToolToggle(Icons.Rounded.Draw, "Draw", controller.toolMode == PdfToolMode.DRAW, { controller.toolMode = PdfToolMode.DRAW }, PdfRed)
                            EditorToolToggle(
                                icon = Icons.Rounded.Gesture,
                                label = "Sign",
                                selected = controller.toolMode == PdfToolMode.SIGNATURE,
                                onClick = {
                                    if (controller.savedSignaturePng == null) controller.showSignatureDialog = true
                                    else controller.toolMode = PdfToolMode.SIGNATURE
                                },
                                accentColor = PdfRed,
                            )
                            EditorToolToggle(
                                icon = Icons.Rounded.Gesture,
                                label = "New signature",
                                selected = false,
                                onClick = { controller.showSignatureDialog = true },
                                accentColor = PdfRed,
                            )
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("Highlight", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            HighlightSwatches.forEach { colorArgb ->
                                ColorSwatchDot(
                                    color = Color(colorArgb),
                                    selected = controller.highlightColorArgb == colorArgb,
                                    onClick = { controller.highlightColorArgb = colorArgb },
                                )
                            }
                            Box(Modifier.width(1.dp).height(18.dp).background(cs.outlineVariant))
                            Text("Ink", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            InkSwatches.forEach { colorArgb ->
                                ColorSwatchDot(
                                    color = Color(colorArgb),
                                    selected = controller.inkColorArgb == colorArgb,
                                    onClick = { controller.inkColorArgb = colorArgb },
                                )
                            }
                        }
                    }
                }
                PdfDockTab.PAGES -> {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = PdfRedSoft,
                            ) {
                                Text(
                                    "Page ${currentIdx + 1} / $pageCount",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PdfRed,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                )
                            }
                            EditorToolToggle(Icons.AutoMirrored.Rounded.RotateLeft, "-90°", false, { controller.rotatePage(currentIdx, false) }, PdfRed, enabled = pageCount > 0)
                            EditorToolToggle(Icons.AutoMirrored.Rounded.RotateRight, "+90°", false, { controller.rotatePage(currentIdx, true) }, PdfRed, enabled = pageCount > 0)
                            EditorToolToggle(Icons.Rounded.KeyboardArrowUp, "Up", false, { controller.movePage(currentIdx, currentIdx - 1) }, PdfRed, enabled = currentIdx > 0)
                            EditorToolToggle(Icons.Rounded.KeyboardArrowDown, "Down", false, { controller.movePage(currentIdx, currentIdx + 1) }, PdfRed, enabled = currentIdx < pageCount - 1)
                            EditorToolToggle(Icons.Rounded.Delete, "Delete", false, { controller.deletePage(currentIdx) }, PdfRed, enabled = pageCount > 1)
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            KiteChip("Arrange pages", onClick = onOpenPagesSheet)
                            KiteChip("Jump", onClick = { controller.showJumpDialog = true })
                            KiteChip("Extract", onClick = { controller.showExtractDialog = true })
                            KiteChip("Split", onClick = { controller.showSplitDialog = true })
                            KiteChip("Merge", onClick = { controller.showMergeDialog = true })
                        }
                    }
                }
                PdfDockTab.FORMS -> {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val statusText = when {
                            controller.isLoadingForms -> "Scanning AcroForm fields…"
                            controller.formFields.isEmpty() -> "No fillable AcroForm fields found in this PDF."
                            else -> "${controller.formFields.size} fillable field(s): " +
                                controller.formFields.take(3).joinToString(", ") { it.label } +
                                if (controller.formFields.size > 3) "…" else ""
                        }
                        Text(
                            statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            KiteButton(
                                text = if (isExpanded) "Open form panel" else "Fill form fields",
                                onClick = onOpenFormsSheet,
                                icon = Icons.Rounded.DynamicForm,
                                container = PdfRed,
                                content = Color.White,
                                compact = true,
                            )
                            KiteChip("Reload", onClick = { controller.loadForms() })
                            KiteChip("Place signature", onClick = {
                                if (controller.savedSignaturePng == null) controller.showSignatureDialog = true
                                else controller.toolMode = PdfToolMode.SIGNATURE
                            })
                        }
                    }
                }
                PdfDockTab.EXPORT -> {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            EditorToolToggle(Icons.Rounded.Share, "Share", false, onSharePdf, PdfRed)
                            EditorToolToggle(Icons.Rounded.Print, "Print", false, onPrint, PdfRed, enabled = pageCount > 0)
                            EditorToolToggle(Icons.AutoMirrored.Rounded.TextSnippet, "Text", false, onExtractText, PdfRed, enabled = pageCount > 0)
                            EditorToolToggle(Icons.Rounded.Image, "Page PNG", false, onExportCurrentPng, PdfRed, enabled = pageCount > 0 && !controller.isExporting)
                            EditorToolToggle(Icons.Rounded.Collections, "All PNGs", false, if (pageCount > 1) onExportAllPngZip else onOpenPdfToImages, PdfRed, enabled = pageCount > 0 && !controller.isExporting)
                            EditorToolToggle(Icons.Rounded.AddPhotoAlternate, "Img → PDF", false, onImagesToPdf, PdfRed, enabled = !controller.isExporting)
                            EditorToolToggle(Icons.Rounded.Tune, "Menu", false, { onOpenQuickDrawer(PdfDrawerTab.FILE) }, PdfRed)
                            EditorToolToggle(Icons.Rounded.Info, "Info", false, { controller.showMetadataDialog = true }, PdfRed)
                        }
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            KiteChip("Extract", onClick = { controller.showExtractDialog = true })
                            KiteChip("Split", onClick = { controller.showSplitDialog = true })
                            KiteChip("Merge", onClick = { controller.showMergeDialog = true })
                            KiteChip("Protect", onClick = { controller.showProtectDialog = true })
                            if (canUnlockPermanent) {
                                KiteChip("Unlock", onClick = { controller.removePasswordProtection() })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorSwatchDot(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) PdfRed else MaterialTheme.colorScheme.outlineVariant,
                shape = CircleShape,
            )
            .padding(if (selected) 3.dp else 0.dp)
            .clip(CircleShape)
            .background(color)
            .clickable(onClick = onClick),
    )
}

@Composable
private fun TabletSidePanel(
    controller: PdfEditorController,
    onExportPng: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            EditorToolTabBar(
                tabs = PdfSideTab.entries.map { it.label },
                selectedIndex = controller.activeSideTab.ordinal,
                onSelect = { controller.activeSideTab = PdfSideTab.entries[it] },
                accentColor = PdfRed,
            )
            when (controller.activeSideTab) {
                PdfSideTab.PAGES -> PageOrganizerPanel(
                    pages = controller.pages,
                    currentPageIndex = controller.currentPageIndex,
                    isEncrypted = controller.isEncryptedDocument,
                    hasActivePassword = !controller.activePassword.isNullOrEmpty(),
                    onJump = { controller.jumpToPage(it) },
                    onRotate = { idx, cw -> controller.rotatePage(idx, cw) },
                    onDelete = { idx -> controller.deletePage(idx) },
                    onMove = { from, to -> controller.movePage(from, to) },
                    onExtract = { controller.showExtractDialog = true },
                    onSplit = { controller.showSplitDialog = true },
                    onMerge = { controller.showMergeDialog = true },
                    onProtect = { controller.showProtectDialog = true },
                    onUnlockPermanent = { controller.removePasswordProtection() },
                    onExportPng = onExportPng,
                    modifier = Modifier.weight(1f),
                )
                PdfSideTab.SEARCH -> SearchHitsPanel(
                    query = controller.searchQuery,
                    isSearching = controller.isSearching,
                    hits = controller.searchHits,
                    activeIndex = controller.activeHitIndex,
                    onQueryChange = { controller.searchQuery = it },
                    onSearch = { controller.runSearch(controller.searchQuery) },
                    onSelectHit = { _, hit ->
                        controller.jumpToPage(hit.pageIndex + 1)
                    },
                    modifier = Modifier.weight(1f),
                )
                PdfSideTab.FORM -> AcroFormPanel(
                    fields = controller.formFields,
                    isLoading = controller.isLoadingForms,
                    onSave = { textUpdates, checkUpdates -> controller.saveFormFields(textUpdates, checkUpdates) },
                    modifier = Modifier.weight(1f),
                )
                PdfSideTab.NOTES -> MarkupSummaryPanel(
                    pendingCount = controller.pendingAnnotations.size,
                    highlightColorArgb = controller.highlightColorArgb,
                    inkColorArgb = controller.inkColorArgb,
                    onUndo = { controller.undoLastAnnotation() },
                    onClear = { controller.clearPendingAnnotations() },
                    onSave = { controller.saveAnnotations() },
                    onHighlightColor = { controller.highlightColorArgb = it },
                    onInkColor = { controller.inkColorArgb = it },
                    onNewSignature = { controller.showSignatureDialog = true },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SearchHitsPanel(
    query: String,
    isSearching: Boolean,
    hits: List<PdfSearchHit>,
    activeIndex: Int,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onSelectHit: (Int, PdfSearchHit) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val activeBg = PdfRedSoft

    Column(modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                label = { Text("Search text") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                modifier = Modifier.weight(1f),
            )
            KiteButton("Find", onClick = onSearch, container = PdfRed, content = Color.White, compact = true)
        }
        if (isSearching) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = PdfRed)
        } else if (hits.isEmpty()) {
            Text(
                if (query.isBlank()) "Enter a keyword to search every page." else "No matches found.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text("${hits.size} match(es)", style = MaterialTheme.typography.labelMedium)
            LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(hits) { index, hit ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (index == activeIndex) activeBg else MaterialTheme.colorScheme.background,
                        border = if (index == activeIndex) BorderStroke(1.dp, PdfRed) else null,
                        modifier = Modifier.fillMaxWidth().clickable { onSelectHit(index, hit) },
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                "Page ${hit.pageIndex + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (index == activeIndex) PdfRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val annotated = buildAnnotatedString {
                                append(hit.snippet)
                                val start = hit.matchStartInSnippet.coerceIn(0, hit.snippet.length)
                                val end = (start + hit.matchLength).coerceIn(start, hit.snippet.length)
                                addStyle(SpanStyle(fontWeight = FontWeight.Bold, background = Color(0xFFFFD66B), color = Ink), start, end)
                            }
                            Text(annotated, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkupSummaryPanel(
    pendingCount: Int,
    highlightColorArgb: Int,
    inkColorArgb: Int,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onSave: () -> Unit,
    onHighlightColor: (Int) -> Unit,
    onInkColor: (Int) -> Unit,
    onNewSignature: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Markup tools", style = MaterialTheme.typography.titleSmall)
        Text("Highlight color", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HighlightSwatches.forEach { colorArgb ->
                ColorSwatchDot(Color(colorArgb), highlightColorArgb == colorArgb) { onHighlightColor(colorArgb) }
            }
        }
        Text("Ink color", style = MaterialTheme.typography.labelMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            InkSwatches.forEach { colorArgb ->
                ColorSwatchDot(Color(colorArgb), inkColorArgb == colorArgb) { onInkColor(colorArgb) }
            }
        }
        KiteButton(
            "Draw new signature",
            onClick = onNewSignature,
            container = MaterialTheme.colorScheme.surfaceVariant,
            content = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.fillMaxWidth(),
            compact = true,
        )
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("$pendingCount unsaved annotation(s)", style = MaterialTheme.typography.bodySmall)
            if (pendingCount > 0) KiteBadge("$pendingCount", color = PdfRedSoft, contentColor = PdfRed)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KiteChip("Undo", onClick = if (pendingCount > 0) onUndo else null)
            KiteChip("Clear", onClick = if (pendingCount > 0) onClear else null)
        }
        KiteButton(
            "Commit annotations",
            onClick = onSave,
            container = PdfRed,
            content = Color.White,
            enabled = pendingCount > 0,
            modifier = Modifier.fillMaxWidth(),
            compact = true,
        )
    }
}
