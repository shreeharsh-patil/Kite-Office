package com.kiteoffice.feature.home

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.design.KiteIconButton
import kotlinx.coroutines.launch
import java.io.File

/** Finds identical files on the phone and moves the ones the user ticks into a bin. Nothing is ticked for them. */
@Composable
internal fun DuplicatesScreen(
    hasAccess: Boolean,
    scanning: Boolean,
    fileCount: Int,
    cached: List<DuplicateGroup>?,
    onAllowAccess: () -> Unit,
    find: suspend ((Int, Int) -> Unit) -> List<DuplicateGroup>,
    binItems: suspend () -> List<Binned>,
    moveToBin: suspend (List<DuplicateGroup>, Set<String>) -> String,
    restore: suspend (List<Binned>) -> String,
    emptyBin: suspend (List<Binned>) -> String,
    onView: (File) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var groups by remember { mutableStateOf(cached) }
    var progress by remember { mutableStateOf("Looking for copies…") }
    // Saved, so that opening a file to check it does not lose the ticks.
    var ticks by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val chosen = ticks.toSet()
    fun choose(paths: Set<String>) { ticks = ArrayList(paths) }
    var bin by remember { mutableStateOf(emptyList<Binned>()) }
    val list = rememberLazyListState()
    var message by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var confirmEmpty by remember { mutableStateOf(false) }
    var round by remember { mutableStateOf(0) }

    LaunchedEffect(hasAccess, scanning, fileCount, round) {
        if (!hasAccess || scanning) return@LaunchedEffect
        val result = find { done, total -> progress = "Comparing $done of $total" }
        choose(chosen.intersect(result.flatMapTo(HashSet()) { g -> g.files.map { it.absolutePath } }))
        groups = result
        bin = binItems()
    }
    val run: (suspend () -> String) -> Unit = { work ->
        working = true
        groups = null
        scope.launch {
            message = work()
            working = false
            round++
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val cs = MaterialTheme.colorScheme
        Surface(color = cs.background, modifier = Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KiteIconButton(Icons.Rounded.Close, "Close", onDismiss)
                    Text("Free up space", style = MaterialTheme.typography.titleLarge)
                }
                val found = groups
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list) {
                    message?.let { item { Note(it) } }
                    when {
                        !hasAccess -> item {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Kite needs access to your files to compare them.")
                                Button(onAllowAccess) { Text("Allow access") }
                            }
                        }
                        found == null -> item {
                            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                CircularProgressIndicator()
                                Text(progress)
                            }
                        }
                        found.isEmpty() -> item { Note("No identical documents found.") }
                        else -> {
                            item {
                                Note("${found.size} sets of identical files. ${TextFormats.bytes(found.sumOf { it.spareBytes })} could be freed. Tap a file to open it. Tick the ones you don't need; one of each set always stays.")
                                val extras = found.flatMap { g -> g.files.drop(1).map { it.absolutePath } }.toSet()
                                val all = chosen.size >= extras.size && chosen.isNotEmpty()
                                Row(
                                    Modifier.fillMaxWidth().clickable { choose(if (all) emptySet() else extras) }.padding(start = 20.dp, end = 30.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(if (all) "Clear selection" else "Select all extra copies (${extras.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    Checkbox(checked = all, onCheckedChange = { choose(if (all) emptySet() else extras) })
                                }
                            }
                            found.forEach { group ->
                                item(key = group.sha256) {
                                    Surface(color = cs.surface, shape = MaterialTheme.shapes.large, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth()) {
                                        Column(Modifier.padding(vertical = 6.dp)) {
                                            Text("${group.files.size} copies · ${TextFormats.bytes(group.sizeBytes)} each", style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
                                            group.files.forEachIndexed { index, file ->
                                                val path = file.absolutePath
                                                val ticked = path in chosen
                                                val allowed = ticked || group.files.count { it.absolutePath !in chosen } > 1
                                                FileLine(file, if (index == 0 && !ticked) "Suggested to keep" else null, ticked, allowed, { onView(file) }) {
                                                    choose(if (ticked) chosen - path else chosen + path)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (bin.isNotEmpty()) item {
                        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                            Text("Bin: ${bin.size} files, ${TextFormats.bytes(bin.sumOf { it.stored.length() })}", style = MaterialTheme.typography.titleMedium)
                            Text("Files here still use space. They are removed for good after 30 days, when you next open this screen.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            Row {
                                TextButton({ run { restore(bin) } }, enabled = !working) { Text("Restore all") }
                                TextButton({ confirmEmpty = true }, enabled = !working) { Text("Empty bin", color = cs.error) }
                            }
                        }
                    }
                }
                if (chosen.isNotEmpty() && found != null) {
                    Button(
                        onClick = { run { moveToBin(found, chosen) } },
                        enabled = !working,
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                    ) { Text("Move ${chosen.size} to bin") }
                }
            }
        }
        if (confirmEmpty) AlertDialog(
            onDismissRequest = { confirmEmpty = false },
            title = { Text("Empty the bin?") },
            text = { Text("${bin.size} files are deleted for good. This cannot be undone.") },
            confirmButton = { TextButton({ confirmEmpty = false; run { emptyBin(bin) } }) { Text("Delete", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ confirmEmpty = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp))

@Composable
private fun FileLine(file: File, tag: String?, ticked: Boolean, allowed: Boolean, onView: () -> Unit, onToggle: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clickable(onClick = onView).padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(file.name, style = MaterialTheme.typography.bodyLarge)
            val date = java.text.DateFormat.getDateInstance().format(java.util.Date(file.lastModified()))
            Text("${file.parentFile?.path?.removePrefix("/storage/emulated/0/")} · $date", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            if (tag != null) Text(tag, style = MaterialTheme.typography.labelSmall, color = cs.primary)
        }
        Checkbox(checked = ticked, onCheckedChange = { onToggle() }, enabled = allowed)
    }
}
