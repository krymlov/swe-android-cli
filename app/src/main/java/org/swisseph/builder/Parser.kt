package org.swisseph.builder

/** Something in the text that `swetest` reads differently from what it seems to say. */
data class Issue(val arg: String, val kind: Kind, val note: String? = null) {
    enum class Kind {
        /** `swetest` stops with "illegal option" */
        Illegal,
        /** read as another option or as another value (`-noabber` = `-n`, 20 steps) */
        Misread,
        /** `-t` after another time: the digits are glued (`-ut12 -t6` = 126 h) */
        Glued,
        /** a later option replaced it */
        Overridden,
        /** both act; kept in [CommandState.extra] */
        Conflict,
        /** has no effect in this command; dropped */
        NoEffect,
    }
}

data class Parsed(val state: CommandState, val issues: List<Issue>)

/**
 * The arguments of `swetest` -> [CommandState]. Follows `main()` of `jni/swetest.c`: the same order of tests, the
 * same prefixes, the same "the later one wins", then builds the state from what `main()` would hold at the end.
 * What the model has no place for goes to [CommandState.extra]; the arguments `Writer` makes of the result do
 * what the original ones did.
 */
object Parser {
    fun parse(line: String): Parsed = parse(org.swisseph.runner.CommandLine.parse(line))

    fun parse(args: List<String>): Parsed = Run().apply { args.forEachIndexed { i, a -> if (!stopped) read(a, args, i) } }.build()

    private const val ECL_CENTRAL = 1
    private const val ECL_NONCENTRAL = 2
    private const val ECL_TOTAL = 4
    private const val ECL_ANNULAR = 8
    private const val ECL_PARTIAL = 16
    private const val ECL_ANNULAR_TOTAL = 32
    private const val ECL_PENUMBRAL = 64
    private const val SEFLG_XYZ = 4096
    private const val MAXCH = 30

    private enum class Event(val option: String) {
        Lunar("-lunecl"), Solar("-solecl"), Occultation("-occult"), Rise("-rise"), Meridian("-metr"), Heliacal("-hev")
    }

    private class Run {
        val issues = mutableListOf<Issue>()
        val extra = mutableListOf<String>()
        var stopped = false
        var illegal: List<String>? = null
        var help: HelpTopic? = null
        private val last = mutableMapOf<String, String>()

        // the variables of main()
        var stimein = ""
        var universal = false
        var utc = false
        var lmt = false
        var lat = false
        var begindate: String? = null
        var plsel: String? = null
        var sidereal = false
        var sidMode = 0
        var doAyanamsa = false
        var ayaT0 = 0.0
        var ayaValue = 0.0
        var whicheph: Ephemeris? = null
        var jplFile: String? = null
        var lon = 0.0
        var latitude = 51.5
        var alt = 0.0
        var placeSeen = false
        var ihsy = 'P'
        var hposMeth = 0
        var doHouses = false
        var hsySeen = false
        val observers = mutableListOf<Pair<String, Observer>>()
        val corrections = mutableSetOf<Correction>()
        val speeds = mutableListOf<Speed>()
        val roundings = mutableListOf<Rounding>()
        var testaa: Int? = null
        var event: Event? = null
        var local = false
        var how = false
        var searchFlag = 0
        /** the option after `-hevN` that made another event of it: they share a variable of `swetest` */
        var hevChangedBy: String? = null
        var backward = false
        var norefrac = false
        var disccenter = false
        var discbottom = false
        var hindu = false
        var av = false
        var datm: DoubleArray? = null
        var dobs: DoubleArray? = null
        var astpos = -1.0
        var orb = 0.5
        var orbel = false
        var iplctr: Int? = null
        var sastno: String? = null
        var spmoon: String? = null
        var star: String? = null
        var shyp: String? = null
        var nstep = 1
        var tstep = 1.0
        var minutes = false
        var seconds = false
        var years = false
        var months = false
        var fmt: String? = null
        var gap: String? = null
        var headerNever = false
        var headerAlways = false
        var horizontal = false
        var extraPrecision = false
        var dms = false
        var fileLimits = false
        var short = false
        var relation: Relation? = null
        val sidbits = mutableListOf<String>()
        var modelled = 0

