package org.swisseph.ui

import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/**
 * The events of the "Transits" presets (21.12.2026, from the jyotisa-uajhora session): swetest prints a series with a step,
 * these are found in it by arithmetic.
 *
 * * `-dX` prints `λ(p) − λ(X)` in −180…+180 under a label like `Sat-Jup`: an aspect of angle a is the step where
 *   `λ(p) − λ(X) − a` changes its sign while it is near 0, the moment is `t0 + step · d0 / (d0 − d1)`.
 * * the periods (combustion, war, two in a sign, an exchange, sade sati) begin and end between two steps; a border that is a
 *   distance is interpolated like an aspect.
 * * a stellium is a row at its beginning and at each change of the bodies, while there are at least [threshold] of them.
 */
internal object Transits {
    private val PAIR = Regex("""^(\w{3})-(\w{3})$""")
    private val NAMES = mapOf(
        "Sun" to "Sun", "Moo" to "Moon", "Mer" to "Mercury", "Ven" to "Venus", "Mar" to "Mars", "Jup" to "Jupiter",
        "Sat" to "Saturn", "Ura" to "Uranus", "Nep" to "Neptune", "Plu" to "Pluto", "tru" to "true Node", "mea" to "mean Node",
    )

    /** the angles of λ(p) − λ(X) at which X casts a drishti on p: all the 7th, Mars the 4th and 8th, Jupiter 5th, 9th, Saturn 3rd, 10th */
    private fun drishti(x: String): List<Double> = listOf(180.0) + when (x) {
        "Mars" -> listOf(90.0, -150.0)
        "Jupiter" -> listOf(120.0, -120.0)
        "Saturn" -> listOf(60.0, -90.0)
        else -> emptyList()
    }

    /** the orb of combustion (asta), with the relative speed: retrograde Mercury and Venus have smaller ones */
    private fun orb(body: String, speed: Double?): Double? = when (body) {
        "Mars" -> 17.0
        "Mercury" -> if ((speed ?: 0.0) < 0) 12.0 else 14.0
        "Jupiter" -> 11.0
        "Venus" -> if ((speed ?: 0.0) < 0) 8.0 else 10.0
        "Saturn" -> 15.0
        else -> null
    }

    private val TARA = listOf("Mercury", "Venus", "Mars", "Jupiter", "Saturn")

    /** the lords of the signs Aries … Pisces */
    private val LORDS = listOf("Mars", "Venus", "Mercury", "Moon", "Sun", "Mercury", "Venus", "Mars", "Jupiter", "Saturn", "Saturn", "Jupiter")

    fun isPair(body: String) = PAIR.matches(body)

    fun isNode(body: String) = body.endsWith("Node")

    /** p and X of a `-dX` label, as swetest names them */
    fun pair(label: String): Pair<String, String>? = PAIR.find(label)?.let { m ->
        (NAMES[m.groupValues[1]] ?: m.groupValues[1]) to (NAMES[m.groupValues[2]] ?: m.groupValues[2])
    }

    fun hasLords(bodies: Collection<String>) = bodies.count { it in LORDS } >= 2

    fun canBurn(bodies: Collection<String>) = bodies.any { b -> pair(b)?.let { it.second == "Sun" && orb(it.first, 0.0) != null } == true }

    fun canFight(bodies: Collection<String>) = bodies.count { it in TARA } >= 2

    /** one event: [from] alone is a moment, with [to] a period; [start] — a stellium that has just reached its threshold */
    class Event(val from: LocalDateTime, val to: LocalDateTime?, val who: String, val what: String, val start: Boolean = false)

