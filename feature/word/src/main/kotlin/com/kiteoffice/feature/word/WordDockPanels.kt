package com.kiteoffice.feature.word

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
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CropLandscape
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatLineSpacing
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.Superscript
import androidx.compose.material.icons.rounded.Subscript
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.FormatStrikethrough
import androidx.compose.material.icons.rounded.FormatClear
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.InsertPageBreak
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.design.DocInk
import com.kiteoffice.core.design.EditorToolTabBar
import com.kiteoffice.core.design.EditorToolToggle
import com.kiteoffice.core.design.FormatTypeBadge
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.engine.office.BlockStyle
import com.kiteoffice.engine.office.TextScript
import java.util.Locale
import kotlin.math.abs

internal enum class WordToolTab(val label: String) {
    HOME("Home"),
    INSERT("Insert"),
    LAYOUT("Layout"),
    REVIEW("Review"),
    FILE("File"),
}

@Composable
internal fun WordQuickColorStrip(
    currentArgb: Int?,
    onSelect: (Int?) -> Unit,
    onClose: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(color = cs.surface, modifier = Modifier.fillMaxWidth()) {
        Column {
            HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Color",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WordTextPalette.forEach { (_, argb) ->
                        val selected = currentArgb == argb
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(argb?.let { Color(it) } ?: cs.onSurface)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) DocInk else cs.outlineVariant,
                                    shape = CircleShape,
                                )
                                .clickable { onSelect(argb) },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (argb == null) {
                                Text(
                                    "A",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.surface,
                                )
                            }
                        }
                    }
                }
                Text(
                    "Done",
                    style = MaterialTheme.typography.labelMedium,
                    color = DocInk,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onClose)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }
}

