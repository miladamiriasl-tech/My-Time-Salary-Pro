package com.example.core.calendar

import com.example.core.database.entity.HolidayCategory
import com.example.core.database.entity.HolidayEntity

/**
 * Official Iranian public holidays catalog:
 * - Fixed solar (Jalali) holidays generated for ANY year.
 * - Verified lunar (Hijri) + solar official calendars for 1404, 1405, and 1406.
 * Note: Lunar dates can occasionally shift by +/-1 day due to official moon sighting announcements;
 * users can always edit or archive any holiday in the app.
 */
object IranOfficialHolidays {

    private data class HolidaySeed(
        val jalaliMonth: Int,
        val jalaliDay: Int,
        val title: String
    )

    private val FIXED_SOLAR_HOLIDAYS = listOf(
        HolidaySeed(1, 1, "آغاز نوروز (اول عید نوروز)"),
        HolidaySeed(1, 2, "دوم عید نوروز"),
        HolidaySeed(1, 3, "سوم عید نوروز"),
        HolidaySeed(1, 4, "چهارم عید نوروز"),
        HolidaySeed(1, 12, "روز جمهوری اسلامی ایران"),
        HolidaySeed(1, 13, "روز طبیعت (سیزده‌به‌در)"),
        HolidaySeed(3, 14, "رحلت حضرت امام خمینی (ره)"),
        HolidaySeed(3, 15, "قیام ۱۵ خرداد"),
        HolidaySeed(11, 22, "پیروزی انقلاب اسلامی"),
        HolidaySeed(12, 29, "روز ملی شدن صنعت نفت ایران")
    )

    // Verified official Iranian holidays for 1404, 1405, 1406 (solar + Hijri merged cleanly)
    private val VERIFIED_YEAR_HOLIDAYS: Map<Int, List<HolidaySeed>> = mapOf(
        1404 to listOf(
            HolidaySeed(1, 1, "جشن نوروز / آغاز سال نو"),
            HolidaySeed(1, 2, "عید نوروز / شهادت حضرت علی (ع)"),
            HolidaySeed(1, 3, "عید نوروز"),
            HolidaySeed(1, 4, "عید نوروز"),
            HolidaySeed(1, 11, "عید سعید فطر"),
            HolidaySeed(1, 12, "روز جمهوری اسلامی / تعطیل عید فطر"),
            HolidaySeed(1, 13, "روز طبیعت (سیزده‌به‌در)"),
            HolidaySeed(2, 4, "شهادت امام جعفر صادق (ع)"),
            HolidaySeed(3, 14, "رحلت حضرت امام خمینی (ره)"),
            HolidaySeed(3, 15, "قیام ۱۵ خرداد"),
            HolidaySeed(3, 16, "عید سعید قربان"),
            HolidaySeed(3, 24, "عید سعید غدیر خم"),
            HolidaySeed(4, 14, "تاسوعای حسینی"),
            HolidaySeed(4, 15, "عاشورای حسینی"),
            HolidaySeed(5, 23, "اربعین حسینی"),
            HolidaySeed(5, 31, "رحلت رسول اکرم (ص) و شهادت امام حسن (ع)"),
            HolidaySeed(6, 2, "شهادت امام رضا (ع)"),
            HolidaySeed(6, 10, "شهادت امام حسن عسکری (ع)"),
            HolidaySeed(6, 19, "میلاد رسول اکرم (ص) و امام صادق (ع)"),
            HolidaySeed(9, 3, "شهادت حضرت فاطمه زهرا (س)"),
            HolidaySeed(10, 13, "ولادت امام علی (ع) و روز پدر"),
            HolidaySeed(10, 27, "مبعث حضرت رسول اکرم (ص)"),
            HolidaySeed(11, 15, "ولادت حضرت قائم (عج) / نیمه شعبان"),
            HolidaySeed(11, 22, "پیروزی انقلاب اسلامی"),
            HolidaySeed(12, 20, "شهادت حضرت علی (ع)"),
            HolidaySeed(12, 29, "روز ملی شدن صنعت نفت ایران")
        ),
        1405 to listOf(
            HolidaySeed(1, 1, "عید سعید فطر / آغاز نوروز"),
            HolidaySeed(1, 2, "تعطیل عید فطر / عید نوروز"),
            HolidaySeed(1, 3, "عید نوروز"),
            HolidaySeed(1, 4, "عید نوروز"),
            HolidaySeed(1, 12, "روز جمهوری اسلامی ایران"),
            HolidaySeed(1, 13, "روز طبیعت (سیزده‌به‌در)"),
            HolidaySeed(1, 25, "شهادت امام جعفر صادق (ع)"),
            HolidaySeed(3, 6, "عید سعید قربان"),
            HolidaySeed(3, 14, "رحلت امام خمینی (ره) / عید سعید غدیر خم"),
            HolidaySeed(3, 15, "قیام ۱۵ خرداد"),
            HolidaySeed(4, 3, "تاسوعای حسینی"),
            HolidaySeed(4, 4, "عاشورای حسینی"),
            HolidaySeed(5, 13, "اربعین حسینی"),
            HolidaySeed(5, 21, "رحلت رسول اکرم (ص) و شهادت امام حسن (ع)"),
            HolidaySeed(5, 22, "شهادت امام رضا (ع)"),
            HolidaySeed(5, 30, "شهادت امام حسن عسکری (ع)"),
            HolidaySeed(6, 8, "میلاد رسول اکرم (ص) و امام صادق (ع)"),
            HolidaySeed(8, 22, "شهادت حضرت فاطمه زهرا (س)"),
            HolidaySeed(10, 2, "ولادت امام علی (ع) و روز پدر"),
            HolidaySeed(10, 16, "مبعث حضرت رسول اکرم (ص)"),
            HolidaySeed(11, 4, "ولادت حضرت قائم (عج) / نیمه شعبان"),
            HolidaySeed(11, 22, "پیروزی انقلاب اسلامی"),
            HolidaySeed(12, 9, "شهادت حضرت علی (ع)"),
            HolidaySeed(12, 19, "عید سعید فطر"),
            HolidaySeed(12, 20, "تعطیل به مناسبت عید سعید فطر"),
            HolidaySeed(12, 29, "روز ملی شدن صنعت نفت ایران")
        ),
        1406 to listOf(
            HolidaySeed(1, 1, "آغاز نوروز"),
            HolidaySeed(1, 2, "عید نوروز"),
            HolidaySeed(1, 3, "عید نوروز"),
            HolidaySeed(1, 4, "عید نوروز"),
            HolidaySeed(1, 12, "روز جمهوری اسلامی ایران"),
            HolidaySeed(1, 13, "روز طبیعت (سیزده‌به‌در)"),
            HolidaySeed(1, 14, "شهادت امام جعفر صادق (ع)"),
            HolidaySeed(2, 27, "عید سعید قربان"),
            HolidaySeed(3, 4, "عید سعید غدیر خم"),
            HolidaySeed(3, 14, "رحلت حضرت امام خمینی (ره)"),
            HolidaySeed(3, 15, "قیام ۱۵ خرداد"),
            HolidaySeed(3, 24, "تاسوعای حسینی"),
            HolidaySeed(3, 25, "عاشورای حسینی"),
            HolidaySeed(5, 2, "اربعین حسینی"),
            HolidaySeed(5, 11, "رحلت رسول اکرم (ص) و شهادت امام حسن (ع)"),
            HolidaySeed(5, 12, "شهادت امام رضا (ع)"),
            HolidaySeed(5, 20, "شهادت امام حسن عسکری (ع)"),
            HolidaySeed(5, 29, "میلاد رسول اکرم (ص) و امام صادق (ع)"),
            HolidaySeed(8, 11, "شهادت حضرت فاطمه زهرا (س)"),
            HolidaySeed(9, 21, "ولادت امام علی (ع) و روز پدر"),
            HolidaySeed(10, 5, "مبعث حضرت رسول اکرم (ص)"),
            HolidaySeed(10, 23, "ولادت حضرت قائم (عج) / نیمه شعبان"),
            HolidaySeed(11, 22, "پیروزی انقلاب اسلامی"),
            HolidaySeed(11, 28, "شهادت حضرت علی (ع)"),
            HolidaySeed(12, 8, "عید سعید فطر"),
            HolidaySeed(12, 9, "تعطیل به مناسبت عید سعید فطر"),
            HolidaySeed(12, 29, "روز ملی شدن صنعت نفت ایران")
        )
    )

