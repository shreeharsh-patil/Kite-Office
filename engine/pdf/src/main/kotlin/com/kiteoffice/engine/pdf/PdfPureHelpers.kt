package com.kiteoffice.engine.pdf

import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Parses 1-based user page range specs (e.g. "1-3, 5, 7-9") into 0-based page indices.
 */
object PageRangeParser {
    fun parse(spec: String, pageCount: Int): List<Int> {
        if (pageCount <= 0) throw PdfException.InvalidPageRange("Document has no pages.")
        val trimmed = spec.trim()
        if (trimmed.isEmpty()) throw PdfException.InvalidPageRange("Enter at least one page or range (for example 1-3, 5).")
        val result = ArrayList<Int>()
        val seen = HashSet<Int>()
        for (rawToken in trimmed.split(',')) {
            val token = rawToken.trim()
            if (token.isEmpty()) continue
            if (token.contains('-')) {
                val parts = token.split('-')
                if (parts.size != 2) throw PdfException.InvalidPageRange("Invalid range \"$token\".")
                val start = parts[0].trim().toIntOrNull()
                    ?: throw PdfException.InvalidPageRange("Invalid page number in \"$token\".")
                val end = parts[1].trim().toIntOrNull()
                    ?: throw PdfException.InvalidPageRange("Invalid page number in \"$token\".")
                if (start < 1 || end < 1 || start > pageCount || end > pageCount) {
                    throw PdfException.InvalidPageRange("Range \"$token\" is outside pages 1-$pageCount.")
                }
                val step = if (start <= end) 1 else -1
                var p = start
                while (true) {
                    val idx = p - 1
                    if (seen.add(idx)) result.add(idx)
                    if (p == end) break
                    p += step
                }
            } else {
                val page = token.toIntOrNull()
                    ?: throw PdfException.InvalidPageRange("Invalid page number \"$token\".")
                if (page < 1 || page > pageCount) {
                    throw PdfException.InvalidPageRange("Page $page is outside pages 1-$pageCount.")
                }
                val idx = page - 1
                if (seen.add(idx)) result.add(idx)
            }
        }
        if (result.isEmpty()) throw PdfException.InvalidPageRange("No valid pages found in \"$spec\".")
        return result
    }

    /** Parses semicolon-separated range groups for splitting, e.g. "1-2; 3-5; 6". */
    fun parseGroups(spec: String, pageCount: Int): List<List<Int>> {
        if (pageCount <= 0) throw PdfException.InvalidPageRange("Document has no pages.")
        val groups = spec.split(';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { parse(it, pageCount) }
        if (groups.isEmpty()) {
            throw PdfException.InvalidPageRange("Enter range groups separated by semicolons (for example 1-2; 3-4).")
        }
        return groups
    }
}

/**
 * Pure-JVM case-insensitive search snippet builder for extracted page text.
 */
object PdfSearchHelper {
    fun findHits(
        pageIndex: Int,
        pageText: String,
        query: String,
        contextChars: Int = 36,
    ): List<PdfSearchHit> {
        val needle = query.trim()
        if (needle.isEmpty() || pageText.isEmpty()) return emptyList()
        val normalized = pageText.replace(Regex("\\s+"), " ").trim()
        if (normalized.isEmpty()) return emptyList()

        val lowerText = normalized.lowercase()
        val lowerNeedle = needle.lowercase()
        val matches = ArrayList<Int>()
        var cursor = 0
        while (cursor <= lowerText.length - lowerNeedle.length) {
            val idx = lowerText.indexOf(lowerNeedle, startIndex = cursor)
            if (idx < 0) break
            matches.add(idx)
            cursor = idx + max(1, lowerNeedle.length)
        }
        if (matches.isEmpty()) return emptyList()

        val totalOnPage = matches.size
        return matches.map { matchPos ->
            val rawStart = (matchPos - contextChars).coerceAtLeast(0)
            val rawEnd = (matchPos + lowerNeedle.length + contextChars).coerceAtMost(normalized.length)
            val prefix = if (rawStart > 0) "…" else ""
            val suffix = if (rawEnd < normalized.length) "…" else ""
            val snippetBody = normalized.substring(rawStart, rawEnd)
            val snippet = prefix + snippetBody + suffix
            val matchStartInSnippet = prefix.length + (matchPos - rawStart)
            PdfSearchHit(
                pageIndex = pageIndex,
                snippet = snippet,
                matchCount = totalOnPage,
                matchStartInSnippet = matchStartInSnippet,
                matchLength = lowerNeedle.length,
            )
        }
    }
}

/**
 * Pure-JVM bitmap cache sizing, key formatting, render clamping, and trimMemory policy.
 * Android ComponentCallbacks2 integer constants are mirrored here to stay unit-testable without Robolectric.
 */
object PdfCacheBudget {
    const val MIN_CACHE_BYTES: Int = 8 * 1024 * 1024
    const val MAX_CACHE_BYTES: Int = 48 * 1024 * 1024
    const val DEFAULT_MAX_EDGE_PX: Int = 2400

