package com.kiteoffice.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.DocumentEntity
import com.kiteoffice.core.design.EmptyState
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteChip
import com.kiteoffice.core.design.KiteFileTile
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.core.design.KiteSearchField

/** What can be done with a file that is still in the phone's own storage. */
internal class PhoneActions(
    val onOpen: (PhoneFile) -> Unit,
    val onOpenElsewhere: (PhoneFile) -> Unit,
    val onShare: (PhoneFile) -> Unit,
    val onSaveBack: (PhoneFile, DocumentEntity) -> Unit,
    val onDetails: (PhoneFile) -> Unit,
)

internal val LibraryFilters = listOf(FileFilter.ALL, FileFilter.PDF, FileFilter.WORD, FileFilter.SHEET, FileFilter.SLIDES, FileFilter.TXT)

internal fun List<LibraryItem>.narrow(filter: FileFilter, query: String, folder: String? = null): List<LibraryItem> {
    val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
    if (filter == FileFilter.ALL && words.isEmpty() && folder == null) return this
    return filter { item ->
        PhoneStorage.matches(item.extension, filter) &&
            (folder == null || (item is LibraryItem.OnPhone && item.file.path.substringBeforeLast('/') == folder)) &&
            words.all { w -> w in item.name.lowercase() || w == item.extension }
    }
}

