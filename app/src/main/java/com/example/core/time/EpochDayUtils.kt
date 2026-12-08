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

    fun formatEpochDayUtc(
        epochDay: Long,
        pattern: String = "yyyy-MM-dd",
        locale: Locale = Locale.getDefault()
    ): String {
        val sdf = SimpleDateFormat(pattern, locale).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return sdf.format(Date(epochDayToUtcMillis(epochDay)))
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

    fun formatTimeMinutes(timeMinutes: Int): String {
        val safe = timeMinutes.coerceIn(0, 23 * 60 + 59)
        val h24 = safe / 60
        val min = safe % 60
        return String.format(Locale.US, "%02d:%02d", h24, min)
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
