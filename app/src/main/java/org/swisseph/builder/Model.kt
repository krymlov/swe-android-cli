package org.swisseph.builder

/**
 * What the user chose, as types: a command of `swetest` without its text. Alternatives that exclude each other
 * are one field, so an impossible combination cannot even be written down. What is not modelled stays in [extra].
 *
 * Letters, numbers and texts keep the spelling of `swetest` (`-p` letters, `-f` columns, the house system letter):
 * the catalog explains them, the rules check them.
 */
data class CommandState(
    val task: Task = Task.Positions(),
    val moment: Moment = Moment(),
    val steps: Steps = Steps(),
    /** one per command: `-geopos`, `-topo` or the coordinates of `-house`; null = not given (Greenwich) */
    val place: Place? = null,
    val observer: Observer = Observer.Geocentric,
    val zodiac: Zodiac = Zodiac.Tropical,
    /** null = the engine chosen in the settings of the app */
    val ephemeris: Ephemeris? = null,
    val corrections: Set<Correction> = emptySet(),
    val speed: Speed = Speed.Auto,
    val objects: Objects = Objects(),
    val output: Output = Output(),
    /** `-at`: also used for refraction in risings and in the columns of altitude */
    val atmosphere: Atmosphere? = null,
    /** `-obs` / `-opt`, for heliacal events */
    val eye: Eye? = null,
    /** arguments this model does not keep; written first, so that the modelled options still win */
    val extra: List<String> = emptyList(),
)

sealed interface Task {
    /** `-p…`: positions; a table when [Steps.count] > 1 */
    data class Positions(
        val bodies: String = Catalog.MAIN_SET,
        val relation: Relation? = null,
        val houses: Houses? = null,
    ) : Task

    /** `-orbel`; [houses] (without cusps) is the system of the house position in the line above the elements */
    data class OrbitalElements(
        val bodies: String = Catalog.MAIN_SET,
        val relation: Relation? = null,
        val houses: Houses? = null,
    ) : Task

    /** `-ayN`: the value of the ayanamsa; [mode] may carry `SE_SIDBIT_*` bits */
    data class Ayanamsa(val mode: Int = 0) : Task

    /** `-solecl` */
    data class SolarEclipse(
        val types: Set<EclipseType> = emptySet(),
        val centrality: Centrality? = null,
        val local: Boolean = false,
        val backward: Boolean = false,
    ) : Task

    /** `-lunecl` */
    data class LunarEclipse(
        val types: Set<EclipseType> = emptySet(),
        val scope: LunarScope = LunarScope.Global,
        val backward: Boolean = false,
    ) : Task

    /** `-occult`: [target] is a letter of `-p` */
    data class Occultation(
        val target: Char = '2',
        val types: Set<EclipseType> = emptySet(),
        /** only from a line: it never helps ([Catalog.centrality]), so the card has no element for it */
        val centrality: Centrality? = null,
        val local: Boolean = false,
        val backward: Boolean = false,
    ) : Task

    /** `-rise`: [Steps.count] is the number of days. `-hindu` sets [center] and clears [refraction] by itself */
    data class RiseSet(
        val target: Char = '0',
        val center: Boolean = false,
        val bottom: Boolean = false,
        val refraction: Boolean = true,
        val hindu: Boolean = false,
    ) : Task

    /** `-metr` */
    data class MeridianTransit(val target: Char = '0') : Task

    /** `-hevN`: [event] 0 = the first of each kind, 1 rising, 2 setting, 3 evening first, 4 morning last */
    data class Heliacal(val target: Char = '0', val event: Int = 0, val arcusVisionis: Boolean = false) : Task

    /** `-astposD[,orb]`: named asteroids near a longitude */
    data class AsteroidsNear(val longitude: Double, val orb: Double = 0.5) : Task

    /** `-testaa95/96/97`: date, bodies, columns and DE200 are built in */
    data class AaTest(val year: Int) : Task

    /** `-h…`: the other options are not read */
    data class Help(val topic: HelpTopic = HelpTopic.All) : Task

    /** a line with an option `swetest` does not know: it stops there, so the line is kept whole in [CommandState.extra] */
    data object Raw : Task
}

enum class EclipseType(val option: String) {
    Total("-total"), Annular("-annular"), AnnularTotal("-anntot"), Partial("-partial"), Penumbral("-penumbral")
}

enum class Centrality(val option: String) { Central("-central"), NonCentral("-noncentral") }

enum class LunarScope { Global, Local, How }

enum class HelpTopic(val option: String) {
    All("-h"), Commands("-hcmd"), Planets("-hplan"), Format("-hform"), Date("-hdate"), Examples("-hexamp")
}

/** the second body of the two tasks that have one */
val Task.relation: Relation? get() = when (this) {
    is Task.Positions -> relation
    is Task.OrbitalElements -> relation
    else -> null
}

fun Task.withRelation(r: Relation?): Task = when (this) {
    is Task.Positions -> copy(relation = r)
    is Task.OrbitalElements -> copy(relation = r)
    else -> this
}

val Task.houses: Houses? get() = when (this) {
    is Task.Positions -> houses
    is Task.OrbitalElements -> houses
    else -> null
}

fun Task.withHouses(h: Houses?): Task = when (this) {
    is Task.Positions -> copy(houses = h)
    is Task.OrbitalElements -> copy(houses = h?.copy(cusps = false))
    else -> this
}

/** `-ay` and `-sid…` share one ayanamsa in `swetest`, the later option names it: both change together */
fun CommandState.withZodiac(z: Zodiac): CommandState {
    val t = task as? Task.Ayanamsa ?: return copy(zodiac = z)
    // the user-defined one is nothing without its numbers
    val alone = (t.mode and 0xFF).takeIf { it != Catalog.SIDM_USER } ?: 1
    return copy(zodiac = z, task = t.copy(mode = z.sidMode ?: alone))
}

