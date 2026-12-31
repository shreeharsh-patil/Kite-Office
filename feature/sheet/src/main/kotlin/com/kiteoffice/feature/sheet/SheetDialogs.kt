package com.kiteoffice.feature.sheet

import androidx.compose.material.icons.rounded.ArrowDropDownCircle
import androidx.compose.material.icons.rounded.FormatColorFill
import com.kiteoffice.core.design.onTone
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.FormatUnderlined
import androidx.compose.material.icons.rounded.Functions
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.design.EditorToolToggle
import com.kiteoffice.core.design.Ink
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.core.design.Newsreader
import com.kiteoffice.core.design.SheetGreen
import com.kiteoffice.core.design.SheetGreenSoft
import com.kiteoffice.engine.office.CellAlign
import com.kiteoffice.engine.office.CellVertical
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.FormatStrikethrough
import java.util.Locale

@Composable
internal fun isDarkSheetSurface(): Boolean = MaterialTheme.colorScheme.surface.luminance() < 0.5f

@Composable
internal fun sheetGreenSoftBg(): Color =
    if (isDarkSheetSurface()) SheetGreen.copy(alpha = 0.24f) else SheetGreenSoft

@Composable
internal fun sheetGreenAccentText(): Color =
    SheetGreen

internal val SheetFgPalette = listOf(
    "Auto" to null,
    "Ink" to 0xFF171A1F.toInt(),
    "Slate" to 0xFF475569.toInt(),
    "Green" to 0xFF1F7A4D.toInt(),
    "Red" to 0xFFC93434.toInt(),
    "Blue" to 0xFF2B6CB0.toInt(),
    "Orange" to 0xFFD95D2B.toInt(),
)

internal val SheetBgPalette = listOf(
    "None" to null,
    "Mint" to 0xFFDFF3E8.toInt(),
    "Butter" to 0xFFFFF3C4.toInt(),
    "Sky" to 0xFFD8EEF9.toInt(),
    "Rose" to 0xFFFCE4E4.toInt(),
    "Lavender" to 0xFFECE7FA.toInt(),
    "Slate" to 0xFFE9EDF2.toInt(),
)

private val NumberFormats = listOf(
    "General" to "General",
    "123" to "0",
    "123.00" to "0.00",
    "1,234" to "#,##0",
    "1,234.00" to "#,##0.00",
    "$1,234" to "$#,##0.00",
    "42%" to "0%",
    "42.5%" to "0.0%",
)

private val SheetExportFormats = listOf(
    Triple("xlsx", "Excel Workbook (.xlsx)", "Values, formulas, multi-sheet & styling"),
    Triple("ods", "OpenDocument (.ods)", "Open standard spreadsheet with formulas"),
    Triple("csv", "CSV (.csv)", "Active sheet values, comma-separated"),
    Triple("tsv", "TSV (.tsv)", "Active sheet values, tab-separated"),
)

internal data class FormulaTemplateItem(
    val name: String,
    val category: String,
    val syntax: String,
    val template: String,
    val description: String,
    val usesSelectionRange: Boolean = false,
)

private val FormulaCategories = listOf("All", "Stats", "Math", "Logic", "Text")

