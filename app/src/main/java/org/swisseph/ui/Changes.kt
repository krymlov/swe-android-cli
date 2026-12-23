package org.swisseph.ui

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.floor
import org.swisseph.builder.Julian

/**
 * "Only the changes" of a table that swetest prints with a step: swetest does not look for the moment a body enters a sign or
 * a nakshatra, so the screen keeps the first row of each body and the rows where its sign, nakshatra, pada, direction,
 * tithi, karana, yoga or phase is no longer the one of the step before. The moment is interpolated between the two steps
 * (the Ascendant, and a step so long that parts were skipped in it: both steps are shown).
 *
 * Reads only the tab-separated rows of `-g`: the time (`-fT`), the body (`-fP`) and one value — `Z` (sign, degrees,
 * minutes, seconds), `l` (decimal degrees) or `s` (speed). Nakshatras, tithis and the rest are plain arithmetic on the
 * longitude; with `-sid…` they are sidereal.
 */
enum class Change {
    Sign, Nakshatra, Pada, Motion, Tithi, Karana, Yoga, Phase, Lagna,

    /** 21.12.2026, the "Transits" presets (`Transits.kt`): events of two or more bodies, not the parts of one */
    Conjunction, Drishti, Combustion, War, SameSign, SameNakshatra, Exchange, Stellium, SadeSati, Return;

    val transit: Boolean get() = ordinal >= Conjunction.ordinal

    /** its periods begin and end at a step: nothing is interpolated */
    val stepped: Boolean get() = this in setOf(SameSign, SameNakshatra, Exchange, Stellium, SadeSati)

    /** the size of one part of the circle, null for [Motion] and the transits */
    val part: Double?
        get() = when (this) {
            Sign, Lagna -> 30.0
            Nakshatra, Yoga -> 360.0 / 27
            Pada -> 360.0 / 108
            Tithi -> 12.0
            Karana -> 6.0
            Phase -> 90.0
            else -> null
        }
}

/** the names the screen shows; [tithis] 30, [karanas] 11 (7 movable, then the 4 fixed ones), [motion] direct and retrograde */
class ChangeNames(
    val signs: List<String>,
    val nakshatras: List<String>,
    val tithis: List<String>,
    val karanas: List<String>,
    val yogas: List<String>,
    val phases: List<String>,
    val motion: List<String>,
    val ketu: String,
    val rahu: String = "Rahu",
    val bodies: Map<String, String> = emptyMap(),
    val conjunction: String = "conjunction",
    val opposition: String = "opposition",
    val sextile: String = "sextile",
    val square: String = "square",
    val trine: String = "trine",
    /** "drishti %d": the house from the one that looks */
    val drishtiOf: String = "drishti %d",
    val combust: String = "combust",
    val war: String = "graha yuddha",
    /** "%s wins" */
    val winnerOf: String = "%s wins",
    val sadeSati: String = "sade sati",
    val returned: String = "return",
) {
    /** the name swetest prints as the screen shows it; of a difference (`Moo-Sun`) and of a sum, both names */
    fun body(name: String): String = bodies[name] ?: when (name) {
        "\u0000Ketu" -> ketu
        "true Node", "mean Node" -> rahu
        "Sun+Moon" -> "${body("Sun")} + ${body("Moon")}"
        else -> Transits.pair(name)?.let { (p, x) -> "${body(p)} – ${body(x)}" } ?: name
    }

    fun drishti(house: Int) = drishtiOf.format(house)
    fun winner(body: String) = winnerOf.format(body)

    fun of(change: Change, part: Int): String = when (change) {
        Change.Sign, Change.Lagna -> signs[part]
        Change.Nakshatra -> nakshatras[part]
        Change.Pada -> "${nakshatras[part / 4]} ${part % 4 + 1}"
        Change.Motion -> motion[part]
        Change.Tithi -> tithis[part]
        Change.Karana -> karanas[karana(part)]
        Change.Yoga -> yogas[part]
        Change.Phase -> phases[part]
        else -> ""
    }

    /** 60 half-tithis: Kimstughna, then Bava … Vishti eight times, then Shakuni, Chatushpada, Naga */
    private fun karana(half: Int): Int = when (half) {
        0 -> 10
        57 -> 7
        58 -> 8
        59 -> 9
        else -> (half - 1) % 7
    }
}

