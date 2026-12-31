package com.kiteoffice.feature.word

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Mutex
import androidx.compose.runtime.produceState
import androidx.compose.material.icons.rounded.PlayArrow
import com.kiteoffice.core.design.PlayPages
import com.kiteoffice.core.design.ReadAloud
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.zIndex
import com.kiteoffice.core.design.onTone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.rounded.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.DocumentRepository
import com.kiteoffice.core.design.ApplyWindowReadingSettings
import com.kiteoffice.core.design.DocInk
import com.kiteoffice.core.design.EditorBottomDock
import com.kiteoffice.core.design.EditorDrawerTabHeader
import com.kiteoffice.core.design.EditorReadBottomBar
import com.kiteoffice.core.design.EditorReadTopBar
import com.kiteoffice.core.design.EditorSaveDot
import com.kiteoffice.core.design.EditorSheetFooter
import com.kiteoffice.core.design.EditorSheetMenuRow
import com.kiteoffice.core.design.EditorTabCountIcon
import com.kiteoffice.core.design.EditorToolToggle
import com.kiteoffice.core.design.FileTabItem
import com.kiteoffice.core.design.FileTabsOverlay
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteChip
import com.kiteoffice.core.design.KiteType
import com.kiteoffice.core.design.ReadingSettingsPanel
import com.kiteoffice.core.design.ShareAsOptionsSheet
import com.kiteoffice.core.storage.OpenTabEntry
import com.kiteoffice.core.storage.OpenTabsRegistry
import com.kiteoffice.core.storage.WorkspaceStore
import com.kiteoffice.engine.office.BlockAlignment
import com.kiteoffice.engine.office.BlockStyle
import com.kiteoffice.engine.office.WordBlock
import com.kiteoffice.engine.office.WordTable
import kotlinx.coroutines.launch
import java.io.File

private sealed interface WordCanvasItem {
    val key: String
    val pageNumber: Int

    data class PageHeader(override val pageNumber: Int, val isFirstPage: Boolean) : WordCanvasItem {
        override val key: String = "page-header-$pageNumber"
    }

    data class BlockRow(
        val blockIndex: Int,
        val block: WordBlock,
        val label: String?,
        override val pageNumber: Int,
    ) : WordCanvasItem {
        override val key: String = block.id
    }

    data class TableRow(
        val blockIndex: Int,
        val block: WordBlock,
        val table: WordTable,
        override val pageNumber: Int,
    ) : WordCanvasItem {
        override val key: String = "tbl-${block.id}"
    }

    data class PageFooter(
        override val pageNumber: Int,
        val totalPages: Int,
        val isLastPage: Boolean,
        val breakBlockId: String?,
    ) : WordCanvasItem {
        override val key: String = "page-footer-$pageNumber"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordEditorScreen(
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
    val focusManager = LocalFocusManager.current

    val state = remember(file.absolutePath, documentId) {
        WordEditorState(context, documentId, displayName, extension, file, store, repository, scope)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    var isReadMode by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    if (playing) {
        val document = state.document
        val pages by produceState<WordPrintHelper.Pages?>(null, document) {
            value = withContext(Dispatchers.Default) { WordPrintHelper.pages(document, state.effectiveHeaderText, state.effectiveFooterText, state.showPageNumbers, state.meta.lineSpacing.multiplier, state.meta.pageBreakIds, WordPrintHelper.Cache()) }
        }
        pages?.let { laid ->
            // Pages share their picture cache, so they are drawn one at a time.
            val drawing = remember(laid) { Mutex() }
            PlayPages(
                count = laid.count,
                start = 0,
                render = { page, width ->
                    drawing.withLock {
                        withContext(Dispatchers.Default) {
                            val k = width.toFloat() / laid.width
                            android.graphics.Bitmap.createBitmap(width, (laid.height * k).toInt(), android.graphics.Bitmap.Config.ARGB_8888).also { bitmap ->
                                val canvas = android.graphics.Canvas(bitmap)
                                canvas.drawColor(android.graphics.Color.WHITE)
                                canvas.scale(k, k)
                                laid.draw(canvas, page)
                            }
                        }
                    }
                },
                textOf = { page -> val on = laid.blocksOn(page).toSet(); document.blocks.filter { it.id in on }.joinToString("\n") { it.text } },
                onDismiss = { playing = false },
            )
        }
    }
    var showFindBar by remember { mutableStateOf(false) }
    var showReplaceRow by remember { mutableStateOf(true) }
    var toolsExpanded by remember { mutableStateOf(false) }
    var sidePanelExpanded by remember { mutableStateOf(true) }
    var selectedToolTab by remember { mutableStateOf(WordToolTab.HOME) }
    var showQuickColors by remember { mutableStateOf(false) }

    var showOverflow by remember { mutableStateOf(false) }
    var showPageSetup by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showRecovery by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }
    var showShareAsSheet by remember { mutableStateOf(false) }
    var showFileTabsOverlay by remember { mutableStateOf(false) }
    var showReadToolsDrawer by remember { mutableStateOf(false) }
    var readDrawerTab by remember { mutableStateOf(0) }
    var showOutlineSheet by remember { mutableStateOf(false) }
    var showFileInfo by remember { mutableStateOf(false) }
    var pendingExportExt by remember { mutableStateOf("docx") }

    var readingBrightness by remember { mutableStateOf<Float?>(null) }
    var keepScreenOn by remember { mutableStateOf(false) }
    ApplyWindowReadingSettings(brightness = readingBrightness, keepScreenOn = keepScreenOn)

    val openTabs by OpenTabsRegistry.tabs.collectAsState()
    val activeTabId by OpenTabsRegistry.activeId.collectAsState()

    val safExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        if (uri != null) state.exportToUri(pendingExportExt, uri)
    }

    val pickPictures = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { state.insertPictures(it) }
    val replacePicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> state.selectedBlockId?.let { id -> uri?.let { state.replacePicture(id, it) } } }
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    SideEffect { state.keyboardOpen = imeOpen }
    val reader = remember { ReadAloud(context) }
    DisposableEffect(reader) { onDispose { reader.close() } }

