package org.swisseph.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

/** the rows are swetest 2.10.04 output (`-g`, tab-separated), cut short */
class ChangesTest {
    private val names = ChangeNames(
        signs = "Ar Ta Ge Cn Le Vi Li Sc Sa Cp Aq Pi".split(" "),
        nakshatras = (1..27).map { "N$it" },
        tithis = (1..30).map { "T$it" },
        karanas = "Bava Balava Kaulava Taitila Garaja Vanija Vishti Shakuni Chatushpada Naga Kimstughna".split(" "),
        yogas = (1..27).map { "Y$it" },
        phases = listOf("New", "First", "Full", "Last"),
        motion = listOf("D", "R"),
        ketu = "Ketu",
    )

    private val nodes = """
        01.01.2026	Jupiter        	29 ge 59'55.0293	 -0.1306684
        01.01.2026	true Node      	16 aq 45'10.5775	 -0.1467726
        06.01.2026	Jupiter        	29 ge 29' 8.9957	 -0.1340534
        06.01.2026	true Node      	16 aq  6'43.9711	 -0.0504838
        11.01.2026	Jupiter        	 0 cn  1' 0.0000	  0.1000000
    """.trimIndent()

    @Test
    fun signsWithKetuAndDatesOnly() {
        val line = "swetest -b1.1.2026 -p5t -fTPZ -g -n3 -s5d"
        assertEquals(listOf(Change.Sign, Change.Nakshatra, Change.Pada), Changes.possible(line, nodes))
        assertEquals(
            "10.01.2026  Jupiter  Ge → Cn",
            Changes.format(nodes, Change.Sign, names, null).trimEnd(),
        )
    }

    /** a step of a day: the time is within an hour, for a node (it wobbles) only the date */
    @Test
    fun aDayAStep() {
        val day = "14.01.2026\tSun\t 299.5\n14.01.2026\ttrue Node\t 330.02\n15.01.2026\tSun\t 300.5\n15.01.2026\ttrue Node\t 329.98"
        assertEquals(
            listOf("14.01.2026 12:00  Sun   Cp → Aq", "14.01.2026        Rahu  Pi → Aq", "14.01.2026        Ketu  Vi → Le"),
            Changes.format(day, Change.Sign, names, null).lines(),
        )
    }

    /** the Moon every 3 days (real output): several nakshatras a step, so no moment, only the two steps; one sign a step is a moment, two are not */
    @Test
    fun aStepOverSeveralParts() {
        val moon = javaClass.getResource("/transits/moon_3days_2026.txt")!!.readText()
        assertEquals(
            listOf(
                "01.01.2026–04.01.2026  Moon  N4 → N7", "04.01.2026–07.01.2026  Moon  N7 → N10", "07.01.2026–10.01.2026  Moon  N10 → N13",
                "10.01.2026–13.01.2026  Moon  N13 → N16", "13.01.2026–16.01.2026  Moon  N16 → N18",
            ),
            Changes.format(moon, Change.Nakshatra, names, null).lines(),
        )
        assertEquals(
            listOf("02.01.2026             Moon  Ta → Ge", "04.01.2026–07.01.2026  Moon  Ge → Le", "08.01.2026             Moon  Le → Vi",
                "10.01.2026             Moon  Vi → Li", "13.01.2026             Moon  Li → Sc"),
            Changes.format(moon, Change.Sign, names, null).lines(),
        )
        // backwards over 0° by one part it is a moment still
        assertEquals("01.01.2026 12:00  Mars  Ar → Pi", Changes.format("01.01.2026\tMars\t 0.5\n02.01.2026\tMars\t 359.5", Change.Sign, names, null))
    }

    /** 23.12.2026, swetest 2.10.04: up to 4.10.1582 a date ends in "j"; 29 February of 1500 is a day, and its clock counts */
    @Test
    fun julianDatesStayJulian() {
        val day = "28.02.1500j\tMoon\t 331.5815540\n29.02.1500j\tMoon\t 345.5179563\n01.03.1500j\tMoon\t 359.1858458\n02.03.1500j\tMoon\t 12.6"
        assertEquals(4, Changes.rows(day).count())
        assertEquals("01.03.1500j 01:27  Moon  Pi → Ar", Changes.format(day, Change.Sign, names, null))
        assertEquals("28.02.1500j 03:01  Moon  N25 → N26", Changes.format(day, Change.Nakshatra, names, null).lines()[0])

        val hours = "29.02.1500j 12:00:00 UT\tMoon\t 352.4361657\n29.02.1500j 18:00:00 UT\tMoon\t 355.8438829\n01.03.1500j 0:00:00 UT\tMoon\t 359.2318579"
        assertEquals(listOf(12, 18, 0), Changes.rows(hours).map { it.time.hour }.toList())
        assertEquals("29.02.1500j 13:34  Moon  N27 2 → N27 3", Changes.format(hours, Change.Pada, names, null).lines()[0])
        // two steps instead of a moment are Julian too
        assertEquals("28.02.1500j–02.03.1500j  Moon  Pi → Ta",
            Changes.format("28.02.1500j\tMoon\t 331\n02.03.1500j\tMoon\t 31", Change.Sign, names, null))
    }