object Changes {
    private val SIGNS = listOf("ar", "ta", "ge", "cn", "le", "vi", "li", "sc", "sa", "cp", "aq", "pi")
    private val ZODIAC = Regex("""^(\d+)\s+([a-z]{2})\s+(\d+)'\s*([\d.]+)""")
    private val TIME = Regex("""^(\d{1,2})\.(\d{1,2})\.(-?\d+)(j?)(?:\s+(\d{1,2}):(\d{2}):(\d{2})(?:\.\d+)?)?""")
    private const val ELONGATION = "Moo-Sun"
    private const val ASCENDANT = "Ascendant"
    private const val YOGA = "Sun+Moon"

    /** [time] counts in the Gregorian calendar whatever the row says ([Calendar] writes it back); [more] — the column after [value]: the speed of `-fTPls`, the latitude of `-fTPlb` */
    internal class Row(val time: LocalDateTime, val timed: Boolean, val body: String, val value: Double, val more: Double?)

    /** at [to], or, with [from], somewhere between the two */
    class Event(val body: String, val from: LocalDateTime?, val to: LocalDateTime, val timed: Boolean, val old: Int?, val new: Int)

    /**
     * What a run of [line] allows: `-g`, and `-f` of exactly a time, a body and one of `Z`, `l`, `s`. Empty otherwise, and
     * when [text] has no such row.
     */
    fun possible(line: String, text: String): List<Change> {
        val args = line.split(Regex("\\s+"))
        if (args.none { it.startsWith("-g") }) return emptyList()
        val format = args.lastOrNull { it.startsWith("-f") }?.removePrefix("-f") ?: return emptyList()
        if (format.length !in 3..4 || format[0] != 'T' || format[1] != 'P') return emptyList()
        val columns = format.substring(2)
        val rows = rows(text).take(400).toList()
        if (rows.isEmpty()) return emptyList()
        val bodies = rows.map { it.body }.toSet()
        val pairs = bodies.all { Transits.isPair(it) }
        return when {
            ELONGATION in bodies && columns.length == 1 && columns in "Zl" -> listOf(Change.Tithi, Change.Karana, Change.Phase)
            // -dX: the differences λ(p) − λ(X)
            pairs && columns[0] == 'l' ->
                listOf(Change.Conjunction, Change.Drishti) + listOfNotNull(Change.Combustion.takeIf { columns == "ls" && Transits.canBurn(bodies) })
            pairs -> emptyList()
            columns == "s" -> listOf(Change.Motion)
            columns == "lb" -> listOfNotNull(Change.War.takeIf { Transits.canFight(bodies) }, Change.Sign)
            columns.length != 1 || columns !in "Zl" -> emptyList()
            ASCENDANT in bodies -> listOf(Change.Lagna)
            "Sun" in bodies && "Moon" in bodies && bodies.size == 2 -> listOf(Change.Yoga, Change.Nakshatra)
            else -> listOf(Change.Sign, Change.Nakshatra, Change.Pada) + several(bodies)
        }
    }

    /** what four bodies or more (Ketu counted) allow: two in a sign or a nakshatra, an exchange, a stellium; sade sati with the Moon and Saturn */
    private fun several(bodies: Set<String>): List<Change> {
        val n = bodies.count { !it.startsWith("house") } + bodies.count { Transits.isNode(it) }
        if (n < 4) return emptyList()
        return listOfNotNull(
            Change.SadeSati.takeIf { "Moon" in bodies && "Saturn" in bodies },
            Change.Return.takeIf { "Moon" in bodies && "Saturn" in bodies },
            Change.SameSign,
            Change.SameNakshatra,
            Change.Exchange.takeIf { Transits.hasLords(bodies) },
            Change.Stellium.takeIf { n >= 5 },
        )
    }

    fun events(text: String, change: Change): List<Event> {
        val last = HashMap<String, Row>()
        val order = ArrayList<Event>()
        for (row in series(text, change)) {
            val part = part(change, row.value)
            val before = last[row.body]
            if (before == null) {
                order += Event(row.body, null, row.time, row.timed, null, part)
            } else {
                val oldPart = part(change, before.value)
                if (oldPart != part) {
                    val time = when {
                        change == Change.Motion -> {
                            val s0 = before.value
                            val s1 = row.value
                            val denom = s1 - s0
                            if (kotlin.math.abs(denom) > 1e-6) lerp(before.time, row.time, -s0 / denom) else row.time
                        }
                        change.part != null && change != Change.Lagna -> {
                            val p = change.part!!
                            val total = (360.0 / p).toInt()
                            val moved = (part - oldPart + total) % total
                            if (moved != 1 && moved != total - 1) {
                                // more than one border in a step: there is no one moment, only "between these two"
                                null
                            } else {
                                val angle = (if (moved == 1) part else oldPart) * p
                                val d0 = wrap(before.value - angle)
                                val d1 = wrap(row.value - angle)
                                val denom = d1 - d0
                                if (kotlin.math.abs(denom) > 1e-6) lerp(before.time, row.time, -d0 / denom) else row.time
                            }
                        }
                        else -> null
                    }
                    if (time != null) {
                        order += Event(row.body, null, time, clock(before.time, row.time, isNode(row.body)), oldPart, part)
                    } else {
                        order += Event(row.body, before.time, row.time, row.timed, oldPart, part)
                    }
                }
            }
            last[row.body] = row
        }
        return order
    }

