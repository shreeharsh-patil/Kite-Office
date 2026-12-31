package com.kiteoffice.feature.sheet

import com.kiteoffice.engine.office.SheetRules
import com.kiteoffice.engine.office.RuleLook
import com.kiteoffice.engine.office.ListRule
import com.kiteoffice.engine.office.ColorRule
import androidx.compose.runtime.derivedStateOf
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.DocumentRepository
import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.core.document.Limits
import com.kiteoffice.core.document.MimeTypes
import com.kiteoffice.core.storage.WorkspaceStore
import com.kiteoffice.engine.office.Cell
import com.kiteoffice.engine.office.CellAlign
import com.kiteoffice.engine.office.CellKey
import com.kiteoffice.engine.office.CellStyle
import com.kiteoffice.engine.office.EvalValue
import com.kiteoffice.engine.office.FormulaEvaluator
import com.kiteoffice.engine.office.FormulaSuggestions
import com.kiteoffice.engine.office.NamedRange
import com.kiteoffice.core.storage.ImportedPicture
import com.kiteoffice.core.storage.PictureImport
import com.kiteoffice.engine.office.CellRange
import com.kiteoffice.engine.office.ChartKind
import com.kiteoffice.engine.office.ChartRef
import com.kiteoffice.engine.office.FormulaRefs
import com.kiteoffice.engine.office.GridEdit
import com.kiteoffice.engine.office.SheetObject
import com.kiteoffice.engine.office.SlideChart
import com.kiteoffice.engine.office.chartFrom
import com.kiteoffice.engine.office.edit
import com.kiteoffice.engine.office.Sheet
import com.kiteoffice.engine.office.SheetSuggestion
import com.kiteoffice.engine.office.SpreadsheetEngine
import com.kiteoffice.engine.office.Workbook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

enum class SheetSaveStatus(val label: String) {
    LOADING("Loading"),
    SAVED("Saved"),
    UNSAVED("Unsaved"),
    SAVING("Saving…"),
    DRAFT_SAVED("Draft saved"),
    ERROR("Save failed"),
}

@Immutable
data class RenderedCell(
    val display: String,
    val isError: Boolean,
    val isNumeric: Boolean,
    val isFormula: Boolean,
    val style: CellStyle,
    val number: Double? = null,
    /** The filled part of a data bar and its colour. */
    val bar: Float? = null,
    val barColor: Int = 0,
)

data class SheetFilter(
    val column: Int,
    val query: String,
    val hasHeader: Boolean = true,
)

data class SheetFindHit(val sheetIndex: Int, val row: Int, val col: Int, val display: String)