    fun holidaysForYear(jalaliYear: Int, companyId: String? = null): List<HolidayEntity> {
        val seeds = VERIFIED_YEAR_HOLIDAYS[jalaliYear]?.toMutableList() ?: FIXED_SOLAR_HOLIDAYS.toMutableList()
        // In leap years, 30 Esfand is also an official holiday in Iran.
        if (JalaliCalendarEngine.isLeapYear(jalaliYear) && seeds.none { it.jalaliMonth == 12 && it.jalaliDay == 30 }) {
            seeds.add(HolidaySeed(12, 30, "روز آخر سال (تعطیل رسمی کبیسه)"))
        }
        return seeds.mapNotNull { seed ->
            if (!JalaliCalendarEngine.isValidJalaliDate(jalaliYear, seed.jalaliMonth, seed.jalaliDay)) return@mapNotNull null
            val greg = JalaliCalendarEngine.toGregorian(JalaliDate(jalaliYear, seed.jalaliMonth, seed.jalaliDay))
            val iso = greg.toIsoString()
            HolidayEntity(
                id = "ir_official_${jalaliYear}_${seed.jalaliMonth}_${seed.jalaliDay}",
                companyId = companyId,
                dateIso = iso,
                title = seed.title,
                category = HolidayCategory.OFFICIAL,
                customWorkMultiplierBps = null,
                countsAsPaidDayOff = true,
                isArchived = false
            )
        }
    }

    fun defaultSeedHolidays(companyId: String? = null): List<HolidayEntity> =
        listOf(1404, 1405, 1406).flatMap { holidaysForYear(it, companyId) }
}
