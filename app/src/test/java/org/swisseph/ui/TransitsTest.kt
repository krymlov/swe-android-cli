package org.swisseph.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The events of the "Transits" presets on real swetest 2.10.04 output (`resources/transits`, the commands are in the
 * workspace's `tools/presets_check/make_fragments.sh`; sidereal True Chitra with `-true` where the preset has it).
 */
class TransitsTest {
    private val names = ChangeNames(
        signs = "Ar Ta Ge Cn Le Vi Li Sc Sa Cp Aq Pi".split(" "),
        nakshatras = (1..27).map { "N$it" }, tithis = (1..30).map { "T$it" }, karanas = (1..11).map { "K$it" },
        yogas = (1..27).map { "Y$it" }, phases = (1..4).map { "P$it" }, motion = listOf("D", "R"), ketu = "Ketu",
    )

    private fun text(name: String) = javaClass.getResource("/transits/$name.txt")!!.readText()

    private fun shown(name: String, change: Change) = Changes.format(text(name), change, names, null).lines()

    /** the triple great conjunction of 1940–41: the dates are interpolated, not the steps of 10 days */
    @Test
    fun jupiterSaturnTriple() {
        val line = "swetest -b1.6.1940 -ut0 -p6 -d5 -fTPls -n32 -s10 -g"
        assertEquals(listOf(Change.Conjunction, Change.Drishti), Changes.possible(line, text("jupiter_saturn_1940")))
        assertEquals(
            listOf("08.08.1940  Saturn – Jupiter  conjunction", "20.10.1940  Saturn – Jupiter  conjunction", "15.02.1941  Saturn – Jupiter  conjunction"),
            shown("jupiter_saturn_1940", Change.Conjunction),
        )
    }

    /**
     * a node as the second body: λ(Saturn) − λ(Rahu) = ±180 is a conjunction with Ketu, three of them in the retrograde loop;
     * near a station a step of 10 days moves the interpolated date by a day or two (the run from 1900 gives 15.06 and 13.11)
     */
    @Test
    fun saturnWithKetu() {
        assertEquals(
            listOf("13.06.1905  Saturn – Ketu  conjunction", "13.08.1905  Saturn – Ketu  conjunction", "11.11.1905  Saturn – Ketu  conjunction"),
            shown("saturn_node_1905", Change.Conjunction),
        )
    }

    /** a true node wobbles: Jupiter near its station crosses Rahu on 23 and 29.01.2016 — one event (JH start: glue within 15 days) */
    @Test
    fun jupiterRahuTwiceIsOnce() {
        assertEquals(listOf("23.01.2016  Jupiter – Rahu  conjunction"), shown("jupiter_node_2016", Change.Conjunction))
    }

    /** Mercury at its station passes the same angle to Saturn twice within a week: planets do not wobble, these are two events */
    @Test
    fun mercurySaturnTwiceIsTwice() {
        assertEquals(
            listOf("12.05.2023", "19.05.2023"),
            shown("mercury_saturn_2023", Change.Drishti).filter { it.endsWith("drishti 3") }.map { it.take(10) },
        )
    }

    /** a planet back at its place of birth twice within days, too; a true node there is one event */
    @Test
    fun returnsOfAPlanetAreNotGlued() {
        fun returns(body: String) = Transits.events(
            listOf(10.0, 9.0, 9.5, 10.5, 10.5, 9.5, 9.0).mapIndexed { i, v -> "%02d.01.2026\t$body\t %s".format(java.util.Locale.ROOT, i + 1, v) }.joinToString("\n"),
            Change.Return, names,
        ).size
        assertEquals(2, returns("Saturn"))
        assertEquals(2, returns("mean Node"))
        assertEquals(1, returns("true Node"))
    }

    /** -d6: Saturn looks at the 3rd, 7th and 10th sign from itself */
    @Test
    fun saturnDrishti() {
        assertEquals(listOf("20.05.2025 09:36  Saturn → Sun  drishti 3"), shown("saturn_drishti_2025", Change.Drishti))
    }

    @Test
    fun mercuryCombust() {
        val line = "swetest -b10.1.2025 -ut0 -p2 -d0 -fTPls -n55 -sid27 -true -g"
        assertEquals(listOf(Change.Conjunction, Change.Drishti, Change.Combustion), Changes.possible(line, text("combustion_2025")))
        assertEquals(listOf("18.01.2025 01:14–26.02.2025 15:18  Mercury  combust"), shown("combustion_2025", Change.Combustion))
    }

    /** 12 hours a step: the borders are interpolated to the minute, UT; the one further north wins */
    @Test
    fun venusSaturnWar() {
        val line = "swetest -b16.1.2025 -ut0 -p36 -fTPlb -n11 -s720m -sid27 -true -g"
        assertEquals(listOf(Change.War, Change.Sign), Changes.possible(line, text("war_2025")))
        assertEquals(listOf("17.01.2025 21:30–20.01.2025 05:54  Venus – Saturn  Venus wins"), shown("war_2025", Change.War))
    }

    @Test
    fun jupiterSaturnInOneSign() {
        val e = shown("same_sign_1900", Change.SameSign)
        assertTrue(e.joinToString("\n"), "21.12.1900–26.12.1901  Jupiter + Saturn  Sa" in e.map { it.trimEnd() })
    }

    /** Venus in Pisces of Jupiter, Jupiter in Taurus of Venus */
    @Test
    fun venusJupiterExchange() {
        assertEquals(listOf("29.01.2025–14.05.2025  Venus ↔ Jupiter  Pi ↔ Ta"), shown("exchange_2025", Change.Exchange))
    }

    /** the Moon of the first step is the natal one; only the dates of the steps, 5 days each */
    @Test
    fun sadeSatiFromTheFirstStep() {
        val e = shown("sade_sati_2026", Change.SadeSati)
        assertEquals("21.12.2026–30.05.2027  Saturn  sade sati 1/3, Pi", e[0])
        assertTrue(e[1], e[1].startsWith("04.06.2027–") && e[1].endsWith("sade sati 2/3, Ar"))
    }

    /** a row at the beginning and at each change of the bodies, while there are 5 or more; Ketu is the node + 180° */
    @Test
    fun stelliumRows() {
        val text = text("stellium_2002")
        assertTrue(Change.Stellium in Changes.possible("swetest -b20.4.2002 -ut0 -p023456t -fTPl -n10 -s5 -sid27 -true -g", text))
        val e = Transits.events(text, Change.Stellium, names)
        assertEquals("30.04.2002  Ta  5: Mercury, Venus, Mars, Saturn, Rahu", Changes.format(text, Change.Stellium, names, null).lines()[0])
        assertEquals(listOf(true, false), e.take(2).map { it.start })
        assertEquals("6: Sun, Mercury, Venus, Mars, Saturn, Rahu", e[1].what)
        assertEquals(1, Transits.events(text, Change.Stellium, names, threshold = 6).count { it.start })
    }
}
