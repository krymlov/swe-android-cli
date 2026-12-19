package org.swisseph.builder

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.floor

/**
 * A date and a time without a scale and a zone, for the arrows of the builder: [day] = the Julian day at noon,
 * [millis] of the day. Independent of the calendar, so the arithmetic is exact on both sides of 1582.
 */
data class WallTime(val day: Long, val millis: Long) {
    val hour: Int get() = (millis / HOUR).toInt()
    val minute: Int get() = (millis / MINUTE % 60).toInt()

    /** the Julian day with the fraction */
    val julianDay: Double get() = day - 0.5 + millis / DAY.toDouble()

    fun date(calendar: CalendarChoice = CalendarChoice.Auto): Date.Calendar {
        val midnight = day - 0.5
        val gregorian = when (calendar) {
            CalendarChoice.Auto -> midnight >= Julian.GREGORIAN_START
            CalendarChoice.Julian -> false
            CalendarChoice.Gregorian -> true
        }
        return Julian.date(midnight, gregorian).copy(calendar = calendar)
    }

    fun plusMillis(n: Long): WallTime {
        val sum = millis + n
        return WallTime(day + Math.floorDiv(sum, DAY), Math.floorMod(sum, DAY))
    }

    fun plusDays(n: Long) = copy(day = day + n)

    /** 31 January + 1 month = the last day of February */
    fun plusMonths(n: Int, calendar: CalendarChoice = CalendarChoice.Auto): WallTime {
        val d = date(calendar)
        val months = d.year * 12L + d.month - 1 + n
        return with(d.copy(month = Math.floorMod(months, 12L).toInt() + 1, year = Math.floorDiv(months, 12L).toInt()))
    }

    fun plusYears(n: Int, calendar: CalendarChoice = CalendarChoice.Auto): WallTime =
        date(calendar).let { with(it.copy(year = it.year + n)) }

    /** the same time on another date; a day the month has not becomes its last one */
    fun with(d: Date.Calendar): WallTime = copy(day = day(d.copy(day = d.day.coerceIn(1, monthLength(d)))))

    /** `H:MM`, with seconds only when there are any; null = midnight */
    fun clock(): String? {
        if (millis == 0L) return null
        val rest = millis % MINUTE
        val hm = "$hour:${two(minute.toLong())}"
        return when {
            rest == 0L -> hm
            rest % 1000 == 0L -> "$hm:${two(rest / 1000)}"
            else -> "$hm:${two(rest / 1000)}.${(rest % 1000).toString().padStart(3, '0').trimEnd('0')}"
        }
    }

    /** this time, meant as UT, on the clock of [zone] */
    fun toZone(zone: ZoneId): WallTime = plusMillis(zone.rules.getOffset(Instant.ofEpochSecond(epochSecond())).totalSeconds * 1000L)

    /** this time, meant on the clock of [zone], as UT */
    fun fromZone(zone: ZoneId): WallTime =
        plusMillis(-zone.rules.getOffset(LocalDateTime.ofEpochSecond(epochSecond(), 0, ZoneOffset.UTC)).totalSeconds * 1000L)

    private fun epochSecond() = (day - EPOCH_DAY) * 86400 + millis / 1000

    /** puts this time into [m]: the kind of the date (calendar or Julian day) and the scale stay */
    fun into(m: Moment): Moment = when (val d = m.date) {
        is Date.JulianDay -> m.copy(date = d.copy(value = julianDay), clock = null)
        is Date.Calendar -> m.copy(date = date(d.calendar), clock = clock())
        else -> m.copy(date = date(), clock = clock())
    }

    companion object {
        private const val MINUTE = 60_000L
        private const val HOUR = 60 * MINUTE
        private const val DAY = 24 * HOUR
        /** 1.1.1970 */
        private const val EPOCH_DAY = 2440588L

        /** now as UT, to the minute */
        fun now(epochMillis: Long = System.currentTimeMillis()): WallTime {
            val m = Math.floorDiv(epochMillis, MINUTE) * MINUTE
            return WallTime(EPOCH_DAY + Math.floorDiv(m, DAY), Math.floorMod(m, DAY))
        }

        fun of(d: Date.Calendar, millis: Long = 0) = WallTime(day(d), millis)

        /** null = no date, or one that only `swetest` understands (`+20`, hours below zero) */
        fun of(m: Moment): WallTime? {
            val clock = millis(m.clock ?: "0") ?: return null
            return when (val d = m.date) {
                is Date.Calendar ->
                    if (d.month in 1..12 && d.day in 1..31) WallTime(day(d), 0).plusMillis(clock) else null
                // swetest does not add the time to a Julian day
                is Date.JulianDay -> {
                    val noon = floor(d.value + 0.5)
                    if (kotlin.math.abs(noon) > 1e9) null
                    else WallTime(noon.toLong(), 0).plusMillis(Math.round((d.value + 0.5 - noon) * DAY))
                }
                else -> null
            }
        }

        /** `H[:M[:S]]` as milliseconds */
        fun millis(clock: String): Long? {
            if (!C.isClock(clock) || clock.startsWith("-")) return null
            val p = clock.split(':')
            val h = p[0].toIntOrNull()?.takeIf { it in 0..24 } ?: return null
            val m = p.getOrNull(1)?.toIntOrNull() ?: 0
            val s = p.getOrNull(2)?.toDoubleOrNull() ?: 0.0
            if (m > 59 || s >= 60) return null
            return h * HOUR + m * MINUTE + Math.round(s * 1000)
        }

        private fun day(d: Date.Calendar): Long = floor(Julian.of(d)!! + 0.5).toLong()

        private fun monthLength(d: Date.Calendar): Int {
            val julian = d.calendar == CalendarChoice.Julian ||
                d.calendar == CalendarChoice.Auto && !Julian.isGregorian(d.day, d.month, d.year)
            return when (d.month) {
                2 -> if (d.year % 4 == 0 && (julian || d.year % 100 != 0 || d.year % 400 == 0)) 29 else 28
                4, 6, 9, 11 -> 30
                else -> 31
            }
        }

        private fun two(n: Long) = n.toString().padStart(2, '0')

        /** the last step of a table, as `swetest` computes it; null if it cannot be told */
        fun last(s: CommandState): WallTime? {
            val start = of(s.moment) ?: return null
            val n = s.steps.count - 1L
            val step = s.steps.step
            if (n < 0 || kotlin.math.abs(step * n) > 1e9) return null
            val calendar = (s.moment.date as? Date.Calendar)?.calendar ?: CalendarChoice.Auto
            return when (s.steps.unit) {
                StepUnit.Days -> start.plusMillis(Math.round(step * n * DAY))
                StepUnit.Minutes -> start.plusMillis(Math.round(step * n * MINUTE))
                StepUnit.Seconds -> start.plusMillis(Math.round(step * n * 1000))
                // a day the month has not runs over into the next month
                StepUnit.Months -> {
                    val d = start.date(calendar)
                    val months = d.year * 12L + d.month - 1 + n * step.toLong()
                    start.copy(day = day(d.copy(month = Math.floorMod(months, 12L).toInt() + 1, year = Math.floorDiv(months, 12L).toInt())))
                }
                StepUnit.Years -> start.date(calendar).let { start.copy(day = day(it.copy(year = (it.year + n * step.toLong()).toInt()))) }
            }
        }

        /** a zone by its name or its offset (`Europe/Kyiv`, `+2`, `+02:02:04`) */
        fun zone(id: String): ZoneId? = try {
            ZoneId.of(id.trim())
        } catch (_: DateTimeException) {
            null
        }
    }
}
