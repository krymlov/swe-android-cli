package org.swisseph.ui

import androidx.annotation.StringRes
import org.swisseph.data.RegionPlace
import org.swisseph.runner.CommandLine
import swisseph.R
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/**
 * The sets of the presets page: two zodiacs and, separately, the transits (21.12.2026, the author: at most 20 in a set) and the
 * checks, commands with a known answer (23.12.2026)
 */
enum class PresetSet { Tropical, Sidereal, Transits, Checks }

/** who posted the command of a check to groups.io/g/swisseph, and the number of the message */
class Source(val author: String, val message: Int)

/**
 * A built-in preset: a line of swetest made for today and for the place of the device's region (21.12.2026, the author:
 * two sets, tropical and sidereal True Chitra, each of at most 20 practical ones — what Jagannatha Hora is opened for).
 *
 * @param key its name in the history: never change one, a run would lose its preset. The title is in the language of the day
 * @param about what the command does, for the page of the output: `%1$s` the bodies, `%2$s` the body of `-d` or the Ascendant, `%3$s` the step
 * @param source where a check comes from; its line has a day and a place of its own
 * @param change what "only the changes" shows of its output first, null for a line whose output is short anyway
 */
class Preset(val key: String, @param:StringRes val title: Int, @param:StringRes val about: Int, val set: PresetSet, val change: Change? = null, val source: Source? = null, val make: (Today) -> String) {
    /**
     * Whether [line] is what this preset makes on some day at [place]: nothing in it is changed. The day is looked for by the
     * date of the line, so a run of the history is known too. The ephemeris, which the app adds itself, does not count.
     */
    fun makes(line: String, place: RegionPlace): Boolean {
        val args = options(line)
        val date = args.firstNotNullOfOrNull { DATE.matchEntire(it) }?.destructured ?: return false
        // the eclipses are looked for from the date alone
        val (h, min) = args.firstNotNullOfOrNull { TIME.matchEntire(it) }?.destructured?.toList() ?: listOf("0", "0")
        val from = runCatching {
            val (d, m, y) = date
            ZonedDateTime.of(y.toInt(), m.toInt(), d.toInt(), h.toInt(), min.toInt(), 0, 0, ZoneOffset.UTC)
        }.getOrNull() ?: return false
        // the day after, too: 1 January 0:00 UT is still December west of Greenwich
        return (listOf(from) + BACK.map { from.plusDays(1).plusYears(it) }).any { options(make(Today(it, place))) == args }
    }

    private companion object {
        val DATE = Regex("""-b(\d+)\.(\d+)\.(\d+)""")
        val TIME = Regex("""-ut(\d+):(\d+)""")

        /** how many years before its own the table of a preset may begin */
        val BACK = listOf(0L, 1L, 4L, 8L, 10L)

        fun options(line: String) = CommandLine.parse(line).filterNot { it == "-eswe" || it == "-emos" || it.startsWith("-ejpl") || it.startsWith("-edir") }
    }
}

/** the day and the place the lines are made for; the time of swetest is UT, the days begin at local midnight */
class Today(val now: ZonedDateTime, val place: RegionPlace) {
    val zone: ZoneId = runCatching { ZoneId.of(place.zone) }.getOrDefault(ZoneOffset.UTC)
    val date: LocalDate = now.withZoneSameInstant(zone).toLocalDate()
    val year = date.year
    val monthStart: LocalDate = date.withDayOfMonth(1)
    val monthDays: Int = date.lengthOfMonth()

    /** the hours of the month, both ends included: one row an hour */
    val monthHours: Int = ChronoUnit.HOURS.between(monthStart.atStartOfDay(zone), monthStart.plusMonths(1).atStartOfDay(zone)).toInt() + 1

    /** `-b… -ut…` of the local midnight that begins [day] */
    fun midnight(day: LocalDate): String = moment(day.atStartOfDay(zone))

    /** `-b… -ut…` of now, to the minute */
    fun current(): String = moment(now.truncatedTo(ChronoUnit.MINUTES))

    /** the first and the last year of the long transits: few enough events to read (the author, 21.12.2026: at most ~100) */
    val past = year - 10
    val future = year + 20

