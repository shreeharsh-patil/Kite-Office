package com.kiteoffice.feature.slides

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.FlipToBack
import androidx.compose.material.icons.rounded.FlipToFront
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatAlignJustify
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignCenter
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteChip
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.core.design.SlidesOrange
import com.kiteoffice.engine.office.ChartKind
import com.kiteoffice.engine.office.ChartSeries
import com.kiteoffice.engine.office.SlideAlign
import com.kiteoffice.engine.office.SlideAnchor
import com.kiteoffice.engine.office.SlideBlock
import com.kiteoffice.engine.office.SlideChart
import com.kiteoffice.engine.office.SlideCrop
import com.kiteoffice.engine.office.SlideTable
import com.kiteoffice.engine.office.SlideTableCell
import kotlin.math.roundToInt

internal class SlideInsertActions(
    val onPicture: () -> Unit,
    val onReplacePicture: () -> Unit,
    val onTable: (Int, Int) -> Unit,
    val onEditContent: (String) -> Unit,
)

// ---- typing ----------------------------------------------------------------------------------

/** The text of the selected block, in a field above the keyboard. The slide changes with every letter. */
@Composable
internal fun SlideTextBar(state: SlidesEditorState, block: SlideBlock, onDone: () -> Unit) {
    val focus = remember { FocusRequester() }
    var field by remember(block.id) { mutableStateOf(TextFieldValue(block.text, TextRange(block.text.length))) }
    LaunchedEffect(block.id) { focus.requestFocus() }
    // Undo, or a list button, changes the text from outside the field.
    LaunchedEffect(block.text) {
        // The deck is asked again, because more letters may have been typed since this text was shown.
        val now = state.currentSlide.blocks.firstOrNull { it.id == block.id }?.text ?: return@LaunchedEffect
        if (field.text != now) field = TextFieldValue(now, TextRange(now.length))
    }
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                StylePill(Icons.Rounded.FormatBold, "Bold", block.bold) { state.toggleBlockBold(block.id) }
                StylePill(Icons.Rounded.FormatItalic, "Italic", block.italic) { state.toggleBlockItalic(block.id) }
                StylePill(Icons.Rounded.FormatUnderlined, "Underline", block.underline) { state.toggleBlockUnderline(block.id) }
                StylePill(Icons.AutoMirrored.Rounded.FormatListBulleted, "Bulleted list", SlidesEditorState.isList(block.text, false)) { state.toggleList(block.id, false) }
                StylePill(Icons.Rounded.FormatListNumbered, "Numbered list", SlidesEditorState.isList(block.text, true)) { state.toggleList(block.id, true) }
                KiteIconButton(Icons.Rounded.Remove, "Smaller text", { state.updateBlockFontSize(block.id, block.fontSizeSp - 2) })
                Text("${block.fontSizeSp.roundToInt()}", style = MaterialTheme.typography.labelLarge)
                KiteIconButton(Icons.Rounded.Add, "Larger text", { state.updateBlockFontSize(block.id, block.fontSizeSp + 2) })
            }
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = field,
                    onValueChange = { next ->
                        field = continueList(field, next)
                        state.updateBlockText(block.id, field.text)
                    },
                    placeholder = { Text("Type here") },
                    maxLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).focusRequester(focus),
                )
                KiteButton("Done", onClick = onDone, compact = true)
            }
        }
    }
}

private val LIST_MARK = Regex("^( *)(\u2022|(\\d{1,2})\\.) ")

/** Pressing Enter in a list starts the next point. Pressing it on an empty point ends the list. */
internal fun continueList(before: TextFieldValue, after: TextFieldValue): TextFieldValue {
    val at = after.selection.start
    if (after.text.length != before.text.length + 1 || at == 0 || after.text[at - 1] != '\n') return after
    val lineStart = after.text.lastIndexOf('\n', at - 2) + 1
    val line = after.text.substring(lineStart, at - 1)
    val mark = LIST_MARK.find(line) ?: return after
    if (line.length == mark.value.length) return TextFieldValue(after.text.removeRange(lineStart, at), TextRange(lineStart))
    val next = mark.groupValues[1] + (mark.groupValues[3].toIntOrNull()?.let { "${it + 1}. " } ?: "\u2022 ")
    return TextFieldValue(after.text.substring(0, at) + next + after.text.substring(at), TextRange(at + next.length))
}

