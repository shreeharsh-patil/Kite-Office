package com.kiteoffice.feature.sheet

import androidx.activity.compose.BackHandler
import com.kiteoffice.core.design.onTone
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TableRows
import androidx.compose.material.icons.rounded.BorderAll
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.ViewColumn
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.DocumentRepository
import com.kiteoffice.core.design.ApplyWindowReadingSettings
import com.kiteoffice.core.design.DarkSurface
import com.kiteoffice.core.design.EditorBottomDock
import com.kiteoffice.core.design.EditorDrawerTabHeader
import com.kiteoffice.core.design.EditorReadBottomBar
import com.kiteoffice.core.design.EditorReadTopBar
import com.kiteoffice.core.design.EditorSaveDot
import com.kiteoffice.core.design.EditorSheetFooter
import com.kiteoffice.core.design.EditorSheetMenuRow
import com.kiteoffice.core.design.EditorTabCountIcon
import com.kiteoffice.core.design.EditorToolTabBar
import com.kiteoffice.core.design.FileTabItem
import com.kiteoffice.core.design.FileTabsOverlay
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.Newsreader
import com.kiteoffice.core.design.ReadingSettingsPanel
import com.kiteoffice.core.design.ShareAsOptionsSheet
import com.kiteoffice.core.design.SheetGreen
import com.kiteoffice.core.storage.OpenTabEntry
import com.kiteoffice.core.storage.OpenTabsRegistry
import com.kiteoffice.core.storage.WorkspaceStore
import com.kiteoffice.engine.office.CellAlign
import com.kiteoffice.engine.office.CellKey
import kotlinx.coroutines.launch
import java.io.File