    LaunchedEffect(state) { state.load() }
    LaunchedEffect(state) { state.keepCounting() }
    // In the desktop view: the paragraph that a search, the outline or the like leads to.
    var pageTarget by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(documentId, file.absolutePath) {
        OpenTabsRegistry.openTab(
            OpenTabEntry(
                id = documentId,
                displayName = state.currentTitle,
                extension = state.normalizedExt,
            ),
        )
    }
    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        state.clearMessage()
    }

    val canvasItems = remember(state.document.blocks, state.document.tables, state.meta.pageBreakIds) {
        buildCanvasItems(state)
    }
    val totalVisualPages = remember(canvasItems) {
        canvasItems.maxOfOrNull { it.pageNumber } ?: 1
    }
    val currentVisiblePage by remember(canvasItems) {
        derivedStateOf {
            canvasItems.getOrNull(listState.firstVisibleItemIndex)?.pageNumber ?: 1
        }
    }

    // A paragraph just created below the visible part has to be brought in before it can take the cursor.
    LaunchedEffect(state.focusRequest) {
        val target = state.focusRequest?.blockId ?: return@LaunchedEffect
        val index = canvasItems.indexOfFirst { it is WordCanvasItem.BlockRow && it.block.id == target }
        val shown = listState.layoutInfo.visibleItemsInfo
        if (index >= 0 && shown.none { it.index == index }) listState.scrollToItem((index - shown.size / 2).coerceAtLeast(0))
    }

    fun jumpToBlockIndex(blockIndex: Int, blockId: String) {
        state.selectedBlockId = blockId
        pageTarget = blockId
        val targetIdx = canvasItems.indexOfFirst { item ->
            (item is WordCanvasItem.BlockRow && (item.blockIndex == blockIndex || item.block.id == blockId)) ||
                (item is WordCanvasItem.TableRow && (item.blockIndex == blockIndex || item.block.id == blockId))
        }
        if (targetIdx >= 0) {
            scope.launch { listState.animateScrollToItem(targetIdx) }
        }
    }

    fun toggleReadMode() {
        val enteringRead = !isReadMode
        isReadMode = enteringRead
        showReadToolsDrawer = false
        if (enteringRead) {
            keyboardController?.hide()
            focusManager.clearFocus()
            toolsExpanded = false
            showQuickColors = false
        }
    }

    fun saveIfDirtyOnLeave() {
        if (state.isDirty && !state.hasExternalConflict) {
            state.saveNow(silent = true)
        }
    }

    // Back closes what is open before it leaves the document.
    BackHandler {
        when {
            showFileTabsOverlay -> showFileTabsOverlay = false
            showReadToolsDrawer -> showReadToolsDrawer = false
            showQuickColors -> showQuickColors = false
            toolsExpanded -> toolsExpanded = false
            showFindBar -> { showFindBar = false; state.findQuery = "" }
            state.selectedBlockId != null && state.selectedBlock?.imageId != null -> state.selectedBlockId = null
            isReadMode -> { showOutlineSheet = false; isReadMode = false }
            else -> { saveIfDirtyOnLeave(); onBack() }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        fun openToolSection(tab: WordToolTab) {
            selectedToolTab = tab
            showQuickColors = false
            if (isReadMode) isReadMode = false
            if (isExpanded) {
                sidePanelExpanded = true
            } else {
                keyboardController?.hide()
                toolsExpanded = true
            }
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column(Modifier.fillMaxWidth()) {
                    if (isReadMode) {
                        EditorReadTopBar(
                            title = displayName,
                            onEdit = {
                                showReadToolsDrawer = false
                                isReadMode = false
                            },
                            tabCount = openTabs.size.coerceAtLeast(1),
                            onOpenTabs = {
                                showReadToolsDrawer = false
                                showFileTabsOverlay = true
                            },
                            onClose = {
                                saveIfDirtyOnLeave()
                                onBack()
                            },
                            editLabel = "Edit",
                            onThumbnails = {
                                showReadToolsDrawer = false
                                showOutlineSheet = true
                            },
                            barColor = MaterialTheme.colorScheme.surface,
                        )
                    } else {
                        WordTopBar(
                            title = state.currentTitle,
                            wordCount = state.words,
                            readingMinutes = state.readMinutes,
                            saveStatus = state.saveStatus,
                            isSaving = state.isSaving,
                            isDirty = state.isDirty,
                            isReadMode = isReadMode,
                            canUndo = state.canUndo,
                            canRedo = state.canRedo,
                            tabCount = openTabs.size.coerceAtLeast(1),
                            showOverflow = showOverflow,
                            hasRecoveryDraft = state.hasRecoveryDraft,
                            onBack = {
                                saveIfDirtyOnLeave()
                                onBack()
                            },
                            onTitleClick = { showRename = true },
                            onUndo = state::undo,
                            onRedo = state::redo,
                            onToggleReadMode = { showOverflow = false; toggleReadMode() },
                            desktopView = state.desktopView,
                            onToggleDesktopView = { focusManager.clearFocus(); state.toggleDesktopView() },
                            onPlay = { focusManager.clearFocus(); playing = true },
                            onOpenTabs = { showFileTabsOverlay = true },
                            onShare = { showShareAsSheet = true },
                            onOpenOverflow = { showOverflow = true },
                            onDismissOverflow = { showOverflow = false },
                            onFind = {
                                showOverflow = false
                                showFindBar = true
                                showReplaceRow = true
                            },
                            onOutline = {
                                showOverflow = false
                                openToolSection(WordToolTab.REVIEW)
                            },
                            onWordCount = {
                                showOverflow = false
                                showStats = true
                            },
                            onPageSetup = {
                                showOverflow = false
                                showPageSetup = true
                            },
                            onExport = {
                                showOverflow = false
                                showExportSheet = true
                            },
                            onRename = {
                                showOverflow = false
                                showRename = true
                            },
                            onSaveNow = {
                                showOverflow = false
                                state.saveNow(silent = false)
                            },
                            onRecoverDraft = {
                                showOverflow = false
                                showRecovery = true
                            },
                        )
                    }

                    AnimatedVisibility(
                        visible = showFindBar && !state.isLoading && state.loadError == null,
                        enter = expandVertically(),
                        exit = shrinkVertically(),
                    ) {
                        WordFindReplaceBar(
                            state = state,
                            readOnly = isReadMode,
                            showReplaceRow = showReplaceRow && !isReadMode,
                            onToggleReplaceRow = { showReplaceRow = !showReplaceRow },
                            onJumpToMatch = { match -> jumpToBlockIndex(match.blockIndex, match.blockId) },
                            onClose = { showFindBar = false },
                        )
                    }
                }
            },
            bottomBar = {
                if (state.isLoading || state.loadError != null) {
                    // Nothing while loading or error
                } else if (isReadMode) {
                    EditorReadBottomBar(
                        onTools = { showReadToolsDrawer = !showReadToolsDrawer },
                        onPrimary = {
                            showReadToolsDrawer = false
                            isReadMode = false
                        },
                        primaryIcon = Icons.Rounded.Edit,
                        primaryLabel = "Edit",
                        onShare = {
                            showReadToolsDrawer = false
                            showShareAsSheet = true
                        },
                        onTrailing = {
                            showReadToolsDrawer = false
                            showExportSheet = true
                        },
                        trailingIcon = Icons.Rounded.FileDownload,
                        trailingLabel = "Export",
                        accentColor = DocInk,
                        barColor = MaterialTheme.colorScheme.surface,
                    )
                } else {
                    val activeRun = state.activeRunSample()
                    val selectedStyle = state.selectedBlock?.style ?: BlockStyle.BODY
                    val selectedAlignment = state.activeAlignment()
                    val canStyleText = state.canFormatText
                    val isParagraph = canStyleText && state.selectedBlock?.tableId == null

                    Column(Modifier.fillMaxWidth()) {
                        AnimatedVisibility(
                            visible = showQuickColors && canStyleText,
                            enter = expandVertically(),
                            exit = shrinkVertically(),
                        ) {
                            WordQuickColorStrip(
                                currentArgb = activeRun.colorArgb,
                                onSelect = { argb -> state.setTextColor(argb) },
                                onClose = { showQuickColors = false },
                            )
                        }

                        AnimatedVisibility(
                            visible = toolsExpanded && !isExpanded,
                            enter = expandVertically(),
                            exit = shrinkVertically(),
                        ) {
                            WordTabbedToolPanel(
                                state = state,
                                selectedTab = selectedToolTab,
                                onSelectTab = { selectedToolTab = it },
                                onOpenPageSetup = { showPageSetup = true },
                                onOpenFind = {
                                    showFindBar = true
                                    showReplaceRow = true
                                },
                                onOpenStats = { showStats = true },
                                onOpenRename = { showRename = true },
                                onOpenRecovery = { showRecovery = true },
                                onJumpToBlock = ::jumpToBlockIndex,
                                onInsertPicture = { pickPictures.launch(images) },
                                reader = reader,
                                onExportShare = { ext -> state.exportAndShare(ext, onShare) },
                                onExportSaf = { ext ->
                                    pendingExportExt = ext
                                    safExportLauncher.launch(state.suggestedExportName(ext))
                                },
                                scrollableBody = true,
                            )
                        }

                        EditorBottomDock(
                            toolsActive = if (isExpanded) sidePanelExpanded else toolsExpanded,
                            onToggleTools = {
                                showQuickColors = false
                                if (isExpanded) {
                                    sidePanelExpanded = !sidePanelExpanded
                                } else {
                                    val next = !toolsExpanded
                                    if (next) keyboardController?.hide()
                                    toolsExpanded = next
                                }
                            },
                            accentColor = DocInk,
                            onDismissKeyboard = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                showQuickColors = false
                                toolsExpanded = false
                            },
                        ) {
                            EditorToolToggle(
                                icon = Icons.Rounded.FormatBold,
                                label = "Bold",
                                selected = activeRun.bold,
                                onClick = state::toggleBold,
                                accentColor = DocInk,
                                enabled = canStyleText,
                            )
                            EditorToolToggle(
                                icon = Icons.Rounded.FormatItalic,
                                label = "Italic",
                                selected = activeRun.italic,
                                onClick = state::toggleItalic,
                                accentColor = DocInk,
                                enabled = canStyleText,
                            )
                            EditorToolToggle(
                                icon = Icons.Rounded.FormatUnderlined,
                                label = "Under",
                                selected = activeRun.underline,
                                onClick = state::toggleUnderline,
                                accentColor = DocInk,
                                enabled = canStyleText,
                            )
                            EditorToolToggle(
                                icon = Icons.Rounded.FormatColorText,
                                label = "Color",
                                selected = showQuickColors || activeRun.colorArgb != null,
                                onClick = { showQuickColors = !showQuickColors },
                                accentColor = activeRun.colorArgb?.let { Color(it) } ?: DocInk,
                                enabled = canStyleText,
                            )
                            EditorToolToggle(
                                icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                                label = "Bullet",
                                selected = selectedStyle == BlockStyle.BULLET,
                                onClick = { state.toggleBlockStyle(BlockStyle.BULLET) },
                                accentColor = DocInk,
                                enabled = isParagraph,
                            )
                            EditorToolToggle(
                                icon = Icons.Rounded.FormatListNumbered,
                                label = "List",
                                selected = selectedStyle == BlockStyle.NUMBERED,
                                onClick = { state.toggleBlockStyle(BlockStyle.NUMBERED) },
                                accentColor = DocInk,
                                enabled = isParagraph,
                            )
                            EditorToolToggle(
                                icon = alignmentIconFor(selectedAlignment),
                                label = "Align",
                                selected = selectedAlignment != BlockAlignment.START,
                                onClick = state::cycleBlockAlignment,
                                accentColor = DocInk,
                            )
                            EditorToolToggle(Icons.Rounded.Image, "Picture", false, { pickPictures.launch(images) }, DocInk)
                            EditorToolToggle(Icons.AutoMirrored.Rounded.FormatIndentIncrease, "Indent", false, { state.changeIndent(1) }, DocInk, enabled = isParagraph)
                            EditorToolToggle(Icons.AutoMirrored.Rounded.FormatIndentDecrease, "Outdent", false, { state.changeIndent(-1) }, DocInk, enabled = isParagraph && (state.selectedBlock?.indent ?: 0) > 0)
                        }
                    }
                }
            },
        ) { innerPadding ->
            Box(Modifier.fillMaxSize().padding(innerPadding)) {
                when {
                    state.isLoading -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                CircularProgressIndicator(color = DocInk)
                                Text("Opening document…", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    state.loadError != null -> {
                        Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Unable to open document", style = MaterialTheme.typography.titleLarge)
                                Text(state.loadError.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                KiteButton("Go back", onClick = onBack, container = DocInk, content = Color.White)
                            }
                        }
                    }
                    else -> {
                        Row(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f).fillMaxHeight()) {
                                Column(Modifier.fillMaxSize()) {
                                    // External disk conflict warning banner
                                    AnimatedVisibility(visible = state.hasExternalConflict) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(12.dp),
                                        ) {
                                            Row(
                                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    "File changed externally.",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                KiteButton("Reload", onClick = state::reloadFromDisk, compact = true)
                                                KiteButton(
                                                    "Keep mine",
                                                    onClick = state::dismissConflictAndSave,
                                                    container = MaterialTheme.colorScheme.surface,
                                                    content = MaterialTheme.colorScheme.onSurface,
                                                    compact = true,
                                                )
                                            }
                                        }
                                    }

                                    // Crash recovery draft banner
                                    AnimatedVisibility(visible = state.hasRecoveryDraft && !isReadMode) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.tertiaryContainer,
                                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
                                            shape = RoundedCornerShape(12.dp),
                                        ) {
                                            Row(
                                                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                val stamp = state.recoveryDraftTime?.let { TextFormats.relativeTime(it) } ?: "recently"
                                                Text(
                                                    "Unsaved draft found ($stamp).",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                KiteButton("Restore", onClick = state::restoreRecoveryDraft, container = DocInk, content = Color.White, compact = true)
                                                KiteButton(
                                                    "Discard",
                                                    onClick = state::discardRecoveryDraft,
                                                    container = MaterialTheme.colorScheme.surface,
                                                    content = MaterialTheme.colorScheme.onSurface,
                                                    compact = true,
                                                )
                                            }
                                        }
                                    }

                                    // Crisp Paper Canvas
                                    val marginDp = (state.document.marginTwips / 1440f * 24f).coerceIn(14f, 44f).dp
                                    val maxPaperWidth = if (state.isLandscape) 920.dp else 720.dp
                                    val paperColor = MaterialTheme.colorScheme.surface
                                    val paperEdge = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f)
                                    val activeMatch = state.activeMatch

                                    val content: @Composable () -> Unit = {
                                        LazyColumn(
                                            state = listState,
                                            modifier = Modifier.fillMaxSize(),
                                            contentPadding = PaddingValues(
                                                start = 12.dp,
                                                end = 12.dp,
                                                top = 12.dp,
                                                bottom = if (isReadMode) 84.dp else 20.dp,
                                            ),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                        ) {
                                            itemsIndexed(
                                                items = canvasItems,
                                                key = { _, item -> item.key },
                                            ) { _, item ->
                                                when (item) {
                                                    is WordCanvasItem.PageHeader -> PaperHeaderBand(
                                                        headerText = state.effectiveHeaderText,
                                                        pageNumber = item.pageNumber,
                                                        isReadMode = isReadMode,
                                                        marginDp = marginDp,
                                                        maxPaperWidth = maxPaperWidth,
                                                        paperColor = paperColor,
                                                        edgeColor = paperEdge,
                                                        onTapHeader = { if (!isReadMode) showPageSetup = true },
                                                    )
                                                    is WordCanvasItem.BlockRow -> Box(
                                                        modifier = Modifier
                                                            .zIndex(if (state.dropBefore != null && item.block.imageId != null && state.selectedBlockId == item.block.id) 1f else 0f)
                                                            .dropLine(state.dropBefore == item.blockIndex)
                                                            .widthIn(max = maxPaperWidth)
                                                            .fillMaxWidth()
                                                            .paperMiddleEdge(paperColor, paperEdge)
                                                            .padding(
                                                                horizontal = marginDp,
                                                                vertical = (state.meta.spacing.extraDp / 2f).dp,
                                                            ),
                                                    ) {
                                                        val selected = !isReadMode && state.selectedBlockId == item.block.id
                                                        val activeRange = if (activeMatch?.blockId == item.block.id) {
                                                            activeMatch.start to activeMatch.end
                                                        } else null
                                                        when {
                                                            item.block.imageId != null -> WordPictureRow(state, item.block, selected, isReadMode, pictureMover(state, item.block.id, listState, canvasItems), onReplace = { replacePicture.launch(images) })
                                                            item.block.note != null -> WordNoteRow(state, item.block, selected, isReadMode)
                                                            isReadMode -> WordBlockReadRow(item.block, item.label, state.meta.lineSpacing.multiplier, if (showFindBar) state.findQuery else "", state.findMatchCase, activeRange)
                                                            else -> WordBlockEditorRow(state, item.block, selected, item.label, if (showFindBar) state.findQuery else "", activeRange, onFocus = {
                                                                state.selectedBlockId = item.block.id
                                                                if (!isExpanded && toolsExpanded) toolsExpanded = false
                                                                showQuickColors = false
                                                            })
                                                        }
                                                    }
                                                    is WordCanvasItem.TableRow -> Box(
                                                        modifier = Modifier
                                                            .dropLine(state.dropBefore == item.blockIndex)
                                                            .widthIn(max = maxPaperWidth)
                                                            .fillMaxWidth()
                                                            .paperMiddleEdge(paperColor, paperEdge)
                                                            .padding(horizontal = marginDp, vertical = 8.dp),
                                                    ) {
                                                        WordTableView(state, item.table, item.block.id, !isReadMode && state.selectedBlockId == item.block.id, isReadMode)
                                                    }
                                                    is WordCanvasItem.PageFooter -> PaperFooterBand(
                                                        footerText = state.effectiveFooterText,
                                                        pageNumber = item.pageNumber,
                                                        totalPages = item.totalPages,
                                                        showPageNumber = state.showPageNumbers || isReadMode,
                                                        isLastPage = item.isLastPage,
                                                        isReadMode = isReadMode,
                                                        breakBlockId = item.breakBlockId,
                                                        breakSelected = !isReadMode && item.breakBlockId != null && state.selectedBlockId == item.breakBlockId,
                                                        marginDp = marginDp,
                                                        maxPaperWidth = maxPaperWidth,
                                                        paperColor = paperColor,
                                                        edgeColor = paperEdge,
                                                        onAddParagraph = { state.addBlock(BlockStyle.BODY) },
                                                        onAddHeading = { state.addBlock(BlockStyle.HEADING_1) },
                                                        onAddBullet = { state.addBlock(BlockStyle.BULLET) },
                                                        onSelectBreak = { id -> state.selectedBlockId = id },
                                                        onDeleteBreak = { id -> state.deleteBlock(id) },
                                                        onTapFooter = { if (!isReadMode) showPageSetup = true },
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (state.desktopView) {
                                        WordPageView(state, isReadMode, pageTarget, { pageTarget = null }, { replacePicture.launch(images) }, Modifier.weight(1f).fillMaxWidth())
                                    } else if (isReadMode) {
                                        SelectionContainer(Modifier.weight(1f).fillMaxWidth()) {
                                            content()
                                        }
                                    } else {
                                        Box(Modifier.weight(1f).fillMaxWidth()) {
                                            content()
                                        }
                                    }
                                }

                                // Subtle floating page indicator pill in Read mode
                                if (isReadMode && !state.desktopView) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.88f),
                                        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                                        shadowElevation = 4.dp,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(bottom = 14.dp),
                                    ) {
                                        Text(
                                            text = "Page $currentVisiblePage / $totalVisualPages · ${state.words} words",
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }

                            // Tablet / expanded side panel
                            if (isExpanded && sidePanelExpanded && !isReadMode) {
                                VerticalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                                WordTabbedToolPanel(
                                    state = state,
                                    selectedTab = selectedToolTab,
                                    onSelectTab = { selectedToolTab = it },
                                    onOpenPageSetup = { showPageSetup = true },
                                    onOpenFind = {
                                        showFindBar = true
                                        showReplaceRow = true
                                    },
                                    onOpenStats = { showStats = true },
                                    onOpenRename = { showRename = true },
                                    onOpenRecovery = { showRecovery = true },
                                    onJumpToBlock = ::jumpToBlockIndex,
                                    onInsertPicture = { pickPictures.launch(images) },
                                    reader = reader,
                                    onExportShare = { ext -> state.exportAndShare(ext, onShare) },
                                    onExportSaf = { ext ->
                                        pendingExportExt = ext
                                        safExportLauncher.launch(state.suggestedExportName(ext))
                                    },
                                    scrollableBody = false,
                                    modifier = Modifier.width(340.dp).fillMaxHeight(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPageSetup) {
        WordPageSetupDialog(state = state, onDismiss = { showPageSetup = false })
    }
    if (showStats) {
        WordStatsDialog(state = state, onDismiss = { showStats = false })
    }
    if (showRename) {
        WordRenameDialog(
            currentTitle = state.currentTitle,
            onConfirm = state::renameDocument,
            onDismiss = { showRename = false },
        )
    }
    if (showRecovery) {
        WordRecoveryDialog(
            draftTime = state.recoveryDraftTime,
            onRestore = state::restoreRecoveryDraft,
            onDiscard = state::discardRecoveryDraft,
            onDismiss = { showRecovery = false },
        )
    }
    if (showFileInfo) {
        WordFileInfoDialog(state = state, onDismiss = { showFileInfo = false })
    }
    if (showReadToolsDrawer && isReadMode) {
        WordReadToolsDrawer(
            state = state,
            selectedTab = readDrawerTab,
            onSelectTab = { readDrawerTab = it },
            brightness = readingBrightness,
            onBrightnessChange = { readingBrightness = it },
            keepScreenOn = keepScreenOn,
            onKeepScreenOnChange = { keepScreenOn = it },
            onSave = {
                showReadToolsDrawer = false
                state.saveNow(silent = false)
            },
            onSaveAs = {
                showReadToolsDrawer = false
                pendingExportExt = state.normalizedExt
                safExportLauncher.launch(state.suggestedExportName(state.normalizedExt))
            },
            onShareOptions = {
                showReadToolsDrawer = false
                showShareAsSheet = true
            },
            onPrint = {
                showReadToolsDrawer = false
                state.printDocument()
            },
            onWordCount = {
                showReadToolsDrawer = false
                showStats = true
            },
            onFileInfo = {
                showReadToolsDrawer = false
                showFileInfo = true
            },
            onOutline = {
                showReadToolsDrawer = false
                showOutlineSheet = true
            },
            onFind = {
                showReadToolsDrawer = false
                showFindBar = true
                showReplaceRow = false
            },
            onDismiss = { showReadToolsDrawer = false },
        )
    }
    if (showShareAsSheet) {
        ShareAsOptionsSheet(
            fileName = state.currentTitle,
            formatExtension = state.normalizedExt,
            onShareFile = {
                showShareAsSheet = false
                state.exportAndShare(state.normalizedExt, onShare)
            },
            onExportPdf = {
                showShareAsSheet = false
                state.exportPdfAndShare(onShare)
            },
            onExportImages = {
                showShareAsSheet = false
                state.sharePicture(onShare)
            },
            onExportAlternate = {
                showShareAsSheet = false
                showExportSheet = true
            },
            alternateLabel = "Another format (Word, ODT, Markdown, text)",
            onPrint = {
                showShareAsSheet = false
                state.printDocument()
            },
            onDismiss = { showShareAsSheet = false },
        )
    }
    if (showFileTabsOverlay) {
        FileTabsOverlay(
            tabs = openTabs.map { FileTabItem(it.id, it.displayName, it.extension) },
            activeId = activeTabId ?: documentId,
            accentColor = DocInk,
            onSelectTab = { id ->
                showFileTabsOverlay = false
                if (id != documentId) {
                    saveIfDirtyOnLeave()
                    OpenTabsRegistry.requestSwitch(id)
                }
            },
            onCloseTab = { id ->
                OpenTabsRegistry.closeTab(id)
                if (id == documentId) {
                    showFileTabsOverlay = false
                    saveIfDirtyOnLeave()
                    val nextId = OpenTabsRegistry.activeId.value
                    if (nextId != null && nextId != documentId) {
                        OpenTabsRegistry.requestSwitch(nextId)
                    } else {
                        onBack()
                    }
                }
            },
            onHome = {
                showFileTabsOverlay = false
                saveIfDirtyOnLeave()
                OpenTabsRegistry.requestGoHome()
            },
            onCreateNew = {
                showFileTabsOverlay = false
                saveIfDirtyOnLeave()
                OpenTabsRegistry.requestCreateNew()
            },
            onDismiss = { showFileTabsOverlay = false },
        )
    }
    if (showOutlineSheet) {
        ModalBottomSheet(onDismissRequest = { showOutlineSheet = false }) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                WordOutlinePanel(
                    state = state,
                    onJumpToBlock = { idx, id ->
                        showOutlineSheet = false
                        jumpToBlockIndex(idx, id)
                    },
                )
            }
            Spacer(Modifier.height(18.dp))
        }
    }
    if (showExportSheet) {
        ModalBottomSheet(onDismissRequest = { showExportSheet = false }) {
            WordExportSheet(
                onExportShare = { ext -> state.exportAndShare(ext, onShare) },
                onExportSaf = { ext ->
                    pendingExportExt = ext
                    safExportLauncher.launch(state.suggestedExportName(ext))
                },
                onDismiss = { showExportSheet = false },
            )
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun WordTopBar(
    title: String,
    wordCount: Int,
    readingMinutes: Int,
    saveStatus: WordSaveStatus,
    isSaving: Boolean,
    isDirty: Boolean,
    isReadMode: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    tabCount: Int,
    showOverflow: Boolean,
    hasRecoveryDraft: Boolean,
    onBack: () -> Unit,
    onTitleClick: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleReadMode: () -> Unit,
    desktopView: Boolean,
    onToggleDesktopView: () -> Unit,
    onPlay: () -> Unit,
    onOpenTabs: () -> Unit,
    onShare: () -> Unit,
    onOpenOverflow: () -> Unit,
    onDismissOverflow: () -> Unit,
    onFind: () -> Unit,
    onOutline: () -> Unit,
    onWordCount: () -> Unit,
    onPageSetup: () -> Unit,
    onExport: () -> Unit,
    onRename: () -> Unit,
    onSaveNow: () -> Unit,
    onRecoverDraft: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(color = cs.surface, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .fillMaxWidth()
                    .height(54.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TopBarIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = !isReadMode, onClick = onTitleClick)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        EditorSaveDot(isSaving = isSaving, isDirty = isDirty)
                    }
                    val subtitle = if (isReadMode) {
                        "$wordCount words · $readingMinutes min read · Reading"
                    } else {
                        "$wordCount words · ${saveStatus.label}"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            letterSpacing = 0.1.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = if (saveStatus == WordSaveStatus.ERROR) cs.error else cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (!isReadMode) {
                    TopBarIcon(Icons.AutoMirrored.Rounded.Undo, "Undo", onUndo, enabled = canUndo)
                    TopBarIcon(Icons.AutoMirrored.Rounded.Redo, "Redo", onRedo, enabled = canRedo)
                }

                TopBarIcon(if (desktopView) Icons.Rounded.PhoneAndroid else Icons.Rounded.DesktopWindows, if (desktopView) "Mobile view" else "Desktop view", onToggleDesktopView)

                EditorTabCountIcon(
                    count = tabCount,
                    onClick = onOpenTabs,
                    modifier = Modifier.size(34.dp),
                    tint = cs.onSurface,
                )

                TopBarIcon(Icons.Rounded.Share, "Share", onShare)

                Box {
                    TopBarIcon(Icons.Rounded.MoreVert, "More options", onOpenOverflow)
                    DropdownMenu(expanded = showOverflow, onDismissRequest = onDismissOverflow) {
                        DropdownMenuItem(
                            text = { Text("Play") },
                            leadingIcon = { Icon(Icons.Rounded.PlayArrow, null, Modifier.size(19.dp)) },
                            onClick = { onDismissOverflow(); onPlay() },
                        )
                        DropdownMenuItem(
                            text = { Text("Read only") },
                            leadingIcon = { Icon(Icons.Rounded.Visibility, null, Modifier.size(19.dp)) },
                            onClick = onToggleReadMode,
                        )
                        DropdownMenuItem(
                            text = { Text("Find and replace") },
                            leadingIcon = { Icon(Icons.Rounded.FindReplace, null, Modifier.size(19.dp)) },
                            onClick = onFind,
                        )
                        DropdownMenuItem(
                            text = { Text("Outline") },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, null, Modifier.size(19.dp)) },
                            onClick = onOutline,
                        )
                        DropdownMenuItem(
                            text = { Text("Word count") },
                            leadingIcon = { Icon(Icons.Rounded.Analytics, null, Modifier.size(19.dp)) },
                            onClick = onWordCount,
                        )
                        DropdownMenuItem(
                            text = { Text("Page setup") },
                            leadingIcon = { Icon(Icons.Rounded.Settings, null, Modifier.size(19.dp)) },
                            onClick = onPageSetup,
                        )
                        DropdownMenuItem(
                            text = { Text("Export") },
                            leadingIcon = { Icon(Icons.Rounded.FileDownload, null, Modifier.size(19.dp)) },
                            onClick = onExport,
                        )
                        if (!isReadMode) {
                            DropdownMenuItem(
                                text = { Text("Save now") },
                                leadingIcon = { Icon(Icons.Rounded.Save, null, Modifier.size(19.dp)) },
                                onClick = onSaveNow,
                            )
                            DropdownMenuItem(
                                text = { Text("Rename") },
                                leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null, Modifier.size(19.dp)) },
                                onClick = onRename,
                            )
                        }
                        if (hasRecoveryDraft) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Recover draft", color = DocInk, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Rounded.Restore, null, Modifier.size(19.dp), tint = DocInk) },
                                onClick = onRecoverDraft,
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant)
        }
    }
}

@Composable
private fun WordReadToolsDrawer(
    state: WordEditorState,
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    brightness: Float?,
    onBrightnessChange: (Float?) -> Unit,
    keepScreenOn: Boolean,
    onKeepScreenOnChange: (Boolean) -> Unit,
    onSave: () -> Unit,
    onSaveAs: () -> Unit,
    onShareOptions: () -> Unit,
    onPrint: () -> Unit,
    onWordCount: () -> Unit,
    onFileInfo: () -> Unit,
    onOutline: () -> Unit,
    onFind: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.56f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                color = cs.surface,
                contentColor = cs.onSurface,
                shadowElevation = 10.dp,
            ) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars),
                ) {
                    EditorDrawerTabHeader(
                        tabs = listOf("File", "View"),
                        selectedIndex = selectedTab,
                        onSelect = onSelectTab,
                        onCollapse = onDismiss,
                        accentColor = DocInk,
                    )
                    if (selectedTab == 0) {
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.Save,
                            label = "Save",
                            enabled = state.isDirty,
                            trailingText = if (state.isDirty) state.saveStatus.label else "Saved",
                            onClick = onSave,
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.SaveAlt,
                            label = "Save as",
                            onClick = onSaveAs,
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.Share,
                            label = "Share",
                            onClick = onShareOptions,
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.Print,
                            label = "Print",
                            onClick = onPrint,
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.Analytics,
                            label = "Word count",
                            trailingText = "${state.words} words",
                            onClick = onWordCount,
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.Info,
                            label = "Details",
                            onClick = onFileInfo,
                        )
                    } else {
                        EditorSheetMenuRow(
                            icon = Icons.AutoMirrored.Rounded.MenuBook,
                            label = "Outline",
                            trailingText = "${state.outlineItems.size}",
                            onClick = onOutline,
                        )
                        EditorSheetMenuRow(
                            icon = Icons.Rounded.Search,
                            label = "Find in Document",
                            onClick = onFind,
                        )
                        ReadingSettingsPanel(
                            brightness = brightness,
                            onBrightnessChange = onBrightnessChange,
                            keepScreenOn = keepScreenOn,
                            onKeepScreenOnChange = onKeepScreenOnChange,
                            accentColor = DocInk,
                        )
                    }
                    EditorSheetFooter()
                }
            }
        }
    }
}

