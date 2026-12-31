package com.kiteoffice.engine.office

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sqrt

/** Built-in worksheet functions. Functions that must see unevaluated arguments live in [FormulaEvaluator]. */
internal class FormulaFunctions(private val ev: FormulaEvaluator) {
    private class Fail(val error: EvalValue.Err) : RuntimeException(null, null, false, false)

    private inner class Args(val raw: List<EvalValue>) {
        val size get() = raw.size
        val flat: List<EvalValue> by lazy { raw.flatMap { if (it is EvalValue.Range) it.values else listOf(it) } }
        /** Cells contribute only real numbers; directly typed arguments are coerced the way Excel does. */
        val numbers: List<Double> by lazy {
            raw.flatMap { a -> if (a is EvalValue.Range) a.values.mapNotNull { ev.asNumberExact(it) } else listOfNotNull(if (a is EvalValue.Empty) null else ev.asNumber(a)) }
        }
        fun any(i: Int): EvalValue = raw.getOrNull(i)?.let { ev.scalar(it) } ?: EvalValue.Empty
        fun has(i: Int) = i < raw.size && raw[i] !is EvalValue.Empty
        fun num(i: Int): Double { if (i >= raw.size) fail("#VALUE!"); return ev.asNumber(any(i)) ?: fail("#VALUE!") }
        fun num(i: Int, default: Double) = if (has(i)) num(i) else default
        fun int(i: Int): Int = floor(num(i)).toInt()
        fun int(i: Int, default: Int) = if (has(i)) int(i) else default
        fun text(i: Int): String { if (i >= raw.size) fail("#VALUE!"); return ev.plain(any(i)) }
        fun bool(i: Int, default: Boolean) = if (has(i)) ev.truthy(any(i)) else default
        fun range(i: Int): EvalValue.Range = when (val a = raw.getOrNull(i)) { null -> fail("#VALUE!"); is EvalValue.Range -> a; else -> EvalValue.Range(listOf(a), 1) }
        fun date(i: Int): LocalDate = DateSerial.toDate(num(i)) ?: fail("#NUM!")
        fun dateTime(i: Int): LocalDateTime = DateSerial.toDateTime(num(i)) ?: fail("#NUM!")
        /** Zero-based row or column offset; a negative index is invalid rather than "the last one". */
        fun nonNegative(i: Int, default: Int): Int = int(i, default).also { if (it < 0) fail("#VALUE!") }
    }

    fun call(name: String, args: List<EvalValue>): EvalValue {
        if (name !in NAMES) return err("#NAME?")
        args.firstOrNull { it is EvalValue.Err }?.let { return it }
        if (name !in ERROR_TOLERANT) args.forEach { a -> (a as? EvalValue.Range)?.values?.firstOrNull { it is EvalValue.Err }?.let { return it } }
        return try {
            val result = dispatch(name, Args(args))
            if (result is EvalValue.Num && !result.value.isFinite()) err("#NUM!") else result
        } catch (e: Fail) {
            e.error
        } catch (_: ArithmeticException) {
            err("#NUM!")
        } catch (_: java.time.DateTimeException) {
            err("#NUM!")
        }
    }

