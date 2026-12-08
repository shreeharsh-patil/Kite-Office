package com.kiteoffice.engine.office

import com.kiteoffice.core.common.TextFormats
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Spreadsheet date serials: whole days since 1899-12-30, with the time of day as the fraction. */
object DateSerial {
    const val DATE_FORMAT = "yyyy-mm-dd"
    const val DATE_TIME_FORMAT = "yyyy-mm-dd hh:mm"
    const val TIME_FORMAT = "hh:mm"
    private val EPOCH: LocalDate = LocalDate.of(1899, 12, 30)
    private const val SECONDS_PER_DAY = 86_400L
    private const val MAX_SERIAL = 2_958_466.0

    fun of(date: LocalDate): Double = ChronoUnit.DAYS.between(EPOCH, date).toDouble()
    fun of(dateTime: LocalDateTime): Double = of(dateTime.toLocalDate()) + dateTime.toLocalTime().toSecondOfDay() / SECONDS_PER_DAY.toDouble()

    fun toDateTime(serial: Double): LocalDateTime? {
        if (!serial.isFinite() || serial < 0 || serial >= MAX_SERIAL) return null
        val totalSeconds = Math.round(serial * SECONDS_PER_DAY)
        return EPOCH.atStartOfDay().plusSeconds(totalSeconds)
    }

    fun toDate(serial: Double): LocalDate? = toDateTime(serial)?.toLocalDate()

    private val ISO = Regex("^(\\d{4})[-/.](\\d{1,2})[-/.](\\d{1,2})(?:[T ]+(\\d{1,2}):(\\d{2})(?::(\\d{2}))?)?$")
    private val NUMERIC = Regex("^(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4})$")
    private val DAY_FIRST = Regex("^(\\d{1,2})[ -]([A-Za-z]{3,9})[ ,-]+(\\d{4})$")
    private val MONTH_FIRST = Regex("^([A-Za-z]{3,9}) (\\d{1,2}),? (\\d{4})$")
    private val TIME = Regex("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?\\s*([AaPp][Mm])?$")

    /** Parses a typed date. All-numeric dates that could be read two ways follow the device region. */
    fun parse(text: String, locale: Locale = Locale.getDefault()): Double? {
        val t = text.trim()
        if (t.length !in 4..32) return null
        return try {
            ISO.matchEntire(t)?.groupValues?.let { g ->
                val time = if (g[4].isEmpty()) LocalTime.MIDNIGHT else LocalTime.of(g[4].toInt(), g[5].toInt(), g[6].ifEmpty { "0" }.toInt())
                return of(LocalDate.of(g[1].toInt(), g[2].toInt(), g[3].toInt()).atTime(time))
            }
            NUMERIC.matchEntire(t)?.groupValues?.let { g ->
                val a = g[1].toInt(); val b = g[2].toInt()
                val monthFirst = if (a > 12) false else if (b > 12) true else locale.country in setOf("US", "PH", "PW", "FM", "MH")
                return of(if (monthFirst) LocalDate.of(g[3].toInt(), a, b) else LocalDate.of(g[3].toInt(), b, a))
            }
            DAY_FIRST.matchEntire(t)?.groupValues?.let { g -> return month(g[2])?.let { of(LocalDate.of(g[3].toInt(), it, g[1].toInt())) } }
            MONTH_FIRST.matchEntire(t)?.groupValues?.let { g -> return month(g[1])?.let { of(LocalDate.of(g[3].toInt(), it, g[2].toInt())) } }
            parseTime(t)
        } catch (_: DateTimeException) {
            null
        }
    }

    fun parseTime(text: String): Double? {
        val g = TIME.matchEntire(text.trim())?.groupValues ?: return null
        var hour = g[1].toInt()
        if (g[4].isNotEmpty()) {
            if (hour !in 1..12) return null
            hour = hour % 12 + if (g[4].equals("PM", true)) 12 else 0
        }
        val minute = g[2].toInt(); val second = g[3].ifEmpty { "0" }.toInt()
        if (hour > 23 || minute > 59 || second > 59) return null
        return (hour * 3600 + minute * 60 + second) / SECONDS_PER_DAY.toDouble()
    }

    private fun month(name: String): Int? = java.time.Month.entries.firstOrNull {
        it.name.equals(name, true) || it.name.take(3).equals(name, true) || (it.name == "SEPTEMBER" && name.equals("Sept", true))
    }?.value
}

/** Renders numbers with Excel-style format codes, including date codes and positive;negative;zero sections. */
object NumberFormats {
    fun isDateFormat(code: String?): Boolean {
        if (code.isNullOrBlank() || code.equals("General", true)) return false
        val bare = stripLiterals(sections(code).first()).replace(Regex("(?i)general"), "")
        if (bare.any { it == '0' || it == '#' || it == '?' } && bare.none { it in "yYdDhH" }) return false
        return bare.any { it in "yYdDhHsSmM" }
    }

    fun format(value: Double, code: String?): String {
        if (!value.isFinite()) return "#NUM!"
        if (code.isNullOrBlank() || code.equals("General", true) || code == "@") return TextFormats.compactNumber(value)
        return try {
            val parts = sections(code)
            val section = when {
                value < 0 && parts.size > 1 -> parts[1]
                value == 0.0 && parts.size > 2 -> parts[2]
                else -> parts[0]
            }
            if (isDateFormat(section)) formatDate(value, section)
            else formatDecimal(if (value < 0 && parts.size > 1) -value else value, section)
        } catch (_: Exception) {
            TextFormats.compactNumber(value)
        }
    }