@Composable
private fun TopBarIcon(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (enabled) tint else tint.copy(alpha = 0.32f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun WordFindReplaceBar(
    state: WordEditorState,
    readOnly: Boolean,
    showReplaceRow: Boolean,
    onToggleReplaceRow: () -> Unit,
    onJumpToMatch: (WordMatch) -> Unit,
    onClose: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val matches = state.findMatches
    val matchLabel = if (state.findQuery.isEmpty()) {
        "0"
    } else if (matches.isEmpty()) {
        "0/0"
    } else {
        "${(state.activeMatchIndex.coerceIn(0, matches.lastIndex)) + 1}/${matches.size}"
    }

    Surface(color = cs.surface, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            // Find row
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = cs.surfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.weight(1f).height(36.dp),
                ) {
                    Row(
                        Modifier.fillMaxSize().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.Search, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
                        Box(Modifier.weight(1f)) {
                            if (state.findQuery.isEmpty()) {
                                Text("Find in document…", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant.copy(alpha = 0.65f))
                            }
                            BasicTextField(
                                value = state.findQuery,
                                onValueChange = {
                                    state.findQuery = it
                                    state.activeMatchIndex = 0
                                },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = cs.onSurface),
                                cursorBrush = SolidColor(DocInk),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (state.findMatchCase) DocInk else Color.Transparent)
                                .clickable { state.findMatchCase = !state.findMatchCase }
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        ) {
                            Text(
                                "Aa",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                                color = if (state.findMatchCase) onTone(DocInk) else cs.onSurfaceVariant,
                            )
                        }
                    }
                }
                Text(
                    matchLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (matches.isEmpty() && state.findQuery.isNotEmpty()) cs.error else cs.onSurfaceVariant,
                )
                TopBarIcon(
                    Icons.Rounded.KeyboardArrowUp,
                    "Previous match",
                    onClick = { state.moveMatch(-1)?.let(onJumpToMatch) },
                    enabled = matches.isNotEmpty(),
                )
                TopBarIcon(
                    Icons.Rounded.KeyboardArrowDown,
                    "Next match",
                    onClick = { state.moveMatch(1)?.let(onJumpToMatch) },
                    enabled = matches.isNotEmpty(),
                )
                if (!readOnly) {
                    TopBarIcon(
                        Icons.Rounded.FindReplace,
                        "Toggle replace",
                        onClick = onToggleReplaceRow,
                        tint = if (showReplaceRow) DocInk else cs.onSurfaceVariant,
                    )
                }
                TopBarIcon(Icons.Rounded.Close, "Close find bar", onClose)
            }

            // Replace row
            if (showReplaceRow && !readOnly) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = cs.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.weight(1f).height(36.dp),
                    ) {
                        Box(
                            Modifier.fillMaxSize().padding(horizontal = 10.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (state.replaceQuery.isEmpty()) {
                                Text("Replace with…", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant.copy(alpha = 0.65f))
                            }
                            BasicTextField(
                                value = state.replaceQuery,
                                onValueChange = { state.replaceQuery = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = cs.onSurface),
                                cursorBrush = SolidColor(DocInk),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    KiteButton(
                        text = "Replace",
                        onClick = state::replaceCurrentMatch,
                        enabled = matches.isNotEmpty(),
                        container = cs.surfaceVariant,
                        content = cs.onSurface,
                        compact = true,
                    )
                    KiteButton(
                        text = "All",
                        onClick = state::replaceAllMatches,
                        enabled = matches.isNotEmpty(),
                        container = DocInk,
                        content = Color.White,
                        compact = true,
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant)
        }
    }
}

@Composable
private fun PaperHeaderBand(
    headerText: String,
    pageNumber: Int,
    isReadMode: Boolean,
    marginDp: Dp,
    maxPaperWidth: Dp,
    paperColor: Color,
    edgeColor: Color,
    onTapHeader: () -> Unit,
) {
    Column(Modifier.widthIn(max = maxPaperWidth).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (pageNumber > 1) {
            Spacer(Modifier.height(14.dp))
        }
        Surface(
            shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
            color = paperColor,
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    drawContent()
                    val stroke = 1.dp.toPx()
                    val r = 12.dp.toPx()
                    // Left, top, and right paper edges only (seamless continuation below)
                    drawLine(edgeColor, Offset(stroke / 2f, r), Offset(stroke / 2f, size.height), stroke)
                    drawLine(edgeColor, Offset(size.width - stroke / 2f, r), Offset(size.width - stroke / 2f, size.height), stroke)
                    drawArc(
                        color = edgeColor,
                        startAngle = 180f,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(stroke),
                    )
                    drawArc(
                        color = edgeColor,
                        startAngle = 270f,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = Offset(size.width - r * 2f - stroke / 2f, stroke / 2f),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(stroke),
                    )
                    drawLine(edgeColor, Offset(r, stroke / 2f), Offset(size.width - r, stroke / 2f), stroke)
                }
                .clickable(enabled = !isReadMode, onClick = onTapHeader),
        ) {
            Column(Modifier.padding(horizontal = marginDp, vertical = if (headerText.isNotBlank()) 12.dp else 10.dp)) {
                if (headerText.isNotBlank()) {
                    Text(
                        text = headerText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(thickness = 0.5.dp, color = edgeColor.copy(alpha = 0.7f))
                } else {
                    Spacer(Modifier.height(if (isReadMode) 12.dp else 6.dp))
                }
            }
        }
    }
}

@Composable
private fun PaperFooterBand(
    footerText: String,
    pageNumber: Int,
    totalPages: Int,
    showPageNumber: Boolean,
    isLastPage: Boolean,
    isReadMode: Boolean,
    breakBlockId: String?,
    breakSelected: Boolean,
    marginDp: Dp,
    maxPaperWidth: Dp,
    paperColor: Color,
    edgeColor: Color,
    onAddParagraph: () -> Unit,
    onAddHeading: () -> Unit,
    onAddBullet: () -> Unit,
    onSelectBreak: (String) -> Unit,
    onDeleteBreak: (String) -> Unit,
    onTapFooter: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.widthIn(max = maxPaperWidth).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
            color = paperColor,
            modifier = Modifier
                .fillMaxWidth()
                .drawWithContent {
                    drawContent()
                    val stroke = 1.dp.toPx()
                    val r = 12.dp.toPx()
                    drawLine(edgeColor, Offset(stroke / 2f, 0f), Offset(stroke / 2f, size.height - r), stroke)
                    drawLine(edgeColor, Offset(size.width - stroke / 2f, 0f), Offset(size.width - stroke / 2f, size.height - r), stroke)
                    drawArc(
                        color = edgeColor,
                        startAngle = 90f,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = Offset(stroke / 2f, size.height - r * 2f - stroke / 2f),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(stroke),
                    )
                    drawArc(
                        color = edgeColor,
                        startAngle = 0f,
                        sweepAngle = 90f,
                        useCenter = false,
                        topLeft = Offset(size.width - r * 2f - stroke / 2f, size.height - r * 2f - stroke / 2f),
                        size = Size(r * 2f, r * 2f),
                        style = Stroke(stroke),
                    )
                    drawLine(edgeColor, Offset(r, size.height - stroke / 2f), Offset(size.width - r, size.height - stroke / 2f), stroke)
                },
        ) {
            Column(
                Modifier.padding(horizontal = marginDp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!isReadMode && isLastPage) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KiteChip("+ Paragraph", onClick = onAddParagraph)
                        KiteChip("+ Heading", onClick = onAddHeading)
                        KiteChip("+ Bullet", onClick = onAddBullet)
                    }
                }
                if (footerText.isNotBlank() || showPageNumber) {
                    HorizontalDivider(thickness = 0.5.dp, color = edgeColor.copy(alpha = 0.7f))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(enabled = !isReadMode, onClick = onTapFooter)
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = footerText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (showPageNumber) {
                            Text(
                                text = "Page $pageNumber of $totalPages",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(4.dp))
                }
            }
        }

        // Page break divider strip between paper sheets
        if (breakBlockId != null) {
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = if (breakSelected) DocInk.copy(alpha = 0.14f) else cs.surfaceVariant.copy(alpha = 0.85f),
                border = if (breakSelected) BorderStroke(1.dp, DocInk.copy(alpha = 0.45f)) else null,
                modifier = Modifier.clickable(enabled = !isReadMode) { onSelectBreak(breakBlockId) },
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        if (isReadMode) "Page ${pageNumber + 1}" else "Page break · Page ${pageNumber + 1}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.1.sp),
                        color = if (breakSelected) DocInk else cs.onSurfaceVariant,
                    )
                    if (breakSelected) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove page break",
                            tint = cs.error,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onDeleteBreak(breakBlockId) },
                        )
                    }
                }
            }
        }
    }
}