    private fun dispatch(name: String, a: Args): EvalValue = when (name) {
        // ---- Maths ----
        "SUM" -> num(a.numbers.sum())
        "PRODUCT" -> num(if (a.numbers.isEmpty()) 0.0 else a.numbers.fold(1.0) { x, y -> x * y })
        "SUMSQ" -> num(a.numbers.sumOf { it * it })
        "SUMPRODUCT" -> sumProduct(a)
        "SUBTOTAL" -> subtotal(a)
        "ABS" -> num(abs(a.num(0)))
        "SIGN" -> num(sign(a.num(0)))
        "SQRT" -> a.num(0).let { if (it < 0) fail("#NUM!") else num(sqrt(it)) }
        "INT" -> num(floor(a.num(0)))
        "TRUNC" -> num(scale(a.num(0), a.int(1, 0), RoundingMode.DOWN))
        "ROUND" -> num(scale(a.num(0), a.int(1, 0), RoundingMode.HALF_UP))
        "ROUNDUP" -> num(scale(a.num(0), a.int(1, 0), RoundingMode.UP))
        "ROUNDDOWN" -> num(scale(a.num(0), a.int(1, 0), RoundingMode.DOWN))
        "MROUND" -> multiple(a.num(0), a.num(1), RoundingMode.HALF_UP)
        "CEILING" -> multiple(a.num(0), a.num(1, 1.0), RoundingMode.CEILING)
        "FLOOR" -> multiple(a.num(0), a.num(1, 1.0), RoundingMode.FLOOR)
        "EVEN" -> a.num(0).let { num(sign(it) * ceil(abs(it) / 2) * 2) }
        "ODD" -> a.num(0).let { v -> num(if (v == 0.0) 1.0 else sign(v) * (ceil((abs(v) - 1).coerceAtLeast(0.0) / 2) * 2 + 1)) }
        "MOD" -> { val x = a.num(0); val y = a.num(1); if (y == 0.0) fail("#DIV/0!"); num(x - y * floor(x / y)) }
        "QUOTIENT" -> { val y = a.num(1); if (y == 0.0) fail("#DIV/0!"); num((a.num(0) / y).let { if (it < 0) ceil(it) else floor(it) }) }
        "POWER" -> num(a.num(0).pow(a.num(1)))
        "EXP" -> num(kotlin.math.exp(a.num(0)))
        "LN" -> num(kotlin.math.ln(positive(a.num(0))))
        "LOG10" -> num(kotlin.math.log10(positive(a.num(0))))
        "LOG" -> { val base = positive(a.num(1, 10.0)); if (base == 1.0) fail("#DIV/0!"); num(kotlin.math.ln(positive(a.num(0))) / kotlin.math.ln(base)) }
        "PI" -> num(Math.PI)
        "SIN" -> num(kotlin.math.sin(a.num(0))); "COS" -> num(kotlin.math.cos(a.num(0))); "TAN" -> num(kotlin.math.tan(a.num(0)))
        "ASIN" -> num(kotlin.math.asin(a.num(0))); "ACOS" -> num(kotlin.math.acos(a.num(0))); "ATAN" -> num(kotlin.math.atan(a.num(0)))
        "ATAN2" -> num(kotlin.math.atan2(a.num(1), a.num(0)))
        "DEGREES" -> num(Math.toDegrees(a.num(0))); "RADIANS" -> num(Math.toRadians(a.num(0)))
        "FACT" -> { val n = a.int(0); if (n !in 0..170) fail("#NUM!"); num((2..n).fold(1.0) { x, y -> x * y }) }
        "COMBIN" -> { val n = a.int(0); val k = a.int(1); if (n < 0 || k !in 0..n) fail("#NUM!"); num(Math.rint((1..minOf(k, n - k)).fold(1.0) { x, i -> x * (n - minOf(k, n - k) + i) / i })) }
        "PERMUT" -> { val n = a.int(0); val k = a.int(1); if (n < 0 || k !in 0..n) fail("#NUM!"); num((0 until k).fold(1.0) { x, i -> x * (n - i) }) }
        "GCD" -> num(a.numbers.map { wholeNonNegative(it) }.fold(0L, ::gcd).toDouble())
        "LCM" -> num(a.numbers.map { wholeNonNegative(it) }.fold(1L) { x, y -> if (x == 0L || y == 0L) 0L else Math.multiplyExact(x / gcd(x, y), y) }.toDouble())
        "RAND" -> num(Math.random())
        "RANDBETWEEN" -> { val lo = ceil(a.num(0)); val hi = floor(a.num(1)); if (lo > hi) fail("#NUM!"); num(lo + floor(Math.random() * (hi - lo + 1))) }

        // ---- Statistics ----
        "AVERAGE" -> num(mean(a.numbers))
        "AVERAGEA" -> num(mean(a.flat.filter { it !is EvalValue.Empty }.map { if (it is EvalValue.Str) 0.0 else ev.asNumber(it) ?: 0.0 }))
        "MIN" -> num(a.numbers.minOrNull() ?: 0.0)
        "MAX" -> num(a.numbers.maxOrNull() ?: 0.0)
        "COUNT" -> num(a.numbers.size)
        "COUNTA" -> num(a.flat.count { it !is EvalValue.Empty })
        "COUNTBLANK" -> num(a.flat.count { it is EvalValue.Empty || it is EvalValue.Str && it.value.isEmpty() })
        "MEDIAN" -> num(percentile(a.numbers, 0.5))
        "MODE", "MODE.SNGL" -> {
            val counts = LinkedHashMap<Double, Int>(); a.numbers.forEach { counts.merge(it, 1, Int::plus) }
            val best = counts.maxByOrNull { it.value }?.takeIf { it.value > 1 } ?: fail("#N/A"); num(best.key)
        }
        "VAR", "VAR.S" -> num(variance(a.numbers, sample = true))
        "VARP", "VAR.P" -> num(variance(a.numbers, sample = false))
        "STDEV", "STDEV.S" -> num(sqrt(variance(a.numbers, sample = true)))
        "STDEVP", "STDEV.P" -> num(sqrt(variance(a.numbers, sample = false)))
        "LARGE" -> nth(cellNumbers(a.range(0)).sortedDescending(), a.int(1))
        "SMALL" -> nth(cellNumbers(a.range(0)).sorted(), a.int(1))
        "RANK", "RANK.EQ" -> {
            val v = a.num(0); val list = cellNumbers(a.range(1)); if (v !in list) fail("#N/A")
            num(1 + if (a.bool(2, false)) list.count { it < v } else list.count { it > v })
        }
        "PERCENTILE", "PERCENTILE.INC" -> num(percentile(cellNumbers(a.range(0)), a.num(1)))
        "QUARTILE", "QUARTILE.INC" -> { val q = a.int(1); if (q !in 0..4) fail("#NUM!"); num(percentile(cellNumbers(a.range(0)), q / 4.0)) }
        "GEOMEAN" -> { if (a.numbers.isEmpty() || a.numbers.any { it <= 0 }) fail("#NUM!"); num(kotlin.math.exp(a.numbers.sumOf { kotlin.math.ln(it) } / a.numbers.size)) }
        "CORREL" -> correlation(a)
        "COUNTIF" -> num(a.range(0).values.count { ev.matchesCriterion(it, a.any(1)) })
        "SUMIF" -> num(conditional(a.range(if (a.has(2)) 2 else 0), listOf(a.range(0) to a.any(1)), sameSize = false).sum())
        "AVERAGEIF" -> num(mean(conditional(a.range(if (a.has(2)) 2 else 0), listOf(a.range(0) to a.any(1)), sameSize = false)))
        "COUNTIFS" -> { val tests = pairs(a, 0); num(tests[0].first.values.indices.count { i -> tests.all { (r, c) -> ev.matchesCriterion(r.values[i], c) } }) }
        "SUMIFS" -> num(conditional(a.range(0), pairs(a, 1)).sum())
        "AVERAGEIFS" -> num(mean(conditional(a.range(0), pairs(a, 1))))
        "MAXIFS" -> num(conditional(a.range(0), pairs(a, 1)).maxOrNull() ?: 0.0)
        "MINIFS" -> num(conditional(a.range(0), pairs(a, 1)).minOrNull() ?: 0.0)

        // ---- Logic ----
        "AND" -> logicals(a).let { bool(it.all { b -> b }) }
        "OR" -> logicals(a).let { bool(it.any { b -> b }) }
        "XOR" -> logicals(a).let { bool(it.count { b -> b } % 2 == 1) }
        "NOT" -> bool(!ev.truthy(a.any(0)))
        "TRUE" -> bool(true)
        "FALSE" -> bool(false)

        // ---- Text ----
        "LEN" -> num(a.text(0).length)
        "HYPERLINK" -> str(a.text(if (a.flat.size > 1) 1 else 0))
        "UPPER" -> str(a.text(0).uppercase(Locale.ROOT))
        "LOWER" -> str(a.text(0).lowercase(Locale.ROOT))
        "PROPER" -> str(proper(a.text(0)))
        "TRIM" -> str(a.text(0).trim(' ').replace(Regex(" +"), " "))
        "CLEAN" -> str(a.text(0).filter { it.code >= 32 })
        "CONCAT", "CONCATENATE" -> str(a.flat.joinToString("") { ev.plain(it) })
        "TEXTJOIN" -> {
            val skipEmpty = a.bool(1, true)
            str(a.raw.drop(2).flatMap { if (it is EvalValue.Range) it.values else listOf(it) }.map { ev.plain(it) }.filter { !skipEmpty || it.isNotEmpty() }.joinToString(a.text(0)))
        }
        "LEFT" -> str(a.text(0).take(a.nonNegative(1, 1)))
        "RIGHT" -> str(a.text(0).takeLast(a.nonNegative(1, 1)))
        "MID" -> { val start = a.int(1); if (start < 1) fail("#VALUE!"); str(a.text(0).drop(start - 1).take(a.nonNegative(2, 0))) }
        "FIND" -> position(a.text(1).indexOf(a.text(0), startIndex(a, 2)))
        "SEARCH" -> position(wildcard(a.text(0), whole = false).find(a.text(1), startIndex(a, 2).coerceAtMost(a.text(1).length))?.range?.first ?: -1)
        "SUBSTITUTE" -> substitute(a)
        "REPLACE" -> { val t = a.text(0); val s = a.int(1) - 1; if (s < 0) fail("#VALUE!"); str(t.take(s) + a.text(3) + t.drop(s).drop(a.nonNegative(2, 0))) }
        "REPT" -> { val n = a.nonNegative(1, 0); val t = a.text(0); if (t.length.toLong() * n > 32_767) fail("#VALUE!"); str(t.repeat(n)) }
        "EXACT" -> bool(a.text(0) == a.text(1))
        "VALUE" -> num(ev.asNumber(FormulaEvaluator.literal(a.text(0))) ?: fail("#VALUE!"))
        "TEXT" -> a.any(0).let { v -> str(ev.asNumber(v)?.takeIf { v !is EvalValue.BoolValue }?.let { NumberFormats.format(it, a.text(1)) } ?: a.text(0)) }
        "CHAR" -> { val c = a.int(0); if (c !in 1..255) fail("#VALUE!"); str(c.toChar().toString()) }
        "CODE" -> num(a.text(0).firstOrNull()?.code ?: fail("#VALUE!"))
        "T" -> a.any(0).let { if (it is EvalValue.Str) it else str("") }
        "N" -> a.any(0).let { if (it is EvalValue.Str) num(0.0) else num(ev.asNumber(it) ?: 0.0) }

        // ---- Dates ----
        "TODAY" -> date(LocalDate.now())
        "NOW" -> EvalValue.Num(DateSerial.of(LocalDateTime.now()), DateSerial.DATE_TIME_FORMAT)
        "DATE" -> { val y = a.int(0); date(LocalDate.of(if (y in 0..1899) y + 1900 else y, 1, 1).plusMonths(a.int(1) - 1L).plusDays(a.int(2) - 1L)) }
        "TIME" -> { val s = a.int(0) * 3600L + a.int(1) * 60L + a.int(2); if (s < 0) fail("#NUM!"); EvalValue.Num((s % 86_400) / 86_400.0, DateSerial.TIME_FORMAT) }
        "DATEVALUE" -> EvalValue.Num(floor(DateSerial.parse(a.text(0)) ?: fail("#VALUE!")), DateSerial.DATE_FORMAT)
        "TIMEVALUE" -> EvalValue.Num((DateSerial.parse(a.text(0)) ?: fail("#VALUE!")) % 1.0, DateSerial.TIME_FORMAT)
        "YEAR" -> num(a.date(0).year); "MONTH" -> num(a.date(0).monthValue); "DAY" -> num(a.date(0).dayOfMonth)
        "HOUR" -> num(a.dateTime(0).hour); "MINUTE" -> num(a.dateTime(0).minute); "SECOND" -> num(a.dateTime(0).second)
        "WEEKDAY" -> { val d = a.date(0).dayOfWeek.value; num(when (a.int(1, 1)) { 1, 17 -> d % 7 + 1; 2, 11 -> d; 3 -> d - 1; else -> fail("#NUM!") }) }
        "WEEKNUM" -> {
            val d = a.date(0); val jan1 = d.withDayOfYear(1).dayOfWeek.value
            val offset = when (a.int(1, 1)) { 1, 17 -> jan1 % 7; 2, 11 -> jan1 - 1; else -> fail("#NUM!") }
            num((d.dayOfYear - 1 + offset) / 7 + 1)
        }
        "ISOWEEKNUM" -> num(a.date(0).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))
        "EDATE" -> date(a.date(0).plusMonths(a.int(1).toLong()))
        "EOMONTH" -> a.date(0).plusMonths(a.int(1).toLong()).let { date(it.withDayOfMonth(it.lengthOfMonth())) }
        "DAYS" -> num(ChronoUnit.DAYS.between(a.date(1), a.date(0)).toDouble())
        "DATEDIF" -> dateDif(a.date(0), a.date(1), a.text(2))
        "NETWORKDAYS" -> networkDays(a.date(0), a.date(1), holidays(a, 2))
        "WORKDAY" -> workday(a.date(0), a.int(1), holidays(a, 2))