// ---- insert ----------------------------------------------------------------------------------

@Composable
private fun InsertTile(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = modifier) {
        Column(Modifier.padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, Modifier.size(22.dp), tint = SlidesOrange)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InsertElementPanel(state: SlidesEditorState, actions: SlideInsertActions, modifier: Modifier = Modifier) {
    var choosing by remember { mutableStateOf("") }
    Column(modifier.verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InsertTile(Icons.Rounded.TextFields, "Text", Modifier.weight(1f)) { state.addTextBox(); state.selectedBlockId?.let(actions.onEditContent) }
            InsertTile(Icons.Rounded.Image, "Picture", Modifier.weight(1f), actions.onPicture)
            InsertTile(Icons.Rounded.TableChart, "Table", Modifier.weight(1f)) { choosing = if (choosing == "table") "" else "table" }
            InsertTile(Icons.Rounded.BarChart, "Chart", Modifier.weight(1f)) { choosing = if (choosing == "chart") "" else "chart" }
        }
        if (choosing == "table") {
            Text("Rows and columns", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((r, c) in listOf(2 to 2, 3 to 3, 4 to 3, 4 to 4, 5 to 4, 6 to 5)) KiteChip("$r \u00D7 $c", onClick = { choosing = ""; actions.onTable(r, c) })
            }
        }
        if (choosing == "chart") {
            Text("Kind of chart", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChartKind.entries.forEach { kind -> KiteChip(kind.label, onClick = { choosing = ""; state.addChart(kind); state.selectedBlockId?.let(actions.onEditContent) }) }
            }
        }
        ShapeCategory.entries.forEach { category ->
            Text(category.label, style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SlideShapes.all.filter { it.category == category }.forEach { spec -> ShapeTile(spec, false) { state.addShape(spec.id) } }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("New slide", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SlideLayoutPreset.entries.forEach { preset -> KiteChip(preset.label, onClick = { state.addSlide(preset) }) }
        }
    }
}

@Composable
private fun ShapeTile(spec: SlideShapeSpec, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) SlidesOrange else MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.width(72.dp).padding(horizontal = 4.dp, vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            ShapeGlyph(spec.id, MaterialTheme.colorScheme.onSurface, Modifier.size(28.dp, 22.dp))
            Text(spec.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---- format ----------------------------------------------------------------------------------

@Composable
private fun Swatches(colors: List<Pair<String, Int?>>, selected: Int?, automatic: Color, onPick: (Int?) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        colors.forEach { (name, argb) -> PaletteSwatch(name, argb?.let { Color(it) } ?: automatic, selected == argb, argb == null) { onPick(argb) } }
    }
}

@Composable
private fun LabelledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, shown: String, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(52.dp))
        Slider(
            value.coerceIn(range.start, range.endInclusive), onChange, valueRange = range, modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(thumbColor = SlidesOrange, activeTrackColor = SlidesOrange, inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant),
        )
        Text(shown, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(38.dp))
    }
}