    /** 4.10.1582 (Julian) is followed by 15.10.1582: one day, so the time of day is told, each date in its own calendar */
    @Test
    fun theReformIsADay() {
        val text = "03.10.1582j\tMoon\t 25\n04.10.1582j\tMoon\t 50.5\n15.10.1582\tMoon\t 65.5\n16.10.1582\tMoon\t 95.5"
        assertEquals(
            listOf("03.10.1582j 04:42  Moon  Ar → Ta", "04.10.1582j 15:12  Moon  Ta → Ge", "15.10.1582 19:36   Moon  Ge → Cn"),
            Changes.format(text, Change.Sign, names, null).lines(),
        )
    }

    /** `-b…jul`: Julian after 1582 too; `-b…greg`: never; years before Christ as swetest writes them */
    @Test
    fun theCalendarOfTheRowsIsKept() {
        fun one(a: String, b: String) = Changes.format("$a\tSun\t 29.5\n$b\tSun\t 30.5", Change.Sign, names, null)
        assertEquals("29.02.1900j 12:00  Sun  Ar → Ta", one("29.02.1900j", "01.03.1900j"))
        assertEquals("01.01.1500 12:00  Sun  Ar → Ta", one("01.01.1500", "02.01.1500"))
        assertEquals("29.02.-100j 12:00  Sun  Ar → Ta", one("29.02.-100j", "01.03.-100j"))
        assertEquals("28.02.0000j 12:00  Sun  Ar → Ta", one("28.02.0000j", "29.02.0000j"))
        // the last half second of a day is printed as 24:00:00
        assertEquals("02.01.2026 00:30  Sun  Ar → Ta", one("01.01.2026 24:00:00 UT", "02.01.2026 1:00:00 UT"))
        val pair = "28.02.1500j\tMoo-Sun\t 358\n29.02.1500j\tMoo-Sun\t 10\n01.03.1500j\tMoo-Sun\t 22"
        assertEquals("28.02.1500j 04:00", Changes.format(pair, Change.Conjunction, names, null).lines()[0].take(17))
    }

    @Test
    fun theNoteIsCutBetweenWords() {
        assertEquals("one two\nthree\nfour", Changes.folded("one two three four", 8))
        assertEquals("elephant\nis big", Changes.folded("elephant is big", 6))
    }

    @Test
    fun padasOfANode() {
        // 316.75°: Shatabhisha (24th), pada 4 = index 95; Ketu 136.75°: Purva Phalguni (11th), pada 2 = index 41
        val e = Changes.events(nodes, Change.Pada).filter { it.old == null }.associate { it.body to it.new }
        assertEquals(95, e["true Node"])
        assertEquals(41, e["\u0000Ketu"])
    }

    @Test
    fun lagnaInLocalTime() {
        val text = """
            20.12.2026 22:00:00 UT	Sun            	 4 sa 54' 5.4179
            20.12.2026 22:00:00 UT	Ascendant      	29 vi 58'39.1536
            20.12.2026 22:05:00 UT	Sun            	 4 sa 54'18.1410
            20.12.2026 22:05:00 UT	Ascendant      	 0 li 59'39.1536
        """.trimIndent()
        val line = "swetest -b20.12.2026 -ut22:00 -p0 -fTPZ -g -n2 -s5m -house30.516667,50.45,W"
        assertEquals(listOf(Change.Lagna), Changes.possible(line, text))
        assertEquals(
            "21.12.2026 00:00–00:05  Ascendant  Vi → Li",
            Changes.format(text, Change.Lagna, names, ZoneId.of("Europe/Kiev")).lines()[0],
        )
    }

    @Test
    fun tithiKaranaPhase() {
        val text = """
            01.01.2026 0:00:00 UT	Moo-Sun	 179.5
            01.01.2026 1:00:00 UT	Moo-Sun	 180.2
            01.01.2026 2:00:00 UT	Moo-Sun	 186.1
        """.trimIndent()
        val line = "swetest -b1.1.2026 -ut0:00 -p1 -d0 -fTPl -g -n3 -s60m"
        assertEquals(listOf(Change.Tithi, Change.Karana, Change.Phase), Changes.possible(line, text))
        assertEquals(listOf("T15", "T16"), Changes.events(text, Change.Tithi).map { names.of(Change.Tithi, it.new) })
        // half-tithis 29, 30, 31: the second half of Purnima is Bava, Krishna Pratipada is Balava and Kaulava
        assertEquals(listOf("Bava", "Balava", "Kaulava"), Changes.events(text, Change.Karana).map { names.of(Change.Karana, it.new) })
        assertEquals(listOf("First", "Full"), Changes.events(text, Change.Phase).map { names.of(Change.Phase, it.new) })
    }