/** `-d`, `-dh`, `-D` + the letter of the other body */
data class Relation(val kind: RelationKind, val body: Char)

enum class RelationKind(val option: String) {
    Difference("-d"), HelioDifference("-dh"), Midpoint("-D")
}

/** `-house` (with [cusps]) and/or `-hsy`; [method] is the digit after the letter of `-hsy` */
data class Houses(val system: Char = 'P', val cusps: Boolean = true, val method: Int = 0)

/**
 * The date and the time. [clock] is kept as `swetest` collects it (`-t` appends to it!): `H[:M[:S]]`; null = 0:00.
 */
data class Moment(val date: Date? = null, val clock: String? = null, val scale: TimeScale = TimeScale.TT)

sealed interface Date {
    data class Calendar(val day: Int, val month: Int, val year: Int, val calendar: CalendarChoice = CalendarChoice.Auto) : Date

    data class JulianDay(val value: Double, val calendar: CalendarChoice = CalendarChoice.Auto) : Date

    /** what `swetest` reads in its own way (`+20`, a half date): passed on as it is */
    data class Raw(val text: String) : Date
}

enum class CalendarChoice(val suffix: String) { Auto(""), Julian("jul"), Gregorian("greg") }

enum class TimeScale {
    TT, UT, UTC, LMT, LAT;

    /** the time of a place */
    val isLocal get() = this == LMT || this == LAT
}

/** `-nN -sS[unit]` */
data class Steps(val count: Int = 1, val step: Double = 1.0, val unit: StepUnit = StepUnit.Days)

enum class StepUnit(val suffix: String) { Days(""), Minutes("m"), Seconds("s"), Months("mo"), Years("y") }

/** degrees east and north, metres */
data class Place(val longitude: Double = 0.0, val latitude: Double = 51.5, val altitude: Double = 0.0)

sealed interface Observer {
    data object Geocentric : Observer
    data object Topocentric : Observer
    data object Heliocentric : Observer
    data object Barycentric : Observer
    /** `-pcN`: N is the number of the body in Swiss Ephemeris */
    data class Planetocentric(val center: Int) : Observer
}

/** `SE_SIDBIT_*` that choose the plane */
enum class Plane(val bit: Int) { OfDate(0), EclipticT0(256), SolarSystem(512) }

sealed interface Zodiac {
    /** the number `swetest` makes of it, with the bits; null = tropical */
    val sidMode: Int? get() = when (this) {
        Tropical -> null
        is Sidereal -> mode or plane.bit or bits
        is User -> Catalog.SIDM_USER or (if (t0IsUt) Catalog.SIDBIT_USER_UT else 0) or plane.bit or bits
    }

    data object Tropical : Zodiac

    /** `-sidN`, `-sidt0N`, `-sidspN`; [bits] = other `-sidbit` */
    data class Sidereal(val mode: Int, val plane: Plane = Plane.OfDate, val bits: Int = 0) : Zodiac

    /** `-sidudefT0,VALUE[,jdisut]`; the plane goes with `-sidbit` (swetest does not read `eclt0` there) */
    data class User(
        val t0: Double,
        val value: Double,
        val t0IsUt: Boolean = false,
        val plane: Plane = Plane.OfDate,
        val bits: Int = 0,
    ) : Zodiac
}

sealed interface Ephemeris {
    data object Swiss : Ephemeris
    data object Moshier : Ephemeris
    /** null = the default file of the library */
    data class Jpl(val file: String? = null) : Ephemeris
}

enum class Correction(val option: String) {
    TruePositions("-true"), NoAberration("-noaberr"), NoDeflection("-nodefl"), NoNutation("-nonut"),
    J2000("-j2000"), Icrs("-icrs"), CenterOfBody("-cob"),
}

enum class Speed(val option: String?) { Auto(null), Precise("-speed"), ThreePoints("-speed3"), None("-nospeed") }

/** the numbers and the name behind the letters `s v f z`, as text: `swetest` reads them with `atoi` */
data class Objects(
    val asteroid: String? = null,
    val moon: String? = null,
    val star: String? = null,
    val fictitious: String? = null,
)

data class Output(
    val columns: String = Catalog.DEFAULT_COLUMNS,
    /** null = a blank; "\t" = `-g` alone */
    val separator: String? = null,
    val header: Header = Header.First,
    val horizontal: Boolean = false,
    val rounding: Rounding = Rounding.None,
    val extraPrecision: Boolean = false,
    val dms: Boolean = false,
    val fileLimits: Boolean = false,
    val short: Boolean = false,
)

enum class Header { First, Never, Always }

enum class Rounding(val option: String?) { None(null), Seconds("-roundsec"), Minutes("-roundmin") }

/** `-at`: hPa, °C, %, visual range (> 1 km; 0..1 the total coefficient; 0 computed) */
data class Atmosphere(
    val pressure: Double = 1013.25,
    val temperature: Double = 15.0,
    val humidity: Double = 40.0,
    val visibility: Double = 0.0,
)

/** `-obs` (the first two) or `-opt` (all six); 0 = the default of the library */
data class Eye(
    val age: Double = 0.0,
    val snellen: Double = 0.0,
    val binocular: Double = 0.0,
    val magnification: Double = 0.0,
    val aperture: Double = 0.0,
    val transmission: Double = 0.0,
) {
    val optics: Boolean get() = binocular != 0.0 || magnification != 0.0 || aperture != 0.0 || transmission != 0.0
}
