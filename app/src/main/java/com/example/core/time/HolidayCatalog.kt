package com.example.core.time

import java.util.Calendar
import java.util.TimeZone

data class HolidayEntry(
    val countryCode: String,
    val titleAr: String,
    val titleEn: String,
    val epochDay: Long
)

data class HolidayPresetOption(
    val code: String,
    val nameAr: String,
    val nameEn: String
)

object HolidayCatalog {
    const val MAX_SELECTED_COUNTRIES = 2

    val availableCountries: List<HolidayPresetOption> = listOf(
        HolidayPresetOption("EG", "مصر", "Egypt"),
        HolidayPresetOption("SA", "السعودية", "Saudi Arabia"),
        HolidayPresetOption("AE", "الإمارات", "UAE"),
        HolidayPresetOption("INTL", "مناسبات عالمية", "International")
    )

    fun holidaysForYear(year: Int, selectedCountries: Set<String>): List<HolidayEntry> {
        val active = selectedCountries.take(MAX_SELECTED_COUNTRIES).toSet()
        if (active.isEmpty()) return emptyList()
        val list = mutableListOf<HolidayEntry>()

        if ("EG" in active) {
            list += fixed("EG", "رأس السنة الميلادية", "New Year's Day", year, Calendar.JANUARY, 1)
            list += fixed("EG", "عيد الميلاد المجيد", "Coptic Christmas", year, Calendar.JANUARY, 7)
            list += fixed("EG", "ثورة ٢٥ يناير وعيد الشرطة", "Revolution & Police Day", year, Calendar.JANUARY, 25)
            list += fixed("EG", "عيد تحرير سيناء", "Sinai Liberation Day", year, Calendar.APRIL, 25)
            list += fixed("EG", "عيد العمال", "Labor Day", year, Calendar.MAY, 1)
            list += fixed("EG", "ثورة ٣٠ يونيو", "June 30 Revolution", year, Calendar.JUNE, 30)
            list += fixed("EG", "ثورة ٢٣ يوليو", "July 23 Revolution", year, Calendar.JULY, 23)
            list += fixed("EG", "عيد القوات المسلحة (٦ أكتوبر)", "Armed Forces Day", year, Calendar.OCTOBER, 6)
            shamElNessimForYear(year)?.let {
                list += HolidayEntry("EG", "شم النسيم", "Sham El-Nessim", it)
            }
            list += islamicHolidays("EG", year)
        }

        if ("SA" in active) {
            list += fixed("SA", "يوم التأسيس السعودي", "Saudi Founding Day", year, Calendar.FEBRUARY, 22)
            list += fixed("SA", "اليوم الوطني السعودي", "Saudi National Day", year, Calendar.SEPTEMBER, 23)
            list += islamicHolidays("SA", year)
        }

        if ("AE" in active) {
            list += fixed("AE", "يوم الشهيد الإماراتي", "UAE Commemoration Day", year, Calendar.NOVEMBER, 30)
            list += fixed("AE", "اليوم الوطني الإماراتي", "UAE National Day", year, Calendar.DECEMBER, 2)
            list += islamicHolidays("AE", year)
        }

        if ("INTL" in active) {
            list += fixed("INTL", "رأس السنة الجديدة", "New Year's Day", year, Calendar.JANUARY, 1)
            list += fixed("INTL", "عيد الحب (الفلانتين)", "Valentine's Day", year, Calendar.FEBRUARY, 14)
            list += fixed("INTL", "اليوم العالمي للمرأة", "International Women's Day", year, Calendar.MARCH, 8)
            list += fixed("INTL", "عيد الأم", "Mother's Day", year, Calendar.MARCH, 21)
            list += fixed("INTL", "اليوم العالمي للحب", "International Kissing Day", year, Calendar.JULY, 6)
            list += fixed("INTL", "ليلة رأس السنة", "New Year's Eve", year, Calendar.DECEMBER, 31)
        }

        return list.distinctBy { "${it.epochDay}|${it.titleEn}" }.sortedBy { it.epochDay }
    }

