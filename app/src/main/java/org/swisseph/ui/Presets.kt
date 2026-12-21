package org.swisseph.ui

import androidx.annotation.StringRes
import org.swisseph.data.RegionPlace
import swisseph.R
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** the sets of the presets page: two zodiacs and, separately, the transits (21.12.2026, the author: at most 20 in a set) */
enum class PresetSet { Tropical, Sidereal, Transits }

/**
 * A built-in preset: a line of swetest made for today and for the place of the device's region (21.12.2026, the author:
 * two sets, tropical and sidereal True Chitra, each of at most 20 practical ones — what Jagannatha Hora is opened for).
 *
 * @param change what "only the changes" shows of its output first, null for a line whose output is short anyway
 */
class Preset(@param:StringRes val title: Int, val set: PresetSet, val change: Change? = null, val make: (Today) -> String)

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

    /** `-b…` of the first day of this month */
    fun firstOfMonth(): String = "-b1.${monthStart.monthValue}.$year"

    /** the first and the last year of the long transits: few enough events to read (the author, 21.12.2026: at most ~100) */
    val past = year - 10
    val future = year + 20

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
        return "-b${u.dayOfMonth}.${u.monthValue}.${u.year} -ut${u.hour}:${"%02d".format(u.minute)}"
    }

    private fun num(x: Double) = BigDecimal.valueOf(x).stripTrailingZeros().toPlainString()
}

/** True Chitra and the positions JHora 8.11 takes (JH_ALGO8.md of the workspace: `TruePositions` = 1) */
private const val SID = "-sid27 -true"

private val TROPICAL = listOf(
    Preset(R.string.preset_chart_now, PresetSet.Tropical) { "swetest ${it.current()} -p0123456789t -fPZs -house${it.geo},P" },
    Preset(R.string.preset_ascendants_today, PresetSet.Tropical, Change.Lagna) {
        "swetest ${it.midnight(it.date)} -p0 -fTPZ -n289 -s5m -house${it.geo},P -g"
    },
    Preset(R.string.preset_moon_signs_month, PresetSet.Tropical, Change.Sign) {
        "swetest ${it.midnight(it.monthStart)} -p1 -fTPZ -n${it.monthHours} -s60m -g"
    },
    Preset(R.string.preset_moon_phases_year, PresetSet.Tropical, Change.Phase) {
        "swetest ${it.midnight(LocalDate.of(it.year, 1, 1))} -p1 -d0 -fTPl -n${(it.daysFrom(it.year, it.year + 1) - 1) * 12 + 1} -s120m -g"
    },
    Preset(R.string.preset_sun_signs_year, PresetSet.Tropical, Change.Sign) {
        "swetest -b1.1.${it.year} -p0 -fTPZ -n${it.daysFrom(it.year, it.year + 1)} -g"
    },
    Preset(R.string.preset_planet_signs_3y, PresetSet.Tropical, Change.Sign) {
        "swetest -b1.1.${it.year - 1} -p023456789t -fTPZ -n${it.daysFrom(it.year - 1, it.year + 2)} -g"
    },
    Preset(R.string.preset_retrograde_3y, PresetSet.Tropical, Change.Motion) {
        "swetest -b1.1.${it.year - 1} -p23456789 -fTPs -n${it.daysFrom(it.year - 1, it.year + 2)} -g"
    },
    Preset(R.string.preset_sun_rise_month, PresetSet.Tropical) { "swetest ${it.firstOfMonth()} -rise -p0 -n${it.monthDays} ${it.geopos} ${it.atmosphere}" },
    Preset(R.string.preset_moon_rise_month, PresetSet.Tropical) { "swetest ${it.firstOfMonth()} -rise -p1 -n${it.monthDays} ${it.geopos} ${it.atmosphere}" },
    Preset(R.string.preset_noon_month, PresetSet.Tropical) { "swetest ${it.firstOfMonth()} -metr -p0 -n${it.monthDays} ${it.geopos}" },
    Preset(R.string.preset_solar_eclipses_3y, PresetSet.Tropical) { "swetest -b1.1.${it.year - 1} -solecl -n8" },
    Preset(R.string.preset_lunar_eclipses_3y, PresetSet.Tropical) { "swetest -b1.1.${it.year - 1} -lunecl -n8" },
    Preset(R.string.preset_solar_eclipses_here, PresetSet.Tropical) { "swetest -b1.1.${it.year - 1} -solecl -local -n3 ${it.geopos}" },
)

