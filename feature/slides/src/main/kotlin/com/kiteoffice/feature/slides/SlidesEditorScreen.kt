package com.kiteoffice.feature.slides

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.SpeakerNotes
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.TextFields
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.DocumentRepository
import com.kiteoffice.core.design.ApplyWindowReadingSettings
import com.kiteoffice.core.design.DarkSurface
import com.kiteoffice.core.design.EditorBottomDock
import com.kiteoffice.core.design.EditorReadBottomBar
import com.kiteoffice.core.design.EditorReadTopBar
import com.kiteoffice.core.design.EditorSaveDot
import com.kiteoffice.core.design.EditorTabCountIcon
import com.kiteoffice.core.design.EditorToolTabBar
import com.kiteoffice.core.design.EditorToolToggle
import com.kiteoffice.core.design.FileTabItem
import com.kiteoffice.core.design.FileTabsOverlay
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.core.design.ShareAsOptionsSheet
import com.kiteoffice.core.design.SlidesOrange
import com.kiteoffice.core.design.isExpandedWidth
import com.kiteoffice.core.storage.OpenTabEntry
import com.kiteoffice.core.storage.OpenTabsRegistry
import com.kiteoffice.core.storage.WorkspaceStore
import kotlinx.coroutines.launch
import java.io.File

private enum class SlidesSheetMode { NONE, ADD_SLIDE, REORDER, EXPORT }

