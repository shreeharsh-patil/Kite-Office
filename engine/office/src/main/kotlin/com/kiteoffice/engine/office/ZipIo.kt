package com.kiteoffice.engine.office

import com.kiteoffice.core.document.DocumentException
import com.kiteoffice.core.document.Limits
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Bounded ZIP reader/writer. Rejects traversal, duplicates, zip bombs and overlong archives. */
object ZipIo {
    fun read(bytes: ByteArray): Map<String, ByteArray> {
        if (bytes.isEmpty()) throw DocumentException("The document is empty")
        val result = LinkedHashMap<String, ByteArray>()
        var total = 0L
        var count = 0
        try {
            val buffer = ByteArray(16 * 1024)
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    count++
                    if (count > Limits.MAX_ZIP_ENTRIES) throw DocumentException("The archive contains too many entries")
                    val name = entry.name
                    if (!isSafeName(name)) throw DocumentException("Unsafe archive entry: $name")
                    if (name.endsWith("/")) continue
                    if (result.containsKey(name)) throw DocumentException("Duplicate archive entry: $name")
                    if (entry.size > Limits.MAX_ZIP_ENTRY_BYTES) throw DocumentException("Archive entry is too large: $name")
                    val out = ByteArrayOutputStream(if (entry.size in 1L..1_048_576L) entry.size.toInt() else 32 * 1024)
                    var entryTotal = 0L
                    while (true) {
                        val read = zip.read(buffer)
                        if (read < 0) break
                        entryTotal += read
                        total += read
                        if (entryTotal > Limits.MAX_ZIP_ENTRY_BYTES) throw DocumentException("Archive entry expands beyond the safety limit: $name")
                        if (total > Limits.MAX_ZIP_TOTAL_BYTES) throw DocumentException("Archive expands beyond the safety limit")
                        out.write(buffer, 0, read)
                    }
                    result[name] = out.toByteArray()
                }
            }
        } catch (e: DocumentException) {
            throw e
        } catch (e: Exception) {
            throw DocumentException("The document archive is damaged or is not a supported Office file", e)
        }
        if (result.isEmpty()) throw DocumentException("The document archive is empty")
        return result
    }

    fun write(entries: List<Pair<String, ByteArray>>, stored: Set<String> = emptySet()): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, data) in entries) {
                if (!isSafeName(name)) throw DocumentException("Unsafe archive entry")
                val entry = ZipEntry(name)
                if (name in stored) {
                    entry.method = ZipEntry.STORED
                    entry.size = data.size.toLong()
                    entry.compressedSize = data.size.toLong()
                    entry.crc = CRC32().apply { update(data) }.value
                } else {
                    entry.method = ZipEntry.DEFLATED
                }
                zip.putNextEntry(entry)
                zip.write(data)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun isSafeName(name: String): Boolean {
        if (name.isBlank() || name.startsWith("/") || name.contains('\\') || name.indexOf('\u0000') >= 0) return false
        return name.split('/').none { it == ".." || it == "." || it.isEmpty() }
    }
}