@Composable
internal fun ElementInspectorPanel(state: SlidesEditorState, actions: SlideInsertActions, modifier: Modifier = Modifier) {
    val block = state.selectedBlock
    if (block == null) {
        Column(modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Nothing selected", style = MaterialTheme.typography.titleMedium)
            Text("Tap something on the slide to change it.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val id = block.id
    val index = state.selectedBlockIndex
    val last = state.currentSlide.blocks.lastIndex
    val line = block.shapeType == "line"
    val writes = block.table == null && block.chart == null && !block.isPicture && block.unsupported == null && !line

    Column(modifier.verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                when { block.table != null -> "Table"; block.chart != null -> "Chart"; block.isPicture -> "Picture"; block.unsupported != null -> block.unsupported!!; block.fillArgb != null || line -> SlideShapes.labelFor(block.shapeType); else -> "Text" },
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
            )
            MiniSlideAction(Icons.Rounded.ContentCopy, "Duplicate") { state.duplicateBlock(id) }
            Spacer(Modifier.width(8.dp))
            MiniSlideAction(Icons.Rounded.DeleteOutline, "Delete", tint = MaterialTheme.colorScheme.error) { state.deleteBlock(id) }
        }
        if (block.unsupported != null && block.mediaPath == null) Text("Kite can move or resize this, and keeps it in the file, but can't draw or edit it.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (block.isPicture) {
            KiteButton("Replace picture", actions.onReplacePicture, icon = Icons.Rounded.Image, compact = true)
            Text("Crop", style = MaterialTheme.typography.titleSmall)
            val crop = block.crop ?: SlideCrop()
            fun shown(v: Float) = "${(v * 100).roundToInt()}%"
            LabelledSlider("Left", crop.left, 0f..(.9f - crop.right).coerceAtLeast(.01f), shown(crop.left)) { state.setCrop(id, crop.copy(left = it)) }
            LabelledSlider("Right", crop.right, 0f..(.9f - crop.left).coerceAtLeast(.01f), shown(crop.right)) { state.setCrop(id, crop.copy(right = it)) }
            LabelledSlider("Top", crop.top, 0f..(.9f - crop.bottom).coerceAtLeast(.01f), shown(crop.top)) { state.setCrop(id, crop.copy(top = it)) }
            LabelledSlider("Bottom", crop.bottom, 0f..(.9f - crop.top).coerceAtLeast(.01f), shown(crop.bottom)) { state.setCrop(id, crop.copy(bottom = it)) }
            Text("Frame", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("rect", "roundRect", "ellipse", "hexagon", "star5", "heart").forEach { ShapeTile(SlideShapes.specFor(it), block.shapeType == it) { state.setBlockShapeType(id, it) } }
            }
        }
        if (block.table != null || block.chart != null) KiteButton(if (block.table != null) "Edit cells" else "Edit data", { actions.onEditContent(id) }, icon = Icons.Rounded.Edit, compact = true)
        block.chart?.let { chart ->
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChartKind.entries.forEach { kind -> KiteChip(kind.label, chart.kind == kind, onClick = { state.updateChart(id, chart.copy(kind = kind)) }) }
            }
        }
        block.table?.let { table ->
            Text("Heading row", style = MaterialTheme.typography.titleSmall)
            Swatches(SlidesPalettes.shapeFills, table.rows.firstOrNull()?.firstOrNull()?.fillArgb, MaterialTheme.colorScheme.surface) { fill ->
                state.updateTable(id, table.copy(rows = table.rows.mapIndexed { r, row -> if (r == 0) row.map { it.copy(fillArgb = fill, colorArgb = contrastingTextArgb(fill ?: state.currentSlideBackgroundArgb)) } else row }))
            }
            val size = table.rows.firstOrNull()?.firstOrNull()?.fontSizeSp ?: 18f
            LabelledSlider("Text size", size, 8f..40f, "${size.roundToInt()}") { v -> state.change(id) { b -> b.copy(table = table.copy(rows = table.rows.map { r -> r.map { it.copy(fontSizeSp = v.roundToInt().toFloat()) } })) } }
        }
        if (writes) {
            KiteButton(if (block.text.isEmpty()) "Add text" else "Edit text", { actions.onEditContent(id) }, icon = Icons.Rounded.Edit, compact = true)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StylePill(Icons.Rounded.FormatBold, "Bold", block.bold) { state.toggleBlockBold(id) }
                StylePill(Icons.Rounded.FormatItalic, "Italic", block.italic) { state.toggleBlockItalic(id) }
                StylePill(Icons.Rounded.FormatUnderlined, "Underline", block.underline) { state.toggleBlockUnderline(id) }
                StylePill(Icons.AutoMirrored.Rounded.FormatListBulleted, "Bulleted list", SlidesEditorState.isList(block.text, false)) { state.toggleList(id, false) }
                StylePill(Icons.Rounded.FormatListNumbered, "Numbered list", SlidesEditorState.isList(block.text, true)) { state.toggleList(id, true) }
            }
            val centred = SlidePainter.centred(block)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                fun align(a: SlideAlign) = state.change(id) { it.copy(align = a) }
                StylePill(Icons.AutoMirrored.Rounded.FormatAlignLeft, "Align left", !centred && block.align in setOf(SlideAlign.LEFT, SlideAlign.AUTO)) { align(SlideAlign.LEFT) }
                StylePill(Icons.Rounded.FormatAlignCenter, "Centre", centred) { align(SlideAlign.CENTER) }
                StylePill(Icons.AutoMirrored.Rounded.FormatAlignRight, "Align right", block.align == SlideAlign.RIGHT) { align(SlideAlign.RIGHT) }
                StylePill(Icons.Rounded.FormatAlignJustify, "Justify", block.align == SlideAlign.JUSTIFY) { align(SlideAlign.JUSTIFY) }
                Spacer(Modifier.width(6.dp))
                fun anchor(a: SlideAnchor) = state.change(id) { it.copy(anchor = a) }
                StylePill(Icons.Rounded.VerticalAlignTop, "Top", block.anchor == SlideAnchor.TOP) { anchor(SlideAnchor.TOP) }
                StylePill(Icons.Rounded.VerticalAlignCenter, "Middle", block.anchor == SlideAnchor.MIDDLE) { anchor(SlideAnchor.MIDDLE) }
                StylePill(Icons.Rounded.VerticalAlignBottom, "Bottom", block.anchor == SlideAnchor.BOTTOM) { anchor(SlideAnchor.BOTTOM) }
            }
            LabelledSlider("Text size", block.fontSizeSp, 8f..120f, "${block.fontSizeSp.roundToInt()}") { state.updateBlockFontSize(id, it.roundToInt().toFloat()) }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SlidesPalettes.fontSizePresets.forEach { KiteChip("${it.toInt()}", block.fontSizeSp.roundToInt() == it.toInt(), onClick = { state.updateBlockFontSize(id, it) }) }
            }
            Text("Text colour", style = MaterialTheme.typography.titleSmall)
            Swatches(SlidesPalettes.textColors, block.colorArgb, resolveBlockTextColor(block.copy(colorArgb = null), state.currentSlideBackgroundArgb)) { state.setBlockTextColor(id, it) }
            Text("Fill", style = MaterialTheme.typography.titleSmall)
            Swatches(SlidesPalettes.shapeFills, block.fillArgb, MaterialTheme.colorScheme.surface) { state.setBlockFillColor(id, it) }
            Text("Shape", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SlideShapes.all.filter { it.id != "line" }.forEach { ShapeTile(it, block.shapeType == it.id) { state.setBlockShapeType(id, it.id) } }
            }
        }
        if (writes || block.isPicture || line) {
            Text(if (line) "Line" else "Outline", style = MaterialTheme.typography.titleSmall)
            Swatches(if (line) SlidesPalettes.strokeColors.drop(1) else SlidesPalettes.strokeColors, block.strokeArgb, MaterialTheme.colorScheme.surface) { state.setBlockStroke(id, it, block.strokeWidthPt.coerceAtLeast(1f)) }
            if (block.strokeArgb != null) LabelledSlider("Width", block.strokeWidthPt, .5f..16f, "${(block.strokeWidthPt * 2).roundToInt() / 2f} pt") { state.setBlockStroke(id, block.strokeArgb, (it * 2).roundToInt() / 2f) }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("Arrange", style = MaterialTheme.typography.titleSmall)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MiniLabeledChip("To back", Icons.Rounded.FlipToBack, index > 0) { state.sendToBack(id) }
            MiniLabeledChip("Back", Icons.Rounded.ArrowDownward, index > 0) { state.moveBlockZOrder(id, -1) }
            MiniLabeledChip("Forward", Icons.Rounded.ArrowUpward, index < last) { state.moveBlockZOrder(id, 1) }
            MiniLabeledChip("To front", Icons.Rounded.FlipToFront, index < last) { state.bringToFront(id) }
            if (block.table == null && block.chart == null) {
                MiniLabeledChip("Turn 90\u00B0", Icons.Rounded.RotateRight, true) { state.change(id) { it.copy(rotation = (it.rotation + 90) % 360) } }
                MiniLabeledChip("Flip", Icons.Rounded.Flip, true) { state.change(id) { it.copy(flipH = !it.flipH) } }
            }
        }
        if (block.table == null && block.chart == null) LabelledSlider("Angle", ((block.rotation + 540) % 360) - 180, -180f..180f, "${(((block.rotation + 540) % 360) - 180).roundToInt()}\u00B0") { v -> state.change(id) { it.copy(rotation = v.roundToInt().toFloat()) } }
    }
}

