package com.kiteoffice.feature.home

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/** Files whose contents are identical byte for byte. The first is the one suggested to keep. */
data class DuplicateGroup(val sha256: String, val sizeBytes: Long, val files: List<File>) {
    val spareBytes: Long get() = sizeBytes * (files.size - 1)
}

object Duplicates {
    private const val EDGE = 64 * 1024

    /** Narrows by size, then by both ends of the file, and only then reads what is left in full. */
    fun find(files: List<File>, isActive: () -> Boolean = { true }, onProgress: (Int, Int) -> Unit = { _, _ -> }): List<DuplicateGroup> {
        val sameSize = files.distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
            .filter { it.isFile && it.length() > 0 }
            .groupBy { it.length() }.values.filter { it.size > 1 }
        val total = sameSize.sumOf { it.size }
        var done = 0
        val groups = ArrayList<DuplicateGroup>()
        for (bySize in sameSize) {
            if (!isActive()) break
            val byEnds = bySize.groupBy { done++; onProgress(done, total); ends(it) }
            for ((key, alike) in byEnds) {
                if (key == null || alike.size < 2) continue
                for ((hash, same) in alike.groupBy { if (isActive()) hashOf(it) else null }) {
                    if (hash != null && same.size > 1) groups += DuplicateGroup(hash, same[0].length(), same.sortedWith(keepFirst))
                }
            }
        }
        return groups.sortedByDescending { it.spareBytes }
    }

    private val copyName = Regex("""(\(\d+\)|[ _-]copy( ?\d+)?)$""", RegexOption.IGNORE_CASE)

    /** Keep the file that does not look like a copy, is outside Download, and is oldest. */
    private val keepFirst = compareBy<File>(
        { copyName.containsMatchIn(it.nameWithoutExtension) },
        { it.parentFile?.name.equals("Download", ignoreCase = true) },
        { it.lastModified() },
        { it.absolutePath.length },
    )

    private fun ends(file: File): String? = runCatching {
        RandomAccessFile(file, "r").use { input ->
            val length = input.length()
            val head = ByteArray(minOf(length, EDGE.toLong()).toInt()).also { input.readFully(it) }
            val digest = MessageDigest.getInstance("SHA-256").apply { update(head) }
            if (length > EDGE) {
                val tail = ByteArray(EDGE)
                input.seek(length - EDGE)
                input.readFully(tail)
                digest.update(tail)
            }
            digest.hex()
        }
    }.getOrNull()

    fun hashOf(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(EDGE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.hex()
    }.getOrNull()

    private fun MessageDigest.hex() = digest().joinToString("") { "%02x".format(it) }

    /**
     * Of the [chosen] files, those that are still safe to remove: each must be unchanged, and a copy that was not
     * chosen must still exist with the same contents.
     */
    fun safeToRemove(groups: List<DuplicateGroup>, chosen: Set<String>): List<File> = groups.flatMap { group ->
        val (going, staying) = group.files.partition { it.absolutePath in chosen }
        if (going.isEmpty() || staying.none { hashOf(it) == group.sha256 }) emptyList()
        else going.filter { hashOf(it) == group.sha256 }
    }
}

/** A file waiting in the bin. */
data class Binned(val stored: File, val originalPath: String, val binnedAt: Long)

/** A hidden folder on the same storage as the files, so moving into it costs no space and survives reinstalling. */
class DuplicateBin(root: File) {
    private val folder = File(root, NAME)
    private val index = File(folder, "index.tsv")

    fun items(): List<Binned> = runCatching {
        index.readLines().mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size != 3) return@mapNotNull null
            val stored = File(folder, parts[0])
            if (!stored.isFile) null else Binned(stored, parts[1], parts[2].toLongOrNull() ?: 0L)
        }
    }.getOrDefault(emptyList())

    fun put(file: File, now: Long = System.currentTimeMillis()): Boolean {
        if (file.absolutePath.any { it == '\t' || it == '\n' || it == '\r' }) return false
        if (!folder.isDirectory && !folder.mkdirs()) return false
        var number = 0
        var stored = File(folder, "$now-$number-${file.name.takeLast(80)}")
        while (stored.exists()) stored = File(folder, "$now-${++number}-${file.name.takeLast(80)}")
        val original = file.absolutePath
        // The index is written first: a line without a file is ignored, but a file without a line would be lost.
        index.appendText("${stored.name}\t$original\t$now\n")
        return file.renameTo(stored)
    }

    /** Puts a file back where it was, under a new name if something else has taken its place. */
    fun restore(item: Binned): File? {
        var target = File(item.originalPath)
        target.parentFile?.mkdirs()
        var number = 1
        while (target.exists()) {
            val original = File(item.originalPath)
            val suffix = if (original.extension.isEmpty()) "" else ".${original.extension}"
            target = File(original.parentFile, "${original.nameWithoutExtension} (restored ${number++})$suffix")
        }
        if (!item.stored.renameTo(target)) return null
        forget(setOf(item.stored.name))
        return target
    }

    fun remove(items: List<Binned>) = forget(items.filter { it.stored.delete() }.map { it.stored.name }.toSet())

    fun removeOlderThan(days: Int, now: Long = System.currentTimeMillis()) =
        remove(items().filter { now - it.binnedAt > days * 86_400_000L })

    private fun forget(names: Set<String>) {
        if (names.isEmpty()) return
        runCatching {
            val kept = index.readLines().filterNot { it.substringBefore('\t') in names }
            index.writeText(kept.joinToString("") { "$it\n" })
        }
    }

    companion object { const val NAME = ".KiteBin" }
}
