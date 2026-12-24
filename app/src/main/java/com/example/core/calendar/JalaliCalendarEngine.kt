package com.example.core.calendar

import java.util.Calendar
import java.util.TimeZone

/**
 * Pure-Kotlin Gregorian date model (API 24+ safe without java.time desugaring).
 */
data class SimpleDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int    // 1..31
) : Comparable<SimpleDate> {

    override fun compareTo(other: SimpleDate): Int =
        compareValuesBy(this, other, SimpleDate::year, SimpleDate::month, SimpleDate::day)

    fun toIsoString(): String = "%04d-%02d-%02d".format(year, month, day)

    fun dayOfWeek(): Int {
        // Returns 1=Sunday, 2=Monday, ..., 7=Saturday (Calendar convention)
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            set(year, month - 1, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.get(Calendar.DAY_OF_WEEK)
    }

    fun plusDays(days: Int): SimpleDate {
        val cal = Calendar.getInstance(TimeZone.getDefault()).apply {
            set(year, month - 1, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, days)
        }
        return SimpleDate(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    companion object {
        fun today(): SimpleDate {
            val cal = Calendar.getInstance()
            return SimpleDate(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        fun fromEpochMillis(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): SimpleDate {
            val cal = Calendar.getInstance(timeZone).apply {
                timeInMillis = epochMillis
            }
            return SimpleDate(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
            )
        }

        fun parseIso(iso: String): SimpleDate? {
            val clean = JalaliCalendarEngine.toEnglishDigits(iso.trim())
            val m = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$").matchEntire(clean) ?: return null
            val y = m.groupValues[1].toIntOrNull() ?: return null
            val mo = m.groupValues[2].toIntOrNull() ?: return null
            val d = m.groupValues[3].toIntOrNull() ?: return null
            if (y !in 1..9999 || mo !in 1..12) return null
            val maxDay = when (mo) {
                2 -> if (isGregorianLeapYear(y)) 29 else 28
                4, 6, 9, 11 -> 30
                else -> 31
            }
            if (d !in 1..maxDay) return null
            return SimpleDate(y, mo, d)
        }

        private fun isGregorianLeapYear(year: Int): Boolean =
            (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

        fun toEpochMillis(
            date: SimpleDate,
            minuteOfDay: Int,
            timeZone: TimeZone = TimeZone.getDefault()
        ): Long {
            val cal = Calendar.getInstance(timeZone).apply {
                set(Calendar.YEAR, date.year)
                set(Calendar.MONTH, date.month - 1)
                set(Calendar.DAY_OF_MONTH, date.day)
                set(Calendar.HOUR_OF_DAY, minuteOfDay / 60)
                set(Calendar.MINUTE, minuteOfDay % 60)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return cal.timeInMillis
        }

        fun minuteOfDayFromEpoch(epochMillis: Long, timeZone: TimeZone = TimeZone.getDefault()): Int {
            val cal = Calendar.getInstance(timeZone).apply { timeInMillis = epochMillis }
            return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        }
    }
}

data class JalaliDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int    // 1..31
) : Comparable<JalaliDate> {

    override fun compareTo(other: JalaliDate): Int =
        compareValuesBy(this, other, JalaliDate::year, JalaliDate::month, JalaliDate::day)

    fun formatSlash(usePersianDigits: Boolean = false): String {
        val raw = "%04d/%02d/%02d".format(year, month, day)
        return if (usePersianDigits) JalaliCalendarEngine.toPersianDigits(raw) else raw
    }

    fun formatDisplay(isPersian: Boolean, usePersianDigits: Boolean): String {
        val monthName = if (isPersian) {
            JalaliCalendarEngine.persianMonthName(month)
        } else {
            JalaliCalendarEngine.englishMonthName(month)
        }
        val raw = "$day $monthName $year"
        return if (usePersianDigits) JalaliCalendarEngine.toPersianDigits(raw) else raw
    }

    companion object {
        fun parseSlash(text: String): JalaliDate? {
            val clean = JalaliCalendarEngine.toEnglishDigits(text.trim()).replace('-', '/')
            val m = Regex("^(\\d{4})/(\\d{1,2})/(\\d{1,2})$").matchEntire(clean) ?: return null
            val y = m.groupValues[1].toIntOrNull() ?: return null
            val mo = m.groupValues[2].toIntOrNull() ?: return null
            val d = m.groupValues[3].toIntOrNull() ?: return null
            return if (JalaliCalendarEngine.isValidJalaliDate(y, mo, d)) JalaliDate(y, mo, d) else null
        }
    }
}

data class JalaliMonthBounds(
    val year: Int,
    val month: Int,
    val lengthDays: Int,
    val startGregorian: SimpleDate,
    val endGregorian: SimpleDate
)

/**
 * Algorithmic Jalali/Gregorian conversion using Borkowski break-table (-61 to 3177 AP).
 */
object JalaliCalendarEngine {

    private val BREAKS = intArrayOf(
        -61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181,
        1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178
    )

    val PERSIAN_MONTH_NAMES = listOf(
        "فروردین", "اردیبهشت", "خرداد",
        "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر",
        "دی", "بهمن", "اسفند"
    )

    val ENGLISH_JALALI_MONTH_NAMES = listOf(
        "Farvardin", "Ordibehesht", "Khordad",
        "Tir", "Mordad", "Shahrivar",
        "Mehr", "Aban", "Azar",
        "Dey", "Bahman", "Esfand"
    )

    val PERSIAN_WEEKDAY_NAMES = listOf(
        "شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنجشنبه", "جمعه"
    )

    val ENGLISH_WEEKDAY_NAMES = listOf(
        "Saturday", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday"
    )

    val PERSIAN_WEEKDAY_SHORT = listOf("ش", "ی", "د", "س", "چ", "پ", "ج")
    val ENGLISH_WEEKDAY_SHORT = listOf("Sa", "Su", "Mo", "Tu", "We", "Th", "Fr")

    private data class JalCalResult(val leap: Int, val gy: Int, val march: Int)

    private fun jalCal(jy: Int): JalCalResult {
        require(jy >= BREAKS.first() && jy < BREAKS.last()) {
            "Jalali year out of supported algorithmic range: $jy"
        }
        val gy = jy + 621
        var leapJ = -14
        var jp = BREAKS[0]
        var jump = 0
        for (i in 1 until BREAKS.size) {
            val jm = BREAKS[i]
            jump = jm - jp
            if (jy < jm) break
            leapJ += (jump / 33) * 8 + ((jump % 33) / 4)
            jp = jm
        }
        var n = jy - jp
        leapJ += (n / 33) * 8 + (((n % 33) + 3) / 4)
        if ((jump % 33) == 4 && (jump - n) == 4) {
            leapJ += 1
        }
        val leapG = (gy / 4) - (((gy / 100) + 1) * 3) / 4 - 150
        val march = 20 + leapJ - leapG
        if (jump - n < 6) {
            n = n - jump + ((jump + 4) / 33) * 33
        }
        var leap = (((n + 1) % 33) - 1) % 4
        if (leap == -1) leap = 4
        return JalCalResult(leap = leap, gy = gy, march = march)
    }

    fun isLeapYear(jalaliYear: Int): Boolean = jalCal(jalaliYear).leap == 0

    fun monthLength(jalaliYear: Int, jalaliMonth: Int): Int {
        require(jalaliMonth in 1..12) { "Invalid Jalali month: $jalaliMonth" }
        return when {
            jalaliMonth <= 6 -> 31
            jalaliMonth <= 11 -> 30
            isLeapYear(jalaliYear) -> 30
            else -> 29
        }
    }

    fun isValidJalaliDate(year: Int, month: Int, day: Int): Boolean {
        if (year < BREAKS.first() || year >= BREAKS.last()) return false
        if (month !in 1..12) return false
        return day in 1..monthLength(year, month)
    }

    private fun gregorianToJdn(gy: Int, gm: Int, gd: Int): Int {
        var d = ((gy + (gm - 8) / 6 + 100100) * 1461) / 4 +
            (153 * ((gm + 9) % 12) + 2) / 5 + gd - 34840408
        d -= (((gy + 100100 + (gm - 8) / 6) / 100) * 3) / 4 - 752
        return d
    }

    private fun jdnToGregorian(jdn: Int): SimpleDate {
        var j = 4 * jdn + 139361631
        j += (((4 * jdn + 183187720) / 146097) * 3) / 4 * 4 - 3908
        val i = ((j % 1461) / 4) * 5 + 308
        val gd = (i % 153) / 5 + 1
        val gm = ((i / 153) % 12) + 1
        val gy = j / 1461 - 100100 + (8 - gm) / 6
        return SimpleDate(gy, gm, gd)
    }

    fun toGregorian(jalali: JalaliDate): SimpleDate {
        require(isValidJalaliDate(jalali.year, jalali.month, jalali.day)) {
            "Invalid Jalali date: $jalali"
        }
        val cal = jalCal(jalali.year)
        val jdn = gregorianToJdn(cal.gy, 3, cal.march) +
            (jalali.month - 1) * 31 - (jalali.month / 7) * (jalali.month - 7) + jalali.day - 1
        return jdnToGregorian(jdn)
    }

    fun fromGregorian(date: SimpleDate): JalaliDate {
        val jdn = gregorianToJdn(date.year, date.month, date.day)
        var jy = date.year - 621
        val cal = jalCal(jy)
        val jdn1f = gregorianToJdn(date.year, 3, cal.march)
        var k = jdn - jdn1f
        if (k >= 0) {
            if (k <= 185) {
                val jm = 1 + k / 31
                val jd = (k % 31) + 1
                return JalaliDate(jy, jm, jd)
            } else {
                k -= 186
            }
        } else {
            jy -= 1
            k += 179
            if (cal.leap == 1) k += 1
        }
        val jm = 7 + k / 30
        val jd = (k % 30) + 1
        return JalaliDate(jy, jm, jd)
    }

    fun monthBounds(jalaliYear: Int, jalaliMonth: Int): JalaliMonthBounds {
        val len = monthLength(jalaliYear, jalaliMonth)
        val start = toGregorian(JalaliDate(jalaliYear, jalaliMonth, 1))
        val end = toGregorian(JalaliDate(jalaliYear, jalaliMonth, len))
        return JalaliMonthBounds(jalaliYear, jalaliMonth, len, start, end)
    }

    /** Returns 0 = Saturday .. 6 = Friday (Persian week order). */
    fun persianDayOfWeekIndex(date: SimpleDate): Int = when (date.dayOfWeek()) {
        Calendar.SATURDAY -> 0
        Calendar.SUNDAY -> 1
        Calendar.MONDAY -> 2
        Calendar.TUESDAY -> 3
        Calendar.WEDNESDAY -> 4
        Calendar.THURSDAY -> 5
        Calendar.FRIDAY -> 6
        else -> 0
    }

    fun weekdayName(date: SimpleDate, isPersian: Boolean): String {
        val idx = persianDayOfWeekIndex(date)
        return if (isPersian) PERSIAN_WEEKDAY_NAMES[idx] else ENGLISH_WEEKDAY_NAMES[idx]
    }

    fun persianMonthName(month: Int): String = PERSIAN_MONTH_NAMES[month.coerceIn(1, 12) - 1]
    fun englishMonthName(month: Int): String = ENGLISH_JALALI_MONTH_NAMES[month.coerceIn(1, 12) - 1]

    fun todayJalali(): JalaliDate = fromGregorian(SimpleDate.today())

    fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(if (ch in '0'..'9') ('۰' + (ch - '0')) else ch)
        }
        return sb.toString()
    }

    fun toEnglishDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            sb.append(
                when (ch) {
                    in '۰'..'۹' -> ('0' + (ch - '۰'))
                    in '٠'..'٩' -> ('0' + (ch - '٠'))
                    else -> ch
                }
            )
        }
        return sb.toString()
    }
}
