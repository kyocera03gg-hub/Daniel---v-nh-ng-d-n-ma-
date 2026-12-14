package com.example.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

enum class PeriodType(val label: String, val monthFactor: Double) {
    WEEK("Tuần", 7.0 / 30.4),
    MONTH("Tháng", 1.0),
    QUARTER("Quý", 3.0),
    YEAR("Năm", 12.0),
}

data class PeriodRange(
    val type: PeriodType,
    val start: String,
    val end: String,
    val days: Int,
    val label: String,
)

object DateUtils {
    private val viSymbols = DecimalFormatSymbols(Locale("vi", "VN")).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }
    private val intFormat = DecimalFormat("#,##0", viSymbols)

    fun fmtVnd(amount: Number): String = "${intFormat.format(amount.toDouble().roundToLong())} ₫"

    fun fmtCompact(amount: Double): String {
        val a = abs(amount)
        val s = if (amount < 0) "−" else ""
        return when {
            a >= 1_000_000_000 -> "$s${String.format(Locale("vi", "VN"), "%.2f", a / 1e9).trimEnd('0').trimEnd(',')} tỷ"
            a >= 1_000_000 -> "$s${String.format(Locale("vi", "VN"), "%.2f", a / 1e6).trimEnd('0').trimEnd(',')} tr"
            a >= 1_000 -> "$s${(a / 1e3).roundToLong()}k"
            else -> "$s${a.roundToLong()}"
        }
    }

    fun today(): String = ymd(Calendar.getInstance())

    fun ymd(cal: Calendar): String {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    fun parseDate(s: String): Calendar {
        val cal = Calendar.getInstance()
        cal.isLenient = false
        val parts = s.split("-")
        if (parts.size == 3) {
            cal.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt(), 0, 0, 0)
            cal.set(Calendar.MILLISECOND, 0)
        }
        return cal
    }

    fun isDate(s: String): Boolean {
        if (!Regex("""^\d{4}-\d{2}-\d{2}$""").matches(s)) return false
        return try {
            val parts = s.split("-").map { it.toInt() }
            val cal = Calendar.getInstance()
            cal.isLenient = false
            cal.set(parts[0], parts[1] - 1, parts[2], 0, 0, 0)
            cal.time
            true
        } catch (_: Exception) {
            false
        }
    }

    fun addDays(dateStr: String, delta: Int): String {
        val cal = parseDate(dateStr)
        cal.add(Calendar.DAY_OF_MONTH, delta)
        return ymd(cal)
    }

    fun daysBetween(a: String, b: String): Int {
        val ca = parseDate(a).timeInMillis
        val cb = parseDate(b).timeInMillis
        return Math.round((cb - ca) / 86_400_000.0).toInt()
    }

    fun monthsBetween(a: String, b: String): Int {
        val ca = parseDate(a)
        val cb = parseDate(b)
        val ym = (cb.get(Calendar.YEAR) - ca.get(Calendar.YEAR)) * 12 + (cb.get(Calendar.MONTH) - ca.get(Calendar.MONTH))
        return if (cb.get(Calendar.DAY_OF_MONTH) >= ca.get(Calendar.DAY_OF_MONTH)) ym else ym - 1
    }

    fun dmy(s: String): String {
        val p = s.split("-")
        return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else s
    }

    fun weekdayMon0(dateStr: String): Int {
        val dow = parseDate(dateStr).get(Calendar.DAY_OF_WEEK) // Sun=1 .. Sat=7
        return (dow + 5) % 7 // Mon=0 .. Sun=6
    }

    fun monthPhase(dateStr: String): Int {
        val dom = dateStr.substring(8, 10).toIntOrNull() ?: 15
        return if (dom <= 10) 0 else if (dom <= 20) 1 else 2
    }

    fun monthDate(year: Int, month0: Int, day: Int): String {
        val cal = Calendar.getInstance()
        cal.set(year, month0, 1, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val dim = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, day.coerceIn(1, dim))
        return ymd(cal)
    }

    fun nextDueDate(day: Int): String {
        val now = Calendar.getInstance()
        val y = now.get(Calendar.YEAR)
        val m = now.get(Calendar.MONTH)
        return if (day >= now.get(Calendar.DAY_OF_MONTH)) {
            monthDate(y, m, day)
        } else {
            monthDate(y, m + 1, day)
        }
    }

    fun periodRange(type: PeriodType, anchor: String): PeriodRange {
        val a = parseDate(anchor)
        val y = a.get(Calendar.YEAR)
        val m = a.get(Calendar.MONTH)
        val s = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val e = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        when (type) {
            PeriodType.WEEK -> {
                val wd = weekdayMon0(anchor)
                s.time = a.time
                s.add(Calendar.DAY_OF_MONTH, -wd)
                e.time = s.time
                e.add(Calendar.DAY_OF_MONTH, 6)
            }
            PeriodType.MONTH -> {
                s.set(y, m, 1)
                e.set(y, m, s.getActualMaximum(Calendar.DAY_OF_MONTH))
            }
            PeriodType.QUARTER -> {
                val q = (m / 3) * 3
                s.set(y, q, 1)
                e.set(y, q + 2, 1)
                e.set(Calendar.DAY_OF_MONTH, e.getActualMaximum(Calendar.DAY_OF_MONTH))
            }
            PeriodType.YEAR -> {
                s.set(y, 0, 1)
                e.set(y, 11, 31)
            }
        }
        val start = ymd(s)
        val end = ymd(e)
        val days = daysBetween(start, end) + 1
        val label = when (type) {
            PeriodType.WEEK -> "Tuần ${String.format(Locale.US, "%02d/%02d", s.get(Calendar.DAY_OF_MONTH), s.get(Calendar.MONTH) + 1)}"
            PeriodType.MONTH -> "Tháng ${String.format(Locale.US, "%02d/%04d", s.get(Calendar.MONTH) + 1, s.get(Calendar.YEAR))}"
            PeriodType.QUARTER -> "Quý ${s.get(Calendar.MONTH) / 3 + 1}/${s.get(Calendar.YEAR)}"
            PeriodType.YEAR -> "Năm ${s.get(Calendar.YEAR)}"
        }
        return PeriodRange(type, start, end, days, label)
    }

    fun shiftPeriod(type: PeriodType, anchor: String, k: Int): String {
        val a = parseDate(anchor)
        return when (type) {
            PeriodType.WEEK -> { a.add(Calendar.DAY_OF_MONTH, 7 * k); ymd(a) }
            PeriodType.MONTH -> { a.set(Calendar.DAY_OF_MONTH, 1); a.add(Calendar.MONTH, k); ymd(a) }
            PeriodType.QUARTER -> { a.set(Calendar.DAY_OF_MONTH, 1); a.add(Calendar.MONTH, 3 * k); ymd(a) }
            PeriodType.YEAR -> { a.set(a.get(Calendar.YEAR) + k, 0, 1); ymd(a) }
        }
    }

    fun buckets(type: PeriodType, anchor: String, count: Int): List<PeriodRange> =
        (0 until count).map { i -> periodRange(type, shiftPeriod(type, anchor, i - (count - 1))) }

    fun normalizeVi(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                'đ' -> sb.append('d')
                'Đ' -> sb.append('D')
                else -> {
                    val decomp = Normalizer.normalize(ch.toString(), Normalizer.Form.NFD)
                    sb.append(decomp[0])
                }
            }
        }
        return sb.toString().lowercase(Locale.ROOT)
    }

    fun parseHexColor(hex: String): Long {
        val clean = hex.removePrefix("#")
        return try {
            when (clean.length) {
                6 -> 0xFF000000L or clean.toLong(16)
                8 -> clean.toLong(16)
                else -> 0xFF64748BL
            }
        } catch (_: Exception) {
            0xFF64748BL
        }
    }
}