private val SIDEREAL = listOf(
    Preset(R.string.preset_chart_now, PresetSet.Sidereal) { "swetest ${it.current()} -p0123456t -fPZs -house${it.geo},W $SID" },
    Preset(R.string.preset_lagnas_today, PresetSet.Sidereal, Change.Lagna) {
        "swetest ${it.midnight(it.date)} -p0 -fTPZ -n289 -s5m -house${it.geo},W $SID -g"
    },
    Preset(R.string.preset_moon_nakshatras_month, PresetSet.Sidereal, Change.Nakshatra) {
        "swetest ${it.midnight(it.monthStart)} -p1 -fTPZ -n${it.monthHours} -s60m $SID -g"
    },
    Preset(R.string.preset_tithis_month, PresetSet.Sidereal, Change.Tithi) {
        "swetest ${it.midnight(it.monthStart)} -p1 -d0 -fTPl -n${it.monthHours} -s60m -g"
    },
    Preset(R.string.preset_karanas_month, PresetSet.Sidereal, Change.Karana) {
        "swetest ${it.midnight(it.monthStart)} -p1 -d0 -fTPl -n${it.monthHours} -s60m -g"
    },
    Preset(R.string.preset_yogas_month, PresetSet.Sidereal, Change.Yoga) {
        "swetest ${it.midnight(it.monthStart)} -p01 -fTPl -n${it.monthHours} -s60m $SID -g"
    },
    Preset(R.string.preset_sun_rise_month, PresetSet.Sidereal) { "swetest ${it.firstOfMonth()} -rise -p0 -n${it.monthDays} ${it.geopos} ${it.atmosphere}" },
    Preset(R.string.preset_moon_rise_month, PresetSet.Sidereal) { "swetest ${it.firstOfMonth()} -rise -p1 -n${it.monthDays} ${it.geopos} ${it.atmosphere}" },
    Preset(R.string.preset_noon_month, PresetSet.Sidereal) { "swetest ${it.firstOfMonth()} -metr -p0 -n${it.monthDays} ${it.geopos}" },
    Preset(R.string.preset_sankranti_year, PresetSet.Sidereal, Change.Sign) {
        "swetest -b1.1.${it.year} -p0 -fTPZ -n${it.daysFrom(it.year, it.year + 1)} $SID -g"
    },
    Preset(R.string.preset_graha_signs_3y, PresetSet.Sidereal, Change.Sign) {
        "swetest -b1.1.${it.year - 1} -p023456t -fTPZ -n${it.daysFrom(it.year - 1, it.year + 2)} $SID -g"
    },
    Preset(R.string.preset_retrograde_3y, PresetSet.Sidereal, Change.Motion) {
        "swetest -b1.1.${it.year - 1} -p23456 -fTPs -n${it.daysFrom(it.year - 1, it.year + 2)} -g"
    },
    Preset(R.string.preset_graha_nakshatras_2y, PresetSet.Sidereal, Change.Nakshatra) {
        "swetest -b1.1.${it.year} -p023456t -fTPZ -n${it.daysFrom(it.year, it.year + 2)} $SID -g"
    },
    Preset(R.string.preset_padas_2y, PresetSet.Sidereal, Change.Pada) {
        "swetest -b1.1.${it.year} -p56t -fTPZ -n${it.daysFrom(it.year, it.year + 2)} $SID -g"
    },
    Preset(R.string.preset_solar_eclipses_3y, PresetSet.Sidereal) { "swetest -b1.1.${it.year - 1} -solecl -n8" },
    Preset(R.string.preset_lunar_eclipses_3y, PresetSet.Sidereal) { "swetest -b1.1.${it.year - 1} -lunecl -n8" },
    Preset(R.string.preset_solar_eclipses_here, PresetSet.Sidereal) { "swetest -b1.1.${it.year - 1} -solecl -local -n3 ${it.geopos}" },
    Preset(R.string.preset_ayanamsa_today, PresetSet.Sidereal) { "swetest -b${it.date.dayOfMonth}.${it.date.monthValue}.${it.year} -pb -fPTL -sid27" },
)