    // Mirror android.content.ComponentCallbacks2 constants.
    const val TRIM_MEMORY_UI_HIDDEN: Int = 20
    const val TRIM_MEMORY_RUNNING_MODERATE: Int = 5
    const val TRIM_MEMORY_RUNNING_LOW: Int = 10
    const val TRIM_MEMORY_RUNNING_CRITICAL: Int = 15
    const val TRIM_MEMORY_BACKGROUND: Int = 40
    const val TRIM_MEMORY_MODERATE: Int = 60
    const val TRIM_MEMORY_COMPLETE: Int = 80

    fun computeMaxBytes(maxHeapBytes: Long): Int {
        if (maxHeapBytes <= 0L) return MIN_CACHE_BYTES
        val eighth = (maxHeapBytes / 8L).coerceIn(MIN_CACHE_BYTES.toLong(), MAX_CACHE_BYTES.toLong())
        return eighth.toInt()
    }

    fun buildKey(docKey: String, version: Long, pageIndex: Int, targetWidthPx: Int): String {
        val bucketWidth = ((targetWidthPx.coerceAtLeast(64) + 16) / 32) * 32
        return "$docKey#v$version#p$pageIndex#w$bucketWidth"
    }

    fun computeRenderSize(
        pageWidthPt: Float,
        pageHeightPt: Float,
        requestedWidthPx: Int,
        maxEdgePx: Int = DEFAULT_MAX_EDGE_PX,
        maxPixels: Long = 4_800_000L,
    ): Pair<Int, Int> {
        val safeW = if (pageWidthPt > 0f && pageWidthPt.isFinite()) pageWidthPt else 612f
        val safeH = if (pageHeightPt > 0f && pageHeightPt.isFinite()) pageHeightPt else 792f
        val aspect = safeH / safeW

        var width = requestedWidthPx.coerceIn(64, maxEdgePx)
        var height = ceil(width * aspect).roundToInt().coerceAtLeast(1)

        if (height > maxEdgePx) {
            height = maxEdgePx
            width = ceil(height / aspect).roundToInt().coerceIn(1, maxEdgePx)
        }
        val pixels = width.toLong() * height.toLong()
        if (pixels > maxPixels) {
            val scale = kotlin.math.sqrt(maxPixels.toDouble() / pixels.toDouble())
            width = (width * scale).roundToInt().coerceAtLeast(1)
            height = (height * scale).roundToInt().coerceAtLeast(1)
        }
        return width to height
    }

    /** Returns target byte size for LruCache.trimToSize, 0 for evictAll, or null to keep as-is. */
    fun trimTargetBytes(maxBytes: Int, level: Int): Int? = when {
        level >= TRIM_MEMORY_COMPLETE || level == TRIM_MEMORY_RUNNING_CRITICAL -> 0
        level >= TRIM_MEMORY_BACKGROUND || level == TRIM_MEMORY_UI_HIDDEN -> 0
        level >= TRIM_MEMORY_RUNNING_LOW -> maxBytes / 4
        level >= TRIM_MEMORY_RUNNING_MODERATE -> maxBytes / 2
        else -> null
    }
}

/**
 * Converts normalized top-left coordinates [0f, 1f] to PDF bottom-left point coordinates.
 */
object PdfCoordinateMapper {
    /** The box a note is written into: x, y from the top left, width and height, in points. The editor draws the same box. */
    fun noteBox(note: PdfAnnotationDraft.TextNote, pageWidthPt: Float, pageHeightPt: Float): FloatArray {
        val x = note.anchor.x * pageWidthPt
        val w = (noteLabel(note).length * 4.9f + 16f).coerceIn(28f, (pageWidthPt - 16f).coerceAtLeast(28f))
        return floatArrayOf(x.coerceAtMost(pageWidthPt - w - 4f).coerceAtLeast(4f), (note.anchor.y * pageHeightPt).coerceIn(4f, (pageHeightPt - 24f).coerceAtLeast(4f)), w, 20f)
    }

