package com.kiteoffice.feature.pdf

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.RotateLeft
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.data.DocumentEntity
import com.kiteoffice.core.design.KiteBadge
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteChip
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.core.design.PdfRed
import com.kiteoffice.core.design.PdfRedSoft
import com.kiteoffice.engine.pdf.PdfFieldType
import com.kiteoffice.engine.pdf.PdfFormField
import com.kiteoffice.engine.pdf.PdfMetadata
import com.kiteoffice.engine.pdf.PdfPageInfo
import com.kiteoffice.engine.pdf.PdfPoint
import java.util.Locale

@Composable
fun PasswordUnlockDialog(
    errorMessage: String?,
    onUnlock: (String) -> Unit,
    onCancel: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = PdfRed) },
        title = { Text("Password required") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("This PDF is encrypted. Enter its password to view and edit locally on this device.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Password") },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg -> { Text(msg) } },
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Toggle password")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            KiteButton("Unlock", onClick = { onUnlock(password) }, container = PdfRed, content = Color.White, compact = true)
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Back") }
        },
    )
}

@Composable
fun JumpToPageDialog(
    currentPage: Int,
    pageCount: Int,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf((currentPage + 1).toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Go to page") },
        text = {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.filter(Char::isDigit) },
                label = { Text("Page (1–$pageCount)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            KiteButton(
                "Go",
                container = PdfRed,
                content = Color.White,
                compact = true,
                enabled = input.toIntOrNull()?.let { it in 1..pageCount } == true,
                onClick = {
                    input.toIntOrNull()?.let { onJump(it) }
                    onDismiss()
                },
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun TextNoteDialog(
    pageNumber: Int,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var noteText by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add note · Page $pageNumber") },
        text = {
            OutlinedTextField(
                value = noteText,
                onValueChange = { noteText = it },
                label = { Text("Note text") },
                minLines = 3,
                maxLines = 5,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            KiteButton(
                "Place",
                onClick = { onConfirm(noteText) },
                container = PdfRed,
                content = Color.White,
                enabled = noteText.isNotBlank(),
                compact = true,
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SignaturePadDialog(
    strokeColorArgb: Int,
    onSave: (List<List<PdfPoint>>) -> Unit,
    onDismiss: () -> Unit,
) {
    val strokes = remember { mutableStateListOf<List<PdfPoint>>() }
    var activeStroke by remember { mutableStateOf<List<PdfPoint>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    val strokeColor = Color(strokeColorArgb)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Draw signature") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Sign inside the box. You can then drag, resize and turn it on the page.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .onSizeChanged { if (it.width > 0 && it.height > 0) canvasSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        activeStroke = listOf(offset.toNormalized(canvasSize))
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        activeStroke = activeStroke + change.position.toNormalized(canvasSize)
                                    },
                                    onDragEnd = {
                                        if (activeStroke.size >= 2) {
                                            strokes.add(activeStroke)
                                        }
                                        activeStroke = emptyList()
                                    },
                                    onDragCancel = { activeStroke = emptyList() },
                                )
                            },
                    ) {
                        Canvas(Modifier.fillMaxWidth().height(160.dp)) {
                            // Subtle baseline
                            drawLine(
                                color = Color(0xFFDAD9D5),
                                start = Offset(24f, size.height * 0.78f),
                                end = Offset(size.width - 24f, size.height * 0.78f),
                                strokeWidth = 2f,
                            )
                            val all = if (activeStroke.isNotEmpty()) strokes + listOf(activeStroke) else strokes
                            for (stroke in all) {
                                if (stroke.size < 2) continue
                                val path = Path()
                                path.moveTo(stroke.first().x * size.width, stroke.first().y * size.height)
                                for (i in 1 until stroke.size) {
                                    path.lineTo(stroke[i].x * size.width, stroke[i].y * size.height)
                                }
                                drawPath(
                                    path = path,
                                    color = strokeColor,
                                    style = Stroke(width = 5.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                                )
                            }
                        }
                        if (strokes.isEmpty() && activeStroke.isEmpty()) {
                            Text(
                                "Sign here",
                                color = Color(0xFF8C8B86),
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.align(Alignment.Center),
                            )
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = {
                        strokes.clear()
                        activeStroke = emptyList()
                    }) { Text("Clear") }
                }
            }
        },
        confirmButton = {
            KiteButton(
                "Use signature",
                onClick = { onSave(strokes.toList()) },
                container = PdfRed,
                content = Color.White,
                enabled = strokes.isNotEmpty(),
                compact = true,
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ExtractRangeDialog(
    pageCount: Int,
    onExtract: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var spec by remember { mutableStateOf("1-${pageCount.coerceAtMost(2)}") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Extract pages") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Enter 1-based pages or ranges (for example: 1-3, 5). A new PDF is saved to your workspace.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = spec,
                    onValueChange = { spec = it },
                    label = { Text("Pages (1–$pageCount)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            KiteButton(
                "Extract",
                onClick = { onExtract(spec) },
                container = PdfRed,
                content = Color.White,
                enabled = spec.isNotBlank(),
                compact = true,
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SplitPdfDialog(
    pageCount: Int,
    onSplitSingle: () -> Unit,
    onSplitGroups: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var groupSpec by remember { mutableStateOf(if (pageCount >= 2) "1; 2-$pageCount" else "1") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Split PDF") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Split into individual single-page PDFs, or semicolon-separated range groups.", style = MaterialTheme.typography.bodySmall)
                KiteButton(
                    "Split every page ($pageCount files)",
                    onClick = onSplitSingle,
                    container = PdfRed,
                    content = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                    compact = true,
                )
                HorizontalDivider()
                OutlinedTextField(
                    value = groupSpec,
                    onValueChange = { groupSpec = it },
                    label = { Text("Range groups (e.g. 1-2; 3-4)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            KiteButton(
                "Split ranges",
                onClick = { onSplitGroups(groupSpec) },
                container = PdfRed,
                content = Color.White,
                enabled = groupSpec.isNotBlank(),
                compact = true,
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ProtectPdfDialog(
    onProtect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val valid = password.length >= 4 && password == confirm

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Lock, contentDescription = null, tint = PdfRed) },
        title = { Text("Protect with AES-256") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Encrypts this PDF locally using AES-256. Keep your password safe — it cannot be recovered.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("New password (min 4 chars)") },
                    singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, contentDescription = "Toggle password")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it },
                    label = { Text("Confirm password") },
                    singleLine = true,
                    isError = confirm.isNotEmpty() && confirm != password,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            KiteButton(
                "Encrypt",
                onClick = { onProtect(password) },
                container = PdfRed,
                content = Color.White,
                enabled = valid,
                compact = true,
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun MergeWorkspaceDialog(
    availablePdfs: List<DocumentEntity>,
    onMerge: (List<DocumentEntity>) -> Unit,
    onDismiss: () -> Unit,
) {
    val selected = remember { mutableStateMapOf<Long, Boolean>() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Merge with workspace PDFs") },
        text = {
            if (availablePdfs.isEmpty()) {
                Text("Import or create another PDF in your workspace first, then merge them here.", style = MaterialTheme.typography.bodySmall)
            } else {
                LazyColumn(Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(availablePdfs, key = { it.id }) { doc ->
                        val checked = selected[doc.id] == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selected[doc.id] = !checked }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { selected[doc.id] = it })
                            Spacer(Modifier.width(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(doc.displayName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(TextFormats.bytes(doc.sizeBytes), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val chosen = availablePdfs.filter { selected[it.id] == true }
            KiteButton(
                "Merge (${chosen.size})",
                onClick = { onMerge(chosen) },
                container = PdfRed,
                content = Color.White,
                enabled = chosen.isNotEmpty(),
                compact = true,
            )
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun PdfToImagesDialog(
    currentPageNumber: Int,
    pageCount: Int,
    isExporting: Boolean,
    onExportCurrentPage: () -> Unit,
    onExportAllPagesZip: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        icon = { Icon(Icons.Rounded.Image, contentDescription = null, tint = PdfRed) },
        title = { Text("PDF → Images") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Saves each page as a PNG picture you can share.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (isExporting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 4.dp),
                    ) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = PdfRed)
                        Text("Rendering PNG…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                KiteButton(
                    "Current page ($currentPageNumber) as PNG",
                    onClick = onExportCurrentPage,
                    enabled = !isExporting && pageCount > 0,
                    container = PdfRed,
                    content = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                    compact = true,
                )
                if (pageCount > 1) {
                    KiteButton(
                        "All $pageCount pages as PNG bundle (.zip)",
                        onClick = onExportAllPagesZip,
                        enabled = !isExporting,
                        container = MaterialTheme.colorScheme.surfaceVariant,
                        content = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth(),
                        compact = true,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, enabled = !isExporting) { Text("Close") }
        },
    )
}

@Composable
fun PdfMetadataDialog(
    displayName: String,
    extension: String,
    metadata: PdfMetadata?,
    pageCount: Int,
    fileSizeBytes: Long,
    isEncrypted: Boolean,
    formFieldCount: Int,
    onDismiss: () -> Unit,
) {
    val rows = buildList {
        add("File" to displayName)
        add("Format" to extension.uppercase(Locale.ROOT).ifBlank { "PDF" })
        add("Pages" to pageCount.toString())
        add("Size" to TextFormats.bytes(metadata?.fileSizeBytes ?: fileSizeBytes))
        add("Security" to if (isEncrypted) "AES-256 / Password-protected" else "Not encrypted")
        add("Form fields" to if (formFieldCount > 0) "$formFieldCount fillable" else "None")
        metadata?.title?.takeIf { it.isNotBlank() && it != displayName }?.let { add("Title" to it) }
        metadata?.author?.takeIf { it.isNotBlank() }?.let { add("Author" to it) }
        metadata?.subject?.takeIf { it.isNotBlank() }?.let { add("Subject" to it) }
        metadata?.keywords?.takeIf { it.isNotBlank() }?.let { add("Keywords" to it) }
        metadata?.creator?.takeIf { it.isNotBlank() }?.let { add("Creator" to it) }
        metadata?.producer?.takeIf { it.isNotBlank() }?.let { add("Producer" to it) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Info, contentDescription = null, tint = PdfRed) },
        title = { Text("Document info") },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(rows) { (label, value) ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                }
            }
        },
        confirmButton = {
            KiteButton("Done", onClick = onDismiss, container = PdfRed, content = Color.White, compact = true)
        },
    )
}

@Composable
fun ExtractTextReaderPanel(
    pageIndex: Int,
    pageCount: Int,
    text: String,
    isLoading: Boolean,
    errorMessage: String?,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onCopy: () -> Unit,
    onShareText: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wordCount = remember(text) {
        if (text.isBlank()) 0 else text.trim().split(Regex("\\s+")).size
    }
    val cs = MaterialTheme.colorScheme

    Column(modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Extract text · Reader", style = MaterialTheme.typography.titleSmall)
                Text(
                    if (isLoading) "Extracting page ${pageIndex + 1}…"
                    else "$wordCount word${if (wordCount == 1) "" else "s"} · ${text.length} chars",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                KiteIconButton(
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    description = "Previous page",
                    onClick = onPrevPage,
                    enabled = !isLoading && pageIndex > 0,
                    modifier = Modifier.size(34.dp),
                )
                KiteBadge("${pageIndex + 1} / $pageCount", color = PdfRedSoft, contentColor = PdfRed)
                KiteIconButton(
                    icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    description = "Next page",
                    onClick = onNextPage,
                    enabled = !isLoading && pageIndex < pageCount - 1,
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = cs.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(0.5.dp, cs.outlineVariant),
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 360.dp),
        ) {
            when {
                isLoading -> {
                    Box(Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = PdfRed)
                    }
                }
                errorMessage != null -> {
                    Text(
                        errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.error,
                        modifier = Modifier.padding(14.dp),
                    )
                }
                text.isBlank() -> {
                    Text(
                        "No selectable text was found on page ${pageIndex + 1}. Scanned image-only pages do not contain embedded text.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
                else -> {
                    SelectionContainer {
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            KiteButton(
                text = "Copy",
                onClick = onCopy,
                icon = Icons.Rounded.ContentCopy,
                container = PdfRed,
                content = Color.White,
                enabled = !isLoading && text.isNotBlank(),
                compact = true,
                modifier = Modifier.weight(1f),
            )
            KiteButton(
                text = "Share .txt",
                onClick = onShareText,
                icon = Icons.Rounded.Share,
                container = cs.surfaceVariant,
                content = cs.onSurface,
                enabled = !isLoading && text.isNotBlank(),
                compact = true,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
fun PageOrganizerPanel(
    pages: List<PdfPageInfo>,
    currentPageIndex: Int,
    isEncrypted: Boolean,
    hasActivePassword: Boolean,
    onJump: (Int) -> Unit,
    onRotate: (Int, Boolean) -> Unit,
    onDelete: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onExtract: () -> Unit,
    onSplit: () -> Unit,
    onMerge: () -> Unit,
    onProtect: () -> Unit,
    onUnlockPermanent: () -> Unit,
    onExportPng: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val activeBg = PdfRedSoft

    Column(modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Page tools", style = MaterialTheme.typography.titleSmall)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                KiteChip("Extract", onClick = onExtract)
                KiteChip("Split", onClick = onSplit)
                KiteChip("Merge", onClick = onMerge)
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                KiteChip("Export PNG", onClick = { onExportPng(currentPageIndex) })
                if (isEncrypted && hasActivePassword) {
                    KiteChip("Remove lock", onClick = onUnlockPermanent)
                } else {
                    KiteChip("Protect", onClick = onProtect)
                }
            }
        }
        HorizontalDivider()
        Text("Pages (${pages.size})", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 380.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(pages, key = { idx, _ -> idx }) { index, info ->
                val isCurrent = index == currentPageIndex
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCurrent) activeBg else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (isCurrent) PdfRed else MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().clickable { onJump(index + 1) },
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Page ${index + 1}",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isCurrent) PdfRed else MaterialTheme.colorScheme.onSurface,
                            )
                            Text("${info.widthPt.toInt()}×${info.heightPt.toInt()} pt", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        KiteIconButton(Icons.Rounded.KeyboardArrowUp, "Move up", { onMove(index, index - 1) }, enabled = index > 0, modifier = Modifier.size(34.dp))
                        KiteIconButton(Icons.Rounded.KeyboardArrowDown, "Move down", { onMove(index, index + 1) }, enabled = index < pages.lastIndex, modifier = Modifier.size(34.dp))
                        KiteIconButton(Icons.AutoMirrored.Rounded.RotateLeft, "Rotate left", { onRotate(index, false) }, modifier = Modifier.size(34.dp))
                        KiteIconButton(Icons.AutoMirrored.Rounded.RotateRight, "Rotate right", { onRotate(index, true) }, modifier = Modifier.size(34.dp))
                        KiteIconButton(Icons.Rounded.Delete, "Delete page", { onDelete(index) }, enabled = pages.size > 1, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(34.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun AcroFormPanel(
    fields: List<PdfFormField>,
    isLoading: Boolean,
    onSave: (Map<String, String>, Map<String, Boolean>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val textValues = remember(fields) {
        mutableStateMapOf<String, String>().apply {
            fields.filter { it.type != PdfFieldType.CHECKBOX }.forEach { put(it.name, it.value) }
        }
    }
    val checkValues = remember(fields) {
        mutableStateMapOf<String, Boolean>().apply {
            fields.filter { it.type == PdfFieldType.CHECKBOX }.forEach { put(it.name, it.checked) }
        }
    }

    Column(modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Form fields", style = MaterialTheme.typography.titleSmall)
            if (fields.isNotEmpty()) KiteBadge("${fields.size}", color = PdfRedSoft, contentColor = PdfRed)
        }
        when {
            isLoading -> Text("Reading AcroForm fields…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            fields.isEmpty() -> Text("No fillable AcroForm fields were found in this PDF.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(fields, key = { it.name }) { field ->
                        when (field.type) {
                            PdfFieldType.CHECKBOX -> {
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = !field.readOnly) {
                                        checkValues[field.name] = !(checkValues[field.name] ?: field.checked)
                                    }.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checkValues[field.name] ?: field.checked,
                                        onCheckedChange = if (field.readOnly) null else { v -> checkValues[field.name] = v },
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(field.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                                }
                            }
                            PdfFieldType.CHOICE, PdfFieldType.RADIO -> {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(field.label, style = MaterialTheme.typography.labelMedium)
                                    if (field.options.isEmpty()) {
                                        OutlinedTextField(
                                            value = textValues[field.name].orEmpty(),
                                            onValueChange = { textValues[field.name] = it },
                                            enabled = !field.readOnly,
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    } else {
                                        field.options.take(8).forEach { opt ->
                                            val chosen = textValues[field.name] == opt
                                            Row(
                                                Modifier.fillMaxWidth().clickable(enabled = !field.readOnly) { textValues[field.name] = opt },
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                RadioButton(selected = chosen, onClick = if (field.readOnly) null else { { textValues[field.name] = opt } })
                                                Text(opt, style = MaterialTheme.typography.bodySmall)
                                            }
                                        }
                                    }
                                }
                            }
                            else -> {
                                OutlinedTextField(
                                    value = textValues[field.name].orEmpty(),
                                    onValueChange = { textValues[field.name] = it },
                                    label = { Text(if (field.required) "${field.label} *" else field.label) },
                                    enabled = !field.readOnly,
                                    singleLine = !field.multiline,
                                    maxLines = if (field.multiline) 4 else 1,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
                KiteButton(
                    "Save form fields",
                    onClick = { onSave(textValues.toMap(), checkValues.toMap()) },
                    container = PdfRed,
                    content = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                    compact = true,
                )
            }
        }
    }
}

private fun Offset.toNormalized(size: IntSize): PdfPoint = PdfPoint(
    x = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
    y = (y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f),
)
