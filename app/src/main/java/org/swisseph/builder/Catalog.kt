package org.swisseph.builder

/** The vocabulary of `swetest` 2.10.04 (`-hplan`, `-hform`, `-house`), as `letter_to_ipl()` and `main()` read it. */
object Catalog {
    const val MAIN_SET = "d"
    const val DEFAULT_COLUMNS = "PLBRS"

    /** `-p` sets: allowed only as the first letter, after them only `e` counts */
    val SETS = mapOf(
        'd' to "0123456789mtA",
        'p' to "0123456789mtABCcgDEFGHI",
        'h' to "JKLMNOPQRSTUVWXYZw",
        'a' to "0123456789mtABCcgDEFGHIJKLMNOPQRSTUVWXYZw",
    )

    /** bodies with a number of their own in Swiss Ephemeris */
    val BODIES: Set<Char> = (('0'..'9') + ('A'..'Z') + listOf('m', 't', 'c', 'g', 'w')).toSet()

    /** lines of `swetest` itself: nutation, obliquity, delta t, equation of time, sidereal time, ayanamsa */
    val SERVICE: Set<Char> = setOf('n', 'o', 'q', 'y', 'x', 'b')

    /** need a number or a name: `-xs`, `-xv`, `-xf`, `-xz` */
    val NUMBERED: Set<Char> = setOf('s', 'v', 'f', 'z')

    /** `e`: a line of labels */
    const val LABELS = 'e'

    /** the letters `letter_to_ipl()` knows; any other is "illegal parameter" when the command runs */
    fun isLetter(c: Char) = c in BODIES || c in SERVICE || c in NUMBERED || c == LABELS || c in SETS

    /** `letter_to_ipl()` >= 0: a body with its own number (`-dX`, events) */
    fun hasNumber(c: Char) = c in BODIES

    /** the letters that are computed: a set in front is expanded, `e` dropped */
    fun expand(bodies: String): String {
        val set = bodies.firstOrNull()?.let(SETS::get)
        return (set ?: bodies).filter { it != LABELS }
    }

    /** the letters that read the Moon file */
    const val MOON_FILE = "1tBcg"
    /** the letters of the main asteroid file */
    const val ASTEROID_FILE = "DEFGHI"
    /** `-xsN` that are bodies of the main files: Ceres to Vesta, Pluto; any other has a file of its own */
    fun mainBody(asteroid: Int): Char? = when (asteroid) {
        in 1..4 -> 'F' + (asteroid - 1)
        134340 -> '9'
        else -> null
    }

    /** skipped by `swetest` for each observer */
    const val NOT_HELIOCENTRIC = "0mtAB"
    const val NOT_BARYCENTRIC = "mtAB"
    /** the nodes and the apsides of the Moon: only geocentric */
    const val ONLY_GEOCENTRIC = "mtABcg"
    /** those of them that rise and pass the meridian: `-pc` is the center of `-pcN` to `swetest`, and the target is the Sun */
    const val RISING_POINTS = "mtABg"
    const val EARTH = 'C'
    const val SUN = '0'
    const val MOON = '1'

    /** `-pcN`: the bodies a chart can be seen from with the files of the app, and their numbers in Swiss Ephemeris */
    val CENTERS: Map<Char, Int> = ('1'..'9').associateWith { it - '0' } + ('D'..'I').associateWith { it - 'D' + 15 }

    /**
     * The second bodies of `-d`, `-dh` and `-D`. `swetest` takes zeros for any other and prints the first body alone.
     * With `-topo` and `-bary` its `-dh` is not heliocentric.
     */
    fun secondBodies(kind: RelationKind, observer: Observer): Set<Char> = BODIES - when {
        observer == Observer.Barycentric -> ONLY_GEOCENTRIC
        observer == Observer.Heliocentric || kind == RelationKind.HelioDifference && observer != Observer.Topocentric -> ONLY_GEOCENTRIC + SUN
        else -> EARTH.toString()
    }.toSet()

