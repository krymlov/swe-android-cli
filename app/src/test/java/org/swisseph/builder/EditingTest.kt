package org.swisseph.builder

import java.io.File
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the cards do to a command: dates, bodies, columns, coordinates. */
class EditingTest {
    private fun state(line: String) = Parser.parse(line).state
    private fun line(s: CommandState) = Writer.write(Rules.check(s).state).joinToString(" ")
    private fun wall(d: Int, m: Int, y: Int, clock: String = "0") = WallTime.of(Moment(Date.Calendar(d, m, y), clock))!!
    private fun WallTime.text(c: CalendarChoice = CalendarChoice.Auto) = date(c).let { "${it.day}.${it.month}.${it.year} ${clock() ?: "0"}" }

    @Test
    fun theCalendarChangesIn1582() {
        assertEquals("15.10.1582 0", wall(4, 10, 1582).plusDays(1).text())
        assertEquals("4.10.1582 0", wall(15, 10, 1582).plusDays(-1).text())
        assertEquals("25.10.1582 0", wall(15, 10, 1582).text(CalendarChoice.Auto).let { wall(15, 10, 1582).plusDays(10).text() })
        assertEquals("5.10.1582 0", wall(15, 10, 1582).text(CalendarChoice.Julian))
    }

    @Test
    fun everyDayReadsBack() {
        for (choice in CalendarChoice.entries) {
            var day = wall(1, 1, -4000).day
            while (day < 2_900_000) {
                val w = WallTime(day, 0)
                assertEquals(day, WallTime.of(w.date(choice)).day)
                day += 37
            }
        }
    }

    @Test
    fun monthsAndYearsKeepTheDayInsideTheMonth() {
        assertEquals("29.2.2000 12:30", wall(31, 1, 2000, "12:30").plusMonths(1).text())
        assertEquals("28.2.1900 0", wall(31, 1, 1900).plusMonths(1).text())
        assertEquals("29.2.1500 0", wall(31, 1, 1500).plusMonths(1).text())
        assertEquals("28.2.2001 0", wall(29, 2, 2000).plusYears(1).text())
        assertEquals("31.12.1999 0", wall(31, 1, 2000).plusMonths(-1).text())
        assertEquals("1.12.-1 0", wall(1, 1, 0).plusMonths(-1).text())
    }

    @Test
    fun theLocalTimeBecomesUt() {
        val kyiv = ZoneId.of("Europe/Kyiv")
        assertEquals("30.6.2000 22:30", wall(1, 7, 2000, "1:30").fromZone(kyiv).text())
        assertEquals("1.7.2000 1:30", wall(30, 6, 2000, "22:30").toZone(kyiv).text())
        assertEquals("1.1.2000 10:00", wall(1, 1, 2000, "12:00").fromZone(WallTime.zone("+2")!!).text())
        // before the zones: the mean time of the place, with seconds
        assertEquals("1.1.1850 0:02:04", wall(1, 1, 1850, "2:04:08").fromZone(WallTime.zone("+2:02:04".replace("+2", "+02"))!!).text())
        assertNull(WallTime.zone("nowhere"))
    }

    @Test
    fun theKindOfTheDateStays() {
        val w = wall(1, 1, 2000, "12:00")
        assertEquals("-bj2451546.5 -p4", line(state("-bj2451545 -p4").let { it.copy(moment = w.plusDays(1).plusMillis(43200_000).into(it.moment)) }))
        assertEquals("-b2.1.2000jul -ut12:00 -p4", line(state("-b1.1.2000jul -ut12 -p4").let { it.copy(moment = WallTime.of(it.moment)!!.plusDays(1).into(it.moment)) }))
        assertEquals(WallTime(2451545, 43200_000), WallTime.of(state("-bj2451545").moment))
        assertEquals("12:30:15.5", wall(1, 1, 2000, "12:30:15.5").clock())
        assertNull(WallTime.of(state("-b+20").moment))
        assertNull(WallTime.of(Moment(Date.Calendar(1, 1, 2000), "-5")))
        assertEquals("1.1.1970 0", WallTime.now(59_999).text())
        assertEquals("31.12.1969 23:59", WallTime.now(-1).text())
    }

    /** the last dates `swetest` 2.10.04 prints with `-fT` */
    @Test
    fun theLastStep() {
        fun last(line: String) = WallTime.last(state(line))!!.text()
        assertEquals("30.1.2000 0", last("-b1.1.2000 -n30"))
        assertEquals("1.1.2000 0:45", last("-b1.1.2000 -n4 -s15m"))
        assertEquals("1.1.2000 0:00:09", last("-b1.1.2000 -n10 -s1s"))
        assertEquals("2.3.2000 0", last("-b31.1.2000 -n2 -s1mo"))
        assertEquals("1.1.2009 0", last("-b1.1.2000 -n10 -s1y"))
        assertEquals("27.12.1999 0", last("-b1.1.2000 -n6 -s-1"))
    }

