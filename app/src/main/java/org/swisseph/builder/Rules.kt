package org.swisseph.builder

/** a remark of the rules on a command; [detail] is data for the text (a letter, a file, a number), not a sentence */
data class Note(val level: Level, val code: Code, val detail: String = "") {
    enum class Level {
        /** the rules changed the command themselves; it does what it did, or what was meant */
        Auto,
        /** it runs, but not quite as it seems */
        Warning,
        /** it does not run, or gives nothing useful */
        Error,
    }

    enum class Code {
        // Auto
        DroppedPart, HinduDisc, LmtHeader, UnusedObject,
        // Warning
        MissingFile, AsteroidFile, OutsideMoshier, LineLimit, ManyEvents, SkippedBody, LatNotConverted, LmtReadAsUt, LocalTimeOfEvents, LmtWithoutHeader,
        JulianDayClock, OddClock, HousesInTT, RelationInList, MonthOverflow, FrameWithSidereal, SiderealElements, SiderealGates, ConflictKept, RawDate, SecondBodyIsZero,
        // Error
        NoDate, BadDate, NeedsPlace, BadHouseSystem, BadHouseMethod, BadAyanamsa, BadBody, NoBodies, NeedsNumber, BadTarget,
        FractionalStep, BadCount, IllegalOption, NeedsFile, BadHeliacalEvent, LatOfLocalEclipse, CenterWithoutMoshier, CentralityFindsNothing,
        SeveralKinds, HybridOfPlace, AnnularOccultation, PartialOfStar,
    }
}

/** what the rules know of the device */
data class Env(
    /** the names of the ephemeris files the app has (bundled and imported); empty = unknown, not checked */
    val files: Set<String> = emptySet(),
    /** the engine of the settings, used when the command names none */
    val engine: Ephemeris = Ephemeris.Swiss,
    /** the place a command gets when it needs one and names none: that of the region of the device */
    val place: Place = Place(),
)

data class Checked(val state: CommandState, val notes: List<Note>) {
    val runnable: Boolean get() = notes.none { it.level == Note.Level.Error }
}

/**
 * The rules of the builder (ARCHITECTURE.md, §4): what a command means, what it misses, what `swetest` will do
 * to it. [check] first normalizes the state (Auto: what has no effect goes away, so that the line is short and
 * the screen shows only what acts), then judges it. `Parser.parse(Writer.write(s)) == s` for a normalized `s`.
 */
object Rules {
    private const val MOSHIER_START = 625000.5
    private const val MOSHIER_END = 2818000.5

    /**
     * The ephemerides end at day 8 million. The library writes a day it cannot compute with `%f` into 256 bytes: 1e300 kills
     * the process. Everything below this limit is short.
     */
    private const val DAY_LIMIT = 1e9
    private val TIME_ONLY = setOf("-utc", "-lat", "-lmt")

    fun check(state: CommandState, env: Env = Env()): Checked {
        val notes = mutableListOf<Note>()
        val s = normalize(state, notes, env.place)
        judge(s, env, notes)
        return Checked(s, notes)
    }