    private fun sections(code: String): List<String> {
        val out = ArrayList<String>()
        val current = StringBuilder()
        var quoted = false
        var i = 0
        while (i < code.length) {
            val ch = code[i]
            when {
                ch == '\\' && !quoted && i + 1 < code.length -> { current.append(ch).append(code[i + 1]); i++ }
                ch == '"' -> { quoted = !quoted; current.append(ch) }
                ch == ';' && !quoted -> { out += current.toString(); current.clear() }
                else -> current.append(ch)
            }
            i++
        }
        out += current.toString()
        return out
    }

    private fun stripLiterals(section: String): String = section
        .replace(Regex("\"[^\"]*\""), "")
        .replace(Regex("\\\\."), "")
        .replace(Regex("[_*]."), "")
        .replace(Regex("\\[(?![hHmMsS]+\\])[^\\]]*\\]"), "")

    private fun formatDecimal(value: Double, section: String): String {
        val pattern = StringBuilder()
        fun literal(text: String) { if (text.isNotEmpty()) pattern.append('\'').append(text.replace("'", "''")).append('\'') }
        var i = 0
        while (i < section.length) {
            val ch = section[i]
            when {
                ch == '"' -> {
                    val end = section.indexOf('"', i + 1).let { if (it < 0) section.length else it }
                    literal(section.substring(i + 1, end)); i = end
                }
                ch == '\\' -> { if (i + 1 < section.length) literal(section[i + 1].toString()); i++ }
                ch == '_' -> { pattern.append(' '); i++ }
                ch == '*' -> i++
                ch == '[' -> {
                    val end = section.indexOf(']', i).let { if (it < 0) section.length else it }
                    val body = section.substring(i + 1, end)
                    if (body.startsWith("$")) literal(body.drop(1).substringBefore('-'))
                    i = end
                }
                (ch == 'E' || ch == 'e') && i + 1 < section.length && section[i + 1] in "+-" -> { pattern.append('E'); i++ }
                ch in "0#,.%" -> pattern.append(ch)
                ch == '?' -> pattern.append('#')
                ch == '/' -> return TextFormats.compactNumber(value)
                else -> literal(ch.toString())
            }
            i++
        }
        val text = pattern.toString().trim()
        if (text.none { it == '0' || it == '#' }) return text.replace("''", "\u0000").replace("'", "").replace('\u0000', '\'')
        return DecimalFormat(text, DecimalFormatSymbols(Locale.US)).apply { roundingMode = RoundingMode.HALF_UP }.format(value)
            .let { if (it.startsWith("-") && it.none { c -> c in '1'..'9' }) it.drop(1) else it }
    }

    private fun formatDate(value: Double, section: String): String {
        val at = DateSerial.toDateTime(value) ?: return "#####"
        val twelveHour = Regex("(?i)am/pm|a/p").containsMatchIn(section)
        val out = StringBuilder()
        var lastWasHour = false
        var i = 0
        while (i < section.length) {
            val ch = section[i]
            if (ch == '"') {
                val end = section.indexOf('"', i + 1).let { if (it < 0) section.length else it }
                out.append(section, i + 1, end); i = end + 1; continue
            }
            if (ch == '\\') { if (i + 1 < section.length) out.append(section[i + 1]); i += 2; continue }
            if (ch == '_' || ch == '*') { i += 2; continue }
            if (section.startsWith("AM/PM", i, true)) { out.append(if (at.hour < 12) "AM" else "PM"); i += 5; continue }
            if (section.startsWith("A/P", i, true)) { out.append(if (at.hour < 12) "A" else "P"); i += 3; continue }
            if (ch == '[') {
                val end = section.indexOf(']', i).let { if (it < 0) section.length else it }
                when (section.substring(i + 1, end).lowercase(Locale.ROOT)) {
                    "h", "hh" -> { out.append(Math.round(value * 86_400) / 3600); lastWasHour = true }
                    "m", "mm" -> out.append(Math.round(value * 86_400) / 60)
                    "s", "ss" -> out.append(Math.round(value * 86_400))
                }
                i = end + 1; continue
            }
            val lower = ch.lowercaseChar()
            if (lower !in "ymdhs") { if (ch != '@' && ch != ';') out.append(ch); i++; continue }
            var n = 1
            while (i + n < section.length && section[i + n].lowercaseChar() == lower) n++
            when (lower) {
                'y' -> out.append(if (n <= 2) two(at.year % 100) else at.year.toString().padStart(4, '0'))
                'd' -> out.append(when (n) { 1 -> at.dayOfMonth.toString(); 2 -> two(at.dayOfMonth); 3 -> at.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH); else -> at.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH) })
                'h' -> { val h = if (twelveHour) (at.hour + 11) % 12 + 1 else at.hour; out.append(if (n == 1) h.toString() else two(h)) }
                's' -> out.append(if (n == 1) at.second.toString() else two(at.second))
                'm' -> {
                    // "m" means minutes right after hours or right before seconds, otherwise months.
                    val next = section.drop(i + n).firstOrNull { it.isLetter() }?.lowercaseChar()
                    if (n <= 2 && (lastWasHour || next == 's')) out.append(if (n == 1) at.minute.toString() else two(at.minute))
                    else out.append(when (n) { 1 -> at.monthValue.toString(); 2 -> two(at.monthValue); 3 -> at.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH); 5 -> at.month.name.take(1); else -> at.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) })
                }
            }
            lastWasHour = lower == 'h'
            i += n
        }
        return out.toString().trim()
    }

    private fun two(v: Int) = v.toString().padStart(2, '0')
}
