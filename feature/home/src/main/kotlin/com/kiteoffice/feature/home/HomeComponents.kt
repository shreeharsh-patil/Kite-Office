package com.kiteoffice.feature.home

import com.kiteoffice.core.design.KiteSearchField
import com.kiteoffice.engine.pdf.PageNumberPosition
import com.kiteoffice.core.design.onTone
import com.kiteoffice.core.design.formatSoftColor
import com.kiteoffice.core.design.KiteSignal
import com.kiteoffice.core.design.KiteListRow
import com.kiteoffice.core.design.KiteListGroup
import com.kiteoffice.core.design.KiteSegmented
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMerge
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Rotate90DegreesCw
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Slideshow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.ActivityEntity
import com.kiteoffice.core.data.DocumentEntity
import com.kiteoffice.core.design.DarkCanvas
import com.kiteoffice.core.design.DarkElevated
import com.kiteoffice.core.design.DarkHairline
import com.kiteoffice.core.design.DarkSurface
import com.kiteoffice.core.design.DocInk
import com.kiteoffice.core.design.DocInkSoft
import com.kiteoffice.core.design.KiteBadge
import com.kiteoffice.core.design.KiteAction
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteChip
import com.kiteoffice.core.design.KiteDuotoneGlyph
import com.kiteoffice.core.design.KiteFileTile
import com.kiteoffice.core.design.KiteGlyphKind
import com.kiteoffice.core.design.KiteGlyphTile
import com.kiteoffice.core.design.KiteMark
import com.kiteoffice.core.design.Manrope
import com.kiteoffice.core.design.kiteGlyphKindFor
import com.kiteoffice.core.design.PdfRed
import com.kiteoffice.core.design.PdfRedSoft
import com.kiteoffice.core.design.SheetGreen
import com.kiteoffice.core.design.SheetGreenSoft
import com.kiteoffice.core.design.SlidesOrange
import com.kiteoffice.core.design.SlidesOrangeSoft
import com.kiteoffice.core.design.ThemeMode
import com.kiteoffice.core.design.ToolTone
import com.kiteoffice.core.design.ToolToneSoft
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.core.storage.FileFingerprint
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal val StarGold: Color get() = SlidesOrange

@Composable
internal fun isDarkUi(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
internal fun hubCanvas(): Color = MaterialTheme.colorScheme.background

@Composable
internal fun hubSurface(): Color = MaterialTheme.colorScheme.surface

@Composable
internal fun hubElevated(): Color = MaterialTheme.colorScheme.surfaceVariant

@Composable
internal fun hubHairline(): Color = MaterialTheme.colorScheme.outlineVariant

@Composable
internal fun hubDropdownBg(): Color = MaterialTheme.colorScheme.surfaceContainerHigh

@Composable
internal fun adaptiveSoft(accent: Color, soft: Color): Color = soft

internal fun formatCompactDate(timestamp: Long): String {
    if (timestamp <= 0L) return ""
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = timestamp }
    val sameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    val pattern = if (sameDay) "HH:mm" else "d MMM"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(timestamp))
}

// ---- Recent Filter / View Dropdown Card (Screenshot 1) -------------------------------------

@Composable
internal fun RecentFilterDropdown(
    expanded: Boolean,
    layoutMode: FilesLayoutMode,
    activeFilter: FileFilter,
    onDismiss: () -> Unit,
    onLayoutChange: (FilesLayoutMode) -> Unit,
    onFilterChange: (FileFilter) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = hubDropdownBg(),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.width(208.dp),
    ) {
        // Top row: List | Grid view toggles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (layoutMode == FilesLayoutMode.LIST) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                    .clickable { onLayoutChange(FilesLayoutMode.LIST); onDismiss() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.ViewAgenda,
                    contentDescription = "List view",
                    tint = if (layoutMode == FilesLayoutMode.LIST) KiteAction else cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
            Box(Modifier.width(0.5.dp).height(20.dp).background(hubHairline()))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (layoutMode == FilesLayoutMode.GRID) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                    .clickable { onLayoutChange(FilesLayoutMode.GRID); onDismiss() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.GridView,
                    contentDescription = "Grid view",
                    tint = if (layoutMode == FilesLayoutMode.GRID) KiteAction else cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = hubHairline())
        KiteCatalog.recentFilterMenuItems.forEach { filter ->
            val selected = activeFilter == filter
            DropdownMenuItem(
                text = {
                    Text(
                        filter.label,
                        fontFamily = Manrope,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        color = if (selected) KiteAction else cs.onSurface,
                        fontSize = 14.sp,
                    )
                },
                trailingIcon = if (selected) {
                    { Icon(Icons.Rounded.Check, null, tint = KiteAction, modifier = Modifier.size(16.dp)) }
                } else null,
                onClick = { onFilterChange(filter); onDismiss() },
            )
        }
        if (activeFilter != FileFilter.ALL) {
            HorizontalDivider(thickness = 0.5.dp, color = hubHairline())
            DropdownMenuItem(
                text = {
                    Text("Clear Filter", fontFamily = Manrope, fontSize = 14.sp, color = cs.onSurfaceVariant)
                },
                onClick = { onFilterChange(FileFilter.ALL); onDismiss() },
            )
        }
    }
}

