package com.example.core.time

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Timezone-safe local calendar day math.
 * Every "epochDay" stored in Baynana represents the UTC midnight epoch day
 * corresponding to the user's LOCAL calendar date (YEAR, MONTH, DAY_OF_MONTH),
 * eliminating 1-day shifts across UTC offsets and late-night local timestamps.
 */
object EpochDayUtils {
    const val MILLIS_PER_DAY: Long = 86_400_000L

    fun localTodayEpochDay(
        timeZone: TimeZone = TimeZone.getDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): Long = millisToLocalEpochDay(nowMillis, timeZone)

    fun millisToLocalEpochDay(
        millis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val localCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = millis
        }
        return ymdToEpochDay(
            year = localCal.get(Calendar.YEAR),
            monthZeroBased = localCal.get(Calendar.MONTH),
            dayOfMonth = localCal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun ymdToEpochDay(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long {
        val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(year, monthZeroBased, dayOfMonth, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return utcCal.timeInMillis / MILLIS_PER_DAY
    }

    fun datePickerMillisToEpochDay(utcMillis: Long): Long =
        utcMillis / MILLIS_PER_DAY

    fun epochDayToUtcMillis(epochDay: Long): Long =
        epochDay * MILLIS_PER_DAY

    fun toWesternDigits(input: String): String {
        if (input.isEmpty()) return input
        var changed = false
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val mapped = when (ch) {
                in '\u0660'..'\u0669' -> ('0' + (ch - '\u0660'))
                in '\u06F0'..'\u06F9' -> ('0' + (ch - '\u06F0'))
                else -> ch
            }
            if (mapped != ch) changed = true
            sb.append(mapped)
        }
        return if (changed) sb.toString() else input
    }

    fun latinDigitsLocale(isArabic: Boolean): Locale =
        if (isArabic) Locale.forLanguageTag("ar-EG-u-nu-latn") else Locale.US

    fun formatEpochDayUtc(
        epochDay: Long,
        pattern: String = "dd/MM/yyyy",
        locale: Locale = Locale.US
    ): String {
        val sdf = SimpleDateFormat(pattern, locale).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return toWesternDigits(sdf.format(Date(epochDayToUtcMillis(epochDay))))
    }

    fun computeElapsedDays(
        startEpochDay: Long,
        countFromDayOne: Boolean,
        todayEpochDay: Long = localTodayEpochDay()
    ): Long {
        val rawDiff = todayEpochDay - startEpochDay
        val offset = if (countFromDayOne) 1L else 0L
        return if (rawDiff >= 0L) rawDiff + offset else rawDiff
    }

    fun computeElapsedFullDays24h(
        startTimestampMs: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        if (startTimestampMs <= 0L) return 0L
        return ((nowMillis - startTimestampMs).coerceAtLeast(0L)) / MILLIS_PER_DAY
    }

    fun computeCurrent100DayMilestone(
        startTimestampMs: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Long? {
        if (startTimestampMs <= 0L) return null
        val fullDays = computeElapsedFullDays24h(startTimestampMs, nowMillis)
        if (fullDays < 100L) return null
        return (fullDays / 100L) * 100L
    }

    fun computeDaysUntilAnnual(
        baseEpochDay: Long,
        todayEpochDay: Long = localTodayEpochDay()
    ): Long {
        val base = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDayToUtcMillis(baseEpochDay)
        }
        val today = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDayToUtcMillis(todayEpochDay)
        }
        val month = base.get(Calendar.MONTH)
        val day = base.get(Calendar.DAY_OF_MONTH)

        val next = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(today.get(Calendar.YEAR), month, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.DAY_OF_MONTH, day.coerceAtMost(getActualMaximum(Calendar.DAY_OF_MONTH)))
        }
        if (next.timeInMillis < today.timeInMillis) {
            val nextYear = today.get(Calendar.YEAR) + 1
            next.clear()
            next.set(nextYear, month, 1, 0, 0, 0)
            next.set(Calendar.MILLISECOND, 0)
            next.set(Calendar.DAY_OF_MONTH, day.coerceAtMost(next.getActualMaximum(Calendar.DAY_OF_MONTH)))
        }
        return ((next.timeInMillis - today.timeInMillis) / MILLIS_PER_DAY).coerceAtLeast(0L)
    }

