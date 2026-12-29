package com.kiteoffice.feature.home

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import com.kiteoffice.core.design.KiteButton
import com.kiteoffice.core.design.KiteIconButton
import com.kiteoffice.core.design.KiteListGroup
import com.kiteoffice.core.design.KiteListRow
import com.kiteoffice.core.design.KiteFileTile
import com.kiteoffice.core.design.KiteSegmented
import com.kiteoffice.engine.pdf.ScanLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/**
 * Opens Google's document scanner, which finds page edges, crops, straightens and removes shadows on the phone.
 * If it is not available, [onUnavailable] runs so the plain camera can take over.
 */
@Composable
internal fun rememberDocumentScanner(onPages: (List<Uri>) -> Unit, onUnavailable: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val pages = GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages.orEmpty().map { it.imageUri }
            if (pages.isNotEmpty()) onPages(pages)
        }
    }
    return remember(context) {
        {
            val activity = context.activity()
            if (activity == null) onUnavailable() else {
                val options = GmsDocumentScannerOptions.Builder()
                    .setGalleryImportAllowed(true)
                    .setPageLimit(50)
                    .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
                    .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                    .build()
                runCatching {
                    GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
                        .addOnSuccessListener { sender -> runCatching { launcher.launch(IntentSenderRequest.Builder(sender).build()) }.onFailure { onUnavailable() } }
                        .addOnFailureListener { onUnavailable() }
                }.onFailure { onUnavailable() }
            }
        }
    }
}