        fun issue(arg: String, kind: Issue.Kind, note: String? = null) {
            issues += Issue(arg, kind, note)
        }

        /** the second value of one field: the first is lost */
        fun once(field: String, arg: String) {
            last[field]?.takeIf { it != arg }?.let { issue(it, Issue.Kind.Overridden, arg) }
            last[field] = arg
        }

        fun misreadUnless(ok: Boolean, arg: String, asWhat: String) {
            if (!ok) issue(arg, Issue.Kind.Misread, asWhat)
        }

        fun time(arg: String, text: String, replace: Boolean) {
            if (text.isEmpty()) return
            if (replace) {
                if (stimein.isNotEmpty() && stimein != text) issue(arg, Issue.Kind.Overridden, stimein)
                stimein = text.take(MAXCH)
            } else {
                if (stimein.isNotEmpty()) issue(arg, Issue.Kind.Glued, stimein + text)
                stimein = (stimein + text).take(MAXCH)
            }
            misreadUnless(C.isClock(text), arg, "${C.atoi(text)} h")
        }

        fun observer(arg: String, o: Observer) {
            observers.removeAll { it.second::class == o::class }
            observers += arg to o
        }

        fun place(arg: String, values: List<Double>) {
            val changes = values.getOrNull(0)?.let { it != lon } == true || values.getOrNull(1)?.let { it != latitude } == true
            if (last["place"] != null && changes) issue(last.getValue("place"), Issue.Kind.Overridden, arg)
            if (values.isNotEmpty()) last["place"] = arg
            placeSeen = true
            values.getOrNull(0)?.let { lon = it }
            values.getOrNull(1)?.let { latitude = it }
            values.getOrNull(2)?.let { alt = it }
        }

        fun setEvent(arg: String, e: Event) {
            event?.takeIf { it != e }?.let { issue(it.option, Issue.Kind.Overridden, arg) }
            event = e
        }