internal val FormulaCatalog: List<FormulaTemplateItem> = listOf(
    FormulaTemplateItem("SUM", "Stats", "SUM(range)", "SUM(A1:A10)", "Add all numeric values in a range", true),
    FormulaTemplateItem("AVERAGE", "Stats", "AVERAGE(range)", "AVERAGE(A1:A10)", "Mean of numeric values", true),
    FormulaTemplateItem("COUNT", "Stats", "COUNT(range)", "COUNT(A1:A10)", "Count numeric cells", true),
    FormulaTemplateItem("COUNTA", "Stats", "COUNTA(range)", "COUNTA(A1:A10)", "Count non-empty cells", true),
    FormulaTemplateItem("MIN", "Stats", "MIN(range)", "MIN(A1:A10)", "Smallest number in range", true),
    FormulaTemplateItem("MAX", "Stats", "MAX(range)", "MAX(A1:A10)", "Largest number in range", true),
    FormulaTemplateItem("SUMIF", "Stats", "SUMIF(range, crit, sum_range)", "SUMIF(A1:A10,\">0\",B1:B10)", "Sum cells matching condition", true),
    FormulaTemplateItem("COUNTIF", "Stats", "COUNTIF(range, crit)", "COUNTIF(A1:A10,\">0\")", "Count cells matching condition", true),
    FormulaTemplateItem("ROUND", "Math", "ROUND(num, digits)", "ROUND(A1,2)", "Round to decimal places"),
    FormulaTemplateItem("ABS", "Math", "ABS(num)", "ABS(A1)", "Absolute positive value"),
    FormulaTemplateItem("SQRT", "Math", "SQRT(num)", "SQRT(A1)", "Square root of a number"),
    FormulaTemplateItem("INT", "Math", "INT(num)", "INT(A1)", "Round down to nearest integer"),
    FormulaTemplateItem("MOD", "Math", "MOD(num, div)", "MOD(A1,2)", "Remainder after division"),
    FormulaTemplateItem("POWER", "Math", "POWER(base, exp)", "POWER(A1,2)", "Raise number to a power"),
    FormulaTemplateItem("IF", "Logic", "IF(cond, true, false)", "IF(A1>10,\"High\",\"Low\")", "Choose value based on condition"),
    FormulaTemplateItem("IFERROR", "Logic", "IFERROR(expr, fallback)", "IFERROR(A1/B1,0)", "Return fallback if formula errors"),
    FormulaTemplateItem("AND", "Logic", "AND(cond1, cond2)", "AND(A1>0,B1>0)", "True if all conditions hold"),
    FormulaTemplateItem("OR", "Logic", "OR(cond1, cond2)", "OR(A1>0,B1>0)", "True if any condition holds"),
    FormulaTemplateItem("NOT", "Logic", "NOT(cond)", "NOT(A1=0)", "Invert a boolean result"),
    FormulaTemplateItem("CONCAT", "Text", "CONCAT(a, b, ...)", "CONCAT(A1,\" \",B1)", "Join text values together"),
    FormulaTemplateItem("LEN", "Text", "LEN(text)", "LEN(A1)", "Count characters in text"),
    FormulaTemplateItem("UPPER", "Text", "UPPER(text)", "UPPER(A1)", "Convert text to uppercase"),
    FormulaTemplateItem("LOWER", "Text", "LOWER(text)", "LOWER(A1)", "Convert text to lowercase"),
    FormulaTemplateItem("TRIM", "Text", "TRIM(text)", "TRIM(A1)", "Remove extra spaces"),
)

internal fun FormulaTemplateItem.resolveTemplate(hasSelection: Boolean, selectionRange: String): String =
    if (hasSelection && usesSelectionRange) template.replace("A1:A10", selectionRange) else template

