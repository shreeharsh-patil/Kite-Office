package com.kiteoffice.feature.sheet

import com.kiteoffice.core.design.Links
import com.kiteoffice.core.design.LinkDialog
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.kiteoffice.core.design.ChartPainter
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.SheetGreen
import com.kiteoffice.engine.office.Cell
import com.kiteoffice.engine.office.CellKey
import com.kiteoffice.engine.office.CellRange
import com.kiteoffice.engine.office.ChartKind
import com.kiteoffice.engine.office.FormulaRefs

/** Cells copied inside Kite keep their formulas and formats; [text] tells whether the clipboard still holds them. */
internal class CopiedCells(val area: CellRange, val cells: Map<CellKey, Cell>, val text: String)

internal object SheetClipboard {
    var cells: CopiedCells? = null

    fun put(context: android.content.Context, copied: CopiedCells) {
        cells = copied
        (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.setPrimaryClip(ClipData.newPlainText("Cells", copied.text))
    }

    fun text(context: android.content.Context): String? = (context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? ClipboardManager)?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()

    /** What to put into each cell, counted from the target's corner. */
    fun paste(context: android.content.Context, target: CellRange): Map<CellKey, Cell>? {
        val text = text(context)?.trimEnd('\n', '\r') ?: return null
        val own = cells?.takeIf { it.text.trimEnd('\n') == text }
        val out = LinkedHashMap<CellKey, Cell>()
        if (own != null) {
            val rows = own.area.bottom - own.area.top + 1; val cols = own.area.right - own.area.left + 1
            // One copied cell fills the whole selection, as does a block that fits into it evenly.
            val down = ((target.bottom - target.top + 1) / rows).takeIf { (target.bottom - target.top + 1) % rows == 0 } ?: 1
            val across = ((target.right - target.left + 1) / cols).takeIf { (target.right - target.left + 1) % cols == 0 } ?: 1
            for (r in 0 until rows * down) for (c in 0 until cols * across) {
                val from = CellKey(own.area.top + r % rows, own.area.left + c % cols); val to = CellKey(target.top + r, target.left + c)
                val cell = own.cells[from] ?: Cell()
                out[to] = cell.copy(formula = cell.formula?.let { FormulaRefs.shift(it, to.row - from.row, to.col - from.col) })
            }
        } else text.split('\n').forEachIndexed { r, line -> line.trimEnd('\r').split('\t').forEachIndexed { c, v -> out[CellKey(target.top + r, target.left + c)] = if (v.startsWith("=") && v.length > 1) Cell(formula = v.drop(1)) else Cell(v) } }
        return out
    }
}

/** What can be done with the selected cells or object, and what the selected numbers add up to. */
@Composable
internal fun SheetSelectionBar(state: SheetEditorState, readOnly: Boolean, onReplacePicture: () -> Unit) {
    val picked = state.activeSheet.objects.firstOrNull { it.id == state.selectedObject }
    val summary = state.selectionSummary
    val cs = MaterialTheme.colorScheme
    val menu = !readOnly && (picked != null || state.rangeEndKey != null || state.showCellMenu)
    val choices = if (readOnly || picked != null || state.rangeEndKey != null) null else state.choices
    val selected = state.activeSheet.cells[state.selectedKey]
    val link = if (picked != null || selected == null) null else selected.link?.let(Links::address)
        ?: Links.find(selected.formula?.takeIf { it.startsWith("HYPERLINK", true) } ?: state.cellStates[state.selectedKey]?.display.orEmpty()).firstOrNull()?.second
    var asking by remember { mutableStateOf<String?>(null) }
    asking?.let { LinkDialog(it) { asking = null } }
    if (!menu && summary == null && choices == null && link == null) return
    Column(Modifier.fillMaxWidth().background(cs.surface)) {
        if (link != null) Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) { SheetGreenChip("Open link", onClick = { asking = link }) }
        if (choices != null) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            val now = state.cellStates[state.selectedKey]?.display
            choices.forEach { c -> SheetGreenChip(c, selected = c == now, onClick = { state.choose(c) }) }
        }
        if (menu) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (picked != null) {
                if (picked.image != null) SheetGreenChip("Replace", onClick = onReplacePicture)
                if (picked.image != null) SheetGreenChip("Turn 90°", onClick = state::turnObject)
                SheetGreenChip("Bigger", onClick = { state.scaleObject(1.2f) })
                SheetGreenChip("Smaller", onClick = { state.scaleObject(1 / 1.2f) })
                SheetGreenChip("Delete", onClick = state::deleteObject)
                SheetGreenChip("Done", onClick = { state.pickObject(null) })
            } else {
                SheetGreenChip("Copy", onClick = { state.copy(cut = false) })
                SheetGreenChip("Cut", onClick = { state.copy(cut = true) })
                SheetGreenChip("Paste", onClick = state::paste)
                if (state.rangeEndKey != null) {
                    SheetGreenChip("Fill down", onClick = { state.fill(down = true) })
                    SheetGreenChip("Fill right", onClick = { state.fill(down = false) })
                }
                if (state.rangeEndKey != null || state.selectionMerged) SheetGreenChip(if (state.selectionMerged) "Unmerge" else "Merge", onClick = state::toggleMerge)
                SheetGreenChip("Colour rule", onClick = { state.showColorRules = true })
                SheetGreenChip("Drop-down", onClick = { state.showListRule = true })
                SheetGreenChip("Clear", onClick = state::clearSelectedCells)
            }
        }
        if (summary != null) Text(summary, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp))
    }
}

internal val ChartKind.label get() = when (this) { ChartKind.COLUMN -> "Column"; ChartKind.BAR -> "Bar"; ChartKind.LINE -> "Line"; ChartKind.AREA -> "Area"; ChartKind.PIE -> "Pie"; ChartKind.DOUGHNUT -> "Doughnut" }

@Composable
private fun ChartMaker(state: SheetEditorState, tall: Boolean, onInserted: () -> Unit) {
    val suggested = remember(state.selectedKey, state.rangeEndKey) { state.suggestedChartRange() }
    var range by remember(suggested) { mutableStateOf(suggested) }
    var kind by remember { mutableStateOf(ChartKind.COLUMN) }
    val made = remember(range, kind, state.workbook) { state.previewChart(range, kind) }
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChartKind.entries.forEach { SheetGreenChip(it.label, selected = kind == it, onClick = { kind = it }) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(range, { range = it }, label = { Text("Cells") }, singleLine = true, modifier = Modifier.weight(1f))
            KiteButton("Insert", { state.insertChart(range, kind); onInserted() }, compact = true, enabled = made != null, container = SheetGreen, content = Color.White)
        }
        if (made == null) Text("There are no numbers in $range.", style = MaterialTheme.typography.bodySmall, color = cs.error)
        else {
            val ink = cs.onSurface.toArgb()
            Canvas(Modifier.fillMaxWidth().height(if (tall) 220.dp else 150.dp).clip(RoundedCornerShape(8.dp)).background(cs.surfaceVariant.copy(alpha = .4f))) {
                drawIntoCanvas { ChartPainter.draw(it.nativeCanvas, made.first, size.width, size.height, density, ink) }
            }
        }
    }
}

@Composable
internal fun SheetChartTabPanel(state: SheetEditorState, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 12.dp)) { ChartMaker(state, tall = false, onInserted = {}) }
}

@Composable
internal fun SheetChartDialog(state: SheetEditorState, onDismiss: () -> Unit) {
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Chart") }, text = { ChartMaker(state, tall = true, onInserted = onDismiss) }, confirmButton = { TextButton(onDismiss) { Text("Close") } })
}