@Composable
internal fun WordTabbedToolPanel(
    state: WordEditorState,
    selectedTab: WordToolTab,
    onSelectTab: (WordToolTab) -> Unit,
    onOpenPageSetup: () -> Unit,
    onOpenFind: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenRename: () -> Unit,
    onOpenRecovery: () -> Unit,
    onInsertPicture: () -> Unit,
    reader: ReadAloud,
    onJumpToBlock: (Int, String) -> Unit,
    onExportShare: (String) -> Unit,
    onExportSaf: (String) -> Unit,
    modifier: Modifier = Modifier,
    scrollableBody: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
    Surface(color = cs.surface, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant)
            EditorToolTabBar(
                tabs = WordToolTab.entries.map { it.label },
                selectedIndex = selectedTab.ordinal,
                onSelect = { onSelectTab(WordToolTab.entries[it]) },
                accentColor = DocInk,
            )
            val bodyModifier = if (scrollableBody) {
                Modifier.fillMaxWidth().height(276.dp).verticalScroll(rememberScrollState()).padding(14.dp)
            } else {
                Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(14.dp)
            }
            Column(modifier = bodyModifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (selectedTab) {
                    WordToolTab.HOME -> WordHomeToolTab(state = state)
                    WordToolTab.INSERT -> WordInsertToolTab(state = state, onInsertPicture = onInsertPicture)
                    WordToolTab.LAYOUT -> WordLayoutToolTab(state = state, onOpenPageSetup = onOpenPageSetup)
                    WordToolTab.REVIEW -> WordReviewToolTab(reader = reader, 
                        state = state,
                        onOpenFind = onOpenFind,
                        onOpenStats = onOpenStats,
                        onJumpToBlock = onJumpToBlock,
                    )
                    WordToolTab.FILE -> WordFileToolTab(
                        state = state,
                        onOpenRename = onOpenRename,
                        onOpenRecovery = onOpenRecovery,
                        onExportShare = onExportShare,
                        onExportSaf = onExportSaf,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordHomeToolTab(state: WordEditorState) {
    val block = state.selectedBlock ?: return
    val run = state.activeRunSample()
    val cs = MaterialTheme.colorScheme
    val isTableSelected = !state.canFormatText
    val isTable = block.tableId != null
    var linking by remember { mutableStateOf(false) }
    if (linking) WordLinkDialog(run.link.orEmpty(), onSave = state::setLink, onDismiss = { linking = false })
    val currentSize = run.fontSizeSp ?: defaultSizeForStyle(block.style)

    // Block styles (all real BlockStyle entries)
    PanelSectionLabel("Style")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BlockStyle.entries.forEach { style ->
            AccentChip(
                text = style.shortLabel(),
                selected = block.style == style && !isTable,
                onClick = { if (!isTable && !isTableSelected) state.setBlockStyle(style) },
            )
        }
    }

    // Font size stepper + B / I / U
    PanelSectionLabel("Font & Style")
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = cs.surfaceVariant.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, cs.outlineVariant),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(34.dp)
                        .clickable(enabled = !isTableSelected) { state.stepFontSize(-1f) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Remove, "Decrease font size", Modifier.size(16.dp), tint = cs.onSurface)
                }
                Text(
                    "${currentSize.toInt()} pt",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                Box(
                    Modifier
                        .size(34.dp)
                        .clickable(enabled = !isTableSelected) { state.stepFontSize(1f) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Add, "Increase font size", Modifier.size(16.dp), tint = cs.onSurface)
                }
            }
        }
        AccentChip("Auto", selected = run.fontSizeSp == null, onClick = { state.setFontSize(null) })
        Box(Modifier.padding(horizontal = 2.dp).width(1.dp).height(26.dp).background(cs.outlineVariant))
        EditorToolToggle(
            icon = Icons.Rounded.FormatBold,
            label = "B",
            selected = run.bold,
            onClick = state::toggleBold,
            accentColor = DocInk,
            enabled = !isTableSelected,
        )
        EditorToolToggle(
            icon = Icons.Rounded.FormatItalic,
            label = "I",
            selected = run.italic,
            onClick = state::toggleItalic,
            accentColor = DocInk,
            enabled = !isTableSelected,
        )
        EditorToolToggle(
            icon = Icons.Rounded.FormatUnderlined,
            label = "U",
            selected = run.underline,
            onClick = state::toggleUnderline,
            accentColor = DocInk,
            enabled = !isTableSelected,
        )
        EditorToolToggle(Icons.Rounded.FormatStrikethrough, "Strike", run.strike, state::toggleStrike, DocInk, enabled = !isTableSelected)
        EditorToolToggle(Icons.Rounded.Superscript, "Super", run.script == TextScript.SUPERSCRIPT, { state.toggleScript(TextScript.SUPERSCRIPT) }, DocInk, enabled = !isTableSelected)
        EditorToolToggle(Icons.Rounded.Subscript, "Sub", run.script == TextScript.SUBSCRIPT, { state.toggleScript(TextScript.SUBSCRIPT) }, DocInk, enabled = !isTableSelected)
        EditorToolToggle(Icons.Rounded.Link, "Link", run.link != null, { linking = true }, DocInk, enabled = !isTableSelected)
        EditorToolToggle(Icons.Rounded.FormatClear, "Clear", false, state::clearFormatting, DocInk, enabled = !isTableSelected)
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Default" to null, "Arial" to "Arial", "Times" to "Times New Roman", "Georgia" to "Georgia", "Courier" to "Courier New").forEach { (label, name) ->
            AccentChip(label, selected = run.fontFamily == name, onClick = { if (!isTableSelected) state.setFontFamily(name) })
        }
    }

    // Text color swatch row
    PanelSectionLabel("Text Color")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WordTextPalette.forEach { (name, argb) ->
            ColorSwatch(
                label = name,
                color = argb?.let { Color(it) } ?: cs.onSurface,
                selected = run.colorArgb == argb,
                isNone = argb == null,
                onClick = { if (!isTableSelected) state.setTextColor(argb) },
            )
        }
    }

    // Highlight swatch row
    PanelSectionLabel("Highlight")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        WordHighlightPalette.forEach { (name, argb) ->
            ColorSwatch(
                label = name,
                color = argb?.let { Color(it) } ?: cs.surface,
                selected = run.highlightArgb == argb,
                isNone = argb == null,
                onClick = { if (!isTableSelected) state.setHighlightColor(argb) },
            )
        }
    }

    if (isTable && state.activeCell != null) {
        PanelSectionLabel("Cell colour")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (listOf("None" to null, "Grey" to 0xFFEFEDE8.toInt()) + WordHighlightPalette.drop(1)).forEach { (name, argb) ->
                ColorSwatch(label = name, color = argb?.let { Color(it) } ?: cs.surface, selected = false, isNone = argb == null, onClick = { state.setCellFill(argb) })
            }
        }
    }

    // Alignment
    PanelSectionLabel("Alignment")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        alignmentIconItems().forEach { (align, icon, label) ->
            val selected = state.activeAlignment() == align
            Surface(
                onClick = { state.setBlockAlignment(align) },
                shape = RoundedCornerShape(10.dp),
                color = if (selected) DocInk.copy(alpha = 0.14f) else cs.surfaceVariant.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, if (selected) DocInk.copy(alpha = 0.45f) else cs.outlineVariant),
                modifier = Modifier.weight(1f).height(38.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        icon,
                        contentDescription = label,
                        tint = if (selected) DocInk else cs.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }

    // Paragraph & line spacing
    PanelSectionLabel("Line & Paragraph Spacing")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        WordParagraphSpacing.entries.forEach { sp ->
            AccentChip(sp.label, selected = state.meta.spacing == sp, onClick = { state.setParagraphSpacing(sp) })
        }
        Box(Modifier.padding(horizontal = 2.dp).width(1.dp).height(28.dp).background(cs.outlineVariant))
        Icon(
            Icons.Rounded.FormatLineSpacing,
            contentDescription = null,
            tint = cs.onSurfaceVariant,
            modifier = Modifier.size(18.dp).align(Alignment.CenterVertically),
        )
        WordLineSpacing.entries.forEach { ls ->
            AccentChip(ls.label, selected = state.meta.lineSpacing == ls, onClick = { state.setLineSpacing(ls) })
        }
    }

    // Block actions
    PanelSectionLabel("Block Actions")
    val selId = state.selectedBlockId
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        EditorToolToggle(
            icon = Icons.Rounded.KeyboardArrowUp,
            label = "Up",
            selected = false,
            enabled = state.canMoveBlock(selId, -1),
            onClick = { if (selId != null) state.moveBlock(selId, -1) },
            accentColor = DocInk,
            modifier = Modifier.weight(1f),
        )
        EditorToolToggle(
            icon = Icons.Rounded.KeyboardArrowDown,
            label = "Down",
            selected = false,
            enabled = state.canMoveBlock(selId, 1),
            onClick = { if (selId != null) state.moveBlock(selId, 1) },
            accentColor = DocInk,
            modifier = Modifier.weight(1f),
        )
        EditorToolToggle(
            icon = Icons.Rounded.ContentCopy,
            label = "Copy",
            selected = false,
            enabled = selId != null,
            onClick = { if (selId != null) state.duplicateBlock(selId) },
            accentColor = DocInk,
            modifier = Modifier.weight(1f),
        )
        EditorToolToggle(
            icon = Icons.Rounded.DeleteOutline,
            label = "Delete",
            selected = false,
            enabled = selId != null,
            onClick = { if (selId != null) state.deleteBlock(selId) },
            accentColor = cs.error,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun WordInsertToolTab(state: WordEditorState, onInsertPicture: () -> Unit) {
    var showTableSizes by remember { mutableStateOf(false) }
    val selectedTable = state.selectedTable

    PanelSectionLabel("Content Blocks")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InsertGridButton(Icons.AutoMirrored.Rounded.Notes, "Paragraph", Modifier.weight(1f)) {
                state.addBlock(BlockStyle.BODY)
            }
            InsertGridButton(Icons.Rounded.Title, "Heading 1", Modifier.weight(1f)) {
                state.addBlock(BlockStyle.HEADING_1)
            }
            InsertGridButton(Icons.Rounded.Title, "Heading 2", Modifier.weight(1f)) {
                state.addBlock(BlockStyle.HEADING_2)
            }
            InsertGridButton(Icons.Rounded.Image, "Picture", Modifier.weight(1f), onClick = onInsertPicture)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InsertGridButton(Icons.AutoMirrored.Rounded.FormatListBulleted, "Bullet List", Modifier.weight(1f)) {
                state.addBlock(BlockStyle.BULLET)
            }
            InsertGridButton(Icons.Rounded.FormatListNumbered, "Numbered", Modifier.weight(1f)) {
                state.addBlock(BlockStyle.NUMBERED)
            }
            InsertGridButton(Icons.Rounded.InsertPageBreak, "Page Break", Modifier.weight(1f)) {
                state.insertPageBreak()
            }
            InsertGridButton(
                Icons.Rounded.TableChart,
                "Table",
                Modifier.weight(1f),
                highlighted = showTableSizes || selectedTable != null,
            ) {
                showTableSizes = !showTableSizes
            }
        }
    }

    if (showTableSizes) {
        PanelSectionLabel("New Table Size")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(2 to 2, 3 to 3, 4 to 3, 5 to 4, 8 to 5).forEach { (r, c) ->
                AccentChip("${r}×${c}", selected = false, onClick = {
                    state.insertTable(r, c)
                    showTableSizes = false
                })
            }
        }
    }

    if (selectedTable != null) {
        PanelSectionLabel("Selected Table (${selectedTable.rows.size}×${selectedTable.rows.firstOrNull()?.size ?: 0})")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentChip("+ Row", selected = false, onClick = { state.addTableRow(selectedTable.id) })
            AccentChip("+ Column", selected = false, onClick = { state.addTableColumn(selectedTable.id) })
            AccentChip("− Row", selected = false, onClick = { state.deleteTableRow(selectedTable.id) })
            AccentChip("− Column", selected = false, onClick = { state.deleteTableColumn(selectedTable.id) })
            KiteButton(
                "Remove Table",
                onClick = { state.deleteTable(selectedTable.id) },
                container = MaterialTheme.colorScheme.errorContainer,
                content = MaterialTheme.colorScheme.onErrorContainer,
                compact = true,
            )
        }
    }
}

