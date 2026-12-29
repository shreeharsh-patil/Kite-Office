package com.kiteoffice.feature.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.Settings
import com.kiteoffice.core.data.DocumentEntity
import java.io.File
import java.util.Locale

/** A document sitting in the phone's own storage, outside Kite. */
data class PhoneFile(
    val path: String,
    val name: String,
    val extension: String,
    val folder: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
) {
    val title: String get() = name.substringBeforeLast('.')

    /** The old binary Office formats can be listed and shared, but Kite cannot read them. */
    val canOpen: Boolean get() = extension !in PhoneStorage.legacy
    fun file() = File(path)
}

/** Remembers which Kite copy belongs to which phone file, and what both looked like when they last matched. */
data class PhoneLink(val documentId: Long, val phoneModifiedAt: Long, val copyModifiedAt: Long)

data class PhoneLibrary(
    val hasAccess: Boolean = false,
    val scanning: Boolean = false,
    val files: List<PhoneFile> = emptyList(),
    val links: Map<String, PhoneLink> = emptyMap(),
)

/** One row in a combined list: a file on the phone, or a document that lives only in Kite. */
sealed interface LibraryItem {
    val name: String
    val extension: String
    val sizeBytes: Long
    val date: Long
    val key: String

    data class OnPhone(val file: PhoneFile, val copy: DocumentEntity?, val edited: Boolean) : LibraryItem {
        override val name get() = file.title
        override val extension get() = file.extension
        override val sizeBytes get() = file.sizeBytes
        override val date get() = maxOf(file.modifiedAt, if (edited) copy?.modifiedAt ?: 0L else 0L)
        override val key get() = file.path
    }

    data class InKite(val doc: DocumentEntity) : LibraryItem {
        override val name get() = doc.displayName
        override val extension get() = doc.extension.lowercase(Locale.ROOT)
        override val sizeBytes get() = doc.sizeBytes
        override val date get() = doc.modifiedAt
        override val key get() = "kite-${doc.id}"
    }
}

object PhoneStorage {
    val legacy = setOf("doc", "xls", "ppt")
    private val word = setOf("docx", "doc", "odt")
    private val sheet = setOf("xlsx", "xls", "ods", "csv", "tsv")
    private val slides = setOf("pptx", "ppt", "odp")
    private val text = setOf("txt", "md", "markdown", "rtf")
    private val media = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "mp4", "mkv", "3gp", "mp3", "m4a", "aac", "ogg", "opus", "wav", "thumb")
    private val wanted = word + sheet + slides + text + "pdf"

    fun matches(extension: String, filter: FileFilter): Boolean = when (filter) {
        FileFilter.ALL, FileFilter.STARRED -> true
        FileFilter.WORD -> extension in word
        FileFilter.SHEET -> extension in sheet
        FileFilter.SLIDES -> extension in slides
        FileFilter.PDF -> extension == "pdf"
        FileFilter.TXT -> extension in text
        FileFilter.OTHER -> extension !in wanted
    }

    fun hasAccess(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager()
        else context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    /** Settings page for the all-files switch; null on older versions, which use a normal permission prompt. */
    fun accessIntents(context: Context): List<Intent> =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) emptyList()
        else listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
        )

    fun roots(context: Context): List<File> {
        val volumes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.getSystemService(StorageManager::class.java)?.storageVolumes?.mapNotNull { it.directory }.orEmpty()
        } else {
            emptyList()
        }
        @Suppress("DEPRECATION")
        return (volumes + Environment.getExternalStorageDirectory()).distinctBy { it.absolutePath }.filter { it.isDirectory }
    }

    /**
     * Walks [roots] for documents. Hidden folders and other apps' private data are skipped, but Android/media is
     * searched because that is where WhatsApp and similar apps keep received documents.
     */
    fun scan(roots: List<File>, onProgress: (List<PhoneFile>) -> Unit = {}, isActive: () -> Boolean = { true }): List<PhoneFile> {
        val found = ArrayList<PhoneFile>()
        val queue = ArrayDeque<Pair<File, Int>>()
        roots.forEach { queue += it to 0 }
        var reported = System.nanoTime()
        while (queue.isNotEmpty() && isActive()) {
            val (dir, depth) = queue.removeFirst()
            val children = runCatching { dir.listFiles() }.getOrNull() ?: continue
            for (child in children) {
                val name = child.name
                if (name.startsWith(".")) continue
                // Reading the extension first avoids a disk check for the thousands of photos on a typical phone.
                val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
                if (ext in wanted && child.isFile) {
                    val size = child.length()
                    if (size > 0L) found += PhoneFile(child.absolutePath, name, ext, dir.name, size, child.lastModified())
                } else if (depth < 14 && ext !in media && child.isDirectory) {
                    if (dir.name == "Android" && (name == "data" || name == "obb")) continue
                    queue += child to depth + 1
                }
            }
            if (System.nanoTime() - reported > 600_000_000L) {
                reported = System.nanoTime()
                onProgress(found.sortedByDescending { it.modifiedAt })
            }
        }
        return found.sortedByDescending { it.modifiedAt }
    }

    /** Phone files plus documents that exist only in Kite, without listing a phone file and its copy twice. */
    fun combine(library: PhoneLibrary, docs: List<DocumentEntity>): List<LibraryItem> {
        val byId = docs.associateBy { it.id }
        val paired = HashSet<Long>()
        val phone = library.files.map { f ->
            val link = library.links[f.path]
            val copy = link?.let { byId[it.documentId] }
            if (copy != null) paired += copy.id
            LibraryItem.OnPhone(f, copy, edited = copy != null && copy.modifiedAt > link.copyModifiedAt + 1000)
        }
        return (phone + docs.filter { it.id !in paired }.map { LibraryItem.InKite(it) }).sortedByDescending { it.date }
    }
}