@Composable
internal fun PhoneAccessCard(onAllow: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = cs.surface, border = BorderStroke(1.dp, cs.outlineVariant)) {
        Column(Modifier.padding(18.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("pdf", "xlsx", "docx", "pptx").forEach { KiteFileTile(it, size = 34.dp) } }
            Spacer(Modifier.height(14.dp))
            Text("See every document on this phone", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
            Spacer(Modifier.height(4.dp))
            Text(
                "Turn on file access for Kite, then come back. PDFs, Word, Excel and PowerPoint files from Downloads, WhatsApp and other folders will appear here.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            KiteButton("Allow file access", onAllow, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
internal fun TypeChips(selected: FileFilter, onSelect: (FileFilter) -> Unit, modifier: Modifier = Modifier) {
    LazyRow(modifier, contentPadding = PaddingValues(horizontal = PageGutter), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items(LibraryFilters) { f -> KiteChip(if (f == FileFilter.ALL) "All" else f.label, selected = f == selected, onClick = { onSelect(f) }) }
    }
}

internal fun LazyListScope.libraryItems(
    entries: List<LibraryItem>,
    drafts: Set<String>,
    onOpenDocument: (DocumentEntity) -> Unit,
    docActions: DocActions,
    phoneActions: PhoneActions,
) {
    itemsIndexed(entries, key = { _, e -> e.key }, contentType = { _, e -> e::class }) { index, entry ->
        val cs = MaterialTheme.colorScheme
        val top = if (index == 0) 22.dp else 0.dp
        val bottom = if (index == entries.lastIndex) 22.dp else 0.dp
        Column(Modifier.padding(horizontal = PageGutter).clip(RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)).background(cs.surface)) {
            when (entry) {
                is LibraryItem.InKite -> CompactDocRow(
                    doc = entry.doc,
                    selected = false,
                    selectionMode = false,
                    hasDraft = entry.doc.fileName in drafts,
                    onClick = { onOpenDocument(entry.doc) },
                    onLongClick = { docActions.onInfo(entry.doc) },
                    actions = docActions,
                )
                is LibraryItem.OnPhone -> PhoneFileRow(entry, phoneActions)
            }
            if (index != entries.lastIndex) HorizontalDivider(Modifier.padding(start = 66.dp, end = 16.dp), color = cs.outlineVariant)
        }
    }
}

@Composable
private fun PhoneFileRow(item: LibraryItem.OnPhone, actions: PhoneActions) {
    val cs = MaterialTheme.colorScheme
    val file = item.file
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().clickable { if (file.canOpen) actions.onOpen(file) else actions.onOpenElsewhere(file) }.padding(start = 14.dp, end = 4.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KiteFileTile(file.extension, size = 38.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(file.title, style = MaterialTheme.typography.bodyLarge, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (item.edited) "Edited in Kite  ·  original in ${file.folder}" else "${formatCompactDate(file.modifiedAt)}  ·  ${TextFormats.bytes(file.sizeBytes)}  ·  ${file.folder}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box {
            KiteIconButton(Icons.Rounded.MoreVert, "Options for ${file.title}", { menu = true })
            DropdownMenu(menu, { menu = false }, containerColor = hubDropdownBg(), shape = RoundedCornerShape(18.dp)) {
                @Composable
                fun entry(label: String, run: () -> Unit) = DropdownMenuItem(text = { Text(label) }, onClick = { menu = false; run() })
                if (file.canOpen) entry("Open") { actions.onOpen(file) }
                val copy = item.copy
                if (item.edited && copy != null && copy.extension.equals(file.extension, true)) entry("Save over the original") { actions.onSaveBack(file, copy) }
                entry("Share") { actions.onShare(file) }
                entry("Open in another app") { actions.onOpenElsewhere(file) }
                entry("Details") { actions.onDetails(file) }
            }
        }
    }
}

internal data class LibraryPlace(val title: String, val filter: FileFilter = FileFilter.ALL, val folderPath: String? = null)

private enum class LibrarySort(val label: String) { NEWEST("Newest first"), NAME("Name"), LARGEST("Largest first") }

/** Full list of one type or one folder, with its own search. */
@Composable
internal fun LibraryBrowser(
    place: LibraryPlace,
    entries: List<LibraryItem>,
    library: PhoneLibrary,
    drafts: Set<String>,
    onBack: () -> Unit,
    onAllowAccess: () -> Unit,
    onOpenDocument: (DocumentEntity) -> Unit,
    docActions: DocActions,
    phoneActions: PhoneActions,
) {
    var query by remember(place) { mutableStateOf("") }
    var filter by remember(place) { mutableStateOf(place.filter) }
    var sort by remember { mutableStateOf(LibrarySort.NEWEST) }
    var sortMenu by remember { mutableStateOf(false) }
    val shown = remember(entries, query, filter, sort, place) {
        entries.narrow(filter, query, place.folderPath).let { list ->
            when (sort) {
                LibrarySort.NEWEST -> list
                LibrarySort.NAME -> list.sortedBy { it.name.lowercase() }
                LibrarySort.LARGEST -> list.sortedByDescending { it.sizeBytes }
            }
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 14.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            KiteIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Text(place.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${shown.size} file${if (shown.size == 1) "" else "s"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Box {
                KiteIconButton(Icons.AutoMirrored.Outlined.Sort, "Sort", { sortMenu = true })
                DropdownMenu(sortMenu, { sortMenu = false }, containerColor = hubDropdownBg(), shape = RoundedCornerShape(18.dp)) {
                    LibrarySort.entries.forEach { s -> DropdownMenuItem(text = { Text(s.label, color = if (s == sort) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant) }, onClick = { sort = s; sortMenu = false }) }
                }
            }
        }
        KiteSearchField(query, { query = it }, "Search ${place.title}", Modifier.padding(horizontal = PageGutter, vertical = 8.dp))
        TypeChips(filter, { filter = it }, Modifier.padding(bottom = 8.dp))
        if (library.scanning) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = PageGutter).height(2.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(top = 4.dp, bottom = DockClearance)) {
            if (!library.hasAccess) item(key = "access") { PhoneAccessCard(onAllowAccess, Modifier.padding(horizontal = PageGutter).padding(bottom = 14.dp)) }
            if (shown.isEmpty() && !library.scanning) item(key = "none") {
                EmptyState(Icons.Outlined.FileOpen, "Nothing here", if (query.isBlank()) "There are no files of this type yet." else "No file name matches \"$query\".")
            }
            libraryItems(shown, drafts, onOpenDocument, docActions, phoneActions)
        }
    }
}
