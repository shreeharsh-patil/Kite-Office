package com.kiteoffice.feature.word

import com.kiteoffice.core.design.onTone
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignJustify
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.design.DocInk
import com.kiteoffice.core.design.FormatTypeBadge
import com.kiteoffice.core.design.KiteBadge
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.engine.office.BlockAlignment
import com.kiteoffice.engine.office.BlockStyle
import java.util.Locale
import kotlin.math.ceil

internal val WordTextPalette: List<Pair<String, Int?>> = listOf(
    "Auto" to null,
    "Ink" to 0xFF171A1F.toInt(),
    "Slate" to 0xFF4A5568.toInt(),
    "Blue" to 0xFF2B6CB0.toInt(),
    "Green" to 0xFF1F7A4D.toInt(),
    "Rust" to 0xFFC93434.toInt(),
    "Orange" to 0xFFD95D2B.toInt(),
    "Plum" to 0xFF6B4EC9.toInt(),
)

internal val WordHighlightPalette: List<Pair<String, Int?>> = listOf(
    "None" to null,
    "Yellow" to 0xFFFFF176.toInt(),
    "Mint" to 0xFFC8F0D8.toInt(),
    "Sky" to 0xFFCFE4FA.toInt(),
    "Peach" to 0xFFFFDACB.toInt(),
    "Lilac" to 0xFFE6DCF9.toInt(),
)

internal val WordExportFormats = listOf(
    Triple("docx", "Word Document (.docx)", "Rich paragraphs, headings, lists, tables & headers"),
    Triple("odt", "OpenDocument (.odt)", "Open standard editable text document"),
    Triple("rtf", "Rich Text (.rtf)", "Broadly compatible basic formatting"),
    Triple("md", "Markdown (.md)", "Headings, quotes, lists, bold & italic"),
    Triple("txt", "Plain Text (.txt)", "Unformatted UTF-8 paragraphs"),
)

@Composable
internal fun AccentChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) DocInk else cs.surfaceVariant.copy(alpha = 0.7f),
        contentColor = if (selected) onTone(DocInk) else cs.onSurface,
        border = BorderStroke(1.dp, if (selected) DocInk else cs.outlineVariant),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
        )
    }
}

@Composable
internal fun StyleTogglePill(
    label: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) DocInk else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (selected) onTone(DocInk) else MaterialTheme.colorScheme.onSurface,
    ) {
        Row(Modifier.padding(horizontal = 13.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, label, Modifier.size(18.dp))
        }
    }
}