@Composable
private fun WordLayoutToolTab(
    state: WordEditorState,
    onOpenPageSetup: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val marginIn = (state.document.marginTwips / 1440f).coerceIn(0.25f, 2f)
    val pageWIn = state.document.pageWidthTwips / 1440f
    val pageHIn = state.document.pageHeightTwips / 1440f

    PanelSectionLabel("Orientation & Paper")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EditorToolToggle(
            icon = Icons.Rounded.CropPortrait,
            label = "Portrait",
            selected = !state.isLandscape,
            onClick = { state.setOrientation(false) },
            accentColor = DocInk,
            modifier = Modifier.weight(1f),
        )
        EditorToolToggle(
            icon = Icons.Rounded.CropLandscape,
            label = "Landscape",
            selected = state.isLandscape,
            onClick = { state.setOrientation(true) },
            accentColor = DocInk,
            modifier = Modifier.weight(1f),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WordPagePreset.entries.forEach { preset ->
            AccentChip(
                text = preset.label,
                selected = state.pagePreset == preset,
                onClick = { state.setPagePreset(preset) },
            )
        }
    }

    PanelSectionLabel("Margins · ${String.format(Locale.US, "%.2f", marginIn)} in")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Narrow" to 720, "Normal" to 1440, "Wide" to 2160).forEach { (label, twips) ->
            AccentChip(
                text = label,
                selected = abs(state.document.marginTwips - twips) < 120,
                onClick = { state.setMarginTwips(twips) },
            )
        }
    }
    Slider(
        value = marginIn,
        onValueChange = { state.setMarginTwips((it * 1440f).toInt()) },
        valueRange = 0.25f..2.0f,
        colors = SliderDefaults.colors(thumbColor = DocInk, activeTrackColor = DocInk),
    )

    // Header & Footer trigger card
    Surface(
        onClick = onOpenPageSetup,
        shape = RoundedCornerShape(12.dp),
        color = cs.surfaceVariant.copy(alpha = 0.48f),
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)).background(DocInk.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Subtitles, null, Modifier.size(18.dp), tint = DocInk)
            }
            Column(Modifier.weight(1f)) {
                Text("Header, Footer & Page Numbers", style = MaterialTheme.typography.labelLarge)
                val summary = buildString {
                    append(state.effectiveHeaderText.ifBlank { "No header" })
                    append(" · ")
                    append(state.effectiveFooterText.ifBlank { "No footer" })
                    if (state.showPageNumbers) append(" · #")
                }
                Text(summary, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.Settings, "Open Page Setup", Modifier.size(18.dp), tint = DocInk)
        }
    }

    // Page preview info card
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DocInk.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, DocInk.copy(alpha = 0.24f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    "${state.pagePreset.label} · ${if (state.isLandscape) "Landscape" else "Portrait"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = DocInk,
                )
                Text(
                    "${String.format(Locale.US, "%.1f × %.1f in", pageWIn, pageHIn)} · ${state.estimatedPageCount} page${if (state.estimatedPageCount == 1) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Text(
                "${state.meta.spacing.label} · ${state.meta.lineSpacing.label}",
                style = MaterialTheme.typography.labelSmall,
                color = DocInk,
            )
        }
    }
}

