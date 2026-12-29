package com.kiteoffice.feature.home

import com.kiteoffice.core.design.KiteSearchField
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.WorkOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.DocumentEntity
import com.kiteoffice.core.design.DocInk
import com.kiteoffice.core.design.EmptyState
import com.kiteoffice.core.design.KiteBadge
import com.kiteoffice.core.design.KiteAction
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteChip
import com.kiteoffice.core.design.KiteDuotoneGlyph
import com.kiteoffice.core.design.KiteGlyphKind
import com.kiteoffice.core.design.KiteGlyphTile
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.core.design.Manrope
import com.kiteoffice.core.design.Newsreader
import com.kiteoffice.core.design.PdfRed
import com.kiteoffice.core.design.SheetGreen
import com.kiteoffice.core.design.SlidesOrange
import com.kiteoffice.core.design.ToolTone
import java.util.Locale

// ---- Files browser -----------------------------------------------------------------------

@Composable
internal fun FilesBrowserView(
    state: HomeUiState,
    onBack: () -> Unit,
    onFilterChange: (FileFilter) -> Unit,
    onLayoutModeChange: (FilesLayoutMode) -> Unit,
    onFolderChange: (String?) -> Unit,
    onNewFolder: () -> Unit,
    onSortChange: (SortOrder) -> Unit,
    onImport: () -> Unit,
    onPickExternalFolder: () -> Unit,
    onRefreshExternal: () -> Unit,
    onImportExternalEntry: (ExternalEntry) -> Unit,
    onOpenDocument: (DocumentEntity) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onRenameSelected: () -> Unit,
    onCopySelected: () -> Unit,
    onMoveSelected: () -> Unit,
    onShareSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onQueryChange: (String) -> Unit,
    actions: DocActions,
) {
    val cs = MaterialTheme.colorScheme
    val widthDp = LocalConfiguration.current.screenWidthDp
    val gridColumns = when {
        widthDp >= 840 -> 4
        widthDp >= 600 -> 3
        else -> 2
    }
    var showSortMenu by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        if (state.selectedIds.isNotEmpty()) {
            Surface(color = cs.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClearSelection) { Icon(Icons.Rounded.Close, "Cancel selection", tint = KiteAction) }
                    Text("${state.selectedIds.size} selected", style = MaterialTheme.typography.titleMedium, color = KiteAction, modifier = Modifier.weight(1f))
                    IconButton(onClick = onSelectAll) { Icon(Icons.Rounded.SelectAll, "Select all") }
                    if (state.selectedIds.size == 1) IconButton(onClick = onRenameSelected) { Icon(Icons.Rounded.DriveFileRenameOutline, "Rename") }
                    IconButton(onClick = onCopySelected) { Icon(Icons.Rounded.ContentCopy, "Copy") }
                    IconButton(onClick = onMoveSelected) { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, "Move") }
                    IconButton(onClick = onShareSelected) { Icon(Icons.Rounded.Share, "Share") }
                    IconButton(onClick = onDeleteSelected) { Icon(Icons.Rounded.DeleteOutline, "Delete", tint = cs.error) }
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                KiteIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back to Files", onBack)
                Column(Modifier.weight(1f)) {
                    Text(state.viewMode.label, style = MaterialTheme.typography.titleLarge, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (state.selectedFolder != null) "Folder: ${state.selectedFolder}" else "${state.filteredDocuments.size} item${if (state.filteredDocuments.size == 1) "" else "s"}",
                        fontFamily = Manrope,
                        fontSize = 11.5.sp,
                        color = cs.onSurfaceVariant,
                    )
                }
                if (state.viewMode != FileViewMode.EXTERNAL) {
                    KiteIconButton(Icons.Rounded.CreateNewFolder, "New folder", onNewFolder)
                    KiteIconButton(
                        icon = if (state.filesLayoutMode == FilesLayoutMode.LIST) Icons.Rounded.GridView else Icons.Rounded.ViewAgenda,
                        description = "Toggle layout",
                        onClick = { onLayoutModeChange(if (state.filesLayoutMode == FilesLayoutMode.LIST) FilesLayoutMode.GRID else FilesLayoutMode.LIST) },
                    )
                    Box {
                        KiteIconButton(Icons.AutoMirrored.Rounded.Sort, "Sort", onClick = { showSortMenu = true })
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }, containerColor = hubDropdownBg()) {
                            SortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label, fontWeight = if (state.sortOrder == order) FontWeight.Bold else FontWeight.Normal, color = if (state.sortOrder == order) KiteAction else cs.onSurface) },
                                    onClick = { showSortMenu = false; onSortChange(order) },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (state.viewMode == FileViewMode.EXTERNAL) {
            ExternalStorageBrowser(state, onPickExternalFolder, onRefreshExternal, onImportExternalEntry)
            return@Column
        }

        KiteSearchField(state.query, onQueryChange, "Search these files", Modifier.padding(horizontal = PageGutter, vertical = 6.dp))

        // Filter pills
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            listOf(FileFilter.ALL, FileFilter.WORD, FileFilter.PDF, FileFilter.SHEET, FileFilter.SLIDES, FileFilter.TXT, FileFilter.OTHER).forEach { f ->
                KiteChip(f.label, selected = state.filter == f, onClick = { onFilterChange(f) })
            }
        }

        // Folder chips
        if (state.folders.isNotEmpty() || state.selectedFolder != null) {
            val allFolders = (state.folders + listOfNotNull(state.selectedFolder)).distinct().sorted()
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                KiteChip("Root", selected = state.selectedFolder == null, onClick = { onFolderChange(null) })
                allFolders.forEach { folder ->
                    KiteChip(folder, selected = state.selectedFolder == folder, onClick = { onFolderChange(folder) })
                }
            }
        }

        if (state.filteredDocuments.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.Folder,
                title = "Nothing here",
                message = "Try another filter, or open a file from this phone.",
                action = { KiteButton("Open a file", onClick = onImport, icon = Icons.Rounded.FileOpen, container = KiteAction, content = Color.White, compact = true) },
            )
        } else {
            val selecting = state.selectedIds.isNotEmpty()
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 6.dp, bottom = DockClearance)) {
                documentItems(
                    docs = state.filteredDocuments,
                    layout = state.filesLayoutMode,
                    gridColumns = gridColumns,
                    drafts = state.draftFileNames,
                    selectedIds = state.selectedIds,
                    keyPrefix = "files",
                    onClick = { if (selecting) onToggleSelect(it.id) else onOpenDocument(it) },
                    onLongClick = { onToggleSelect(it.id) },
                    actions = actions,
                )
            }
        }
    }
}