    /** a second body that [secondBodies] has: [wanted] if it can be, for `-dh` else a body of the list, as in `-p8 -dh8` */
    fun secondBody(kind: RelationKind, observer: Observer, wanted: Char?, bodies: String): Char {
        val known = secondBodies(kind, observer)
        val list = if (kind == RelationKind.HelioDifference) expand(bodies).filter { it != MOON } else ""
        return (listOfNotNull(wanted, SUN) + list.toList()).firstOrNull { it in known } ?: EARTH
    }

    /** `-f` letters; `SS` and `ss` are doubled letters */
    const val COLUMNS = "yYpPJTtLlZSsBbRrWwqAamzDdIiHhKkGgjXxUuQnNfF+-*/=vV"
    /** gate and line of Human Design, `V` with the percent of the line; the help of `swetest` calls them "reserved" */
    const val COLUMNS_GATES = "vV"
    /** columns that need a place */
    const val COLUMNS_PLACE = "IiHhKkmzGgj"
    /** columns that need a house system */
    const val COLUMNS_HOUSES = "Ggj"
    /** columns that use the atmosphere */
    const val COLUMNS_REFRACTION = "IiHhKk"

    /** `-house…,X`; lower case is deprecated, `i` is Sunshine alternative */
    const val HOUSE_SYSTEMS = "ABCDEFGHIiKLMNOPQRSTUVWXY"

    /** systems where the latitude of a body moves it to another place in the house */
    private const val HOUSES_WITH_LATITUDE = "BCFGHIiKPRTUXY"

    /**
     * The digits after `-hsyX` that change the house position (the columns [COLUMNS_HOUSES]), 0 is none: 1 leaves the latitude out;
     * 2 to 5, Gauquelin only, count from the rise and the set: of the center, 3 with refraction, 4 and 5 the same of the edge of the disc.
     * `swetest` does not tell of them in its help.
     */
    fun houseMethods(system: Char): IntRange = when (system) {
        'G' -> 0..5
        in HOUSES_WITH_LATITUDE -> 0..1
        else -> 0..0
    }

    /** `-sidN`: 0 Fagan/Bradley … 46 Lahiri ICRC; 255 is the user-defined one */
    const val AYANAMSAS = 47
    const val SIDM_USER = 255
    /** those a star or the galaxy defines: `-hel` and `-bary` change them (measured with all of them on swetest 2.10.04) */
    val AYANAMSAS_OF_STARS = setOf(17, 27, 28, 29, 30, 35, 36, 39, 40)
    const val SIDBIT_USER_UT = 1024

    /** `-hevN` */
    val HELIACAL_EVENTS = 0..4

    /** `-astposD,orb`: `swetest` ignores a wider orb and takes 0.5 */
    const val MAX_ORB = 1.0

    /** `-testaaNN` */
    val AA_TESTS = mapOf(95 to 2449975.5, 96 to 2450442.5, 97 to 2450482.5)
    const val AA_COLUMNS = "PADRu"
    const val AA_BODIES = "3"
    const val DE200 = "de200.eph"
    const val DEFAULT_JPL = "de441.eph"

    /** `swetest` stops after this many lines of positions */
    const val LINE_LIMIT = 36525

    /** shown in the builder only as text (ANALYSIS.md, 6.1) */
    val HIDDEN = listOf(
        "-amod", "-tidacc", "-nut", "-swefixstar2", "-clink", "-hocal", "-i", "-sidbit", "-helflag",
        "-jplhor", "-jplhora", "-tpm", "-glp", "-edir",
    )

    /** what has a meaning for a task: the rest is neither shown nor written */
    enum class Part { Bodies, Moment, Steps, StepSize, Houses, Place, Observer, Zodiac, Ephemeris, Corrections, Speed, Columns, Layout, Atmosphere, Eye }