@Composable
internal fun SheetGreenChip(
    text: String,
    selected: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val softBg = sheetGreenSoftBg()
    val accentText = sheetGreenAccentText()
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) softBg else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) accentText else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, if (selected) SheetGreen else MaterialTheme.colorScheme.outlineVariant),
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
internal fun SheetQuickColorMenu(
    expanded: Boolean,
    title: String,
    palette: List<Pair<String, Int?>>,
    selectedArgb: Int?,
    isNoneDefault: Boolean,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                palette.forEach { (name, argb) ->
                    val swatchColor = argb?.let { Color(it) }
                        ?: if (isNoneDefault) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
                    val isSelected = selectedArgb == argb
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                if (isSelected) 2.5.dp else 1.dp,
                                if (isSelected) SheetGreen else MaterialTheme.colorScheme.outlineVariant,
                                CircleShape,
                            )
                            .clickable {
                                onSelect(argb)
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (argb == null) {
                            Icon(Icons.Rounded.Close, name, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SheetFormatPanel(
    state: SheetEditorState,
    modifier: Modifier = Modifier,
    includeStructure: Boolean = false,
) {
    val style = state.selectedCell.style
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("Format · ${state.selectionRangeText}", style = MaterialTheme.typography.titleSmall)
            Surface(shape = RoundedCornerShape(8.dp), color = sheetGreenSoftBg()) {
                Text(
                    style.numberFormat ?: "General",
                    style = MaterialTheme.typography.labelSmall,
                    color = sheetGreenAccentText(),
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            EditorToolToggle(Icons.Rounded.FormatBold, "Bold", style.bold, { state.applyStyle { it.copy(bold = !style.bold) } }, accentColor = SheetGreen)
            EditorToolToggle(Icons.Rounded.FormatItalic, "Italic", style.italic, { state.applyStyle { it.copy(italic = !style.italic) } }, accentColor = SheetGreen)
            EditorToolToggle(Icons.Rounded.FormatUnderlined, "Underline", style.underline, { state.applyStyle { it.copy(underline = !style.underline) } }, accentColor = SheetGreen)
            EditorToolToggle(Icons.Rounded.FormatStrikethrough, "Strike", style.strike, { state.applyStyle { it.copy(strike = !style.strike) } }, accentColor = SheetGreen)
            EditorToolToggle(Icons.AutoMirrored.Rounded.WrapText, "Wrap", style.wrap, { state.applyStyle { it.copy(wrap = !style.wrap) } }, accentColor = SheetGreen)
        }

        Text("Text size", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(8f, 9f, 10f, null, 12f, 14f, 16f, 18f, 24f, 36f).forEach { size -> SheetGreenChip(size?.toInt()?.toString() ?: "11", selected = style.fontSize == size, onClick = { state.applyStyle { it.copy(fontSize = size) } }) }
        }

        Text("Borders and merging", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SheetGreenChip("All borders", onClick = { state.setBorders(true) })
            SheetGreenChip("Outline", onClick = { state.setBorders(false) })
            SheetGreenChip("No borders", onClick = { state.setBorders(null) })
            SheetGreenChip(if (state.selectionMerged) "Unmerge" else "Merge", onClick = state::toggleMerge)
        }

        Text("Alignment", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SheetGreenChip("Auto", selected = style.align == CellAlign.AUTO, onClick = { state.applyStyle { it.copy(align = CellAlign.AUTO) } })
            EditorToolToggle(Icons.AutoMirrored.Rounded.FormatAlignLeft, "Left", style.align == CellAlign.LEFT, { state.applyStyle { it.copy(align = CellAlign.LEFT) } }, accentColor = SheetGreen)
            EditorToolToggle(Icons.Rounded.FormatAlignCenter, "Center", style.align == CellAlign.CENTER, { state.applyStyle { it.copy(align = CellAlign.CENTER) } }, accentColor = SheetGreen)
            EditorToolToggle(Icons.AutoMirrored.Rounded.FormatAlignRight, "Right", style.align == CellAlign.RIGHT, { state.applyStyle { it.copy(align = CellAlign.RIGHT) } }, accentColor = SheetGreen)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Top" to CellVertical.TOP, "Middle" to CellVertical.MIDDLE, "Bottom" to CellVertical.BOTTOM).forEach { (label, v) -> SheetGreenChip(label, selected = style.vertical == v, onClick = { state.applyStyle { it.copy(vertical = v) } }) }
        }

        Text("Text color", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetFgPalette.forEach { (name, argb) ->
                SheetColorDot(name, argb?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface, style.foregroundArgb == argb, argb == null) {
                    state.applyStyle { it.copy(foregroundArgb = argb) }
                }
            }
        }

        Text("Cell fill", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SheetBgPalette.forEach { (name, argb) ->
                SheetColorDot(name, argb?.let { Color(it) } ?: MaterialTheme.colorScheme.surface, style.backgroundArgb == argb, argb == null) {
                    state.applyStyle { it.copy(backgroundArgb = argb) }
                }
            }
        }

        Text("Number format", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NumberFormats.forEach { (label, fmt) ->
                val active = (style.numberFormat ?: "General") == fmt
                SheetGreenChip(label, selected = active, onClick = { state.applyStyle { it.copy(numberFormat = if (fmt == "General") null else fmt) } })
            }
        }

        if (includeStructure) {
            HorizontalDivider()
            SheetRowsColsContent(state)
        }
    }
}

@Composable
internal fun SheetFormulaTabPanel(
    state: SheetEditorState,
    onOpenFormulaPicker: () -> Unit,
    onCommit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hasSelection = state.rangeEndKey != null
    val quickItems = remember {
        FormulaCatalog.filter { it.name in setOf("SUM", "AVERAGE", "COUNT", "MIN", "MAX", "IF", "ROUND", "ABS", "CONCAT", "LEN") }
    }
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = { state.insertFormulaTemplate(state.suggestedAutoSumFormula()) },
                shape = RoundedCornerShape(10.dp),
                color = sheetGreenSoftBg(),
                border = BorderStroke(1.dp, SheetGreen.copy(alpha = 0.55f)),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Σ", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = sheetGreenAccentText())
                    Text("AutoSum", style = MaterialTheme.typography.labelMedium, color = sheetGreenAccentText())
                }
            }
            Surface(
                onClick = onOpenFormulaPicker,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("fx", fontFamily = Newsreader, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = sheetGreenAccentText())
                    Text("All functions", style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.weight(1f))
            KiteIconButton(Icons.Rounded.Close, "Revert", state::cancelFormulaBar, enabled = state.hasPendingFormulaEdit)
            KiteIconButton(Icons.Rounded.Check, "Apply", onCommit, tint = SheetGreen, enabled = state.hasPendingFormulaEdit)
        }

        if (state.formulaText.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        state.formulaText,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.formulaPreview.isNotEmpty() && state.formulaText.trimStart().startsWith("=")) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "= ${state.formulaPreview}",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (state.formulaPreview.startsWith("#")) MaterialTheme.colorScheme.error else sheetGreenAccentText(),
                        )
                    }
                }
            }
        }

        Text("Quick formulas", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            quickItems.forEach { item ->
                Surface(
                    onClick = { state.insertFormulaTemplate(item.resolveTemplate(hasSelection, state.selectionRangeText)) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(item.name, style = MaterialTheme.typography.labelLarge, color = sheetGreenAccentText())
                        Text(item.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetGreenChip("Clear cell", onClick = state::clearSelectedCells)
            SheetGreenChip("IFERROR", onClick = { state.insertFormulaTemplate("IFERROR(${state.selectionRangeText},0)") })
            SheetGreenChip("SUMIF", onClick = { state.insertFormulaTemplate("SUMIF(A1:A10,\">0\",B1:B10)") })
            SheetGreenChip("COUNTIF", onClick = { state.insertFormulaTemplate("COUNTIF(${state.selectionRangeText},\">0\")") })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SheetRowsColsPanel(
    state: SheetEditorState,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SheetRowsColsContent(state)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetRowsColsContent(state: SheetEditorState) {
    Text("Row & Column · ${state.selectionRangeText}", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SheetGreenChip("+ Row above", onClick = { state.insertRow(state.selectedKey.row) })
        SheetGreenChip("+ Row below", onClick = { state.insertRow(state.selectedKey.row + 1) })
        SheetGreenChip("Delete row", onClick = { state.deleteRow(state.selectedKey.row) })
        SheetGreenChip("+ Col left", onClick = { state.insertColumn(state.selectedKey.col) })
        SheetGreenChip("+ Col right", onClick = { state.insertColumn(state.selectedKey.col + 1) })
        SheetGreenChip("Delete col", onClick = { state.deleteColumn(state.selectedKey.col) })
        SheetGreenChip("Hide rows", onClick = { state.hideSelected(rows = true) })
        SheetGreenChip("Hide columns", onClick = { state.hideSelected(rows = false) })
        if (state.activeSheet.hiddenRows.isNotEmpty() || state.activeSheet.hiddenCols.isNotEmpty()) SheetGreenChip("Show hidden", onClick = { state.showHidden() })
    }

    var colW by remember(state.selectedKey.col, state.columnWidths[state.selectedKey.col]) {
        mutableFloatStateOf(state.columnWidths[state.selectedKey.col] ?: SheetEditorState.DEFAULT_COL_WIDTH_DP)
    }
    Text("Column ${TextFormats.columnName(state.selectedKey.col)} width · ${colW.toInt()} dp", style = MaterialTheme.typography.labelMedium)
    Slider(
        value = colW,
        onValueChange = { colW = it },
        onValueChangeFinished = { state.setColumnWidth(state.selectedKey.col, colW) },
        valueRange = 56f..280f,
        colors = SliderDefaults.colors(thumbColor = SheetGreen, activeTrackColor = SheetGreen),
    )

    var rowH by remember(state.selectedKey.row, state.rowHeights[state.selectedKey.row]) {
        mutableFloatStateOf(state.rowHeights[state.selectedKey.row] ?: SheetEditorState.DEFAULT_ROW_HEIGHT_DP)
    }
    Text("Row ${state.selectedKey.row + 1} height · ${rowH.toInt()} dp", style = MaterialTheme.typography.labelMedium)
    Slider(
        value = rowH,
        onValueChange = { rowH = it },
        onValueChangeFinished = { state.setRowHeight(state.selectedKey.row, rowH) },
        valueRange = 28f..120f,
        colors = SliderDefaults.colors(thumbColor = SheetGreen, activeTrackColor = SheetGreen),
    )

    HorizontalDivider()
    Text("Freeze panes", style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SheetGreenChip("None", selected = state.frozenRows == 0 && state.frozenCols == 0, onClick = { state.setFrozenPanes(0, 0) })
        SheetGreenChip("Row 1", selected = state.frozenRows == 1 && state.frozenCols == 0, onClick = { state.setFrozenPanes(1, 0) })
        SheetGreenChip("Col A", selected = state.frozenRows == 0 && state.frozenCols == 1, onClick = { state.setFrozenPanes(0, 1) })
        SheetGreenChip(
            "To ${TextFormats.columnName(state.selectedKey.col)}${state.selectedKey.row + 1}",
            selected = state.frozenRows == state.selectedKey.row && state.frozenCols == state.selectedKey.col && (state.frozenRows > 0 || state.frozenCols > 0),
            onClick = { state.setFrozenPanes(state.selectedKey.row, state.selectedKey.col) },
        )
    }

    HorizontalDivider()
    Text("Sheet capacity", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        SheetGreenChip("+50 rows", onClick = { state.addMoreRows(50) })
        SheetGreenChip("+10 columns", onClick = { state.addMoreColumns(10) })
        SheetGreenChip("Clear selection", onClick = state::clearSelectedCells)
    }
}

@Composable
internal fun SheetDataTabPanel(
    state: SheetEditorState,
    onOpenFind: () -> Unit,
    onOpenNamedRanges: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = onOpenFind,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f),
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.FindReplace, null, Modifier.size(16.dp), tint = sheetGreenAccentText())
                    Text("Find and replace", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
            Surface(
                onClick = onOpenNamedRanges,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f),
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.Label, null, Modifier.size(16.dp), tint = sheetGreenAccentText())
                    Text("Named ranges (${state.workbook.namedRanges.count { !it.internal }})", style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, icon, open) in listOf(Triple("Colour rules", Icons.Rounded.FormatColorFill, { state.showColorRules = true }), Triple("Drop-down list", Icons.Rounded.ArrowDropDownCircle, { state.showListRule = true }))) Surface(
                onClick = open,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.weight(1f),
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(icon, null, Modifier.size(16.dp), tint = sheetGreenAccentText())
                    Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
        }
        HorizontalDivider()
        SheetSortFilterContent(state = state, onDismiss = null)
    }
}

@Composable
internal fun SheetFileTabPanel(
    state: SheetEditorState,
    onSaveNow: () -> Unit,
    onOpenFreeze: () -> Unit,
    onExportShare: (String) -> Unit,
    onExportSaf: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KiteButton(
                text = "Save now",
                icon = Icons.Rounded.Save,
                onClick = onSaveNow,
                container = SheetGreen,
                content = Color.White,
                compact = true,
            )
            SheetGreenChip(
                text = if (state.frozenRows > 0 || state.frozenCols > 0) "Frozen (${state.frozenRows}r, ${state.frozenCols}c)" else "Freeze panes",
                selected = state.frozenRows > 0 || state.frozenCols > 0,
                onClick = onOpenFreeze,
            )
        }
        Text("Export and share", style = MaterialTheme.typography.labelLarge)
        SheetExportFormats.forEach { (ext, title, detail) ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    KiteIconButton(Icons.Rounded.SaveAlt, "Save $ext", { onExportSaf(ext) })
                    KiteIconButton(Icons.Rounded.Share, "Share $ext", { onExportShare(ext) })
                }
            }
        }
    }
}