        // ---- Lookup ----
        "VLOOKUP" -> tableLookup(a, vertical = true)
        "HLOOKUP" -> tableLookup(a, vertical = false)
        "LOOKUP" -> {
            val table = a.range(1); val i = matchApprox(a.any(0), table.values, descending = false) ?: fail("#N/A")
            (if (a.has(2)) a.range(2) else table).values.getOrNull(i) ?: fail("#N/A")
        }
        "XLOOKUP" -> xlookup(a)
        "MATCH" -> {
            val list = a.range(1).values
            val i = when (a.int(2, 1).sign) { 0 -> matchExact(a.any(0), list); 1 -> matchApprox(a.any(0), list, false); else -> matchApprox(a.any(0), list, true) }
            num((i ?: fail("#N/A")) + 1)
        }
        "INDEX" -> index(a)
        "ROWS" -> num(a.range(0).rows)
        "COLUMNS" -> num(a.range(0).cols)

        // ---- Finance ----
        "PMT" -> num(payment(a.num(0), a.num(1), a.num(2), a.num(3, 0.0), a.bool(4, false)))
        "PV" -> { val r = a.num(0); val n = a.num(1); val p = a.num(2); val fv = a.num(3, 0.0); val t = if (a.bool(4, false)) 1 else 0
            num(if (r == 0.0) -(fv + p * n) else -(fv + p * (1 + r * t) * ((1 + r).pow(n) - 1) / r) / (1 + r).pow(n)) }
        "FV" -> num(futureValue(a.num(0), a.num(1), a.num(2), a.num(3, 0.0), a.bool(4, false)))
        "NPER" -> { val r = a.num(0); val p = a.num(1); val pv = a.num(2); val fv = a.num(3, 0.0); val t = if (a.bool(4, false)) 1 else 0
            num(if (r == 0.0) { if (p == 0.0) fail("#NUM!"); -(pv + fv) / p } else { val k = p * (1 + r * t) / r; kotlin.math.ln((k - fv) / (pv + k)) / kotlin.math.ln(1 + r) }) }
        "IPMT", "PPMT" -> {
            val r = a.num(0); val per = a.int(1); val n = a.num(2); val pv = a.num(3); val fv = a.num(4, 0.0); val begin = a.bool(5, false)
            if (per < 1 || per > n) fail("#NUM!")
            val pmt = payment(r, n, pv, fv, begin)
            var interest = futureValue(r, per - 1.0, pmt, pv, begin) * r
            if (begin) interest = if (per == 1) 0.0 else interest / (1 + r)
            num(if (name == "IPMT") interest else pmt - interest)
        }
        "RATE" -> { val n = a.num(0); val p = a.num(1); val pv = a.num(2); val fv = a.num(3, 0.0); val begin = a.bool(4, false)
            solve(a.num(5, 0.1)) { r -> pv * (1 + r).pow(n) + (if (abs(r) < 1e-12) p * n else p * (1 + if (begin) r else 0.0) * ((1 + r).pow(n) - 1) / r) + fv } }
        "NPV" -> { val r = a.num(0); num(Args(a.raw.drop(1)).numbers.withIndex().sumOf { (i, v) -> v / (1 + r).pow(i + 1) }) }
        "IRR" -> {
            val flows = cellNumbers(a.range(0)); if (flows.none { it > 0 } || flows.none { it < 0 }) fail("#NUM!")
            solve(a.num(1, 0.1)) { r -> flows.withIndex().sumOf { (i, v) -> v / (1 + r).pow(i) } }
        }
        "SLN" -> { val life = a.num(2); if (life == 0.0) fail("#DIV/0!"); num((a.num(0) - a.num(1)) / life) }
        else -> err("#NAME?")
    }

    // ---- Helpers ----------------------------------------------------------------------------
    private fun num(v: Double) = EvalValue.Num(v)
    private fun num(v: Int) = EvalValue.Num(v.toDouble())
    private fun str(v: String) = EvalValue.Str(v)
    private fun bool(v: Boolean) = EvalValue.BoolValue(v)
    private fun err(code: String) = EvalValue.Err(code)
    private fun date(d: LocalDate): EvalValue = if (d.year in 1900..9999) EvalValue.Num(DateSerial.of(d), DateSerial.DATE_FORMAT) else fail("#NUM!")
    private fun fail(code: String): Nothing = throw Fail(EvalValue.Err(code))
    private fun positive(v: Double) = if (v > 0) v else fail("#NUM!")
    private fun mean(v: List<Double>) = if (v.isEmpty()) fail("#DIV/0!") else v.average()
    private fun cellNumbers(r: EvalValue.Range) = r.values.mapNotNull { ev.asNumberExact(it) }
    private fun nth(sorted: List<Double>, k: Int) = num(sorted.getOrNull(k - 1) ?: fail("#NUM!"))
    private fun gcd(a: Long, b: Long): Long { var x = a; var y = b; while (y != 0L) { val t = x % y; x = y; y = t }; return x }
    private fun wholeNonNegative(v: Double) = if (v < 0 || v > 9e15) fail("#NUM!") else floor(v).toLong()
    private fun position(index: Int) = if (index < 0) fail("#VALUE!") else num(index + 1)
    private fun startIndex(a: Args, i: Int): Int = (a.int(i, 1) - 1).also { if (it < 0) fail("#VALUE!") }
    private fun scale(v: Double, digits: Int, mode: RoundingMode): Double = if (!v.isFinite()) v else BigDecimal.valueOf(v).setScale(digits.coerceIn(-300, 300), mode).toDouble()

    private fun multiple(v: Double, step: Double, mode: RoundingMode): EvalValue {
        if (step == 0.0) return num(0.0)
        if (v > 0 && step < 0) fail("#NUM!")
        val units = BigDecimal.valueOf(v).divide(BigDecimal.valueOf(abs(step)), 9, RoundingMode.HALF_UP).setScale(0, mode)
        return num(units.multiply(BigDecimal.valueOf(abs(step))).toDouble())
    }

    private fun variance(v: List<Double>, sample: Boolean): Double {
        val divisor = if (sample) v.size - 1 else v.size
        if (divisor < 1) fail("#DIV/0!")
        val mean = v.average()
        return v.sumOf { (it - mean) * (it - mean) } / divisor
    }

    private fun percentile(values: List<Double>, p: Double): Double {
        if (values.isEmpty() || p !in 0.0..1.0) fail("#NUM!")
        val sorted = values.sorted(); val pos = p * (sorted.size - 1); val low = floor(pos).toInt()
        return sorted[low] + (pos - low) * (sorted[minOf(low + 1, sorted.lastIndex)] - sorted[low])
    }

    private fun correlation(a: Args): EvalValue {
        val x = a.range(0).values; val y = a.range(1).values
        if (x.size != y.size) fail("#N/A")
        val points = x.zip(y).mapNotNull { (p, q) -> ev.asNumberExact(p)?.let { i -> ev.asNumberExact(q)?.let { j -> i to j } } }
        val mx = mean(points.map { it.first }); val my = points.map { it.second }.average()
        val denominator = sqrt(points.sumOf { (it.first - mx).pow(2) } * points.sumOf { (it.second - my).pow(2) })
        if (denominator == 0.0) fail("#DIV/0!")
        return num(points.sumOf { (it.first - mx) * (it.second - my) } / denominator)
    }

    private fun sumProduct(a: Args): EvalValue {
        val ranges = a.raw.indices.map { a.range(it) }
        if (ranges.isEmpty() || ranges.any { it.rows != ranges[0].rows || it.cols != ranges[0].cols }) fail("#VALUE!")
        return num(ranges[0].values.indices.sumOf { i -> ranges.fold(1.0) { acc, r -> acc * (ev.asNumberExact(r.values[i]) ?: 0.0) } })
    }

    private fun subtotal(a: Args): EvalValue {
        val fn = when (a.int(0) % 100) { 1 -> "AVERAGE"; 2 -> "COUNT"; 3 -> "COUNTA"; 4 -> "MAX"; 5 -> "MIN"; 6 -> "PRODUCT"; 7 -> "STDEV"; 8 -> "STDEVP"; 9 -> "SUM"; 10 -> "VAR"; 11 -> "VARP"; else -> fail("#VALUE!") }
        return call(fn, a.raw.drop(1))
    }

    private fun pairs(a: Args, from: Int): List<Pair<EvalValue.Range, EvalValue>> {
        if (a.size <= from || (a.size - from) % 2 != 0) fail("#VALUE!")
        val out = (from until a.size step 2).map { a.range(it) to a.any(it + 1) }
        if (out.any { it.first.values.size != out[0].first.values.size }) fail("#VALUE!")
        return out
    }

    private fun conditional(target: EvalValue.Range, tests: List<Pair<EvalValue.Range, EvalValue>>, sameSize: Boolean = true): List<Double> {
        if (sameSize && target.values.size != tests[0].first.values.size) fail("#VALUE!")
        val out = ArrayList<Double>()
        for (i in tests[0].first.values.indices) {
            if (!tests.all { (r, c) -> ev.matchesCriterion(r.values[i], c) }) continue
            val v = target.values.getOrNull(i) ?: continue
            if (v is EvalValue.Err) throw Fail(v)
            ev.asNumberExact(v)?.let(out::add)
        }
        return out
    }

    private fun logicals(a: Args): List<Boolean> {
        val out = a.raw.flatMap { arg ->
            if (arg is EvalValue.Range) arg.values.filter { it is EvalValue.BoolValue || it is EvalValue.Num }.map(ev::truthy)
            else if (arg is EvalValue.Empty) emptyList()
            else if (arg is EvalValue.Str && !arg.value.equals("TRUE", true) && !arg.value.equals("FALSE", true)) fail("#VALUE!")
            else listOf(ev.truthy(arg))
        }
        return out.ifEmpty { fail("#VALUE!") }
    }

    private fun proper(text: String) = buildString {
        var startOfWord = true
        for (ch in text) { append(if (startOfWord) ch.uppercaseChar() else ch.lowercaseChar()); startOfWord = !ch.isLetter() }
    }

    private fun substitute(a: Args): EvalValue {
        val text = a.text(0); val old = a.text(1); val new = a.text(2)
        if (old.isEmpty()) return str(text)
        if (!a.has(3)) return str(text.replace(old, new))
        val occurrence = a.int(3); if (occurrence < 1) fail("#VALUE!")
        var at = -1
        repeat(occurrence) { at = text.indexOf(old, if (at < 0) 0 else at + old.length); if (at < 0) return str(text) }
        return str(text.replaceRange(at, at + old.length, new))
    }

    private fun holidays(a: Args, i: Int): Set<LocalDate> = if (a.has(i)) a.range(i).values.mapNotNull { v -> ev.asNumber(v)?.takeIf { v !is EvalValue.Empty }?.let(DateSerial::toDate) }.toSet() else emptySet()
    private fun LocalDate.isWorkday(holidays: Set<LocalDate>) = dayOfWeek != DayOfWeek.SATURDAY && dayOfWeek != DayOfWeek.SUNDAY && this !in holidays

    private fun networkDays(from: LocalDate, to: LocalDate, holidays: Set<LocalDate>): EvalValue {
        val (start, end) = if (from <= to) from to to else to to from
        val days = ChronoUnit.DAYS.between(start, end) + 1
        var count = days / 7 * 5
        for (i in 0 until days % 7) if (start.plusDays(i).isWorkday(emptySet())) count++
        count -= holidays.count { it in start..end && it.isWorkday(emptySet()) }
        return num(if (from <= to) count.toDouble() else -count.toDouble())
    }

    private fun workday(from: LocalDate, days: Int, holidays: Set<LocalDate>): EvalValue {
        if (abs(days) > 100_000) fail("#NUM!")
        var d = from; var left = abs(days); val step = if (days < 0) -1L else 1L
        while (left > 0) { d = d.plusDays(step); if (d.isWorkday(holidays)) left-- }
        return date(d)
    }

    private fun dateDif(from: LocalDate, to: LocalDate, unit: String): EvalValue {
        if (from > to) fail("#NUM!")
        val p = java.time.Period.between(from, to)
        return num(when (unit.uppercase(Locale.ROOT)) {
            "Y" -> p.years; "M" -> p.toTotalMonths().toInt(); "D" -> ChronoUnit.DAYS.between(from, to).toInt()
            "MD" -> p.days; "YM" -> p.months
            "YD" -> ChronoUnit.DAYS.between(from.plusYears(p.years.toLong()), to).toInt()
            else -> fail("#NUM!")
        })
    }

    private fun sameKind(a: EvalValue, b: EvalValue) = (a is EvalValue.Num) == (b is EvalValue.Num) && b !is EvalValue.Empty && b !is EvalValue.Err

    private fun matchExact(key: EvalValue, list: List<EvalValue>): Int? {
        if (key is EvalValue.Str && key.value.any { it == '*' || it == '?' }) {
            val pattern = wildcard(key.value, whole = true)
            return list.indexOfFirst { it is EvalValue.Str && pattern.matches(it.value) }.takeIf { it >= 0 }
        }
        return list.indexOfFirst { sameKind(key, it) && ev.order(it, key) == 0 }.takeIf { it >= 0 }
    }

    /** Last position whose value is <= key in ascending data (>= key in descending data). */
    private fun matchApprox(key: EvalValue, list: List<EvalValue>, descending: Boolean): Int? {
        var found: Int? = null
        for ((i, v) in list.withIndex()) {
            if (!sameKind(key, v)) continue
            val c = ev.order(v, key)
            if (if (descending) c >= 0 else c <= 0) found = i else break
        }
        return found
    }

    private fun tableLookup(a: Args, vertical: Boolean): EvalValue {
        val table = a.range(1); val offset = a.int(2)
        if (offset < 1) fail("#VALUE!")
        if (offset > if (vertical) table.cols else table.rows) fail("#REF!")
        val keys = if (vertical) (0 until table.rows).map { table.at(it, 0) } else (0 until table.cols).map { table.at(0, it) }
        // An argument that is present but left empty means FALSE, as in Excel.
        val approximate = if (a.size > 3) ev.truthy(a.any(3)) else true
        val i = (if (approximate) matchApprox(a.any(0), keys, false) else matchExact(a.any(0), keys)) ?: fail("#N/A")
        return if (vertical) table.at(i, offset - 1) else table.at(offset - 1, i)
    }

    private fun xlookup(a: Args): EvalValue {
        val keys = a.range(1); val out = a.range(2); val key = a.any(0)
        val mode = a.int(4, 0)
        val list = if (a.int(5, 1) < 0) keys.values.asReversed() else keys.values
        fun nearest(sign: Int): Int? = list.withIndex().filter { sameKind(key, it.value) && ev.order(it.value, key).sign == sign }
            .let { c -> if (sign < 0) c.maxWithOrNull { p, q -> ev.order(p.value, q.value) } else c.minWithOrNull { p, q -> ev.order(p.value, q.value) } }?.index
        val plain = if (mode == 2) matchExact(key, list) else list.indexOfFirst { sameKind(key, it) && ev.order(it, key) == 0 }.takeIf { it >= 0 }
        val hit = plain ?: when (mode) { -1 -> nearest(-1); 1 -> nearest(1); else -> null }
        if (hit == null) return if (a.size > 3 && a.has(3)) a.any(3) else fail("#N/A")
        val i = if (list === keys.values) hit else list.lastIndex - hit
        val keysAreColumn = keys.cols == 1
        if (keysAreColumn && out.rows == keys.rows) return EvalValue.Range((0 until out.cols).map { out.at(i, it) }, out.cols).unwrap()
        if (!keysAreColumn && out.cols == keys.cols) return EvalValue.Range((0 until out.rows).map { out.at(it, i) }, 1).unwrap()
        fail("#VALUE!")
    }

    private fun index(a: Args): EvalValue {
        val r = a.range(0); var row = a.nonNegative(1, 0); var col = a.nonNegative(2, 0)
        if (a.size == 2 && r.rows == 1) { col = row; row = 1 }
        if (row > r.rows || col > r.cols) fail("#REF!")
        if (row == 0 && col == 0) return r.unwrap()
        if (row == 0) return EvalValue.Range((0 until r.rows).map { r.at(it, col - 1) }, 1).unwrap()
        if (col == 0) return EvalValue.Range((0 until r.cols).map { r.at(row - 1, it) }, r.cols).unwrap()
        return r.at(row - 1, col - 1)
    }

    private fun EvalValue.Range.unwrap(): EvalValue = if (values.size == 1) values[0] else this

    private fun payment(r: Double, n: Double, pv: Double, fv: Double, begin: Boolean): Double {
        if (n == 0.0) fail("#NUM!")
        if (r == 0.0) return -(pv + fv) / n
        val growth = (1 + r).pow(n)
        return -(pv * growth + fv) * r / ((growth - 1) * (1 + if (begin) r else 0.0))
    }

    private fun futureValue(r: Double, n: Double, pmt: Double, pv: Double, begin: Boolean): Double {
        if (r == 0.0) return -(pv + pmt * n)
        val growth = (1 + r).pow(n)
        return -(pv * growth + pmt * (1 + if (begin) r else 0.0) * (growth - 1) / r)
    }

    /** Newton's method, falling back to a bracketed bisection when it wanders off. */
    private fun solve(guess: Double, f: (Double) -> Double): EvalValue {
        var r = guess
        repeat(60) {
            val y = f(r); if (!y.isFinite()) return@repeat
            val slope = (f(r + 1e-6) - f(r - 1e-6)) / 2e-6
            if (slope == 0.0 || !slope.isFinite()) return@repeat
            val next = r - y / slope
            if (abs(next - r) < 1e-11 && next > -1) return num(next)
            r = if (next <= -1 || !next.isFinite()) (r - 0.99) / 2 else next
        }
        val grid = listOf(-0.99, -0.9, -0.5, -0.2, 0.0, 0.05, 0.1, 0.25, 0.5, 1.0, 2.0, 5.0, 10.0)
        for ((lo0, hi0) in grid.zipWithNext()) {
            var lo = lo0; var hi = hi0
            if (f(lo).sign == f(hi).sign) continue
            repeat(200) { val mid = (lo + hi) / 2; if (f(mid).sign == f(lo).sign) lo = mid else hi = mid }
            return num((lo + hi) / 2)
        }
        fail("#NUM!")
    }

    companion object {
        /** Functions that skip or inspect error cells inside a range instead of returning the first one. */
        private val ERROR_TOLERANT = setOf(
            "COUNT", "COUNTA", "COUNTBLANK", "COUNTIF", "COUNTIFS", "SUMIF", "SUMIFS", "AVERAGEIF", "AVERAGEIFS", "MAXIFS", "MINIFS",
            "VLOOKUP", "HLOOKUP", "LOOKUP", "XLOOKUP", "MATCH", "INDEX", "ROWS", "COLUMNS",
        )

        val NAMES: Set<String> = """
            SUM PRODUCT SUMSQ SUMPRODUCT SUBTOTAL ABS SIGN SQRT INT TRUNC ROUND ROUNDUP ROUNDDOWN MROUND CEILING FLOOR EVEN ODD MOD QUOTIENT POWER
            EXP LN LOG10 LOG PI SIN COS TAN ASIN ACOS ATAN ATAN2 DEGREES RADIANS FACT COMBIN PERMUT GCD LCM RAND RANDBETWEEN
            AVERAGE AVERAGEA MIN MAX COUNT COUNTA COUNTBLANK MEDIAN MODE MODE.SNGL VAR VAR.S VARP VAR.P STDEV STDEV.S STDEVP STDEV.P LARGE SMALL
            RANK RANK.EQ PERCENTILE PERCENTILE.INC QUARTILE QUARTILE.INC GEOMEAN CORREL COUNTIF SUMIF AVERAGEIF COUNTIFS SUMIFS AVERAGEIFS MAXIFS MINIFS
            AND OR XOR NOT TRUE FALSE LEN UPPER LOWER PROPER TRIM CLEAN CONCAT CONCATENATE TEXTJOIN LEFT RIGHT MID FIND SEARCH SUBSTITUTE REPLACE REPT
            EXACT VALUE TEXT CHAR CODE T N TODAY NOW DATE TIME DATEVALUE TIMEVALUE YEAR MONTH DAY HOUR MINUTE SECOND WEEKDAY WEEKNUM ISOWEEKNUM EDATE
            EOMONTH DAYS DATEDIF NETWORKDAYS WORKDAY VLOOKUP HLOOKUP LOOKUP XLOOKUP MATCH INDEX ROWS COLUMNS PMT PV FV NPER IPMT PPMT RATE NPV IRR SLN
        """.trim().split(Regex("\\s+")).toSet()

        /** Excel stores functions added after 2007 with a prefix and shows #NAME? when it is missing. */
        val NEEDS_XLFN_PREFIX = setOf(
            "CONCAT", "TEXTJOIN", "IFS", "SWITCH", "XOR", "IFNA", "XLOOKUP", "MAXIFS", "MINIFS", "DAYS", "ISOWEEKNUM",
            "MODE.SNGL", "VAR.S", "VAR.P", "STDEV.S", "STDEV.P", "RANK.EQ", "PERCENTILE.INC", "QUARTILE.INC",
        )

        /** Spreadsheet wildcards: `*` any text, `?` one character, `~` escapes the next character. */
        fun wildcard(pattern: String, whole: Boolean): Regex {
            val out = StringBuilder(if (whole) "^" else "")
            var i = 0
            while (i < pattern.length) {
                val ch = pattern[i]
                when {
                    ch == '~' && i + 1 < pattern.length -> { out.append(Regex.escape(pattern[i + 1].toString())); i++ }
                    ch == '*' -> out.append(".*")
                    ch == '?' -> out.append('.')
                    else -> out.append(Regex.escape(ch.toString()))
                }
                i++
            }
            if (whole) out.append('$')
            return Regex(out.toString(), setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        }
    }
}