    /** the rows of 1900 … 2050, one every [step] days: the transits with few events (the author, 21.12.2026: not further) */
    fun century(step: Int) = (daysFrom(FIRST, LAST) - 1) / step + 1

    /** the rows of a table from 1 January of [past] to 1 January of [future], one every [step] days */
    fun decades(step: Int) = (daysFrom(past, future) - 1) / step + 1

    /** the days from 1 January of [from] to 1 January of [to], plus one: the rows of a daily table, both ends included */
    fun daysFrom(from: Int, to: Int) = ChronoUnit.DAYS.between(LocalDate.of(from, 1, 1), LocalDate.of(to, 1, 1)).toInt() + 1

    val geo get() = "${num(place.longitude)},${num(place.latitude)}"
    val geopos get() = "-geopos$geo,${num(place.altitude)}"
    /** humidity and the range of the meteorological values as swetest takes them by default: the builder writes all four */
    val atmosphere get() = "-at${num(place.pressure)},${num(place.temperature)},40,0"

    private fun moment(t: ZonedDateTime): String {
        val u: LocalDateTime = t.withZoneSameInstant(ZoneOffset.UTC).toLocalDateTime()
        // not format(): it writes the digits of the system's language, which swetest cannot read
        return "-b${u.dayOfMonth}.${u.monthValue}.${u.year} -ut${u.hour}:${u.minute.toString().padStart(2, '0')}"
    }

    private fun num(x: Double) = BigDecimal.valueOf(x).stripTrailingZeros().toPlainString()
}

/** the widest window of a transit preset */
private const val FIRST = 1900
private const val LAST = 2050

/** True Chitra and the positions JHora 8.11 takes (JH_ALGO8.md of the workspace: `TruePositions` = 1) */
private const val SID = "-sid27 -true"