private enum class SheetModal { NONE, FORMULA_PICKER, SORT_FILTER, NAMED_RANGES, FIND, EXPORT }
private val SheetToolTabs = listOf("Format", "Formula", "Rows/Cols", "Data", "Chart", "File")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetEditorScreen(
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
        SheetEditorState(context, documentId, displayName, extension, file, store, repository, scope)
    }
    val snackbarHostState = remember { SnackbarHostState() }
    val gridView = remember(state) { GridView() }
    val barFocus = remember { FocusRequester() }
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val pickPictures = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { state.insertPictures(it) }
    val replacePicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(state::replacePicture) }
    LaunchedEffect(state.reveal) { state.reveal?.let { gridView.reveal = it; state.reveal = null } }
    LaunchedEffect(state.activeSheetIndex) { gridView.x = 0f; gridView.y = 0f }

    var activeModal by remember { mutableStateOf(SheetModal.NONE) }
    var showChart by remember { mutableStateOf(false) }
    var showFreezeDialog by remember { mutableStateOf(false) }
    var showGoToDialog by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
    var isReadMode by remember { mutableStateOf(false) }
    var toolsOpen by remember { mutableStateOf(false) }
    var selectedToolTab by remember { mutableIntStateOf(0) }
    var renameTargetIndex by remember { mutableStateOf<Int?>(null) }
    var pendingExportExt by remember { mutableStateOf("xlsx") }
    var showFileTabs by remember { mutableStateOf(false) }
    var showSheetSwitcher by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showFileInfoDialog by remember { mutableStateOf(false) }
    var readToolsOpen by remember { mutableStateOf(false) }
    var readDrawerTab by remember { mutableIntStateOf(0) }
    var readingBrightness by remember { mutableStateOf<Float?>(null) }
    var keepScreenOn by remember { mutableStateOf(false) }

    val openTabs by OpenTabsRegistry.tabs.collectAsState()
    val effectiveTabCount = openTabs.size.coerceAtLeast(1)
    val shareExt = remember(extension, file.name) {
        extension.lowercase(java.util.Locale.ROOT)
            .ifBlank { TextFormats.extension(file.name) }
            .let { if (it in setOf("xlsx", "ods", "csv", "tsv")) it else "xlsx" }
    }

    ApplyWindowReadingSettings(brightness = readingBrightness, keepScreenOn = keepScreenOn)

    val safExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*"),
    ) { uri -> if (uri != null) state.exportToUri(pendingExportExt, uri) }

    LaunchedEffect(documentId, displayName, extension) {
        OpenTabsRegistry.openTab(OpenTabEntry(documentId, displayName, extension.ifBlank { "xlsx" }))
    }
    LaunchedEffect(state) { state.load() }
    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        state.clearMessage()
    }

    val saveIfDirtySilent: () -> Unit = {
        if (state.saveStatus == SheetSaveStatus.UNSAVED || state.saveStatus == SheetSaveStatus.DRAFT_SAVED) {
            state.saveNow(silent = true)
        }
    }

    val saveAndBack: () -> Unit = {
        saveIfDirtySilent()
        onBack()
    }

    if (state.showColorRules) ColorRulesSheet(state) { state.showColorRules = false }
    if (state.showListRule) ListRuleSheet(state) { state.showListRule = false }

    // Back closes what is open before it leaves the sheet.
    BackHandler {
        when {
            showFileTabs -> showFileTabs = false
            showSheetSwitcher -> showSheetSwitcher = false
            readToolsOpen -> readToolsOpen = false
            activeModal != SheetModal.NONE -> activeModal = SheetModal.NONE
            showChart -> showChart = false
            toolsOpen -> toolsOpen = false
            state.selectedObject != null -> state.pickObject(null)
            isReadMode -> isReadMode = false
            else -> saveAndBack()
        }
    }

    val commitAndBlur: () -> Unit = {
        state.commitFormulaBar()
        focusManager.clearFocus()
    }

    val dismissKeyboard: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    val subtitleText = buildString {
        append(state.activeSheet.name)
        append(" · ")
        append(state.activeSheet.nonEmptyCount)
        append(" cells")
        when {
            isReadMode -> append(" · Read")
            state.saveStatus == SheetSaveStatus.SAVING -> append(" · Saving…")
            state.saveStatus == SheetSaveStatus.ERROR -> append(" · Save failed")
            state.saveStatus == SheetSaveStatus.DRAFT_SAVED -> append(" · Draft")
        }
    }

    val chromeBarColor = if (isDarkSheetSurface()) DarkSurface else MaterialTheme.colorScheme.surface

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(bottom = if (isReadMode) 62.dp else 58.dp),
            )
        },
        topBar = {
            Column {
                if (isReadMode) {
                    EditorReadTopBar(
                        title = displayName,
                        onEdit = {
                            isReadMode = false
                            readToolsOpen = false
                        },
                        tabCount = effectiveTabCount,
                        onOpenTabs = {
                            readToolsOpen = false
                            showFileTabs = true
                        },
                        onClose = saveAndBack,
                        onThumbnails = {
                            readToolsOpen = false
                            showSheetSwitcher = true
                        },
                        barColor = chromeBarColor,
                    )
                } else {
                    SheetTopBar(
                        title = displayName,
                        subtitle = subtitleText,
                        isSaving = state.isSaving,
                        isDirty = state.isDirty,
                        canUndo = state.canUndo,
                        canRedo = state.canRedo,
                        tabCount = effectiveTabCount,
                        onBack = saveAndBack,
                        onUndo = state::undo,
                        onRedo = state::redo,
                        onEnterReadMode = {
                            isReadMode = true
                            toolsOpen = false
                            readToolsOpen = false
                            dismissKeyboard()
                        },
                        onOpenTabs = { showFileTabs = true },
                        onShare = { showShareSheet = true },
                        overflowExpanded = showOverflow,
                        onOpenOverflow = { showOverflow = true },
                        onDismissOverflow = { showOverflow = false },
                        overflowContent = {
                            DropdownMenuItem(
                                text = { Text("Find and replace") },
                                leadingIcon = { Icon(Icons.Rounded.FindReplace, null, Modifier.size(18.dp)) },
                                onClick = { showOverflow = false; activeModal = SheetModal.FIND },
                            )
                            DropdownMenuItem(
                                text = { Text("Picture") },
                                leadingIcon = { Icon(Icons.Rounded.Image, null, Modifier.size(18.dp)) },
                                onClick = { showOverflow = false; pickPictures.launch(images) },
                            )
                            DropdownMenuItem(
                                text = { Text("Chart") },
                                leadingIcon = { Icon(Icons.Rounded.BarChart, null, Modifier.size(18.dp)) },
                                onClick = { showOverflow = false; showChart = true },
                            )
                            DropdownMenuItem(
                                text = { Text("Sort and filter") },
                                leadingIcon = { Icon(Icons.Rounded.FilterList, null, Modifier.size(18.dp)) },
                                onClick = { showOverflow = false; activeModal = SheetModal.SORT_FILTER },
                            )
                            DropdownMenuItem(
                                text = { Text("Named ranges") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Label, null, Modifier.size(18.dp)) },
                                onClick = { showOverflow = false; activeModal = SheetModal.NAMED_RANGES },
                            )
                            DropdownMenuItem(
                                text = { Text("Freeze panes") },
                                leadingIcon = { Icon(Icons.Rounded.PushPin, null, Modifier.size(18.dp)) },
                                onClick = { showOverflow = false; showFreezeDialog = true },
                            )
                            DropdownMenuItem(
                                text = { Text("File info") },
                                leadingIcon = { Icon(Icons.Rounded.Info, null, Modifier.size(18.dp)) },
                                onClick = { showOverflow = false; showFileInfoDialog = true },
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Save now") },
                                leadingIcon = { Icon(Icons.Rounded.Save, null, Modifier.size(18.dp)) },
                                onClick = { showOverflow = false; state.saveNow(silent = false) },
                            )
                            DropdownMenuItem(
                                text = { Text("Export") },
                                leadingIcon = { Icon(Icons.Rounded.SaveAlt, null, Modifier.size(18.dp)) },
                                onClick = { showOverflow = false; activeModal = SheetModal.EXPORT },
                            )
                        },
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
    ) { innerPadding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(innerPadding)) {
            val isExpanded = maxWidth >= 840.dp
            if (state.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(color = SheetGreen)
                        Text("Opening spreadsheet…")
                    }
                }
            } else if (state.loadError != null) {
                Box(Modifier.fillMaxSize().padding(28.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Unable to open spreadsheet", style = MaterialTheme.typography.titleLarge)
                        Text(state.loadError.orEmpty(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        KiteButton("Go back", onClick = onBack, container = SheetGreen, content = Color.White)
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (isExpanded && !isReadMode) {
                                Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            AnimatedVisibility(visible = state.hasRecoveryDraft && !isReadMode) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        val stamp = state.recoveryDraftTime?.let { TextFormats.relativeTime(it) } ?: "recently"
                                        Text("Unsaved draft ($stamp)", style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                                        KiteButton("Restore", onClick = state::restoreRecoveryDraft, container = SheetGreen, content = Color.White, compact = true)
                                        KiteButton("Discard", onClick = state::discardRecoveryDraft, container = MaterialTheme.colorScheme.surface, content = MaterialTheme.colorScheme.onSurface, compact = true)
                                    }
                                }
                            }

                            // Bordered fx Formula Bar
                            FormulaBar(
                                state = state,
                                isReadMode = isReadMode,
                                onOpenFormulaPicker = { activeModal = SheetModal.FORMULA_PICKER },
                                onOpenGoToCell = { showGoToDialog = true },
                                onCommit = commitAndBlur,
                                onNext = { state.commitAndMoveDown(); state.reveal = state.selectedKey },
                                focus = barFocus,
                                onRevert = {
                                    state.cancelFormulaBar()
                                    focusManager.clearFocus()
                                },
                            )

                            // Active filter chip banner
                            state.activeFilter?.let { filter ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(sheetGreenSoftBg())
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "Filter: Col ${TextFormats.columnName(filter.column)} contains \"${filter.query}\" (${state.displayRows.size} rows)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = sheetGreenAccentText(),
                                    )
                                    Text(
                                        "Clear",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = sheetGreenAccentText(),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { state.applyFilter(null) }.padding(horizontal = 6.dp),
                                    )
                                }
                            }

                            SheetGrid(state, gridView, isReadMode, onEditCell = { barFocus.requestFocus(); keyboardController?.show() }, Modifier.weight(1f).fillMaxWidth())
                            SheetSelectionBar(state, isReadMode, onReplacePicture = { replacePicture.launch(images) })

                            // Flat Bottom Sheet Tab Bar
                            SheetTabsBar(
                                state = state,
                                isReadMode = isReadMode,
                                onRename = { renameTargetIndex = it },
                            )
                        }

                        // Expanded tablet side panel
                        if (isExpanded && !isReadMode) {
                            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Column(
                                Modifier
                                    .width(320.dp)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.surface),
                            ) {
                                EditorToolTabBar(
                                    tabs = SheetToolTabs,
                                    selectedIndex = selectedToolTab,
                                    onSelect = { selectedToolTab = it },
                                    accentColor = SheetGreen,
                                )
                                SheetToolPanelContent(
                                    selectedTab = selectedToolTab,
                                    state = state,
                                    modifier = Modifier.weight(1f),
                                    onOpenFormulaPicker = { activeModal = SheetModal.FORMULA_PICKER },
                                    onOpenFind = { activeModal = SheetModal.FIND },
                                    onOpenNamedRanges = { activeModal = SheetModal.NAMED_RANGES },
                                    onOpenFreeze = { showFreezeDialog = true },
                                    onCommitFormula = commitAndBlur,
                                    onExportShare = { ext -> state.exportAndShare(ext, onShare) },
                                    onExportSaf = { ext ->
                                        pendingExportExt = ext
                                        safExportLauncher.launch(state.suggestedExportName(ext))
                                    },
                                )
                            }
                        }
                    }

                    // Bottom Dock Toolbar (phone/compact) OR Read-only bar
                    if (!isReadMode && !isExpanded) {
                        AnimatedVisibility(
                            visible = toolsOpen,
                            enter = expandVertically(),
                            exit = shrinkVertically(),
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 210.dp, max = 290.dp),
                            ) {
                                Column {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    EditorToolTabBar(
                                        tabs = SheetToolTabs,
                                        selectedIndex = selectedToolTab,
                                        onSelect = { selectedToolTab = it },
                                        accentColor = SheetGreen,
                                    )
                                    SheetToolPanelContent(
                                        selectedTab = selectedToolTab,
                                        state = state,
                                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                                        onOpenFormulaPicker = { activeModal = SheetModal.FORMULA_PICKER },
                                        onOpenFind = { activeModal = SheetModal.FIND },
                                        onOpenNamedRanges = { activeModal = SheetModal.NAMED_RANGES },
                                        onOpenFreeze = { showFreezeDialog = true },
                                            onCommitFormula = commitAndBlur,
                                        onExportShare = { ext -> state.exportAndShare(ext, onShare) },
                                        onExportSaf = { ext ->
                                            pendingExportExt = ext
                                            safExportLauncher.launch(state.suggestedExportName(ext))
                                        },
                                    )
                                }
                            }
                        }

                        SheetBottomQuickDock(
                            state = state,
                            toolsOpen = toolsOpen,
                            onToggleTools = { toolsOpen = !toolsOpen },
                            onDismissKeyboard = dismissKeyboard,
                            onPicture = { pickPictures.launch(images) },
                        )
                    } else if (isReadMode) {
                        EditorReadBottomBar(
                            onTools = { readToolsOpen = !readToolsOpen },
                            onPrimary = {
                                readToolsOpen = false
                                showChart = true
                            },
                            primaryIcon = Icons.Rounded.BarChart,
                            primaryLabel = "Chart",
                            onShare = {
                                readToolsOpen = false
                                showShareSheet = true
                            },
                            onTrailing = {
                                readToolsOpen = false
                                activeModal = SheetModal.EXPORT
                            },
                            trailingIcon = Icons.Rounded.SaveAlt,
                            trailingLabel = "Export",
                            accentColor = SheetGreen,
                            barColor = chromeBarColor,
                        )
                    }
                }
            }
        }
    }

    // Read-mode Tools drawer overlay (File | View)
    AnimatedVisibility(
        visible = isReadMode && readToolsOpen,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { readToolsOpen = false },
                ),
        )
    }
    AnimatedVisibility(
        visible = isReadMode && readToolsOpen,
        enter = expandVertically(expandFrom = Alignment.Bottom),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom),
        modifier = Modifier.align(Alignment.BottomCenter),
    ) {
        Surface(
            color = chromeBarColor,
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                ),
        ) {
            Column(Modifier.fillMaxWidth()) {
                EditorDrawerTabHeader(
                    tabs = listOf("File", "View"),
                    selectedIndex = readDrawerTab,
                    onSelect = { readDrawerTab = it },
                    onCollapse = { readToolsOpen = false },
                    accentColor = SheetGreen,
                )
                if (readDrawerTab == 0) {
                    EditorSheetMenuRow(
                        icon = Icons.Rounded.Save,
                        label = "Save",
                        enabled = state.isDirty,
                        trailingText = if (state.isDirty) "Unsaved" else "Saved",
                        onClick = {
                            readToolsOpen = false
                            state.saveNow(silent = false)
                        },
                    )
                    EditorSheetMenuRow(
                        icon = Icons.Rounded.SaveAlt,
                        label = "Save as",
                        trailingText = ".xlsx",
                        onClick = {
                            readToolsOpen = false
                            pendingExportExt = "xlsx"
                            safExportLauncher.launch(state.suggestedExportName("xlsx"))
                        },
                    )
                    EditorSheetMenuRow(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        onClick = {
                            readToolsOpen = false
                            showShareSheet = true
                        },
                    )
                    EditorSheetMenuRow(
                        icon = Icons.Rounded.TableChart,
                        label = "Export XLSX / ODS / CSV / TSV",
                        onClick = {
                            readToolsOpen = false
                            activeModal = SheetModal.EXPORT
                        },
                    )
                    EditorSheetMenuRow(
                        icon = Icons.Rounded.Info,
                        label = "Details",
                        onClick = {
                            readToolsOpen = false
                            showFileInfoDialog = true
                        },
                    )
                    EditorSheetFooter()
                } else {
                    EditorSheetMenuRow(
                        icon = Icons.Rounded.GridView,
                        label = "Switch sheet",
                        trailingText = "${state.workbook.sheets.size} sheets",
                        onClick = {
                            readToolsOpen = false
                            showSheetSwitcher = true
                        },
                    )
                    EditorSheetMenuRow(
                        icon = Icons.Rounded.PushPin,
                        label = "Freeze panes",
                        trailingText = if (state.frozenRows > 0 || state.frozenCols > 0) "${state.frozenRows}r, ${state.frozenCols}c" else "Off",
                        onClick = {
                            readToolsOpen = false
                            showFreezeDialog = true
                        },
                    )
                    ReadingSettingsPanel(
                        brightness = readingBrightness,
                        onBrightnessChange = { readingBrightness = it },
                        keepScreenOn = keepScreenOn,
                        onKeepScreenOnChange = { keepScreenOn = it },
                        accentColor = SheetGreen,
                    )
                    EditorSheetFooter()
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    if (showFileTabs) {
        FileTabsOverlay(
            tabs = openTabs.ifEmpty { listOf(OpenTabEntry(documentId, displayName, extension.ifBlank { "xlsx" })) }
                .map { FileTabItem(it.id, it.displayName, it.extension) },
            activeId = documentId,
            accentColor = SheetGreen,
            onSelectTab = { id ->
                showFileTabs = false
                if (id != documentId) {
                    saveIfDirtySilent()
                    OpenTabsRegistry.requestSwitch(id)
                }
            },
            onCloseTab = { id ->
                OpenTabsRegistry.closeTab(id)
                if (id == documentId) {
                    showFileTabs = false
                    saveAndBack()
                }
            },
            onHome = {
                showFileTabs = false
                saveIfDirtySilent()
                OpenTabsRegistry.requestGoHome()
            },
            onCreateNew = {
                showFileTabs = false
                saveIfDirtySilent()
                OpenTabsRegistry.requestCreateNew()
            },
            onDismiss = { showFileTabs = false },
        )
    }
    } // end root Box

    if (showShareSheet) {
        ShareAsOptionsSheet(
            fileName = "$displayName.$shareExt",
            formatExtension = shareExt,
            onShareFile = {
                showShareSheet = false
                state.exportAndShare(shareExt, onShare)
            },
            onDismiss = { showShareSheet = false },
            onExportAlternate = {
                showShareSheet = false
                state.exportAndShare(if (shareExt == "csv") "xlsx" else "csv", onShare)
            },
            alternateLabel = if (shareExt == "csv") "Excel Workbook (.xlsx)" else "CSV (.csv)",
        )
    }

    if (showSheetSwitcher) {
        SheetSwitcherDialog(state = state, onDismiss = { showSheetSwitcher = false })
    }

    if (showFileInfoDialog) {
        SheetFileInfoDialog(
            displayName = displayName,
            extension = extension,
            file = file,
            state = state,
            onDismiss = { showFileInfoDialog = false },
        )
    }

    if (showChart) {
        SheetChartDialog(state = state, onDismiss = { showChart = false })
    }

    if (showFreezeDialog) {
        SheetFreezePanesDialog(state = state, onDismiss = { showFreezeDialog = false })
    }

    if (showGoToDialog) {
        SheetGoToCellDialog(
            currentRef = state.selectionRangeText,
            onJump = { ref ->
                state.jumpToCellReference(ref)
            },
            onDismiss = { showGoToDialog = false },
        )
    }

    renameTargetIndex?.let { index ->
        val currentName = state.workbook.sheets.getOrNull(index)?.name.orEmpty()
        var draftName by remember(index) { mutableStateOf(currentName) }
        AlertDialog(
            onDismissRequest = { renameTargetIndex = null },
            title = { Text("Rename sheet") },
            text = {
                OutlinedTextField(value = draftName, onValueChange = { draftName = it }, singleLine = true, label = { Text("Sheet name") })
            },
            confirmButton = {
                TextButton(onClick = {
                    state.renameSheet(index, draftName)
                    renameTargetIndex = null
                }) { Text("Rename") }
            },
            dismissButton = { TextButton(onClick = { renameTargetIndex = null }) { Text("Cancel") } },
        )
    }

    if (activeModal != SheetModal.NONE) {
        ModalBottomSheet(onDismissRequest = { activeModal = SheetModal.NONE }) {
            when (activeModal) {
                SheetModal.FORMULA_PICKER -> SheetFormulaPickerSheet(
                    state = state,
                    onSelect = { template -> state.insertFormulaTemplate(template) },
                    onDismiss = { activeModal = SheetModal.NONE },
                )
                SheetModal.SORT_FILTER -> SheetSortFilterPanel(state = state, onDismiss = { activeModal = SheetModal.NONE })
                SheetModal.NAMED_RANGES -> SheetNamedRangesPanel(state = state)
                SheetModal.FIND -> SheetFindReplaceSheet(
                    state = state,
                    onJump = { hit ->
                        if (hit.sheetIndex != state.activeSheetIndex) state.switchSheet(hit.sheetIndex)
                        state.selectCell(hit.row, hit.col)
                        state.reveal = CellKey(hit.row, hit.col)
                    },
                    onDismiss = { activeModal = SheetModal.NONE },
                )
                SheetModal.EXPORT -> SheetExportSheet(
                    onExportShare = { ext -> state.exportAndShare(ext, onShare) },
                    onExportSaf = { ext ->
                        pendingExportExt = ext
                        safExportLauncher.launch(state.suggestedExportName(ext))
                    },
                    onDismiss = { activeModal = SheetModal.NONE },
                )
                SheetModal.NONE -> Unit
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SheetTopBar(
    title: String,
    subtitle: String,
    isSaving: Boolean,
    isDirty: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    tabCount: Int,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onEnterReadMode: () -> Unit,
    onOpenTabs: () -> Unit,
    onShare: () -> Unit,
    overflowExpanded: Boolean,
    onOpenOverflow: () -> Unit,
    onDismissOverflow: () -> Unit,
    overflowContent: @Composable () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 4.dp, vertical = 6.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactBarIcon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    EditorSaveDot(isSaving = isSaving, isDirty = isDirty)
                }
                Text(
                    subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CompactBarIcon(Icons.AutoMirrored.Rounded.Undo, "Undo", onUndo, enabled = canUndo)
            CompactBarIcon(Icons.AutoMirrored.Rounded.Redo, "Redo", onRedo, enabled = canRedo)
            CompactBarIcon(
                icon = Icons.Rounded.Visibility,
                description = "Switch to read mode",
                onClick = onEnterReadMode,
            )
            EditorTabCountIcon(
                count = tabCount,
                onClick = onOpenTabs,
                modifier = Modifier.size(width = 34.dp, height = 40.dp),
            )
            CompactBarIcon(Icons.Rounded.Share, "Share options", onShare)
            Box {
                CompactBarIcon(Icons.Rounded.MoreVert, "More actions", onOpenOverflow)
                DropdownMenu(expanded = overflowExpanded, onDismissRequest = onDismissOverflow) {
                    overflowContent()
                }
            }
        }
    }
}

@Composable
private fun CompactBarIcon(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    Box(
        modifier = Modifier
            .size(width = 32.dp, height = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun FormulaBar(
    state: SheetEditorState,
    isReadMode: Boolean,
    onOpenFormulaPicker: () -> Unit,
    onOpenGoToCell: () -> Unit,
    onCommit: () -> Unit,
    onNext: () -> Unit,
    focus: FocusRequester,
    onRevert: () -> Unit,
) {
    val isFormula = state.formulaText.trimStart().startsWith("=")
    val hasPending = state.hasPendingFormulaEdit
    val accentText = sheetGreenAccentText()

    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(
                    width = if (hasPending) 1.5.dp else 1.dp,
                    color = if (hasPending) SheetGreen else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // SheetGreen cell reference pill
                    Surface(
                        onClick = onOpenGoToCell,
                        shape = RoundedCornerShape(7.dp),
                        color = sheetGreenSoftBg(),
                        border = BorderStroke(1.dp, SheetGreen.copy(alpha = 0.4f)),
                    ) {
                        Text(
                            state.selectionRangeText,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = accentText,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        )
                    }

                    // Tappable fx button
                    Surface(
                        onClick = onOpenFormulaPicker,
                        enabled = !isReadMode,
                        shape = RoundedCornerShape(7.dp),
                        color = if (isFormula) sheetGreenSoftBg() else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            1.dp,
                            if (isFormula) SheetGreen else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        Text(
                            "fx",
                            fontFamily = Newsreader,
                            fontStyle = FontStyle.Italic,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (isReadMode) accentText.copy(alpha = 0.4f) else accentText,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }

                    // Editable formula/value input
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                    ) {
                        if (state.formulaText.isEmpty()) {
                            Text(
                                if (isReadMode) "Empty cell" else "Value or formula",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        var field by remember { mutableStateOf(TextFieldValue(state.formulaText)) }
                        if (field.text != state.formulaText) field = TextFieldValue(state.formulaText, TextRange(state.formulaText.length))
                        BasicTextField(
                            value = field,
                            onValueChange = { next -> if (!isReadMode) { val changed = next.text != field.text; field = next; if (changed) state.updateFormulaText(next.text) } },
                            readOnly = isReadMode,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(SheetGreen),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next, capitalization = if (isFormula) KeyboardCapitalization.Characters else KeyboardCapitalization.Sentences, autoCorrectEnabled = false),
                            keyboardActions = KeyboardActions(onNext = { if (!isReadMode) onNext() }),
                            modifier = Modifier.fillMaxWidth().focusRequester(focus),
                        )
                    }

                    if (!isReadMode) {
                        // Explicit X (revert) / Check (commit)
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .clickable(enabled = hasPending, onClick = onRevert),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                "Revert",
                                Modifier.size(18.dp),
                                tint = if (hasPending) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
                            )
                        }
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (hasPending) SheetGreen else Color.Transparent)
                                .clickable(enabled = hasPending, onClick = onCommit),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Check,
                                "Commit",
                                Modifier.size(18.dp),
                                tint = if (hasPending) onTone(SheetGreen) else accentText.copy(alpha = 0.35f),
                            )
                        }
                    }
                }
            }

            if (state.formulaPreview.isNotEmpty() && isFormula) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Preview", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        state.formulaPreview,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (state.formulaPreview.startsWith("#")) MaterialTheme.colorScheme.error else accentText,
                    )
                }
            }

            val sug = if (isReadMode) emptyList() else state.suggestions
            if (sug.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    sug.forEach { item ->
                        SheetGreenChip(item.title, onClick = { state.insertSuggestion(item) })
                    }
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun SheetToolPanelContent(
    selectedTab: Int,
    state: SheetEditorState,
    modifier: Modifier = Modifier,
    onOpenFormulaPicker: () -> Unit,
    onOpenFind: () -> Unit,
    onOpenNamedRanges: () -> Unit,
    onOpenFreeze: () -> Unit,
    onCommitFormula: () -> Unit,
    onExportShare: (String) -> Unit,
    onExportSaf: (String) -> Unit,
) {
    when (selectedTab) {
        0 -> SheetFormatPanel(state = state, modifier = modifier)
        1 -> SheetFormulaTabPanel(state = state, onOpenFormulaPicker = onOpenFormulaPicker, onCommit = onCommitFormula, modifier = modifier)
        2 -> SheetRowsColsPanel(state = state, modifier = modifier)
        3 -> SheetDataTabPanel(state = state, onOpenFind = onOpenFind, onOpenNamedRanges = onOpenNamedRanges, modifier = modifier)
        4 -> SheetChartTabPanel(state = state, modifier = modifier)
        else -> SheetFileTabPanel(
            state = state,
            onSaveNow = { state.saveNow(silent = false) },
            onOpenFreeze = onOpenFreeze,
            onExportShare = onExportShare,
            onExportSaf = onExportSaf,
            modifier = modifier,
        )
    }
}

@Composable
private fun SheetBottomQuickDock(
    state: SheetEditorState,
    toolsOpen: Boolean,
    onToggleTools: () -> Unit,
    onDismissKeyboard: () -> Unit,
    onPicture: () -> Unit,
) {
    val style = state.selectedCell.style
    var showTextColorMenu by remember { mutableStateOf(false) }
    var showFillColorMenu by remember { mutableStateOf(false) }
    val isFrozen = state.frozenRows > 0 || state.frozenCols > 0
    val alignIcon = when (style.align) {
        CellAlign.CENTER -> Icons.Rounded.FormatAlignCenter
        CellAlign.RIGHT -> Icons.AutoMirrored.Rounded.FormatAlignRight
        else -> Icons.AutoMirrored.Rounded.FormatAlignLeft
    }

    EditorBottomDock(
        toolsActive = toolsOpen,
        onToggleTools = onToggleTools,
        accentColor = SheetGreen,
        onDismissKeyboard = onDismissKeyboard,
    ) {
        DockQuickIcon(Icons.Rounded.FormatBold, "Bold", selected = style.bold) {
            state.applyStyle { it.copy(bold = !style.bold) }
        }
        DockQuickIcon(Icons.Rounded.FormatItalic, "Italic", selected = style.italic) {
            state.applyStyle { it.copy(italic = !style.italic) }
        }
        Box {
            DockQuickColorIcon(
                icon = Icons.Rounded.FormatColorText,
                description = "Text color",
                barColor = style.foregroundArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface,
                onClick = { showTextColorMenu = true },
            )
            SheetQuickColorMenu(
                expanded = showTextColorMenu,
                title = "Text color",
                palette = SheetFgPalette,
                selectedArgb = style.foregroundArgb,
                isNoneDefault = false,
                onSelect = { argb -> state.applyStyle { it.copy(foregroundArgb = argb) } },
                onDismiss = { showTextColorMenu = false },
            )
        }
        Box {
            DockQuickColorIcon(
                icon = Icons.Rounded.FormatColorFill,
                description = "Fill color",
                barColor = style.backgroundArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.outlineVariant,
                onClick = { showFillColorMenu = true },
            )
            SheetQuickColorMenu(
                expanded = showFillColorMenu,
                title = "Cell fill",
                palette = SheetBgPalette,
                selectedArgb = style.backgroundArgb,
                isNoneDefault = true,
                onSelect = { argb -> state.applyStyle { it.copy(backgroundArgb = argb) } },
                onDismiss = { showFillColorMenu = false },
            )
        }
        DockQuickIcon(alignIcon, "Cycle alignment", selected = style.align != CellAlign.AUTO) {
            state.cycleAlignment()
        }
        // AutoSum sigma
        Box(
            Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(sheetGreenSoftBg())
                .clickable { state.insertFormulaTemplate(state.suggestedAutoSumFormula()) },
            contentAlignment = Alignment.Center,
        ) {
            Text("Σ", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = sheetGreenAccentText())
        }
        DockQuickIcon(Icons.Rounded.BorderAll, "Borders", selected = style.borders != 0) { state.setBorders(if (style.borders == 0) true else null) }
        DockQuickIcon(Icons.AutoMirrored.Rounded.WrapText, "Wrap text", selected = style.wrap) { state.applyStyle { it.copy(wrap = !style.wrap) } }
        DockQuickIcon(Icons.Rounded.CallMerge, "Merge cells", selected = state.selectionMerged, onClick = state::toggleMerge)
        DockQuickIcon(Icons.Rounded.Image, "Picture", onClick = onPicture)
        DockQuickIcon(Icons.Rounded.TableRows, "Insert row", onClick = { state.insertRow(state.selectedKey.row + 1) })
        DockQuickIcon(Icons.Rounded.ViewColumn, "Insert column", onClick = { state.insertColumn(state.selectedKey.col + 1) })
        DockQuickIcon(Icons.Rounded.PushPin, "Toggle freeze", selected = isFrozen, onClick = state::toggleFreezeRowOne)
    }
}

@Composable
private fun DockQuickIcon(
    icon: ImageVector,
    description: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val accentText = sheetGreenAccentText()
    Box(
        Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) sheetGreenSoftBg() else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (selected) accentText else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun DockQuickColorIcon(
    icon: ImageVector,
    description: String,
    barColor: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(17.dp))
            Box(Modifier.width(16.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(barColor))
        }
    }
}