    fun events(text: String, change: Change, names: ChangeNames, threshold: Int = 5): List<Event> {
        val rows = Changes.rows(text).toList()
        val sidereal = "-sid27" in text || "-sid" in text
        val list = when (change) {
            Change.Sign -> signIngresses(rows, names)
            Change.Conjunction -> aspects(rows, names, drishti = false, sidereal = sidereal)
            Change.Drishti -> aspects(rows, names, drishti = true, sidereal = sidereal)
            Change.Combustion -> combustion(rows, names)
            Change.War -> war(rows, names)
            Change.SameSign -> together(rows, names, Change.Sign)
            Change.SameNakshatra -> together(rows, names, Change.Nakshatra)
            Change.Exchange -> exchange(rows, names)
            Change.Stellium -> stellium(rows, names, threshold)
            Change.SadeSati -> sadeSati(rows, names)
            Change.Return -> returns(rows, names)
            else -> emptyList()
        }
        return list.sortedBy { it.from }
    }

    private fun signIngresses(rows: List<Changes.Row>, names: ChangeNames): List<Event> {
        val out = ArrayList<Event>()
        for ((body, series) in rows.groupBy { it.body }) {
            for (i in 1 until series.size) {
                val r0 = series[i - 1]
                val r1 = series[i]
                val s0 = sign(r0.value)
                val s1 = sign(r1.value)
                if (s0 != s1) {
                    val total = 12
                    val boundaryPart = if ((s1 - s0 + total) % total == 1) s1 else s0
                    val angle = boundaryPart * 30.0
                    val d0 = wrap(r0.value - angle)
                    val d1 = wrap(r1.value - angle)
                    val denom = d1 - d0
                    val time = if (abs(denom) > 1e-6) lerp(r0.time, r1.time, -d0 / denom) else r1.time
                    out += Event(time, null, label(body, names), "${names.signs[s0]} → ${names.signs[s1]}")
                }
            }
        }
        return out
    }

    fun format(text: String, change: Change, names: ChangeNames, zone: ZoneId?, threshold: Int = 5): String {
        val events = events(text, change, names, threshold)
        // the step of the table: the first two moments of it
        val times = Changes.rows(text).map { it.time }.distinct().take(2).toList()
        val timed = times.size < 2 || if (change.stepped) Duration.between(times[0], times[1]) < Changes.DAY else Changes.clock(times[0], times[1])
        val calendar = Changes.Calendar(text, zone)
        val moments = events.map { e ->
            val a = calendar.at(e.from, timed)
            if (e.to == null) a else "$a–${calendar.at(e.to, timed)}"
        }
        val first = moments.maxOfOrNull { it.length } ?: 0
        val width = events.maxOfOrNull { it.who.length } ?: 0
        return events.indices.joinToString("\n") { i -> "${moments[i].padEnd(first)}  ${events[i].who.padEnd(width)}  ${events[i].what}".trimEnd() }
    }

    // ------------------------------------------------------------------------------------------------------------------ aspects

    private fun aspects(rows: List<Changes.Row>, names: ChangeNames, drishti: Boolean, sidereal: Boolean): List<Event> {
        val out = ArrayList<Event>()
        for ((label, series) in rows.filter { isPair(it.body) }.groupBy { it.body }) {
            val (p, x) = pair(label) ?: continue
            val angles = if (sidereal && drishti) drishti(x) else if (!sidereal && drishti) westernAspects() else listOf(0.0, 180.0)
            val sides = if (drishti && sidereal && isNode(p)) listOf(p to 0.0, names.ketu to 180.0) else listOf(p to 0.0)
            for ((who, shift) in sides) for (a in angles) {
                for (t in crossings(series.map { it.time to it.value + shift }, a, wobbles(p) || wobbles(x))) {
                    out += if (drishti) {
                        if (sidereal) Event(t, null, "${label(x, names)} → ${label(who, names)}", names.drishti(house(a)))
                        else westernAspectEvent(t, x, who, a, names)
                    } else conjunction(t, p, x, a, names)
                }
            }
        }
        return out
    }

    private fun westernAspects(): List<Double> = listOf(0.0, 60.0, -60.0, 90.0, -90.0, 120.0, -120.0, 180.0)