        fun read(a: String, all: List<String>, index: Int) {
            modelled++
            when {
                a.startsWith("-utc") -> { universal = true; utc = true; time(a, a.drop(4), true) }
                a.startsWith("-ut") -> { universal = true; time(a, a.drop(3), true) }
                a.startsWith("-glp") -> hidden(a)
                a.startsWith("-hor") -> { horizontal = true; misreadUnless(a == "-hor", a, "-hor") }
                a.startsWith("-head") -> { headerNever = true; misreadUnless(a == "-head", a, "-head") }
                a.startsWith("+head") -> { headerAlways = true; misreadUnless(a == "+head", a, "+head") }
                a == "-j2000" -> corrections += Correction.J2000
                a == "-icrs" -> corrections += Correction.Icrs
                a == "-cob" -> corrections += Correction.CenterOfBody
                a.startsWith("-ay") -> { resetSid(); doAyanamsa = true; sidMode = C.atoi(a.drop(3)); misreadUnless(C.isInt(a.drop(3)), a, "-ay$sidMode") }
                a.startsWith("-sidt0") -> sidereal(a, 6, Plane.EclipticT0)
                a.startsWith("-sidsp") -> sidereal(a, 6, Plane.SolarSystem)
                a.startsWith("-sidudef") -> {
                    resetSid()
                    sidereal = true
                    sidMode = Catalog.SIDM_USER
                    val s = a.drop(8)
                    ayaT0 = C.atof(s)
                    val comma = s.indexOf(',')
                    if (comma >= 0) ayaValue = C.atof(s.substring(comma + 1))
                    if (comma >= 0 && "jdisut" in s.substring(comma)) sidMode = sidMode or Catalog.SIDBIT_USER_UT
                    if ("eclt0" in s || "ssyplane" in s) issue(a, Issue.Kind.Misread, "-sidbit256 / -sidbit512")
                    once("zodiac", a)
                }
                a.startsWith("-sidbit") -> {
                    sidMode = sidMode or C.atoi(a.drop(7))
                    sidbits += a
                    misreadUnless(C.isInt(a.drop(7)), a, "-sidbit")
                }
                a.startsWith("-sid") -> sidereal(a, 4, Plane.OfDate)
                a == "-jplhora" || a == "-tpm" || a == "-jplhor" -> hidden(a)
                a.startsWith("-j") -> { once("date", a); begindate = a.drop(1) }
                a.startsWith("-ejpl") -> { once("ephemeris", a); whicheph = Ephemeris.Jpl(); if (a.length > 5) jplFile = a.drop(5) }
                a.startsWith("-edir") -> hidden(a)
                a == "-eswe" -> { once("ephemeris", a); whicheph = Ephemeris.Swiss }
                a == "-emos" -> { once("ephemeris", a); whicheph = Ephemeris.Moshier }
                a.startsWith("-helflag") -> hidden(a)
                a == "-hel" -> observer(a, Observer.Heliocentric)
                a == "-bary" -> observer(a, Observer.Barycentric)
                a.startsWith("-house") -> {
                    // sscanf(sp, "%lf,%lf,%c", ...): what it reads is assigned, the rest stays
                    val sc = C.Scan(a.drop(6).removePrefix("["))
                    val v = mutableListOf<Double>()
                    var letter: Char? = null
                    sc.dbl()?.let { x ->
                        v += x
                        if (sc.lit(',')) sc.dbl()?.let { y -> v += y; if (sc.lit(',')) letter = sc.ch() }
                    }
                    place(a, v)
                    alt = 0.0
                    letter?.let { ihsy = it }
                    doHouses = true
                    misreadUnless(sc.rest().isEmpty() && v.size != 1, a, "-house${Writer.num(lon)},${Writer.num(latitude)},$ihsy")
                }
                a.startsWith("-hsy") -> {
                    ihsy = a.getOrNull(4) ?: 'P'
                    if (a.length > 5) hposMeth = C.atoi(a.drop(5))
                    hsySeen = true
                    misreadUnless(a.length <= 5 || C.isInt(a.drop(5)), a, "-hsy$ihsy$hposMeth")
                }
                a.startsWith("-topo") -> { observer(a, Observer.Topocentric); coordinates(a, a.drop(5)) }
                a.startsWith("-geopos") -> coordinates(a, a.drop(7))
                a == "-true" -> corrections += Correction.TruePositions
                a == "-noaberr" -> corrections += Correction.NoAberration
                a == "-nodefl" -> corrections += Correction.NoDeflection
                a == "-nonut" -> corrections += Correction.NoNutation
                a == "-speed3" -> speeds += Speed.ThreePoints
                a == "-speed" -> speeds += Speed.Precise
                a == "-nospeed" -> speeds += Speed.None
                a.startsWith("-testaa") -> {
                    val y = a.drop(7).toIntOrNull()?.takeIf { it in Catalog.AA_TESTS }
                    misreadUnless(y != null, a, "-testaa without a date")
                    testaa = y
                    whicheph = Ephemeris.Jpl()
                    jplFile = Catalog.DE200
                    y?.let { begindate = "j${Writer.num(Catalog.AA_TESTS.getValue(it))}" }
                    fmt = Catalog.AA_COLUMNS
                    universal = false
                    plsel = Catalog.AA_BODIES
                }
                a.startsWith("-lmt") -> { universal = true; lmt = true; time(a, a.drop(4), true) }
                a == "-lat" -> { universal = true; lat = true }
                a == "-lim" -> fileLimits = true
                a == "-clink" -> hidden(a)
                a == "-lunecl" -> setEvent(a, Event.Lunar)
                a == "-solecl" -> setEvent(a, Event.Solar)
                a == "-short" -> short = true
                a == "-occult" -> setEvent(a, Event.Occultation)
                a == "-ep" -> extraPrecision = true
                a == "-hocal" -> hidden(a)
                a == "-how" -> how = true
                a == "-total" -> searchFlag = searchFlag or ECL_TOTAL
                a == "-annular" -> searchFlag = searchFlag or ECL_ANNULAR
                a == "-anntot" -> searchFlag = searchFlag or ECL_ANNULAR_TOTAL
                a == "-partial" -> searchFlag = searchFlag or ECL_PARTIAL
                a == "-penumbral" -> searchFlag = searchFlag or ECL_PENUMBRAL
                a == "-noncentral" || a == "-central" -> {
                    val before = searchFlag
                    searchFlag = if (a == "-central") (searchFlag and ECL_NONCENTRAL.inv()) or ECL_CENTRAL else (searchFlag and ECL_CENTRAL.inv()) or ECL_NONCENTRAL
                    if (event == Event.Heliacal && searchFlag != before) hevChangedBy = a
                }
                a == "-local" -> local = true
                a == "-rise" -> setEvent(a, Event.Rise)
                a == "-norefrac" -> norefrac = true
                a == "-disccenter" -> disccenter = true
                a == "-hindu" -> { hindu = true; norefrac = true; disccenter = true }
                a == "-discbottom" -> discbottom = true
                a == "-metr" -> setEvent(a, Event.Meridian)
                a.startsWith("-amod") || a.startsWith("-tidacc") -> hidden(a)
                a.startsWith("-hev") -> {
                    setEvent(a, Event.Heliacal)
                    val s = a.drop(4).removePrefix("[")
                    searchFlag = C.atoi(s)
                    hevChangedBy = null
                    if ("AV" in a) av = true
                    misreadUnless(Regex("""\d*(AV)?""").matches(s), a, "-hev$searchFlag")
                }
                a.startsWith("-at") -> {
                    val d = datm ?: doubleArrayOf(1013.25, 15.0, 40.0, 0.0)
                    val parts = a.drop(3).removePrefix("[").split(',')
                    parts.take(4).forEachIndexed { i, p -> d[i] = C.atof(p) }
                    datm = d
                    misreadUnless(parts.size <= 4 && parts.all(C::isNumber), a, "-at" + d.joinToString(",") { Writer.num(it) })
                }
                a.startsWith("-obs") -> eye(a, a.drop(4), 2)
                a.startsWith("-opt") -> eye(a, a.drop(4), 6)
                a.startsWith("-astpos") -> {
                    val sc = C.Scan(a.drop(7))
                    val x1 = sc.dbl()
                    val x2 = if (x1 != null && sc.lit(',')) sc.dbl() else null
                    if (x1 != null && x1 >= 0 && x1 < 360) astpos = x1
                    if (x2 != null && x2 >= 0 && x2 <= Catalog.MAX_ORB) orb = x2
                    misreadUnless(x1 != null && x1 >= 0 && x1 < 360 && sc.rest().isEmpty() && (x2 == null || x2 in 0.0..Catalog.MAX_ORB), a, "-astpos")
                }
                a == "-orbel" -> orbel = true
                a == "-bwd" -> backward = true
                a.startsWith("-pc") -> { iplctr = C.atoi(a.drop(3)); observer(a, Observer.Planetocentric(iplctr!!)); misreadUnless(C.isInt(a.drop(3)), a, "-pc$iplctr") }
                a.startsWith("-p") -> bodies(a)
                a.startsWith("-xs") -> { sastno = a.drop(3); misreadUnless(C.isInt(sastno!!), a, "-xs${C.atoi(sastno!!)}") }
                a.startsWith("-xv") -> { spmoon = a.drop(3); misreadUnless(C.isInt(spmoon!!), a, "-xv${C.atoi(spmoon!!)}") }
                a.startsWith("-xf") -> star = a.drop(3)
                a.startsWith("-xz") -> { shyp = a.drop(3); misreadUnless(C.isInt(shyp!!), a, "-xz${C.atoi(shyp!!)}") }
                a.startsWith("-x") -> star = a.drop(2)
                a == "-nut" -> hidden(a)
                a.startsWith("-n") -> {
                    nstep = C.atoi(a.drop(2)).let { if (it == 0) 20 else it }
                    misreadUnless(C.isInt(a.drop(2)) && C.atoi(a.drop(2)) != 0, a, "-n$nstep")
                }
                a.startsWith("-i") -> {
                    hidden(a)
                    if (C.atoi(a.drop(2)) and SEFLG_XYZ != 0) fmt = "PX"
                    misreadUnless(C.isInt(a.drop(2)), a, "-i${C.atoi(a.drop(2))}")
                }
                a == "-swefixstar2" -> hidden(a)
                a.startsWith("-s") -> step(a)
                a.startsWith("-b") -> { once("date", a); begindate = a.drop(2) }
                a.startsWith("-f") -> {
                    once("columns", a)
                    fmt = a.drop(2)
                    misreadUnless(fmt!!.all { it in Catalog.COLUMNS }, a, "-f")
                }
                a.startsWith("-g") -> {
                    gap = a.drop(2).ifEmpty { "\t" }
                    misreadUnless(gap!!.length < 2 || gap!!.none(Char::isLetterOrDigit), a, "-g (separator \"$gap\")")
                }
                a == "-dms" -> dms = true
                a.startsWith("-d") || a.startsWith("-D") -> relation(a)
                a == "-roundsec" -> roundings += Rounding.Seconds
                a == "-roundmin" -> roundings += Rounding.Minutes
                a.startsWith("-t") -> time(a, a.drop(2), false)
                a.startsWith("-h") || a.startsWith("-?") -> {
                    help = when (a.getOrNull(2)) {
                        null -> HelpTopic.All
                        'c' -> HelpTopic.Commands
                        'p' -> HelpTopic.Planets
                        'f' -> HelpTopic.Format
                        'd' -> HelpTopic.Date
                        'e' -> HelpTopic.Examples
                        else -> HelpTopic.All.also { issue(a, Issue.Kind.Misread, "help: nothing") }
                    }
                    misreadUnless(a in HelpTopic.entries.map { it.option } || a == "-?", a, help!!.option)
                    stopped = true
                }
                else -> {
                    issue(a, Issue.Kind.Illegal)
                    illegal = all
                    stopped = true
                }
            }
        }