class SheetEditorState(
    private val context: Context,
    val documentId: String,
    val displayName: String,
    val extension: String,
    val file: File,
    private val store: WorkspaceStore,
    private val repository: DocumentRepository,
    private val scope: CoroutineScope,
) {
    private val engine = SpreadsheetEngine()

    var workbook by mutableStateOf(Workbook(displayName))
        private set

    /**
     * Fine-grained cell render cache backing the virtualized grid.
     * On single-cell edits, only keys whose rendered value/style actually changed are written,
     * so unchanged rows and columns never recompose.
     */
    val cellStates = mutableStateMapOf<CellKey, RenderedCell>()
    val columnWidths = mutableStateMapOf<Int, Float>()
    val rowHeights = mutableStateMapOf<Int, Float>()

    var activeSheetIndex by mutableIntStateOf(0)
        private set
    var frozenRows by mutableIntStateOf(0)
        private set
    var frozenCols by mutableIntStateOf(0)
        private set
    var visibleRowCount by mutableIntStateOf(80)
        private set
    var visibleColCount by mutableIntStateOf(26)
        private set

    var selectedKey by mutableStateOf(CellKey(0, 0))
        private set
    var rangeEndKey by mutableStateOf<CellKey?>(null)
    var formulaText by mutableStateOf("")
    var formulaPreview by mutableStateOf("")
    var activeFilter by mutableStateOf<SheetFilter?>(null)
    var displayRows by mutableStateOf<List<Int>>((0 until 80).toList())
        private set

    var isLoading by mutableStateOf(true)
        private set
    var loadError by mutableStateOf<String?>(null)
        private set
    var saveStatus by mutableStateOf(SheetSaveStatus.LOADING)
        private set
    var message by mutableStateOf<String?>(null)

    var hasRecoveryDraft by mutableStateOf(false)
        private set
    var recoveryDraftTime by mutableStateOf<Long?>(null)
        private set
    private var pendingDraftBytes: ByteArray? = null

    var findQuery by mutableStateOf("")
    var replaceQuery by mutableStateOf("")
    var findScopeAll by mutableStateOf(false)
    var activeFindIndex by mutableIntStateOf(0)

    private val undoStack = ArrayDeque<Workbook>()
    private val redoStack = ArrayDeque<Workbook>()
    private var draftJob: Job? = null
    private var autosaveJob: Job? = null

    var canUndo by mutableStateOf(false)
        private set
    var canRedo by mutableStateOf(false)
        private set

    val isSaving: Boolean
        get() = saveStatus == SheetSaveStatus.SAVING

    val isDirty: Boolean
        get() = saveStatus == SheetSaveStatus.UNSAVED ||
            saveStatus == SheetSaveStatus.DRAFT_SAVED ||
            saveStatus == SheetSaveStatus.ERROR

    val hasPendingFormulaEdit: Boolean
        get() = formulaText != selectedCell.editorText

    private val normalizedExt: String
        get() = extension.lowercase(Locale.ROOT).ifBlank { TextFormats.extension(file.name) }.ifBlank { "xlsx" }

    val activeSheet: Sheet
        get() = workbook.sheets.getOrElse(activeSheetIndex.coerceIn(0, workbook.sheets.lastIndex)) { workbook.sheets.first() }

    val selectionRangeText: String
        get() {
            val end = rangeEndKey ?: return "${TextFormats.columnName(selectedKey.col)}${selectedKey.row + 1}"
            val r1 = minOf(selectedKey.row, end.row)
            val r2 = maxOf(selectedKey.row, end.row)
            val c1 = minOf(selectedKey.col, end.col)
            val c2 = maxOf(selectedKey.col, end.col)
            return "${TextFormats.columnName(c1)}${r1 + 1}:${TextFormats.columnName(c2)}${r2 + 1}"
        }

    val selectedCell: Cell
        get() = activeSheet.cell(selectedKey.row, selectedKey.col)

    val suggestions: List<SheetSuggestion>
        get() = if (formulaText.trimStart().startsWith("=")) {
            val afterEq = formulaText.trimStart().drop(1)
            val token = afterEq.takeLastWhile { it.isLetter() }
            FormulaSuggestions.suggest(token, hasSelection = rangeEndKey != null, selectionRange = selectionRangeText)
        } else emptyList()

    val findHits: List<SheetFindHit>
        get() {
            val q = findQuery.trim()
            if (q.isEmpty()) return emptyList()
            val hits = ArrayList<SheetFindHit>()
            val evaluator = FormulaEvaluator(workbook)
            val sheetIndices = if (findScopeAll) workbook.sheets.indices else listOf(activeSheetIndex)
            for (sIdx in sheetIndices) {
                val sheet = workbook.sheets[sIdx]
                for ((key, cell) in sheet.cells.entries.sortedWith(compareBy({ it.key.row }, { it.key.col }))) {
                    val shown = FormulaEvaluator.display(evaluator.value(sIdx, key.row, key.col), cell.style.numberFormat)
                    if (shown.contains(q, ignoreCase = true) || cell.editorText.contains(q, ignoreCase = true)) {
                        hits += SheetFindHit(sIdx, key.row, key.col, shown.ifBlank { cell.editorText })
                    }
                }
            }
            return hits
        }

    fun load() {
        scope.launch {
            isLoading = true
            loadError = null
            try {
                val bytes = withContext(Dispatchers.IO) {
                    when {
                        file.isFile -> file.readBytes()
                        store.exists(file.name) -> store.read(file.name)
                        else -> null
                    }
                }
                val loaded = withContext(Dispatchers.Default) {
                    if (bytes == null || bytes.isEmpty()) {
                        engine.create(DocumentKind.SHEET, displayName)
                    } else {
                        engine.open(normalizedExt, bytes).copy(title = displayName)
                    }
                }
                applyWorkbookFull(loaded, resetSelection = true)
                saveStatus = SheetSaveStatus.SAVED
                undoStack.clear()
                redoStack.clear()
                syncHistoryFlags()

                val draftBytes = store.loadDraft(file.name)
                if (draftBytes != null) {
                    pendingDraftBytes = draftBytes
                    recoveryDraftTime = store.draftTime(file.name)
                    hasRecoveryDraft = true
                }
            } catch (e: Exception) {
                loadError = e.message ?: "Could not open spreadsheet"
                saveStatus = SheetSaveStatus.ERROR
            } finally {
                isLoading = false
            }
        }
    }

    fun restoreRecoveryDraft() {
        val bytes = pendingDraftBytes ?: return
        scope.launch {
            try {
                val recovered = withContext(Dispatchers.Default) {
                    engine.open(draftFormat(), bytes).copy(title = displayName)
                }
                pushUndo()
                applyWorkbookFull(recovered, resetSelection = false)
                hasRecoveryDraft = false
                pendingDraftBytes = null
                markDirty()
                message = "Recovered unsaved draft"
            } catch (e: Exception) {
                message = "Could not restore draft: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun discardRecoveryDraft() {
        hasRecoveryDraft = false
        pendingDraftBytes = null
        scope.launch { store.discardDraft(file.name) }
    }

    fun selectCell(row: Int, col: Int, extendRange: Boolean = false) {
        val clamped = CellKey(row.coerceIn(0, Limits.MAX_SHEET_ROWS - 1), col.coerceIn(0, Limits.MAX_SHEET_COLUMNS - 1))
        commitFormulaBar()
        showCellMenu = false
        selectedObject = null
        if (extendRange) {
            rangeEndKey = clamped.takeIf { it != selectedKey }
        } else {
            selectedKey = clamped
            rangeEndKey = null
            syncFormulaBarFromSelection()
        }
    }

    fun updateFormulaText(text: String, typed: Boolean = true) {
        if (typed) pointedRange = null
        formulaText = text
        formulaPreview = computeFormulaPreview(text)
    }

    fun insertSuggestion(suggestion: SheetSuggestion) {
        insertFormulaTemplate(suggestion.insertText)
    }

    fun insertFormulaTemplate(template: String) {
        val cleaned = template.trim()
        val updated = if (cleaned.startsWith("=")) cleaned else "=$cleaned"
        formulaText = updated
        formulaPreview = computeFormulaPreview(updated)
    }

    fun suggestedAutoSumFormula(): String {
        if (rangeEndKey != null) return "=SUM($selectionRangeText)"
        val row = selectedKey.row
        val col = selectedKey.col
        // Look upward for contiguous numeric/formula cells
        if (row > 0) {
            var end = row - 1
            while (end >= 0 && !isAutoSumCandidate(end, col) && activeSheet.cell(end, col).isBlank) end--
            if (end >= 0 && isAutoSumCandidate(end, col)) {
                var start = end
                while (start > 0 && isAutoSumCandidate(start - 1, col)) start--
                val colName = TextFormats.columnName(col)
                return "=SUM($colName${start + 1}:$colName${end + 1})"
            }
        }
        // Fallback: look left for contiguous numeric/formula cells
        if (col > 0) {
            var end = col - 1
            while (end >= 0 && !isAutoSumCandidate(row, end) && activeSheet.cell(row, end).isBlank) end--
            if (end >= 0 && isAutoSumCandidate(row, end)) {
                var start = end
                while (start > 0 && isAutoSumCandidate(row, start - 1)) start--
                return "=SUM(${TextFormats.columnName(start)}${row + 1}:${TextFormats.columnName(end)}${row + 1})"
            }
        }
        val colName = TextFormats.columnName(col)
        return if (row > 0) "=SUM(${colName}1:$colName$row)" else "=SUM(A1:A10)"
    }

    private fun isAutoSumCandidate(row: Int, col: Int): Boolean {
        val rendered = cellStates[CellKey(row, col)]
        return rendered != null && (rendered.isNumeric || rendered.isFormula) && !rendered.isError
    }

    fun cycleAlignment() {
        val next = when (selectedCell.style.align) {
            CellAlign.AUTO -> CellAlign.LEFT
            CellAlign.LEFT -> CellAlign.CENTER
            CellAlign.CENTER -> CellAlign.RIGHT
            CellAlign.RIGHT -> CellAlign.AUTO
        }
        applyStyle { it.copy(align = next) }
    }

    fun toggleFreezeRowOne() {
        if (frozenRows == 0 && frozenCols == 0) setFrozenPanes(1, 0)
        else setFrozenPanes(0, 0)
    }

    fun jumpToCellReference(input: String): CellKey? {
        val cleaned = input.trim().uppercase(Locale.ROOT).removePrefix("=")
        val target = parseCellRef(cleaned.substringBefore(":")) ?: return null
        selectCell(target.row, target.col)
        if (target.row + 10 > visibleRowCount) {
            visibleRowCount = (target.row + 30).coerceAtMost(Limits.MAX_SHEET_ROWS)
        }
        if (target.col + 4 > visibleColCount) {
            visibleColCount = (target.col + 6).coerceAtMost(Limits.MAX_SHEET_COLUMNS)
        }
        rebuildDisplayRows()
        reveal = target
        return target
    }

    fun commitFormulaBar() {
        val key = selectedKey
        val nextText = formulaText
        val existing = activeSheet.cell(key.row, key.col)
        pointedRange = null
        if (existing.editorText == nextText) return
        pushUndo()
        val updated = workbook.updateCell(activeSheetIndex, key.row, key.col, nextText)
        applyWorkbookIncremental(updated, editedKey = key)
        markDirty()
        formulaPreview = cellStates[key]?.display.orEmpty()
    }

    fun cancelFormulaBar() {
        syncFormulaBarFromSelection()
    }

    fun clearSelectedCells() {
        val targets = selectedKeys()
        if (targets.isEmpty()) return
        pushUndo()
        val chosen = targets.toSet()
        val cells = activeSheet.cells.mapValues { (key, cell) -> if (key in chosen) cell.copy(input = "", formula = null) else cell }.filterValues { !it.isBlank }
        val sheets = workbook.sheets.toMutableList().also { it[activeSheetIndex] = activeSheet.copy(cells = cells) }
        applyWorkbookIncremental(workbook.copy(sheets = sheets), editedKey = targets.first(), extraDirty = chosen)
        syncFormulaBarFromSelection()
        markDirty()
    }

    fun applyStyle(transform: (CellStyle) -> CellStyle) = applyStyleAt { _, style -> transform(style) }

    private fun applyStyleAt(transform: (CellKey, CellStyle) -> CellStyle) {
        commitFormulaBar()
        val targets = selectedKeys()
        pushUndo()
        val cells = LinkedHashMap(activeSheet.cells)
        for (key in targets) {
            val cell = cells[key] ?: Cell()
            val next = cell.copy(style = transform(key, cell.style))
            if (next.isBlank) cells.remove(key) else cells[key] = next
        }
        val sheets = workbook.sheets.toMutableList()
        sheets[activeSheetIndex] = activeSheet.copy(cells = cells)
        applyWorkbookIncremental(workbook.copy(sheets = sheets), editedKey = targets.first(), extraDirty = targets.toSet())
        markDirty()
    }

    fun switchSheet(index: Int) {
        if (index !in workbook.sheets.indices || index == activeSheetIndex) return
        commitFormulaBar()
        selectedObject = null
        workbook = workbook.copy(activeIndex = index)
        activeFilter = null
        applyWorkbookFull(workbook, resetSelection = true)
    }

    fun addSheet() {
        commitFormulaBar()
        pushUndo()
        val updated = workbook.newSheet()
        activeFilter = null
        applyWorkbookFull(updated, resetSelection = true)
        markDirty()
    }

    fun renameSheet(index: Int, newName: String) {
        if (index !in workbook.sheets.indices) return
        pushUndo()
        applyWorkbookFull(workbook.renameSheet(index, newName).copy(activeIndex = activeSheetIndex), resetSelection = false)
        markDirty()
    }

    fun deleteSheet(index: Int) {
        if (workbook.sheets.size <= 1 || index !in workbook.sheets.indices) return
        pushUndo()
        val updated = workbook.deleteSheet(index)
        activeFilter = null
        applyWorkbookFull(updated, resetSelection = true)
        markDirty()
    }

    fun insertRow(at: Int) = structure(GridEdit(rows = true, at = at, insert = true), 1)
    fun insertColumn(at: Int) = structure(GridEdit(rows = false, at = at, insert = true), 1)
    fun deleteRow(at: Int) = selectedArea.let { a -> if (at in a.top..a.bottom) structure(GridEdit(true, a.top, false), a.bottom - a.top + 1) else structure(GridEdit(true, at, false), 1) }
    fun deleteColumn(at: Int) = selectedArea.let { a -> if (at in a.left..a.right) structure(GridEdit(false, a.left, false), a.right - a.left + 1) else structure(GridEdit(false, at, false), 1) }

    private fun structure(edit: GridEdit, times: Int) {
        val sheet = activeSheet
        if (edit.insert && (if (edit.rows) sheet.usedRows >= Limits.MAX_SHEET_ROWS - 1 else sheet.usedCols >= Limits.MAX_SHEET_COLUMNS - 1)) { message = "The sheet is full"; return }
        commitFormulaBar()
        pushUndo()
        var next = workbook
        repeat(times.coerceAtMost(if (edit.rows) Limits.MAX_SHEET_ROWS else Limits.MAX_SHEET_COLUMNS)) { next = next.edit(activeSheetIndex, edit) }
        rangeEndKey = null
        applyWorkbookFull(next.copy(activeIndex = activeSheetIndex), resetSelection = false)
        markDirty()
    }

    /** Changes the open sheet as one step that can be undone. */
    private fun change(remember: Boolean = true, f: (Sheet) -> Sheet) {
        if (remember) pushUndo()
        replaceActiveSheet(f(activeSheet))
        markDirty()
    }

    // ---- selection ----

    val selectedArea: CellRange
        get() {
            val end = rangeEndKey ?: selectedKey
            var area = CellRange(minOf(selectedKey.row, end.row), minOf(selectedKey.col, end.col), maxOf(selectedKey.row, end.row), maxOf(selectedKey.col, end.col))
            // A merged cell is always selected whole.
            repeat(3) { for (m in activeSheet.merges) if (m.touches(area)) area = CellRange(minOf(area.top, m.top), minOf(area.left, m.left), maxOf(area.bottom, m.bottom), maxOf(area.right, m.right)) }
            return area.copy(right = area.right.coerceAtMost(visibleColCount - 1))
        }

    var showCellMenu by mutableStateOf(false)
    var showColorRules by mutableStateOf(false)
    var showListRule by mutableStateOf(false)

    /** What the selected cell offers to choose from. */
    val choices: List<String>? by derivedStateOf { SheetRules.options(workbook, activeSheetIndex, selectedKey, FormulaEvaluator(workbook)) }

    fun choose(value: String) { formulaText = value; commitFormulaBar() }

    /** The selected cells, or the filled part of the column when only one cell is selected. */
    fun ruleArea(): CellRange {
        val area = selectedArea
        if (area.top != area.bottom || area.left != area.right) return area
        fun full(r: Int) = !cellStates[CellKey(r, area.left)]?.display.isNullOrEmpty()
        if (!full(area.top)) return area
        var top = area.top; while (top > 0 && full(top - 1)) top--
        var bottom = area.bottom; while (bottom < activeSheet.usedRows - 1 && full(bottom + 1)) bottom++
        if (top < area.top && cellStates[CellKey(top, area.left)]?.isNumeric == false && cellStates[CellKey(top + 1, area.left)]?.isNumeric == true) top++
        return area.copy(top = top, bottom = bottom)
    }

    fun addRule(rule: ColorRule) = change { s -> s.copy(rules = s.rules + rule.copy(priority = (s.rules.maxOfOrNull { it.priority } ?: 0) + 1)) }
    fun removeRule(rule: ColorRule) = change { s -> s.copy(rules = s.rules - rule) }

    /** Gives the cells in [area] a list to choose from; no choices takes the list away. */
    fun setChoices(area: CellRange, items: List<String>) = change { s ->
        val left = s.lists.mapNotNull { it.without(area) }
        s.copy(lists = if (items.isEmpty()) left else left + ListRule(listOf(area), "\"${items.joinToString(",").replace("\"", "\"\"")}\""))
    }
    var selectedObject by mutableStateOf<String?>(null)
        private set
    /** Cells tapped while a formula is being written. */
    var pointedRange by mutableStateOf<CellRange?>(null)
        private set

    private val awaitsReference: Boolean get() = formulaText.startsWith("=") && hasPendingFormulaEdit && (pointedRange != null || formulaText.trimEnd().last() in "=(+-*/^&,:;<>")

    fun tapCell(key: CellKey) {
        showCellMenu = false
        selectedObject = null
        val whole = activeSheet.merges.firstOrNull { key in it }
        val at = whole?.let { CellKey(it.top, it.left) } ?: key
        if (awaitsReference && at != selectedKey) {
            val old = pointedRange?.text
            val base = if (old != null && formulaText.endsWith(old)) formulaText.dropLast(old.length) else formulaText
            pointedRange = CellRange(at.row, at.col, at.row, at.col)
            updateFormulaText(base + pointedRange!!.text, typed = false)
            return
        }
        selectCell(at.row, at.col)
    }

    fun selectAll() { commitFormulaBar(); selectCell(0, 0); rangeEndKey = CellKey((activeSheet.usedRows - 1).coerceAtLeast(0), (activeSheet.usedCols - 1).coerceAtLeast(0)) }
    fun selectColumn(col: Int) { selectCell(0, col); rangeEndKey = CellKey((activeSheet.usedRows - 1).coerceAtLeast(1), col) }
    fun selectRow(row: Int) { selectCell(row, 0); rangeEndKey = CellKey(row, (activeSheet.usedCols - 1).coerceAtLeast(1)) }

    /** Enter goes to the cell below, ready for the next value. */
    fun commitAndMoveDown() { commitFormulaBar(); val a = selectedArea; selectCell((a.bottom + 1).coerceAtMost(Limits.MAX_SHEET_ROWS - 1), selectedKey.col) }

    val selectionSummary: String?
        get() {
            if (rangeEndKey == null || selectedObject != null) return null
            val a = selectedArea
            val numbers = ArrayList<Double>(); var filled = 0
            for ((key, cell) in cellStates) if (key in a && cell.display.isNotEmpty()) { filled++; cell.number?.let(numbers::add) }
            if (numbers.isEmpty()) return if (filled > 1) "Count $filled" else null
            fun n(v: Double) = java.text.NumberFormat.getInstance().apply { maximumFractionDigits = 2 }.format(v)
            return "Sum ${n(numbers.sum())}    Average ${n(numbers.average())}    Min ${n(numbers.min())}    Max ${n(numbers.max())}    Count $filled"
        }

    // ---- cells ----

    fun copy(cut: Boolean) {
        commitFormulaBar()
        val a = selectedArea
        val cells = activeSheet.cells.filterKeys { it in a }
        val bottom = minOf(a.bottom, maxOf(a.top, activeSheet.usedRows - 1)); val right = minOf(a.right, maxOf(a.left, activeSheet.usedCols - 1))
        val text = (a.top..bottom).joinToString("\n") { r -> (a.left..right).joinToString("\t") { c -> cellStates[CellKey(r, c)]?.display.orEmpty().replace('\n', ' ').replace('\t', ' ') } }
        SheetClipboard.put(context, CopiedCells(CellRange(a.top, a.left, bottom, right), cells, text))
        if (cut) change { s -> s.copy(cells = s.cells.filterKeys { it !in a }) }
        showCellMenu = false
        message = if (cut) "Cut" else "Copied"
    }

    fun paste() {
        val cells = SheetClipboard.paste(context, selectedArea)
        if (cells.isNullOrEmpty()) { message = "Nothing to paste"; return }
        showCellMenu = false
        change { s ->
            val next = LinkedHashMap(s.cells)
            for ((key, cell) in cells) if (key.row < Limits.MAX_SHEET_ROWS && key.col < Limits.MAX_SHEET_COLUMNS) {
                val new = if (cell.style == CellStyle()) cell.copy(style = next[key]?.style ?: CellStyle()) else cell
                if (new.isBlank) next.remove(key) else next[key] = new
            }
            s.copy(cells = next)
        }
        selectCell(cells.keys.minOf { it.row }, cells.keys.minOf { it.col })
        if (cells.size > 1) rangeEndKey = CellKey(cells.keys.maxOf { it.row }, cells.keys.maxOf { it.col })
    }

    /** Copies the first row (or column) of the selection over the rest. Two or more numbers to start from are carried on as a series. */
    fun fill(down: Boolean) {
        commitFormulaBar()
        val a = selectedArea
        change { s ->
            val next = LinkedHashMap(s.cells)
            val lanes = if (down) a.left..a.right else a.top..a.bottom
            val steps = if (down) a.top..a.bottom else a.left..a.right
            for (lane in lanes) {
                fun key(i: Int) = if (down) CellKey(i, lane) else CellKey(lane, i)
                fun number(i: Int) = s.cells[key(i)]?.takeIf { it.formula == null }?.input?.toDoubleOrNull()
                val first = s.cells[key(steps.first)] ?: continue
                val x = number(steps.first); val y = if (steps.count() > 2) number(steps.first + 1) else null
                for (i in steps.drop(1)) {
                    if (x != null && y != null && i == steps.first + 1) continue
                    val n = i - steps.first
                    next[key(i)] = when {
                        x != null && y != null -> first.copy(input = java.math.BigDecimal(x + (y - x) * n).round(java.math.MathContext(12)).stripTrailingZeros().toPlainString())
                        first.formula != null -> first.copy(formula = FormulaRefs.shift(first.formula!!, if (down) n else 0, if (down) 0 else n))
                        else -> first
                    }
                }
            }
            s.copy(cells = next)
        }
    }

    val selectionMerged: Boolean get() = selectedArea.let { a -> activeSheet.merges.any { it.touches(a) } }

    fun toggleMerge() {
        commitFormulaBar()
        val a = selectedArea
        if (selectionMerged) { change { s -> s.copy(merges = s.merges.filterNot { it.touches(a) }) }; return }
        if (a.top == a.bottom && a.left == a.right) return
        // Only one value can stay, as in Excel: the first one found.
        val keep = activeSheet.cells.entries.filter { it.key in a && it.value.editorText.isNotEmpty() }.minByOrNull { it.key.row * 10_000 + it.key.col }?.value
        change { s ->
            val corner = CellKey(a.top, a.left)
            val cells = LinkedHashMap(s.cells.mapValues { (k, c) -> if (k in a) c.copy(input = "", formula = null) else c }.filterValues { !it.isBlank })
            if (keep != null) cells[corner] = keep.copy(style = keep.style.copy(align = CellAlign.CENTER))
            s.copy(cells = cells, merges = s.merges + a)
        }
        selectCell(a.top, a.left)
    }

    fun setBorders(all: Boolean?) {
        val a = selectedArea
        applyStyleAt { key, style ->
            style.copy(borders = when (all) {
                null -> 0
                true -> 15
                false -> style.borders or (if (key.col == a.left) 1 else 0) or (if (key.row == a.top) 2 else 0) or (if (key.col == a.right) 4 else 0) or (if (key.row == a.bottom) 8 else 0)
            })
        }
    }

    fun hideSelected(rows: Boolean) { val a = selectedArea; change { s -> if (rows) s.copy(hiddenRows = s.hiddenRows + (a.top..a.bottom)) else s.copy(hiddenCols = s.hiddenCols + (a.left..a.right)) } }
    fun showHidden() = change { it.copy(hiddenRows = emptySet(), hiddenCols = emptySet()) }

    // ---- pictures and charts ----

    fun pickObject(id: String?) { commitFormulaBar(); selectedObject = id; if (id != null) rangeEndKey = null }
    fun beginObjectChange() = pushUndo()
    fun changeObject(o: SheetObject) = change(remember = false) { s -> s.copy(objects = s.objects.map { if (it.id == o.id) o else it }) }
    fun scaleObject(f: Float) { val o = activeSheet.objects.firstOrNull { it.id == selectedObject } ?: return; pushUndo(); changeObject(o.copy(widthEmu = (o.widthEmu * f).toLong(), heightEmu = (o.heightEmu * f).toLong())) }
    fun turnObject() { val o = activeSheet.objects.firstOrNull { it.id == selectedObject } ?: return; pushUndo(); changeObject(o.copy(rotation = (o.rotation + 90) % 360)) }
    fun deleteObject() { val id = selectedObject ?: return; selectedObject = null; change { s -> s.copy(objects = s.objects.filterNot { it.id == id }) } }

    fun insertPictures(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            val pictures = withContext(Dispatchers.IO) { uris.mapNotNull { runCatching { PictureImport.read(context, it) }.getOrNull() } }
            if (pictures.isEmpty()) { message = "That picture could not be opened"; return@launch }
            pushUndo()
            val at = selectedKey
            val added = pictures.mapIndexed { i, p ->
                val f = minOf(1f, 260f / p.width, 260f / p.height)
                SheetObject(at.row, at.col, i * 20 * 9525L, i * 20 * 9525L, (p.width * f * 9525).toLong(), (p.height * f * 9525).toLong(), image = keep(p))
            }
            change(remember = false) { s -> s.copy(objects = s.objects + added) }
            selectedObject = added.last().id
        }
    }

    fun replacePicture(uri: Uri) {
        val id = selectedObject ?: return
        scope.launch {
            val p = withContext(Dispatchers.IO) { runCatching { PictureImport.read(context, uri) }.getOrNull() }
            val o = activeSheet.objects.firstOrNull { it.id == id }
            if (p == null || o == null) { message = "That picture could not be opened"; return@launch }
            pushUndo()
            changeObject(o.copy(image = keep(p), crop = null, heightEmu = o.widthEmu * p.height / p.width.coerceAtLeast(1)))
        }
    }

    private fun keep(p: ImportedPicture): String = "xl/media/kite-${java.util.UUID.randomUUID()}.${p.extension}".also { workbook = workbook.copy(media = workbook.media + (it to p.bytes)) }

    fun suggestedChartRange(): String {
        if (rangeEndKey != null) return selectionRangeText
        // The block of filled cells around the cursor.
        val sheet = activeSheet
        fun filled(r: Int, c: Int) = !cellStates[CellKey(r, c)]?.display.isNullOrEmpty()
        var a = CellRange(selectedKey.row, selectedKey.col, selectedKey.row, selectedKey.col)
        repeat(400) {
            var n = a
            if (a.top > 0 && (a.left..a.right).any { filled(a.top - 1, it) }) n = n.copy(top = a.top - 1)
            if (a.bottom < sheet.usedRows && (a.left..a.right).any { filled(a.bottom + 1, it) }) n = n.copy(bottom = a.bottom + 1)
            if (a.left > 0 && (a.top..a.bottom).any { filled(it, a.left - 1) }) n = n.copy(left = a.left - 1)
            if (a.right < sheet.usedCols && (a.top..a.bottom).any { filled(it, a.right + 1) }) n = n.copy(right = a.right + 1)
            if (n == a) return a.text
            a = n
        }
        return a.text
    }

    fun previewChart(range: String, kind: ChartKind): Pair<SlideChart, List<ChartRef>>? = CellRange.parse(range)?.let { workbook.chartFrom(activeSheetIndex, it, kind) }

    fun insertChart(range: String, kind: ChartKind) {
        val (chart, refs) = previewChart(range, kind) ?: return
        val area = CellRange.parse(range)!!
        val o = SheetObject(area.top, (minOf(area.right, activeSheet.usedCols - 1) + 1).coerceAtMost(visibleColCount - 1), 9525 * 12, 0, 360 * 9525L, 230 * 9525L, chart = chart, refs = refs)
        change { s -> s.copy(objects = s.objects + o) }
        selectedObject = o.id
        reveal = CellKey(o.row, o.col)
    }

    /** A cell the grid should scroll to. */
    var reveal by mutableStateOf<CellKey?>(null)

    fun beginSizeChange() = pushUndo()
    fun dragColumnWidth(col: Int, width: Float) { val w = width.coerceIn(24f, 480f); workbook = workbook.withSheet(activeSheet.copy(columnWidths = activeSheet.columnWidths + (col to w))); columnWidths[col] = w; markDirty() }
    fun dragRowHeight(row: Int, height: Float) { val h = height.coerceIn(16f, 400f); workbook = workbook.withSheet(activeSheet.copy(rowHeights = activeSheet.rowHeights + (row to h))); rowHeights[row] = h; markDirty() }
    private fun Workbook.withSheet(sheet: Sheet) = copy(sheets = sheets.mapIndexed { i, s -> if (i == activeSheetIndex) sheet else s })

    fun setColumnWidth(col: Int, widthDp: Float) {
        val clamped = widthDp.coerceIn(24f, 480f)
        pushUndo()
        val widths = LinkedHashMap(activeSheet.columnWidths)
        widths[col] = clamped
        val sheets = workbook.sheets.toMutableList()
        sheets[activeSheetIndex] = activeSheet.copy(columnWidths = widths)
        workbook = workbook.copy(sheets = sheets)
        columnWidths[col] = clamped
        markDirty()
    }

    fun setRowHeight(row: Int, heightDp: Float) {
        val clamped = heightDp.coerceIn(28f, 180f)
        pushUndo()
        val heights = LinkedHashMap(activeSheet.rowHeights)
        heights[row] = clamped
        val sheets = workbook.sheets.toMutableList()
        sheets[activeSheetIndex] = activeSheet.copy(rowHeights = heights)
        workbook = workbook.copy(sheets = sheets)
        rowHeights[row] = clamped
        markDirty()
    }

    fun setFrozenPanes(rows: Int, cols: Int) {
        pushUndo()
        val r = rows.coerceIn(0, 12)
        val c = cols.coerceIn(0, 8)
        val sheets = workbook.sheets.toMutableList()
        sheets[activeSheetIndex] = activeSheet.copy(frozenRows = r, frozenCols = c)
        workbook = workbook.copy(sheets = sheets)
        frozenRows = r
        frozenCols = c
        markDirty()
    }

    /** Sorts whole rows, or only the selected block when several rows are selected. Empty cells always go last. */
    fun sortByColumn(col: Int, ascending: Boolean, hasHeader: Boolean) {
        commitFormulaBar()
        val sheet = activeSheet
        val chosen = selectedArea.takeIf { it.bottom > it.top }
        val last = sheet.cells.entries.filter { it.value.editorText.isNotEmpty() }.maxOfOrNull { it.key.row } ?: return
        val from = (chosen?.top ?: 0) + if (hasHeader) 1 else 0
        val to = minOf(chosen?.bottom ?: last, last)
        val cols = if (chosen != null && chosen.right > chosen.left) chosen.left..chosen.right else 0 until Limits.MAX_SHEET_COLUMNS
        if (to <= from) return
        if (sheet.merges.any { it.top != it.bottom && it.bottom >= from && it.top <= to }) { message = "Unmerge the cells in these rows before sorting"; return }
        val evaluator = FormulaEvaluator(workbook)
        val order = Comparator<EvalValue> { a, b ->
            fun rank(v: EvalValue) = when (v) { is EvalValue.Num -> 0; is EvalValue.BoolValue -> 2; is EvalValue.Err -> 3; else -> 1 }
            val c = if (a is EvalValue.Num && b is EvalValue.Num) a.value.compareTo(b.value) else if (rank(a) != rank(b)) rank(a) - rank(b) else FormulaEvaluator.display(a).compareTo(FormulaEvaluator.display(b), ignoreCase = true)
            if (ascending) c else -c
        }
        val (empty, filled) = (from..to).map { it to evaluator.value(activeSheetIndex, it, col) }.partition { it.second is EvalValue.Empty || (it.second as? EvalValue.Str)?.value?.isEmpty() == true }
        val sorted = filled.sortedWith { a, b -> order.compare(a.second, b.second) } + empty
        val place = sorted.withIndex().associate { (i, row) -> row.first to from + i }
        change { s ->
            val cells = LinkedHashMap<CellKey, Cell>()
            for ((key, cell) in s.cells) {
                val row = if (key.col in cols) place[key.row] ?: key.row else key.row
                // Formulas keep pointing at their own row.
                cells[CellKey(row, key.col)] = if (row == key.row || cell.formula == null) cell else cell.copy(formula = FormulaRefs.shift(cell.formula!!, row - key.row, 0))
            }
            s.copy(cells = cells)
        }
        message = "Sorted by column ${TextFormats.columnName(col)}"
    }

    fun applyFilter(filter: SheetFilter?) {
        activeFilter = filter?.takeIf { it.query.isNotBlank() }
        rebuildDisplayRows()
    }

    fun addOrUpdateNamedRange(name: String, reference: String) {
        val cleanName = name.trim().replace(Regex("[^A-Za-z0-9_]"), "_")
        val cleanRef = reference.trim().removePrefix("=")
        if (cleanName.isBlank() || cleanRef.isBlank()) return
        pushUndo()
        val existing = workbook.namedRanges.filterNot { it.name.equals(cleanName, true) }
        val updated = workbook.copy(namedRanges = existing + NamedRange(cleanName, cleanRef))
        applyWorkbookIncremental(updated, editedKey = null)
        markDirty()
    }

    fun deleteNamedRange(name: String) {
        pushUndo()
        val updated = workbook.copy(namedRanges = workbook.namedRanges.filterNot { it.name.equals(name, true) })
        applyWorkbookIncremental(updated, editedKey = null)
        markDirty()
    }

    fun replaceCurrentHit() {
        val hits = findHits
        if (hits.isEmpty()) return
        val hit = hits[activeFindIndex.coerceIn(0, hits.lastIndex)]
        val q = findQuery
        if (q.isEmpty()) return
        pushUndo()
        val cell = workbook.cell(hit.sheetIndex, hit.row, hit.col)
        val replaced = cell.editorText.replace(Regex(Regex.escape(q), RegexOption.IGNORE_CASE), replaceQuery)
        val updated = workbook.updateCell(hit.sheetIndex, hit.row, hit.col, replaced)
        if (hit.sheetIndex == activeSheetIndex) applyWorkbookIncremental(updated, CellKey(hit.row, hit.col))
        else workbook = updated
        selectedKey = CellKey(hit.row, hit.col)
        syncFormulaBarFromSelection()
        markDirty()
    }

    fun replaceAllHits() {
        val q = findQuery
        if (q.isEmpty()) return
        val hits = findHits
        if (hits.isEmpty()) {
            message = "No matches found"
            return
        }
        pushUndo()
        val regex = Regex(Regex.escape(q), RegexOption.IGNORE_CASE)
        var next = workbook
        hits.forEach { hit ->
            val current = next.cell(hit.sheetIndex, hit.row, hit.col).editorText
            next = next.updateCell(hit.sheetIndex, hit.row, hit.col, regex.replace(current) { replaceQuery })
        }
        applyWorkbookFull(next, resetSelection = false)
        message = "Replaced ${hits.size} cell${if (hits.size == 1) "" else "s"}"
        markDirty()
    }

    fun addMoreRows(count: Int = 50) {
        visibleRowCount = (visibleRowCount + count).coerceAtMost(Limits.MAX_SHEET_ROWS)
        rebuildDisplayRows()
    }

    fun addMoreColumns(count: Int = 10) {
        visibleColCount = (visibleColCount + count).coerceAtMost(Limits.MAX_SHEET_COLUMNS)
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(workbook)
        applyWorkbookFull(prev, resetSelection = false)
        syncHistoryFlags()
        markDirty()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(workbook)
        applyWorkbookFull(next, resetSelection = false)
        syncHistoryFlags()
        markDirty()
    }

    fun saveNow(silent: Boolean = false) {
        commitFormulaBar()
        if (isLoading || loadError != null) return
        scope.launch {
            saveStatus = SheetSaveStatus.SAVING
            try {
                val ext = writableExtension()
                val snapshot = workbook
                val bytes = withContext(Dispatchers.Default) { engine.save(ext, snapshot) }
                val inWorkspace = withContext(Dispatchers.IO) { file.canonicalPath == store.fileFor(file.name).canonicalPath }
                if (inWorkspace) store.writeAtomic(file.name, bytes)
                else withContext(Dispatchers.IO) { writeSmallAtomic(file, bytes) }
                store.discardDraft(file.name)
                hasRecoveryDraft = false
                pendingDraftBytes = null
                documentId.toLongOrNull()?.let { id ->
                    repository.find(id)?.let { entity -> repository.markSaved(entity, bytes.size.toLong()) }
                }
                saveStatus = SheetSaveStatus.SAVED
                if (!silent) message = "Saved ${TextFormats.bytes(bytes.size.toLong())}"
            } catch (e: Exception) {
                saveStatus = SheetSaveStatus.ERROR
                message = e.message ?: "Could not save workbook"
            }
        }
    }

    fun exportAndShare(targetExt: String, onShare: (File, String) -> Unit) {
        scope.launch {
            try {
                val ext = targetExt.lowercase(Locale.ROOT)
                val bytes = withContext(Dispatchers.Default) { engine.save(ext, workbook) }
                val outFile = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                    val safe = TextFormats.safeFileName(displayName, "Spreadsheet")
                    val target = File(dir, "$safe.$ext")
                    writeSmallAtomic(target, bytes)
                    target
                }
                onShare(outFile, MimeTypes.mime(ext))
            } catch (e: Exception) {
                message = "Export failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun exportToUri(targetExt: String, uri: Uri) {
        scope.launch {
            try {
                val bytes = withContext(Dispatchers.Default) { engine.save(targetExt.lowercase(Locale.ROOT), workbook) }
                val ok = store.exportToUri(uri, bytes)
                message = if (ok) "Exported .${targetExt.lowercase(Locale.ROOT)}" else "Could not write file"
            } catch (e: Exception) {
                message = "Export failed: ${e.message ?: "unknown error"}"
            }
        }
    }

    fun suggestedExportName(ext: String): String = "${TextFormats.safeFileName(displayName, "Spreadsheet")}.${ext.lowercase(Locale.ROOT)}"

    fun clearMessage() {
        message = null
    }

    private fun selectedKeys(): List<CellKey> = selectedArea.let { a -> (a.top..a.bottom).flatMap { r -> (a.left..a.right).map { CellKey(r, it) } } }

    private fun replaceActiveSheet(sheet: Sheet) {
        val sheets = workbook.sheets.toMutableList()
        sheets[activeSheetIndex] = sheet
        applyWorkbookFull(workbook.copy(sheets = sheets, activeIndex = activeSheetIndex), resetSelection = false)
    }

    private fun applyWorkbookFull(next: Workbook, resetSelection: Boolean) {
        workbook = next
        activeSheetIndex = next.activeIndex.coerceIn(0, next.sheets.lastIndex)
        val sheet = activeSheet
        frozenRows = sheet.frozenRows
        frozenCols = sheet.frozenCols
        visibleRowCount = maxOf(80, sheet.usedRows + 30).coerceAtMost(Limits.MAX_SHEET_ROWS)
        visibleColCount = maxOf(26, sheet.usedCols + 6).coerceAtMost(Limits.MAX_SHEET_COLUMNS)

        columnWidths.clear()
        sheet.columnWidths.forEach { (c, w) -> columnWidths[c] = w }
        rowHeights.clear()
        sheet.rowHeights.forEach { (r, h) -> rowHeights[r] = h }

        val evaluator = FormulaEvaluator(next)
        cellStates.clear()
        sheet.cells.forEach { (key, cell) ->
            cellStates[key] = renderCell(evaluator, activeSheetIndex, key, cell)
        }
        looked = emptyMap(); applyLooks(evaluator)
        if (selectedObject != null && sheet.objects.none { it.id == selectedObject }) selectedObject = null
        if (resetSelection) {
            selectedKey = CellKey(0, 0)
            rangeEndKey = null
        }
        syncFormulaBarFromSelection()
        rebuildDisplayRows()
    }

    /**
     * Updates ONLY the edited key and formula cells whose displayed value/style changed.
     */
    private fun applyWorkbookIncremental(next: Workbook, editedKey: CellKey?, extraDirty: Set<CellKey> = emptySet()) {
        workbook = next
        val sheet = activeSheet
        val evaluator = FormulaEvaluator(next)
        val keysToCheck = HashSet<CellKey>()
        if (editedKey != null) keysToCheck += editedKey
        keysToCheck.addAll(extraDirty)
        sheet.cells.forEach { (key, cell) -> if (cell.formula != null) keysToCheck += key }
        for (key in keysToCheck) {
            val cell = sheet.cells[key]
            if (cell == null || cell.isBlank) {
                cellStates.remove(key)
            } else {
                val rendered = renderCell(evaluator, activeSheetIndex, key, cell)
                if (cellStates[key] != rendered && looked[key] == null) {
                    cellStates[key] = rendered
                }
            }
        }
        applyLooks(evaluator)
        if (sheet.usedRows + 20 > visibleRowCount) {
            visibleRowCount = (sheet.usedRows + 30).coerceAtMost(Limits.MAX_SHEET_ROWS)
        }
        if (sheet.usedCols + 4 > visibleColCount) {
            visibleColCount = (sheet.usedCols + 6).coerceAtMost(Limits.MAX_SHEET_COLUMNS)
        }
        rebuildDisplayRows()
    }

    private fun renderCell(evaluator: FormulaEvaluator, sheetIndex: Int, key: CellKey, cell: Cell): RenderedCell {
        val value = evaluator.value(sheetIndex, key.row, key.col)
        val display = FormulaEvaluator.display(value, cell.style.numberFormat)
        return RenderedCell(
            display = display,
            isError = value is EvalValue.Err,
            isNumeric = value is EvalValue.Num,
            isFormula = cell.formula != null,
            style = cell.style,
            number = (value as? EvalValue.Num)?.value,
        )
    }

    private var looked: Map<CellKey, RuleLook> = emptyMap()

    /** Lays the looks of the colour rules over the cells they are about. One changed value can recolour many cells. */
    private fun applyLooks(evaluator: FormulaEvaluator) {
        val next = SheetRules.looks(workbook, activeSheetIndex, evaluator)
        for (key in looked.keys + next.keys) {
            val cell = activeSheet.cells[key]
            val look = next[key]
            if (look == null && (cell == null || cell.isBlank)) { cellStates.remove(key); continue }
            val plain = renderCell(evaluator, activeSheetIndex, key, cell ?: Cell())
            val shown = if (look == null) plain else plain.copy(style = look.on(plain.style), bar = look.bar, barColor = look.barColor)
            if (cellStates[key] != shown) cellStates[key] = shown
        }
        looked = next
    }

    private fun rebuildDisplayRows() {
        val filter = activeFilter
        val hidden = activeSheet.hiddenRows
        val q = filter?.query?.trim()?.lowercase(Locale.ROOT)
        displayRows = (0 until visibleRowCount).filter { r ->
            r !in hidden && (filter == null || (filter.hasHeader && r == 0) || cellStates[CellKey(r, filter.column)]?.display.orEmpty().lowercase(Locale.ROOT).contains(q!!))
        }
    }

    private fun syncFormulaBarFromSelection() {
        val cell = selectedCell
        formulaText = cell.editorText
        formulaPreview = cellStates[selectedKey]?.display.orEmpty()
    }

    private fun computeFormulaPreview(text: String): String {
        val trimmed = text.trimStart()
        if (!trimmed.startsWith("=")) return ""
        return try {
            val tempBook = workbook.updateCell(activeSheetIndex, selectedKey.row, selectedKey.col, trimmed)
            FormulaEvaluator(tempBook).let { ev ->
                FormulaEvaluator.display(ev.value(activeSheetIndex, selectedKey.row, selectedKey.col), selectedCell.style.numberFormat)
            }
        } catch (_: Exception) {
            "#VALUE!"
        }
    }

    private fun pushUndo() {
        undoStack.addLast(workbook)
        while (undoStack.size > MAX_UNDO) undoStack.removeFirst()
        redoStack.clear()
        syncHistoryFlags()
    }

    private fun syncHistoryFlags() {
        canUndo = undoStack.isNotEmpty()
        canRedo = redoStack.isNotEmpty()
    }

    private fun markDirty() {
        saveStatus = SheetSaveStatus.UNSAVED
        draftJob?.cancel()
        draftJob = scope.launch {
            delay(1800L)
            try {
                val bytes = withContext(Dispatchers.Default) { engine.save(draftFormat(), workbook) }
                store.saveDraft(file.name, bytes)
                if (saveStatus == SheetSaveStatus.UNSAVED) saveStatus = SheetSaveStatus.DRAFT_SAVED
            } catch (_: Exception) {}
        }
        autosaveJob?.cancel()
        autosaveJob = scope.launch {
            delay(9000L)
            saveNow(silent = true)
        }
    }

    private fun writableExtension(): String = when (normalizedExt) {
        "xlsx", "ods", "csv", "tsv" -> normalizedExt
        else -> "xlsx"
    }

    private fun draftFormat(): String = "xlsx"

    private fun writeSmallAtomic(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, ".${target.name}.tmp")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            if (!tmp.renameTo(target)) {
                val backup = File(target.parentFile, ".${target.name}.bak")
                if (target.isFile) target.copyTo(backup, overwrite = true)
                target.delete()
                if (!tmp.renameTo(target)) {
                    if (backup.isFile) backup.copyTo(target, overwrite = true)
                    throw DocumentException("Could not write ${target.name}")
                }
                backup.delete()
            }
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
    }

    private fun parseCellRef(token: String): CellKey? {
        val m = Regex("^\\$?([A-Za-z]{1,3})\\$?(\\d{1,5})$").matchEntire(token.trim()) ?: return null
        val col = TextFormats.columnIndex(m.groupValues[1])
        val row = m.groupValues[2].toIntOrNull()?.minus(1) ?: return null
        if (row !in 0 until Limits.MAX_SHEET_ROWS || col !in 0 until Limits.MAX_SHEET_COLUMNS) return null
        return CellKey(row, col)
    }

    companion object {
        const val MAX_UNDO = 50
        const val DEFAULT_COL_WIDTH_DP = 84f
        const val DEFAULT_ROW_HEIGHT_DP = 32f
        const val ROW_HEADER_WIDTH_DP = 46f
    }
}