    fun normalize(input: CommandState, notes: MutableList<Note> = mutableListOf(), place: Place = Place()): CommandState {
        val task = input.task
        if (task is Task.Raw) return input
        if (task is Task.Help) return CommandState(task = task)
        val parts = Catalog.parts(input)
        fun <T> keep(part: Catalog.Part, value: T, default: T): T {
            if (part in parts || value == default) return value
            notes += Note(Note.Level.Auto, Note.Code.DroppedPart, part.name)
            return default
        }
        var s = input
        s = s.copy(
            task = task.withHouses(keep(Catalog.Part.Houses, task.houses, null)),
            moment = if (task is Task.AaTest) keep(Catalog.Part.Moment, s.moment, Moment()) else s.moment,
            steps = keepSteps(s.steps, parts, notes),
            place = keep(Catalog.Part.Place, s.place, null),
            observer = keep(Catalog.Part.Observer, s.observer, Observer.Geocentric).let {
                if (Catalog.observes(task, it)) it
                else Observer.Geocentric.also { notes += Note(Note.Level.Auto, Note.Code.DroppedPart, Catalog.Part.Observer.name) }
            },
            zodiac = keep(Catalog.Part.Zodiac, s.zodiac, Zodiac.Tropical),
            corrections = keep(Catalog.Part.Corrections, s.corrections, emptySet()),
            // `-speed` is what swetest does without it
            speed = keep(Catalog.Part.Speed, s.speed, Speed.Auto).let {
                if (it != Speed.Precise) it
                else Speed.Auto.also { notes += Note(Note.Level.Auto, Note.Code.DroppedPart, Speed.Precise.option!!) }
            },
            atmosphere = keep(Catalog.Part.Atmosphere, s.atmosphere, null),
            eye = keep(Catalog.Part.Eye, s.eye, null),
            output = s.output.copy(
                columns = keep(Catalog.Part.Columns, s.output.columns, if (task is Task.AaTest) Catalog.AA_COLUMNS else Catalog.DEFAULT_COLUMNS),
            ),
        ).withoutIdle(notes)
        if (task is Task.AaTest) s = s.copy(ephemeris = null)
        if (s.zodiac != Zodiac.Tropical) s = s.withZodiac(s.zodiac)
        // the topocentric observer needs no place of its own in the model: a place without it is `-geopos`
        // nor do the cusps: `-house` without numbers is the default place (0, 51.5)
        val cusps = (s.task as? Task.Positions)?.houses?.cusps == true
        if (s.place == null && (s.observer == Observer.Topocentric || cusps)) s = s.copy(place = place)

        if (task is Task.RiseSet && task.hindu && (!task.center || task.refraction)) {
            notes += Note(Note.Level.Auto, Note.Code.HinduDisc)
            s = s.copy(task = task.copy(center = true, refraction = false))
        }

        // left over after a kind was chosen
        if (Catalog.centrality(task) == Catalog.CentralityEffect.Idle) {
            val (option, without) = when (task) {
                is Task.Occultation -> task.centrality to task.copy(centrality = null)
                is Task.SolarEclipse -> task.centrality to task.copy(centrality = null)
                else -> null to task
            }
            notes += Note(Note.Level.Auto, Note.Code.DroppedPart, option!!.option)
            s = s.copy(task = without)
        }

        // the numbers behind s v f z matter only when their letter is asked for
        val letters = letters(s.task)
        val o = s.objects
        val objects = Objects(
            asteroid = o.asteroid.takeIf { 's' in letters || s.task is Task.AsteroidsNear && it != null },
            moon = o.moon.takeIf { 'v' in letters },
            star = o.star.takeIf { 'f' in letters },
            fictitious = o.fictitious.takeIf { 'z' in letters },
        )
        if (objects != o) {
            notes += Note(Note.Level.Auto, Note.Code.UnusedObject)
            s = s.copy(objects = objects)
        }

        // LMT is converted only while the header is printed: by day it is printed once, else on every line
        if (s.moment.scale == TimeScale.LMT && Catalog.Part.StepSize in parts && s.steps.count > 1 && s.output.header != Header.Never) {
            val header = if (s.steps.unit == StepUnit.Days) Header.First else Header.Always
            if (header != s.output.header) {
                notes += Note(Note.Level.Auto, Note.Code.LmtHeader, header.name)
                s = s.copy(output = s.output.copy(header = header))
            }
        }
        return s
    }

    /** the options of a card that do nothing for the task, while others of the same card act */
    private fun CommandState.withoutIdle(notes: MutableList<Note>): CommandState {
        fun dropped(option: String) { notes += Note(Note.Level.Auto, Note.Code.DroppedPart, option) }
        var o = output
        if (o.header == Header.Always && !Catalog.repeatsHeader(task)) { dropped("+head"); o = o.copy(header = Header.First) }
        if (o.dms && !Catalog.hasDms(task)) { dropped("-dms"); o = o.copy(dms = false) }
        if (o.fileLimits && !Catalog.hasFileLimits(task)) { dropped("-lim"); o = o.copy(fileLimits = false) }
        if (o.short && !Catalog.hasShort(task)) { dropped("-short"); o = o.copy(short = false) }
        val acting = Catalog.corrections(task)
        corrections.filter { it !in acting }.forEach { dropped(it.option) }
        return copy(output = o, corrections = corrections.filter { it in acting }.toSet())
    }

    private fun keepSteps(st: Steps, parts: Set<Catalog.Part>, notes: MutableList<Note>): Steps {
        var r = st
        if (Catalog.Part.Steps !in parts) r = Steps()
        else if (Catalog.Part.StepSize !in parts) r = Steps(count = st.count)
        if (r != st) notes += Note(Note.Level.Auto, Note.Code.DroppedPart, Catalog.Part.StepSize.name)
        return r
    }