private val SlidesToolTabs = listOf("Design", "Insert", "Edit", "Notes", "File")
private const val TAB_DESIGN = 0
private const val TAB_INSERT = 1
private const val TAB_EDIT = 2
private const val TAB_NOTES = 3
private const val TAB_FILE = 4

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlidesEditorScreen(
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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val state = remember(file.absolutePath, documentId) {
        SlidesEditorState(context, documentId, displayName, extension, file, store, repository, scope)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val readListState = rememberLazyListState()
    val openTabs by OpenTabsRegistry.tabs.collectAsState()

    val isExpanded = isExpandedWidth()
    val isDarkDesk = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val deskBackground = if (isDarkDesk) Color(0xFF0C0C0C) else Color(0xFFE9E8E5)
    val readFeedBackground = if (isDarkDesk) Color(0xFF0C0C0C) else Color(0xFFE9E8E5)
    val chromeBarColor = if (isDarkDesk) DarkSurface else MaterialTheme.colorScheme.surface

    var activeSheet by remember { mutableStateOf(SlidesSheetMode.NONE) }
    var toolsOpen by remember(isExpanded) { mutableStateOf(isExpanded) }
    var activeToolTab by remember { mutableIntStateOf(TAB_DESIGN) }
    var showOverflow by remember { mutableStateOf(false) }

    // Read-mode viewer chrome & shared overlays
    var showReadToolsDrawer by remember { mutableStateOf(false) }
    var readDrawerTab by remember { mutableIntStateOf(0) }
    var showThumbnailGrid by remember { mutableStateOf(false) }
    var showTabsOverlay by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showFileInfoDialog by remember { mutableStateOf(false) }

    var presenting by remember { mutableStateOf(false) }
    var presenterStartIndex by remember { mutableIntStateOf(0) }
    var showConflictDialog by remember { mutableStateOf(false) }
    var quickEditBlockId by remember { mutableStateOf<String?>(null) }
    var pendingExportExt by remember { mutableStateOf("pptx") }

    val safExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        if (uri != null) state.exportToUri(pendingExportExt, uri)
    }

    val exitWithAction: (() -> Unit) -> Unit = { action ->
        if (state.hasDirtyChanges && state.activeConflict == null) {
            state.saveNow(silent = true, onFinished = action)
        } else {
            action()
        }
    }

    val exitSafely: () -> Unit = { exitWithAction(onBack) }

    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    val pickPictures = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(12)) { state.addPictures(it) }
    val replacePicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> state.selectedBlockId?.let { id -> uri?.let { state.replacePicture(id, it) } } }
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val insert = SlideInsertActions(
        onPicture = { pickPictures.launch(images) },
        onReplacePicture = { replacePicture.launch(images) },
        onTable = { rows, columns -> state.addTable(rows, columns); quickEditBlockId = state.selectedBlockId },
        onEditContent = { quickEditBlockId = it },
    )
    val openBlock: (String) -> Unit = { id ->
        val block = state.currentSlide.blocks.firstOrNull { it.id == id }
        if (block != null && (block.isPicture || block.unsupported != null)) { activeToolTab = TAB_EDIT; toolsOpen = true } else quickEditBlockId = id
    }

    val openToolTab: (Int) -> Unit = { tab ->
        if (toolsOpen && activeToolTab == tab && !isExpanded) {
            toolsOpen = false
        } else {
            activeToolTab = tab
            toolsOpen = true
        }
    }

    val writableExt = extension.lowercase().takeIf { it == "pptx" || it == "odp" } ?: "pptx"
    val alternateExt = if (writableExt == "odp") "pptx" else "odp"

    // Register / sync tab entry in shared OpenTabsRegistry
    LaunchedEffect(documentId, displayName, extension) {
        OpenTabsRegistry.openTab(OpenTabEntry(documentId, displayName, extension.ifBlank { "pptx" }))
    }

    // Apply real screen brightness & Screen Always On reading settings
    ApplyWindowReadingSettings(
        brightness = state.readingBrightness,
        keepScreenOn = state.keepScreenOn,
    )

    // Keep Read feed scrolled roughly in sync when returning from Edit/Presenter/Thumbnails
    val visibleSlideIndex by remember {
        derivedStateOf { readListState.firstVisibleItemIndex }
    }
    LaunchedEffect(visibleSlideIndex, state.isReadMode) {
        if (state.isReadMode && state.deck.slides.isNotEmpty() && readListState.isScrollInProgress) {
            state.selectSlide(visibleSlideIndex.coerceIn(0, state.deck.slides.lastIndex))
        }
    }

    BackHandler(enabled = !presenting) {
        when {
            showTabsOverlay -> showTabsOverlay = false
            showShareSheet -> showShareSheet = false
            showReadToolsDrawer -> showReadToolsDrawer = false
            showThumbnailGrid -> showThumbnailGrid = false
            showFileInfoDialog -> showFileInfoDialog = false
            quickEditBlockId != null -> { dismissKeyboard(); quickEditBlockId = null }
            !state.isReadMode && toolsOpen && !isExpanded -> toolsOpen = false
            !state.isReadMode -> {
                dismissKeyboard()
                state.isReadMode = true
            }
            else -> exitSafely()
        }
    }

    LaunchedEffect(state) { state.load() }
    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        state.clearMessage()
    }
    LaunchedEffect(state.selectedBlockId, isExpanded) {
        if (isExpanded && state.selectedBlockId != null && activeToolTab == TAB_NOTES) {
            activeToolTab = TAB_EDIT
        }
    }

    val docReady = !state.isLoading && state.loadError == null
    val tabItems = remember(openTabs, documentId, displayName, extension) {
        val mapped = openTabs.map { FileTabItem(it.id, it.displayName, it.extension) }
        if (mapped.any { it.id == documentId }) mapped
        else mapped + FileTabItem(documentId, displayName, extension.ifBlank { "pptx" })
    }
    val tabCount = tabItems.size.coerceAtLeast(1)

    Scaffold(
        containerColor = if (state.isReadMode) readFeedBackground else deskBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(bottom = 62.dp),
            )
        },
        topBar = {
            if (state.isReadMode) {
                EditorReadTopBar(
                    title = displayName,
                    onEdit = { if (docReady) state.isReadMode = false },
                    editLabel = "Edit",
                    tabCount = tabCount,
                    onOpenTabs = { showTabsOverlay = true },
                    onClose = exitSafely,
                    onThumbnails = if (docReady) ({ showThumbnailGrid = true }) else null,
                    barColor = chromeBarColor,
                )
            } else {
                SlidesEditTopBar(
                    displayName = displayName,
                    subtitle = "Slide ${state.selectedSlideIndex + 1}/${state.deck.slides.size} · ${state.saveStatus.label}",
                    isSaving = state.saveStatus == SlidesSaveStatus.SAVING,
                    isDirty = state.hasDirtyChanges,
                    canUndo = state.canUndo,
                    canRedo = state.canRedo,
                    docReady = docReady,
                    tabCount = tabCount,
                    showOverflow = showOverflow,
                    transitionLabel = state.presentationTransition.label,
                    barColor = chromeBarColor,
                    onDoneEditing = {
                        dismissKeyboard()
                        state.isReadMode = true
                        scope.launch {
                            readListState.scrollToItem(state.selectedSlideIndex.coerceIn(0, (state.deck.slides.lastIndex).coerceAtLeast(0)))
                        }
                    },
                    onUndo = state::undo,
                    onRedo = state::redo,
                    onPresent = {
                        presenterStartIndex = state.selectedSlideIndex
                        presenting = true
                    },
                    onOpenTabs = { showTabsOverlay = true },
                    onToggleOverflow = { showOverflow = !showOverflow },
                    onDismissOverflow = { showOverflow = false },
                    onAddSlide = { activeSheet = SlidesSheetMode.ADD_SLIDE },
                    onReorderSlides = { activeSheet = SlidesSheetMode.REORDER },
                    onCycleTransition = {
                        val entries = PresentationSlideTransition.entries
                        val next = entries[(state.presentationTransition.ordinal + 1) % entries.size]
                        state.setTransition(next)
                        state.message = "Transition: ${next.label}"
                    },
                    onOpenNotes = { openToolTab(TAB_NOTES) },
                    onSaveNow = {
                        if (state.activeConflict != null) showConflictDialog = true
                        else state.saveNow(silent = false)
                    },
                    onOpenShare = { showShareSheet = true },
                    onOpenExport = { activeSheet = SlidesSheetMode.EXPORT },
                    onCloseFile = exitSafely,
                )
            }
        },
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = SlidesOrange)
                        Text("Opening presentation…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (state.loadError != null) {
                Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Unable to open presentation", style = MaterialTheme.typography.titleLarge)
                        Text(state.loadError.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        KiteButton("Go back", onClick = onBack, container = SlidesOrange, content = Color.White)
                    }
                }
            } else if (state.isReadMode) {
                // ---- Default READ mode: vertical scrollable 16:9 slide feed ---------------
                Column(Modifier.fillMaxSize().background(readFeedBackground)) {
                    SlidesStatusBanners(
                        state = state,
                        onResolveConflict = { showConflictDialog = true },
                    )
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        LazyColumn(
                            state = readListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = if (isExpanded) 16.dp else 8.dp),
                            verticalArrangement = Arrangement.spacedBy(if (isExpanded) 14.dp else 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            itemsIndexed(state.deck.slides, key = { _, slide -> slide.id }) { index, slide ->
                                val selected = index == state.selectedSlideIndex
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (isExpanded) Modifier.padding(horizontal = 24.dp).widthIn(max = 980.dp) else Modifier)
                                        .pointerInput(index, slide) {
                                            detectTapGestures(
                                                onTap = { state.selectSlide(index) },
                                                // Whatever is held or double tapped can be moved straight away.
                                                onLongPress = { at -> state.selectSlide(index); state.isReadMode = false; state.selectedBlockId = blockAt(slide, at, size.width.toFloat(), size.height.toFloat()) },
                                                onDoubleTap = { at -> state.selectSlide(index); state.isReadMode = false; state.selectedBlockId = blockAt(slide, at, size.width.toFloat(), size.height.toFloat()) },
                                            )
                                        },
                                ) {
                                    SlidePreviewSurface(
                                        deck = state.deck,
                                        slide = slide,
                                        defaultBackgroundArgb = state.activeTheme.backgroundArgb,
                                        cornerRadius = if (isExpanded) 8.dp else 0.dp,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    if (selected && state.deck.slides.size > 1) {
                                        Box(
                                            Modifier
                                                .align(Alignment.TopStart)
                                                .padding(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color.Black.copy(alpha = 0.56f))
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                "${index + 1} / ${state.deck.slides.size}",
                                                color = Color.White,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Compact floating slide-count pill (tap opens Thumbnail Grid)
                        Surface(
                            onClick = { showThumbnailGrid = true },
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.65f),
                            contentColor = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(14.dp),
                        ) {
                            Text(
                                "${state.selectedSlideIndex + 1} / ${state.deck.slides.size}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                            )
                        }
                    }

                    EditorReadBottomBar(
                        onTools = {
                            readDrawerTab = 0
                            showReadToolsDrawer = true
                        },
                        onPrimary = {
                            presenterStartIndex = state.selectedSlideIndex
                            presenting = true
                        },
                        primaryIcon = Icons.Rounded.PlayArrow,
                        primaryLabel = "Play",
                        onShare = { showShareSheet = true },
                        onTrailing = { activeSheet = SlidesSheetMode.EXPORT },
                        trailingIcon = Icons.Rounded.SaveAlt,
                        trailingLabel = "Export",
                        accentColor = SlidesOrange,
                        barColor = chromeBarColor,
                    )
                }
            } else {
                // ---- Full Interactive EDIT mode ------------------------------------------
                Row(Modifier.fillMaxSize()) {
                    if (isExpanded) {
                        SlideThumbnailRailVertical(
                            state = state,
                            onAddSlide = { activeSheet = SlidesSheetMode.ADD_SLIDE },
                            modifier = Modifier.width(188.dp).windowInsetsPadding(WindowInsets.navigationBars),
                        )
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        SlidesStatusBanners(
                            state = state,
                            onResolveConflict = { showConflictDialog = true },
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .background(deskBackground)
                                .padding(horizontal = if (isExpanded) 28.dp else 14.dp, vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            InteractiveSlideCanvas(
                                deck = state.deck,
                                slide = state.currentSlide,
                                defaultBackgroundArgb = state.activeTheme.backgroundArgb,
                                selectedBlockId = state.selectedBlockId,
                                onSelectBlock = { if (it != quickEditBlockId) quickEditBlockId = null; state.selectedBlockId = it },
                                onOpenBlock = openBlock,
                                onDragStart = state::beginDragGesture,
                                onPlaceBlock = state::placeBlock,
                                onDragEnd = state::endDragGesture,
                                modifier = Modifier.fillMaxWidth().widthIn(max = 920.dp),
                            )
                        }

                        if (!isExpanded) {
                            AnimatedVisibility(visible = !toolsOpen && quickEditBlockId == null) {
                                SlideThumbnailStripHorizontal(
                                    state = state,
                                    onAddSlide = { activeSheet = SlidesSheetMode.ADD_SLIDE },
                                )
                            }
                            AnimatedVisibility(visible = toolsOpen && quickEditBlockId == null) {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.fillMaxWidth().heightIn(max = 310.dp)) {
                                        EditorToolTabBar(
                                            tabs = SlidesToolTabs,
                                            selectedIndex = activeToolTab,
                                            onSelect = { activeToolTab = it },
                                            accentColor = SlidesOrange,
                                        )
                                        Box(Modifier.weight(1f, fill = false).fillMaxWidth()) {
                                            SlidesToolTabContent(
                                                tabIndex = activeToolTab,
                                                state = state,
                                                insert = insert,
                                                onSave = {
                                                    if (state.activeConflict != null) showConflictDialog = true
                                                    else state.saveNow(silent = false)
                                                },
                                                onExportShare = { ext -> state.exportAndShare(ext, onShare) },
                                                onExportSaf = { ext ->
                                                    pendingExportExt = ext
                                                    safExportLauncher.launch(state.suggestedExportName(ext))
                                                },
                                                onOpenConflict = { showConflictDialog = true },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        val sel = state.selectedBlock
                        val typing = sel?.takeIf { it.id == quickEditBlockId && it.table == null && it.chart == null }
                        if (typing != null) SlideTextBar(state, typing, onDone = { dismissKeyboard(); quickEditBlockId = null })
                        else EditorBottomDock(
                            toolsActive = toolsOpen,
                            onToggleTools = { toolsOpen = !toolsOpen },
                            accentColor = SlidesOrange,
                            onDismissKeyboard = dismissKeyboard,
                        ) {
                            if (sel != null) {
                                if (sel.isPicture) EditorToolToggle(Icons.Rounded.Crop, "Crop", toolsOpen && activeToolTab == TAB_EDIT, { openToolTab(TAB_EDIT) }, SlidesOrange)
                                else {
                                    EditorToolToggle(Icons.Rounded.Edit, "Edit", quickEditBlockId != null, { openBlock(sel.id) }, SlidesOrange)
                                    EditorToolToggle(Icons.Rounded.Tune, "Format", toolsOpen && activeToolTab == TAB_EDIT, { openToolTab(TAB_EDIT) }, SlidesOrange)
                                }
                                if (sel.table == null && sel.chart == null && !sel.isPicture && sel.shapeType != "line") {
                                    EditorToolToggle(Icons.Rounded.FormatBold, "Bold", sel.bold, { state.toggleBlockBold(sel.id) }, SlidesOrange)
                                    EditorToolToggle(Icons.Rounded.FormatItalic, "Italic", sel.italic, { state.toggleBlockItalic(sel.id) }, SlidesOrange)
                                }
                                EditorToolToggle(Icons.Rounded.ContentCopy, "Copy", false, { state.duplicateBlock(sel.id) }, SlidesOrange)
                                EditorToolToggle(Icons.Rounded.DeleteOutline, "Delete", false, { state.deleteBlock(sel.id) }, MaterialTheme.colorScheme.error)
                            }
                            EditorToolToggle(Icons.Rounded.TextFields, "Text", false, { state.addTextBox(); quickEditBlockId = state.selectedBlockId }, SlidesOrange)
                            EditorToolToggle(Icons.Rounded.Image, "Picture", false, insert.onPicture, SlidesOrange)
                            EditorToolToggle(Icons.Rounded.Category, "Insert", toolsOpen && activeToolTab == TAB_INSERT, { openToolTab(TAB_INSERT) }, SlidesOrange)
                            EditorToolToggle(Icons.Rounded.Palette, "Design", toolsOpen && activeToolTab == TAB_DESIGN, { openToolTab(TAB_DESIGN) }, SlidesOrange)
                            EditorToolToggle(Icons.AutoMirrored.Rounded.SpeakerNotes, "Notes", toolsOpen && activeToolTab == TAB_NOTES, { openToolTab(TAB_NOTES) }, SlidesOrange)
                            EditorToolToggle(Icons.Rounded.FilterNone, "Copy slide", false, { state.duplicateSlide(state.selectedSlideIndex) }, SlidesOrange)
                            EditorToolToggle(Icons.Rounded.SwapHoriz, "Reorder", activeSheet == SlidesSheetMode.REORDER, { activeSheet = SlidesSheetMode.REORDER }, SlidesOrange)
                        }
                    }

                    if (isExpanded && toolsOpen) {
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Column(
                            Modifier
                                .width(336.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.surface)
                                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
                        ) {
                            EditorToolTabBar(
                                tabs = SlidesToolTabs,
                                selectedIndex = activeToolTab,
                                onSelect = { activeToolTab = it },
                                accentColor = SlidesOrange,
                            )
                            Box(Modifier.weight(1f).fillMaxWidth()) {
                                SlidesToolTabContent(
                                    tabIndex = activeToolTab,
                                    state = state,
                                    insert = insert,
                                    onSave = {
                                        if (state.activeConflict != null) showConflictDialog = true
                                        else state.saveNow(silent = false)
                                    },
                                    onExportShare = { ext -> state.exportAndShare(ext, onShare) },
                                    onExportSaf = { ext ->
                                        pendingExportExt = ext
                                        safExportLauncher.launch(state.suggestedExportName(ext))
                                    },
                                    onOpenConflict = { showConflictDialog = true },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Read-mode Tools Drawer (File | Play | View)
    if (showReadToolsDrawer) {
        SlidesReadToolsDrawer(
            state = state,
            selectedTab = readDrawerTab,
            onSelectTab = { readDrawerTab = it },
            onSave = {
                if (state.activeConflict != null) showConflictDialog = true
                else state.saveNow(silent = false)
            },
            onSaveAsSaf = {
                pendingExportExt = writableExt
                safExportLauncher.launch(state.suggestedExportName(writableExt))
            },
            onOpenShareOptions = { showShareSheet = true },
            onExportImages = { state.exportImagesAndShare(onShare) },
            onPrint = state::printDeck,
            onOpenFileInfo = { showFileInfoDialog = true },
            onPlayFromCurrent = {
                presenterStartIndex = state.selectedSlideIndex
                presenting = true
            },
            onPlayFromFirst = {
                presenterStartIndex = 0
                presenting = true
            },
            onOpenThumbnailGrid = { showThumbnailGrid = true },
            onDismiss = { showReadToolsDrawer = false },
        )
    }

    // Multi-column Slide Thumbnail Grid
    if (showThumbnailGrid) {
        SlidesThumbnailGridOverlay(
            state = state,
            onJumpToSlide = { idx ->
                state.selectSlide(idx)
                if (state.isReadMode) {
                    scope.launch { readListState.scrollToItem(idx) }
                }
            },
            onAddSlide = { activeSheet = SlidesSheetMode.ADD_SLIDE },
            onDismiss = { showThumbnailGrid = false },
        )
    }

    // Shared File Tabs Overlay
    if (showTabsOverlay) {
        FileTabsOverlay(
            tabs = tabItems,
            activeId = documentId,
            accentColor = SlidesOrange,
            onSelectTab = { id ->
                showTabsOverlay = false
                if (id != documentId) exitWithAction { OpenTabsRegistry.requestSwitch(id) }
            },
            onCloseTab = { id ->
                OpenTabsRegistry.closeTab(id)
                if (id == documentId) {
                    showTabsOverlay = false
                    exitWithAction(onBack)
                }
            },
            onHome = {
                showTabsOverlay = false
                exitWithAction { OpenTabsRegistry.requestGoHome() }
            },
            onCreateNew = {
                showTabsOverlay = false
                exitWithAction { OpenTabsRegistry.requestCreateNew() }
            },
            onDismiss = { showTabsOverlay = false },
        )
    }

    // Shared Share as Options Sheet
    if (showShareSheet) {
        ShareAsOptionsSheet(
            fileName = "$displayName.$writableExt",
            formatExtension = writableExt,
            onShareFile = {
                showShareSheet = false
                state.exportAndShare(writableExt, onShare)
            },
            onDismiss = { showShareSheet = false },
            onExportImages = {
                showShareSheet = false
                state.exportImagesAndShare(onShare)
            },
            onExportAlternate = {
                showShareSheet = false
                state.exportAndShare(alternateExt, onShare)
            },
            alternateLabel = if (alternateExt == "odp") "OpenDocument (.odp)" else "PowerPoint (.pptx)",
            onPrint = {
                showShareSheet = false
                state.printDeck()
            },
        )
    }

    // Bottom modal sheets (Add Slide / Reorder / Export)
    if (activeSheet != SlidesSheetMode.NONE) {
        ModalBottomSheet(onDismissRequest = { activeSheet = SlidesSheetMode.NONE }) {
            when (activeSheet) {
                SlidesSheetMode.ADD_SLIDE -> AddSlideLayoutSheet { layout ->
                    state.addSlide(layout)
                    activeSheet = SlidesSheetMode.NONE
                }
                SlidesSheetMode.REORDER -> SlidesReorderSheet(
                    state = state,
                    onDismiss = { activeSheet = SlidesSheetMode.NONE },
                )
                SlidesSheetMode.EXPORT -> SlidesExportSheet(
                    capabilities = state.exportCapabilities,
                    onExportShare = { ext -> state.exportAndShare(ext, onShare) },
                    onExportSaf = { ext ->
                        pendingExportExt = ext
                        safExportLauncher.launch(state.suggestedExportName(ext))
                    },
                    onExportImages = { state.exportImagesAndShare(onShare) },
                    onPrint = state::printDeck,
                    onExportPdf = { state.exportPdf { onShare(it, "application/pdf") } },
                    onDismiss = { activeSheet = SlidesSheetMode.NONE },
                )
                SlidesSheetMode.NONE -> Unit
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showFileInfoDialog) {
        SlidesFileInfoDialog(state = state, onDismiss = { showFileInfoDialog = false })
    }

    val editBlock = quickEditBlockId?.let { id -> state.currentSlide.blocks.firstOrNull { it.id == id } }
    editBlock?.table?.let { table -> TableEditor(table, onSave = { state.updateTable(editBlock.id, it) }, onDismiss = { quickEditBlockId = null }) }
    editBlock?.chart?.let { chart -> ChartEditor(chart, onSave = { state.updateChart(editBlock.id, it) }, onDismiss = { quickEditBlockId = null }) }

    if (showConflictDialog) {
        SlidesConflictDialog(
            onReload = state::reloadFromDisk,
            onOverwrite = { state.saveNow(silent = false, forceOverwrite = true) },
            onDismiss = { showConflictDialog = false },
        )
    }

    if (presenting) {
        PresentationModeOverlay(
            deck = state.deck,
            initialIndex = presenterStartIndex,
            defaultBackgroundArgb = state.activeTheme.backgroundArgb,
            transition = state.presentationTransition,
            autoPlaySeconds = state.autoPlaySeconds,
            initialShowNotes = state.showNotesInPresenter,
            onAutoPlayChange = { state.autoPlaySeconds = it },
            onTransitionChange = state::setTransition,
            onExit = { lastIndex ->
                state.selectSlide(lastIndex)
                presenting = false
                if (state.isReadMode) {
                    scope.launch { readListState.scrollToItem(lastIndex.coerceIn(0, (state.deck.slides.lastIndex).coerceAtLeast(0))) }
                }
            },
        )
    }
}

@Composable
private fun SlidesStatusBanners(
    state: SlidesEditorState,
    onResolveConflict: () -> Unit,
) {
    AnimatedVisibility(visible = state.hasRecoveryDraft) {
        Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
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
                KiteButton("Restore", onClick = state::restoreRecoveryDraft, compact = true)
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
    AnimatedVisibility(visible = state.activeConflict != null) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "This deck changed on disk.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                )
                KiteButton(
                    "Resolve",
                    onClick = onResolveConflict,
                    container = MaterialTheme.colorScheme.error,
                    content = MaterialTheme.colorScheme.onError,
                    compact = true,
                )
            }
        }
    }
}

@Composable
private fun SlidesEditTopBar(
    displayName: String,
    subtitle: String,
    isSaving: Boolean,
    isDirty: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    docReady: Boolean,
    tabCount: Int,
    showOverflow: Boolean,
    transitionLabel: String,
    barColor: Color,
    onDoneEditing: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onPresent: () -> Unit,
    onOpenTabs: () -> Unit,
    onToggleOverflow: () -> Unit,
    onDismissOverflow: () -> Unit,
    onAddSlide: () -> Unit,
    onReorderSlides: () -> Unit,
    onCycleTransition: () -> Unit,
    onOpenNotes: () -> Unit,
    onSaveNow: () -> Unit,
    onOpenShare: () -> Unit,
    onOpenExport: () -> Unit,
    onCloseFile: () -> Unit,
) {
    val onBar = MaterialTheme.colorScheme.onSurface
    Surface(color = barColor, contentColor = onBar, modifier = Modifier.fillMaxWidth()) {
        Column {
            Row(
                Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDoneEditing)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Done", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = SlidesOrange, maxLines = 1)
                }
                Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = onBar,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        EditorSaveDot(isSaving = isSaving, isDirty = isDirty)
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = onBar.copy(alpha = 0.65f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                KiteIconButton(Icons.AutoMirrored.Rounded.Undo, "Undo", onUndo, tint = onBar, enabled = canUndo, modifier = Modifier.size(36.dp))
                KiteIconButton(Icons.AutoMirrored.Rounded.Redo, "Redo", onRedo, tint = onBar, enabled = canRedo, modifier = Modifier.size(36.dp))
                Spacer(Modifier.width(2.dp))
                Surface(
                    onClick = onPresent,
                    enabled = docReady,
                    shape = RoundedCornerShape(50),
                    color = if (docReady) SlidesOrange else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = Color.White,
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, "Present", Modifier.size(15.dp))
                        Text("Play", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    }
                }
                EditorTabCountIcon(count = tabCount, onClick = onOpenTabs, tint = onBar, modifier = Modifier.size(36.dp))
                Box {
                    KiteIconButton(Icons.Rounded.MoreVert, "More actions", onToggleOverflow, tint = onBar, enabled = docReady, modifier = Modifier.size(36.dp))
                    DropdownMenu(expanded = showOverflow, onDismissRequest = onDismissOverflow) {
                        DropdownMenuItem(text = { Text("Add slide") }, leadingIcon = { Icon(Icons.Rounded.Add, null) }, onClick = { onDismissOverflow(); onAddSlide() })
                        DropdownMenuItem(text = { Text("Reorder slides") }, leadingIcon = { Icon(Icons.Rounded.SwapHoriz, null) }, onClick = { onDismissOverflow(); onReorderSlides() })
                        DropdownMenuItem(text = { Text("Transition: $transitionLabel") }, leadingIcon = { Icon(Icons.Rounded.Palette, null) }, onClick = { onDismissOverflow(); onCycleTransition() })
                        DropdownMenuItem(text = { Text("Speaker notes") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.SpeakerNotes, null) }, onClick = { onDismissOverflow(); onOpenNotes() })
                        DropdownMenuItem(text = { Text("Save now") }, leadingIcon = { Icon(Icons.Rounded.Save, null) }, onClick = { onDismissOverflow(); onSaveNow() })
                        DropdownMenuItem(text = { Text("Share") }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = { onDismissOverflow(); onOpenShare() })
                        DropdownMenuItem(text = { Text("Export or save as PDF") }, leadingIcon = { Icon(Icons.Rounded.SaveAlt, null) }, onClick = { onDismissOverflow(); onOpenExport() })
                        DropdownMenuItem(text = { Text("Close file") }, leadingIcon = { Icon(Icons.Rounded.Close, null) }, onClick = { onDismissOverflow(); onCloseFile() })
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = onBar.copy(alpha = 0.08f))
        }
    }
}

@Composable
private fun SlidesToolTabContent(
    tabIndex: Int,
    state: SlidesEditorState,
    insert: SlideInsertActions,
    onSave: () -> Unit,
    onExportShare: (String) -> Unit,
    onExportSaf: (String) -> Unit,
    onOpenConflict: () -> Unit,
) {
    when (tabIndex) {
        TAB_DESIGN -> SlideDesignPanel(state = state, modifier = Modifier.fillMaxWidth())
        TAB_INSERT -> InsertElementPanel(state = state, actions = insert, modifier = Modifier.fillMaxWidth())
        TAB_EDIT -> ElementInspectorPanel(state = state, actions = insert, modifier = Modifier.fillMaxWidth())
        TAB_NOTES -> SpeakerNotesPanel(state = state, compact = true, modifier = Modifier.fillMaxWidth())
        TAB_FILE -> SlidesFilePanel(
            state = state,
            onSave = onSave,
            onExportShare = onExportShare,
            onExportSaf = onExportSaf,
            onOpenConflict = onOpenConflict,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