private val TROPICAL = listOf(
    Preset("chart_now", R.string.preset_chart_now, R.string.about_chart, PresetSet.Tropical) { "swetest ${it.current()} -p0123456789t -fPZs -house${it.geo},P" },
    Preset("ascendants_today", R.string.preset_ascendants_today, R.string.about_ascendant, PresetSet.Tropical, Change.Lagna) {
        "swetest ${it.midnight(it.date)} -p0 -fTPZ -n289 -s5m -house${it.geo},P -g"
    },
    Preset("moon_signs_month", R.string.preset_moon_signs_month, R.string.about_month, PresetSet.Tropical, Change.Sign) {
        "swetest ${it.midnight(it.monthStart)} -p1 -fTPZ -n${it.monthHours} -s60m -g"
    },
    Preset("moon_nakshatras_month", R.string.preset_moon_nakshatras_month, R.string.about_month, PresetSet.Tropical, Change.Nakshatra) {
        "swetest ${it.midnight(it.monthStart)} -p1 -fTPZ -n${it.monthHours} -s60m -g"
    },
    Preset("tithis_month", R.string.preset_tithis_month, R.string.about_difference_month, PresetSet.Tropical, Change.Tithi) {
        "swetest ${it.midnight(it.monthStart)} -p1 -d0 -fTPl -n${it.monthHours} -s60m -g"
    },
    Preset("karanas_month", R.string.preset_karanas_month, R.string.about_difference_month, PresetSet.Tropical, Change.Karana) {
        "swetest ${it.midnight(it.monthStart)} -p1 -d0 -fTPl -n${it.monthHours} -s60m -g"
    },
    Preset("yogas_month", R.string.preset_yogas_month, R.string.about_month, PresetSet.Tropical, Change.Yoga) {
        "swetest ${it.midnight(it.monthStart)} -p01 -fTPl -n${it.monthHours} -s60m -g"
    },
    Preset("moon_phases_year", R.string.preset_moon_phases_year, R.string.about_difference_year, PresetSet.Tropical, Change.Phase) {
        "swetest ${it.midnight(LocalDate.of(it.year, 1, 1))} -p1 -d0 -fTPl -n${(it.daysFrom(it.year, it.year + 1) - 1) * 12 + 1} -s120m -g"
    },
    Preset("sun_signs_year", R.string.preset_sun_signs_year, R.string.about_year, PresetSet.Tropical, Change.Sign) {
        "swetest -b1.1.${it.year} -ut0:00 -p0 -fTPZ -n${it.daysFrom(it.year, it.year + 1)} -g"
    },
    Preset("planet_signs_3y", R.string.preset_planet_signs_3y, R.string.about_years_3, PresetSet.Tropical, Change.Sign) {
        "swetest -b1.1.${it.year - 1} -ut0:00 -p023456789t -fTPZ -n${it.daysFrom(it.year - 1, it.year + 2)} -g"
    },
    Preset("retrograde_3y", R.string.preset_retrograde_3y, R.string.about_speed, PresetSet.Tropical, Change.Motion) {
        "swetest -b1.1.${it.year - 1} -ut0:00 -p23456789 -fTPs -n${it.daysFrom(it.year - 1, it.year + 2)} -g"
    },
    Preset("graha_nakshatras_2y", R.string.preset_graha_nakshatras_2y, R.string.about_years_2, PresetSet.Tropical, Change.Nakshatra) {
        "swetest -b1.1.${it.year} -ut0:00 -p023456789t -fTPZ -n${it.daysFrom(it.year, it.year + 2)} -g"
    },
    Preset("padas_2y", R.string.preset_padas_2y, R.string.about_years_2, PresetSet.Tropical, Change.Pada) {
        "swetest -b1.1.${it.year} -ut0:00 -p56t -fTPZ -n${it.daysFrom(it.year, it.year + 2)} -g"
    },
    Preset("sun_rise_month", R.string.preset_sun_rise_month, R.string.about_rise, PresetSet.Tropical) { "swetest ${it.midnight(it.monthStart)} -rise -p0 -n${it.monthDays} ${it.geopos} ${it.atmosphere}" },
    Preset("moon_rise_month", R.string.preset_moon_rise_month, R.string.about_rise, PresetSet.Tropical) { "swetest ${it.midnight(it.monthStart)} -rise -p1 -n${it.monthDays} ${it.geopos} ${it.atmosphere}" },
    Preset("noon_month", R.string.preset_noon_month, R.string.about_meridian, PresetSet.Tropical) { "swetest ${it.midnight(it.monthStart)} -metr -p0 -n${it.monthDays} ${it.geopos}" },
    Preset("solar_eclipses_3y", R.string.preset_solar_eclipses_3y, R.string.about_solar_eclipses, PresetSet.Tropical) { "swetest -b1.1.${it.year - 1} -solecl -n8" },
    Preset("lunar_eclipses_3y", R.string.preset_lunar_eclipses_3y, R.string.about_lunar_eclipses, PresetSet.Tropical) { "swetest -b1.1.${it.year - 1} -lunecl -n8" },
    Preset("solar_eclipses_here", R.string.preset_solar_eclipses_here, R.string.about_solar_eclipses_here, PresetSet.Tropical) { "swetest -b1.1.${it.year - 1} -solecl -local -n3 ${it.geopos}" },
)