    private fun westernAspectEvent(t: LocalDateTime, x: String, who: String, a: Double, names: ChangeNames): Event {
        val aspectName = when (((norm(a) + 0.5).toInt()) % 360) {
            0 -> names.conjunction
            60, 300 -> names.sextile
            90, 270 -> names.square
            120, 240 -> names.trine
            180 -> names.opposition
            else -> "${norm(a)}°"
        }
        return Event(t, null, "${label(x, names)} – ${label(who, names)}", aspectName)
    }

    /** a node meets a body at 0 as Rahu and at 180 as Ketu: both are conjunctions */
    private fun conjunction(t: LocalDateTime, p: String, x: String, a: Double, names: ChangeNames): Event {
        val opposite = a != 0.0
        fun side(b: String) = if (isNode(b)) (if (opposite) names.ketu else names.rahu) else label(b, names)
        return if (isNode(p) || isNode(x)) Event(t, null, "${side(p)} – ${side(x)}", names.conjunction)
        else Event(t, null, "${label(p, names)} – ${label(x, names)}", if (opposite) names.opposition else names.conjunction)
    }

    /** the house from X where p stands when λ(p) − λ(X) = [a] */
    private fun house(a: Double) = floor(norm(a) / 30).toInt() + 1

    /** the true node swings about the mean one, up to 1.5° within days; the mean node and the planets do not */
    private fun wobbles(body: String) = body == "true Node"

    /**
     * The moments a series of (time, λ(p) − λ(X)) passes [angle]. Near a station a planet passes the same angle twice within
     * days: these are two events. Only the swing of a true node is [glue]d into one.
     */
    private fun crossings(series: List<Pair<LocalDateTime, Double>>, angle: Double, glue: Boolean): List<LocalDateTime> {
        val out = ArrayList<LocalDateTime>()
        for (i in 1 until series.size) {
            val (t0, v0) = series[i - 1]
            val (t1, v1) = series[i]
            val d0 = wrap(v0 - angle)
            val d1 = wrap(v1 - angle)
            if (abs(d0) >= 90 || abs(d1) >= 90) continue
            if ((d0 < 0 && d1 >= 0) || (d0 > 0 && d1 <= 0)) {
                val t = lerp(t0, t1, d0 / (d0 - d1))
                // near a station Jupiter crosses a true node twice within days (23 and 29.01.2016) — one event
                if (!glue || out.isEmpty() || ChronoUnit.DAYS.between(out.last(), t) >= GLUE_DAYS) out += t
            }
        }
        return out
    }

    /** crossings of the same angle by a true node closer than this are one event (JH start, 21.12.2026) */
    private const val GLUE_DAYS = 15L

    // ------------------------------------------------------------------------------------------------------------------ periods

    /**
     * The periods a function of each step is below 0; [f] null — not known at that step. A border between steps is
     * interpolated where [f] is a distance ([smooth]), else it is the inner step.
     */
    private fun periods(times: List<LocalDateTime>, f: List<Double?>, smooth: Boolean): List<Pair<LocalDateTime, LocalDateTime>> {
        val out = ArrayList<Pair<LocalDateTime, LocalDateTime>>()
        var from: LocalDateTime? = null
        for (i in times.indices) {
            val v = f[i]
            val inside = v != null && v < 0
            val before = if (i > 0) f[i - 1] else null
            if (inside && from == null) {
                from = if (smooth && before != null && v != null) lerp(times[i - 1], times[i], before / (before - v)) else times[i]
            } else if (!inside && from != null) {
                out += from to (if (smooth && before != null && v != null) lerp(times[i - 1], times[i], before / (before - v)) else times[i - 1])
                from = null
            }
        }
        if (from != null) out += from to times.last()
        return out
    }