// ---- Dense Calm File Row (Screenshot 0) ----------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CompactDocRow(
    doc: DocumentEntity,
    selected: Boolean,
    selectionMode: Boolean,
    hasDraft: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    actions: DocActions,
) {
    val cs = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) cs.surfaceVariant else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 14.dp, end = 4.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(KiteAction),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = onTone(KiteAction), modifier = Modifier.size(20.dp))
            }
        } else {
            KiteFileTile(extension = doc.extension, size = 38.dp, showDot = hasDraft)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = doc.displayName,
                    fontFamily = Manrope,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    color = cs.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (doc.pinned) {
                    Icon(Icons.Rounded.PushPin, contentDescription = "Pinned", tint = cs.onSurfaceVariant, modifier = Modifier.size(12.dp))
                }
                if (doc.favorite) {
                    Icon(Icons.Rounded.Star, contentDescription = "Starred", tint = StarGold, modifier = Modifier.size(13.dp))
                }
            }
            val location = doc.folder.ifBlank { TextFormats.bytes(doc.sizeBytes) }
            val date = formatCompactDate(doc.lastOpenedAt ?: doc.modifiedAt)
            Text(
                text = if (date.isNotEmpty()) "$date  ·  $location" else location,
                fontFamily = Manrope,
                fontSize = 12.sp,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!selectionMode) {
            Box {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { menuOpen = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.MoreVert,
                        contentDescription = "Document actions",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
                DocumentOverflowMenu(
                    doc = doc,
                    expanded = menuOpen,
                    onDismiss = { menuOpen = false },
                    actions = actions,
                )
            }
        } else {
            Spacer(Modifier.width(10.dp))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CompactDocGridCard(
    doc: DocumentEntity,
    selected: Boolean,
    selectionMode: Boolean,
    hasDraft: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    actions: DocActions,
) {
    val cs = MaterialTheme.colorScheme
    var menuOpen by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(22.dp),
        color = if (selected) cs.surfaceVariant else hubSurface(),
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) KiteAction else hubHairline(),
        ),
    ) {
        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(96.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(formatSoftColor(doc.extension)),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(KiteAction), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Check, null, tint = onTone(KiteAction), modifier = Modifier.size(18.dp))
                    }
                } else {
                    KiteDuotoneGlyph(kind = kiteGlyphKindFor(doc.extension), size = 48.dp)
                }
                if (hasDraft) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(KiteSignal),
                    )
                }
                if (doc.favorite) {
                    Icon(
                        Icons.Rounded.Star,
                        contentDescription = "Starred",
                        tint = StarGold,
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp).size(14.dp),
                    )
                }
            }
            Text(
                doc.displayName,
                fontFamily = Manrope,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Row(Modifier.fillMaxWidth().padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${formatCompactDate(doc.lastOpenedAt ?: doc.modifiedAt)} · ${TextFormats.bytes(doc.sizeBytes)}",
                    fontFamily = Manrope,
                    fontSize = 11.sp,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (!selectionMode) {
                    Box {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).clickable { menuOpen = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.MoreVert, "Actions", tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                        DocumentOverflowMenu(
                            doc = doc,
                            expanded = menuOpen,
                            onDismiss = { menuOpen = false },
                            actions = actions,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DocumentOverflowMenu(
    doc: DocumentEntity,
    expanded: Boolean,
    onDismiss: () -> Unit,
    actions: DocActions,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        containerColor = hubDropdownBg(),
    ) {
        DropdownMenuItem(text = { Text("Open") }, leadingIcon = { Icon(Icons.Rounded.FileOpen, null) }, onClick = { onDismiss(); actions.onOpen(doc) })
        DropdownMenuItem(
            text = { Text(if (doc.favorite) "Unstar" else "Star") },
            leadingIcon = {
                Icon(
                    if (doc.favorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    null,
                    tint = if (doc.favorite) StarGold else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            onClick = { onDismiss(); actions.onFavorite(doc) },
        )
        DropdownMenuItem(text = { Text(if (doc.pinned) "Unpin" else "Pin to top") }, leadingIcon = { Icon(Icons.Rounded.PushPin, null) }, onClick = { onDismiss(); actions.onPin(doc) })
        DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, null) }, onClick = { onDismiss(); actions.onRename(doc) })
        DropdownMenuItem(text = { Text("Duplicate") }, leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) }, onClick = { onDismiss(); actions.onCopy(doc) })
        DropdownMenuItem(text = { Text("Move to folder") }, leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, null) }, onClick = { onDismiss(); actions.onMove(doc) })
        DropdownMenuItem(text = { Text("Share") }, leadingIcon = { Icon(Icons.Rounded.Share, null) }, onClick = { onDismiss(); actions.onShare(doc) })
        DropdownMenuItem(text = { Text("Export copy…") }, leadingIcon = { Icon(Icons.Rounded.Download, null) }, onClick = { onDismiss(); actions.onExport(doc) })
        DropdownMenuItem(text = { Text("Details") }, leadingIcon = { Icon(Icons.Rounded.Info, null) }, onClick = { onDismiss(); actions.onInfo(doc) })
        HorizontalDivider(color = hubHairline())
        DropdownMenuItem(
            text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
            onClick = { onDismiss(); actions.onDelete(doc) },
        )
    }
}

