package com.kiteoffice.feature.home

import com.kiteoffice.core.design.KiteChip
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.DocumentEntity
import com.kiteoffice.core.design.KiteFileTile

internal class FileAction(val label: String, val icon: ImageVector, val danger: Boolean = false, val run: () -> Unit)

/** What can be done with one file. The most used actions sit in a row at the top, within reach of the thumb. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FileSheet(name: String, extension: String, detail: String, main: List<FileAction>, more: List<FileAction>, tools: List<Pair<String, () -> Unit>> = emptyList(), onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = cs.surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
            Row(Modifier.padding(horizontal = PageGutter), verticalAlignment = Alignment.CenterVertically) {
                KiteFileTile(extension, size = 42.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, color = cs.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                main.forEach { a ->
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button) { onDismiss(); a.run() }.padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(a.icon, null, Modifier.size(24.dp), tint = if (a.danger) cs.error else cs.onSurface)
                        Text(a.label, style = MaterialTheme.typography.labelMedium, color = if (a.danger) cs.error else cs.onSurface, maxLines = 1)
                    }
                }
            }
            if (tools.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = PageGutter).padding(top = 8.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tools.forEach { (label, run) -> KiteChip(label, selected = false, onClick = { onDismiss(); run() }) }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = cs.outlineVariant)
            more.forEach { a ->
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { onDismiss(); a.run() }.padding(horizontal = PageGutter, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(a.icon, null, Modifier.size(22.dp), tint = cs.onSurfaceVariant)
                    Spacer(Modifier.width(18.dp))
                    Text(a.label, style = MaterialTheme.typography.bodyLarge, color = cs.onSurface)
                }
            }
        }
    }
}

/** The tools that make sense for a kind of file, by the names they have on the Tools page. */
private fun toolsFor(extension: String, run: (String) -> Unit): List<Pair<String, () -> Unit>> = when (extension.lowercase()) {
    "pdf" -> listOf("To Word" to "towords", "To Excel" to "toexcel", "To images" to "toimages", "Make smaller" to "compress", "Split" to "split", "Rotate" to "rotate", "Add password" to "protect", "Watermark" to "watermark", "Make searchable" to "searchable")
    "docx", "odt", "rtf", "md", "txt", "xlsx", "ods", "csv", "tsv", "pptx", "odp", "doc", "xls", "ppt" -> listOf("Change format" to "convert")
    else -> emptyList()
}.map { (label, key) -> label to { run(key) } }

@Composable
internal fun DocumentSheet(doc: DocumentEntity, actions: DocActions, onDismiss: () -> Unit) = FileSheet(
    name = doc.displayName, extension = doc.extension,
    detail = listOf(doc.extension.uppercase(), TextFormats.bytes(doc.sizeBytes), doc.folder.ifBlank { "In Kite" }).joinToString("  ·  "),
    main = listOf(
        FileAction("Share", Icons.Outlined.Share) { actions.onShare(doc) },
        FileAction("Rename", Icons.Outlined.DriveFileRenameOutline) { actions.onRename(doc) },
        FileAction(if (doc.favorite) "Unstar" else "Star", if (doc.favorite) Icons.Rounded.Star else Icons.Outlined.StarOutline) { actions.onFavorite(doc) },
        FileAction("Delete", Icons.Outlined.DeleteOutline, danger = true) { actions.onDelete(doc) },
    ),
    more = listOf(
        FileAction("Save a copy to this phone", Icons.Outlined.Download) { actions.onExport(doc) },
        FileAction("Duplicate", Icons.Outlined.ContentCopy) { actions.onCopy(doc) },
        FileAction("Move to folder", Icons.AutoMirrored.Outlined.DriveFileMove) { actions.onMove(doc) },
        FileAction(if (doc.pinned) "Unpin" else "Pin to top", Icons.Outlined.PushPin) { actions.onPin(doc) },
        FileAction("Details", Icons.Outlined.Info) { actions.onInfo(doc) },
    ),
    tools = toolsFor(doc.extension) { actions.onTool(doc, it) },
    onDismiss = onDismiss,
)

@Composable
internal fun PhoneFileSheet(item: LibraryItem.OnPhone, actions: PhoneActions, onDismiss: () -> Unit) {
    val file = item.file; val copy = item.copy
    FileSheet(
        name = file.title, extension = file.extension,
        detail = listOf(file.extension.uppercase(), TextFormats.bytes(file.sizeBytes), file.folder).joinToString("  ·  "),
        main = listOf(
            FileAction("Share", Icons.Outlined.Share) { actions.onShare(file) },
            FileAction("Rename", Icons.Outlined.DriveFileRenameOutline) { actions.onRename(file) },
            FileAction("Open with", Icons.AutoMirrored.Outlined.OpenInNew) { actions.onOpenElsewhere(file) },
            FileAction("Delete", Icons.Outlined.DeleteOutline, danger = true) { actions.onDelete(file) },
        ),
        more = buildList {
            if (item.edited && copy != null && copy.extension.equals(file.extension, true)) add(FileAction("Save my changes to the original", Icons.Outlined.Save) { actions.onSaveBack(file, copy) })
            add(FileAction("Details", Icons.Outlined.Info) { actions.onDetails(file) })
        },
        tools = toolsFor(file.extension) { actions.onTool(item, it) },
        onDismiss = onDismiss,
    )
}