@Composable
private fun SheetTabsBar(
    state: SheetEditorState,
    isReadMode: Boolean,
    onRename: (Int) -> Unit,
) {
    val accentText = sheetGreenAccentText()
    var menuForIndex by remember { mutableStateOf<Int?>(null) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                Modifier.fillMaxWidth().height(38.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    Modifier.weight(1f).fillMaxHeight().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    state.workbook.sheets.forEachIndexed { index, sheet ->
                        val active = index == state.activeSheetIndex
                        Box(
                            Modifier
                                .fillMaxHeight()
                                .background(if (active) MaterialTheme.colorScheme.surface else Color.Transparent)
                                .clickable {
                                    if (active && !isReadMode) menuForIndex = index
                                    else state.switchSheet(index)
                                },
                        ) {
                            Row(
                                Modifier.fillMaxHeight().padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    sheet.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    color = if (active) accentText else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                                if (active && !isReadMode) {
                                    Icon(
                                        Icons.Rounded.ArrowDropDown,
                                        "Sheet options",
                                        Modifier.size(16.dp),
                                        tint = accentText,
                                    )
                                }
                            }
                            if (active) {
                                Box(
                                    Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(2.5.dp)
                                        .background(SheetGreen),
                                )
                            }
                            if (menuForIndex == index) {
                                DropdownMenu(
                                    expanded = true,
                                    onDismissRequest = { menuForIndex = null },
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Rename") },
                                        leadingIcon = { Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)) },
                                        onClick = {
                                            menuForIndex = null
                                            onRename(index)
                                        },
                                    )
                                    if (state.workbook.sheets.size > 1) {
                                        DropdownMenuItem(
                                            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                                            leadingIcon = {
                                                Icon(Icons.Rounded.DeleteOutline, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                                            },
                                            onClick = {
                                                menuForIndex = null
                                                state.deleteSheet(index)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        Box(Modifier.width(0.5.dp).height(20.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    }
                }
                if (!isReadMode) {
                    Box(Modifier.width(0.5.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                    Box(
                        Modifier
                            .size(width = 42.dp, height = 38.dp)
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable(onClick = state::addSheet),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.Add, "Add sheet", Modifier.size(20.dp), tint = accentText)
                    }
                }
            }
        }
    }
}
