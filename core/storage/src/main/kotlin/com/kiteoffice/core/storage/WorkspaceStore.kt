package com.kiteoffice.core.storage

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.kiteoffice.core.common.TextFormats
import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.Limits
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList

data class ImportedFile(val fileName: String, val displayName: String, val extension: String, val bytes: ByteArray)

data class FileFingerprint(val sha256: String, val sizeBytes: Long, val modifiedAt: Long)

data class StorageConflict(val expected: FileFingerprint, val actual: FileFingerprint)

data class StorageStats(val documentCount: Int, val workspaceBytes: Long, val recoveryBytes: Long, val exportCacheBytes: Long)

/**
 * Process-wide trim callback registry so Application.onTrimMemory can evict bounded bitmap/engine
 * caches without introducing circular module dependencies.
 */
object MemoryTrimRegistry {
    private val listeners = CopyOnWriteArrayList<(Int) -> Unit>()

    fun register(listener: (Int) -> Unit): () -> Unit {
        listeners.add(listener)
        return { listeners.remove(listener) }
    }

    fun dispatch(level: Int) {
        for (listener in listeners) {
            runCatching { listener(level) }
        }
    }
}

/**
 * Owns files in the app's private workspace. Reads from SAF providers are bounded and never trusted.
 * Saves use a same-directory temporary file, fsync and atomic rename so an interrupted write cannot
 * replace the last known-good original.
 */
class WorkspaceStore(private val context: Context) {
    private val workspace = File(context.filesDir, "workspace").apply { mkdirs() }
    private val recovery = File(context.filesDir, "recovery").apply { mkdirs() }
    private val exports = File(context.cacheDir, "exports").apply { mkdirs() }

    fun workspaceDir(): File = workspace

    fun fileFor(fileName: String): File {
        val safe = TextFormats.safeFileName(fileName)
        val file = File(workspace, safe)
        if (file.parentFile?.canonicalPath != workspace.canonicalPath) throw DocumentException("Invalid file path")
        return file
    }

    fun exists(fileName: String): Boolean = fileFor(fileName).isFile

