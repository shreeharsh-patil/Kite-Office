package com.kiteoffice.feature.home

import androidx.compose.material.icons.outlined.Summarize
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material.icons.outlined.BrandingWatermark
import androidx.compose.material.icons.outlined.Compress
import androidx.compose.material.icons.outlined.FormatListNumbered
import androidx.compose.material.icons.outlined.Article
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.FilePresent
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShortText
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.design.DocInk
import com.kiteoffice.core.design.DocInkSoft
import com.kiteoffice.core.design.EmptyState
import com.kiteoffice.core.design.KiteAction
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteChip
import com.kiteoffice.core.design.KiteDuotoneGlyph
import com.kiteoffice.core.design.KiteFileTile
import com.kiteoffice.core.design.KiteGlyphKind
import com.kiteoffice.core.design.KiteGlyphTile
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.core.design.KiteListGroup
import com.kiteoffice.core.design.KiteListRow
import com.kiteoffice.core.design.KiteMark
import com.kiteoffice.core.design.KiteSearchField
import com.kiteoffice.core.design.KiteSectionHeader
import com.kiteoffice.core.design.KiteSegmented
import com.kiteoffice.core.design.KiteSignal
import com.kiteoffice.core.design.KiteToolTile
import com.kiteoffice.core.design.KiteTrayCard
import com.kiteoffice.core.design.PdfRed
import com.kiteoffice.core.design.PdfRedSoft
import com.kiteoffice.core.design.SheetGreen
import com.kiteoffice.core.design.SheetGreenSoft
import com.kiteoffice.core.design.SlidesOrange
import com.kiteoffice.core.design.SlidesOrangeSoft
import com.kiteoffice.core.design.ToolTone
import com.kiteoffice.core.design.formatAccentColor
import com.kiteoffice.core.design.formatSoftColor
import com.kiteoffice.core.design.kitePressable
import com.kiteoffice.core.design.onTone
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.core.data.DocumentEntity
import java.util.Locale

internal val PageGutter = 20.dp
internal val DockClearance = 112.dp

@Composable
private fun columnsFor(compact: Int, medium: Int, expanded: Int): Int {
    val w = LocalConfiguration.current.screenWidthDp
    return if (w >= 840) expanded else if (w >= 600) medium else compact
}

/** Page title with the two workspace actions that are reachable from everywhere. */
@Composable
internal fun PageHeader(
    title: String,
    hasNotice: Boolean,
    onOpenActivity: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val cs = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.displaySmall, color = cs.onBackground)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
        Box {
            KiteIconButton(Icons.Rounded.History, "Activity", onOpenActivity)
            if (hasNotice) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(8.dp).clip(CircleShape).background(KiteSignal))
        }
        KiteIconButton(Icons.Outlined.Settings, "Settings", onOpenSettings)
    }
}

// ---- Home ---------------------------------------------------------------------------------