private fun Modifier.paperMiddleEdge(paperColor: Color, edgeColor: Color): Modifier = drawBehind {
    drawRect(paperColor)
    val stroke = 1.dp.toPx()
    drawLine(edgeColor, Offset(stroke / 2f, 0f), Offset(stroke / 2f, size.height), stroke)
    drawLine(edgeColor, Offset(size.width - stroke / 2f, 0f), Offset(size.width - stroke / 2f, size.height), stroke)
}

/** Shows where a dragged picture will land. */
private fun Modifier.dropLine(shown: Boolean): Modifier = if (!shown) this else drawWithContent { drawContent(); drawRect(DocInk, Offset(16.dp.toPx(), 0f), Size(size.width - 32.dp.toPx(), 3.dp.toPx())) }

private fun pictureMover(state: WordEditorState, id: String, list: LazyListState, items: List<WordCanvasItem>): PictureMover {
    fun index(key: Any): Int? = when (val it = items.firstOrNull { i -> i.key == key }) { is WordCanvasItem.BlockRow -> it.blockIndex; is WordCanvasItem.TableRow -> it.blockIndex; else -> null }
    return PictureMover(
        start = { state.beginPictureResize() },
        move = { y ->
            val info = list.layoutInfo
            val own = info.visibleItemsInfo.firstOrNull { it.key == id }
            if (own != null) {
                val at = own.offset + y
                // Near the edge the page moves on.
                if (at < info.viewportStartOffset + 120) list.dispatchRawDelta(-24f) else if (at > info.viewportEndOffset - 120) list.dispatchRawDelta(24f)
                val rows = info.visibleItemsInfo.mapNotNull { row -> index(row.key)?.let { it to row } }
                // Reaching a paragraph is enough to get past it.
                state.dropBefore = (rows.firstOrNull { (_, row) -> row.index < own.index && at < row.offset + row.size } ?: rows.firstOrNull { (_, row) -> row.index > own.index && at < row.offset })?.first ?: rows.lastOrNull()?.let { it.first + 1 }
            }
        },
        drop = { val to = state.dropBefore; state.dropBefore = null; if (to != null) state.moveBlockTo(id, to) },
    )
}