        fun hidden(a: String) {
            extra += a
            modelled--
        }

        /** `-ay`, `-sid…` and `-sidudef` set the mode anew: an earlier `-sidbit` is lost */
        fun resetSid() {
            sidbits.forEach { issue(it, Issue.Kind.NoEffect) }
            sidbits.clear()
        }

        fun sidereal(a: String, prefix: Int, plane: Plane) {
            resetSid()
            sidereal = true
            val text = a.drop(prefix)
            sidMode = C.atoi(text)
            sidMode = sidMode or plane.bit
            misreadUnless(text.isEmpty() || C.isInt(text), a, "${a.take(prefix)}${C.atoi(text)}")
            once("zodiac", a)
        }

        fun coordinates(a: String, text: String) {
            val sc = C.Scan(text.removePrefix("["))
            val v = mutableListOf<Double>()
            sc.dbl()?.let { v += it; if (sc.lit(',')) sc.dbl()?.let { v += it; if (sc.lit(',')) sc.dbl()?.let { v += it } } }
            place(a, v)
            misreadUnless(sc.rest().isEmpty() || sc.rest() == "]", a, a.takeWhile { !it.isDigit() && it != '-' && it != '+' && it != '.' })
        }

        fun eye(a: String, text: String, n: Int) {
            val d = dobs ?: DoubleArray(6)
            val sc = C.Scan(text.removePrefix("["))
            var i = 0
            while (i < n) {
                if (i > 0 && !sc.lit(',')) break
                d[i] = sc.dbl() ?: break
                i++
            }
            dobs = d
            misreadUnless(sc.rest().isEmpty(), a, a.take(4))
        }