@Composable
private fun ExternalStorageBrowser(
    state: HomeUiState,
    onPickFolder: () -> Unit,
    onRefresh: () -> Unit,
    onImportEntry: (ExternalEntry) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(shape = RoundedCornerShape(14.dp), color = hubSurface(), border = BorderStroke(0.6.dp, hubHairline()), modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.FolderOpen, null, tint = KiteAction)
                Column(Modifier.weight(1f)) {
                    Text(if (state.externalTreeUri == null) "Link a folder" else "Folder linked", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (state.externalTreeUri == null) "Choose Downloads, Documents or any other folder." else (state.externalTreeUri.lastPathSegment ?: state.externalTreeUri.toString()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (state.externalTreeUri != null) KiteIconButton(Icons.Rounded.Refresh, "Refresh", onRefresh)
            }
        }
        KiteButton(if (state.externalTreeUri == null) "Choose a folder" else "Change folder", onClick = onPickFolder, icon = Icons.Rounded.FolderOpen, container = KiteAction, content = Color.White, compact = true)
        if (state.externalLoading) {
            Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), color = KiteAction) }
        } else if (state.externalTreeUri != null && state.externalEntries.isEmpty()) {
            EmptyState(Icons.Rounded.Folder, "No supported documents", "This folder has no documents Kite can open.")
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = DockClearance)) {
                items(state.externalEntries, key = { it.uri.toString() }) { entry ->
                    Surface(
                        onClick = { if (!entry.isDirectory) onImportEntry(entry) },
                        shape = RoundedCornerShape(14.dp),
                        color = hubSurface(),
                        border = BorderStroke(0.5.dp, hubHairline()),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(if (entry.isDirectory) Icons.Rounded.Folder else Icons.AutoMirrored.Rounded.InsertDriveFile, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Column(Modifier.weight(1f)) {
                                Text(entry.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val detail = if (entry.isDirectory) "Folder" else buildString {
                                    if (entry.extension.isNotBlank()) append(entry.extension.uppercase(Locale.ROOT))
                                    if (entry.sizeBytes > 0) { if (isNotEmpty()) append(" · "); append(TextFormats.bytes(entry.sizeBytes)) }
                                    if (entry.lastModified > 0) { if (isNotEmpty()) append(" · "); append(TextFormats.relativeTime(entry.lastModified)) }
                                }
                                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (!entry.isDirectory) KiteBadge("Open", color = MaterialTheme.colorScheme.surfaceVariant, contentColor = KiteAction)
                        }
                    }
                }
            }
        }
    }
}