    suspend fun listFiles(): List<File> = withContext(Dispatchers.IO) {
        workspace.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    suspend fun read(fileName: String): ByteArray = withContext(Dispatchers.IO) {
        val file = fileFor(fileName)
        if (!file.isFile) throw DocumentException("File not found: $fileName")
        if (file.length() > Limits.MAX_DOCUMENT_BYTES) {
            throw DocumentException("File is larger than ${Limits.MAX_DOCUMENT_BYTES / (1024 * 1024)} MB")
        }
        file.readBytes()
    }

    suspend fun writeAtomic(fileName: String, bytes: ByteArray): File = withContext(Dispatchers.IO) {
        if (bytes.size > Limits.MAX_DOCUMENT_BYTES) throw DocumentException("Document exceeds the 64 MB safety limit")
        val target = fileFor(fileName)
        val temp = File(workspace, ".${target.name}.tmp")
        try {
            FileOutputStream(temp).use { out ->
                out.write(bytes)
                out.flush()
                out.fd.sync()
            }
            if (target.isFile) target.copyTo(File(recovery, "backup-${target.name}"), overwrite = true)
            replaceAtomically(temp, target)
            target
        } catch (e: Exception) {
            temp.delete()
            if (e is DocumentException) throw e
            throw DocumentException("Could not save ${target.name}", e)
        }
    }

    suspend fun writeAtomicIfUnchanged(
        fileName: String,
        bytes: ByteArray,
        expected: FileFingerprint?,
    ): File = withContext(Dispatchers.IO) {
        if (expected != null) {
            val conflict = detectConflict(fileName, expected)
            if (conflict != null) {
                throw DocumentException("The file changed on disk since it was opened")
            }
        }
        writeAtomic(fileName, bytes)
    }

    fun fingerprint(fileName: String): FileFingerprint? = fingerprintOf(fileFor(fileName))

    fun fingerprintOf(file: File): FileFingerprint? {
        if (!file.isFile || file.length() > Limits.MAX_DOCUMENT_BYTES) return null
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                digest.update(buf, 0, read)
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        return FileFingerprint(sha256 = hex, sizeBytes = file.length(), modifiedAt = file.lastModified())
    }

    fun detectConflict(fileName: String, expected: FileFingerprint): StorageConflict? {
        val actual = fingerprint(fileName) ?: return null
        if (actual.sha256 == expected.sha256 && actual.sizeBytes == expected.sizeBytes) return null
        return StorageConflict(expected = expected, actual = actual)
    }

    suspend fun uniqueFileName(displayName: String, extension: String): String {
        val ext = extension.lowercase().trimStart('.')
        val rawTitle = if (ext.isNotBlank() && displayName.endsWith(".$ext", ignoreCase = true)) {
            displayName.dropLast(ext.length + 1)
        } else {
            displayName
        }
        val safeBase = TextFormats.safeFileName(rawTitle)
        var candidate = if (ext.isNotBlank()) "$safeBase.$ext" else safeBase
        var index = 2
        while (exists(candidate)) {
            candidate = if (ext.isNotBlank()) "$safeBase $index.$ext" else "$safeBase $index"
            index++
        }
        return candidate
    }

    suspend fun importFromUri(uri: Uri): ImportedFile = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var name = "Imported"
        var size = -1L
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) name = cursor.getString(nameIndex) ?: name
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) size = cursor.getLong(sizeIndex)
                }
            }
        } catch (e: SecurityException) {
            throw DocumentException("Permission denied while reading the selected file", e)
        } catch (e: IllegalArgumentException) {
            throw DocumentException("Invalid file link", e)
        }
        if (size > Limits.MAX_DOCUMENT_BYTES) throw DocumentException("This file is larger than 64 MB")
        val bytes = try {
            resolver.openInputStream(uri)?.use { readBounded(it) }
                ?: throw DocumentException("The provider did not return file data")
        } catch (e: SecurityException) {
            throw DocumentException("Permission denied while opening the selected file", e)
        } catch (e: DocumentException) {
            throw e
        } catch (e: Exception) {
            throw DocumentException("Could not read the selected file", e)
        }
        val safe = TextFormats.safeFileName(name, "Imported")
        val ext = TextFormats.extension(safe).ifBlank { extensionFromMime(resolver, uri) }
        val finalName = if (ext.isNotBlank() && !safe.endsWith(".$ext", true)) "$safe.$ext" else safe
        ImportedFile(finalName, TextFormats.title(finalName), ext, bytes)
    }

    /** Bounded streaming copy from SAF URI directly into the app workspace. */
    suspend fun copyUriToFile(uri: Uri, targetFileName: String): File = withContext(Dispatchers.IO) {
        val target = fileFor(targetFileName)
        val temp = File(workspace, ".${target.name}.tmp")
        try {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw DocumentException("The provider did not return file data")
            input.use { src ->
                FileOutputStream(temp).use { out ->
                    copyBounded(src, out)
                    out.flush()
                    out.fd.sync()
                }
            }
            if (target.isFile) target.copyTo(File(recovery, "backup-${target.name}"), overwrite = true)
            replaceAtomically(temp, target)
            target
        } catch (e: Exception) {
            temp.delete()
            if (e is DocumentException) throw e
            throw DocumentException("Could not import ${target.name}", e)
        }
    }

    /** Export through SAF. Returns true when the target was written. */
    suspend fun exportToUri(uri: Uri, bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
        if (bytes.size > Limits.MAX_DOCUMENT_BYTES) throw DocumentException("Document exceeds the 64 MB safety limit")
        val out: OutputStream = context.contentResolver.openOutputStream(uri, "wt") ?: return@withContext false
        out.use {
            it.write(bytes)
            it.flush()
        }
        true
    }

    /** Bounded streaming export from workspace file through SAF. */
    suspend fun exportFileToUri(fileName: String, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val source = fileFor(fileName)
        if (!source.isFile) throw DocumentException("File not found: $fileName")
        if (source.length() > Limits.MAX_DOCUMENT_BYTES) throw DocumentException("File exceeds the 64 MB safety limit")
        val out = context.contentResolver.openOutputStream(uri, "wt") ?: return@withContext false
        FileInputStream(source).use { input ->
            out.use { output ->
                copyBounded(input, output)
                output.flush()
            }
        }
        true
    }

    suspend fun copy(sourceFileName: String, destinationDisplayName: String? = null): String = withContext(Dispatchers.IO) {
        val source = fileFor(sourceFileName)
        if (!source.isFile) throw DocumentException("File not found: $sourceFileName")
        if (source.length() > Limits.MAX_DOCUMENT_BYTES) throw DocumentException("File exceeds the 64 MB safety limit")
        val ext = TextFormats.extension(source.name)
        val base = destinationDisplayName?.takeIf { it.isNotBlank() } ?: "${TextFormats.title(source.name)} Copy"
        val destName = uniqueFileName(base, ext)
        val target = fileFor(destName)
        val temp = File(workspace, ".${target.name}.tmp")
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(temp).use { out ->
                    copyBounded(input, out)
                    out.flush()
                    out.fd.sync()
                }
            }
            replaceAtomically(temp, target)
            destName
        } catch (e: Exception) {
            temp.delete()
            if (e is DocumentException) throw e
            throw DocumentException("Could not copy ${source.name}", e)
        }
    }

    suspend fun move(oldFileName: String, newFileName: String): String = rename(oldFileName, newFileName)

    suspend fun delete(fileName: String): Boolean = withContext(Dispatchers.IO) {
        val file = fileFor(fileName)
        draftFile(fileName).delete()
        draftMeta(fileName).delete()
        File(recovery, "backup-${file.name}").delete()
        if (file.isFile) file.delete() else true
    }

    suspend fun rename(oldFileName: String, newFileName: String): String = withContext(Dispatchers.IO) {
        val old = fileFor(oldFileName)
        val freshName = uniqueFileName(
            TextFormats.title(newFileName),
            TextFormats.extension(newFileName).ifBlank { TextFormats.extension(oldFileName) },
        )
        val target = fileFor(freshName)
        if (old.isFile && !old.renameTo(target)) throw DocumentException("Could not rename the file")
        val oldDraft = draftFile(oldFileName)
        val oldMeta = draftMeta(oldFileName)
        if (oldDraft.isFile) oldDraft.renameTo(draftFile(freshName))
        if (oldMeta.isFile) oldMeta.renameTo(draftMeta(freshName))
        val oldBackup = File(recovery, "backup-${old.name}")
        if (oldBackup.isFile) oldBackup.renameTo(File(recovery, "backup-${target.name}"))
        freshName
    }

    /** Creates a safe export copy inside cacheDir/exports for FileProvider sharing. */
    suspend fun createExportCopy(source: File, exportName: String): File = withContext(Dispatchers.IO) {
        if (!source.isFile) throw DocumentException("File not found for export")
        if (source.length() > Limits.MAX_DOCUMENT_BYTES) throw DocumentException("File exceeds the 64 MB safety limit")
        val safe = TextFormats.safeFileName(exportName, source.name)
        val dest = File(exports, safe)
        val temp = File(exports, ".${dest.name}.tmp")
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(temp).use { out ->
                    copyBounded(input, out)
                    out.flush()
                }
            }
            replaceAtomically(temp, dest)
            dest
        } catch (e: Exception) {
            temp.delete()
            if (e is DocumentException) throw e
            throw DocumentException("Could not prepare file for sharing", e)
        }
    }

    fun shareUri(file: File, authority: String = "${context.packageName}.files"): Uri {
        val inWorkspace = file.canonicalPath.startsWith(workspace.canonicalPath + File.separator)
        val inExports = file.canonicalPath.startsWith(exports.canonicalPath + File.separator)
        val target = if (inWorkspace || inExports) {
            file
        } else {
            val safe = TextFormats.safeFileName(file.name, "share")
            File(exports, safe).also { dest -> file.copyTo(dest, overwrite = true) }
        }
        return FileProvider.getUriForFile(context, authority, target)
    }

    suspend fun stats(): StorageStats = withContext(Dispatchers.IO) {
        val docs = workspace.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }.orEmpty()
        val rec = recovery.listFiles()?.filter { it.isFile }.orEmpty()
        val exp = exports.listFiles()?.filter { it.isFile }.orEmpty()
        StorageStats(
            documentCount = docs.size,
            workspaceBytes = docs.sumOf { it.length() },
            recoveryBytes = rec.sumOf { it.length() },
            exportCacheBytes = exp.sumOf { it.length() },
        )
    }

    fun cleanupStaleTemps(maxAgeMs: Long = 3_600_000L) {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        listOf(workspace, recovery, exports).forEach { dir ->
            dir.listFiles()?.forEach { file ->
                if (file.isFile && (file.name.endsWith(".tmp") || file.name.endsWith(".fallback")) && file.lastModified() < cutoff) {
                    file.delete()
                }
            }
        }
        exports.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < cutoff) file.delete()
        }
    }

    suspend fun clearExportCache() = withContext(Dispatchers.IO) {
        exports.listFiles()?.forEach { if (it.isFile) it.delete() }
    }

    // ---- Recovery -------------------------------------------------------------------------
    private fun draftFile(fileName: String) = File(recovery, "${TextFormats.safeFileName(fileName)}.draft")
    private fun draftMeta(fileName: String) = File(recovery, "${TextFormats.safeFileName(fileName)}.draft.meta")

    fun hasDraft(fileName: String): Boolean = draftFile(fileName).let { it.isFile && it.length() > 0 }

    fun listDraftFileNames(): List<String> =
        recovery.listFiles()?.filter { it.isFile && it.name.endsWith(".draft") }?.map { it.name.removeSuffix(".draft") }.orEmpty()

    suspend fun saveDraft(fileName: String, bytes: ByteArray, at: Long = System.currentTimeMillis()) = withContext(Dispatchers.IO) {
        if (bytes.size > Limits.MAX_DOCUMENT_BYTES) throw DocumentException("Draft exceeds the 64 MB safety limit")
        writeSmallAtomic(draftFile(fileName), bytes)
        writeSmallAtomic(draftMeta(fileName), at.toString().toByteArray(StandardCharsets.UTF_8))
    }

    suspend fun loadDraft(fileName: String): ByteArray? = withContext(Dispatchers.IO) {
        val file = draftFile(fileName)
        if (file.isFile && file.length() in 1..Limits.MAX_DOCUMENT_BYTES) file.readBytes() else null
    }

    suspend fun draftTime(fileName: String): Long? = withContext(Dispatchers.IO) {
        draftMeta(fileName).takeIf { it.isFile }?.readText()?.toLongOrNull()
    }

    suspend fun discardDraft(fileName: String) = withContext(Dispatchers.IO) {
        draftFile(fileName).delete()
        draftMeta(fileName).delete()
    }

    suspend fun clearDraft(fileName: String) = discardDraft(fileName)

    suspend fun clearAllRecovery() = withContext(Dispatchers.IO) {
        recovery.listFiles()?.forEach { if (it.isFile) it.delete() }
    }

    private fun replaceAtomically(temp: File, target: File) {
        if (!temp.renameTo(target)) {
            val hadOriginal = target.isFile
            val fallback = File(target.parentFile, ".${target.name}.fallback")
            if (hadOriginal) target.copyTo(fallback, overwrite = true)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                if (hadOriginal && fallback.isFile) fallback.copyTo(target, overwrite = true)
                fallback.delete()
                throw DocumentException("Could not replace ${target.name}")
            }
            fallback.delete()
        }
    }

    private fun writeSmallAtomic(target: File, bytes: ByteArray) {
        val tmp = File(target.parentFile, ".${target.name}.tmp")
        FileOutputStream(tmp).use {
            it.write(bytes)
            it.flush()
            it.fd.sync()
        }
        replaceAtomically(tmp, target)
    }

    private fun readBounded(input: InputStream): ByteArray {
        val buffer = ByteArrayOutputStream()
        copyBounded(input, buffer)
        return buffer.toByteArray()
    }

    private fun copyBounded(input: InputStream, output: OutputStream) {
        val chunk = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(chunk)
            if (read < 0) break
            total += read
            if (total > Limits.MAX_DOCUMENT_BYTES) throw DocumentException("This file is larger than 64 MB")
            output.write(chunk, 0, read)
        }
    }

    private fun extensionFromMime(resolver: ContentResolver, uri: Uri): String {
        val mime = resolver.getType(uri)?.lowercase() ?: return ""
        return when (mime) {
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> "docx"
            "application/vnd.oasis.opendocument.text" -> "odt"
            "application/rtf", "text/rtf" -> "rtf"
            "text/plain" -> "txt"
            "text/markdown", "text/x-markdown" -> "md"
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> "xlsx"
            "application/vnd.oasis.opendocument.spreadsheet" -> "ods"
            "text/csv", "text/comma-separated-values" -> "csv"
            "text/tab-separated-values" -> "tsv"
            "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> "pptx"
            "application/vnd.oasis.opendocument.presentation" -> "odp"
            "application/pdf" -> "pdf"
            "application/msword" -> "doc"
            "application/vnd.ms-excel" -> "xls"
            "application/vnd.ms-powerpoint" -> "ppt"
            else -> ""
        }
    }
}
