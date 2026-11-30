package com.muss.app.core.format

import java.net.URLEncoder
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object Formatters {
    private val enSymbols = DecimalFormatSymbols(Locale.US)
    private val fmt2 = DecimalFormat("#,##0.##", enSymbols)
    private val fmt0 = DecimalFormat("#,##0", enSymbols)
    private val fmt3 = DecimalFormat("#,##0.###", enSymbols)

    val ARABIC_MONTHS = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"
    )

    fun r2(n: Double): Double = (n * 100.0).roundToLong() / 100.0
    fun r3(n: Double): Double = (n * 1000.0).roundToLong() / 1000.0

    fun fmt(n: Double, maxDecimals: Int = 2): String {
        val rounded = if (maxDecimals == 0) n.roundToLong().toDouble() else r2(n)
        return when (maxDecimals) {
            0 -> fmt0.format(rounded)
            3 -> fmt3.format(r3(n))
            else -> fmt2.format(rounded)
        }
    }

    fun fmtQ(n: Double): String = fmt3.format(r3(n))

    fun compact(n: Double): String =
        if (abs(n) >= 1000.0) String.format(Locale.US, "%.1fk", n / 1000.0)
        else n.roundToInt().toString()

    fun parseNum(raw: String): Double {
        val ascii = raw.map { ch ->
            when (ch) {
                in '\u0660'..'\u0669' -> ('0'.code + (ch.code - '\u0660'.code)).toChar()
                in '\u06F0'..'\u06F9' -> ('0'.code + (ch.code - '\u06F0'.code)).toChar()
                else -> ch
            }
        }.joinToString("").replace(Regex("[^\\d.]"), "")
        return (ascii.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0)
    }

    fun uid(prefix: String = ""): String {
        val ts = System.currentTimeMillis().toString(36)
        val rand = ((Math.random() * 1679616).toInt()).toString(36).padStart(4, '0')
        return if (prefix.isNotEmpty()) "$prefix$ts$rand" else "$ts$rand"
    }

    fun todayIso(): String {
        val cal = Calendar.getInstance()
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun daysAgoIso(days: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_MONTH, -days)
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun dnum(isoDate: String): Long {
        val parts = isoDate.split("-")
        if (parts.size != 3) return 0L
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(parts[0].toIntOrNull() ?: 1970, (parts[1].toIntOrNull() ?: 1) - 1, parts[2].toIntOrNull() ?: 1)
        return (cal.timeInMillis / 86_400_000L)
    }

    fun daysBetween(targetIso: String, fromIso: String = todayIso()): Int =
        (dnum(targetIso) - dnum(fromIso)).toInt()

    fun addDays(isoDate: String, days: Int): String {
        val parts = isoDate.split("-")
        if (parts.size != 3) return isoDate
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(parts[0].toIntOrNull() ?: 1970, (parts[1].toIntOrNull() ?: 1) - 1, parts[2].toIntOrNull() ?: 1)
        cal.add(Calendar.DAY_OF_MONTH, days)
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun addMonths(isoDate: String, months: Int): String {
        val parts = isoDate.split("-")
        if (parts.size != 3) return isoDate
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.clear()
        val origDay = parts[2].toIntOrNull() ?: 1
        cal.set(parts[0].toIntOrNull() ?: 1970, (parts[1].toIntOrNull() ?: 1) - 1, 1)
        cal.add(Calendar.MONTH, months)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, minOf(origDay, maxDay))
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun dshow(isoDate: String): String {
        val parts = isoDate.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else isoDate
    }

    fun formatDateTime(millis: Long): String {
        val sdf = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
        return sdf.format(Date(millis))
    }

    fun waNum(raw: String?): String {
        var d = (raw ?: "").replace(Regex("\\D"), "")
        if (d.isEmpty()) return ""
        if (d.startsWith("00")) d = d.drop(2)
        if (d.startsWith("967")) return d
        if (d.startsWith("0")) d = d.drop(1)
        if (d.length == 9 && d.startsWith("7")) return "967$d"
        return d
    }

    fun waUrl(phone: String?, text: String = ""): String {
        val num = waNum(phone)
        val encoded = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
        return if (text.isBlank()) "https://wa.me/$num" else "https://wa.me/$num?text=$encoded"
    }

    fun moneyText(amount: Double, symbol: String, isUsd: Boolean = false, decimals: Int = 2): String {
        val formatted = fmt(abs(amount), decimals)
        val sign = if (amount < -0.004) "-" else ""
        return if (isUsd || symbol == "$") "$sign$symbol$formatted" else "$sign$formatted $symbol"
    }
}
