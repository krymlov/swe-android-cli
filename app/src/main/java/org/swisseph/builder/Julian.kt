package org.swisseph.builder

import kotlin.math.floor

/** `swe_julday` / `swe_revjul` of `swedate.c`, for the checks of the builder (years of files, ranges) */
object Julian {
    fun day(year: Int, month: Int, day: Int, hour: Double = 0.0, gregorian: Boolean = true): Double {
        var u = year.toDouble()
        if (month < 3) u -= 1.0
        val u0 = u + 4712.0
        var u1 = month + 1.0
        if (u1 < 4) u1 += 12.0
        var jd = floor(u0 * 365.25) + floor(30.6 * u1 + 0.000001) + day + hour / 24.0 - 63.5
        if (gregorian) {
            var u2 = floor(kotlin.math.abs(u) / 100) - floor(kotlin.math.abs(u) / 400)
            if (u < 0.0) u2 = -u2
            jd = jd - u2 + 2
            if (u < 0.0 && u / 100 == floor(u / 100) && u / 400 != floor(u / 400)) jd -= 1
        }
        return jd
    }

    /** the date of a Julian day, as `swe_revjul` gives it (without the time) */
    fun date(jd: Double, gregorian: Boolean): Date.Calendar {
        var u0 = jd + 32082.5
        if (gregorian) {
            var u1 = u0 + floor(u0 / 36525.0) - floor(u0 / 146100.0) - 38.0
            if (jd >= 1830691.5) u1 += 1
            u0 = u0 + floor(u1 / 36525.0) - floor(u1 / 146100.0) - 38.0
        }
        val u2 = floor(u0 + 123.0)
        val u3 = floor((u2 - 122.2) / 365.25)
        val u4 = floor((u2 - floor(365.25 * u3)) / 30.6001)
        var month = (u4 - 1.0).toInt()
        if (month > 12) month -= 12
        val day = (u2 - floor(365.25 * u3) - floor(30.6001 * u4)).toInt()
        return Date.Calendar(day, month, (u3 + floor((u4 - 2.0) / 12.0) - 4800).toInt())
    }

    fun year(jd: Double, gregorian: Boolean): Int = date(jd, gregorian).year

    /** the first day `swetest` counts as Gregorian when the calendar is not named */
    const val GREGORIAN_START = 2299160.5

    /** the Gregorian calendar starts on 15.10.1582 */
    fun isGregorian(day: Int, month: Int, year: Int) = year.toLong() * 10000 + month * 100 + day >= 15821015L

    /** the date of a state as a Julian day (0:00), as `swetest` reads it; null if it cannot be told */
    fun of(date: Date?): Double? = when (date) {
        is Date.Calendar -> {
            val greg = when (date.calendar) {
                CalendarChoice.Auto -> isGregorian(date.day, date.month, date.year)
                CalendarChoice.Julian -> false
                CalendarChoice.Gregorian -> true
            }
            day(date.year, date.month, date.day, 0.0, greg)
        }
        is Date.JulianDay -> date.value
        else -> null
    }

    /**
     * The name of the file of Swiss Ephemeris that covers [jd] (`swi_gen_filename`): six centuries a file,
     * `sepl_18.se1` = 1800..2399, `seplm06.se1` before Christ.
     */
    fun fileName(prefix: String, jd: Double): String {
        val greg = jd >= 2305447.5
        val year = year(jd, greg)
        var century = year / 100
        if (year < 0 && year % 100 != 0) century -= 1
        while (century % 6 != 0) century--
        val sign = if (century < 0) "m" else "_"
        // not format(): it writes the digits of the system's language
        return prefix + sign + kotlin.math.abs(century).toString().padStart(2, '0') + ".se1"
    }
}