private val SIDEREAL = listOf(
    Preset("chart_now_sidereal", R.string.preset_chart_now_sidereal, R.string.about_chart_sidereal, PresetSet.Sidereal) { "swetest ${it.current()} -p0123456t -fPZs -house${it.geo},W $SID" },
    Preset("lagnas_today", R.string.preset_lagnas_today, R.string.about_ascendant, PresetSet.Sidereal, Change.Lagna) {
        "swetest ${it.midnight(it.date)} -p0 -fTPZ -n289 -s5m -house${it.geo},W $SID -g"
    },
    Preset("moon_signs_month_sidereal", R.string.preset_moon_signs_month_sidereal, R.string.about_month, PresetSet.Sidereal, Change.Sign) {
        "swetest ${it.midnight(it.monthStart)} -p1 -fTPZ -n${it.monthHours} -s60m $SID -g"
    },
    Preset("moon_nakshatras_month_sidereal", R.string.preset_moon_nakshatras_month_sidereal, R.string.about_month, PresetSet.Sidereal, Change.Nakshatra) {
        "swetest ${it.midnight(it.monthStart)} -p1 -fTPZ -n${it.monthHours} -s60m $SID -g"
    },
    Preset("tithis_month_sidereal", R.string.preset_tithis_month_sidereal, R.string.about_difference_month, PresetSet.Sidereal, Change.Tithi) {
        "swetest ${it.midnight(it.monthStart)} -p1 -d0 -fTPl -n${it.monthHours} -s60m -g"
    },
    Preset("karanas_month_sidereal", R.string.preset_karanas_month_sidereal, R.string.about_difference_month, PresetSet.Sidereal, Change.Karana) {
        "swetest ${it.midnight(it.monthStart)} -p1 -d0 -fTPl -n${it.monthHours} -s60m -g"
    },
    Preset("yogas_month_sidereal", R.string.preset_yogas_month_sidereal, R.string.about_month, PresetSet.Sidereal, Change.Yoga) {
        "swetest ${it.midnight(it.monthStart)} -p01 -fTPl -n${it.monthHours} -s60m $SID -g"
    },
    Preset("moon_phases_year_sidereal", R.string.preset_moon_phases_year_sidereal, R.string.about_difference_year, PresetSet.Sidereal, Change.Phase) {
        "swetest ${it.midnight(LocalDate.of(it.year, 1, 1))} -p1 -d0 -fTPl -n${(it.daysFrom(it.year, it.year + 1) - 1) * 12 + 1} -s120m $SID -g"
    },
    Preset("sankranti_year_sidereal", R.string.preset_sankranti_year_sidereal, R.string.about_year, PresetSet.Sidereal, Change.Sign) {
        "swetest -b1.1.${it.year} -ut0:00 -p0 -fTPZ -n${it.daysFrom(it.year, it.year + 1)} $SID -g"
    },
    Preset("graha_signs_3y_sidereal", R.string.preset_graha_signs_3y_sidereal, R.string.about_years_3, PresetSet.Sidereal, Change.Sign) {
        "swetest -b1.1.${it.year - 1} -ut0:00 -p023456t -fTPZ -n${it.daysFrom(it.year - 1, it.year + 2)} $SID -g"
    },
    Preset("retrograde_3y_sidereal", R.string.preset_retrograde_3y_sidereal, R.string.about_speed, PresetSet.Sidereal, Change.Motion) {
        "swetest -b1.1.${it.year - 1} -ut0:00 -p23456 -fTPs -n${it.daysFrom(it.year - 1, it.year + 2)} -g"
    },
    Preset("graha_nakshatras_2y_sidereal", R.string.preset_graha_nakshatras_2y_sidereal, R.string.about_years_2, PresetSet.Sidereal, Change.Nakshatra) {
        "swetest -b1.1.${it.year} -ut0:00 -p023456t -fTPZ -n${it.daysFrom(it.year, it.year + 2)} $SID -g"
    },
    Preset("padas_2y_sidereal", R.string.preset_padas_2y_sidereal, R.string.about_years_2, PresetSet.Sidereal, Change.Pada) {
        "swetest -b1.1.${it.year} -ut0:00 -p56t -fTPZ -n${it.daysFrom(it.year, it.year + 2)} $SID -g"
    },
    Preset("sun_rise_month_sidereal", R.string.preset_sun_rise_month_sidereal, R.string.about_rise, PresetSet.Sidereal) { "swetest ${it.midnight(it.monthStart)} -rise -p0 -n${it.monthDays} ${it.geopos} ${it.atmosphere}" },
    Preset("moon_rise_month_sidereal", R.string.preset_moon_rise_month_sidereal, R.string.about_rise, PresetSet.Sidereal) { "swetest ${it.midnight(it.monthStart)} -rise -p1 -n${it.monthDays} ${it.geopos} ${it.atmosphere}" },
    Preset("noon_month_sidereal", R.string.preset_noon_month_sidereal, R.string.about_meridian, PresetSet.Sidereal) { "swetest ${it.midnight(it.monthStart)} -metr -p0 -n${it.monthDays} ${it.geopos}" },
    Preset("solar_eclipses_3y_sidereal", R.string.preset_solar_eclipses_3y_sidereal, R.string.about_solar_eclipses, PresetSet.Sidereal) { "swetest -b1.1.${it.year - 1} -solecl -n8" },
    Preset("lunar_eclipses_3y_sidereal", R.string.preset_lunar_eclipses_3y_sidereal, R.string.about_lunar_eclipses, PresetSet.Sidereal) { "swetest -b1.1.${it.year - 1} -lunecl -n8" },
    Preset("solar_eclipses_here_sidereal", R.string.preset_solar_eclipses_here_sidereal, R.string.about_solar_eclipses_here, PresetSet.Sidereal) { "swetest -b1.1.${it.year - 1} -solecl -local -n3 ${it.geopos}" },
)

