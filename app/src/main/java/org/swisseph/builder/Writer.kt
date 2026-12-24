package org.swisseph.builder

import java.math.BigDecimal

/**
 * [CommandState] -> the arguments of `swetest`, in a fixed order and with the full names of the options, so that
 * the traps of reading (glued times, two places, short prefixes) cannot appear. [CommandState.extra] goes first:
 * the options of the model come later and win. `-edir` is not written: the runner adds it.
 */
object Writer {
    fun write(s: CommandState): List<String> = buildList {
        addAll(s.extra)
        val task = s.task
        when (task) {
            is Task.Help -> {
                add(task.topic.option)
                return@buildList
            }
            is Task.AaTest -> add("-testaa${task.year}")
            Task.Raw -> return@buildList
            else -> Unit
        }
        moment(s.moment)
        task(task, s)
        steps(s.steps)
        place(s, task)
        observer(s.observer)
        // the later one names the ayanamsa, and only `-sid…` keeps the plane and the numbers of the user
        if (task is Task.Ayanamsa) add("-ay${if (s.zodiac == Zodiac.Tropical) task.mode else task.mode and 0xFF}")
        zodiac(s.zodiac)
        ephemeris(s.ephemeris)
        Correction.entries.filter { it in s.corrections }.forEach { add(it.option) }
        s.speed.option?.let(::add)
        objects(s.objects)
        output(s.output, s.extra)
        s.atmosphere?.let { add("-at${num(it.pressure)},${num(it.temperature)},${num(it.humidity)},${num(it.visibility)}") }
        s.eye?.let {
            if (it.optics) {
                add("-opt" + listOf(it.age, it.snellen, it.binocular, it.magnification, it.aperture, it.transmission).joinToString(",", transform = ::num))
            } else {
                add("-obs${num(it.age)},${num(it.snellen)}")
            }
        }
    }

    private fun MutableList<String>.moment(m: Moment) {
        when (val d = m.date) {
            is Date.Calendar -> add("-b${d.day}.${d.month}.${d.year}${d.calendar.suffix}")
            is Date.JulianDay -> add("-bj${num(d.value)}${d.calendar.suffix}")
            is Date.Raw -> add("-b${d.text}")
            null -> Unit
        }
        val clock = m.clock.orEmpty()
        when (m.scale) {
            TimeScale.TT -> if (clock.isNotEmpty()) add("-t$clock")
            TimeScale.UT -> add("-ut$clock")
            TimeScale.UTC -> add("-utc$clock")
            TimeScale.LMT -> add("-lmt$clock")
            TimeScale.LAT -> {
                add("-lat")
                if (clock.isNotEmpty()) add("-t$clock")
            }
        }
    }

    private fun MutableList<String>.task(task: Task, s: CommandState) {
        when (task) {
            is Task.Positions -> {
                add("-p${task.bodies}")
                task.relation?.let { add("${it.kind.option}${it.body}") }
            }
            is Task.OrbitalElements -> {
                add("-p${task.bodies}")
                task.relation?.let { add("${it.kind.option}${it.body}") }
                add("-orbel")
            }
            is Task.SolarEclipse -> {
                add("-solecl")
                types(task.types)
                task.centrality?.let { add(it.option) }
                if (task.local) add("-local")
                if (task.backward) add("-bwd")
            }
            is Task.LunarEclipse -> {
                add("-lunecl")
                types(task.types)
                when (task.scope) {
                    LunarScope.Global -> Unit
                    LunarScope.Local -> add("-local")
                    LunarScope.How -> add("-how")
                }
                if (task.backward) add("-bwd")
            }
            is Task.Occultation -> {
                add("-occult")
                add(target(task.target))
                types(task.types)
                task.centrality?.let { add(it.option) }
                if (task.local) add("-local")
                if (task.backward) add("-bwd")
            }
            is Task.RiseSet -> {
                add("-rise")
                add(target(task.target))
                if (task.hindu) add("-hindu")
                if (task.center && !task.hindu) add("-disccenter")
                if (task.bottom) add("-discbottom")
                if (!task.refraction && !task.hindu) add("-norefrac")
            }
            is Task.MeridianTransit -> {
                add("-metr")
                add(target(task.target))
            }
            is Task.Heliacal -> {
                add("-hev${task.event}${if (task.arcusVisionis) "AV" else ""}")
                add(target(task.target))
            }
            is Task.AsteroidsNear -> add("-astpos${num(task.longitude)},${num(task.orb)}")
            is Task.Ayanamsa, is Task.AaTest, is Task.Help, Task.Raw -> Unit
        }
        if (s.output.columns != Catalog.DEFAULT_COLUMNS || s.extra.any { it.startsWith("-i") }) {
            if (task !is Task.AaTest || s.output.columns != Catalog.AA_COLUMNS) add("-f${s.output.columns}")
        }
    }

