package com.kiteoffice.feature.sheet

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.core.design.SheetGreen
import com.kiteoffice.engine.office.ColorRule
import com.kiteoffice.engine.office.RuleLook
import com.kiteoffice.engine.office.ScaleStop

private enum class RuleKind(val label: String, val fields: Int = 0) {
    MORE("More than", 1), LESS("Less than", 1), BETWEEN("Between", 2), EQUAL("Equal to", 1), CONTAINS("Contains text", 1),
    REPEATS("Repeats"), HIGHEST("Highest", 1), LOWEST("Lowest", 1), ABOVE("Above average"), BELOW("Below average"), SCALE("Colour scale"), BARS("Data bars"),
}

private val RuleLooks = listOf(
    "Red" to RuleLook(0xFFF7CFC7.toInt(), 0xFF8C2413.toInt()), "Amber" to RuleLook(0xFFFBE6B4.toInt(), 0xFF7A5200.toInt()),
    "Green" to RuleLook(0xFFCFE8D8.toInt(), 0xFF1D5B3F.toInt()), "Grey" to RuleLook(0xFFDEDDD6.toInt(), 0xFF3A3932.toInt()),
    "Bold red text" to RuleLook(text = 0xFFB3341B.toInt(), bold = true),
)

/** A typed value the way a formula writes it: numbers and formulas as they are, words in quotes. */
private fun operand(text: String): String = text.trim().let { t ->
    if (t.startsWith("=")) t.drop(1) else if (t.replace(",", "").toDoubleOrNull() != null) t.replace(",", "") else "\"${t.replace("\"", "\"\"")}\""
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ColorRulesSheet(state: SheetEditorState, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var kind by remember { mutableStateOf(RuleKind.MORE) }
    var a by remember { mutableStateOf("") }
    var b by remember { mutableStateOf("") }
    var look by remember { mutableIntStateOf(0) }
    val area = remember { state.ruleArea() }
    val count = a.trim().toIntOrNull()
    val ready = when (kind) { RuleKind.HIGHEST, RuleKind.LOWEST -> count != null && count > 0; RuleKind.BETWEEN -> a.isNotBlank() && b.isNotBlank(); else -> kind.fields == 0 || a.isNotBlank() }

    fun rule(): ColorRule {
        val at = listOf(area); val with = RuleLooks[look].second
        fun compared(operator: String, vararg v: String) = ColorRule(at, "cellIs", operator, v.map(::operand), with)
        return when (kind) {
            RuleKind.MORE -> compared("greaterThan", a); RuleKind.LESS -> compared("lessThan", a); RuleKind.EQUAL -> compared("equal", a); RuleKind.BETWEEN -> compared("between", a, b)
            RuleKind.CONTAINS -> a.trim().let { t -> ColorRule(at, "containsText", "containsText", listOf("NOT(ISERROR(SEARCH(\"${t.replace("\"", "\"\"")}\",${area.text.substringBefore(':')})))"), with, text = t) }
            RuleKind.REPEATS -> ColorRule(at, "duplicateValues", look = with)
            RuleKind.HIGHEST, RuleKind.LOWEST -> ColorRule(at, "top10", look = with, rank = count ?: 10, bottom = kind == RuleKind.LOWEST)
            RuleKind.ABOVE, RuleKind.BELOW -> ColorRule(at, "aboveAverage", look = with, above = kind == RuleKind.ABOVE)
            RuleKind.SCALE -> ColorRule(at, "colorScale", stops = listOf(ScaleStop("min", color = 0xFFF2A593.toInt()), ScaleStop("percentile", "50", 0xFFFBE6B4.toInt()), ScaleStop("max", color = 0xFF8FCBA8.toInt())))
            RuleKind.BARS -> ColorRule(at, "dataBar", look = RuleLook(barColor = 0xFF8FCBA8.toInt()), stops = listOf(ScaleStop("min"), ScaleStop("max")))
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = cs.surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).imePadding().navigationBarsPadding().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Text("Colour cells by value", style = MaterialTheme.typography.titleLarge, color = cs.onSurface)
                Text("For ${area.text}", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RuleKind.entries.forEach { k -> SheetGreenChip(k.label, selected = k == kind, onClick = { if ((k in setOf(RuleKind.HIGHEST, RuleKind.LOWEST)) != (kind in setOf(RuleKind.HIGHEST, RuleKind.LOWEST))) a = if (k.name in setOf("HIGHEST", "LOWEST")) "3" else ""; kind = k }) }
            }
            if (kind.fields > 0) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val counts = kind == RuleKind.HIGHEST || kind == RuleKind.LOWEST
                OutlinedTextField(a, { a = it }, label = { Text(when { counts -> "How many"; kind == RuleKind.BETWEEN -> "From"; kind == RuleKind.CONTAINS -> "Text"; else -> "Value" }) }, singleLine = true, keyboardOptions = if (counts) KeyboardOptions(keyboardType = KeyboardType.Number) else KeyboardOptions.Default, modifier = Modifier.weight(1f))
                if (kind.fields > 1) OutlinedTextField(b, { b = it }, label = { Text("To") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            if (kind != RuleKind.SCALE && kind != RuleKind.BARS) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RuleLooks.forEachIndexed { i, (name, l) ->
                    val shape = RoundedCornerShape(10.dp)
                    Box(
                        Modifier.clip(shape).background(l.fill?.let { Color(it) } ?: cs.background).border(if (i == look) 2.dp else 1.dp, if (i == look) cs.onSurface else cs.outlineVariant, shape)
                            .clickable { look = i }.semantics { contentDescription = name }.padding(horizontal = 16.dp, vertical = 11.dp),
                    ) { Text("123", color = l.text?.let { if (l.fill == null) cs.error else Color(it) } ?: cs.onSurface, fontWeight = if (l.bold) FontWeight.Bold else FontWeight.Medium, style = MaterialTheme.typography.labelLarge) }
                }
            }
            KiteButton("Add rule", { state.addRule(rule()); onDismiss() }, enabled = ready, container = SheetGreen, content = Color.White, modifier = Modifier.fillMaxWidth())
            val rules = state.activeSheet.rules
            if (rules.isNotEmpty()) {
                HorizontalDivider(color = cs.outlineVariant)
                Text("On this sheet", style = MaterialTheme.typography.titleSmall, color = cs.onSurface)
                rules.sortedBy { it.priority }.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Box(Modifier.size(24.dp).clip(RoundedCornerShape(7.dp)).background(Color(r.look.fill ?: r.look.barColor.takeIf { it != 0 } ?: r.stops.lastOrNull()?.color?.takeIf { it != 0 } ?: r.look.text ?: 0xFFDEDDD6.toInt())))
                        Column(Modifier.weight(1f)) {
                            Text(if (r.shown) r.described else "Icons (kept in the file, not shown)", style = MaterialTheme.typography.bodyMedium, color = cs.onSurface)
                            Text(r.areas.joinToString(", ") { it.text }, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1)
                        }
                        KiteIconButton(Icons.Outlined.DeleteOutline, "Remove this rule", { state.removeRule(r) }, tint = cs.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ListRuleSheet(state: SheetEditorState, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val had = remember { state.choices }
    var text by remember { mutableStateOf(had.orEmpty().joinToString("\n")) }
    val area = remember { state.selectedArea }
    val items = text.split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    // Excel allows 255 characters in a list that is written out.
    val long = items.joinToString(",").length > 255
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = cs.surface) {
        Column(Modifier.padding(horizontal = 20.dp).imePadding().navigationBarsPadding().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Text("Drop-down list", style = MaterialTheme.typography.titleLarge, color = cs.onSurface)
                Text("For ${area.text}. Write one choice on each line.", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            }
            OutlinedTextField(text, { text = it }, placeholder = { Text("Open\nIn progress\nDone") }, minLines = 4, maxLines = 8, isError = long, supportingText = if (long) ({ Text("That is too long for one list") }) else null, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (had != null) KiteButton("Remove list", { state.setChoices(area, emptyList()); onDismiss() }, container = cs.background, content = cs.onSurface, modifier = Modifier.weight(1f))
                KiteButton("Save list", { state.setChoices(area, items); onDismiss() }, enabled = items.isNotEmpty() && !long, container = SheetGreen, content = Color.White, modifier = Modifier.weight(1f))
            }
        }
    }
}