    @Test
    fun bodiesAreSwitches() {
        assertEquals("0123456789mt", BodyList.toggle("d", 'A'))
        assertEquals("d", BodyList.toggle("0123456789mt", 'A'))
        assertEquals("0123456789mtAD", BodyList.toggle("d", 'D'))
        assertEquals("p", "BCcgDEFGHI".fold("d") { b, c -> BodyList.toggle(b, c) })
        assertEquals("02", BodyList.toggle("2", '0'))
        // an order of one's own is kept
        assertEquals("420", BodyList.toggle("42", '0'))
        assertEquals("de", BodyList.toggle("d", 'e'))
        assertEquals("d", BodyList.toggle("de", 'e'))
        assertEquals("he", BodyList.withSet("de", 'h'))
        assertEquals("", BodyList.toggle("4", '4'))
        assertEquals(BodyList.ORDER.toSet() + Catalog.LABELS, BodyList.ORDER.toSet() + BodyList.ORDER.filter(Catalog::isLetter).toSet() + 'e')
    }

    @Test
    fun columnsAreAList() {
        assertEquals(listOf("P", "L", "ss", "B"), ColumnList.split("PLSSB"))
        assertEquals("PLBR", ColumnList.toggle("PLBRS", "S"))
        assertEquals("PLBRs", ColumnList.toggle("PLBRS", "s"))
        assertEquals("PLBRss", ColumnList.toggle("PLBRS", "ss"))
        assertEquals("PLBRSl", ColumnList.toggle("PLBRS", "l"))
        assertEquals("LPBRS", ColumnList.move("PLBRS", 1, -1))
        assertEquals("PLBRS", ColumnList.move("PLBRS", 4, 1))
        for (c in Catalog.COLUMNS) if (c != 'Q') assertNotNull("$c", ColumnList.SAMPLES["$c"])
        assertEquals("Mars           ,  0.7756740", ColumnList.sample("Ps", ","))
        assertNull(ColumnList.sample("Pss", null))
    }

    @Test
    fun theCuspsNeedNoBodies() {
        assertTrue(Rules.check(state("-b5.1.2002 -p -house12.05,49.50,K -ut12:30")).runnable)
        assertTrue(!Rules.check(state("-b5.1.2002 -p -ut12:30")).runnable)
    }

    @Test
    fun everyWrittenOptionHasItsCard() {
        val line = "-b1.1.2000 -utc12 -p0sf -D1 -n3 -s2mo -topo30,50,100 -fPL -sid1 -true -xs433 -xfSirius -eswe -g, -head -hor -roundsec -short"
        assertEquals(
            "Moment Moment Bodies Bodies Steps Steps Place Columns Text Text Bodies Bodies Ephemeris Layout Layout Layout Layout Layout".split(" "),
            org.swisseph.runner.CommandLine.parse(line).map { Cards.of(it).name },
        )
        for (a in listOf("-j2000", "-true", "-testaa95", "-tidacc1", "-speed", "-solecl", "-partial", "-pc4", "-hel", "-nonut", "-sidsp1", "-bary", "-bwd", "-noaberr", "-dms1")) {
            assertEquals(a, Card.Text, Cards.of(a))
        }
        for (d in listOf("-dms", "-ep")) assertEquals(Card.Layout, Cards.of(d))
        Note.Code.entries.forEach(Cards::of)
    }

    @Test
    fun coordinatesAsPeopleWriteThem() {
        fun lat(s: String) = Degrees.parse(s, 90.0, "NS")
        fun lon(s: String) = Degrees.parse(s, 180.0, "EW")
        assertEquals(50.45, lat("50.45")!!, 0.0)
        assertEquals(50.45, lat(" 50,45 ")!!, 0.0)
        assertEquals(-0.1, lat("-0.1")!!, 0.0)
        assertEquals(50.46, lat("50°27'36\" N")!!, 1e-9)
        assertEquals(-33.866667, lat("33 52 S")!!, 1e-9)
        assertEquals(30.516667, lon("30E31")!!, 1e-9)
        assertEquals(-74.006, lon("74.006W")!!, 1e-9)
        for (bad in listOf("", "x", "91", "50 60", "50 E", "-50 N", "5 5 5 5")) assertNull(bad, lat(bad))
    }

    private val ephe = File("src/main/assets/ephe").takeIf { it.isDirectory } ?: File("app/src/main/assets/ephe")

    @Test
    fun starsAreFoundByTheirName() {
        val stars = Stars.parse(File(ephe, "sefstars.txt").readText())
        assertTrue("${stars.size}", stars.size > 500)
        assertEquals("Sirius", stars.first().name)
        assertEquals("Aldebaran", stars.first { it.name == "Aldebaran" }.argument)
        assertEquals("Galactic Center", stars.first { it.name == "Galactic Center" }.argument)
        assertTrue(stars.all { it.argument.startsWith(",") || it.argument == it.name })
    }

    @Test
    fun theFictitiousBodiesHaveTheirNumbers() {
        val list = NumberedBodies.fictitious(File(ephe, "seorbel.txt").readText()).associate { it.number to it.name }
        assertEquals("Cupido", list[1])
        assertEquals("Proserpina", list[18])
        assertEquals(null, list[28])
    }
}