// ---- tables and chart data -------------------------------------------------------------------

/** A small grid of cells to type in, with room for one more row or column. */
@Composable
private fun GridEditor(title: String, cells: List<List<String>>, numbersFrom: Int?, minRows: Int, minColumns: Int, onChange: (List<List<String>>) -> Unit, onSave: () -> Unit, onDismiss: () -> Unit) {
    val columns = cells.maxOf { it.size }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.ime))) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    KiteIconButton(Icons.Rounded.Close, "Cancel", onDismiss)
                    Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(start = 4.dp))
                    KiteButton("Done", { onSave(); onDismiss() }, compact = true)
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KiteChip("Add row", onClick = if (cells.size < 40) ({ onChange(cells + listOf(List(columns) { "" })) }) else null)
                    KiteChip("Add column", onClick = if (columns < 12) ({ onChange(cells.map { it + "" }) }) else null)
                    KiteChip("Remove row", onClick = if (cells.size > minRows) ({ onChange(cells.dropLast(1)) }) else null)
                    KiteChip("Remove column", onClick = if (columns > minColumns) ({ onChange(cells.map { it.dropLast(1) }) }) else null)
                }
                Box(Modifier.weight(1f).verticalScroll(rememberScrollState()).horizontalScroll(rememberScrollState()).padding(14.dp)) {
                    Column {
                        cells.forEachIndexed { r, row ->
                            Row {
                                row.forEachIndexed { c, value ->
                                    BasicTextField(
                                        value = value,
                                        onValueChange = { v -> onChange(cells.mapIndexed { i, line -> if (i == r) line.mapIndexed { j, old -> if (j == c) v else old } else line }) },
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface, fontWeight = if (r == 0) FontWeight.SemiBold else FontWeight.Normal),
                                        cursorBrush = SolidColor(SlidesOrange),
                                        keyboardOptions = KeyboardOptions(keyboardType = if (numbersFrom != null && r >= 1 && c >= numbersFrom) KeyboardType.Decimal else KeyboardType.Text),
                                        modifier = Modifier.width(118.dp).heightIn(min = 46.dp).border(.5.dp, MaterialTheme.colorScheme.outline).padding(horizontal = 10.dp, vertical = 13.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TableEditor(table: SlideTable, onSave: (SlideTable) -> Unit, onDismiss: () -> Unit) {
    var cells by remember { mutableStateOf(table.rows.map { r -> r.map { it.text } }) }
    GridEditor("Table", cells, null, 1, 1, { cells = it }, {
        val columns = cells.maxOf { it.size }
        val resized = columns != table.rows.maxOf { it.size } || cells.size != table.rows.size
        val rows = cells.mapIndexed { r, row ->
            row.mapIndexed { c, text ->
                // New cells look like their neighbours.
                val model = table.rows.getOrNull(r)?.getOrNull(c) ?: table.rows.getOrNull(r)?.lastOrNull() ?: table.rows.last().let { it.getOrNull(c) ?: it.last() }
                (if (resized) SlideTableCell(fillArgb = model.fillArgb, colorArgb = model.colorArgb, bold = model.bold, fontSizeSp = model.fontSizeSp, align = model.align) else model).copy(text = text)
            }
        }
        onSave(if (resized) table.copy(rows = rows, columnShares = emptyList(), rowShares = emptyList()) else table.copy(rows = rows))
    }, onDismiss)
}

@Composable
internal fun ChartEditor(chart: SlideChart, onSave: (SlideChart) -> Unit, onDismiss: () -> Unit) {
    fun shown(v: Float?) = when { v == null -> ""; v == v.toLong().toFloat() -> "${v.toLong()}"; else -> "$v" }
    var cells by remember { mutableStateOf(listOf(listOf(chart.title) + chart.series.map { it.name }) + chart.categories.mapIndexed { i, c -> listOf(c) + chart.series.map { shown(it.values.getOrNull(i)) } }) }
    GridEditor("Chart data", cells, 1, 2, 2, { cells = it }, {
        onSave(
            chart.copy(
                title = cells[0][0].trim(),
                categories = cells.drop(1).map { it[0] },
                series = (1 until cells[0].size).map { c -> ChartSeries(cells[0][c].ifBlank { "Series $c" }, cells.drop(1).map { it[c].replace(",", "").trim().toFloatOrNull() }, chart.series.getOrNull(c - 1)?.colorArgb) },
            ),
        )
    }, onDismiss)
}
