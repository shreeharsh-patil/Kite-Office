package com.kiteoffice.core.common

import java.text.DecimalFormat
import java.util.Locale
import kotlin.math.abs

/** Shared, platform-free formatting helpers used by every feature. */
object TextFormats {
    fun bytes(size: Long): String {
        if (size < 1024) return "$size B"
        val units = arrayOf("KB", "MB", "GB")
        var value = size.toDouble()
        var unit = -1
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024
            unit++
        }
        return if (value >= 10) "${value.toInt()} ${units[unit]}" else "${DecimalFormat("0.#").format(value)} ${units[unit]}"
    }

    fun relativeTime(timestamp: Long, now: Long = System.currentTimeMillis()): String {
        val diff = (now - timestamp).coerceAtLeast(0)
        val minutes = diff / 60_000
        val hours = minutes / 60
        val days = hours / 24
        return when {
            minutes < 1 -> "Just now"
            minutes < 60 -> "${minutes}m ago"
            hours < 24 -> "${hours}h ago"
            days < 7 -> "${days}d ago"
            else -> java.text.SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(timestamp)
        }
    }

    fun extension(name: String): String = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

    fun title(name: String): String = name.substringBeforeLast('.', name).ifBlank { name }

    fun words(text: String): Int = text.split(Regex("\\s+")).count { it.any(Char::isLetterOrDigit) }

    fun characters(text: String): Int = text.count { !it.isWhitespace() }

    fun readingMinutes(text: String): Int = ((words(text) + 199) / 200).coerceAtLeast(1)

    /** Makes a safe single path segment. It never lets separators or traversal survive. */
    fun safeFileName(input: String, fallback: String = "Untitled"): String {
        val cleaned = input.trim()
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim('.', ' ')
            .take(100)
        return cleaned.ifBlank { fallback }
    }

    fun columnName(index: Int): String {
        var n = index
        val out = StringBuilder()
        while (n >= 0) {
            out.insert(0, ('A'.code + n % 26).toChar())
            n = n / 26 - 1
        }
        return out.toString()
    }

    fun columnIndex(name: String): Int {
        var result = 0
        for (ch in name.uppercase(Locale.ROOT)) {
            if (ch !in 'A'..'Z') break
            result = result * 26 + (ch.code - 'A'.code + 1)
        }
        return result - 1
    }

    fun compactNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return ""
        if (abs(value - value.toLong()) < 1e-9 && abs(value) < 1e15) return value.toLong().toString()
        return DecimalFormat("0.######").format(value)
    }
}
