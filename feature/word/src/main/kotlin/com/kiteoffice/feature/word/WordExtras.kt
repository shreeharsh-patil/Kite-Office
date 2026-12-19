package com.kiteoffice.feature.word

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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

/** Reads the document out with the phone's own voice. */
internal class ReadAloud(private val context: Context) {
    var speaking by mutableStateOf(false)
        private set
    private var voice: TextToSpeech? = null

    fun start(texts: List<String>, onProblem: () -> Unit) {
        val lines = texts.flatMap { it.chunked(TextToSpeech.getMaxSpeechInputLength() - 1) }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return
        speaking = true
        fun say(tts: TextToSpeech) {
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) = Unit
                override fun onDone(id: String?) { if (id == "${lines.lastIndex}") speaking = false }
                @Deprecated("Deprecated in Java") override fun onError(id: String?) { speaking = false }
            })
            lines.forEachIndexed { i, line -> tts.speak(line, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "$i") }
        }
        val ready = voice
        if (ready != null) say(ready) else voice = TextToSpeech(context.applicationContext) { status ->
            val tts = voice
            if (status == TextToSpeech.SUCCESS && tts != null) say(tts) else { speaking = false; voice = null; onProblem() }
        }
    }

    fun stop() { voice?.stop(); speaking = false }
    fun close() { voice?.shutdown(); voice = null; speaking = false }
}

@Composable
internal fun ReadAloudRow(state: WordEditorState, reader: ReadAloud) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        KiteButton(if (reader.speaking) "Stop reading" else "Read aloud", {
            if (reader.speaking) reader.stop() else {
                val blocks = state.document.blocks
                val from = blocks.indexOfFirst { it.id == state.selectedBlockId }.coerceAtLeast(0)
                reader.start(blocks.drop(from).filterNot(state::isPageBreak).map { it.note ?: it.text }) { state.message = "No reading voice is set up on this phone" }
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