    /**
     * The day a command must not be run with, however it is asked for: beyond [DAY_LIMIT] at its first or last step.
     * Null = safe.
     */
    fun wildDay(s: CommandState): Double? {
        val start = when (val d = s.moment.date) {
            is Date.Raw -> if (d.text.trimStart().startsWith("j")) C.atof(d.text.trimStart().drop(1).replaceFirst(',', '.')) else 0.0
            else -> Julian.of(d) ?: 0.0
        } + hours(s.moment.clock) / 24
        return listOf(start, lastDay(s, start)).firstOrNull { it.isNaN() || kotlin.math.abs(it) > DAY_LIMIT }
    }

    /** `H:M:S` as `main()` adds it up: whole hours and minutes, the seconds with a fraction */
    private fun hours(clock: String?): Double {
        val parts = clock.orEmpty().split(':', limit = 3)
        return C.atoi(parts[0]) + C.atoi(parts.getOrElse(1) { "" }) / 60.0 + C.atof(parts.getOrElse(2) { "" }) / 3600
    }

    /** the day of the last step; an event has none */
    private fun lastDay(s: CommandState, start: Double): Double = if (Catalog.isEvent(s.task)) start else when (s.steps.unit) {
        StepUnit.Days -> start + s.steps.step * (s.steps.count - 1)
        StepUnit.Minutes -> start + s.steps.step * (s.steps.count - 1) / 1440
        StepUnit.Seconds -> start + s.steps.step * (s.steps.count - 1) / 86400
        StepUnit.Months -> start + 30.6 * s.steps.step * (s.steps.count - 1)
        StepUnit.Years -> start + 365.25 * s.steps.step * (s.steps.count - 1)
    }

    /** the letters of `-p` the command computes */
    fun letters(task: Task): String = when (task) {
        is Task.Positions -> Catalog.expand(task.bodies)
        is Task.OrbitalElements -> Catalog.expand(task.bodies)
        else -> Catalog.target(task)?.toString().orEmpty()
    }

