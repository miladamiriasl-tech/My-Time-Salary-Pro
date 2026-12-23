package com.example.core.common

import com.example.core.calendar.JalaliCalendarEngine
import java.security.MessageDigest
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import java.util.UUID

object Formatters {
    private val decimalSymbols = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ','
    }

    fun formatDigits(text: String, usePersianDigits: Boolean): String =
        if (usePersianDigits) JalaliCalendarEngine.toPersianDigits(text)
        else JalaliCalendarEngine.toEnglishDigits(text)

    fun formatNumber(value: Long, usePersianDigits: Boolean): String {
        val formatted = DecimalFormat("#,##0", decimalSymbols).format(value)
        return formatDigits(formatted, usePersianDigits)
    }

    fun formatMoney(
        minorUnits: Long,
        currencyCode: String,
        isPersian: Boolean,
        usePersianDigits: Boolean
    ): String {
        val displayAmount = if (currencyCode == "IRT") minorUnits / 10L else minorUnits
        val unitLabel = when (currencyCode) {
            "IRT" -> if (isPersian) "تومان" else "IRT"
            else -> if (isPersian) "ریال" else "IRR"
        }
        return "${formatNumber(displayAmount, usePersianDigits)} $unitLabel"
    }

    fun formatMinutesAsHm(totalMinutes: Int, usePersianDigits: Boolean): String {
        val safe = totalMinutes.coerceAtLeast(0)
        val h = safe / 60
        val m = safe % 60
        return formatDigits("%02d:%02d".format(h, m), usePersianDigits)
    }

    fun formatSecondsAsHms(totalSeconds: Long, usePersianDigits: Boolean): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val h = safe / 3600L
        val m = (safe % 3600L) / 60L
        val s = safe % 60L
        return formatDigits("%02d:%02d:%02d".format(h, m, s), usePersianDigits)
    }

    fun formatMinuteOfDay(minuteOfDay: Int, use24Hour: Boolean, usePersianDigits: Boolean): String {
        val norm = ((minuteOfDay % 1440) + 1440) % 1440
        val h24 = norm / 60
        val m = norm % 60
        val raw = if (use24Hour) {
            "%02d:%02d".format(h24, m)
        } else {
            val h12 = if (h24 % 12 == 0) 12 else h24 % 12
            val suffix = if (h24 < 12) "AM" else "PM"
            "%02d:%02d %s".format(h12, m, suffix)
        }
        return formatDigits(raw, usePersianDigits)
    }

    fun parseTimeToMinutes(raw: String): Int? {
        val clean = JalaliCalendarEngine.toEnglishDigits(raw.trim())
        val match = Regex("^(\\d{1,2}):(\\d{2})$").matchEntire(clean) ?: return null
        val h = match.groupValues[1].toIntOrNull() ?: return null
        val m = match.groupValues[2].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun formatBpsAsPercent(bps: Int, usePersianDigits: Boolean): String {
        val pct = bps / 100.0
        val text = if (bps % 100 == 0) "${bps / 100}%" else "%.2f%%".format(Locale.US, pct)
        return formatDigits(text, usePersianDigits)
    }

    fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun newId(): String = UUID.randomUUID().toString()
}