@Composable
internal fun RecentTabContent(
    state: HomeUiState,
    onOpenActivity: () -> Unit,
    onOpenSettings: () -> Unit,
    onQueryChange: (String) -> Unit,
    onCreate: (DocumentKind, String) -> Unit,
    onScan: () -> Unit,
    onSubTabChange: (RecentSubTab) -> Unit,
    onLayoutChange: (FilesLayoutMode) -> Unit,
    onFilterChange: (FileFilter) -> Unit,
    onOpenDocument: (DocumentEntity) -> Unit,
    onImport: () -> Unit,
    onTriggerTool: (String) -> Unit,
    entries: List<LibraryItem>,
    library: PhoneLibrary,
    onAllowAccess: () -> Unit,
    phoneActions: PhoneActions,
    actions: DocActions,
) {
    val cs = MaterialTheme.colorScheme
    var filterMenuOpen by remember { mutableStateOf(false) }
    val gridColumns = columnsFor(2, 3, 4)
    val searching = state.query.isNotBlank()
    val matchingTools = remember(state.query) { ToolIndex.search(state.query) }
    val continueDoc = state.recentDocuments.firstOrNull()?.takeIf {
        !searching && state.recentSubTab != RecentSubTab.STARRED && state.recentFilter == FileFilter.ALL
    }

    val everything = state.recentSubTab == RecentSubTab.ALL || searching
    val shownEntries = remember(entries, state.recentFilter, state.query) { entries.narrow(state.recentFilter, state.query) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding().imePadding(),
        contentPadding = PaddingValues(bottom = DockClearance),
    ) {
        item(key = "header") {
            Column(Modifier.padding(horizontal = PageGutter)) {
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    KiteMark(size = 34.dp, light = isDarkUi())
                    Spacer(Modifier.width(11.dp))
                    Text("Kite", style = MaterialTheme.typography.titleLarge, color = cs.onBackground, modifier = Modifier.weight(1f))
                    Box {
                        KiteIconButton(Icons.Rounded.History, "Activity", onOpenActivity)
                        if (state.draftFileNames.isNotEmpty()) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(8.dp).clip(CircleShape).background(KiteSignal))
                    }
                    KiteIconButton(Icons.Outlined.Settings, "Settings", onOpenSettings)
                }
                Spacer(Modifier.height(12.dp))
                KiteSearchField(state.query, onQueryChange, "Search files and tools")
            }
        }

        if (!library.hasAccess && !searching) {
            item(key = "access") { PhoneAccessCard(onAllowAccess, Modifier.padding(horizontal = PageGutter).padding(top = 18.dp)) }
        }

        if (!searching) {
            item(key = "create") {
                Column {
                    Spacer(Modifier.height(24.dp))
                    KiteSectionHeader("Start something", Modifier.padding(horizontal = PageGutter))
                    Spacer(Modifier.height(12.dp))
                    LazyRow(contentPadding = PaddingValues(horizontal = PageGutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        item { CreateCard("Document", DocInkSoft, KiteGlyphKind.DOC) { onCreate(DocumentKind.WORD, "docx") } }
                        item { CreateCard("Scan", cs.surfaceVariant, KiteGlyphKind.SCANNER, onScan) }
                        item { CreateCard("Spreadsheet", SheetGreenSoft, KiteGlyphKind.XLS) { onCreate(DocumentKind.SHEET, "xlsx") } }
                        item { CreateCard("Slides", SlidesOrangeSoft, KiteGlyphKind.PPT) { onCreate(DocumentKind.SLIDES, "pptx") } }
                        item { CreateCard("PDF", PdfRedSoft, KiteGlyphKind.PDF) { onCreate(DocumentKind.PDF, "pdf") } }
                    }
                }
            }
        }

        if (continueDoc != null) {
            item(key = "continue") {
                Column(Modifier.padding(horizontal = PageGutter)) {
                    Spacer(Modifier.height(26.dp))
                    KiteSectionHeader("Pick up where you left off")
                    Spacer(Modifier.height(12.dp))
                    ContinueCard(continueDoc, continueDoc.fileName in state.draftFileNames) { onOpenDocument(continueDoc) }
                }
            }
        }

        if (matchingTools.isNotEmpty()) {
            item(key = "tools") {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = PageGutter, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    matchingTools.forEach { (key, label) -> KiteChip(label, onClick = { onTriggerTool(key) }) }
                }
            }
        }

        item(key = "listHeader") {
            Row(
                Modifier.fillMaxWidth().padding(start = PageGutter, end = PageGutter - 6.dp, top = 26.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KiteSegmented(
                    options = RecentSubTab.entries.map { it.label },
                    selectedIndex = RecentSubTab.entries.indexOf(state.recentSubTab),
                    onSelect = { onSubTabChange(RecentSubTab.entries[it]) },
                    modifier = Modifier.width(276.dp),
                )
                Spacer(Modifier.weight(1f))
                if (!everything) Box {
                    KiteIconButton(Icons.Rounded.Tune, "Filter and view options", { filterMenuOpen = true })
                    RecentFilterDropdown(
                        expanded = filterMenuOpen,
                        layoutMode = state.recentLayoutMode,
                        activeFilter = state.recentFilter,
                        onDismiss = { filterMenuOpen = false },
                        onLayoutChange = onLayoutChange,
                        onFilterChange = onFilterChange,
                    )
                }
            }
        }

        item(key = "types") { TypeChips(state.recentFilter, onFilterChange, Modifier.padding(bottom = 12.dp)) }

        if (everything && library.scanning) {
            item(key = "scanning") {
                Column(Modifier.padding(horizontal = PageGutter).padding(bottom = 10.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp))
                    if (library.files.isEmpty()) Text("Looking for documents on this phone…", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }

        if (everything && shownEntries.isNotEmpty()) {
            libraryItems(shownEntries, state.draftFileNames, onOpenDocument, actions, phoneActions)
        } else if (everything && library.scanning) {
            // The progress line above already explains the wait.
        } else if (everything || state.recentDocuments.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    icon = if (searching) Icons.Rounded.Search else if (state.recentSubTab == RecentSubTab.STARRED) Icons.Rounded.StarOutline else Icons.Outlined.FileOpen,
                    title = when {
                        searching -> "No files match"
                        state.recentSubTab == RecentSubTab.STARRED -> "No starred files"
                        state.recentFilter != FileFilter.ALL -> "No ${state.recentFilter.label.lowercase(Locale.ROOT)} files"
                        else -> "No files yet"
                    },
                    message = when {
                        searching -> "Nothing here is called \"${state.query}\"."
                        state.recentSubTab == RecentSubTab.STARRED -> "Open the menu on any file and choose Star to keep it here."
                        else -> "Start one above, or bring in a file from this phone."
                    },
                    action = {
                        if (searching) KiteButton("Clear search", { onQueryChange("") }, compact = true)
                        else if (state.recentSubTab == RecentSubTab.RECENT) KiteButton("Open a file", onImport, compact = true)
                    },
                )
            }
        } else {
            documentItems(state.recentDocuments, state.recentLayoutMode, gridColumns, state.draftFileNames, emptySet(), "home", onOpenDocument, { actions.onMove(it) }, actions)
        }
    }
}