    private fun judge(s: CommandState, env: Env, notes: MutableList<Note>) {
        fun warn(code: Note.Code, detail: String = "") { notes += Note(Note.Level.Warning, code, detail) }
        fun error(code: Note.Code, detail: String = "") { notes += Note(Note.Level.Error, code, detail) }
        val task = s.task
        when (task) {
            is Task.Raw -> return error(Note.Code.IllegalOption, s.extra.firstOrNull { Parser.parse(listOf(it)).state.task == Task.Raw }.orEmpty())
            is Task.Help -> return
            else -> Unit
        }
        val event = Catalog.isEvent(task)
        wildDay(s)?.let { error(Note.Code.BadDate, "JD $it") }

        // the moment
        val m = s.moment
        when (val d = m.date) {
            null -> if (task !is Task.AaTest) error(Note.Code.NoDate)
            is Date.Calendar -> if (d.month !in 1..12 || d.day !in 1..31) error(Note.Code.BadDate, "${d.day}.${d.month}.${d.year}")
            is Date.JulianDay -> if (m.clock != null) warn(Note.Code.JulianDayClock)
            is Date.Raw -> warn(Note.Code.RawDate, d.text)
        }
        m.clock?.let { c ->
            val h = C.atoi(c)
            if (!C.isClock(c) || h !in 0..24) warn(Note.Code.OddClock, c)
        }
        if (m.scale == TimeScale.LAT && !event) warn(Note.Code.LatNotConverted)
        if (m.scale.isLocal && event) warn(if (Catalog.printsLocalTime(task)) Note.Code.LocalTimeOfEvents else Note.Code.LmtReadAsUt)
        // swetest converts a contact it has not computed too, and stops: "file 'seplm48.se1' not found", with that file as well
        if (m.scale == TimeScale.LAT && task is Task.SolarEclipse && task.local && (s.ephemeris ?: env.engine) == Ephemeris.Swiss) {
            error(Note.Code.LatOfLocalEclipse)
        }
        if (m.scale == TimeScale.LMT && !event && s.output.header == Header.Never) warn(Note.Code.LmtWithoutHeader)

        // steps
        val st = s.steps
        if (st.count < 1) error(Note.Code.BadCount, st.count.toString())
        if (st.count > Catalog.LINE_LIMIT && !event) warn(Note.Code.LineLimit, Catalog.LINE_LIMIT.toString())
        Catalog.eventLimit(task)?.let { if (st.count > it) warn(Note.Code.ManyEvents, st.count.toString()) }
        if ((st.unit == StepUnit.Months || st.unit == StepUnit.Years) && (st.step != Math.rint(st.step) || st.step == 0.0)) {
            error(Note.Code.FractionalStep, Writer.num(st.step))
        }
        if (st.unit == StepUnit.Months && st.count > 1 && (m.date as? Date.Calendar)?.day?.let { it > 28 } == true) {
            warn(Note.Code.MonthOverflow)
        }

        // the place
        val needsPlace = task is Task.RiseSet || task is Task.MeridianTransit || task is Task.Heliacal ||
            task is Task.SolarEclipse && task.local || task is Task.Occultation && task.local ||
            task is Task.LunarEclipse && task.scope != LunarScope.Global ||
            m.scale.isLocal ||
            task is Task.Positions && task.houses != null ||
            (task is Task.Positions || task is Task.OrbitalElements) && s.output.columns.any { it in Catalog.COLUMNS_PLACE }
        if (needsPlace && s.place == null) error(Note.Code.NeedsPlace)

        // the task
        task.houses?.let {
            if (it.system !in Catalog.HOUSE_SYSTEMS) error(Note.Code.BadHouseSystem, it.system.toString())
            // "invalid method" of the library, which swetest does not print: sector 0 for every body
            if (it.system == 'G' && it.method > Catalog.houseMethods('G').last && s.output.columns.any { c -> c in Catalog.COLUMNS_HOUSES }) {
                error(Note.Code.BadHouseMethod, it.method.toString())
            }
        }
        when (task) {
            is Task.Positions -> {
                // the cusps need UT; without -ut the time is TT and swetest says nothing (with -head not even the header)
                if (task.houses?.cusps == true && m.scale == TimeScale.TT) warn(Note.Code.HousesInTT)
                bodies(task.bodies, s, notes)
                // "barycentric Moshier positions are not supported": zeros for every body
                if (s.observer is Observer.Planetocentric && (s.ephemeris ?: env.engine) == Ephemeris.Moshier) error(Note.Code.CenterWithoutMoshier)
            }
            is Task.OrbitalElements -> bodies(task.bodies, s, notes)
            is Task.Heliacal -> if (task.event !in Catalog.HELIACAL_EVENTS) error(Note.Code.BadHeliacalEvent, task.event.toString())
            else -> Unit
        }
        task.relation?.let {
            if (it.body !in Catalog.secondBodies(it.kind, s.observer)) warn(Note.Code.SecondBodyIsZero, it.body.toString())
            // `-p8 -dh8` is the example of swetest itself
            else if (it.kind != RelationKind.HelioDifference && it.body in letters(task)) warn(Note.Code.RelationInList, it.body.toString())
        }
        if (Catalog.centrality(task) == Catalog.CentralityEffect.FindsNothing) {
            val c = (task as? Task.SolarEclipse)?.centrality ?: (task as? Task.Occultation)?.centrality
            error(Note.Code.CentralityFindsNothing, c!!.option)
        } else kindsFindNothing(task)?.let { error(it) }
        // `-local` takes the annular kinds away, and no kind is every kind
        if (task is Task.Occultation && task.local && task.target != Catalog.SUN && onlyAnnular(task.types)) warn(Note.Code.AnnularOccultation)
        Catalog.target(task)?.let { t ->
            val ok = Catalog.hasNumber(t) || t == 'f' || t == 's'
            // the Earth rises and sets at the start of the search, and `-pc` is no target but a center
            val never = (task is Task.RiseSet || task is Task.MeridianTransit) && (t == Catalog.EARTH || t == 'c')
            if (!ok || never || task is Task.Occultation && t == Catalog.MOON) error(Note.Code.BadTarget, t.toString())
            if (t == 's' && s.objects.asteroid.isNullOrEmpty()) error(Note.Code.NeedsNumber, "s")
            if (t == 'f' && s.objects.star.isNullOrEmpty()) error(Note.Code.NeedsNumber, "f")
        }

        // the zodiac
        if (task is Task.OrbitalElements && s.zodiac != Zodiac.Tropical) warn(Note.Code.SiderealElements)
        // swetest takes the gate from the longitude it prints; the wheel of Human Design is tropical
        if ((task is Task.Positions || task is Task.OrbitalElements) && s.zodiac != Zodiac.Tropical && s.output.columns.any { it in Catalog.COLUMNS_GATES }) warn(Note.Code.SiderealGates)
        if (task !is Task.Ayanamsa) when (val z = s.zodiac) {
            is Zodiac.Sidereal -> {
                if (z.mode !in 0 until Catalog.AYANAMSAS) error(Note.Code.BadAyanamsa, z.mode.toString())
                if (Correction.J2000 in s.corrections || Correction.Icrs in s.corrections) warn(Note.Code.FrameWithSidereal)
            }
            is Zodiac.User -> if (Correction.J2000 in s.corrections || Correction.Icrs in s.corrections) warn(Note.Code.FrameWithSidereal)
            Zodiac.Tropical -> Unit
        }
        if (task is Task.Ayanamsa && (task.mode and 0xFF).let { it >= Catalog.AYANAMSAS && it != Catalog.SIDM_USER }) {
            error(Note.Code.BadAyanamsa, (task.mode and 0xFF).toString())
        }

        // what the reading kept although a later option won
        s.extra.filter { a -> TIME_ONLY.any { a == it } || a in setOf("-hel", "-bary", "-topo", "-speed", "-speed3", "-nospeed", "-roundsec", "-roundmin", "-local") || a.startsWith("-pc") }
            .forEach { warn(Note.Code.ConflictKept, it) }

        files(s, env, notes)
    }

