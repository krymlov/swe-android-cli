package org.swisseph.builder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BuilderTest {
    private fun parse(line: String) = Parser.parse(line)
    private fun state(line: String) = parse(line).state
    private fun kinds(line: String) = parse(line).issues.map { it.kind }.toSet()
    private fun notes(line: String, env: Env = Env()) = Rules.check(state(line), env).notes.map { it.code }.toSet()

    /** `parse(write(e)) == e`, `e` = the normalized state of [line]; the written line reads without surprises */
    private fun roundTrip(line: String) {
        val e = Rules.check(state(line)).state
        val written = Writer.write(e)
        val back = Parser.parse(written)
        assertEquals("$line -> $written", e, back.state)
        val surprises = back.issues.filter { it.kind != Issue.Kind.Conflict && it.kind != Issue.Kind.Illegal }
        assertTrue("$line -> $written: $surprises", surprises.isEmpty())
        // the written line is stable
        assertEquals(written, Writer.write(Rules.check(back.state).state))
    }

    // the presets of the app (ui/Presets.kt) and one line for every family

    private val lines = listOf(
        "swetest -b1.1.1900",
        "-p2 -b1.12.1900 -n15 -s2",
        "-p2 -b1.12.1900 -n15 -s2 -fTZ -roundsec -g, -head",
        "-pf -xfAldebaran -b1.1.2000",
        "-p1 -d0 -b1.12.1900 -n10 -fPTl -head",
        "-b5.1.2002 -p -house12.05,49.50,K -ut12:30",
        "-p6 -DD -b1.12.1900 -n100 -s5 -fPTZ -head -roundmin",
        "-b1.1.2016 -g -fTlbR -p0123456789Dmte -hor -n366 -roundsec",
        "-b15.08.1947 -ut10:30 -fPl -sid27 -house81.83,25.95,P",
        "-b15.08.1947 -ut10:30 -fPl -sid1 -house81.83,25.95,P",
        "-bj2461369.5 -ut -p01 -fPlR -n1177 -s60m -sid27 -true -g, -head",
        "-b20.12.2026 -ut10:00:00 -p0142536t -fPls -house30.52,50.45,P -sid27 -true -g, -head",
        "-b29.2.2024 -sid1 -pb -nonut -fPTL",
        "-b29.2.2024 -sid1 -pb -fPTL",
        "-ps -xs433 -b1.12.1900",
        "-b1.1.17000 -n1 -s1 -fPlbRFN -p1C234 -ejpl -ut00:00:00 -g -hel -true",
        "-testaa95", "-testaa96", "-testaa97",
        // families
        "-b1.1.2000 -orbel -p0123",
        "-b1.1.2000 -ay1 -n10 -s1y",
        "-b1.1.2024 -solecl -total -central -n3",
        "-b1.1.2024 -solecl -local -geopos30.5,50.45,180 -bwd",
        "-b1.1.2024 -lunecl -how -geopos30.5,50.45",
        "-b1.1.2024 -lunecl -local -geopos30.5,50.45 -penumbral",
        "-b1.1.2024 -occult -p2 -xfRegulus -geopos30.5,50.45 -local",
        "-b1.1.2024 -occult -pf -xfRegulus -n5",
        "-b1.1.2024 -rise -p1 -geopos30.5,50.45,180 -n30",
        "-b1.1.2024 -rise -hindu -geopos30.5,50.45 -at1000,10,50,0",
        "-b1.1.2024 -metr -p5 -geopos30.5,50.45",
        "-b1.1.2024 -hev1 -p3 -geopos30.5,50.45,100 -obs36,1",
        "-b1.1.2024 -hev3AV -p2 -geopos30.5,50.45 -opt36,1,1,7,50,0.8",
        "-b1.1.2024 -astpos120.5,0.3",
        "-h", "-hplan", "-?",
        // places, zodiacs, steps, times
        "-b1.1.2000 -topo30.5,50.45,180 -p0123",
        "-b1.1.2000 -house30.5,50.45,W -hsyW3 -fPLg",
        "-b1.1.2000 -hsyK -fPLg -geopos30,50",
        "-b1.1.2000 -sidt05 -p0",
        "-b1.1.2000 -sidsp3 -p0",
        "-b1.1.2000 -sid1 -sidbit4096",
        "-b1.1.2000 -sidudef2451545,23.5,jdisut -sidbit256",
        "-b1.1.2000 -pc5 -p0123",
        "-b1.1.2000 -bary -p0123",
        "-b1.1.2000jul -n12 -s1mo",
        "-bj2451545.25greg -n5 -s30m",
        "-b1.1.2000 -n5 -s10s -ep -dms",
        "-b1.1.2000 -lmt12:30 -geopos30.5,50.45 -n5 -s1m",
        "-b1.1.2000 -lmt12:30 -geopos30.5,50.45 -n5",
        "-b1.1.2000 -utc12:00:30",
        "-b1.1.2000 -t12:30 -emos",
        "-b1.1.2000 -ejplde431.eph -speed3 -icrs -cob",
        "-b1.1.2000 -ps -xs10000001",
        "-b1.1.2000 -pv -xv9501 -lim -short",
        "-b1.1.2000 -pz -xz2 -dh1",
        "-b+20", "-b1.1.2000 -n0",
        // conflicts kept, illegal lines
        "-b1.1.2000 -lmt12 -lat -geopos30,50",
        "-b1.1.2000 -topo30,50,0 -hel",
        "-b1.1.2000 -roundmin -roundsec",
        "-b1.1.2000 -speed -nospeed",
        "-b1.1.2000 -q -p0",
        "-b1.1.2000 -i4096",
    )

    @Test
    fun roundTripEveryFamilyAndPreset() = lines.forEach(::roundTrip)

    @Test
    fun presetsReadWithoutSurprises() {
        lines.take(19).forEach { line ->
            val surprises = parse(line).issues.filter { it.kind != Issue.Kind.Conflict }
            assertTrue("$line: $surprises", surprises.isEmpty())
        }
    }

    // the traps of reading (ANALYSIS.md, 6.2)

    @Test
    fun noabberIsTwentySteps() {
        val p = parse("-b1.1.2000 -noabber")
        assertEquals(20, p.state.steps.count)
        assertTrue(p.issues.any { it.kind == Issue.Kind.Misread && it.arg == "-noabber" })
        assertTrue(Correction.NoAberration !in p.state.corrections)
    }

    @Test
    fun timeIsGlued() {
        val p = parse("-b1.1.2000 -ut12 -t6")
        assertEquals("126", p.state.moment.clock)
        assertEquals(TimeScale.UT, p.state.moment.scale)
        assertTrue(Issue.Kind.Glued in p.issues.map { it.kind })
    }

    @Test
    fun utAfterUtcStaysUtc() {
        val s = state("-b1.1.2000 -utc12 -ut13")
        assertEquals(TimeScale.UTC, s.moment.scale)
        assertEquals("13", s.moment.clock)
    }

    @Test
    fun clockWithDecimalPointIsWholeHours() {
        assertTrue(Issue.Kind.Misread in kinds("-b1.1.2000 -ut12.5"))
        assertTrue(Note.Code.OddClock in notes("-b1.1.2000 -ut12.5"))
    }

    @Test
    fun xsWithNameIsAsteroidZero() {
        val p = parse("-b1.1.2000 -ps -xsirius")
        assertEquals("irius", p.state.objects.asteroid)
        assertTrue(Issue.Kind.Misread in p.issues.map { it.kind })
    }

    @Test
    fun helioIsHelp() {
        val p = parse("-b1.1.2000 -helio -p0")
        assertEquals(Task.Help(HelpTopic.Examples), p.state.task)
        assertTrue(Issue.Kind.Misread in p.issues.map { it.kind })
    }

    @Test
    fun geoIsSeparator() {
        val p = parse("-b1.1.2000 -geo30,50")
        assertEquals("eo30,50", p.state.output.separator)
        assertEquals(null, p.state.place)
        assertTrue(Issue.Kind.Misread in p.issues.map { it.kind })
    }

    @Test
    fun laterOptionWins() {
        val p = parse("-p1 -p2 -b1.1.2000 -b2.1.2000")
        assertEquals("2", (p.state.task as Task.Positions).bodies)
        assertEquals(Date.Calendar(2, 1, 2000), p.state.moment.date)
        assertEquals(2, p.issues.count { it.kind == Issue.Kind.Overridden })
    }

    @Test
    fun houseSetsAltitudeToZero() {
        val s = state("-b1.1.2000 -geopos30,50,200 -house30,50,K")
        assertEquals(Place(30.0, 50.0, 0.0), s.place)
        assertEquals(Houses('K'), (s.task as Task.Positions).houses)
    }

    @Test
    fun sidudefReadsNoPlane() {
        val p = parse("-b1.1.2000 -sidudef2415020,22,eclt0")
        assertEquals(Zodiac.User(2415020.0, 22.0), p.state.zodiac)
        assertTrue(Issue.Kind.Misread in p.issues.map { it.kind })
    }

    @Test
    fun sidAfterSidbitLosesIt() {
        val p = parse("-b1.1.2000 -sidbit256 -sid1")
        assertEquals(Zodiac.Sidereal(1), p.state.zodiac)
        assertTrue(Issue.Kind.NoEffect in p.issues.map { it.kind })
        assertTrue(Issue.Kind.NoEffect in kinds("-b1.1.2000 -sidbit256"))
        assertEquals(Zodiac.Tropical, state("-b1.1.2000 -sidbit256").zodiac)
    }

    @Test
    fun totalAfterHevChangesTheEvent() {
        val s = state("-b1.1.2000 -hev1 -total -geopos30,50")
        assertEquals(5, (s.task as Task.Heliacal).event)
        assertTrue(Note.Code.BadHeliacalEvent in notes("-b1.1.2000 -hev1 -total -geopos30,50"))
    }

    @Test
    fun howOnlyForLunarEclipses() {
        assertTrue(Issue.Kind.NoEffect in kinds("-b1.1.2000 -solecl -how"))
        assertEquals(LunarScope.How, (state("-b1.1.2000 -lunecl -how -local").task as Task.LunarEclipse).scope)
    }

    @Test
    fun eventsTakeTheFirstLetter() {
        val p = parse("-b1.1.2000 -rise -p15")
        assertEquals('1', (p.state.task as Task.RiseSet).target)
        assertTrue(Issue.Kind.NoEffect in p.issues.map { it.kind })
        assertEquals('0', (state("-b1.1.2000 -rise -pd").task as Task.RiseSet).target)
    }

    /** 23.12.2026, checked with swetest: at the time it prints each of them is on the horizon or the meridian */
    @Test
    fun theNodesAndTheApsidesRiseAndPassTheMeridian() {
        for (event in listOf("-rise", "-metr")) {
            for (c in "mtABg") {
                val line = "-b1.1.2027 $event -p$c -n3 -geopos30,50,0"
                val checked = Rules.check(state(line))
                assertEquals(line, emptyList<Note>(), checked.notes)
                assertEquals(line, Writer.write(checked.state).joinToString(" "))
                assertTrue(line, c in Catalog.targets(checked.state.task))
            }
            assertTrue(event, Note.Code.BadTarget in notes("-b1.1.2027 $event -pC -geopos30,50,0"))
            // `-pc` is `-pcN` without its number: the target is the Sun
            val center = parse("-b1.1.2027 $event -pc -geopos30,50,0")
            assertEquals(event, '0', Catalog.target(center.state.task))
            assertTrue(event, Issue.Kind.Misread in center.issues.map { it.kind })
            assertFalse(event, 'c' in Catalog.targets(center.state.task))
        }
        assertTrue(Rules.check(state("-b1.1.2027 -geopos30,50,0").copy(task = Task.RiseSet('c'))).notes.any { it.code == Note.Code.BadTarget })
        assertEquals("12345678f", Catalog.targets(Task.Heliacal()))
        for (task in listOf(Task.Occultation(), Task.Heliacal())) assertTrue("$task", Catalog.targets(task).none { it in Catalog.ONLY_GEOCENTRIC })
    }

    /** the file of the Moon is for the true node and the osculating apogee too */
    @Test
    fun theTargetBringsTheFileOfTheMoon() {
        val env = Env(files = setOf("sepl_18.se1"))
        for (c in "tBg") assertTrue("$c", Note.Code.MissingFile in notes("-b1.1.2027 -rise -p$c -geopos30,50,0", env))
        for (c in "mA") assertFalse("$c", Note.Code.MissingFile in notes("-b1.1.2027 -rise -p$c -geopos30,50,0", env))
    }

    @Test
    fun noOccultationOfTheMoonByTheMoon() {
        assertEquals('2', (state("-b1.1.2000 -occult -p1").task as Task.Occultation).target)
    }

    @Test
    fun hinduSetsTheDisc() {
        val t = Rules.check(state("-b1.1.2000 -rise -hindu -geopos30,50")).state.task as Task.RiseSet
        assertTrue(t.center)
        assertFalse(t.refraction)
    }

    @Test
    fun illegalOptionKeepsTheLine() {
        val p = parse("-b1.1.2000 -q -p0")
        assertEquals(Task.Raw, p.state.task)
        assertEquals(listOf("-b1.1.2000", "-q", "-p0"), p.state.extra)
        assertTrue(Note.Code.IllegalOption in notes("-b1.1.2000 -q -p0"))
    }

    @Test
    fun xWithAnyTextIsAStar() {
        assertEquals("yz", state("-b1.1.2000 -xyz").objects.star)
    }

    @Test
    fun hiddenOptionsGoToExtra() {
        val s = state("-b1.1.2000 -amodX -nut -p0")
        assertEquals(listOf("-amodX", "-nut"), s.extra)
    }

    @Test
    fun testaaWithOtherOptionsIsPositions() {
        val s = state("-testaa95 -hel")
        val t = s.task as Task.Positions
        assertEquals("3", t.bodies)
        assertEquals(Date.JulianDay(2449975.5), s.moment.date)
        assertEquals(Ephemeris.Jpl(Catalog.DE200), s.ephemeris)
        assertEquals(Catalog.AA_COLUMNS, s.output.columns)
    }

    // the rules

    @Test
    fun lmtNeedsTheHeader() {
        val days = Rules.check(state("-b1.1.2000 -lmt12 -geopos30,50 -n5 +head"))
        assertEquals(Header.First, days.state.output.header)
        val minutes = Rules.check(state("-b1.1.2000 -lmt12 -geopos30,50 -n5 -s10m"))
        assertEquals(Header.Always, minutes.state.output.header)
        assertTrue(Note.Code.LmtWithoutHeader in notes("-b1.1.2000 -lmt12 -geopos30,50 -head"))
    }

    /** swetest 2.10.04 converts the steps of `-ay` and `-orbel` as those of the positions: only while it prints the header */
    @Test
    fun localTimeOutsideThePositions() {
        for (task in listOf("-ay1", "-p4 -orbel", "-astpos100")) for (time in listOf("-lmt12", "-lat -t12")) {
            val c = Rules.check(state("-b1.1.2000 $time $task -geopos30,50,0"))
            assertTrue(task, c.runnable)
            assertEquals(task, Place(30.0, 50.0, 0.0), c.state.place)
            assertTrue(task, Card.Place in Cards.of(c.state))
            assertTrue(task, Note.Code.NeedsPlace in notes("-b1.1.2000 $time $task"))
            val ut = Rules.check(c.state.copy(moment = c.state.moment.copy(scale = TimeScale.UT))).state
            assertEquals(task, null, ut.place)
            assertFalse(task, Card.Place in Cards.of(ut))
        }
        for (task in listOf("-ay1", "-p4 -orbel")) {
            fun header(rest: String) = Rules.check(state("-b1.1.2000 -lmt12 $task -geopos30,50,0 $rest")).state.output.header
            assertEquals(task, Header.First, header("-n3 +head"))
            for (step in listOf("-s60m", "-s3600s", "-s1mo", "-s1y")) assertEquals("$task $step", Header.Always, header("-n3 $step"))
            assertEquals(task, Header.Never, header("-n3 -s60m -head"))
        }
    }

    private fun written(line: String) = Writer.write(Rules.check(state(line)).state).joinToString(" ")

    /** the later of `-ay` and `-sid…` names the ayanamsa: what is written means the same, and the two never differ */
    @Test
    fun anAyanamsaWithItsZodiac() {
        val day = "-b1.1.2000 -ut12"
        assertEquals("$day -ay1 -sidt01", written("$day -ay27 -sidt01"))
        assertEquals("$day -ay1 -sid1", written("$day -sid5 -ay1"))
        assertEquals("$day -ay255 -sidudef2451545,25,jdisut", written("$day -ay1 -sidudef2451545,25,jdisut"))
        assertEquals("$day -ay257", written("$day -ay1 -sidbit256"))
        for (line in listOf("-ay27 -sidt01", "-ay1 -sidudef2451545,25", "-ay1 -sidsp5", "-ay1 -sid3 -sidbit4096")) {
            val s = Rules.check(state("$day $line")).state
            assertTrue(line, Card.Zodiac in Cards.of(s))
            assertEquals(line, s, Parser.parse(Writer.write(s)).state)
            assertEquals(line, s.zodiac.sidMode, (s.task as Task.Ayanamsa).mode)
            val tropical = s.withZodiac(Zodiac.Tropical)
            assertTrue(line, (tropical.task as Task.Ayanamsa).mode in 0 until Catalog.AYANAMSAS)
            assertFalse(line, Card.Zodiac in Cards.of(tropical))
        }
    }

    /** measured on swetest: `-hel` and `-bary` move the ayanamsas of the stars, `-topo` and `-pc` none */
    @Test
    fun anAyanamsaOfAStarHasAnObserver() {
        assertTrue("-hel" in written("-b1.1.2000 -ay27 -hel"))
        assertFalse("-hel" in written("-b1.1.2000 -ay1 -hel"))
        for (o in listOf("-topo10,20,0", "-pc4")) assertEquals("-b1.1.2000 -ay27", written("-b1.1.2000 -ay27 $o"))
        assertTrue(Card.Observer in Cards.of(state("-b1.1.2000 -ay27")))
        assertFalse(Card.Observer in Cards.of(state("-b1.1.2000 -ay1")))
    }

    @Test
    fun theLineOfThePositionInOrbel() {
        for (o in listOf("-d3", "-dh3", "-D3", "-fPl", "-speed3", "-nospeed", "-topo10,20,0", "-fPi -geopos10,20,0 -at900,30,80,0")) {
            val s = Rules.check(state("-b1.1.2000 -ut12 -p4 -orbel $o"))
            assertTrue(o, s.runnable)
            o.split(' ').forEach { assertTrue("$it in ${written("-b1.1.2000 -ut12 -p4 -orbel $o")}", it in Writer.write(s.state)) }
            assertEquals(o, s.state, Parser.parse(Writer.write(s.state)).state)
            Writer.write(s.state).forEach { assertTrue("$it of $o", Cards.of(it, s.state.task) in Cards.of(s.state) - Card.Text) }
        }
        // swetest would take Greenwich; without such a column a place only adds a line to the header
        assertTrue(Note.Code.NeedsPlace in notes("-b1.1.2000 -p4 -orbel -fPi"))
        assertEquals("-b1.1.2000 -p4 -orbel", written("-b1.1.2000 -p4 -orbel -geopos10,20,0"))
        assertTrue(Note.Code.RelationInList in notes("-b1.1.2000 -p4 -orbel -d4"))
        // what swetest does without it
        assertEquals("-b1.1.2000 -p4", written("-b1.1.2000 -p4 -speed"))
    }

    @Test
    fun timesThatAreNotConverted() {
        assertTrue(Note.Code.LatNotConverted in notes("-b1.1.2000 -lat -t12 -geopos30,50"))
        assertTrue(Note.Code.LocalTimeOfEvents in notes("-b1.1.2000 -rise -lmt6 -geopos30,50"))
        // it prints no time at all
        assertTrue(Note.Code.LmtReadAsUt in notes("-b1.1.2000 -lunecl -how -lmt6 -geopos30,50"))
        assertTrue(Note.Code.JulianDayClock in notes("-bj2451545 -ut12"))
    }

    /** 23.12.2026: an eclipse of the whole Earth keeps the place its local time is of, and only for that */
    @Test
    fun localTimeOfAnEventNeedsItsPlace() {
        for (event in listOf("-solecl", "-lunecl", "-occult -p2")) for (time in listOf("-lmt12", "-lat -t12")) {
            val line = "-b1.1.2027 $time $event -geopos30,50,0"
            val c = Rules.check(state(line))
            assertTrue(line, c.runnable)
            assertEquals(line, Place(30.0, 50.0, 0.0), c.state.place)
            assertTrue(line, Card.Place in Cards.of(c.state))
            assertTrue(line, Note.Code.NeedsPlace in notes("-b1.1.2027 $time $event"))
            val ut = Rules.check(c.state.copy(moment = c.state.moment.copy(scale = TimeScale.UT))).state
            assertEquals(line, null, ut.place)
            assertFalse(line, Card.Place in Cards.of(ut))
        }
    }

    /** `swetest` stops at a contact it has not computed; Moshier has no file to miss */
    @Test
    fun aSolarEclipseOfAPlaceHasNoApparentTime() {
        val line = "-b1.1.2027 -lat -solecl -local -geopos30,50,0"
        assertTrue(Note.Code.LatOfLocalEclipse in notes(line))
        assertFalse(Note.Code.LatOfLocalEclipse in notes("$line -emos"))
        assertFalse(Note.Code.LatOfLocalEclipse in notes(line, Env(engine = Ephemeris.Moshier)))
        for (other in listOf(line.replace("-lat", "-lmt"), line.replace(" -local", ""), line.replace("-solecl", "-lunecl"), line.replace("-solecl", "-occult -p3"))) {
            assertTrue(other, Rules.check(state(other)).runnable)
        }
    }

    /** as swetest does: with an option that does not act the output is the same */
    @Test
    fun theLayoutOptionsThatAct() {
        fun acts(line: String) = state("-b1.1.2027 $line -geopos30,50,0").task.let { Catalog.hasSeparator(it) to Catalog.hasNumbers(it) }
        for (line in listOf("-p0", "-ay1", "-p4 -orbel")) assertEquals(line, true to true, acts(line))
        for (line in listOf("-solecl", "-solecl -local", "-lunecl", "-lunecl -local", "-occult -p2", "-rise -p0", "-metr -p0")) assertEquals(line, true to false, acts(line))
        for (line in listOf("-lunecl -how", "-hev1 -p3", "-astpos30,1")) assertEquals(line, false to false, acts(line))
    }

    /** what does nothing for the task leaves the line; what acts stays, for the test of the Almanac too, which the requirements leave out */
    @Test
    fun idleOptionsOfACardLeaveTheLine() {
        fun written(line: String) = Writer.write(Rules.check(state(line)).state).joinToString(" ")
        val all = "+head -dms -lim -short"
        val place = "-geopos30,50,0"
        for ((task, left) in listOf(
            "-testaa95" to "+head -dms -lim", "-b1.1.2027 -p4 -orbel" to "+head -dms -lim", "-b1.1.2027 -p4" to "+head -dms -lim", "-b1.1.2027 -ay27" to "+head",
            "-b1.1.2027 -solecl" to "-short", "-b1.1.2027 -solecl -local $place" to "", "-b1.1.2027 -lunecl" to "-short", "-b1.1.2027 -lunecl -local $place" to "-short",
            "-b1.1.2027 -lunecl -how $place" to "", "-b1.1.2027 -rise -p0 $place" to "", "-b1.1.2027 -astpos30,1" to "",
        )) assertEquals(task, left, written("$task $all").split(" ").filter { it in all.split(" ") }.joinToString(" "))
        assertEquals("-b1.1.2027 -ay27 -true", written("-b1.1.2027 -ay27 -true -j2000 -icrs -cob"))
        assertTrue(written("-testaa95 -j2000 -icrs").endsWith("-j2000 -icrs"))
        assertEquals("-b1.1.2027 -metr -p1 $place", written("-b1.1.2027 -metr -p1 $place -at900,30,80,0"))
    }

    /** 23.12.2026: `-sid` acts on the position beside the elements of the orbit, not on them; a card must not take it away */
    @Test
    fun theOrbitalElementsKeepTheirZodiac() {
        for (sid in listOf("-sid1", "-sidt027", "-sidsp1", "-sidudef2451545,25")) {
            val c = Rules.check(state("-b1.1.2027 -p4 -orbel $sid"))
            assertTrue(sid, sid in Writer.write(c.state))
            assertEquals(sid, setOf(Note.Code.SiderealElements), c.notes.map { it.code }.toSet())
            assertTrue(sid, c.runnable)
            assertTrue(sid, Card.Zodiac in Cards.of(c.state))
        }
        assertEquals(emptySet<Note.Code>(), notes("-b1.1.2027 -p4 -orbel"))
        assertFalse(Note.Code.SiderealElements in notes("-b1.1.2027 -p4 -sid1"))
    }

    /** 24.12.2026, swetest 2.10.04: without a kind the key finds nothing; for an occultation it never selects anything */
    @Test
    fun theCentralityNeedsAKind() {
        val code = Note.Code.CentralityFindsNothing
        for (line in listOf(
            "-solecl -central", "-solecl -noncentral", "-solecl -local -geopos30,50 -central", "-solecl -penumbral -central",
            "-solecl -partial -central", "-solecl -anntot -noncentral",
            "-occult -p3 -central", "-occult -p3 -noncentral", "-occult -p3 -local -geopos30,50 -central", "-occult -p3 -partial -central",
        )) {
            val p = Parser.parse("-b1.1.2027 $line")
            assertEquals(line, emptyList<Issue>(), p.issues)
            val c = Rules.check(p.state)
            assertEquals(line, listOf(code), c.notes.filter { it.level == Note.Level.Error }.map { it.code })
            assertEquals(line, p.state, Parser.parse(Writer.write(p.state)).state)
        }
        for (line in listOf("-total -central", "-total -noncentral", "-partial -noncentral", "-anntot -central", "-partial -anntot -central")) {
            val s = state("-b1.1.2027 -solecl $line")
            assertFalse(line, code in Rules.check(s).notes.map { it.code })
            assertTrue(line, (Rules.check(s).state.task as Task.SolarEclipse).centrality != null)
        }
        for (line in listOf("-total -central", "-total -noncentral", "-total -partial -central", "-partial -noncentral", "-partial -local -geopos30,50 -central")) {
            val p = Parser.parse("-b1.1.2027 -occult -p3 $line")
            assertEquals(line, listOf(Issue.Kind.NoEffect), p.issues.map { it.kind })
            assertEquals(line, null, (p.state.task as Task.Occultation).centrality)
            assertTrue(line, Rules.check(p.state).runnable)
        }
        // a solar eclipse of a place comes with every centrality
        for (line in listOf("-total -central", "-partial -noncentral", "-total -annular -central")) {
            val p = Parser.parse("-b1.1.2027 -solecl -local -geopos30,50 $line")
            assertEquals(line, listOf(Issue.Kind.NoEffect), p.issues.map { it.kind })
            assertEquals(line, null, (p.state.task as Task.SolarEclipse).centrality)
        }
        val global = state("-b1.1.2027 -solecl -total -central")
        val ofPlace = Rules.check(global.copy(task = (global.task as Task.SolarEclipse).copy(local = true), place = Place(30.0, 50.0)))
        assertEquals("-b1.1.2027 -solecl -total -local -geopos30,50,0", Writer.write(ofPlace.state).joinToString(" "))
        // the chip "Total" settles it: the key goes with the next line
        val fixed = Rules.check(state("-b1.1.2027 -occult -p3 -central").let { it.copy(task = (it.task as Task.Occultation).copy(types = setOf(EclipseType.Total))) })
        assertTrue(fixed.runnable)
        assertEquals("-b1.1.2027 -occult -p3 -total", Writer.write(fixed.state).joinToString(" "))
    }

    /** 24.12.2026, swetest 2.10.04 (scratchpad kinds_probe): kinds that no search finds; the chips stay, the card says so */
    @Test
    fun someKindsAreNeverFound() {
        val place = "-local -geopos30,50"
        fun errors(line: String) = Rules.check(state("-b1.1.2027 $line")).let { c ->
            c.notes.filter { it.level == Note.Level.Error }.map { it.code }.also { assertEquals(line, it.isEmpty(), c.runnable) }
        }
        for ((code, lines) in mapOf(
            Note.Code.SeveralKinds to listOf("-solecl -total -annular", "-solecl -total -partial", "-solecl -total -annular -anntot -partial", "-solecl -total -penumbral"),
            Note.Code.HybridOfPlace to listOf("-solecl -anntot $place", "-solecl -anntot -central $place"),
            Note.Code.AnnularOccultation to listOf("-occult -p3 -annular", "-occult -pf -xfRegulus -annular", "-occult -pf -xfRegulus -annular -anntot", "-occult -p3 -anntot", "-occult -p3 -annular -central"),
            Note.Code.PartialOfStar to listOf("-occult -pf -xfRegulus -partial", "-occult -pf -xfRegulus -partial -annular", "-occult -pf -xfRegulus -partial -noncentral", "-occult -pf -xfRegulus -partial $place"),
        )) for (line in lines) {
            assertEquals(line, listOf(code), errors(line))
            assertEquals(Card.Event, Cards.of(code))
        }
        for (line in listOf(
            "-solecl", "-solecl -total", "-solecl -annular", "-solecl -anntot", "-solecl -partial", "-solecl -penumbral",
            "-solecl -total -annular -central", "-solecl -total -partial -noncentral", "-solecl -total -annular $place", "-solecl -total -anntot $place",
            "-lunecl -total -partial", "-occult -p3 -total -annular", "-occult -p3 -annular $place", "-occult -p3 -annular -anntot", "-occult -p0 -annular", "-occult -pf -xfRegulus -total -partial", "-occult -pf -xfRegulus -annular $place",
        )) assertEquals(line, emptyList<Note.Code>(), errors(line))
        // it runs, and gives every kind
        fun warned(line: String) = Rules.check(state("-b1.1.2027 $line")).notes.any { it.level == Note.Level.Warning && it.code == Note.Code.AnnularOccultation }
        for (line in listOf("-occult -p3 -annular $place", "-occult -pf -xfRegulus -annular -anntot $place")) assertTrue(line, warned(line))
        for (line in listOf("-occult -p3 -total -annular $place", "-occult -p0 -annular $place", "-occult -p3 $place")) assertFalse(line, warned(line))
    }

    /** they share a variable of `swetest`: the key of the eclipses makes another heliacal event */
    @Test
    fun theCentralityChangesTheHeliacalEvent() {
        for ((line, read) in listOf("-hev1 -noncentral" to 2, "-hev3 -central" to 1, "-hev2 -central" to 1, "-hev1 -central" to null, "-noncentral -hev1" to null)) {
            val p = Parser.parse("-b1.1.2000 -p3 -geopos30,50 $line")
            assertEquals(line, listOfNotNull(read?.let { "-hev$it" }), p.issues.filter { it.kind == Issue.Kind.Misread }.map { it.note })
            assertEquals(line, read ?: 1, (p.state.task as Task.Heliacal).event)
        }
    }

    /** 24.12.2026: `v` and `V` print the gates of Human Design; swetest takes them from the sidereal longitude after `-sid` */
    @Test
    fun theGatesAreColumns() {
        val p = Parser.parse("-b1.1.2000 -ut12 -p4 -fPlvV")
        assertEquals(emptyList<Issue>(), p.issues)
        assertEquals("PlvV", p.state.output.columns)
        assertEquals(emptySet<Note.Code>(), notes("-b1.1.2000 -ut12 -p4 -fPlvV"))
        for (sid in listOf("-sid1", "-sidt027", "-sidudef2451545,25")) {
            val c = Rules.check(state("-b1.1.2000 -ut12 -p4 -fPV $sid"))
            assertEquals(sid, setOf(Note.Code.SiderealGates), c.notes.map { it.code }.toSet())
            assertTrue(sid, c.runnable)
        }
        assertFalse(Note.Code.SiderealGates in notes("-b1.1.2000 -ut12 -p4 -fPl -sid1"))
    }

    /** 1e300 as a day kills the process: `%f` into 256 bytes of the library */
    @Test
    fun aWildDayIsAnError() {
        for (line in listOf("-bj1e300", "-bj-1e300 -p0", "-bj1e300greg", "-bj1e300x", "-bj1e10 -rise -geopos30,50", "-bj2451545 -n2 -s1e300",
            "-b1.1.2000 -n2 -s-1e300m", "-b1.1.2000 -n3 -s1e300s", "-b1.1.2000 -ut1:1:1e300", "-bj2451545 -bj1e300")) {
            assertTrue(line, Note.Code.BadDate in notes(line))
            assertFalse(line, Rules.check(state(line)).runnable)
            assertTrue(line, Rules.wildDay(state(line)) != null)
        }
        // far outside the ephemerides swetest answers by itself; the step of a single row, or of an event, does nothing
        for (line in listOf("-bj1e8", "-bj-3100015.5", "-b1.1.17000 -n10 -s100y", "-bj2451545 -s1e300", "-b1.1.2000 -solecl -n2 -s1e300", "-b+20", "-bj1e300 -bj2451545")) {
            assertEquals(line, null, Rules.wildDay(state(line)))
        }
    }

    @Test
    fun stepsOfMonthsAndYearsAreWhole() {
        assertTrue(Note.Code.FractionalStep in notes("-b1.1.2000 -n5 -s0.5y"))
        assertTrue(Note.Code.MonthOverflow in notes("-b31.1.2000 -n5 -s1mo"))
        assertTrue(Note.Code.BadCount in notes("-b1.1.2000 -n-5"))
    }

    @Test
    fun placeIsNeeded() {
        assertTrue(Note.Code.NeedsPlace in notes("-b1.1.2000 -rise -p0"))
        assertTrue(Note.Code.NeedsPlace in notes("-b1.1.2000 -fPLh"))
        assertFalse(Note.Code.NeedsPlace in notes("-b1.1.2000 -solecl"))
    }

    @Test
    fun irrelevantPartsGo() {
        val c = Rules.check(state("-b1.1.2000 -solecl -sid1 -n3 -s5 -topo30,50,0 -fPLh"))
        assertEquals(Zodiac.Tropical, c.state.zodiac)
        assertEquals(Steps(3), c.state.steps)
        assertEquals(null, c.state.place)
        assertEquals(Observer.Geocentric, c.state.observer)
        assertTrue(c.notes.any { it.code == Note.Code.DroppedPart })
    }

    @Test
    fun bodiesAndObservers() {
        assertTrue(Note.Code.SkippedBody in notes("-b1.1.2000 -hel -p01"))
        assertTrue(Note.Code.NoBodies in notes("-b1.1.2000 -hel -p0"))
        assertTrue(Note.Code.BadBody in notes("-b1.1.2000 -p0#"))
        assertTrue(Note.Code.NeedsNumber in notes("-b1.1.2000 -ps"))
        assertTrue(Note.Code.BadTarget in notes("-b1.1.2000 -rise -pq -geopos30,50"))
        assertTrue(Note.Code.BadAyanamsa in notes("-b1.1.2000 -sid60"))
        assertTrue(Note.Code.BadHouseSystem in notes("-b1.1.2000 -house30,50,Z"))
        assertTrue(Note.Code.NoDate in notes("-p0"))
    }

    /** 23.12.2026, measured with every letter: for a body without a position there swetest subtracts zeros, without a word */
    @Test
    fun theSecondBodyHasAPosition() {
        fun zero(line: String) = Catalog.BODIES.filter { Note.Code.SecondBodyIsZero in notes("-b1.1.2027 -p4 " + line.replace('X', it)) }.toSet()
        for (observer in listOf("", "-topo30,50,0", "-pc2")) for (kind in listOf("-dX", "-DX")) assertEquals(setOf('C'), zero("$kind $observer"))
        assertEquals("0mtABcg".toSet(), zero("-dhX"))
        assertEquals("0mtABcg".toSet(), zero("-dhX -pc2"))
        assertEquals("0mtABcg".toSet(), zero("-dX -hel"))
        assertEquals("mtABcg".toSet(), zero("-DX -bary"))
        assertEquals("mtABcg".toSet(), zero("-dhX -bary"))
        assertEquals(setOf('C'), zero("-dhX -topo30,50,0"))

        // what a card puts there when the kind changes
        val geo = Observer.Geocentric
        assertEquals('0', Catalog.secondBody(RelationKind.Difference, geo, null, "d"))
        assertEquals('D', Catalog.secondBody(RelationKind.Midpoint, geo, 'D', "4"))
        assertEquals('4', Catalog.secondBody(RelationKind.HelioDifference, geo, '0', "4"))
        assertEquals('2', Catalog.secondBody(RelationKind.HelioDifference, geo, 'm', "d"))
        assertEquals('C', Catalog.secondBody(RelationKind.Difference, Observer.Heliocentric, '0', "4"))

        assertTrue(Note.Code.RelationInList in notes("-b1.1.2027 -p4 -d4"))
        assertEquals(emptySet<Note.Code>(), notes("-b1.1.2027 -p8 -dh8"))
    }

    /** 23.12.2026: from another body the nodes and the apogees are all one wrong place, and Moshier gives zeros */
    @Test
    fun theCentersOfAChart() {
        assertEquals(((1..9) + (15..20)).toSet(), Catalog.CENTERS.values.toSet())
        for (n in Catalog.CENTERS.values) {
            val line = "-b1.1.2027 -p0 -pc$n"
            assertEquals(line, Observer.Planetocentric(n), state(line).observer)
            assertEquals(line, emptySet<Note.Code>(), notes(line))
        }
        fun skipped(line: String) = Rules.check(state(line)).notes.filter { it.code == Note.Code.SkippedBody }.map { it.detail.toSet() }
        assertEquals(listOf("4mtA".toSet()), skipped("-b1.1.2027 -pd -pc4"))
        assertEquals(listOf(setOf('G')), skipped("-b1.1.2027 -p0FG -pc18"))
        assertTrue(Note.Code.NoBodies in notes("-b1.1.2027 -p4 -pc4"))
        assertFalse(Rules.check(state("-b1.1.2027 -p0 -pc4 -emos")).runnable)
        assertTrue(Note.Code.CenterWithoutMoshier in notes("-b1.1.2027 -p0 -pc4", Env(engine = Ephemeris.Moshier)))
        assertFalse(Note.Code.CenterWithoutMoshier in notes("-b1.1.2027 -p0 -hel -emos"))
    }

    @Test
    fun files() {
        val env = Env(files = setOf("sepl_18.se1", "semo_18.se1"))
        assertFalse(Note.Code.MissingFile in notes("-b1.1.2000 -p01", env))
        assertTrue(Note.Code.AsteroidFile in notes("-b1.1.2000 -pD", env))
        assertTrue(Note.Code.MissingFile in notes("-b1.1.1700 -p0", env))
        // the second body and the center are read from the files too
        assertTrue(Note.Code.AsteroidFile in notes("-b1.1.2000 -p0 -dD", env))
        assertTrue(Note.Code.AsteroidFile in notes("-b1.1.2000 -p0 -pc18", env))
        assertFalse(Note.Code.MissingFile in notes("-b1.1.2000 -p0 -d1 -pc4", env))
        assertTrue(Note.Code.NeedsFile in notes("-b1.1.2000 -ps -xs433", env))
        assertFalse(Note.Code.NeedsFile in notes("-b1.1.2000 -ps -xs433", env + "se00433s.se1"))
        // the short file ends in 2100; a long table needs the files between its ends too
        assertTrue(Note.Code.NeedsFile in notes("-b1.1.2200 -ps -xs433", env + "se00433s.se1"))
        assertFalse(Note.Code.NeedsFile in notes("-b1.1.2200 -ps -xs433", env + "se00433.se1"))
        fun missing(line: String) = Rules.check(Parser.parse(line).state, env).notes.mapNotNull { it.detail.takeIf { f -> f.endsWith(".se1") } }
        assertEquals(listOf("se00433s.se1"), missing("-b1.1.2000 -ps -xs433"))
        assertEquals(listOf("sepl_00.se1", "sepl_06.se1", "sepl_12.se1", "sepl_24.se1"), missing("-b1.1.500 -p0 -n21 -s100y").sorted())
        assertTrue(Note.Code.OutsideMoshier in notes("-b1.1.-5000 -emos"))
        assertEquals("seplm54.se1", Julian.fileName("sepl", Julian.day(-5000, 1, 1, 0.0, false)))
        assertEquals("sepl_18.se1", Julian.fileName("sepl", Julian.day(2399, 12, 31)))
        assertEquals("sepl_24.se1", Julian.fileName("sepl", Julian.day(2400, 1, 1)))
    }

    /** 23.12.2026: Chiron to Vesta without their file are zeros, not Moshier; nothing to run if there is no other body */
    @Test
    fun theFileOfTheAsteroids() {
        val env = Env(files = setOf("sepl_18.se1", "semo_18.se1", "seas_18.se1", "de440.eph"))
        fun level(line: String) = Rules.check(state(line), env).notes.filter { it.code == Note.Code.AsteroidFile }.map { it.level }.distinct().singleOrNull()
        val (warning, error) = Note.Level.Warning to Note.Level.Error
        for (line in listOf("-b1.1.2027 -pD", "-b1.1.2027 -p4 -dD", "-b1.1.2027 -ps -xs1", "-b1.1.1700 -p0", "-b1.1.1700 -pJ", "-b1.1.1700 -ps -xs134340")) {
            assertEquals(line, null, level(line))
            assertTrue(line, Rules.check(state(line), env).runnable)
        }
        for (line in listOf("-pD", "-p4 -dD", "-p4 -dhF", "-p4 -pc17", "-pF -orbel", "-occult -pF", "-rise -pF -geopos30,50", "-ps -xs1", "-pD -ejplde440.eph", "-pD -emos", "-p4 -dD -emos")) {
            assertEquals(line, error, level("-b1.1.1700 $line"))
        }
        assertEquals(warning, level("-b1.1.1700 -p0D"))
        assertEquals(warning, level("-b1.1.2399 -pF -n4 -s1y"))
        // with JPL the planets are not read from these files
        assertEquals(setOf(Note.Code.AsteroidFile), notes("-b1.1.1700 -p0D -ejplde440.eph", env))
        assertEquals(setOf(Note.Code.AsteroidFile), notes("-b1.1.1700 -p0D -emos", env))
        assertEquals(emptySet<Note.Code>(), notes("-b1.1.2027 -p0D -emos", env))
        assertEquals(setOf(Note.Code.NeedsFile), notes("-b1.1.2027 -ps -xs433 -emos", env))
        assertTrue(Note.Code.NeedsFile in notes("-b1.1.2027 -ps -xs433 -ejplde440.eph", env))
        assertFalse(Note.Code.NeedsFile in notes("-b1.1.2027 -ps -xs4", env))
    }

    @Test
    fun theRestOfTheTrapsOfAnalysis() {
        // the last event wins
        assertTrue(state("-b1.1.2000 -solecl -lunecl").task is Task.LunarEclipse)
        assertTrue(Issue.Kind.Overridden in kinds("-b1.1.2000 -solecl -lunecl"))
        // cusps in TT
        assertTrue(Note.Code.HousesInTT in notes("-b1.1.2000 -house30,50,P -head"))
        assertFalse(Note.Code.HousesInTT in notes("-b1.1.2000 -ut0 -house30,50,P"))
        // both observers act: kept and said
        val both = state("-b1.1.2000 -hel -bary -p0")
        assertEquals(Observer.Barycentric, both.observer)
        assertEquals(listOf("-hel"), both.extra)
        assertTrue(Note.Code.ConflictKept in notes("-b1.1.2000 -hel -bary -p0"))
        // the Earth geocentric
        assertTrue(Note.Code.SkippedBody in notes("-b1.1.2000 -p0C"))
        // -bwd only for eclipses and occultations
        assertTrue(Issue.Kind.NoEffect in kinds("-b1.1.2000 -rise -bwd -geopos30,50"))
        assertTrue((state("-b1.1.2000 -occult -bwd").task as Task.Occultation).backward)
        // the line limit
        assertTrue(Note.Code.LineLimit in notes("-b1.1.2000 -n40000"))
        assertFalse(Note.Code.LineLimit in notes("-b1.1.2000 -n40000 -rise -geopos30,50"))
        // an event has a limit of its own: a slip of some zeros would keep the engine busy, and a run cannot be stopped
        for ((line, limit) in listOf(
            "-solecl" to 1000, "-solecl -local -geopos30,50" to 400, "-lunecl" to 3000, "-occult -p2" to 600,
            "-occult -p2 -local -geopos30,50" to 100, "-rise -p0 -geopos30,50" to 20_000, "-metr -p1 -geopos30,50" to 20_000,
            "-rise -pf -xfSirius -geopos30,50" to 1000, "-rise -pt -geopos30,50" to 20_000, "-rise -pA -geopos30,50" to 1000,
            "-rise -pg -geopos30,50" to 500, "-metr -pg -geopos30,50" to 20_000, "-hev1 -p2 -geopos30,50" to 20,
        )) {
            assertFalse(line, Note.Code.ManyEvents in notes("-b1.1.2000 $line -n$limit"))
            assertTrue(line, Note.Code.ManyEvents in notes("-b1.1.2000 $line -n${limit + 1}"))
        }
        assertFalse(Note.Code.ManyEvents in notes("-b1.1.2000 -p0 -n40000"))
    }

    /** 23.12.2026, `house_method_table.sh`: which digits after `-hsyX` change the house position */
    @Test
    fun theMethodOfTheHousePosition() {
        assertEquals(0..5, Catalog.houseMethods('G'))
        assertEquals("BCFGHIKPRTUXYi", Catalog.HOUSE_SYSTEMS.filter { 1 in Catalog.houseMethods(it) }.toList().sorted().joinToString(""))
        val gauquelin = state("-b1.1.2000 -ut0 -house30,50,G -hsyG2 -fPg")
        assertEquals(Houses('G', true, 2), (gauquelin.task as Task.Positions).houses)
        assertTrue("-hsyG2" in Writer.write(gauquelin).toString())
        // "invalid method", which swetest does not print
        assertFalse(Note.Code.BadHouseMethod in notes("-b1.1.2000 -hsyG5 -fPg -geopos30,50"))
        assertTrue(Note.Code.BadHouseMethod in notes("-b1.1.2000 -hsyG6 -fPg -geopos30,50"))
        assertFalse(Note.Code.BadHouseMethod in notes("-b1.1.2000 -hsyG6 -fPl -geopos30,50"))
        assertFalse(Note.Code.BadHouseMethod in notes("-b1.1.2000 -hsyP6 -fPg -geopos30,50"))
    }

    /** 24.12.2026, swetest 2.10.04 (scratchpad orbel_hsy_probe): `-hsyX` acts in the line above the elements, on the columns G g j only */
    @Test
    fun theHousePositionOfTheElements() {
        val place = "-geopos30,50,0"
        for (hsy in listOf("-hsyK", "-hsyP1", "-hsyG5")) for (column in "Ggj") {
            val line = "-b1.1.2000 -ut12 -p4 -orbel -fP$column $hsy $place"
            val p = Parser.parse(line)
            assertEquals(line, emptyList<Issue>(), p.issues)
            val c = Rules.check(p.state)
            assertTrue(line, c.runnable)
            assertEquals(line, line, Writer.write(c.state).joinToString(" "))
            assertTrue(line, Card.Houses in Cards.of(c.state))
        }
        for (f in listOf("", " -fPLmzI")) {
            val p = Parser.parse("-b1.1.2000 -ut12 -p4 -orbel -hsyK $place$f")
            assertEquals(f, listOf(Issue("-hsy", Issue.Kind.NoEffect)), p.issues)
            assertEquals(f, null, p.state.task.houses)
            assertFalse(f, Card.Houses in Cards.of(Rules.check(p.state).state))
        }
        assertTrue(Note.Code.NeedsPlace in notes("-b1.1.2000 -ut12 -p4 -orbel -hsyK -fPg"))
        assertTrue(Note.Code.BadHouseSystem in notes("-b1.1.2000 -ut12 -p4 -orbel -hsyZ $place -fPg"))
        assertTrue(Note.Code.BadHouseMethod in notes("-b1.1.2000 -ut12 -p4 -orbel -hsyG6 $place -fPg"))
        // the column goes: so does the system; the model has no cusps there
        val s = state("-b1.1.2000 -ut12 -p4 -orbel -hsyK $place -fPg")
        val without = Rules.check(s.copy(output = s.output.copy(columns = "PL")))
        assertEquals("-b1.1.2000 -ut12 -p4 -orbel -fPL", Writer.write(without.state).joinToString(" "))
        assertEquals(Houses('K', false), s.task.withHouses(Houses('K', true)).houses)
        val cusps = Parser.parse("-b1.1.2000 -ut12 -p4 -orbel -house30,50,K -fPg")
        assertEquals(listOf(Issue("-house", Issue.Kind.NoEffect)), cusps.issues)
        assertEquals("-b1.1.2000 -ut12 -p4 -orbel -fPg -hsyK $place", Writer.write(cusps.state).joinToString(" "))
    }

    private operator fun Env.plus(file: String) = copy(files = files + file)
}