/**
 * 21.12.2026, from the jyotisa-uajhora session: series swetest prints with a step, and the events "only the changes" finds in
 * them (`Transits.kt`). X of an aspect is `-dX` and the birth of sade sati is `-b`: both are edited in the line.
 */
private val TRANSITS = listOf(
    // Tropical transits
    Preset("jupiter_saturn", R.string.preset_jupiter_saturn, R.string.about_difference_century, PresetSet.Transits, Change.Conjunction) {
        "swetest -b1.1.$FIRST -ut0:00 -p6 -d5 -fTPls -n${it.century(10)} -s10 -g"
    },
    Preset("saturn_nodes", R.string.preset_saturn_nodes, R.string.about_difference_century, PresetSet.Transits, Change.Conjunction) {
        "swetest -b1.1.$FIRST -ut0:00 -p6 -dt -fTPls -n${it.century(5)} -s5 -g"
    },
    Preset("jupiter_nodes", R.string.preset_jupiter_nodes, R.string.about_difference_century, PresetSet.Transits, Change.Conjunction) {
        "swetest -b1.1.$FIRST -ut0:00 -p5 -dt -fTPls -n${it.century(3)} -s3 -g"
    },
    Preset("same_sign", R.string.preset_same_sign, R.string.about_years_30, PresetSet.Transits, Change.SameSign) {
        "swetest -b1.1.${it.past} -ut0:00 -p56t -fTPZ -n${it.decades(10)} -s10 -g"
    },
    Preset("sun_transits_3y", R.string.preset_sun_transits_3y, R.string.about_difference_years_3, PresetSet.Transits, Change.Conjunction) {
        "swetest -b1.1.${it.year - 1} -ut0:00 -p23456t -d0 -fTPls -n${it.daysFrom(it.year - 1, it.year + 2)} -g"
    },
    Preset("saturn_drishti_3y", R.string.preset_saturn_drishti_3y, R.string.about_difference_years_3, PresetSet.Transits, Change.Drishti) {
        "swetest -b1.1.${it.year - 1} -ut0:00 -p02345t -d6 -fTPl -n${it.daysFrom(it.year - 1, it.year + 2)} -g"
    },
    Preset("combustion", R.string.preset_combustion, R.string.about_difference_years_6, PresetSet.Transits, Change.Combustion) {
        "swetest -b1.1.${it.year - 4} -ut0:00 -p23456 -d0 -fTPls -n${it.daysFrom(it.year - 4, it.year + 2)} -g"
    },
    Preset("war_3y", R.string.preset_war_3y, R.string.about_latitudes, PresetSet.Transits, Change.War) {
        "swetest -b1.1.${it.year - 1} -ut0:00 -p23456 -fTPlb -n${it.daysFrom(it.year - 1, it.year + 2) * 2 - 1} -s720m -g"
    },
    Preset("exchange", R.string.preset_exchange, R.string.about_years_10, PresetSet.Transits, Change.Exchange) {
        "swetest -b1.1.${it.year - 8} -ut0:00 -p023456 -fTPl -n${it.daysFrom(it.year - 8, it.year + 2)} -g"
    },
    Preset("stellium", R.string.preset_stellium, R.string.about_century, PresetSet.Transits, Change.Stellium) {
        "swetest -b1.1.$FIRST -ut0:00 -p023456t -fTPl -n${it.century(2)} -s2 -g -hor"
    },
    Preset("obliquity_today", R.string.preset_obliquity_today, R.string.about_obliquity, PresetSet.Transits) { "swetest -b${it.date.dayOfMonth}.${it.date.monthValue}.${it.year} -ut0:00 -po -fPTL" },
    // Sidereal transits
    Preset("jupiter_saturn_sidereal", R.string.preset_jupiter_saturn_sidereal, R.string.about_difference_century, PresetSet.Transits, Change.Conjunction) {
        "swetest -b1.1.$FIRST -ut0:00 -p6 -d5 -fTPls -n${it.century(10)} -s10 $SID -g"
    },
    Preset("saturn_nodes_sidereal", R.string.preset_saturn_nodes_sidereal, R.string.about_difference_century, PresetSet.Transits, Change.Conjunction) {
        "swetest -b1.1.$FIRST -ut0:00 -p6 -dt -fTPls -n${it.century(5)} -s5 $SID -g"
    },
    Preset("jupiter_nodes_sidereal", R.string.preset_jupiter_nodes_sidereal, R.string.about_difference_century, PresetSet.Transits, Change.Conjunction) {
        "swetest -b1.1.$FIRST -ut0:00 -p5 -dt -fTPls -n${it.century(3)} -s3 $SID -g"
    },
    Preset("same_sign_sidereal", R.string.preset_same_sign_sidereal, R.string.about_years_30, PresetSet.Transits, Change.SameSign) {
        "swetest -b1.1.${it.past} -ut0:00 -p56t -fTPZ -n${it.decades(10)} -s10 $SID -g"
    },
    Preset("sun_transits_3y_sidereal", R.string.preset_sun_transits_3y_sidereal, R.string.about_difference_years_3, PresetSet.Transits, Change.Conjunction) {
        "swetest -b1.1.${it.year - 1} -ut0:00 -p23456t -d0 -fTPls -n${it.daysFrom(it.year - 1, it.year + 2)} $SID -g"
    },
    Preset("saturn_drishti_3y_sidereal", R.string.preset_saturn_drishti_3y_sidereal, R.string.about_difference_years_3, PresetSet.Transits, Change.Drishti) {
        "swetest -b1.1.${it.year - 1} -ut0:00 -p02345t -d6 -fTPl -n${it.daysFrom(it.year - 1, it.year + 2)} $SID -g"
    },
    Preset("combustion_sidereal", R.string.preset_combustion_sidereal, R.string.about_difference_years_6, PresetSet.Transits, Change.Combustion) {
        "swetest -b1.1.${it.year - 4} -ut0:00 -p23456 -d0 -fTPls -n${it.daysFrom(it.year - 4, it.year + 2)} $SID -g"
    },
    Preset("war_3y_sidereal", R.string.preset_war_3y_sidereal, R.string.about_latitudes, PresetSet.Transits, Change.War) {
        "swetest -b1.1.${it.year - 1} -ut0:00 -p23456 -fTPlb -n${it.daysFrom(it.year - 1, it.year + 2) * 2 - 1} -s720m $SID -g"
    },
    Preset("exchange_sidereal", R.string.preset_exchange_sidereal, R.string.about_years_10, PresetSet.Transits, Change.Exchange) {
        "swetest -b1.1.${it.year - 8} -ut0:00 -p023456 -fTPl -n${it.daysFrom(it.year - 8, it.year + 2)} $SID -g"
    },
    Preset("stellium_sidereal", R.string.preset_stellium_sidereal, R.string.about_century, PresetSet.Transits, Change.Stellium) {
        "swetest -b1.1.$FIRST -ut0:00 -p023456t -fTPl -n${it.century(2)} -s2 $SID -g -hor"
    },
    Preset("ayanamsa_today", R.string.preset_ayanamsa_today, R.string.about_ayanamsa, PresetSet.Transits) { "swetest -b${it.date.dayOfMonth}.${it.date.monthValue}.${it.year} -ut0:00 -pb -fPTL -sid27" },
)