    /** the kinds of [task] with which `swetest` finds no event, whatever the date; null = it can find one */
    private fun kindsFindNothing(task: Task): Note.Code? = when (task) {
        is Task.SolarEclipse -> when {
            // the search of a place names total, annular and partial eclipses only
            task.local -> Note.Code.HybridOfPlace.takeIf { task.types - EclipseType.Penumbral == setOf(EclipseType.AnnularTotal) }
            // the library adds both centralities to one kind, not to several
            else -> Note.Code.SeveralKinds.takeIf { task.types.size > 1 && task.centrality == null }
        }
        // "annular occulation do not exist"; for a planet both annular kinds together count as none, that is any
        is Task.Occultation -> when {
            onlyAnnular(task.types) -> Note.Code.AnnularOccultation.takeIf {
                !task.local && task.target != Catalog.SUN && (task.types != Catalog.ANNULAR_KINDS || task.target == 'f')
            }
            // a point is hidden or not, for a place too
            else -> Note.Code.PartialOfStar.takeIf { task.target == 'f' && EclipseType.Partial in task.types && EclipseType.Total !in task.types }
        }
        else -> null
    }

    private fun onlyAnnular(types: Set<EclipseType>) =
        (types - EclipseType.Penumbral).let { it.isNotEmpty() && Catalog.ANNULAR_KINDS.containsAll(it) }

    private fun bodies(bodies: String, s: CommandState, notes: MutableList<Note>) {
        val bad = bodies.filter { !Catalog.isLetter(it) }
        if (bad.isNotEmpty()) notes += Note(Note.Level.Error, Note.Code.BadBody, bad)
        val all = Catalog.expand(bodies)
        val o = s.objects
        for ((c, v) in listOf('s' to o.asteroid, 'v' to o.moon, 'f' to o.star, 'z' to o.fictitious)) {
            if (c in all && v.isNullOrEmpty()) notes += Note(Note.Level.Error, Note.Code.NeedsNumber, c.toString())
        }
        val from = s.observer
        val skipped = when {
            from == Observer.Heliocentric -> Catalog.NOT_HELIOCENTRIC
            from == Observer.Barycentric -> Catalog.NOT_BARYCENTRIC
            s.task is Task.OrbitalElements -> ""
            // the center itself is an error line, and every node and apogee gets one and the same wrong place
            from is Observer.Planetocentric -> Catalog.ONLY_GEOCENTRIC + Catalog.EARTH + Catalog.CENTERS.filterValues { it == from.center }.keys.joinToString("")
            else -> Catalog.EARTH.toString()
        }.filter { it in all }
        if (skipped.isNotEmpty()) notes += Note(Note.Level.Warning, Note.Code.SkippedBody, skipped)
        val computed = all.filter { it != Catalog.LABELS && it !in skipped }
        // `-p -house…` is a command of its own: the cusps alone
        val cusps = (s.task as? Task.Positions)?.houses?.cusps == true
        if (computed.isEmpty() && !cusps) notes += Note(Note.Level.Error, Note.Code.NoBodies)
    }