@Composable
private fun WordReviewToolTab(
    state: WordEditorState,
    onOpenFind: () -> Unit,
    onOpenStats: () -> Unit,
    onJumpToBlock: (Int, String) -> Unit,
    reader: ReadAloud,
) {
    ReadAloudRow(state, reader)
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = cs.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatMini("${state.words}", "Words")
            StatMini("${state.document.characterCount}", "Chars")
            StatMini("${state.estimatedPageCount}", "Pages")
            StatMini("${state.readMinutes}m", "Read")
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KiteButton(
            text = "Find & Replace",
            icon = Icons.Rounded.FindReplace,
            onClick = onOpenFind,
            container = DocInk,
            content = Color.White,
            compact = true,
            modifier = Modifier.weight(1f),
        )
        KiteButton(
            text = "Full Stats",
            icon = Icons.Rounded.Analytics,
            onClick = onOpenStats,
            container = cs.surfaceVariant,
            content = cs.onSurface,
            compact = true,
            modifier = Modifier.weight(1f),
        )
    }

    HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant)
    WordOutlinePanel(state = state, onJumpToBlock = onJumpToBlock)
    HorizontalDivider(thickness = 0.5.dp, color = cs.outlineVariant)
    WordAssistantPanel(state = state, embedded = true)
}