private fun buildCanvasItems(state: WordEditorState): List<WordCanvasItem> {
    val blocks = state.document.blocks
    val tablesById = state.document.tables.associateBy { it.id }
    val seenTables = HashSet<String>()
    val totalPages = state.pageBreakCount + 1

    val out = ArrayList<WordCanvasItem>(blocks.size + totalPages * 2)
    var currentPage = 1
    val labels = listLabels(blocks)
    out += WordCanvasItem.PageHeader(pageNumber = currentPage, isFirstPage = true)

    blocks.forEachIndexed { index, block ->
        if (state.isPageBreak(block)) {
            out += WordCanvasItem.PageFooter(
                pageNumber = currentPage,
                totalPages = totalPages,
                isLastPage = false,
                breakBlockId = block.id,
            )
            currentPage++
            out += WordCanvasItem.PageHeader(pageNumber = currentPage, isFirstPage = false)
            return@forEachIndexed
        }

        val tid = block.tableId
        if (tid != null) {
            val tbl = tablesById[tid]
            if (tbl != null && seenTables.add(tid)) {
                out += WordCanvasItem.TableRow(
                    blockIndex = index,
                    block = block,
                    table = tbl,
                    pageNumber = currentPage,
                )
            }
            return@forEachIndexed
        }

        out += WordCanvasItem.BlockRow(
            blockIndex = index,
            block = block,
            label = labels[block.id],
            pageNumber = currentPage,
        )
    }

    out += WordCanvasItem.PageFooter(
        pageNumber = currentPage,
        totalPages = totalPages,
        isLastPage = true,
        breakBlockId = null,
    )
    return out
}