        fun bodies(a: String) {
            once("bodies", a)
            val spno = a.drop(2)
            val first = spno.firstOrNull()
            plsel = if (first != null && first in Catalog.SETS) {
                val rest = spno.drop(1)
                misreadUnless(rest.all { it == Catalog.LABELS }, a, "-p$first${if ('e' in rest) "e" else ""}")
                "$first${if (Catalog.LABELS in rest) "e" else ""}"
            } else {
                misreadUnless(spno.all(Catalog::isLetter), a, "-p")
                spno
            }
        }

        fun step(a: String) {
            tstep = C.atof(a.drop(2))
            when (a.last()) {
                'm' -> minutes = true
                's' -> seconds = true
                'y' -> years = true
                'o' -> { minutes = false; months = true }
            }
            misreadUnless(Regex("""-s\s*[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?(m|s|y|mo)?""").matches(a), a, "-s${Writer.num(tstep)}")
        }

        fun relation(a: String) {
            once("relation", a)
            var kind = if (a[1] == 'd') RelationKind.Difference else RelationKind.Midpoint
            var sp = 2
            if (a.getOrNull(2) == 'h') {
                kind = RelationKind.HelioDifference
                sp = 3
            }
            val c = a.getOrNull(sp)
            val body = if (c != null && Catalog.hasNumber(c)) c else Catalog.SUN
            misreadUnless(c != null && Catalog.hasNumber(c) && a.length == sp + 1, a, "${kind.option}$body")
            relation = Relation(kind, body)
        }