    /** the parts of the task, the place its local time is of, and what acts only beside another option */
    fun parts(s: CommandState): Set<Part> = buildSet {
        val always = parts(s.task)
        addAll(always)
        if (Part.Moment in always && s.moment.scale.isLocal) add(Part.Place)
        when (val t = s.task) {
            is Task.OrbitalElements -> {
                if (s.observer == Observer.Topocentric || s.output.columns.any { it in COLUMNS_PLACE }) add(Part.Place)
                if (s.output.columns.any { it in COLUMNS_HOUSES }) add(Part.Houses)
                if (s.output.columns.any { it in COLUMNS_REFRACTION }) add(Part.Atmosphere)
            }
            is Task.Ayanamsa -> {
                if (t.mode and 0xFF in AYANAMSAS_OF_STARS) add(Part.Observer)
                // it changes the header, and names the user-defined ayanamsa
                if (s.zodiac != Zodiac.Tropical) add(Part.Zodiac)
            }
            else -> Unit
        }
    }

    /** `-ay` takes the place of a star as `-hel` and `-bary` see it; `-topo` and `-pc` change nothing there */
    fun observes(task: Task, o: Observer) = task !is Task.Ayanamsa || o !is Observer.Planetocentric && o != Observer.Topocentric

    private fun parts(task: Task): Set<Part> = when (task) {
        is Task.Positions -> setOf(
            Part.Bodies, Part.Moment, Part.Steps, Part.StepSize, Part.Houses, Part.Place, Part.Observer, Part.Zodiac,
            Part.Ephemeris, Part.Corrections, Part.Speed, Part.Columns, Part.Layout, Part.Atmosphere,
        )
        is Task.OrbitalElements -> setOf(
            Part.Bodies, Part.Moment, Part.Steps, Part.StepSize, Part.Observer, Part.Zodiac, Part.Ephemeris, Part.Corrections,
            Part.Speed, Part.Columns, Part.Layout,
        )
        is Task.Ayanamsa -> setOf(Part.Moment, Part.Steps, Part.StepSize, Part.Ephemeris, Part.Corrections, Part.Columns, Part.Layout)
        is Task.SolarEclipse -> setOf(Part.Moment, Part.Steps, Part.Ephemeris, Part.Layout) + placeIf(task.local)
        is Task.LunarEclipse -> setOf(Part.Moment, Part.Steps, Part.Ephemeris, Part.Layout) +
            placeIf(task.scope != LunarScope.Global)
        is Task.Occultation -> setOf(Part.Moment, Part.Steps, Part.Ephemeris, Part.Layout) + placeIf(task.local)
        is Task.RiseSet -> setOf(Part.Moment, Part.Steps, Part.Place, Part.Ephemeris, Part.Layout, Part.Atmosphere)
        // the refraction does not move a transit of the meridian
        is Task.MeridianTransit -> setOf(Part.Moment, Part.Steps, Part.Place, Part.Ephemeris, Part.Layout)
        is Task.Heliacal -> setOf(Part.Moment, Part.Steps, Part.Place, Part.Ephemeris, Part.Layout, Part.Atmosphere, Part.Eye)
        is Task.AsteroidsNear -> setOf(Part.Moment, Part.Ephemeris, Part.Layout)
        is Task.AaTest -> setOf(Part.Observer, Part.Corrections, Part.Layout)
        is Task.Help, Task.Raw -> emptySet()
    }

    private fun placeIf(b: Boolean) = if (b) setOf(Part.Place) else emptySet()

    /** the events: one target, `-n` counts events (days for `-rise`), `-s` means nothing */
    val ANNULAR_KINDS = setOf(EclipseType.Annular, EclipseType.AnnularTotal)

    enum class CentralityEffect {
        /** it selects */
        Acts,
        /** the same events as without it */
        Idle,
        /** no event is ever found: swetest stops with an error, or searches up to the end of the files */
        FindsNothing,
    }

    /**
     * What `-central` / `-noncentral` do to [task]; null = the key is not there. The library asks for a kind and
     * for the centrality at once, and `swetest` fills in the kinds only when neither is named: alone the key finds
     * nothing. An occultation of any kind gets both centralities by itself.
     */
    fun centrality(task: Task): CentralityEffect? = when (task) {
        is Task.SolarEclipse -> task.centrality?.let { c ->
            val kinds = task.types - EclipseType.Penumbral
            when {
                kinds.isEmpty() -> CentralityEffect.FindsNothing
                task.local -> CentralityEffect.Idle
                kinds.any { it != (if (c == Centrality.Central) EclipseType.Partial else EclipseType.AnnularTotal) } -> CentralityEffect.Acts
                else -> CentralityEffect.FindsNothing
            }
        }
        is Task.Occultation -> task.centrality?.let { c ->
            val kinds = task.types - EclipseType.Penumbral
            val centralPartial = c == Centrality.Central && kinds == setOf(EclipseType.Partial) && !task.local
            if (kinds.isEmpty() || centralPartial) CentralityEffect.FindsNothing else CentralityEffect.Idle
        }
        else -> null
    }