    /**
     * Whether a moment interpolated between the steps [a] and [b] is worth its time of day, or only its date. Against swetest
     * with a fine step: exact to the minute with steps of an hour or two, within an hour with a day, 5 to 19 hours off with
     * 3 to 10 days; a true [node] wobbles and is up to 6 hours off with a day already.
     */
    internal fun clock(a: LocalDateTime, b: LocalDateTime, node: Boolean = false): Boolean {
        val step = Duration.between(a, b)
        return if (node) step < DAY else step <= DAY
    }

    internal val DAY: Duration = Duration.ofDays(1)

    private fun isNode(body: String) = body == KETU || body.endsWith("Node")

    /** the events as text: one row each, the moment (only its date, when the step is too long for a time) in [zone], null = UT */
    fun format(text: String, change: Change, names: ChangeNames, zone: ZoneId?, threshold: Int = 5): String {
        if (change.transit) return Transits.format(text, change, names, zone, threshold)
        val events = events(text, change).filter { it.old != null }
        val calendar = Calendar(text, zone)
        val moments = events.map { e -> if (e.from == null) calendar.at(e.to, e.timed) else calendar.between(e.from, e.to, e.timed) }
        val first = moments.maxOfOrNull { it.length } ?: 0
        val width = events.maxOfOrNull { label(it.body, names).length } ?: 0
        return events.indices.joinToString("\n") { i ->
            val e = events[i]
            val what = if (e.old == null) names.of(change, e.new) else "${names.of(change, e.old)} → ${names.of(change, e.new)}"
            "${moments[i].padEnd(first)}  ${label(e.body, names).padEnd(width)}  $what"
        }
    }

    /** the note above the events: the lines of the output do not wrap, so it is cut between words to the width of a phone */
    fun folded(note: String, width: Int = 48): String = note.split(' ').fold(StringBuilder() to 0) { (out, used), word ->
        val fits = used == 0 || used + 1 + word.length <= width
        if (out.isNotEmpty()) out.append(if (fits) ' ' else '\n')
        out.append(word) to if (fits && used > 0) used + 1 + word.length else word.length
    }.first.toString()

    private fun label(body: String, names: ChangeNames) = names.body(body)

    private const val KETU = "\u0000Ketu"

    private fun part(change: Change, value: Double): Int = when (change) {
        Change.Motion -> if (value < 0) 1 else 0
        else -> {
            val p = change.part!!
            val n = (360.0 / p).toInt()
            (floor(norm(value) / p).toInt()).coerceIn(0, n - 1)
        }
    }

    private fun norm(x: Double): Double = ((x % 360.0) + 360.0) % 360.0

    /** the rows the change needs: the Ascendant, the elongation, the sum for a yoga; Ketu next to a node */
    private fun series(text: String, change: Change): Sequence<Row> {
        val all = rows(text)
        return when (change) {
            Change.Lagna -> all.filter { it.body == ASCENDANT }
            Change.Tithi, Change.Karana, Change.Phase -> all.filter { it.body == ELONGATION }
            Change.Yoga -> sequence {
                var sun: Row? = null
                for (r in all) when (r.body) {
                    "Sun" -> sun = r
                    "Moon" -> sun?.takeIf { it.time == r.time }?.let { yield(Row(r.time, r.timed, YOGA, it.value + r.value, null)) }
                }
            }
            Change.Motion -> all
            else -> if (change.transit) emptySequence() else all.filter { !it.body.startsWith("house") }.flatMap { r ->
                if (isNode(r.body)) sequenceOf(r, Row(r.time, r.timed, KETU, r.value + 180, null)) else sequenceOf(r)
            }
        }
    }