    fun epochDayYear(epochDay: Long): Int {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDayToUtcMillis(epochDay)
        }
        return cal.get(Calendar.YEAR)
    }

    fun annualOccurrenceEpochDay(baseEpochDay: Long, targetYear: Int): Long {
        val base = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDayToUtcMillis(baseEpochDay)
        }
        val month = base.get(Calendar.MONTH)
        val day = base.get(Calendar.DAY_OF_MONTH)
        val target = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(targetYear, month, 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
            set(Calendar.DAY_OF_MONTH, day.coerceAtMost(getActualMaximum(Calendar.DAY_OF_MONTH)))
        }
        return target.timeInMillis / MILLIS_PER_DAY
    }

    fun nextAnnualOccurrenceEpochDay(
        baseEpochDay: Long,
        todayEpochDay: Long = localTodayEpochDay()
    ): Long {
        val todayYear = epochDayYear(todayEpochDay)
        val thisYear = annualOccurrenceEpochDay(baseEpochDay, todayYear)
        return if (thisYear >= todayEpochDay) thisYear else annualOccurrenceEpochDay(baseEpochDay, todayYear + 1)
    }

    fun calculateAgeFromEpochDay(
        birthdayEpochDay: Long?,
        todayEpochDay: Long = localTodayEpochDay()
    ): Int? {
        if (birthdayEpochDay == null) return null
        val bday = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDayToUtcMillis(birthdayEpochDay)
        }
        val today = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDayToUtcMillis(todayEpochDay)
        }
        var age = today.get(Calendar.YEAR) - bday.get(Calendar.YEAR)
        val todayMonth = today.get(Calendar.MONTH)
        val bdayMonth = bday.get(Calendar.MONTH)
        if (todayMonth < bdayMonth ||
            (todayMonth == bdayMonth && today.get(Calendar.DAY_OF_MONTH) < bday.get(Calendar.DAY_OF_MONTH))
        ) {
            age--
        }
        return age.takeIf { it in 0..120 }
    }

    data class SpecialDayCounterState(
        val days: Long,
        val isCountdown: Boolean,
        val isToday: Boolean
    )

    fun computeSpecialDayCounter(
        epochDay: Long,
        countFromDayOne: Boolean,
        repeatAnnually: Boolean,
        todayEpochDay: Long = localTodayEpochDay(),
        anchorTimestampMs: Long = 0L,
        nowMillis: Long = System.currentTimeMillis()
    ): SpecialDayCounterState {
        if (repeatAnnually) {
            val delta = computeDaysUntilAnnual(epochDay, todayEpochDay)
            return SpecialDayCounterState(
                days = delta,
                isCountdown = true,
                isToday = delta == 0L
            )
        }
        if (epochDay > todayEpochDay) {
            return SpecialDayCounterState(
                days = epochDay - todayEpochDay,
                isCountdown = true,
                isToday = false
            )
        }
        if (anchorTimestampMs > 0L && epochDay == millisToLocalEpochDay(anchorTimestampMs)) {
            val fullDays = computeElapsedFullDays24h(anchorTimestampMs, nowMillis)
            return SpecialDayCounterState(
                days = fullDays,
                isCountdown = false,
                isToday = epochDay == todayEpochDay
            )
        }
        val elapsed = computeElapsedDays(
            startEpochDay = epochDay,
            countFromDayOne = countFromDayOne,
            todayEpochDay = todayEpochDay
        )
        return SpecialDayCounterState(
            days = elapsed,
            isCountdown = false,
            isToday = epochDay == todayEpochDay
        )
    }

    data class ZodiacSignInfo(
        val id: String,
        val symbol: String,
        val nameAr: String,
        val nameEn: String,
        val colorHex: Long
    )

    fun getZodiacSign(birthdayEpochDay: Long?): ZodiacSignInfo? {
        if (birthdayEpochDay == null) return null
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = epochDayToUtcMillis(birthdayEpochDay)
        }
        val month = cal.get(Calendar.MONTH) + 1 // 1..12
        val day = cal.get(Calendar.DAY_OF_MONTH)
        return when {
            (month == 3 && day >= 21) || (month == 4 && day <= 19) ->
                ZodiacSignInfo("aries", "♈", "الحمل", "Aries", 0xFFE11D48)
            (month == 4 && day >= 20) || (month == 5 && day <= 20) ->
                ZodiacSignInfo("taurus", "♉", "الثور", "Taurus", 0xFF16A34A)
            (month == 5 && day >= 21) || (month == 6 && day <= 20) ->
                ZodiacSignInfo("gemini", "♊", "الجوزاء", "Gemini", 0xFFD97706)
            (month == 6 && day >= 21) || (month == 7 && day <= 22) ->
                ZodiacSignInfo("cancer", "♋", "السرطان", "Cancer", 0xFF0284C7)
            (month == 7 && day >= 23) || (month == 8 && day <= 22) ->
                ZodiacSignInfo("leo", "♌", "الأسد", "Leo", 0xFFEA580C)
            (month == 8 && day >= 23) || (month == 9 && day <= 22) ->
                ZodiacSignInfo("virgo", "♍", "العذراء", "Virgo", 0xFF0D9488)
            (month == 9 && day >= 23) || (month == 10 && day <= 22) ->
                ZodiacSignInfo("libra", "♎", "الميزان", "Libra", 0xFFDB2777)
            (month == 10 && day >= 23) || (month == 11 && day <= 21) ->
                ZodiacSignInfo("scorpio", "♏", "العقرب", "Scorpio", 0xFF7C3AED)
            (month == 11 && day >= 22) || (month == 12 && day <= 21) ->
                ZodiacSignInfo("sagittarius", "♐", "القوس", "Sagittarius", 0xFF9333EA)
            (month == 12 && day >= 22) || (month == 1 && day <= 19) ->
                ZodiacSignInfo("capricorn", "♑", "الجدي", "Capricorn", 0xFF475569)
            (month == 1 && day >= 20) || (month == 2 && day <= 18) ->
                ZodiacSignInfo("aquarius", "♒", "الدلو", "Aquarius", 0xFF2563EB)
            else ->
                ZodiacSignInfo("pisces", "♓", "الحوت", "Pisces", 0xFF0891B2)
        }
    }

    fun formatDate12h(millis: Long): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        return sdf.format(Date(millis))
    }

    fun formatTime12h(millis: Long, isArabic: Boolean): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val hour24 = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val isPm = hour24 >= 12
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val suffix = if (isArabic) (if (isPm) "م" else "ص") else (if (isPm) "PM" else "AM")
        return String.format(Locale.US, "%02d:%02d %s", hour12, minute, suffix)
    }

    fun formatDateTime12h(millis: Long, isArabic: Boolean): String {
        return "${formatDate12h(millis)} • ${formatTime12h(millis, isArabic)}"
    }

    fun formatDayHeaderWithWeekday(epochDay: Long, isArabic: Boolean): String {
        val locale = latinDigitsLocale(isArabic)
        val utcMillis = epochDayToUtcMillis(epochDay)
        val weekday = SimpleDateFormat("EEEE", locale).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(utcMillis))
        val dayNum = SimpleDateFormat("d", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(utcMillis))
        val monthName = SimpleDateFormat("MMMM", locale).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(utcMillis))
        return toWesternDigits("$weekday $dayNum $monthName")
    }

    fun formatTimeMinutes(timeMinutes: Int, isArabic: Boolean = false): String {
        val safe = timeMinutes.coerceIn(0, 23 * 60 + 59)
        val h24 = safe / 60
        val min = safe % 60
        val isPm = h24 >= 12
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        val suffix = if (isArabic) (if (isPm) "م" else "ص") else (if (isPm) "PM" else "AM")
        return String.format(Locale.US, "%02d:%02d %s", h12, min, suffix)
    }

    fun isDaytimeLocalHour(
        timeZone: TimeZone = TimeZone.getDefault(),
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val hour = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
        }.get(Calendar.HOUR_OF_DAY)
        return hour in 6..17
    }
}
