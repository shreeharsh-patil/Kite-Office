package com.kiteoffice.core.design

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/** Links found in documents. Only web, mail and phone links are followed, since a document is not to be trusted. */
object Links {
    private val pattern = Regex("""(?i)\b(?:https?://|www\.|mailto:|tel:)[^\s<>"']+|\b[\w.+-]+@[\w-]+(?:\.[\w-]+)+""")

    /** Where the links are in [text], each with the address to open. */
    fun find(text: String): List<Pair<IntRange, String>> = pattern.findAll(text).mapNotNull { m ->
        val found = m.value.trimEnd('.', ',', ';', ':', ')', ']', '!', '?')
        address(found)?.let { (m.range.first until m.range.first + found.length) to it }
    }.toList()

    fun address(raw: String): String? {
        val text = raw.trim()
        val lower = text.lowercase()
        return when {
            lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("mailto:") || lower.startsWith("tel:") -> text
            lower.startsWith("www.") -> "https://$text"
            Regex("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+").matches(text) -> "mailto:$text"
            else -> null
        }
    }

    fun open(context: Context, url: String) {
        val address = address(url) ?: return
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No app on this phone opens that link", Toast.LENGTH_SHORT).show()
        }
    }
}

/** Shows where a link goes before leaving Kite. */
@Composable
fun LinkDialog(url: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open this link?") },
        text = { Text(url) },
        confirmButton = { TextButton({ onDismiss(); Links.open(context, url) }) { Text("Open") } },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}