    fun holidaysForMonth(
        year: Int,
        monthZeroBased: Int,
        selectedCountries: Set<String>
    ): Map<Long, List<HolidayEntry>> {
        if (selectedCountries.isEmpty()) return emptyMap()
        val startEpoch = EpochDayUtils.ymdToEpochDay(year, monthZeroBased, 1)
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, monthZeroBased, 1, 0, 0, 0)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val endEpoch = startEpoch + (maxDay - 1)
        return holidaysForYear(year, selectedCountries)
            .filter { it.epochDay in startEpoch..endEpoch }
            .groupBy { it.epochDay }
    }

    private fun fixed(
        countryCode: String,
        titleAr: String,
        titleEn: String,
        year: Int,
        monthZeroBased: Int,
        dayOfMonth: Int
    ): HolidayEntry = HolidayEntry(
        countryCode = countryCode,
        titleAr = titleAr,
        titleEn = titleEn,
        epochDay = EpochDayUtils.ymdToEpochDay(year, monthZeroBased, dayOfMonth)
    )

    private fun shamElNessimForYear(year: Int): Long? = when (year) {
        2024 -> EpochDayUtils.ymdToEpochDay(2024, Calendar.MAY, 6)
        2025 -> EpochDayUtils.ymdToEpochDay(2025, Calendar.APRIL, 21)
        2026 -> EpochDayUtils.ymdToEpochDay(2026, Calendar.APRIL, 13)
        2027 -> EpochDayUtils.ymdToEpochDay(2027, Calendar.MAY, 3)
        2028 -> EpochDayUtils.ymdToEpochDay(2028, Calendar.APRIL, 17)
        2029 -> EpochDayUtils.ymdToEpochDay(2029, Calendar.APRIL, 9)
        2030 -> EpochDayUtils.ymdToEpochDay(2030, Calendar.APRIL, 29)
        else -> null
    }

    private fun islamicHolidays(country: String, year: Int): List<HolidayEntry> {
        val out = mutableListOf<HolidayEntry>()
        val fitrStart = when (year) {
            2024 -> EpochDayUtils.ymdToEpochDay(2024, Calendar.APRIL, 10)
            2025 -> EpochDayUtils.ymdToEpochDay(2025, Calendar.MARCH, 30)
            2026 -> EpochDayUtils.ymdToEpochDay(2026, Calendar.MARCH, 20)
            2027 -> EpochDayUtils.ymdToEpochDay(2027, Calendar.MARCH, 9)
            2028 -> EpochDayUtils.ymdToEpochDay(2028, Calendar.FEBRUARY, 26)
            2029 -> EpochDayUtils.ymdToEpochDay(2029, Calendar.FEBRUARY, 14)
            2030 -> EpochDayUtils.ymdToEpochDay(2030, Calendar.FEBRUARY, 4)
            else -> null
        }
        if (fitrStart != null) {
            out += HolidayEntry(country, "عيد الفطر المبارك", "Eid al-Fitr", fitrStart)
        }

        val adhaStart = when (year) {
            2024 -> EpochDayUtils.ymdToEpochDay(2024, Calendar.JUNE, 16)
            2025 -> EpochDayUtils.ymdToEpochDay(2025, Calendar.JUNE, 6)
            2026 -> EpochDayUtils.ymdToEpochDay(2026, Calendar.MAY, 27)
            2027 -> EpochDayUtils.ymdToEpochDay(2027, Calendar.MAY, 16)
            2028 -> EpochDayUtils.ymdToEpochDay(2028, Calendar.MAY, 5)
            2029 -> EpochDayUtils.ymdToEpochDay(2029, Calendar.APRIL, 24)
            2030 -> EpochDayUtils.ymdToEpochDay(2030, Calendar.APRIL, 13)
            else -> null
        }
        if (adhaStart != null) {
            out += HolidayEntry(country, "وقفة عرفات", "Day of Arafat", adhaStart - 1L)
            out += HolidayEntry(country, "عيد الأضحى المبارك", "Eid al-Adha", adhaStart)
        }

        val hijriNewYear = when (year) {
            2024 -> EpochDayUtils.ymdToEpochDay(2024, Calendar.JULY, 7)
            2025 -> EpochDayUtils.ymdToEpochDay(2025, Calendar.JUNE, 26)
            2026 -> EpochDayUtils.ymdToEpochDay(2026, Calendar.JUNE, 16)
            2027 -> EpochDayUtils.ymdToEpochDay(2027, Calendar.JUNE, 6)
            2028 -> EpochDayUtils.ymdToEpochDay(2028, Calendar.MAY, 25)
            2029 -> EpochDayUtils.ymdToEpochDay(2029, Calendar.MAY, 14)
            2030 -> EpochDayUtils.ymdToEpochDay(2030, Calendar.MAY, 4)
            else -> null
        }
        if (hijriNewYear != null) {
            out += HolidayEntry(country, "رأس السنة الهجرية", "Islamic New Year", hijriNewYear)
        }

        val mawlid = when (year) {
            2024 -> EpochDayUtils.ymdToEpochDay(2024, Calendar.SEPTEMBER, 15)
            2025 -> EpochDayUtils.ymdToEpochDay(2025, Calendar.SEPTEMBER, 4)
            2026 -> EpochDayUtils.ymdToEpochDay(2026, Calendar.AUGUST, 25)
            2027 -> EpochDayUtils.ymdToEpochDay(2027, Calendar.AUGUST, 14)
            2028 -> EpochDayUtils.ymdToEpochDay(2028, Calendar.AUGUST, 2)
            2029 -> EpochDayUtils.ymdToEpochDay(2029, Calendar.JULY, 23)
            2030 -> EpochDayUtils.ymdToEpochDay(2030, Calendar.JULY, 12)
            else -> null
        }
        if (mawlid != null) {
            out += HolidayEntry(country, "المولد النبوي الشريف", "Prophet's Birthday", mawlid)
        }
        return out
    }
}