/**
 * 23.12.2026 (author): the commands with which Alois Treindl and Dieter Koch, the authors of the Swiss Ephemeris, show on its mailing
 * list (2020 … 2026) that it computes correctly. The text of each gives the value to compare with. The options are in the order of
 * `Writer`; the day and the place are those of the message, never of today.
 */
private val CHECKS = listOf(
    Preset("check_jupiter", R.string.preset_check_jupiter, R.string.about_check_jupiter, PresetSet.Checks, source = Source("Alois Treindl", 9362)) { "swetest -b26.1.2021 -p5 -fTPad -n3 -noaberr -nodefl -j2000 -icrs" },
    Preset("check_sirius", R.string.preset_check_sirius, R.string.about_check_sirius, PresetSet.Checks, source = Source("Dieter Koch", 8022)) { "swetest -b1.1.2000 -t12:00 -pf -fPAD -bary -true -j2000 -icrs -xfSirius" },
    Preset("check_ceres", R.string.preset_check_ceres, R.string.about_check_ceres, PresetSet.Checks, source = Source("Alois Treindl", 12508)) { "swetest -b18.8.2024 -ut0:00 -pF -fPTlb -n2" },
    Preset("check_conjunction", R.string.preset_check_conjunction, R.string.about_check_conjunction, PresetSet.Checks, source = Source("Alois Treindl", 8901)) { "swetest -b21.12.2020 -ut13:32 -p5 -d6 -fTPla -n20 -s1s -g" },
    Preset("check_full_moon", R.string.preset_check_full_moon, R.string.about_check_full_moon, PresetSet.Checks, source = Source("Alois Treindl", 8419)) { "swetest -b1.1.2200 -ut8:20 -p1 -d0 -fPTl -n30 -s5s" },
    Preset("check_perigee", R.string.preset_check_perigee, R.string.about_check_perigee, PresetSet.Checks, source = Source("Alois Treindl", 12267)) { "swetest -b13.1.2024 -ut10:00 -p1 -fPTZBR -n40 -s1m -ep" },
    Preset("check_sunrise", R.string.preset_check_sunrise, R.string.about_check_sunrise, PresetSet.Checks, source = Source("Alois Treindl", 9570)) { "swetest -b1.1.2021 -rise -p0 -n3 -geopos30.80746,50.825664,0" },
    Preset("check_eclipse", R.string.preset_check_eclipse, R.string.about_check_eclipse, PresetSet.Checks, source = Source("Alois Treindl", 12706)) { "swetest -b1.1.1935 -solecl" },
    Preset("check_houses", R.string.preset_check_houses, R.string.about_check_houses, PresetSet.Checks, source = Source("Alois Treindl", 11863)) { "swetest -b18.10.2019 -ut0:00 -pd -house-70.6667,-33.45,P" },
    Preset("check_utc", R.string.preset_check_utc, R.string.about_check_utc, PresetSet.Checks, source = Source("Alois Treindl", 11045)) { "swetest -b1.1.2000 -utc18:00 -p0 -house-117.15,32.7166667,P" },
    Preset("check_spica", R.string.preset_check_spica, R.string.about_check_spica, PresetSet.Checks, source = Source("Dieter Koch", 8287)) { "swetest -b1.1.285 -pf -fTPL -n2 -s365 -bary -sid1 -true -xfSpica" },
    Preset("check_lahiri_iae", R.string.preset_check_lahiri_iae, R.string.about_check_lahiri_iae, PresetSet.Checks, source = Source("Dieter Koch", 8226)) { "swetest -b1.1.1989 -p0 -fPZ -sid1" },
    Preset("check_lahiri_1954", R.string.preset_check_lahiri_1954, R.string.about_check_lahiri_1954, PresetSet.Checks, source = Source("Alois Treindl", 9155)) { "swetest -b15.1.1954 -ut6:30 -p0 -sid1 -nonut" },
    Preset("check_true_chitra", R.string.preset_check_true_chitra, R.string.about_check_true_chitra, PresetSet.Checks, source = Source("Dieter Koch", 8761)) { "swetest -b1.1.2000 -pb -fPL -sid27" },
    Preset("check_ingress", R.string.preset_check_ingress, R.string.about_check_ingress, PresetSet.Checks, source = Source("Alois Treindl", 10482)) { "swetest -b17.7.2021 -ut9:36:30 -p0 -fPTZ -n30 -s1s -sid0 -nonut" },
    Preset("check_mars", R.string.preset_check_mars, R.string.about_check_mars, PresetSet.Checks, source = Source("Alois Treindl", 8786)) { "swetest -b9.9.2020 -ut0:00 -p4 -fTPLs -n24 -s60m -sid1" },
)

/** sidereal first: the app is mostly opened for Jyotisha */
val PRESETS: List<Preset> = SIDEREAL + TROPICAL + TRANSITS + CHECKS

/** a preset made for a day: [line] is what its tile edits */
class MadePreset(val preset: Preset, val line: String) {
    /** the left column of the page is tropical, the right one sidereal; a transit goes by its line */
    val sidereal: Boolean get() = preset.set == PresetSet.Sidereal || "-sid" in line
}

fun makePresets(today: Today): List<MadePreset> = PRESETS.map { MadePreset(it, it.make(today)) }