@Composable
private fun WordFileToolTab(
    state: WordEditorState,
    onOpenRename: () -> Unit,
    onOpenRecovery: () -> Unit,
    onExportShare: (String) -> Unit,
    onExportSaf: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KiteButton(
            text = "Save Now",
            icon = Icons.Rounded.Save,
            onClick = { state.saveNow(silent = false) },
            container = DocInk,
            content = Color.White,
            compact = true,
            modifier = Modifier.weight(1f),
        )
        KiteButton(
            text = "Rename",
            icon = Icons.Rounded.DriveFileRenameOutline,
            onClick = onOpenRename,
            container = cs.surfaceVariant,
            content = cs.onSurface,
            compact = true,
            modifier = Modifier.weight(1f),
        )
    }

    if (state.hasRecoveryDraft) {
        Surface(
            onClick = onOpenRecovery,
            shape = RoundedCornerShape(10.dp),
            color = cs.tertiaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Rounded.Restore, null, Modifier.size(18.dp), tint = cs.onTertiaryContainer)
                Text(
                    "Recover unsaved draft (${state.recoveryDraftTime?.let { TextFormats.relativeTime(it) } ?: "recent"})",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onTertiaryContainer,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    val lastSaved = state.lastSavedAt?.let { TextFormats.relativeTime(it) } ?: "Not saved yet"
    Text(
        "Format: .${state.normalizedExt.uppercase(Locale.ROOT)} · Last saved: $lastSaved · Local only",
        style = MaterialTheme.typography.bodySmall,
        color = cs.onSurfaceVariant,
    )

    PanelSectionLabel("Export As")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        WordExportFormats.forEach { (ext, title, detail) ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.65f)),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FormatTypeBadge(extension = ext, size = 32.dp)
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(detail, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp, fontWeight = FontWeight.Normal), color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    KiteIconButton(Icons.Rounded.SaveAlt, "Save $ext", { onExportSaf(ext) }, tint = DocInk)
                    KiteIconButton(Icons.Rounded.Share, "Share $ext", { onExportShare(ext) })
                }
            }
        }
    }
}

@Composable
private fun InsertGridButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (highlighted) DocInk.copy(alpha = 0.14f) else cs.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, if (highlighted) DocInk.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.6f)),
    ) {
        Column(
            Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = DocInk, modifier = Modifier.size(20.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                color = if (highlighted) DocInk else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PanelSectionLabel(text: String) {
    Text(
        text.uppercase(Locale.ROOT),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun StatMini(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleSmall, color = DocInk, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.2.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