    /** an empty `-p` leaves the target as `\u0000`: an illegal letter, kept so that the line reads back the same */
    private fun target(c: Char) = if (c == '\u0000') "-p" else "-p$c"

    private fun MutableList<String>.types(types: Set<EclipseType>) =
        EclipseType.entries.filter { it in types }.forEach { add(it.option) }

    private fun MutableList<String>.steps(st: Steps) {
        if (st.count != 1) add("-n${st.count}")
        if (st.step != 1.0 || st.unit != StepUnit.Days) add("-s${num(st.step)}${st.unit.suffix}")
    }

    /** `-house` sets the altitude to 0, so `-geopos` / `-topo` follows it when the altitude matters */
    private fun MutableList<String>.place(s: CommandState, task: Task) {
        val houses = (task as? Task.Positions)?.houses
        val p = s.place
        if (houses != null) {
            if (houses.cusps) add(if (p == null) "-house" else "-house${num(p.longitude)},${num(p.latitude)},${houses.system}")
            if (!houses.cusps || houses.method != 0 || p == null) {
                add("-hsy${houses.system}${if (houses.method != 0) houses.method.toString() else ""}")
            }
        }
        val coordinates = p?.let { "${num(it.longitude)},${num(it.latitude)},${num(it.altitude)}" }
        when {
            s.observer == Observer.Topocentric -> add("-topo${coordinates.orEmpty()}")
            p != null && (houses?.cusps != true || p.altitude != 0.0) -> add("-geopos$coordinates")
        }
    }

    private fun MutableList<String>.observer(o: Observer) {
        when (o) {
            Observer.Geocentric, Observer.Topocentric -> Unit
            Observer.Heliocentric -> add("-hel")
            Observer.Barycentric -> add("-bary")
            is Observer.Planetocentric -> add("-pc${o.center}")
        }
    }

    private fun MutableList<String>.zodiac(z: Zodiac) {
        when (z) {
            Zodiac.Tropical -> Unit
            is Zodiac.Sidereal -> {
                add(
                    when (z.plane) {
                        Plane.OfDate -> "-sid${z.mode}"
                        Plane.EclipticT0 -> "-sidt0${z.mode}"
                        Plane.SolarSystem -> "-sidsp${z.mode}"
                    }
                )
                if (z.bits != 0) add("-sidbit${z.bits}")
            }
            is Zodiac.User -> {
                add("-sidudef${num(z.t0)},${num(z.value)}${if (z.t0IsUt) ",jdisut" else ""}")
                val bits = z.plane.bit or z.bits
                if (bits != 0) add("-sidbit$bits")
            }
        }
    }

    private fun MutableList<String>.ephemeris(e: Ephemeris?) {
        when (e) {
            null -> Unit
            Ephemeris.Swiss -> add("-eswe")
            Ephemeris.Moshier -> add("-emos")
            is Ephemeris.Jpl -> add("-ejpl${e.file.orEmpty()}")
        }
    }

    private fun MutableList<String>.objects(o: Objects) {
        o.asteroid?.let { add("-xs$it") }
        o.moon?.let { add("-xv$it") }
        o.star?.let { add("-xf$it") }
        o.fictitious?.let { add("-xz$it") }
    }

    private fun MutableList<String>.output(o: Output, extra: List<String>) {
        o.separator?.let { add(if (it == "\t") "-g" else "-g$it") }
        when (o.header) {
            Header.First -> Unit
            Header.Never -> add("-head")
            Header.Always -> add("+head")
        }
        if (o.horizontal) add("-hor")
        o.rounding.option?.let(::add)
        if (o.extraPrecision) add("-ep")
        if (o.dms) add("-dms")
        if (o.fileLimits) add("-lim")
        if (o.short) add("-short")
    }

    /** a number as `atof` / `sscanf("%lf")` read it back exactly, without an exponent */
    fun num(d: Double): String {
        if (d.isNaN() || d.isInfinite()) return d.toString()
        if (d == Math.rint(d) && kotlin.math.abs(d) < 1e15) {
            return if (d == 0.0 && 1.0 / d < 0) "-0" else d.toLong().toString()
        }
        return BigDecimal(d.toString()).toPlainString()
    }
}