@Composable
internal fun SheetFormulaPickerSheet(
    state: SheetEditorState,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    val hasSelection = state.rangeEndKey != null
    val filtered = remember(query, category) {
        val q = query.trim().uppercase(Locale.ROOT)
        FormulaCatalog.filter { item ->
            (category == "All" || item.category == category) &&
                (q.isEmpty() || item.name.contains(q) || item.description.uppercase(Locale.ROOT).contains(q))
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("fx", fontFamily = Newsreader, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = sheetGreenAccentText())
            Spacer(Modifier.width(8.dp))
            Text("Insert function", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            KiteIconButton(Icons.Rounded.Close, "Close", onDismiss)
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search SUM, AVERAGE, IF, ROUND…") },
            leadingIcon = { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FormulaCategories.forEach { cat ->
                SheetGreenChip(cat, selected = category == cat, onClick = { category = cat })
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(filtered, key = { it.name }) { item ->
                Surface(
                    onClick = {
                        onSelect(item.resolveTemplate(hasSelection, state.selectionRangeText))
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(shape = RoundedCornerShape(8.dp), color = sheetGreenSoftBg()) {
                            Icon(Icons.Rounded.Functions, null, Modifier.padding(6.dp).size(16.dp), tint = sheetGreenAccentText())
                        }
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(item.name, style = MaterialTheme.typography.labelLarge, color = sheetGreenAccentText())
                                Text(item.syntax, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text(item.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SheetFreezePanesDialog(
    state: SheetEditorState,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.PushPin, null, tint = sheetGreenAccentText()) },
        title = { Text("Freeze panes") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Keep header rows or key columns visible while scrolling.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SheetGreenChip("None (unfreeze all)", selected = state.frozenRows == 0 && state.frozenCols == 0, onClick = { state.setFrozenPanes(0, 0); onDismiss() }, modifier = Modifier.fillMaxWidth())
                SheetGreenChip("Freeze top row (Row 1)", selected = state.frozenRows == 1 && state.frozenCols == 0, onClick = { state.setFrozenPanes(1, 0); onDismiss() }, modifier = Modifier.fillMaxWidth())
                SheetGreenChip("Freeze first column (Col A)", selected = state.frozenRows == 0 && state.frozenCols == 1, onClick = { state.setFrozenPanes(0, 1); onDismiss() }, modifier = Modifier.fillMaxWidth())
                SheetGreenChip("Freeze Row 1 & Col A", selected = state.frozenRows == 1 && state.frozenCols == 1, onClick = { state.setFrozenPanes(1, 1); onDismiss() }, modifier = Modifier.fillMaxWidth())
                SheetGreenChip(
                    "Freeze up to ${TextFormats.columnName(state.selectedKey.col)}${state.selectedKey.row + 1}",
                    selected = state.frozenRows == state.selectedKey.row && state.frozenCols == state.selectedKey.col && (state.frozenRows > 0 || state.frozenCols > 0),
                    onClick = { state.setFrozenPanes(state.selectedKey.row, state.selectedKey.col); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
internal fun SheetGoToCellDialog(
    currentRef: String,
    onJump: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf(currentRef.substringBefore(":")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Go to cell") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text("Cell reference (e.g. B12)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                onJump(input)
                onDismiss()
            }) { Text("Go") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SheetColorDot(name: String, color: Color, selected: Boolean, isNone: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(color).border(
                if (selected) 2.5.dp else 1.dp,
                if (selected) SheetGreen else MaterialTheme.colorScheme.outlineVariant,
                CircleShape,
            ),
            contentAlignment = Alignment.Center,
        ) {
            if (isNone) Icon(Icons.Rounded.Close, name, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(name, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun SheetSortFilterPanel(state: SheetEditorState, onDismiss: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SheetSortFilterContent(state = state, onDismiss = onDismiss)
    }
}

@Composable
private fun SheetSortFilterContent(state: SheetEditorState, onDismiss: (() -> Unit)?) {
    val col = state.selectedKey.col
    var hasHeader by remember { mutableStateOf(state.activeFilter?.hasHeader ?: true) }
    var filterQuery by remember(state.activeFilter) { mutableStateOf(state.activeFilter?.query.orEmpty()) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Sort & Filter · Column ${TextFormats.columnName(col)}", style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text("First row is header", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = hasHeader,
                onCheckedChange = { hasHeader = it },
                colors = SwitchDefaults.colors(checkedThumbColor = onTone(SheetGreen), checkedTrackColor = SheetGreen),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KiteButton(
                "Sort A → Z",
                onClick = {
                    state.sortByColumn(col, ascending = true, hasHeader = hasHeader)
                    onDismiss?.invoke()
                },
                container = SheetGreen,
                content = Color.White,
                compact = true,
            )
            KiteButton(
                "Sort Z → A",
                onClick = {
                    state.sortByColumn(col, ascending = false, hasHeader = hasHeader)
                    onDismiss?.invoke()
                },
                container = MaterialTheme.colorScheme.surfaceVariant,
                content = MaterialTheme.colorScheme.onSurface,
                compact = true,
            )
        }
        HorizontalDivider()
        OutlinedTextField(
            value = filterQuery,
            onValueChange = { filterQuery = it },
            label = { Text("Filter rows containing…") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            KiteButton(
                "Apply filter",
                onClick = {
                    state.applyFilter(if (filterQuery.isBlank()) null else SheetFilter(col, filterQuery, hasHeader))
                    onDismiss?.invoke()
                },
                container = SheetGreen,
                content = Color.White,
                compact = true,
            )
            if (state.activeFilter != null) {
                KiteButton(
                    "Clear filter",
                    onClick = {
                        state.applyFilter(null)
                        onDismiss?.invoke()
                    },
                    container = MaterialTheme.colorScheme.errorContainer,
                    content = MaterialTheme.colorScheme.onErrorContainer,
                    compact = true,
                )
            }
        }
    }
}

@Composable
internal fun SheetNamedRangesPanel(state: SheetEditorState) {
    var name by remember { mutableStateOf("") }
    var ref by remember(state.selectionRangeText) { mutableStateOf(state.selectionRangeText) }
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Named ranges", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name (e.g. SalesQ1)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = ref, onValueChange = { ref = it }, label = { Text("Reference (e.g. A1:B10)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        KiteButton(
            "Save range",
            icon = Icons.Rounded.Add,
            enabled = name.isNotBlank() && ref.isNotBlank(),
            container = SheetGreen,
            content = Color.White,
            onClick = {
                state.addOrUpdateNamedRange(name, ref)
                name = ""
            },
            compact = true,
        )
        HorizontalDivider()
        if (state.workbook.namedRanges.all { it.internal }) {
            Text("No named ranges yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            state.workbook.namedRanges.filterNot { it.internal }.forEach { nr ->
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(nr.name, style = MaterialTheme.typography.labelLarge)
                            Text(nr.reference, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        KiteIconButton(Icons.Rounded.DeleteOutline, "Delete ${nr.name}", { state.deleteNamedRange(nr.name) }, tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SheetFindReplaceSheet(
    state: SheetEditorState,
    onJump: (SheetFindHit) -> Unit,
    onDismiss: () -> Unit,
) {
    val hits = state.findHits
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Find and replace", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            KiteIconButton(Icons.Rounded.Close, "Close", onDismiss)
        }
        OutlinedTextField(value = state.findQuery, onValueChange = { state.findQuery = it; state.activeFindIndex = 0 }, label = { Text("Find") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = state.replaceQuery, onValueChange = { state.replaceQuery = it }, label = { Text("Replace with") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = state.findScopeAll,
                    onCheckedChange = { state.findScopeAll = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = onTone(SheetGreen), checkedTrackColor = SheetGreen),
                )
                Spacer(Modifier.width(8.dp))
                Text("All sheets", style = MaterialTheme.typography.bodySmall)
            }
            Text("${if (hits.isEmpty()) 0 else (state.activeFindIndex % hits.size) + 1} / ${hits.size}", style = MaterialTheme.typography.labelMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            KiteIconButton(Icons.Rounded.KeyboardArrowUp, "Previous", enabled = hits.isNotEmpty(), onClick = {
                val idx = if (state.activeFindIndex <= 0) hits.lastIndex else state.activeFindIndex - 1
                state.activeFindIndex = idx
                onJump(hits[idx])
            })
            KiteIconButton(Icons.Rounded.KeyboardArrowDown, "Next", enabled = hits.isNotEmpty(), onClick = {
                val idx = (state.activeFindIndex + 1) % hits.size
                state.activeFindIndex = idx
                onJump(hits[idx])
            })
            Spacer(Modifier.weight(1f))
            KiteButton("Replace", enabled = hits.isNotEmpty(), onClick = state::replaceCurrentHit, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurface, compact = true)
            KiteButton("All", enabled = hits.isNotEmpty(), onClick = state::replaceAllHits, container = SheetGreen, content = Color.White, compact = true)
        }
    }
}

@Composable
internal fun SheetExportSheet(
    onExportShare: (String) -> Unit,
    onExportSaf: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Export spreadsheet", style = MaterialTheme.typography.titleLarge)
        SheetExportFormats.forEach { (ext, title, detail) ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            ) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleSmall)
                        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    KiteIconButton(Icons.Rounded.SaveAlt, "Save $ext", { onDismiss(); onExportSaf(ext) })
                    KiteIconButton(Icons.Rounded.Share, "Share $ext", { onDismiss(); onExportShare(ext) })
                }
            }
        }
    }
}

@Composable
internal fun SheetSwitcherDialog(
    state: SheetEditorState,
    onDismiss: () -> Unit,
) {
    val accentText = sheetGreenAccentText()
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.GridOn, null, tint = accentText) },
        title = { Text("Sheets (${state.workbook.sheets.size})") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.workbook.sheets.forEachIndexed { index, sheet ->
                    val active = index == state.activeSheetIndex
                    Surface(
                        onClick = {
                            state.switchSheet(index)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) sheetGreenSoftBg() else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, if (active) SheetGreen else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    sheet.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (active) accentText else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    "${sheet.nonEmptyCount} filled cells · ${sheet.usedRows} rows",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (active) {
                                Icon(Icons.Rounded.Check, "Active sheet", Modifier.size(18.dp), tint = accentText)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
internal fun SheetFileInfoDialog(
    displayName: String,
    extension: String,
    file: java.io.File,
    state: SheetEditorState,
    onDismiss: () -> Unit,
) {
    val extLabel = extension.ifBlank { TextFormats.extension(file.name) }.ifBlank { "xlsx" }.uppercase(Locale.ROOT)
    val totalCells = state.workbook.sheets.sumOf { it.nonEmptyCount }
    val sizeText = if (file.isFile) TextFormats.bytes(file.length()) else "Not saved yet"
    val modifiedText = if (file.isFile && file.lastModified() > 0L) TextFormats.relativeTime(file.lastModified()) else "—"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("File info") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SheetInfoRow("Name", displayName)
                SheetInfoRow("Format", extLabel)
                SheetInfoRow("Sheets", "${state.workbook.sheets.size}")
                SheetInfoRow("Non-empty cells", "$totalCells")
                SheetInfoRow("Named ranges", "${state.workbook.namedRanges.count { !it.internal }}")
                SheetInfoRow("Size", sizeText)
                SheetInfoRow("Modified", modifiedText)
                SheetInfoRow("Storage", "On this phone")
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun SheetInfoRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