    /** a row a body, or with `-hor` a row a step: then the bodies follow each other in it */
    internal fun rows(text: String): Sequence<Row> = text.lineSequence().flatMap { line ->
        val f = line.split('\t').map { it.trim() }.dropLastWhile { it.isEmpty() }
        if (f.size < 3) return@flatMap emptySequence<Row>()
        val t = TIME.find(f[0]) ?: return@flatMap emptySequence<Row>()
        val timed = t.groupValues[5].isNotEmpty()
        val time = runCatching {
            val day = date(t).atStartOfDay()
            // added, not set: swetest rounds the last half second of a day to 24:00:00
            if (!timed) day else day.plusHours(t.groupValues[5].toLong()).plusMinutes(t.groupValues[6].toLong()).plusSeconds(t.groupValues[7].toLong())
        }.getOrNull() ?: return@flatMap emptySequence<Row>()
        // a name, then its values up to the next name
        val size = ((3 until f.size).firstOrNull { value(f[it]) == null } ?: f.size) - 1
        (1 until f.size - 1 step size).asSequence().mapNotNull { i ->
            value(f[i + 1])?.let { Row(time, timed, f[i], it, if (size > 2) f.getOrNull(i + 2)?.toDoubleOrNull() else null) }
        }
    }

    /** the day of a row, "29.02.1500j" (Julian) or "15.10.1582", in the Gregorian calendar */
    private fun date(t: MatchResult): LocalDate {
        val (d, m, y) = t.destructured.toList().take(3).map { it.toInt() }
        if (t.groupValues[4].isEmpty()) return LocalDate.of(y, m, d)
        return LocalDate.ofEpochDay((Julian.day(y, m, d, gregorian = false) - EPOCH).toLong())
    }

    /** the Julian day of 1.1.1970, 0:00 */
    private const val EPOCH = 2440587.5
    private val REFORM = LocalDate.of(1582, 10, 15)

    private fun value(s: String): Double? {
        ZODIAC.find(s)?.let { z ->
            val sign = SIGNS.indexOf(z.groupValues[2]).takeIf { it >= 0 } ?: return null
            return sign * 30 + z.groupValues[1].toInt() + z.groupValues[3].toInt() / 60.0 + z.groupValues[4].toDouble() / 3600.0
        }
        return s.toDoubleOrNull()
    }

    private fun wrap(x: Double): Double = norm(x + 180) - 180

    private fun lerp(a: LocalDateTime, b: LocalDateTime, k: Double): LocalDateTime =
        a.plusSeconds((ChronoUnit.SECONDS.between(a, b) * k.coerceIn(0.0, 1.0)).toLong())

    /**
     * Writes the moments of [text] in [zone] (null = UT) and in the calendar of its rows: swetest marks the Julian ones with
     * a `j`, by itself up to 4.10.1582, with `-b…jul` all of them, with `-b…greg` none.
     */
    internal class Calendar(text: String, private val zone: ZoneId?) {
        private val julianBefore: LocalDate = run {
            val last = text.lineSequence().mapNotNull { TIME.find(it) }.filter { it.groupValues[4].isNotEmpty() }
                .mapNotNull { runCatching { date(it) }.getOrNull() }.maxOrNull()
            when {
                last == null -> LocalDate.MIN
                last < REFORM -> REFORM
                else -> LocalDate.MAX
            }
        }

        fun at(t: LocalDateTime, timed: Boolean): String = local(t).let { if (timed) "${day(it)} ${clock(it)}" else day(it) }

        /** "21.12.2026 05:10–05:15", "05.01.2026–06.01.2026" */
        fun between(a: LocalDateTime, b: LocalDateTime, timed: Boolean): String =
            if (timed && local(a).toLocalDate() == local(b).toLocalDate()) "${at(a, true)}–${clock(local(b))}" else "${at(a, timed)}–${at(b, timed)}"

        private fun local(t: LocalDateTime): LocalDateTime =
            if (zone == null) t else t.atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDateTime()

        private fun clock(t: LocalDateTime) = "${two(t.hour)}:${two(t.minute)}"

        /** as swetest prints it, years before Christ too: `%02d.%02d.%04d` */
        private fun day(t: LocalDateTime): String {
            val date = t.toLocalDate()
            if (date >= julianBefore) return day(date.dayOfMonth, date.monthValue, date.year)
            return Julian.date(date.toEpochDay() + EPOCH, gregorian = false).let { day(it.day, it.month, it.year) } + "j"
        }

        private fun day(d: Int, m: Int, y: Int) =
            "${two(d)}.${two(m)}." + if (y < 0) "-" + (-y).toString().padStart(3, '0') else y.toString().padStart(4, '0')

        private fun two(n: Int) = n.toString().padStart(2, '0')
    }
}