/** Everything the per-file menu can do, bundled so lists do not need ten separate parameters. */
internal class DocActions(
    val onOpen: (DocumentEntity) -> Unit,
    val onPin: (DocumentEntity) -> Unit,
    val onFavorite: (DocumentEntity) -> Unit,
    val onRename: (DocumentEntity) -> Unit,
    val onCopy: (DocumentEntity) -> Unit,
    val onMove: (DocumentEntity) -> Unit,
    val onExport: (DocumentEntity) -> Unit,
    val onShare: (DocumentEntity) -> Unit,
    val onInfo: (DocumentEntity) -> Unit,
    val onDelete: (DocumentEntity) -> Unit,
)

internal fun androidx.compose.foundation.lazy.LazyListScope.documentItems(
    docs: List<DocumentEntity>,
    layout: FilesLayoutMode,
    gridColumns: Int,
    drafts: Set<String>,
    selectedIds: Set<Long>,
    keyPrefix: String,
    onClick: (DocumentEntity) -> Unit,
    onLongClick: (DocumentEntity) -> Unit,
    actions: DocActions,
) {
    if (layout == FilesLayoutMode.LIST) {
        itemsIndexed(docs, key = { _, d -> "$keyPrefix-${d.id}" }) { index, doc ->
            // One continuous plate: only the first and last rows round their outer corners.
            val cs = MaterialTheme.colorScheme
            val top = if (index == 0) 22.dp else 0.dp
            val bottom = if (index == docs.lastIndex) 22.dp else 0.dp
            val shape = RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
            Column(Modifier.padding(horizontal = PageGutter).clip(shape).background(cs.surface)) {
                CompactDocRow(
                    doc = doc,
                    selected = doc.id in selectedIds,
                    selectionMode = selectedIds.isNotEmpty(),
                    hasDraft = doc.fileName in drafts,
                    onClick = { onClick(doc) },
                    onLongClick = { onLongClick(doc) },
                    actions = actions,
                )
                if (index != docs.lastIndex) HorizontalDivider(Modifier.padding(start = 66.dp, end = 16.dp), thickness = 1.dp, color = cs.outlineVariant)
            }
        }
    } else {
        val rows = docs.chunked(gridColumns)
        itemsIndexed(rows, key = { i, r -> "$keyPrefix-grid-$i-${r.first().id}" }) { _, rowDocs ->
            Row(Modifier.fillMaxWidth().padding(horizontal = PageGutter, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                rowDocs.forEach { doc ->
                    Box(Modifier.weight(1f)) {
                        CompactDocGridCard(
                            doc = doc,
                            selected = doc.id in selectedIds,
                            selectionMode = selectedIds.isNotEmpty(),
                            hasDraft = doc.fileName in drafts,
                            onClick = { onClick(doc) },
                            onLongClick = { onLongClick(doc) },
                            actions = actions,
                        )
                    }
                }
                repeat(gridColumns - rowDocs.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CreateCard(label: String, tray: Color, glyph: KiteGlyphKind, onClick: () -> Unit) {
    KiteTrayCard(
        onClick = onClick,
        modifier = Modifier.width(124.dp),
        trayHeight = 92.dp,
        trayColor = tray,
        tray = { KiteDuotoneGlyph(glyph, size = if (glyph == KiteGlyphKind.SCANNER) 34.dp else 50.dp) },
        caption = { Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}

@Composable
private fun ContinueCard(doc: DocumentEntity, hasDraft: Boolean, onOpen: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .kitePressable(shape, onClick = onOpen)
            .background(cs.surface)
            .border(1.dp, cs.outlineVariant, shape)
            .padding(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(width = 104.dp, height = 104.dp).clip(RoundedCornerShape(18.dp)).background(formatSoftColor(doc.extension)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            PagePreview(formatAccentColor(doc.extension), doc.kind, Modifier.size(width = 70.dp, height = 84.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(doc.displayName, style = MaterialTheme.typography.titleMedium, color = cs.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(
                if (hasDraft) "Unsaved changes" else "Edited ${TextFormats.relativeTime(doc.modifiedAt)}",
                style = MaterialTheme.typography.bodySmall,
                color = if (hasDraft) KiteSignal else cs.onSurfaceVariant,
            )
        }
        Box(Modifier.padding(end = 10.dp).size(44.dp).clip(CircleShape).background(KiteAction), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Continue", Modifier.size(20.dp), tint = onTone(KiteAction))
        }
    }
}

/** A sheet of paper rising out of a tray, with a layout that hints at the file type. */
@Composable
private fun PagePreview(pigment: Color, kind: String, modifier: Modifier = Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp)).background(Color.White)) {
        val line = Color(0xFFD9D9D4)
        val ink = if (pigment.red > 0.8f && pigment.blue > 0.7f) Color(0xFF2B2B29) else pigment
        when (kind) {
            DocumentKind.SHEET.name -> artGrid(ink, line, inset = 0.1f)
            DocumentKind.SLIDES.name -> {
                drawRoundRect(ink, Offset(size.width * .12f, size.height * .14f), Size(size.width * .76f, size.height * .34f), CornerRadius(6f))
                bar(line, .12f, .60f, .76f, .045f); bar(line, .12f, .74f, .5f, .045f)
            }
            else -> artText(ink, line)
        }
    }
}

// ---- Files --------------------------------------------------------------------------------

@Composable
internal fun FilesHubOverview(
    state: HomeUiState,
    onOpenActivity: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLocation: (FileViewMode, FileFilter) -> Unit,
    onImport: () -> Unit,
    onPickExternalFolder: () -> Unit,
    entries: List<LibraryItem>,
    library: PhoneLibrary,
    onAllowAccess: () -> Unit,
    onOpenPlace: (LibraryPlace) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val groups = remember(entries) {
        listOf(
            FileFilter.PDF to KiteGlyphKind.PDF,
            FileFilter.WORD to KiteGlyphKind.DOC,
            FileFilter.SHEET to KiteGlyphKind.XLS,
            FileFilter.SLIDES to KiteGlyphKind.PPT,
            FileFilter.TXT to KiteGlyphKind.TXT,
        ).map { (filter, glyph) -> entries.filter { PhoneStorage.matches(it.extension, filter) }.let { list -> Triple(filter, glyph, list.size to list.sumOf { it.sizeBytes }) } }
    }
    val folders = remember(library.files) {
        library.files.groupBy { it.path.substringBeforeLast('/') }.map { (path, files) -> Triple(path, files.first().folder, files.size) }.sortedByDescending { it.third }.take(12)
    }
    val tones = listOf(PdfRed, DocInk, SheetGreen, SlidesOrange, ToolTone)

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = PageGutter, end = PageGutter, bottom = DockClearance),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { PageHeader("Files", state.draftFileNames.isNotEmpty(), onOpenActivity, onOpenSettings) }
        if (!library.hasAccess) item { PhoneAccessCard(onAllowAccess) }
        item {
            // Storage: one bar, divided by what is actually using the space.
            KiteListGroup {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(TextFormats.bytes(entries.sumOf { it.sizeBytes }), style = MaterialTheme.typography.headlineLarge, color = cs.onSurface)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "in ${entries.size} document${if (entries.size == 1) "" else "s"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp).weight(1f),
                        )
                        if (state.deviceStorage.freeBytes > 0L) {
                            Text("${TextFormats.bytes(state.deviceStorage.freeBytes)} free", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(cs.surfaceVariant), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        val total = groups.sumOf { it.third.second }
                        if (total > 0L) groups.forEachIndexed { i, g ->
                            val share = g.third.second.toFloat() / total
                            if (share > 0f) Box(Modifier.weight(share.coerceAtLeast(0.03f)).height(12.dp).background(tones[i], RectangleShape))
                        }
                    }
                }
            }
        }
        item {
            KiteListGroup {
                groups.forEachIndexed { i, (filter, glyph, stats) ->
                    KiteListRow(
                        title = filter.label,
                        onClick = { onOpenPlace(LibraryPlace(filter.label, filter)) },
                        leading = { KiteGlyphTile(glyph, size = 36.dp) },
                        trailing = { Text("${stats.first}", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant) },
                    )
                    if (i != groups.lastIndex) HorizontalDivider(Modifier.padding(start = 64.dp, end = 16.dp), color = cs.outlineVariant)
                }
            }
        }
        if (folders.isNotEmpty()) {
            item { KiteSectionHeader("Folders", Modifier.padding(top = 14.dp)) }
            item {
                KiteListGroup {
                    folders.forEach { (path, name, count) ->
                        KiteListRow(
                            title = name.ifBlank { "Phone storage" },
                            onClick = { onOpenPlace(LibraryPlace(name.ifBlank { "Phone storage" }, folderPath = path)) },
                            leading = { KiteGlyphTile(KiteGlyphKind.FOLDER, size = 40.dp) },
                            trailing = { Text("$count", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant) },
                        )
                    }
                }
            }
        }
        item { KiteSectionHeader("Places", Modifier.padding(top = 14.dp)) }
        item {
            KiteListGroup {
                KiteListRow("Saved in Kite", { onOpenLocation(FileViewMode.WORKSPACE, FileFilter.ALL) }, subtitle = "Files you made or edited here", leading = { KiteGlyphTile(KiteGlyphKind.DEVICE, size = 40.dp) })
                KiteListRow("Drive and other sources", onImport, subtitle = "Open a file from any app that offers files", leading = { KiteGlyphTile(KiteGlyphKind.DOWNLOAD, size = 40.dp) })
                if (!library.hasAccess) KiteListRow(
                    if (state.externalTreeUri != null) "Linked folder" else "Link one folder",
                    { if (state.externalTreeUri != null) onOpenLocation(FileViewMode.EXTERNAL, FileFilter.ALL) else onPickExternalFolder() },
                    subtitle = "Instead of allowing access to all files",
                    leading = { KiteGlyphTile(if (state.externalTreeUri != null) KiteGlyphKind.FOLDER else KiteGlyphKind.ADD_FOLDER, size = 40.dp) },
                )
            }
        }
    }
}

// ---- Templates ----------------------------------------------------------------------------

@Composable
internal fun TemplatesTabContent(
    state: HomeUiState,
    onOpenActivity: () -> Unit,
    onOpenSettings: () -> Unit,
    onTemplateClick: (DocTemplate) -> Unit,
) {
    var category by remember { mutableStateOf(TemplateCategory.ALL) }
    val columns = columnsFor(2, 3, 4)
    val templates = remember(category) { KiteCatalog.templates.filter { category == TemplateCategory.ALL || it.category == category } }

    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(bottom = DockClearance),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { PageHeader("Templates", state.draftFileNames.isNotEmpty(), onOpenActivity, onOpenSettings, Modifier.padding(horizontal = PageGutter)) }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = PageGutter), horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                items(listOf(TemplateCategory.ALL) + KiteCatalog.discoverCategories) { c ->
                    KiteChip(c.label, selected = category == c, onClick = { category = c })
                }
            }
        }
        items(templates.chunked(columns), key = { it.first().id.name }) { row ->
            Row(Modifier.padding(horizontal = PageGutter).animateItem(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t ->
                    KiteTrayCard(
                        onClick = { onTemplateClick(t) },
                        modifier = Modifier.weight(1f),
                        trayHeight = 128.dp,
                        trayColor = formatSoftColor(t.extension),
                        tray = { TemplateArt(t, Modifier.align(Alignment.BottomCenter)) },
                        caption = {
                            Column {
                                Text(t.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(t.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        },
                    )
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

private fun DrawScope.bar(color: Color, x: Float, y: Float, w: Float, h: Float) =
    drawRoundRect(color, Offset(size.width * x, size.height * y), Size(size.width * w, size.height * h), CornerRadius(size.height * h / 2))

private fun DrawScope.artText(ink: Color, line: Color) {
    bar(ink, .12f, .12f, .52f, .06f)
    listOf(.27f to .76f, .38f to .70f, .49f to .76f, .60f to .44f, .75f to .72f, .86f to .76f).forEach { (y, w) -> bar(line, .12f, y, w, .034f) }
}

private fun DrawScope.artGrid(ink: Color, line: Color, inset: Float) {
    val l = size.width * inset
    val t = size.height * inset
    val w = size.width - 2 * l
    val rows = 6
    val rh = (size.height - t) / rows
    drawRoundRect(ink, Offset(l, t), Size(w, rh * 0.8f), CornerRadius(4f))
    for (r in 1..rows) drawLine(line, Offset(l, t + rh * r), Offset(l + w, t + rh * r), 2f)
    for (c in 1..2) drawLine(line, Offset(l + w * c / 3f, t + rh), Offset(l + w * c / 3f, size.height), 2f)
}

/** Miniature of what each template opens with. */
@Composable
private fun TemplateArt(template: DocTemplate, modifier: Modifier = Modifier) {
    val ink = when (template.kind) {
        DocumentKind.SHEET -> Color(0xFF1C6B49)
        DocumentKind.SLIDES -> Color(0xFFB0650A)
        DocumentKind.PDF -> Color(0xFFB5341C)
        else -> Color(0xFF2B2B29)
    }
    val line = Color(0xFFDADAD5)
    val wide = template.kind == DocumentKind.SLIDES
    val frame = if (wide) modifier.padding(horizontal = 14.dp).padding(bottom = 22.dp).fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))
    else modifier.size(width = 92.dp, height = 108.dp).clip(RoundedCornerShape(topStart = 9.dp, topEnd = 9.dp))
    Canvas(frame.background(Color.White)) {
        when (template.id) {
            TemplateId.RESUME_WORD -> {
                drawRect(ink, Offset.Zero, Size(size.width * .32f, size.height))
                drawCircle(Color.White, size.width * .085f, Offset(size.width * .16f, size.height * .16f))
                listOf(.34f, .44f, .54f).forEach { bar(Color.White.copy(alpha = .45f), .07f, it, .18f, .03f) }
                bar(ink, .41f, .12f, .44f, .055f)
                listOf(.24f to .5f, .33f to .46f, .50f to .5f, .59f to .42f, .76f to .5f, .85f to .36f).forEach { (y, w) -> bar(line, .41f, y, w, .032f) }
            }
            TemplateId.STUDY_NOTES_WORD -> {
                drawLine(Color(0xFFE2461F), Offset(size.width * .2f, 0f), Offset(size.width * .2f, size.height), 2.5f)
                bar(ink, .28f, .12f, .46f, .055f)
                listOf(.28f, .40f, .52f, .64f, .76f, .88f).forEach { drawLine(line, Offset(0f, size.height * it), Offset(size.width, size.height * it), 2f) }
            }
            TemplateId.MEETING_NOTES_WORD -> {
                bar(ink, .12f, .12f, .56f, .06f)
                listOf(.30f, .46f, .62f, .78f).forEachIndexed { i, y ->
                    val box = size.width * .09f
                    drawRoundRect(ink, Offset(size.width * .12f, size.height * y), Size(box, box), CornerRadius(4f), style = if (i < 2) androidx.compose.ui.graphics.drawscope.Fill else Stroke(3f))
                    bar(line, .28f, y + .022f, if (i % 2 == 0) .58f else .44f, .034f)
                }
            }
            TemplateId.REPORT_WORD -> {
                drawRect(ink, Offset.Zero, Size(size.width, size.height * .30f))
                bar(Color.White, .12f, .10f, .5f, .055f); bar(Color.White.copy(alpha = .5f), .12f, .20f, .3f, .03f)
                listOf(.40f to .76f, .50f to .70f).forEach { (y, w) -> bar(line, .12f, y, w, .034f) }
                listOf(.18f, .30f, .24f, .36f).forEachIndexed { i, h -> drawRect(if (i == 3) Color(0xFFE2461F) else line, Offset(size.width * (.14f + i * .19f), size.height * (1f - h)), Size(size.width * .13f, size.height * h)) }
            }
            TemplateId.LETTER_WORD -> {
                bar(line, .60f, .10f, .28f, .03f); bar(line, .66f, .16f, .22f, .03f)
                bar(ink, .12f, .30f, .34f, .045f)
                listOf(.42f to .76f, .51f to .72f, .60f to .76f, .69f to .40f).forEach { (y, w) -> bar(line, .12f, y, w, .032f) }
                drawLine(ink, Offset(size.width * .12f, size.height * .90f), Offset(size.width * .40f, size.height * .84f), 4f, StrokeCap.Round)
            }
            TemplateId.BLANK_WORD -> drawLine(Color(0xFFE2461F), Offset(size.width * .14f, size.height * .12f), Offset(size.width * .14f, size.height * .22f), 4f, StrokeCap.Round)
            TemplateId.BUDGET_SHEET -> {
                artGrid(ink, line, .1f)
                listOf(.25f, .4f, .33f).forEachIndexed { i, h -> drawRect(ink.copy(alpha = .35f + i * .2f), Offset(size.width * (.45f + i * .15f), size.height * (.96f - h)), Size(size.width * .11f, size.height * h)) }
            }
            TemplateId.PROJECT_TRACKER_SHEET -> {
                bar(ink, .1f, .1f, .8f, .1f)
                listOf(.10f to .45f, .25f to .4f, .40f to .5f, .30f to .3f).forEachIndexed { i, (x, w) ->
                    val y = .30f + i * .16f
                    bar(line, .1f, y + .12f, .8f, .008f)
                    bar(if (i == 1) Color(0xFFE2461F) else ink.copy(alpha = .75f), x, y, w, .07f)
                }
            }
            TemplateId.BLANK_SHEET -> {
                artGrid(line, line, .1f)
                drawRect(ink, Offset(size.width * .1f, size.height * .26f), Size(size.width * .267f, size.height * .15f), style = Stroke(5f))
            }
            TemplateId.PITCH_DECK_SLIDES -> {
                drawRect(Color(0xFF1B1B1A))
                bar(Color.White, .09f, .30f, .56f, .12f); bar(Color.White.copy(alpha = .4f), .09f, .52f, .36f, .06f)
                drawCircle(Color(0xFFEFA94A), size.height * .23f, Offset(size.width * .82f, size.height * .66f))
            }
            TemplateId.STATUS_UPDATE_SLIDES -> {
                bar(ink, .08f, .12f, .4f, .09f)
                listOf(.08f, .37f, .66f).forEachIndexed { i, x -> drawRoundRect(if (i == 0) ink else ink.copy(alpha = .18f), Offset(size.width * x, size.height * .36f), Size(size.width * .26f, size.height * .48f), CornerRadius(8f)) }
            }
            TemplateId.BLANK_SLIDES -> { bar(line, .28f, .40f, .44f, .1f); bar(line, .36f, .58f, .28f, .06f) }
            TemplateId.PDF_FROM_IMAGES -> {
                drawRoundRect(line, Offset(size.width * .16f, size.height * .16f), Size(size.width * .68f, size.height * .62f), CornerRadius(6f))
                val y = size.height * .5f
                drawLine(ink, Offset(size.width * .06f, y), Offset(size.width * .94f, y), 5f, StrokeCap.Round)
            }
            TemplateId.BLANK_PDF -> { bar(ink, .12f, .12f, .4f, .055f); bar(line, .12f, .26f, .76f, .01f) }
        }
    }
}

// ---- Tools --------------------------------------------------------------------------------

internal data class ToolEntry(val key: String, val label: String, val icon: ImageVector)

/** One list of tools drives both the Tools page and search, so neither can go stale. */
internal object ToolIndex {
    val sections: List<Pair<String, List<ToolEntry>>> = listOf(
        "Scan and recognise" to listOf(
            ToolEntry("camera", "Scan paper", Icons.Outlined.DocumentScanner),
            ToolEntry("phototext", "Text from photo", Icons.Outlined.FindInPage),
            ToolEntry("searchable", "Searchable PDF", Icons.Outlined.ManageSearch),
        ),
        "Convert" to listOf(
            ToolEntry("scan", "Photos to PDF", Icons.Outlined.PhotoLibrary),
            ToolEntry("towords", "PDF to Word", Icons.Outlined.Article),
            ToolEntry("toimages", "PDF to images", Icons.Outlined.Image),
            ToolEntry("convert", "Change format", Icons.Outlined.SwapHoriz),
            ToolEntry("insight", "Copy PDF text", Icons.Outlined.ContentCopy),
            ToolEntry("ai", "Summarise", Icons.Outlined.Summarize),
        ),
        "Arrange a PDF" to listOf(
            ToolEntry("merge", "Merge", Icons.AutoMirrored.Rounded.CallMerge),
            ToolEntry("split", "Split", Icons.Outlined.ContentCut),
            ToolEntry("extract", "Extract pages", Icons.Outlined.FilePresent),
            ToolEntry("rotate", "Rotate", Icons.Outlined.RotateRight),
            ToolEntry("numbers", "Page numbers", Icons.Outlined.FormatListNumbered),
            ToolEntry("compress", "Make smaller", Icons.Outlined.Compress),
        ),
        "Sign and protect" to listOf(
            ToolEntry("sign", "Sign and fill", Icons.Outlined.Draw),
            ToolEntry("watermark", "Watermark", Icons.Outlined.BrandingWatermark),
            ToolEntry("protect", "Add password", Icons.Outlined.Lock),
            ToolEntry("unlock", "Remove password", Icons.Outlined.LockOpen),
        ),
    )

    fun search(query: String): List<Pair<String, String>> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.length < 2) return emptyList()
        return sections.flatMap { it.second }.filter { q in it.label.lowercase(Locale.ROOT) || q in it.key }.map { it.key to it.label }
    }
}

@Composable
internal fun ToolsTabContent(state: HomeUiState, onOpenActivity: () -> Unit, onOpenSettings: () -> Unit, onTool: (String) -> Unit) {
    val columns = columnsFor(3, 5, 6)
    LazyColumn(
        modifier = Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = PageGutter, end = PageGutter, bottom = DockClearance),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { PageHeader("Tools", state.draftFileNames.isNotEmpty(), onOpenActivity, onOpenSettings) }
        ToolIndex.sections.forEach { (title, tools) ->
            item(key = title) { KiteSectionHeader(title, Modifier.padding(top = 16.dp)) }
            items(tools.chunked(columns), key = { it.first().key }) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { t -> KiteToolTile(t.icon, t.label, { onTool(t.key) }, Modifier.weight(1f)) }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Create sheet: large targets for new files, then ways to bring something in. */
@Composable
internal fun CreateSheetContent(onNew: (DocumentKind, String) -> Unit, onScan: () -> Unit, onPhotos: () -> Unit, onImport: () -> Unit, onTemplates: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = PageGutter).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("New file", style = MaterialTheme.typography.headlineMedium, color = cs.onSurface, modifier = Modifier.padding(bottom = 6.dp))
        listOf(
            listOf(Triple("Document", KiteGlyphKind.DOC, DocumentKind.WORD to "docx"), Triple("Spreadsheet", KiteGlyphKind.XLS, DocumentKind.SHEET to "xlsx")),
            listOf(Triple("Slides", KiteGlyphKind.PPT, DocumentKind.SLIDES to "pptx"), Triple("PDF", KiteGlyphKind.PDF, DocumentKind.PDF to "pdf")),
        ).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (label, glyph, target) ->
                    Row(
                        Modifier
                            .weight(1f)
                            .kitePressable(RoundedCornerShape(20.dp)) { onNew(target.first, target.second) }
                            .background(formatSoftColor(target.second))
                            .padding(horizontal = 14.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        KiteDuotoneGlyph(glyph, size = 36.dp)
                        Text(label, style = MaterialTheme.typography.titleSmall, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        KiteListGroup(Modifier.padding(top = 4.dp)) {
            KiteListRow("Scan paper with the camera", onScan, leading = { KiteGlyphTile(KiteGlyphKind.SCANNER, size = 38.dp) })
            KiteListRow("Turn photos into a PDF", onPhotos, leading = { KiteGlyphTile(KiteGlyphKind.IMAGES, size = 38.dp) })
            KiteListRow("Open a file from this phone", onImport, leading = { KiteGlyphTile(KiteGlyphKind.DOWNLOAD, size = 38.dp) })
            KiteListRow("Plain text note", { onNew(DocumentKind.WORD, "txt") }, leading = { KiteFileTile("txt", size = 34.dp) })
            KiteListRow("Browse templates", onTemplates, leading = { KiteFileTile("docx", size = 34.dp) })
        }
        Spacer(Modifier.widthIn(min = 1.dp))
    }
}
