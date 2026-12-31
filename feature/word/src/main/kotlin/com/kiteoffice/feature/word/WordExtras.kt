package com.kiteoffice.feature.word

import kotlinx.coroutines.launch
import com.kiteoffice.core.design.ReadAloud
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.unit.dp
import com.kiteoffice.core.design.KiteButton

@Composable
internal fun ReadAloudRow(state: WordEditorState, reader: ReadAloud) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KiteButton(if (reader.speaking) "Stop reading" else "Read aloud", {
            if (reader.speaking) reader.stop() else {
                val blocks = state.document.blocks
                val from = blocks.indexOfFirst { it.id == state.selectedBlockId }.coerceAtLeast(0)
                val text = blocks.drop(from).filterNot(state::isPageBreak).joinToString("\n") { it.note ?: it.text }
                state.scope.launch { if (reader.say(text) == ReadAloud.End.NO_VOICE) state.message = "No reading voice is set up on this phone" }
            }
        }, compact = true)
        Text("Starts at the selected paragraph", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun WordLinkDialog(current: String, onSave: (String?) -> Unit, onDismiss: () -> Unit) {
    var address by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link") },
        text = { OutlinedTextField(address, { address = it }, singleLine = true, placeholder = { Text("Web or email address") }) },
        confirmButton = { TextButton({ onSave(address); onDismiss() }, enabled = address.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton({ if (current.isNotEmpty()) onSave(null); onDismiss() }) { Text(if (current.isEmpty()) "Cancel" else "Remove link") } },
    )
}