    private fun combustion(rows: List<Changes.Row>, names: ChangeNames): List<Event> {
        val out = ArrayList<Event>()
        for ((label, series) in rows.filter { isPair(it.body) }.groupBy { it.body }) {
            val (p, x) = pair(label) ?: continue
            if (x != "Sun" || orb(p, 0.0) == null) continue
            val f = series.map { abs(it.value) - orb(p, it.more)!! }
            periods(series.map { it.time }, f, smooth = true).forEach { (a, b) -> out += Event(a, b, label(p, names), names.combust) }
        }
        return out
    }

    /** the moments, in order, and for each the rows of the bodies [keep] allows; Ketu after a node */
    private fun steps(rows: List<Changes.Row>, names: ChangeNames, keep: (String) -> Boolean): List<Pair<LocalDateTime, Map<String, Changes.Row>>> {
        val out = LinkedHashMap<LocalDateTime, LinkedHashMap<String, Changes.Row>>()
        for (r in rows) {
            if (!keep(r.body)) continue
            val m = out.getOrPut(r.time) { LinkedHashMap() }
            m[r.body] = r
            if (isNode(r.body)) m[names.ketu] = Changes.Row(r.time, r.timed, names.ketu, r.value + 180, null)
        }
        return out.map { it.key to it.value }
    }

    private fun bodiesOf(steps: List<Pair<LocalDateTime, Map<String, Changes.Row>>>) = steps.flatMap { it.second.keys }.distinct()

    private fun war(rows: List<Changes.Row>, names: ChangeNames): List<Event> {
        val steps = steps(rows, names) { it in TARA }
        val bodies = bodiesOf(steps)
        val out = ArrayList<Event>()
        val times = steps.map { it.first }
        for (i in bodies.indices) for (j in i + 1 until bodies.size) {
            val (a, b) = bodies[i] to bodies[j]
            val gap = steps.map { (_, m) -> m[a]?.let { ra -> m[b]?.let { rb -> abs(wrap(ra.value - rb.value)) } } }
            for ((from, to) in periods(times, gap.map { it?.minus(1.0) }, smooth = true)) {
                // the winner is the one further north at the closest step of the period
                val k = times.indices.filter { times[it] in from..to }.minByOrNull { gap[it] ?: 999.0 }
                val m = k?.let { steps[it].second }
                val winner = m?.let { if ((it[a]?.more ?: 0.0) >= (it[b]?.more ?: 0.0)) a else b }
                out += Event(from, to, "${label(a, names)} – ${label(b, names)}", if (winner == null) names.war else names.winner(label(winner, names)))
            }
        }
        return out
    }

    private fun together(rows: List<Changes.Row>, names: ChangeNames, part: Change): List<Event> {
        val steps = steps(rows, names) { !isPair(it) && !it.startsWith("house") && it != "Ascendant" }
        val bodies = bodiesOf(steps)
        val size = part.part!!
        val times = steps.map { it.first }
        val out = ArrayList<Event>()
        for (i in bodies.indices) for (j in i + 1 until bodies.size) {
            val (a, b) = bodies[i] to bodies[j]
            val shared = steps.map { (_, m) ->
                val pa = m[a]?.let { floor(norm(it.value) / size).toInt() }
                val pb = m[b]?.let { floor(norm(it.value) / size).toInt() }
                if (pa != null && pa == pb) pa else null
            }
            // a new period also where both go on to the next part together
            var k = 0
            while (k < shared.size) {
                val p = shared[k]
                if (p == null) { k++; continue }
                var e = k
                while (e + 1 < shared.size && shared[e + 1] == p) e++
                out += Event(times[k], times[e], "${label(a, names)} + ${label(b, names)}", names.of(part, p))
                k = e + 1
            }
        }
        return out
    }