    /** the files of Swiss Ephemeris (or JPL) the command reads; checked only when the app told which it has */
    private fun files(s: CommandState, env: Env, notes: MutableList<Note>) {
        val engine = s.ephemeris ?: env.engine
        val start = Julian.of(s.moment.date) ?: return
        val end = lastDay(s, start)
        val range = minOf(start, end)..maxOf(start, end)
        // the bodies of the list or the target; an asteroid of the main files is one of them
        val number = s.objects.asteroid?.let(C::atoi)
        val main = number?.let(Catalog::mainBody)
        val bodies = letters(s.task).map { if (it == 's' && main != null) main else it }
        val second = s.task.relation?.body?.toString().orEmpty()
        val center = (s.observer as? Observer.Planetocentric)?.takeIf { s.task is Task.Positions }
            ?.let { o -> Catalog.CENTERS.filterValues { it == o.center }.keys.joinToString("") }.orEmpty()
        if (engine == Ephemeris.Moshier) {
            if (range.start < MOSHIER_START || range.endInclusive > MOSHIER_END) {
                notes += Note(Note.Level.Warning, Note.Code.OutsideMoshier)
            }
        }
        if (env.files.isEmpty()) return
        if (engine is Ephemeris.Jpl) {
            val f = engine.file ?: Catalog.DEFAULT_JPL
            if (f !in env.files) notes += Note(Note.Level.Error, Note.Code.NeedsFile, f)
        }
        val letters = bodies.ifEmpty { listOf(Catalog.SUN) } + (second + center).toList()
        val needed = linkedSetOf<String>()
        val asteroids = linkedSetOf<String>()
        // every file holds six centuries: half of it as the step misses none; the list ends where the files do
        val first = range.start.coerceIn(FILES_START, FILES_END)
        val last = range.endInclusive.coerceIn(FILES_START, FILES_END)
        val days = generateSequence(first) { (it + FILE_STEP).takeIf { d -> d < last } } + last +
            listOf(range.start, range.endInclusive)
        for (jd in days) {
            needed += Julian.fileName("sepl", jd)
            if (letters.any { it in Catalog.MOON_FILE }) needed += Julian.fileName("semo", jd)
            if (letters.any { it in Catalog.ASTEROID_FILE }) asteroids += Julian.fileName("seas", jd)
        }
        if (engine == Ephemeris.Swiss) needed.filter { it !in env.files }.forEach { notes += Note(Note.Level.Warning, Note.Code.MissingFile, it) }
        // no engine computes Chiron to Vesta without their file: an error line and zeros
        val missing = asteroids.filter { it !in env.files }
        // nothing useful is left: no other body, or the numbers of the others need this one
        val useless = missing.size == asteroids.size &&
            (bodies.isNotEmpty() && bodies.all { it in Catalog.ASTEROID_FILE } || (second + center).any { it in Catalog.ASTEROID_FILE })
        missing.forEach { notes += Note(if (useless) Note.Level.Error else Note.Level.Warning, Note.Code.AsteroidFile, it) }
        // the same for the other asteroids and the planetary moons
        if ('s' in letters) number?.let { n ->
            // the short file ends in 2100
            val short = range.start >= SHORT_START && range.endInclusive <= SHORT_END
            if (asteroidFile(n) !in env.files && !(short && asteroidFile(n, true) in env.files)) {
                notes += Note(Note.Level.Error, Note.Code.NeedsFile, asteroidFile(n, short))
            }
        }
        if ('v' in letters) s.objects.moon?.let { n -> "sepm${C.atoi(n)}.se1".let { if (it !in env.files) notes += Note(Note.Level.Error, Note.Code.NeedsFile, it) } }
    }

    /** -13200..17200, and the span of `se00433s.se1` */
    private const val FILES_START = -3099982.5
    private const val FILES_END = 8003275.5
    private const val FILE_STEP = 300 * 365.25
    private const val SHORT_START = 2268922.5
    private const val SHORT_END = 2488122.5

    /** `se00433.se1` (the long file); the app keeps imported files without their folder */
    fun asteroidFile(number: Int, short: Boolean = false): String =
        (if (number > 99999) "s" else "se") + number.toString().padStart(5, '0') + (if (short) "s" else "") + ".se1"
}