/**
 * 21.12.2026, from the jyotisa-uajhora session: series swetest prints with a step, and the events "only the changes" finds in
 * them (`Transits.kt`). X of an aspect is `-dX` and the birth of sade sati is `-b`: both are edited in the line.
 */
private val TRANSITS = listOf(
    Preset(R.string.preset_jupiter_saturn, PresetSet.Transits, Change.Conjunction) {
        "swetest -b1.1.${it.past} -ut0 -p6 -d5 -fTPls -n${it.decades(10)} -s10 -g"
    },
    Preset(R.string.preset_saturn_nodes, PresetSet.Transits, Change.Conjunction) {
        "swetest -b1.1.${it.past} -ut0 -p6 -dt -fTPls -n${it.decades(5)} -s5 $SID -g"
    },
    Preset(R.string.preset_jupiter_nodes, PresetSet.Transits, Change.Conjunction) {
        "swetest -b1.1.${it.past} -ut0 -p5 -dt -fTPls -n${it.decades(2)} -s2 $SID -g"
    },
    Preset(R.string.preset_same_sign, PresetSet.Transits, Change.SameSign) {
        "swetest -b1.1.${it.past} -ut0 -p56t -fTPZ -n${it.decades(10)} -s10 $SID -g"
    },
    Preset(R.string.preset_sun_transits_3y, PresetSet.Transits, Change.Conjunction) {
        "swetest -b1.1.${it.year - 1} -ut0 -p23456t -d0 -fTPls -n${it.daysFrom(it.year - 1, it.year + 2)} $SID -g"
    },
    Preset(R.string.preset_saturn_drishti_3y, PresetSet.Transits, Change.Drishti) {
        "swetest -b1.1.${it.year - 1} -ut0 -p02345t -d6 -fTPl -n${it.daysFrom(it.year - 1, it.year + 2)} $SID -g"
    },
    Preset(R.string.preset_combustion_3y, PresetSet.Transits, Change.Combustion) {
        "swetest -b1.1.${it.year - 1} -ut0 -p23456 -d0 -fTPls -n${it.daysFrom(it.year - 1, it.year + 2)} $SID -g"
    },
    Preset(R.string.preset_war_3y, PresetSet.Transits, Change.War) {
        "swetest -b1.1.${it.year - 1} -ut0 -p23456 -fTPlb -n${it.daysFrom(it.year - 1, it.year + 2) * 2 - 1} -s720m $SID -g"
    },
    Preset(R.string.preset_exchange_3y, PresetSet.Transits, Change.Exchange) {
        "swetest -b1.1.${it.year - 1} -ut0 -p023456 -fTPl -n${it.daysFrom(it.year - 1, it.year + 2)} $SID -g"
    },
    Preset(R.string.preset_sade_sati_30y, PresetSet.Transits, Change.SadeSati) {
        "swetest ${it.current()} -p156t -fTPl -n2192 -s5 $SID -g"
    },
    // a step of a day (5 days lose ~15 % of the events, JH start); swetest stops after 36525 rows, a row a body: 13 years
    // of 7 bodies are 33 243
    Preset(R.string.preset_stellium, PresetSet.Transits, Change.Stellium) {
        "swetest -b1.1.${it.year - 4} -ut0 -p023456t -fTPl -n${it.daysFrom(it.year - 4, it.year + 9)} $SID -g"
    },
)

/** sidereal first: the app is mostly opened for Jyotisha */
val PRESETS: List<Preset> = SIDEREAL + TROPICAL + TRANSITS

/** a preset made for a day: [line] is what its tile edits */
class MadePreset(val preset: Preset, val line: String)

fun makePresets(today: Today): List<MadePreset> = PRESETS.map { MadePreset(it, it.make(today)) }