        fun build(): Parsed {
            illegal?.let { return Parsed(CommandState(task = Task.Raw, extra = it), issues) }
            help?.let { return Parsed(CommandState(task = Task.Help(it)), issues) }
            // -testaaNN alone: the family of its own
            testaa?.let {
                if (modelled == 1) {
                    return Parsed(CommandState(task = Task.AaTest(it), output = Output(columns = Catalog.AA_COLUMNS), extra = extra.toList()), issues)
                }
            }

            val conflicts = mutableListOf<String>()
            val scale = when {
                lmt -> TimeScale.LMT.also { if (lat) conflicts += "-lat"; if (utc) conflicts += "-utc" }
                lat -> TimeScale.LAT.also { if (utc) conflicts += "-utc" }
                utc -> TimeScale.UTC
                universal -> TimeScale.UT
                else -> TimeScale.TT
            }
            val moment = Moment(begindate?.let(::date), stimein.ifEmpty { null }, scale)

            val observer = observers.lastOrNull()?.second ?: Observer.Geocentric
            observers.dropLast(1).forEach { (arg, o) -> conflicts += if (o == Observer.Topocentric) "-topo" else arg; issue(arg, Issue.Kind.Conflict) }
            val speed = speeds.lastOrNull() ?: Speed.Auto
            speeds.dropLast(1).distinct().filter { it != speed }.forEach { conflicts += it.option!!; issue(it.option, Issue.Kind.Conflict) }
            val rounding = roundings.lastOrNull() ?: Rounding.None
            roundings.distinct().filter { it != rounding }.forEach { conflicts += it.option!!; issue(it.option, Issue.Kind.Conflict) }

            val zodiac = when {
                !sidereal -> {
                    if (!doAyanamsa) sidbits.forEach { issue(it, Issue.Kind.NoEffect) }
                    Zodiac.Tropical
                }
                sidMode and 0xFF == Catalog.SIDM_USER -> {
                    val plane = plane(sidMode)
                    Zodiac.User(ayaT0, ayaValue, sidMode and Catalog.SIDBIT_USER_UT != 0, plane, sidMode and 0xFF.inv() and plane.bit.inv() and Catalog.SIDBIT_USER_UT.inv())
                }
                else -> {
                    val plane = plane(sidMode)
                    Zodiac.Sidereal(sidMode and 0xFF, plane, sidMode and 0xFF.inv() and plane.bit.inv())
                }
            }
            val ephemeris = when (val e = whicheph) {
                is Ephemeris.Jpl -> Ephemeris.Jpl(jplFile)
                else -> e
            }
            var target = plsel?.let { p -> p.firstOrNull()?.let { Catalog.SETS[it]?.first() ?: it } ?: '\u0000' } ?: Catalog.SUN
            if (event in setOf(Event.Occultation, Event.Rise, Event.Meridian, Event.Heliacal) && plsel != null) {
                val p = plsel!!.firstOrNull()?.let(Catalog.SETS::get) ?: plsel!!
                if (p.length > 1) issue(last.getValue("bodies"), Issue.Kind.NoEffect, "only $target")
            }
            if (event == Event.Occultation && target == Catalog.MOON) {
                issue(last["bodies"] ?: "-p", Issue.Kind.Misread, "-p2")
                target = '2'
            }
            val types = buildSet {
                if (searchFlag and ECL_TOTAL != 0) add(EclipseType.Total)
                if (searchFlag and ECL_ANNULAR != 0) add(EclipseType.Annular)
                if (searchFlag and ECL_ANNULAR_TOTAL != 0) add(EclipseType.AnnularTotal)
                if (searchFlag and ECL_PARTIAL != 0) add(EclipseType.Partial)
                if (searchFlag and ECL_PENUMBRAL != 0) add(EclipseType.Penumbral)
            }
            val centrality = when {
                searchFlag and ECL_CENTRAL != 0 -> Centrality.Central
                searchFlag and ECL_NONCENTRAL != 0 -> Centrality.NonCentral
                else -> null
            }
            val bodies = plsel ?: Catalog.MAIN_SET
            val houses = if (doHouses || hsySeen) Houses(ihsy, doHouses, hposMeth) else null
            val e = event
            val task: Task = when {
                e != null -> {
                    if (e != Event.Occultation && e != Event.Solar && e != Event.Lunar) {
                        if (backward) issue("-bwd", Issue.Kind.NoEffect)
                        if (local) issue("-local", Issue.Kind.NoEffect)
                    }
                    if (e != Event.Lunar && how) issue("-how", Issue.Kind.NoEffect)
                    if (e != Event.Rise && (norefrac || disccenter || discbottom)) issue("-norefrac / -disc…", Issue.Kind.NoEffect)
                    if (e != Event.Heliacal && av) issue("AV", Issue.Kind.NoEffect)
                    if (e == Event.Heliacal || e == Event.Rise || e == Event.Meridian) {
                        if (e != Event.Heliacal && searchFlag != 0) issue("-total / -partial / …", Issue.Kind.NoEffect)
                    }
                    if (e == Event.Heliacal && searchFlag !in 0..4) issue("-hev", Issue.Kind.Misread, "event type $searchFlag")
                    else if (e == Event.Heliacal) hevChangedBy?.let { issue(it, Issue.Kind.Misread, "-hev$searchFlag") }
                    when (e) {
                        Event.Solar -> {
                            val t = Task.SolarEclipse(types, centrality, local, backward)
                            if (Catalog.centrality(t) != Catalog.CentralityEffect.Idle) t
                            else t.copy(centrality = null).also { issue(centrality!!.option, Issue.Kind.NoEffect) }
                        }
                        Event.Lunar -> {
                            if (how && local) conflicts += "-local"
                            Task.LunarEclipse(types, if (how) LunarScope.How else if (local) LunarScope.Local else LunarScope.Global, backward)
                        }
                        Event.Occultation -> {
                            val t = Task.Occultation(target, types, centrality, local, backward)
                            if (Catalog.centrality(t) != Catalog.CentralityEffect.Idle) t
                            else t.copy(centrality = null).also { issue(centrality!!.option, Issue.Kind.NoEffect) }
                        }
                        Event.Rise -> Task.RiseSet(target, disccenter, discbottom, !norefrac, hindu)
                        Event.Meridian -> Task.MeridianTransit(target)
                        Event.Heliacal -> Task.Heliacal(target, searchFlag, av)
                    }
                }
                astpos >= 0 -> Task.AsteroidsNear(astpos, orb)
                doAyanamsa -> Task.Ayanamsa(sidMode)
                orbel -> Task.OrbitalElements(bodies, relation).withHouses(houses?.takeIf { fmt.orEmpty().any { it in Catalog.COLUMNS_HOUSES } })
                else -> Task.Positions(bodies, relation, houses)
            }
            if (relation != null && task.relation == null) issue(last["relation"]!!, Issue.Kind.NoEffect)
            // the cusps of `-orbel -house…` have no place in the model
            if (task !is Task.Positions && houses != null && (doHouses || task.houses == null)) issue(if (doHouses) "-house" else "-hsy", Issue.Kind.NoEffect)
            if (task !is Task.Positions && task !is Task.OrbitalElements && plsel != null && !Catalog.isEvent(task)) {
                issue(last["bodies"] ?: "-p", Issue.Kind.NoEffect)
            }
            if (!Catalog.isEvent(task)) {
                if (searchFlag != 0) issue("-total / -partial / …", Issue.Kind.NoEffect)
                if (local || how || backward) issue("-local / -how / -bwd", Issue.Kind.NoEffect)
                if (norefrac || disccenter || discbottom) issue("-norefrac / -disc…", Issue.Kind.NoEffect)
            }
            if (doAyanamsa && task !is Task.Ayanamsa) issue("-ay", Issue.Kind.NoEffect)
            if (orbel && task !is Task.OrbitalElements) issue("-orbel", Issue.Kind.NoEffect)

            val output = Output(
                columns = fmt ?: Catalog.DEFAULT_COLUMNS,
                separator = gap,
                header = if (headerNever) Header.Never else if (headerAlways) Header.Always else Header.First,
                horizontal = horizontal,
                rounding = rounding,
                extraPrecision = extraPrecision,
                dms = dms,
                fileLimits = fileLimits,
                short = short,
            )
            val unit = when {
                months -> StepUnit.Months
                years -> StepUnit.Years
                seconds -> StepUnit.Seconds
                minutes -> StepUnit.Minutes
                else -> StepUnit.Days
            }
            val state = CommandState(
                task = task,
                moment = moment,
                steps = Steps(nstep, tstep, unit),
                place = if (placeSeen) Place(lon, latitude, alt) else null,
                observer = observer,
                zodiac = zodiac,
                ephemeris = ephemeris,
                corrections = corrections.toSet(),
                speed = speed,
                objects = Objects(sastno, spmoon, star, shyp),
                output = output,
                atmosphere = datm?.let { Atmosphere(it[0], it[1], it[2], it[3]) },
                eye = dobs?.let { Eye(it[0], it[1], it[2], it[3], it[4], it[5]) },
                extra = extra + conflicts,
            )
            return Parsed(state, issues)
        }

