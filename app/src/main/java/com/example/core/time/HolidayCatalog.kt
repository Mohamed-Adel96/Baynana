package com.example.core.time

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs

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
    const val MAX_SELECTED_COUNTRIES = 1

    private const val GOOGLE_EG_ICS_EN =
        "https://calendar.google.com/calendar/ical/en.eg%23holiday%40group.v.calendar.google.com/public/basic.ics"
    private const val GOOGLE_EG_ICS_AR =
        "https://calendar.google.com/calendar/ical/ar.eg%23holiday%40group.v.calendar.google.com/public/basic.ics"
    private const val CACHE_FILE_NAME = "holidays_eg_google_cache.json"
    private const val CACHE_TTL_MS = 7L * 24 * 60 * 60 * 1000L

    @Volatile
    private var googleEgyptHolidaysCache: List<HolidayEntry> = emptyList()

    @Volatile
    private var lastSyncAttemptMs: Long = 0L

    val holidayUpdateVersion = MutableStateFlow(0)

    val availableCountries: List<HolidayPresetOption> = listOf(
        HolidayPresetOption("EG", "مصر", "Egypt")
    )

    fun syncEgyptHolidaysFromGoogleAsync(context: Context, scope: CoroutineScope) {
        val now = System.currentTimeMillis()
        if (now - lastSyncAttemptMs < 60_000L && googleEgyptHolidaysCache.isNotEmpty()) return
        lastSyncAttemptMs = now
        scope.launch(Dispatchers.IO) {
            loadCachedEgyptHolidays(context)
            val cacheFile = File(context.filesDir, CACHE_FILE_NAME)
            val cacheFresh = cacheFile.exists() &&
                abs(now - cacheFile.lastModified()) < CACHE_TTL_MS &&
                googleEgyptHolidaysCache.isNotEmpty()
            if (cacheFresh) return@launch
            val fetched = fetchGoogleEgyptHolidays()
            if (fetched.isNotEmpty()) {
                googleEgyptHolidaysCache = fetched
                saveCachedEgyptHolidays(context, fetched)
                holidayUpdateVersion.value = holidayUpdateVersion.value + 1
            }
        }
    }

    internal fun loadCachedEgyptHolidays(context: Context) {
        runCatching {
            val file = File(context.filesDir, CACHE_FILE_NAME)
            if (!file.exists()) return
            val arr = JSONArray(file.readText())
            val out = mutableListOf<HolidayEntry>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val titleAr = obj.optString("titleAr").trim()
                val titleEn = obj.optString("titleEn").trim()
                val epochDay = obj.optLong("epochDay", Long.MIN_VALUE)
                if ((titleAr.isNotEmpty() || titleEn.isNotEmpty()) && epochDay != Long.MIN_VALUE) {
                    val normAr = normalizeHolidayTitleAr(titleAr.ifBlank { titleEn })
                    val normEn = normalizeHolidayTitleEn(titleEn.ifBlank { titleAr })
                    out += HolidayEntry(
                        countryCode = "EG",
                        titleAr = normAr,
                        titleEn = normEn,
                        epochDay = epochDay
                    )
                }
            }
            if (out.isNotEmpty()) {
                googleEgyptHolidaysCache = out
                holidayUpdateVersion.value = holidayUpdateVersion.value + 1
            }
        }
    }

    private fun saveCachedEgyptHolidays(context: Context, items: List<HolidayEntry>) {
        runCatching {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("titleAr", item.titleAr)
                        put("titleEn", item.titleEn)
                        put("epochDay", item.epochDay)
                    }
                )
            }
            File(context.filesDir, CACHE_FILE_NAME).writeText(arr.toString())
        }
    }

    private fun fetchGoogleEgyptHolidays(): List<HolidayEntry> {
        val enRaw = downloadText(GOOGLE_EG_ICS_EN)
        val arRaw = downloadText(GOOGLE_EG_ICS_AR)
        val enEvents = if (!enRaw.isNullOrBlank()) parseGoogleCalendarIcs(enRaw) else emptyList()
        val arEvents = if (!arRaw.isNullOrBlank()) parseGoogleCalendarIcs(arRaw) else emptyList()
        if (enEvents.isEmpty() && arEvents.isEmpty()) return emptyList()

        val arByDay = arEvents.groupBy { it.first }
        val enByDay = enEvents.groupBy { it.first }
        val allDays = (arByDay.keys + enByDay.keys).toSortedSet()
        val out = mutableListOf<HolidayEntry>()
        for (day in allDays) {
            val arList = arByDay[day].orEmpty()
            val enList = enByDay[day].orEmpty()
            val maxCount = maxOf(arList.size, enList.size)
            for (idx in 0 until maxCount) {
                val arTitle = arList.getOrNull(idx)?.second?.trim().orEmpty()
                val enTitle = enList.getOrNull(idx)?.second?.trim().orEmpty()
                if (arTitle.isEmpty() && enTitle.isEmpty()) continue
                val rawAr = arTitle.ifEmpty { enTitle }
                val rawEn = enTitle.ifEmpty { arTitle }
                out += HolidayEntry(
                    countryCode = "EG",
                    titleAr = normalizeHolidayTitleAr(rawAr),
                    titleEn = normalizeHolidayTitleEn(rawEn),
                    epochDay = day
                )
            }
        }
        return out
    }

    private fun downloadText(urlString: String): String? = runCatching {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 6_000
            requestMethod = "GET"
            setRequestProperty("Accept", "text/calendar, text/plain")
        }
        try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    /**
     * Parses VEVENT DTSTART + SUMMARY pairs from a Google Calendar public .ics feed.
     */
    fun parseGoogleCalendarIcs(icsContent: String): List<Pair<Long, String>> {
        if (icsContent.isBlank()) return emptyList()
        val unfolded = icsContent
            .replace("\r\n ", "")
            .replace("\r\n\t", "")
            .replace("\n ", "")
            .replace("\n\t", "")
        val lines = unfolded.split('\n').map { it.trimEnd('\r') }
        val results = mutableListOf<Pair<Long, String>>()
        var inEvent = false
        var dtStartEpoch: Long? = null
        var summary: String? = null
        for (rawLine in lines) {
            val line = rawLine.trim()
            when {
                line == "BEGIN:VEVENT" -> {
                    inEvent = true
                    dtStartEpoch = null
                    summary = null
                }
                line == "END:VEVENT" -> {
                    val d = dtStartEpoch
                    val s = summary?.trim()
                    if (inEvent && d != null && !s.isNullOrBlank()) {
                        results += d to s
                    }
                    inEvent = false
                }
                inEvent && line.startsWith("DTSTART") -> {
                    val valuePart = line.substringAfter(':', "").trim()
                    val digits = valuePart.take(8)
                    if (digits.length == 8 && digits.all { it.isDigit() }) {
                        val y = digits.substring(0, 4).toIntOrNull()
                        val m = digits.substring(4, 6).toIntOrNull()
                        val day = digits.substring(6, 8).toIntOrNull()
                        if (y != null && m != null && day != null && m in 1..12 && day in 1..31) {
                            dtStartEpoch = EpochDayUtils.ymdToEpochDay(y, m - 1, day)
                        }
                    }
                }
                inEvent && line.startsWith("SUMMARY") -> {
                    summary = line.substringAfter(':', "")
                        .replace("\\,", ",")
                        .replace("\\;", ";")
                        .replace("\\n", " ")
                        .trim()
                }
            }
        }
        return results
    }

    fun holidaysForYear(year: Int, selectedCountries: Set<String>): List<HolidayEntry> {
        val active = selectedCountries.take(MAX_SELECTED_COUNTRIES).toSet()
        if (active.isEmpty()) return emptyList()
        val list = mutableListOf<HolidayEntry>()

        if ("EG" in active) {
            list += fixed("EG", "رأس السنة الميلادية", "New Year's Day", year, Calendar.JANUARY, 1)
            list += fixed("EG", "عيد الميلاد المجيد", "Coptic Christmas", year, Calendar.JANUARY, 7)
            list += fixed("EG", "ثورة ٢٥ يناير وعيد الشرطة", "Revolution & Police Day", year, Calendar.JANUARY, 25)
            list += fixed("EG", "عيد الحب العالمي", "Global Valentine's Day", year, Calendar.FEBRUARY, 14)
            list += fixed("EG", "عيد تحرير سيناء", "Sinai Liberation Day", year, Calendar.APRIL, 25)
            list += fixed("EG", "عيد العمال", "Labor Day", year, Calendar.MAY, 1)
            list += fixed("EG", "ثورة ٣٠ يونيو", "June 30 Revolution", year, Calendar.JUNE, 30)
            list += fixed("EG", "ثورة ٢٣ يوليو", "July 23 Revolution", year, Calendar.JULY, 23)
            list += fixed("EG", "عيد القوات المسلحة (٦ أكتوبر)", "Armed Forces Day", year, Calendar.OCTOBER, 6)
            list += fixed("EG", "عيد الحب المصري", "Egyptian Valentine's Day", year, Calendar.NOVEMBER, 4)
            shamElNessimForYear(year)?.let { sham ->
                // Holy Week (Coptic Orthodox) leading up to Coptic Easter and Sham El-Nessim
                list += HolidayEntry("EG", "أحد السعف", "Palm Sunday", sham - 8L)
                list += HolidayEntry("EG", "البصخة المقدسة", "Holy Pascha (Monday)", sham - 7L)
                list += HolidayEntry("EG", "البصخة المقدسة", "Holy Pascha (Tuesday)", sham - 6L)
                list += HolidayEntry("EG", "البصخة المقدسة", "Holy Pascha (Wednesday)", sham - 5L)
                list += HolidayEntry("EG", "خميس العهد", "Covenant Thursday", sham - 4L)
                list += HolidayEntry("EG", "الجمعة العظيمة", "Good Friday", sham - 3L)
                list += HolidayEntry("EG", "سبت النور", "Holy Saturday (Sabt El-Nour)", sham - 2L)
                list += HolidayEntry("EG", "عيد القيامة المجيد", "Coptic Easter", sham - 1L)
                list += HolidayEntry("EG", "شم النسيم", "Sham El-Nessim", sham)
            }
            list += islamicHolidays("EG", year)

            val yearStart = EpochDayUtils.ymdToEpochDay(year, Calendar.JANUARY, 1)
            val yearEnd = EpochDayUtils.ymdToEpochDay(year, Calendar.DECEMBER, 31)
            val existingDays = list.filter { it.countryCode == "EG" }.map { it.epochDay }.toSet()
            googleEgyptHolidaysCache
                .filter { it.epochDay in yearStart..yearEnd }
                .forEach { cached ->
                    // Always preserve Valentine's Days + Holy Week labels + fill in any missing/future-year official holidays
                    if (cached.epochDay !in existingDays) {
                        list += cached.copy(
                            titleAr = normalizeHolidayTitleAr(cached.titleAr),
                            titleEn = normalizeHolidayTitleEn(cached.titleEn)
                        )
                    }
                }
        }

        return list.distinctBy { "${it.epochDay}|${it.titleEn}" }.sortedBy { it.epochDay }
    }

    private fun normalizeHolidayTitleAr(raw: String): String {
        val clean = raw.trim()
        return when {
            clean.contains("خميس الأسرار") || clean.contains("خميس الاسرار") -> "خميس العهد"
            clean.contains("السبت المقدس") -> "سبت النور"
            else -> clean
        }
    }

    private fun normalizeHolidayTitleEn(raw: String): String {
        val clean = raw.trim()
        return when {
            clean.equals("Maundy Thursday", ignoreCase = true) ||
                clean.contains("Maundy Thursday", ignoreCase = true) -> "Covenant Thursday"
            clean.equals("Holy Saturday", ignoreCase = true) -> "Holy Saturday (Sabt El-Nour)"
            else -> clean
        }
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
        else -> computeCopticShamElNessim(year)
    }

    /**
     * Meeus's Julian Easter algorithm converted to Gregorian + 1 day (Sham El-Nessim / Coptic Easter Monday).
     */
    private fun computeCopticShamElNessim(year: Int): Long? {
        if (year !in 1900..2099) return null
        val a = year % 4
        val b = year % 7
        val c = year % 19
        val d = (19 * c + 15) % 30
        val e = (2 * a + 4 * b - d + 34) % 7
        val month = (d + e + 114) / 31 // Julian month (3 = March, 4 = April)
        val day = ((d + e + 114) % 31) + 1
        // 1900..2099 Julian->Gregorian offset is 13 days, plus 1 day for Monday = 14 days
        return EpochDayUtils.ymdToEpochDay(year, month - 1, day) + 14L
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