    fun isEvent(task: Task) = task is Task.SolarEclipse || task is Task.LunarEclipse || task is Task.Occultation ||
        task is Task.RiseSet || task is Task.MeridianTransit || task is Task.Heliacal

    /**
     * How many events (days for a rise or a transit) take about ten seconds: measured on 23.12.2026, one of them takes from
     * 0.4 ms (a sunrise) to 0.5 s (a heliacal rising). [LINE_LIMIT] does not stop events, and a run cannot be stopped. Null = not an event.
     */
    fun eventLimit(task: Task): Int? = when (task) {
        is Task.SolarEclipse -> if (task.local) 400 else 1000
        is Task.LunarEclipse -> if (task.scope != LunarScope.Global) 1000 else 3000
        is Task.Occultation -> if (task.local) 100 else 600
        is Task.RiseSet -> when (task.target) {
            'g' -> 500
            'A', 'B', 'f' -> 1000
            else -> 20_000
        }
        is Task.MeridianTransit -> if (task.target == 'f') 1000 else 20_000
        is Task.Heliacal -> 20
        else -> null
    }

    /** `-lmt` and `-lat` give the times of the events in local time; `-lunecl -how` prints no time */
    fun printsLocalTime(task: Task) = isEvent(task) && !(task is Task.LunarEclipse && task.scope == LunarScope.How)

    /** `-g` acts: the columns of the positions, and the events but for `-hev` and `-lunecl -how` */
    fun hasSeparator(task: Task) = hasNumbers(task) || printsLocalTime(task) && task !is Task.Heliacal

    /** `-hor`, `-round…` and `-ep` act */
    fun hasNumbers(task: Task) = task is Task.OrbitalElements || Part.Columns in parts(task)

    /** `+head` acts: the header is printed again only where the positions are; an event has one at most */
    fun repeatsHeader(task: Task) = hasNumbers(task) || task is Task.AaTest

    /** `-dms` acts: `-ay` prints its degrees one way */
    fun hasDms(task: Task) = repeatsHeader(task) && task !is Task.Ayanamsa

    /** `-lim` acts: the file of a body that is computed */
    fun hasFileLimits(task: Task) = task is Task.Positions || task is Task.OrbitalElements || task is Task.AaTest

    /** `-short` acts: the eclipses of the whole earth, and those of the Moon as a place sees them */
    fun hasShort(task: Task) = task is Task.SolarEclipse && !task.local || task is Task.LunarEclipse && task.scope != LunarScope.How

    /** the corrections that act; the frame and the center of a body mean nothing to `-ay`: it takes only the place of a star */
    fun corrections(task: Task): List<Correction> =
        if (task is Task.Ayanamsa) Correction.entries - setOf(Correction.J2000, Correction.Icrs, Correction.CenterOfBody) else Correction.entries

    /** the bodies an event can be about, as the card offers them; `s` and `f` ask for a number or a name */
    fun targets(task: Task): String = when (task) {
        is Task.RiseSet, is Task.MeridianTransit -> "0123456789${RISING_POINTS}DEFGHIsf"
        is Task.Occultation -> "023456789DEFGHIsf"
        // `swetest` hands the name over, and the library does not know Pluto and the asteroids by it: "star pluto not found"
        is Task.Heliacal -> "12345678f"
        else -> ""
    }

    fun target(task: Task): Char? = when (task) {
        is Task.Occultation -> task.target
        is Task.RiseSet -> task.target
        is Task.MeridianTransit -> task.target
        is Task.Heliacal -> task.target
        else -> null
    }
}