internal enum class ScanOutput { SEARCHABLE_PDF, PICTURE_PDF, WORD, IMAGES }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ScanScreen(
    pages: List<ScanPage>,
    session: ScanSession,
    onAddFromCamera: () -> Unit,
    onAddFromPhotos: () -> Unit,
    onSave: (String, ScanOutput) -> Unit,
    onCopyText: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { pages.size }
    var name by rememberSaveable { mutableStateOf(SimpleDateFormat("'Scan' d MMM HH.mm", Locale.getDefault()).format(Date())) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var showText by remember { mutableStateOf(false) }
    var showLooks by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    var showAdd by remember { mutableStateOf(false) }
    val current = pages.getOrNull(pager.currentPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))) ?: return

    var known by remember { mutableStateOf(pages.size) }
    LaunchedEffect(pages.size) {
        if (pages.size > known) pager.animateScrollToPage(pages.lastIndex)
        known = pages.size
    }
    BackHandler { confirmDiscard = true }

    Column(Modifier.fillMaxSize().background(cs.background).clickable(enabled = false) {}.statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            KiteIconButton(Icons.Rounded.Close, "Discard scan", { confirmDiscard = true })
            BasicTextField(
                value = name,
                onValueChange = { name = it.take(80) },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = cs.onBackground),
                cursorBrush = SolidColor(cs.onBackground),
                modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
            )
            KiteButton("Save", { showSave = true }, compact = true)
            Spacer(Modifier.width(8.dp))
        }

        HorizontalPager(
            state = pager,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 30.dp),
            pageSpacing = 14.dp,
            key = { pages.getOrNull(it)?.id ?: it },
        ) { index ->
            val page = pages.getOrNull(index) ?: return@HorizontalPager
            Box(Modifier.fillMaxSize().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                PagePicture(page, 1400, Modifier.clip(RoundedCornerShape(6.dp)).border(BorderStroke(1.dp, cs.outlineVariant), RoundedCornerShape(6.dp)))
            }
        }

        Text(
            text = buildString {
                append("Page ${pager.currentPage + 1} of ${pages.size}")
                append(if (current.reading) "  ·  Reading text…" else if (current.ocr?.isEmpty != false) "  ·  No text found" else "  ·  Text recognised")
            },
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        )

        LazyRow(contentPadding = PaddingValues(horizontal = PageGutter), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
            itemsIndexed(pages, key = { _, p -> p.id }) { index, page ->
                val selected = index == pager.currentPage
                Box(
                    Modifier.animateItem().size(width = 52.dp, height = 66.dp).clip(RoundedCornerShape(8.dp))
                        .border(BorderStroke(if (selected) 2.dp else 1.dp, if (selected) cs.onBackground else cs.outlineVariant), RoundedCornerShape(8.dp))
                        .clickable { scope.launch { pager.animateScrollToPage(index) } },
                ) { PagePicture(page, 160, Modifier.fillMaxSize(), ContentScale.Crop) }
            }
        }

        Surface(color = cs.surface, shape = RoundedCornerShape(26.dp), border = BorderStroke(1.dp, cs.outlineVariant), modifier = Modifier.padding(horizontal = 12.dp).padding(bottom = 10.dp).fillMaxWidth()) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 8.dp)) {
                ScanAction(Icons.Outlined.AddAPhoto, "Add") { showAdd = true }
                ScanAction(Icons.Outlined.Tune, "Look") { showLooks = true }
                ScanAction(Icons.Outlined.RotateRight, "Rotate") { session.rotate(current.id) }
                ScanAction(Icons.Outlined.TextFields, "Text", enabled = !current.reading) { showText = true }
                ScanAction(Icons.Rounded.ChevronLeft, "Earlier", enabled = pager.currentPage > 0) {
                    session.move(current.id, -1); scope.launch { pager.animateScrollToPage(pager.currentPage - 1) }
                }
                ScanAction(Icons.Rounded.ChevronRight, "Later", enabled = pager.currentPage < pages.lastIndex) {
                    session.move(current.id, 1); scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                }
                ScanAction(Icons.Outlined.Delete, "Delete") { if (pages.size == 1) confirmDiscard = true else session.remove(current.id) }
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this scan?") },
            text = { Text(if (pages.size == 1) "The page has not been saved." else "The ${pages.size} pages have not been saved.") },
            confirmButton = { TextButton({ confirmDiscard = false; session.clear() }) { Text("Discard", color = cs.error) } },
            dismissButton = { TextButton({ confirmDiscard = false }) { Text("Keep") } },
        )
    }
    if (showAdd) {
        ModalBottomSheet(onDismissRequest = { showAdd = false }, containerColor = cs.surface) {
            KiteListGroup(Modifier.padding(horizontal = PageGutter).padding(bottom = 28.dp)) {
                KiteListRow("Scan another page", { showAdd = false; onAddFromCamera() }, leading = { Icon(Icons.Outlined.AddAPhoto, null, Modifier.size(22.dp)) })
                KiteListRow("Choose from photos", { showAdd = false; onAddFromPhotos() }, leading = { Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(22.dp)) })
            }
        }
    }
    if (showLooks) {
        ModalBottomSheet(onDismissRequest = { showLooks = false }, containerColor = cs.surface) {
            Column(Modifier.padding(horizontal = PageGutter).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Page look", style = MaterialTheme.typography.headlineSmall)
                KiteSegmented(ScanLook.entries.map { if (it == ScanLook.INK) "B&W" else it.label }, current.look.ordinal, { session.setLook(current.id, ScanLook.entries[it], everyPage = false) }, Modifier.fillMaxWidth(), height = 46.dp)
                Text("Clean whitens the paper and removes shadows but keeps colour.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                if (pages.size > 1) KiteButton("Use on every page", { session.setLook(current.id, current.look, everyPage = true); showLooks = false }, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    if (showText) {
        ModalBottomSheet(onDismissRequest = { showText = false }, containerColor = cs.surface) {
            Column(Modifier.padding(horizontal = PageGutter).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Text on this page", style = MaterialTheme.typography.headlineSmall)
                val text = current.ocr?.text.orEmpty()
                if (text.isBlank()) {
                    Text("No text was found. Recognition works for English and other languages in the Latin alphabet.", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                } else {
                    SelectionContainer(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) { Text(text, style = MaterialTheme.typography.bodyMedium) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        KiteButton("Copy page", { onCopyText(text); showText = false }, icon = Icons.Outlined.ContentCopy, compact = true)
                        if (pages.size > 1) KiteButton("Copy all pages", { onCopyText(pages.mapNotNull { it.ocr?.text }.filter { it.isNotBlank() }.joinToString("\n\n")); showText = false }, compact = true, container = cs.surfaceVariant)
                    }
                }
            }
        }
    }
    if (showSave) {
        ModalBottomSheet(onDismissRequest = { showSave = false }, containerColor = cs.surface) {
            Column(Modifier.padding(horizontal = PageGutter).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Save as", style = MaterialTheme.typography.headlineSmall)
                val save: (ScanOutput) -> Unit = { showSave = false; onSave(name.ifBlank { "Scan" }, it) }
                KiteListGroup {
                    KiteListRow("PDF with searchable text", { save(ScanOutput.SEARCHABLE_PDF) }, subtitle = "Looks like the page; you can search and copy the words", leading = { KiteFileTile("pdf", size = 36.dp) })
                    KiteListRow("PDF, pictures only", { save(ScanOutput.PICTURE_PDF) }, subtitle = "No recognised text inside", leading = { KiteFileTile("pdf", size = 36.dp) })
                    KiteListRow("Word document", { save(ScanOutput.WORD) }, subtitle = "The recognised text, ready to edit", leading = { KiteFileTile("docx", size = 36.dp) })
                    KiteListRow("Pictures", { save(ScanOutput.IMAGES) }, subtitle = "Share each page as a JPG", leading = { Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(24.dp)) })
                }
            }
        }
    }
}

@Composable
private fun ScanAction(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    val tint = MaterialTheme.colorScheme.onSurface.copy(alpha = if (enabled) 1f else 0.35f)
    Column(
        Modifier.clip(RoundedCornerShape(18.dp)).clickable(enabled = enabled, onClick = onClick).width(66.dp).padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
    }
}

@Composable
private fun PagePicture(page: ScanPage, maxSide: Int, modifier: Modifier, scale: ContentScale = ContentScale.Fit) {
    val image by produceState<ImageBitmap?>(null, page.shown, maxSide) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(page.shown.path, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
                BitmapFactory.decodeFile(page.shown.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
    }
    val shown = image
    if (shown != null) Image(shown, "Scanned page", modifier, contentScale = scale)
    else Box(modifier.size(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp).clip(CircleShape), strokeWidth = 2.dp) }
}