        private fun plane(mode: Int) = when {
            mode and Plane.EclipticT0.bit != 0 -> Plane.EclipticT0
            mode and Plane.SolarSystem.bit != 0 -> Plane.SolarSystem
            else -> Plane.OfDate
        }
    }

    /** the date of `-b` as the loop of `main()` reads it; what it reads in its own way stays [Date.Raw] */
    fun date(text: String): Date {
        val calendar = when {
            "jul" in text -> CalendarChoice.Julian
            "greg" in text -> CalendarChoice.Gregorian
            else -> CalendarChoice.Auto
        }
        val tail = Regex("(${calendar.suffix})?")
        if (text.startsWith("j")) {
            val m = Regex("""j\s*([+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?)(.*)""", RegexOption.DOT_MATCHES_ALL)
                .matchEntire(text.replaceFirst(',', '.'))
            if (m != null && (calendar == CalendarChoice.Auto && m.groupValues[4].isEmpty() || calendar != CalendarChoice.Auto && tail.matches(m.groupValues[4]))) {
                return Date.JulianDay(m.groupValues[1].toDouble(), calendar)
            }
            return Date.Raw(text)
        }
        if (text.isEmpty() || text[0] in "+-.") return Date.Raw(text)
        val m = Regex("""\s*([+-]?\d+)[^\d]\s*([+-]?\d+)[^\d]\s*([+-]?\d+)(.*)""", RegexOption.DOT_MATCHES_ALL).matchEntire(text)
            ?: return Date.Raw(text)
        val rest = m.groupValues[4]
        if (calendar == CalendarChoice.Auto && rest.isNotEmpty() || calendar != CalendarChoice.Auto && !tail.matches(rest)) return Date.Raw(text)
        val (d, mo, y) = (1..3).map { m.groupValues[it].toLongOrNull()?.takeIf { v -> v in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt() ?: return Date.Raw(text) }
        return Date.Calendar(d, mo, y, calendar)
    }
}

/** the C library functions `main()` reads numbers with */
internal object C {
    private val DOUBLE = Regex("""\s*[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?""")
    private val INT = Regex("""\s*[+-]?\d+""")
    private val CLOCK = Regex("""[+-]?\d+(:\d+(:(\d+\.?\d*|\.\d+))?)?""")

    fun atof(s: String): Double = DOUBLE.matchAt(s, 0)?.value?.trim()?.toDouble() ?: 0.0

    fun atoi(s: String): Int = INT.matchAt(s, 0)?.value?.trim()?.toLongOrNull()?.toInt() ?: 0

    fun isNumber(s: String) = DOUBLE.matches(s)

    fun isInt(s: String) = INT.matches(s)

    /** `H[:M[:S]]`, as the time is meant to be written */
    fun isClock(s: String) = CLOCK.matches(s)

    /** `sscanf` with `%lf`, `,` and `%c` */
    class Scan(private val s: String) {
        private var i = 0

        fun dbl(): Double? {
            val m = DOUBLE.matchAt(s, i) ?: return null
            i = m.range.last + 1
            return m.value.trim().toDouble()
        }

        fun lit(c: Char): Boolean = (s.getOrNull(i) == c).also { if (it) i++ }

        fun ch(): Char? = s.getOrNull(i)?.also { i++ }

        fun rest(): String = s.substring(i)
    }
}