    private fun exchange(rows: List<Changes.Row>, names: ChangeNames): List<Event> {
        val steps = steps(rows, names) { it in LORDS }
        val bodies = bodiesOf(steps)
        val times = steps.map { it.first }
        val out = ArrayList<Event>()
        for (i in bodies.indices) for (j in i + 1 until bodies.size) {
            val (a, b) = bodies[i] to bodies[j]
            val signs = steps.map { (_, m) ->
                val sa = m[a]?.let { sign(it.value) }
                val sb = m[b]?.let { sign(it.value) }
                if (sa != null && sb != null && LORDS[sa] == b && LORDS[sb] == a) sa to sb else null
            }
            var k = 0
            while (k < signs.size) {
                val s = signs[k]
                if (s == null) { k++; continue }
                var e = k
                while (e + 1 < signs.size && signs[e + 1] == s) e++
                out += Event(times[k], times[e], "${label(a, names)} ↔ ${label(b, names)}", "${names.signs[s.first]} ↔ ${names.signs[s.second]}")
                k = e + 1
            }
        }
        return out
    }

    /** a row at the beginning of a stellium and at each change of its bodies, while there are at least [threshold] */
    private fun stellium(rows: List<Changes.Row>, names: ChangeNames, threshold: Int): List<Event> {
        val steps = steps(rows, names) { !isPair(it) && !it.startsWith("house") && it != "Ascendant" }
        val out = ArrayList<Event>()
        var before = emptyMap<Int, List<String>>()
        for ((t, m) in steps) {
            val now = m.values.groupBy({ sign(it.value) }, { it.body }).filterValues { it.size >= threshold }
            for ((s, bodies) in now.toSortedMap()) {
                val old = before[s]
                if (old == bodies) continue
                out += Event(t, null, names.signs[s], "${bodies.size}: ${bodies.joinToString(", ") { label(it, names) }}", start = old == null)
            }
            before = now
        }
        return out
    }

    /** Saturn in the 12th, 1st and 2nd sign from the sign of the Moon of the first step (the birth) */
    private fun sadeSati(rows: List<Changes.Row>, names: ChangeNames): List<Event> {
        val moon = rows.firstOrNull { it.body == "Moon" }?.let { sign(it.value) } ?: return emptyList()
        val saturn = rows.filter { it.body == "Saturn" }
        val phase = saturn.map { r ->
            when ((sign(r.value) - moon + 12) % 12) {
                11 -> 1
                0 -> 2
                1 -> 3
                else -> 0
            }
        }
        val out = ArrayList<Event>()
        var k = 0
        while (k < phase.size) {
            val p = phase[k]
            if (p == 0) { k++; continue }
            var e = k
            while (e + 1 < phase.size && phase[e + 1] == p) e++
            out += Event(saturn[k].time, saturn[e].time, label("Saturn", names), "${names.sadeSati} $p/3, ${names.signs[sign(saturn[k].value)]}")
            k = e + 1
        }
        return out
    }

    /** a body back at its longitude of the first step (the birth): Jupiter, Saturn, the nodes */
    private fun returns(rows: List<Changes.Row>, names: ChangeNames): List<Event> {
        val out = ArrayList<Event>()
        for ((body, series) in rows.filter { it.body == "Jupiter" || it.body == "Saturn" || isNode(it.body) }.groupBy { it.body }) {
            val natal = series.first().value
            crossings(series.drop(1).map { it.time to wrap(it.value - natal) }, 0.0, wobbles(body)).forEach { out += Event(it, null, label(body, names), names.returned) }
        }
        return out
    }

    // ------------------------------------------------------------------------------------------------------------------ arithmetic

    private fun label(body: String, names: ChangeNames) = names.body(body)

    private fun sign(x: Double) = floor(norm(x) / 30).toInt().coerceIn(0, 11)

    private fun norm(x: Double): Double = ((x % 360.0) + 360.0) % 360.0

    /** −180 … +180 */
    private fun wrap(x: Double): Double = norm(x + 180) - 180

    private fun lerp(a: LocalDateTime, b: LocalDateTime, k: Double): LocalDateTime =
        a.plusSeconds((ChronoUnit.SECONDS.between(a, b) * k.coerceIn(0.0, 1.0)).roundToLong())
}