@Composable
internal fun ColorSwatch(label: String, color: Color, selected: Boolean, isNone: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(color)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) DocInk else MaterialTheme.colorScheme.outlineVariant,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (isNone) {
                if (label == "Auto") {
                    Text("A", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.surface)
                } else {
                    Icon(Icons.Rounded.Close, label, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.2.sp),
            color = if (selected) DocInk else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
internal fun WordOutlinePanel(
    state: WordEditorState,
    onJumpToBlock: (Int, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val items = state.outlineItems
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Rounded.Description, null, Modifier.size(16.dp), tint = DocInk)
            Text("Outline", style = MaterialTheme.typography.titleSmall)
            if (items.isNotEmpty()) {
                Spacer(Modifier.weight(1f))
                Text("${items.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (items.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    "Apply Title, Heading 1, or Heading 2 to build a jumpable document outline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items.forEach { item ->
                    val indent = when (item.style) {
                        BlockStyle.HEADING_3 -> 28.dp
                        BlockStyle.HEADING_2 -> 18.dp
                        BlockStyle.HEADING_1 -> 8.dp
                        else -> 0.dp
                    }
                    val selected = state.selectedBlockId == item.blockId
                    Surface(
                        onClick = { onJumpToBlock(item.blockIndex, item.blockId) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) DocInk.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = if (selected) BorderStroke(1.dp, DocInk.copy(alpha = 0.35f)) else null,
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 10.dp + indent, end = 10.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                item.style.shortBadge(),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                color = if (selected) DocInk else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                item.text,
                                style = if (item.style == BlockStyle.TITLE) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodySmall,
                                fontWeight = if (item.style == BlockStyle.HEADING_2 || item.style == BlockStyle.HEADING_3) FontWeight.Normal else FontWeight.SemiBold,
                                color = if (selected) DocInk else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordAssistantPanel(
    state: WordEditorState,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
) {
    val clipboard = LocalClipboardManager.current
    Column(
        modifier = if (embedded) modifier.fillMaxWidth() else modifier.verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(17.dp), tint = DocInk)
            Text("Local Assistant", style = MaterialTheme.typography.titleSmall)
            KiteBadge("Offline", color = DocInk.copy(alpha = 0.14f), contentColor = DocInk)
        }
        Text(
            "Picks out key sentences and trims filler words on this phone. It does not write new text.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentChip("Whole doc", selected = state.assistantScopeAll, onClick = { state.assistantScopeAll = true })
            AccentChip("Selected block", selected = !state.assistantScopeAll, onClick = { state.assistantScopeAll = false })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WordAssistantMode.entries.forEach { mode ->
                AccentChip(mode.label, selected = state.assistantMode == mode, onClick = { state.runAssistant(mode) })
            }
        }
        if (state.assistantOutput.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    state.assistantOutput,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                KiteButton("Insert", onClick = { state.insertAssistantOutput() }, container = DocInk, content = Color.White, compact = true)
                if (!state.assistantScopeAll && state.selectedBlock?.tableId == null) {
                    KiteButton(
                        "Replace block",
                        onClick = { state.applyTightenToSelectionOrDocument() },
                        container = DocInk.copy(alpha = 0.14f),
                        content = DocInk,
                        compact = true,
                    )
                }
                KiteButton(
                    "Copy",
                    onClick = {
                        clipboard.setText(AnnotatedString(state.assistantOutput))
                        state.message = "Copied assistant output"
                    },
                    container = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurface,
                    compact = true,
                )
            }
        }
    }
}

@Composable
internal fun WordFindReplaceSheet(
    state: WordEditorState,
    onJumpToMatch: (WordMatch) -> Unit,
    onDismiss: () -> Unit,
) {
    val matches = state.findMatches
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.FindReplace, null, tint = DocInk)
            Spacer(Modifier.width(8.dp))
            Text("Find & Replace", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            KiteIconButton(Icons.Rounded.Close, "Close", onDismiss)
        }
        OutlinedTextField(
            value = state.findQuery,
            onValueChange = {
                state.findQuery = it
                state.activeMatchIndex = 0
            },
            label = { Text("Find") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.replaceQuery,
            onValueChange = { state.replaceQuery = it },
            label = { Text("Replace with") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = state.findMatchCase, onCheckedChange = { state.findMatchCase = it })
                Spacer(Modifier.width(8.dp))
                Text("Match case", style = MaterialTheme.typography.bodySmall)
            }
            Text(
                if (state.findQuery.isEmpty()) "0 matches" else "${if (matches.isEmpty()) 0 else state.activeMatchIndex.coerceIn(0, matches.lastIndex) + 1} / ${matches.size}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            KiteIconButton(
                Icons.Rounded.KeyboardArrowUp,
                "Previous match",
                enabled = matches.isNotEmpty(),
                onClick = { state.moveMatch(-1)?.let(onJumpToMatch) },
            )
            KiteIconButton(
                Icons.Rounded.KeyboardArrowDown,
                "Next match",
                enabled = matches.isNotEmpty(),
                onClick = { state.moveMatch(1)?.let(onJumpToMatch) },
            )
            Spacer(Modifier.weight(1f))
            KiteButton(
                "Replace",
                enabled = matches.isNotEmpty(),
                onClick = { state.replaceCurrentMatch() },
                container = MaterialTheme.colorScheme.surfaceVariant,
                content = MaterialTheme.colorScheme.onSurface,
                compact = true,
            )
            KiteButton(
                "All",
                enabled = matches.isNotEmpty(),
                onClick = { state.replaceAllMatches() },
                container = DocInk,
                content = Color.White,
                compact = true,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WordPageSetupDialog(
    state: WordEditorState,
    onDismiss: () -> Unit,
) {
    var preset by remember { mutableStateOf(state.pagePreset) }
    var landscape by remember { mutableStateOf(state.isLandscape) }
    var marginInches by remember { mutableStateOf((state.document.marginTwips / 1440f).coerceIn(0.25f, 2f)) }
    var header by remember { mutableStateOf(state.effectiveHeaderText) }
    var footer by remember { mutableStateOf(state.effectiveFooterText) }
    var showPageNumbers by remember { mutableStateOf(state.showPageNumbers) }
    var spacing by remember { mutableStateOf(state.meta.spacing) }
    var lineSpacing by remember { mutableStateOf(state.meta.lineSpacing) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Page Setup") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Paper size", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WordPagePreset.entries.forEach { p ->
                        AccentChip(p.label, selected = preset == p, onClick = { preset = p })
                    }
                }
                Text("Orientation", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccentChip("Portrait", selected = !landscape, onClick = { landscape = false })
                    AccentChip("Landscape", selected = landscape, onClick = { landscape = true })
                }
                Text("Margins · ${String.format(Locale.US, "%.2f", marginInches)} in", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Narrow" to 0.5f, "Normal" to 1.0f, "Wide" to 1.5f).forEach { (lbl, inches) ->
                        AccentChip(lbl, selected = kotlin.math.abs(marginInches - inches) < 0.08f, onClick = { marginInches = inches })
                    }
                }
                Slider(
                    value = marginInches,
                    onValueChange = { marginInches = it },
                    valueRange = 0.25f..2.0f,
                    colors = SliderDefaults.colors(thumbColor = DocInk, activeTrackColor = DocInk),
                )
                Text("Paragraph spacing", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WordParagraphSpacing.entries.forEach { sp ->
                        AccentChip(sp.label, selected = spacing == sp, onClick = { spacing = sp })
                    }
                }
                Text("Line spacing", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WordLineSpacing.entries.forEach { ls ->
                        AccentChip(ls.label, selected = lineSpacing == ls, onClick = { lineSpacing = ls })
                    }
                }
                OutlinedTextField(
                    value = header,
                    onValueChange = { header = it },
                    label = { Text("Header text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = footer,
                    onValueChange = { footer = it },
                    label = { Text("Footer text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Page numbers", style = MaterialTheme.typography.labelLarge)
                        Text("Show in footer preview & DOCX export", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = showPageNumbers, onCheckedChange = { showPageNumbers = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                state.updatePageSetup(
                    preset = preset,
                    landscape = landscape,
                    marginTwips = (marginInches * 1440f).toInt(),
                    header = header.trim(),
                    footer = footer.trim(),
                    spacing = spacing,
                    lineSpacing = lineSpacing,
                    showPageNumbers = showPageNumbers,
                )
                onDismiss()
            }) { Text("Apply", color = DocInk, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun WordStatsDialog(
    state: WordEditorState,
    onDismiss: () -> Unit,
) {
    val words = state.document.wordCount
    val speakingMin = ceil(words / 130.0).toInt().coerceAtLeast(if (words == 0) 0 else 1)
    val rows = listOf(
        "Words" to "$words",
        "Characters (with spaces)" to "${state.characterCountWithSpaces}",
        "Characters (no spaces)" to "${state.document.characterCount}",
        "Paragraphs" to "${state.paragraphCount}",
        "Sentences" to "${state.sentenceCount}",
        "Tables" to "${state.document.tables.size}",
        "Estimated pages" to "${state.estimatedPageCount}",
        "Reading time" to "${TextFormats.readingMinutes(state.document.plainText)} min",
        "Speaking time" to "$speakingMin min",
        "Format" to ".${state.normalizedExt.uppercase(Locale.ROOT)}",
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Word Count & Stats") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEachIndexed { idx, (label, value) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                    }
                    if (idx < rows.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = DocInk, fontWeight = FontWeight.Bold) }
        },
    )
}

@Composable
internal fun WordRenameDialog(
    currentTitle: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(currentTitle) { mutableStateOf(currentTitle) }
    val valid = draft.trim().isNotEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename Document") },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text("Document title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onConfirm(draft.trim())
                    onDismiss()
                },
            ) { Text("Save", color = if (valid) DocInk else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun WordRecoveryDialog(
    draftTime: Long?,
    onRestore: () -> Unit,
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
) {
    val stamp = draftTime?.let { TextFormats.relativeTime(it) } ?: "recently"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Recover Unsaved Draft") },
        text = {
            Text(
                "A crash-recovery draft saved $stamp is available on this device. Restore it into the editor, or discard it to keep the last saved file.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onRestore() }) {
                Text("Restore", color = DocInk, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onDismiss(); onDiscard() }) {
                    Text("Discard", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
internal fun WordFileInfoDialog(
    state: WordEditorState,
    onDismiss: () -> Unit,
) {
    val sizeBytes = state.file.takeIf { it.isFile }?.length() ?: 0L
    val modified = state.lastSavedAt?.let { TextFormats.relativeTime(it) } ?: "Unknown"
    val rows = listOf(
        "Title" to state.currentTitle,
        "Format" to ".${state.normalizedExt.uppercase(Locale.ROOT)}",
        "File name" to state.file.name,
        "Size" to if (sizeBytes > 0L) TextFormats.bytes(sizeBytes) else "—",
        "Words" to "${state.document.wordCount}",
        "Paragraphs" to "${state.paragraphCount}",
        "Tables" to "${state.document.tables.size}",
        "Estimated pages" to "${state.estimatedPageCount}",
        "Page size" to "${state.pagePreset.label} (${if (state.isLandscape) "Landscape" else "Portrait"})",
        "Last saved" to modified,
        "Storage" to "Local device only",
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("File Info") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEachIndexed { idx, (label, value) ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            value,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (idx < rows.lastIndex) {
                        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done", color = DocInk, fontWeight = FontWeight.Bold) }
        },
    )
}

@Composable
internal fun WordExportSheet(
    onExportShare: (String) -> Unit,
    onExportSaf: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Export & Share", style = MaterialTheme.typography.titleLarge)
        Text(
            "Choose a format to share or save a copy.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        WordExportFormats.forEach { (ext, title, detail) ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    FormatTypeBadge(extension = ext, size = 38.dp)
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    KiteIconButton(Icons.Rounded.SaveAlt, "Save $ext", { onDismiss(); onExportSaf(ext) }, tint = DocInk)
                    KiteIconButton(Icons.Rounded.Share, "Share $ext", { onDismiss(); onExportShare(ext) })
                }
            }
        }
    }
}

internal fun alignmentIconItems() = listOf(
    Triple(BlockAlignment.START, Icons.AutoMirrored.Rounded.FormatAlignLeft, "Align left"),
    Triple(BlockAlignment.CENTER, Icons.Rounded.FormatAlignCenter, "Align center"),
    Triple(BlockAlignment.END, Icons.AutoMirrored.Rounded.FormatAlignRight, "Align right"),
    Triple(BlockAlignment.JUSTIFY, Icons.Rounded.FormatAlignJustify, "Justify"),
)

internal fun alignmentIconFor(alignment: BlockAlignment) = when (alignment) {
    BlockAlignment.START -> Icons.AutoMirrored.Rounded.FormatAlignLeft
    BlockAlignment.CENTER -> Icons.Rounded.FormatAlignCenter
    BlockAlignment.END -> Icons.AutoMirrored.Rounded.FormatAlignRight
    BlockAlignment.JUSTIFY -> Icons.Rounded.FormatAlignJustify
}

internal fun BlockStyle.shortLabel(): String = when (this) {
    BlockStyle.BODY -> "Body"
    BlockStyle.TITLE -> "Title"
    BlockStyle.HEADING_1 -> "H1"
    BlockStyle.HEADING_2 -> "H2"
    BlockStyle.HEADING_3 -> "H3"
    BlockStyle.QUOTE -> "Quote"
    BlockStyle.BULLET -> "Bullet"
    BlockStyle.NUMBERED -> "Numbered"
}

internal fun BlockStyle.shortBadge(): String = when (this) {
    BlockStyle.TITLE -> "T"
    BlockStyle.HEADING_1 -> "H1"
    BlockStyle.HEADING_2 -> "H2"
    BlockStyle.HEADING_3 -> "H3"
    else -> "¶"
}

internal fun defaultSizeForStyle(style: BlockStyle): Float = when (style) {
    BlockStyle.TITLE -> 26f
    BlockStyle.HEADING_1 -> 17f
    BlockStyle.HEADING_2 -> 14f
    BlockStyle.HEADING_3 -> 12f
    else -> 11f
}