    /** 22.12.2026 (author): the names of the planets are translated in every event */
    @Test
    fun namesOfBodies() {
        val uk = ChangeNames(
            names.signs, names.nakshatras, names.tithis, names.karanas, names.yogas, names.phases, names.motion,
            ketu = "Кету", rahu = "Раху", bodies = mapOf("Sun" to "Сур'я", "Moon" to "Чандра", "Saturn" to "Шані", "Jupiter" to "Ґуру", "Mars" to "Манґала"),
        )
        assertEquals("Чандра – Сур'я", uk.body("Moo-Sun"))
        assertEquals("Сур'я + Чандра", uk.body("Sun+Moon"))
        assertEquals("Шані – Раху", uk.body("Sat-tru"))
        assertEquals("house  1", uk.body("house  1"))
        fun who(text: String, change: Change) = Transits.events(text.trimIndent(), change, uk).map { it.who to it.what }
        assertEquals(listOf("Шані – Ґуру" to uk.conjunction), who("""
            01.01.2026 0:00:00 UT	Sat-Jup	 -1.0	 0.1
            02.01.2026 0:00:00 UT	Sat-Jup	 1.0	 0.1
        """, Change.Conjunction))
        assertEquals(listOf("Шані" to uk.combust), who("""
            01.01.2026 0:00:00 UT	Sat-Sun	 10.0	 -1.0
            02.01.2026 0:00:00 UT	Sat-Sun	 9.0	 -1.0
        """, Change.Combustion))
        assertEquals(listOf("Манґала – Шані" to uk.winner("Шані")), who("""
            01.01.2026 0:00:00 UT	Mars	 10.0	 0.1
            01.01.2026 0:00:00 UT	Saturn	 10.5	 0.9
            02.01.2026 0:00:00 UT	Mars	 10.2	 0.1
            02.01.2026 0:00:00 UT	Saturn	 10.5	 0.9
        """, Change.War))
    }

    @Test
    fun fixedKaranas() {
        assertEquals("Kimstughna", names.of(Change.Karana, 0))
        assertEquals("Bava", names.of(Change.Karana, 1))
        assertEquals("Vishti", names.of(Change.Karana, 56))
        assertEquals("Shakuni", names.of(Change.Karana, 57))
        assertEquals("Naga", names.of(Change.Karana, 59))
    }

    @Test
    fun yogaAndRetrograde() {
        val yoga = """
            01.01.2026 0:00:00 UT	Sun            	 256.0
            01.01.2026 0:00:00 UT	Moon           	 42.0
            01.01.2026 1:00:00 UT	Sun            	 256.0
            01.01.2026 1:00:00 UT	Moon           	 44.0
        """.trimIndent()
        // 298° and 300°: 298 / 13.333 = 22.35 -> Y23; 300 -> 22.5 -> Y23 too
        assertEquals(listOf(Change.Yoga, Change.Nakshatra), Changes.possible("swetest -p01 -fTPl -g", yoga))
        assertEquals(listOf("Y23"), Changes.events(yoga, Change.Yoga).map { names.of(Change.Yoga, it.new) })
        val speed = "01.01.2026\tMercury\t 1.5\n02.01.2026\tMercury\t -0.1\n03.01.2026\tMercury\t -0.3"
        assertEquals(listOf(Change.Motion), Changes.possible("swetest -p2 -fTPs -g", speed))
        assertEquals(listOf("D", "R"), Changes.events(speed, Change.Motion).map { names.of(Change.Motion, it.new) })
    }

    @Test
    fun notATable() {
        assertEquals(emptyList<Change>(), Changes.possible("swetest -b1.1.2026 -p1 -fTPZ", "01.01.2026 Moon 12 ta 29'53.1054"))
        assertEquals(emptyList<Change>(), Changes.possible("swetest -b1.1.2026 -solecl -g", "partial solar\t29.03.2025\t10:47"))
    }

    /** `-hor`: a row a step, the bodies one after another in it, with one value or with two */
    @Test
    fun horizontalRows() {
        val one = Changes.rows("01.01.1900\tSun            \t 257.7083218\tMercury        \t 236.5500000\t\n").toList()
        assertEquals(listOf("Sun", "Mercury"), one.map { it.body })
        assertEquals(listOf(257.7083218, 236.55), one.map { it.value })
        val two = Changes.rows("01.01.1900\tSun\t 257.7\t   1.0190\tMercury\t 236.5\t  -0.5000").toList()
        assertEquals(listOf(1.019, -0.5), two.map { it.more })
        val flat = Changes.rows("01.01.1900\tSun\t 257.7\t   1.0190").single()
        assertEquals(1.019, flat.more!!, 0.0)
    }
}