@Composable
internal fun DocConverterDialog(
    documents: List<DocumentEntity>,
    onDismiss: () -> Unit,
    onConvert: (DocumentEntity, String) -> Unit,
) {
    val eligible = remember(documents) {
        documents.filter { it.kind in setOf(DocumentKind.WORD.name, DocumentKind.SHEET.name, DocumentKind.SLIDES.name) }
    }
    var selectedDoc by remember(eligible) { mutableStateOf(eligible.firstOrNull()) }
    val targetFormats = remember(selectedDoc?.id) {
        val doc = selectedDoc ?: return@remember emptyList()
        val all = when (doc.kind) {
            DocumentKind.WORD.name -> KiteCatalog.wordFormats
            DocumentKind.SHEET.name -> KiteCatalog.sheetFormats
            DocumentKind.SLIDES.name -> KiteCatalog.slidesFormats
            else -> emptyList()
        }
        all.filterNot { it.equals(doc.extension, ignoreCase = true) }
    }
    var targetExt by remember(targetFormats) { mutableStateOf(targetFormats.firstOrNull().orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hubDropdownBg(),
        title = { Text("Change format") },
        text = {
            if (eligible.isEmpty()) {
                Text("There is nothing to convert yet. Create or open a document, spreadsheet or presentation first.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(
                    modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("Source file", style = MaterialTheme.typography.labelMedium)
                    eligible.take(12).forEach { doc ->
                        val active = doc.id == selectedDoc?.id
                        Surface(
                            onClick = { selectedDoc = doc },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.surfaceVariant else hubElevated(),
                            border = BorderStroke(if (active) 1.dp else 0.5.dp, if (active) KiteAction else hubHairline()),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KiteFileTile(doc.extension, size = 28.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(doc.displayName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(".${doc.extension.uppercase(Locale.ROOT)} · ${TextFormats.bytes(doc.sizeBytes)}", style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (active) Icon(Icons.Rounded.CheckCircle, null, tint = KiteAction, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    if (targetFormats.isNotEmpty()) {
                        Text("Convert to", style = MaterialTheme.typography.labelMedium)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            targetFormats.forEach { fmt ->
                                KiteChip(fmt.uppercase(Locale.ROOT), selected = targetExt == fmt, onClick = { targetExt = fmt })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val doc = selectedDoc
            TextButton(
                enabled = doc != null && targetExt.isNotBlank(),
                onClick = {
                    if (doc != null) {
                        onDismiss()
                        onConvert(doc, targetExt)
                    }
                },
            ) { Text("Convert", color = KiteAction, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---- Real PDF Insights Dialog (Suite tab card #2) ------------------------------------------

@Composable
internal fun PdfInsightsDialog(
    pdfDocs: List<DocumentEntity>,
    busy: Boolean,
    result: PdfInsightResult?,
    onInspect: (DocumentEntity, String?) -> Unit,
    onCopyText: (String) -> Unit,
    onClearResult: () -> Unit,
    onDismiss: () -> Unit,
) {
    var find by remember { mutableStateOf("") }
    val pickable = remember(pdfDocs, find) { pdfDocs.filter { find.isBlank() || it.displayName.contains(find.trim(), ignoreCase = true) }.take(40) }
    val cs = MaterialTheme.colorScheme
    var selectedDoc by remember(pdfDocs) { mutableStateOf(pdfDocs.firstOrNull()) }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hubDropdownBg(),
        title = { Text("Copy PDF text") },
        text = {
            if (pdfDocs.isEmpty()) {
                Text("There are no PDFs here yet. Open one or scan a page first.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            } else {
                Column(
                    modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (result == null) {
                        Text("Choose a PDF. You can copy its text and see its page and word count.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        if (pdfDocs.size > 6) KiteSearchField(find, { find = it }, "Search ${pdfDocs.size} PDFs")
                        pickable.forEach { doc ->
                            val active = doc.id == selectedDoc?.id
                            Surface(
                                onClick = { selectedDoc = doc },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) adaptiveSoft(PdfRed, PdfRedSoft) else hubElevated(),
                                border = BorderStroke(if (active) 1.dp else 0.5.dp, if (active) PdfRed else hubHairline()),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    KiteFileTile("pdf", size = 28.dp)
                                    Text(doc.displayName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    if (active) Icon(Icons.Rounded.CheckCircle, null, tint = PdfRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password (if encrypted)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KiteBadge("${result.pageCount} page${if (result.pageCount == 1) "" else "s"}", color = adaptiveSoft(PdfRed, PdfRedSoft), contentColor = PdfRed)
                            KiteBadge("${result.wordCount} words", color = MaterialTheme.colorScheme.surfaceVariant, contentColor = KiteAction)
                            KiteBadge(TextFormats.bytes(result.fileSizeBytes))
                        }
                        if (result.authorMeta.isNotBlank()) {
                            Text("Author: ${result.authorMeta}", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        Text(
                            if (result.pageCount > result.sampledPages) "Extracted text (first ${result.sampledPages} of ${result.pageCount} pages):" else "Extracted text:",
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = hubElevated(),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SelectionContainer {
                                Text(
                                    result.sampleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurface,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }
                    if (busy) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = KiteAction, strokeWidth = 2.dp)
                            Text("Reading the PDF…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (result != null) {
                TextButton(onClick = { onCopyText(result.sampleText) }) {
                    Text("Copy text", color = KiteAction, fontWeight = FontWeight.Bold)
                }
            } else {
                val doc = selectedDoc
                TextButton(
                    enabled = doc != null && !busy,
                    onClick = { doc?.let { onInspect(it, password.takeIf { p -> p.isNotEmpty() }) } },
                ) { Text("Extract", color = KiteAction, fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = {
            if (result != null) {
                TextButton(onClick = onClearResult) { Text("Pick another") }
            } else {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    )
}

// ---- Settings & Activity Sheets (from Drawer & top-right avatar) ---------------------------

@Composable
internal fun SettingsSheetContent(
    state: HomeUiState,
    onThemeChange: (ThemeMode) -> Unit,
    onAutosaveChange: (Int) -> Unit,
    onClearCache: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, color = cs.onSurface)

        Text("Appearance", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
        KiteSegmented(
            options = ThemeMode.entries.map { it.label },
            selectedIndex = ThemeMode.entries.indexOf(state.themeMode),
            onSelect = { onThemeChange(ThemeMode.entries[it]) },
            modifier = Modifier.fillMaxWidth(),
            height = 46.dp,
        )

        Text("Save my work every", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
        KiteSegmented(
            options = KiteCatalog.autosaveOptions.map { it.second },
            selectedIndex = KiteCatalog.autosaveOptions.indexOfFirst { it.first == state.autosaveSeconds }.coerceAtLeast(0),
            onSelect = { onAutosaveChange(KiteCatalog.autosaveOptions[it].first) },
            modifier = Modifier.fillMaxWidth(),
            height = 46.dp,
        )

        KiteListGroup(Modifier.padding(top = 14.dp)) {
            KiteListRow(
                title = "Clear temporary files",
                subtitle = "${TextFormats.bytes(state.storageStats.exportCacheBytes)} of exports and previews",
                onClick = onClearCache,
                leading = { Icon(Icons.Rounded.CleaningServices, null, tint = cs.onSurface, modifier = Modifier.size(21.dp)) },
            )
        }
    }
}

@Composable
internal fun ActivitySheetContent(
    activity: List<ActivityEntity>,
    documents: List<DocumentEntity>,
    onOpenById: (Long) -> Unit,
    onClear: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Activity", style = MaterialTheme.typography.headlineMedium, color = cs.onSurface)
            if (activity.isNotEmpty()) {
                TextButton(onClick = onClear) { Text("Clear", color = KiteAction) }
            }
        }
        if (activity.isEmpty()) {
            Text("Files you create, change or export will be listed here.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, modifier = Modifier.padding(vertical = 20.dp))
        } else {
            activity.take(30).forEachIndexed { idx, entry ->
                val canOpen = entry.documentId != null && documents.any { it.id == entry.documentId }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(enabled = canOpen) { entry.documentId?.let(onOpenById) }
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.History, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(entry.detail, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${entry.action} · ${TextFormats.relativeTime(entry.at)}", style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = cs.onSurfaceVariant)
                    }
                    if (canOpen) Text("Open", style = MaterialTheme.typography.labelSmall, color = KiteAction)
                }
                if (idx < activity.take(30).lastIndex) HorizontalDivider(thickness = 0.5.dp, color = hubHairline())
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

// ---- PDF Tool Dialogs & Progress / Result --------------------------------------------------

@Composable
internal fun ToolProgressDialog(message: String) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
    ) {
        Surface(shape = RoundedCornerShape(18.dp), color = hubDropdownBg(), tonalElevation = 6.dp) {
            Row(
                Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), color = KiteAction, strokeWidth = 3.dp)
                Text(message, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
internal fun ToolResultDialog(
    result: PdfToolResult,
    onDismiss: () -> Unit,
    onOpenDocument: (DocumentEntity) -> Unit,
    onShareDocuments: (List<DocumentEntity>) -> Unit,
    onOpenExtraFile: (File, String) -> Unit,
    onShareExtraFiles: (List<File>, String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hubDropdownBg(),
        icon = {
            Box(Modifier.size(44.dp).clip(CircleShape).background(adaptiveSoft(SheetGreen, SheetGreenSoft)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.CheckCircle, null, tint = SheetGreen, modifier = Modifier.size(26.dp))
            }
        },
        title = { Text(result.title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(result.summary, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                if (result.documents.isNotEmpty()) {
                    result.documents.take(8).forEach { doc ->
                        Surface(shape = RoundedCornerShape(12.dp), color = hubElevated(), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KiteFileTile(doc.extension, size = 30.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(doc.displayName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(TextFormats.bytes(doc.sizeBytes), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = cs.onSurfaceVariant)
                                }
                                TextButton(onClick = { onDismiss(); onOpenDocument(doc) }) { Text("Open", color = KiteAction) }
                                IconButton(onClick = { onShareDocuments(listOf(doc)) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.Share, "Share", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    if (result.documents.size > 1) {
                        KiteButton("Share all ${result.documents.size} files", onClick = { onShareDocuments(result.documents) }, icon = Icons.Rounded.Share, container = KiteAction, content = Color.White, compact = true, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (result.extraFiles.isNotEmpty()) {
                    result.extraFiles.take(6).forEach { file ->
                        Surface(shape = RoundedCornerShape(12.dp), color = hubElevated(), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KiteGlyphTile(KiteGlyphKind.IMAGES, size = 30.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(file.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(TextFormats.bytes(file.length()), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = cs.onSurfaceVariant)
                                }
                                TextButton(onClick = { onOpenExtraFile(file, result.extraMimeType) }) { Text("Open", color = KiteAction) }
                                IconButton(onClick = { onShareExtraFiles(listOf(file), result.extraMimeType) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Rounded.Share, "Share", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    if (result.extraFiles.size > 1) {
                        KiteButton("Share all ${result.extraFiles.size} PNGs", onClick = { onShareExtraFiles(result.extraFiles, result.extraMimeType) }, icon = Icons.Rounded.Share, container = KiteAction, content = Color.White, compact = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {
            if (result.documents.size == 1) {
                TextButton(onClick = {
                    val first = result.documents.first()
                    onDismiss()
                    onOpenDocument(first)
                }) { Text("Open file", color = KiteAction, fontWeight = FontWeight.Bold) }
            } else {
                TextButton(onClick = onDismiss) { Text("Done", color = KiteAction, fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = { if (result.documents.size == 1) TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
internal fun MergePdfDialog(
    pdfDocs: List<DocumentEntity>,
    onDismiss: () -> Unit,
    onMergeWorkspace: (List<DocumentEntity>, String) -> Unit,
    onPickExternalPdfs: () -> Unit,
) {
    var find by remember { mutableStateOf("") }
    val pickable = remember(pdfDocs, find) { pdfDocs.filter { find.isBlank() || it.displayName.contains(find.trim(), ignoreCase = true) }.take(40) }
    val selectedOrder = remember { mutableStateListOf<Long>() }
    var outputName by remember { mutableStateOf("Merged PDF") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hubDropdownBg(),
        title = { Text("Merge PDFs") },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = outputName, onValueChange = { outputName = it }, label = { Text("Output file name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Surface(
                    onClick = { onDismiss(); onPickExternalPdfs() },
                    shape = RoundedCornerShape(12.dp),
                    color = adaptiveSoft(PdfRed, PdfRedSoft),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.UploadFile, null, tint = PdfRed, modifier = Modifier.size(18.dp))
                        Text("Choose PDFs from this phone", style = MaterialTheme.typography.labelMedium, color = PdfRed)
                    }
                }
                HorizontalDivider(color = hubHairline())
                if (pdfDocs.size < 2) {
                    Text("You need at least two PDFs. Choose them from this phone above.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("Or tap PDFs in the order you want them:", style = MaterialTheme.typography.labelMedium)
                    if (pdfDocs.size > 6) KiteSearchField(find, { find = it }, "Search ${pdfDocs.size} PDFs")
                    pickable.forEach { doc ->
                        val idx = selectedOrder.indexOf(doc.id)
                        val checked = idx >= 0
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                if (checked) selectedOrder.remove(doc.id) else selectedOrder.add(doc.id)
                            }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = {
                                if (it && !checked) selectedOrder.add(doc.id) else if (!it) selectedOrder.remove(doc.id)
                            })
                            Column(Modifier.weight(1f)) {
                                Text(doc.displayName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (checked) "Order #${idx + 1} · ${TextFormats.bytes(doc.sizeBytes)}" else TextFormats.bytes(doc.sizeBytes), style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = if (checked) KiteAction else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (checked && selectedOrder.size > 1) {
                                IconButton(enabled = idx > 0, onClick = {
                                    val moved = selectedOrder.removeAt(idx); selectedOrder.add(idx - 1, moved)
                                }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.ArrowUpward, "Move up", modifier = Modifier.size(16.dp)) }
                                IconButton(enabled = idx < selectedOrder.lastIndex, onClick = {
                                    val moved = selectedOrder.removeAt(idx); selectedOrder.add(idx + 1, moved)
                                }, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.ArrowDownward, "Move down", modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selectedOrder.size >= 2, onClick = {
                val ordered = selectedOrder.mapNotNull { id -> pdfDocs.firstOrNull { it.id == id } }
                onDismiss()
                onMergeWorkspace(ordered, outputName.ifBlank { "Merged PDF" })
            }) { Text("Merge (${selectedOrder.size})", color = if (selectedOrder.size >= 2) KiteAction else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun SinglePdfToolDialog(
    tool: PdfToolKind,
    pdfDocs: List<DocumentEntity>,
    onInspectPageCount: suspend (DocumentEntity, String?) -> Result<Int>,
    onIsEncrypted: suspend (DocumentEntity) -> Boolean,
    onDismiss: () -> Unit,
    onSplit: (DocumentEntity, SplitMode, String, String?) -> Unit,
    onRotate: (DocumentEntity, Int, String, String?) -> Unit,
    onExtract: (DocumentEntity, String, String, String?) -> Unit,
    onPdfToImages: (DocumentEntity, String, String?) -> Unit,
    onProtect: (DocumentEntity, String, String?) -> Unit,
    onUnlock: (DocumentEntity, String) -> Unit,
    onOpenForSignForms: (DocumentEntity) -> Unit,
    onWatermark: (DocumentEntity, String, Float, String?) -> Unit,
    onPageNumbers: (DocumentEntity, PageNumberPosition, Int, Boolean, String?) -> Unit,
    onCompress: (DocumentEntity, Boolean, String?) -> Unit,
    onToWord: (DocumentEntity, String?) -> Unit,
    onSearchable: (DocumentEntity, String?) -> Unit,
) {
    var find by remember { mutableStateOf("") }
    val pickable = remember(pdfDocs, find) { pdfDocs.filter { find.isBlank() || it.displayName.contains(find.trim(), ignoreCase = true) }.take(40) }
    var stampText by remember { mutableStateOf("") }
    var strength by remember { mutableIntStateOf(1) }
    var numberPosition by remember { mutableStateOf(PageNumberPosition.BOTTOM_CENTER) }
    var firstNumber by remember { mutableStateOf("1") }
    var showTotal by remember { mutableStateOf(false) }
    var smallest by remember { mutableStateOf(false) }
    var selectedDoc by remember { mutableStateOf(pdfDocs.firstOrNull()) }
    var pageCount by remember { mutableStateOf<Int?>(null) }
    var encrypted by remember { mutableStateOf(false) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var currentPassword by remember { mutableStateOf("") }
    var rangeSpec by remember { mutableStateOf("") }
    var outputName by remember { mutableStateOf("") }
    var splitMode by remember { mutableStateOf(SplitMode.RANGES) }
    var rotationDegrees by remember { mutableIntStateOf(90) }

    LaunchedEffect(selectedDoc?.id) {
        val doc = selectedDoc ?: return@LaunchedEffect
        encrypted = onIsEncrypted(doc)
        pageCount = if (!encrypted) onInspectPageCount(doc, null).getOrNull() else null
        outputName = "${doc.displayName} Extract"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hubDropdownBg(),
        title = { Text(tool.title) },
        text = {
            if (pdfDocs.isEmpty()) {
                Text("There are no PDFs here yet. Open one or scan a page first.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Column(modifier = Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Select PDF", style = MaterialTheme.typography.labelMedium)
                    if (pdfDocs.size > 6) KiteSearchField(find, { find = it }, "Search ${pdfDocs.size} PDFs")
                    pickable.forEach { doc ->
                        val active = doc.id == selectedDoc?.id
                        Surface(
                            onClick = { selectedDoc = doc },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) adaptiveSoft(PdfRed, PdfRedSoft) else hubElevated(),
                            border = BorderStroke(if (active) 1.dp else 0.5.dp, if (active) PdfRed else hubHairline()),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                KiteFileTile("pdf", size = 28.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(doc.displayName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val info = buildString {
                                        append(TextFormats.bytes(doc.sizeBytes))
                                        if (active && pageCount != null) append(" · $pageCount page${if (pageCount == 1) "" else "s"}")
                                        if (active && encrypted) append(" · Encrypted")
                                    }
                                    Text(info, style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (active && encrypted) Icon(Icons.Rounded.Lock, null, tint = PdfRed, modifier = Modifier.size(16.dp))
                                if (active) Icon(Icons.Rounded.CheckCircle, null, tint = PdfRed, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    when (tool) {
                        PdfToolKind.SPLIT -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SplitMode.entries.forEach { m -> KiteChip(m.label, selected = splitMode == m, onClick = { splitMode = m }) }
                            }
                            if (splitMode == SplitMode.RANGES) {
                                OutlinedTextField(value = rangeSpec, onValueChange = { rangeSpec = it }, label = { Text("Range groups (e.g. 1-2; 3-4)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            } else {
                                Text("Each page becomes its own PDF file (up to 50 pages).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        PdfToolKind.ROTATE -> {
                            Text("Rotation angle (clockwise)", style = MaterialTheme.typography.labelMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(90, 180, 270).forEach { deg -> KiteChip("$deg°", selected = rotationDegrees == deg, onClick = { rotationDegrees = deg }) }
                            }
                            OutlinedTextField(value = rangeSpec, onValueChange = { rangeSpec = it }, label = { Text("Pages (blank = all pages)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        PdfToolKind.EXTRACT -> {
                            OutlinedTextField(value = rangeSpec, onValueChange = { rangeSpec = it }, label = { Text("Pages to extract (e.g. 1, 3-5)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = outputName, onValueChange = { outputName = it }, label = { Text("Output file name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        PdfToolKind.PDF_TO_IMAGES -> {
                            OutlinedTextField(value = rangeSpec, onValueChange = { rangeSpec = it }, label = { Text("Pages (blank = all, max 30)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        PdfToolKind.PROTECT -> {
                            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("New password (AES-256)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = confirmPassword, onValueChange = { confirmPassword = it }, label = { Text("Confirm password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, isError = confirmPassword.isNotEmpty() && confirmPassword != password, modifier = Modifier.fillMaxWidth())
                            if (encrypted) OutlinedTextField(value = currentPassword, onValueChange = { currentPassword = it }, label = { Text("Current password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        PdfToolKind.UNLOCK -> {
                            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("PDF password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        PdfToolKind.SIGN_FORMS -> {
                            Text("Opens the PDF so you can sign, draw, highlight or fill in its form.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        PdfToolKind.WATERMARK -> {
                            OutlinedTextField(value = stampText, onValueChange = { stampText = it.take(60) }, label = { Text("Watermark text") }, placeholder = { Text("CONFIDENTIAL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            KiteSegmented(listOf("Faint", "Medium", "Strong"), strength, { strength = it }, Modifier.fillMaxWidth())
                        }
                        PdfToolKind.PAGE_NUMBERS -> {
                            KiteSegmented(listOf("Left", "Centre", "Right"), numberPosition.ordinal, { numberPosition = PageNumberPosition.entries[it] }, Modifier.fillMaxWidth())
                            OutlinedTextField(value = firstNumber, onValueChange = { v -> firstNumber = v.filter(Char::isDigit).take(5) }, label = { Text("First page number") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            KiteChip("Show the total, like 3 / 12", selected = showTotal, onClick = { showTotal = !showTotal })
                        }
                        PdfToolKind.COMPRESS -> {
                            KiteSegmented(listOf("Balanced", "Smallest"), if (smallest) 1 else 0, { smallest = it == 1 }, Modifier.fillMaxWidth())
                            Text("Pictures are saved at a lower resolution. Text stays sharp.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        PdfToolKind.SEARCHABLE -> {
                            Text("Reads the words on scanned pages so you can search, select and copy them. The pages look the same. Works for English and other languages in the Latin alphabet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        PdfToolKind.TO_WORD -> {
                            Text("Creates a Word document from the text. Scanned pages are read with text recognition. Pictures, tables and exact layout are not carried over.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        else -> Unit
                    }

                    if (encrypted && tool !in setOf(PdfToolKind.PROTECT, PdfToolKind.UNLOCK, PdfToolKind.SIGN_FORMS)) {
                        OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("PDF password (required)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {
            val doc = selectedDoc
            val actionEnabled = doc != null && when (tool) {
                PdfToolKind.SPLIT -> splitMode == SplitMode.SINGLE_PAGES || rangeSpec.isNotBlank()
                PdfToolKind.EXTRACT -> rangeSpec.isNotBlank()
                PdfToolKind.PROTECT -> password.isNotEmpty() && password == confirmPassword
                PdfToolKind.UNLOCK -> password.isNotEmpty()
                PdfToolKind.WATERMARK -> stampText.isNotBlank()
                PdfToolKind.PAGE_NUMBERS -> firstNumber.isNotEmpty()
                else -> true
            }
            val label = when (tool) {
                PdfToolKind.SPLIT -> "Split"
                PdfToolKind.ROTATE -> "Rotate"
                PdfToolKind.EXTRACT -> "Extract"
                PdfToolKind.PDF_TO_IMAGES -> "Export PNGs"
                PdfToolKind.PROTECT -> "Encrypt"
                PdfToolKind.UNLOCK -> "Unlock"
                PdfToolKind.SIGN_FORMS -> "Open"
                PdfToolKind.WATERMARK -> "Add watermark"
                PdfToolKind.PAGE_NUMBERS -> "Add numbers"
                PdfToolKind.COMPRESS -> "Make smaller"
                PdfToolKind.TO_WORD -> "Create document"
                PdfToolKind.SEARCHABLE -> "Recognise text"
                else -> "Run"
            }
            TextButton(enabled = actionEnabled, onClick = {
                if (doc != null) {
                    onDismiss()
                    when (tool) {
                        PdfToolKind.SPLIT -> onSplit(doc, splitMode, rangeSpec, password.takeIf { it.isNotEmpty() })
                        PdfToolKind.ROTATE -> onRotate(doc, rotationDegrees, rangeSpec, password.takeIf { it.isNotEmpty() })
                        PdfToolKind.EXTRACT -> onExtract(doc, rangeSpec, outputName.ifBlank { "${doc.displayName} Extract" }, password.takeIf { it.isNotEmpty() })
                        PdfToolKind.PDF_TO_IMAGES -> onPdfToImages(doc, rangeSpec, password.takeIf { it.isNotEmpty() })
                        PdfToolKind.PROTECT -> onProtect(doc, password, currentPassword.takeIf { it.isNotEmpty() })
                        PdfToolKind.UNLOCK -> onUnlock(doc, password)
                        PdfToolKind.SIGN_FORMS -> onOpenForSignForms(doc)
                        PdfToolKind.WATERMARK -> onWatermark(doc, stampText, listOf(0.1f, 0.18f, 0.34f)[strength], password.takeIf { it.isNotEmpty() })
                        PdfToolKind.PAGE_NUMBERS -> onPageNumbers(doc, numberPosition, firstNumber.toIntOrNull() ?: 1, showTotal, password.takeIf { it.isNotEmpty() })
                        PdfToolKind.COMPRESS -> onCompress(doc, smallest, password.takeIf { it.isNotEmpty() })
                        PdfToolKind.SEARCHABLE -> onSearchable(doc, password.takeIf { it.isNotEmpty() })
                        PdfToolKind.TO_WORD -> onToWord(doc, password.takeIf { it.isNotEmpty() })
                        else -> Unit
                    }
                }
            }) { Text(label, color = if (actionEnabled) KiteAction else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---- Local AI (On-device LocalAssistant) Sheet ---------------------------------------------

@Composable
internal fun LocalAssistantSheetContent(
    documents: List<DocumentEntity>,
    busy: Boolean,
    result: LocalAssistantResult?,
    onRunOnDoc: (DocumentEntity, LocalAssistantAction) -> Unit,
    onRunOnText: (String, LocalAssistantAction) -> Unit,
    onCopyResult: (String) -> Unit,
    onShareResult: (String) -> Unit,
    onSaveAsNote: (LocalAssistantResult) -> Unit,
    onClearResult: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val eligibleDocs = remember(documents) {
        documents.filter { it.kind == DocumentKind.WORD.name || it.kind == DocumentKind.PDF.name }
    }
    var usePaste by remember { mutableStateOf(eligibleDocs.isEmpty()) }
    var selectedDoc by remember(eligibleDocs) { mutableStateOf(eligibleDocs.firstOrNull()) }
    var pastedText by remember { mutableStateOf("") }
    var action by remember { mutableStateOf(LocalAssistantAction.SUMMARIZE) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KiteGlyphTile(KiteGlyphKind.LOCAL_AI, size = 40.dp)
            Column(Modifier.weight(1f)) {
                Text("Summarise text", style = MaterialTheme.typography.headlineMedium, color = cs.onSurface)
                Text("Picks out key sentences on this phone. It does not write new text.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KiteChip("From document", selected = !usePaste, onClick = { usePaste = false })
            KiteChip("Paste text", selected = usePaste, onClick = { usePaste = true })
        }

        if (usePaste) {
            OutlinedTextField(value = pastedText, onValueChange = { pastedText = it }, label = { Text("Paste your text") }, minLines = 3, maxLines = 6, modifier = Modifier.fillMaxWidth())
        } else if (eligibleDocs.isEmpty()) {
            Text("There are no documents or PDFs yet. You can paste text instead.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        } else {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                eligibleDocs.take(12).forEach { doc ->
                    val active = doc.id == selectedDoc?.id
                    Surface(
                        onClick = { selectedDoc = doc },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) MaterialTheme.colorScheme.surfaceVariant else hubElevated(),
                        border = BorderStroke(if (active) 1.dp else 0.5.dp, if (active) KiteAction else hubHairline()),
                    ) {
                        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            KiteFileTile(doc.extension, size = 22.dp)
                            Text(doc.displayName, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LocalAssistantAction.entries.forEach { candidate ->
                KiteChip(candidate.label, selected = action == candidate, onClick = { action = candidate })
            }
        }

        KiteButton(
            text = if (busy) "Working…" else "Get ${action.label.lowercase()}",
            onClick = {
                if (usePaste) onRunOnText(pastedText, action) else selectedDoc?.let { onRunOnDoc(it, action) }
            },
            enabled = !busy && (if (usePaste) pastedText.isNotBlank() else selectedDoc != null),
            container = KiteAction,
            content = Color.White,
            modifier = Modifier.fillMaxWidth(),
        )

        if (result != null) {
            Surface(shape = RoundedCornerShape(16.dp), color = hubElevated(), border = BorderStroke(1.dp, hubHairline()), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${result.action.label} · ${result.wordCount} words", style = MaterialTheme.typography.labelMedium, color = KiteAction)
                        IconButton(onClick = onClearResult, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.Close, "Clear result", modifier = Modifier.size(16.dp)) }
                    }
                    SelectionContainer { Text(result.text, style = MaterialTheme.typography.bodySmall, color = cs.onSurface) }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KiteButton("Copy", onClick = { onCopyResult(result.text) }, icon = Icons.Rounded.ContentCopy, compact = true, modifier = Modifier.weight(1f))
                        KiteButton("Share", onClick = { onShareResult(result.text) }, icon = Icons.Rounded.Share, compact = true, modifier = Modifier.weight(1f))
                    }
                    KiteButton("Save as a note", onClick = { onSaveAsNote(result) }, icon = Icons.Rounded.Add, container = KiteAction, content = Color.White, compact = true, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

// ---- Standard File Management & Info Dialogs -----------------------------------------------

@Composable
internal fun CreateDocumentDialog(
    initialKind: DocumentKind,
    initialExtension: String? = null,
    initialFolder: String,
    onDismiss: () -> Unit,
    onCreate: (DocumentKind, String, String, String) -> Unit,
) {
    var kind by remember { mutableStateOf(initialKind) }
    val formats = when (kind) {
        DocumentKind.WORD -> KiteCatalog.wordFormats
        DocumentKind.SHEET -> KiteCatalog.sheetFormats
        DocumentKind.SLIDES -> KiteCatalog.slidesFormats
        DocumentKind.PDF -> KiteCatalog.pdfFormats
        DocumentKind.UNKNOWN -> KiteCatalog.wordFormats
    }
    var extension by remember(kind, initialExtension) {
        mutableStateOf(if (initialExtension != null && initialExtension in formats) initialExtension else formats.first())
    }
    var name by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf(initialFolder) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hubDropdownBg(),
        title = { Text("New ${kind.label}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(DocumentKind.WORD, DocumentKind.SHEET, DocumentKind.SLIDES, DocumentKind.PDF).forEach { candidate ->
                        KiteChip(candidate.label, selected = kind == candidate, onClick = { kind = candidate })
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Document name") }, placeholder = { Text("Untitled ${kind.label}") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Format", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        formats.forEach { fmt -> KiteChip(fmt.uppercase(Locale.ROOT), selected = extension == fmt, onClick = { extension = fmt }) }
                    }
                }
                OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = { onCreate(kind, extension, name.ifBlank { "Untitled ${kind.label}" }, folder) }) {
                Text("Create", color = KiteAction, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun RenameDialog(currentName: String, extension: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hubDropdownBg(),
        title = { Text("Rename document") },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Name (.$extension)") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim()) }) { Text("Save", color = KiteAction, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun MoveToFolderDialog(itemCount: Int, existingFolders: List<String>, currentFolder: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var folder by remember { mutableStateOf(currentFolder) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hubDropdownBg(),
        title = { Text(if (itemCount == 1) "Move to folder" else "Move $itemCount items") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder name (blank = root)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (existingFolders.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        KiteChip("Root", selected = folder.isBlank(), onClick = { folder = "" })
                        existingFolders.forEach { existing -> KiteChip(existing, selected = folder == existing, onClick = { folder = existing }) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(folder.trim()) }) { Text("Move", color = KiteAction, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun NewFolderDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hubDropdownBg(),
        title = { Text("New folder") },
        text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Folder name") }, placeholder = { Text("Work, Personal, Receipts…") }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onCreate(name.trim()) }) { Text("Create", color = KiteAction, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun DocumentInfoDialog(doc: DocumentEntity, hasDraft: Boolean, fingerprint: FileFingerprint?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = hubDropdownBg(),
        title = { Text(doc.displayName) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                InfoLine("File", doc.fileName)
                InfoLine("Type", "${doc.kind} (.${doc.extension.uppercase(Locale.ROOT)})")
                InfoLine("Size", TextFormats.bytes(doc.sizeBytes))
                InfoLine("Folder", doc.folder.ifBlank { "My Documents" })
                InfoLine("Modified", TextFormats.relativeTime(doc.modifiedAt))
                InfoLine("Recovery draft", if (hasDraft) "Present" else "None")
                if (fingerprint != null) InfoLine("SHA-256", fingerprint.sha256.take(24) + "…")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = KiteAction) } },
    )
}


@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