    fun noteLabel(note: PdfAnnotationDraft.TextNote): String = PdfTextSanitizer.toWinAnsiSafe(note.text.trim()).take(48).ifBlank { "Note" }

    fun normalizedPointToPdf(point: PdfPoint, pageWidthPt: Float, pageHeightPt: Float): Pair<Float, Float> {
        val x = point.x.coerceIn(0f, 1f) * pageWidthPt
        val y = (1f - point.y.coerceIn(0f, 1f)) * pageHeightPt
        return x to y
    }

    /** Returns FloatArray(x, y, width, height) in PDF bottom-left coordinates. */
    fun normalizedRectToPdf(rect: PdfNormalizedRect, pageWidthPt: Float, pageHeightPt: Float): FloatArray {
        val n = rect.normalized()
        val x = n.left * pageWidthPt
        val w = n.width * pageWidthPt
        val h = n.height * pageHeightPt
        val y = (1f - n.bottom) * pageHeightPt
        return floatArrayOf(x, y, w, h)
    }
}

/**
 * Sanitizes text to WinAnsi-safe characters so PDType1Font.HELVETICA never throws IllegalArgumentException.
 */
object PdfTextSanitizer {
    fun toWinAnsiSafe(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            when (cp) {
                0x2018, 0x2019 -> out.append('\'')
                0x201C, 0x201D -> out.append('"')
                0x2013, 0x2014 -> out.append('-')
                0x2026 -> out.append("...")
                0x2022 -> out.append('*')
                '\n'.code, '\r'.code, '\t'.code -> out.append(' ')
                in 0x20..0x7E, in 0xA0..0xFF -> out.append(cp.toChar())
                else -> out.append('?')
            }
            i += Character.charCount(cp)
        }
        return out.toString()
    }
}

/**
 * Writes a file atomically via a same-directory temp file, fsync, and rename with backup rollback.
 * Never truncates or corrupts the original file if [writer] throws.
 */
object PdfAtomicFileWriter {
    fun writeWithTempAndRename(target: File, writer: (File) -> Unit): File {
        val parent = target.parentFile ?: File(".")
        if (!parent.exists() && !parent.mkdirs()) {
            throw PdfException.IoFailure("Could not create directory ${parent.name}.")
        }
        val temp = File(parent, ".${target.name}.${System.nanoTime()}.tmp")
        val backup = if (target.isFile) File(parent, ".${target.name}.${System.nanoTime()}.bak") else null
        try {
            writer(temp)
            if (!temp.isFile || temp.length() <= 0L) {
                throw PdfException.IoFailure("Generated PDF output was empty.")
            }
            // Force durability before rename.
            FileOutputStream(temp, true).use { it.fd.sync() }

            if (target.isFile) {
                if (temp.renameTo(target)) {
                    return target
                }
                // Filesystems that refuse replacing an existing file: back up first, swap, restore on failure.
                if (backup != null) {
                    target.copyTo(backup, overwrite = true)
                    target.delete()
                    if (!temp.renameTo(target)) {
                        backup.copyTo(target, overwrite = true)
                        throw PdfException.IoFailure("Could not replace ${target.name}.")
                    }
                    return target
                }
                throw PdfException.IoFailure("Could not replace ${target.name}.")
            } else {
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                return target
            }
        } catch (e: PdfException) {
            temp.delete()
            throw e
        } catch (e: Exception) {
            temp.delete()
            throw PdfException.IoFailure("Could not write ${target.name}: ${e.message ?: "I/O error"}", e)
        } finally {
            backup?.delete()
        }
    }
}
