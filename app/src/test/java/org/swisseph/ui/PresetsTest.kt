package org.swisseph.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.swisseph.builder.Issue
import org.swisseph.builder.Julian
import org.swisseph.builder.Parser
import org.swisseph.builder.Rules
import org.swisseph.builder.Writer
import org.swisseph.data.REGIONS
import org.swisseph.data.regionOf
import org.swisseph.runner.CommandLine
import org.swisseph.runner.Engine
import java.io.File
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale

class PresetsTest {
    private val kyiv = regionOf("uk", "UA")
    private val today = Today(ZonedDateTime.of(2026, 12, 21, 10, 15, 30, 0, ZoneOffset.UTC), kyiv)
    private val made = makePresets(today)

    @Test
    fun twoSetsOfAtMostTwenty() {
        PresetSet.entries.forEach { z -> assertTrue(z.name, made.count { it.preset.set == z } in 1..30) }
        made.filter { it.preset.set == PresetSet.Tropical }.forEach { assertTrue(it.line, "-sid" !in it.line) }
        made.filter { it.preset.set == PresetSet.Sidereal && "-f" in it.line && "-pb" !in it.line }
            .filter { it.preset.change.let { c -> c != null && c != Change.Motion && c != Change.Tithi && c != Change.Karana } }
            .forEach { assertTrue(it.line, "-sid27 -true" in it.line) }
    }

    /** 21.12.2026 (author): the left column has only tropical presets, the right one only sidereal ones */
    @Test
    fun twoColumns() {
        val (right, left) = made.partition { it.sidereal }
        assertEquals(PresetSet.entries.toSet() - PresetSet.Sidereal, left.map { it.preset.set }.toSet())
        assertEquals(PresetSet.entries.toSet() - PresetSet.Tropical, right.map { it.preset.set }.toSet())
        left.forEach { assertTrue(it.line, "-sid" !in it.line && "-ay" !in it.line) }
        // the same name in both columns: a run of the history finds what it shows first by the name
        made.groupBy { it.preset.title }.values.forEach { same -> assertEquals(1, same.map { it.preset.change }.toSet().size) }
    }

    /** 23.12.2026: the history knows a built-in preset by its key; none of them asks for more events than is quick */
    @Test
    fun keysAreUniqueAndNoneIsSlow() {
        assertEquals(PRESETS.size, PRESETS.map { it.key }.toSet().size)
        made.forEach { m ->
            val notes = org.swisseph.builder.Rules.check(org.swisseph.builder.Parser.parse(m.line).state).notes
            assertTrue(m.line, notes.none { it.code == org.swisseph.builder.Note.Code.ManyEvents })
        }
    }

    /** 22.12.2026 (author): the output is explained while the line is what the preset makes, on any day, and not after an edit */
    @Test
    fun explainedUntilEdited() {
        val days = listOf(
            today.now, ZonedDateTime.of(2028, 2, 29, 23, 30, 0, 0, ZoneOffset.UTC), ZonedDateTime.of(2026, 12, 31, 23, 0, 0, 0, ZoneOffset.UTC),
            ZonedDateTime.of(2027, 1, 1, 3, 0, 0, 0, ZoneOffset.UTC), ZonedDateTime.of(2027, 3, 28, 12, 0, 0, 0, ZoneOffset.UTC),
        )
        for (place in listOf(kyiv, regionOf("en", "US"), regionOf("ja", "JP"), regionOf("xx", ""))) for (day in days) {
            for (m in makePresets(Today(day, place))) {
                val run = CommandLine.display(CommandLine.effective(CommandLine.parse(m.line), Engine.Swiss, "/data/ephe"))
                assertTrue("$day ${m.line}", m.preset.makes(m.line, place) && m.preset.makes(run, place))
                assertEquals(m.line, m.preset, Explain.presetOf(run, place) { it == m.preset })
            }
        }
        for (m in made) {
            val edits = listOf("${m.line} -true2", "${m.line} -head", m.line.substringBeforeLast(' '), m.line.replace("-p", "-px"))
            edits.filter { it != m.line }.forEach { assertEquals(it, null, Explain.presetOf(it, kyiv) { p -> p == m.preset }) }
        }
        // another day is still the same command; a table that would begin on another day of the year is not
        assertEquals(swisseph.R.string.preset_chart_now, Explain.presetOf(made.first { it.preset.title == swisseph.R.string.preset_chart_now }.line.replace("-b21.12.", "-b2.12."), kyiv) { true }?.title)
        assertEquals(null, Explain.presetOf(made.first { it.preset.title == swisseph.R.string.preset_padas_2y }.line.replace("-b1.1.", "-b2.1."), kyiv) { true })
        assertEquals(null, Explain.presetOf("swetest -h", kyiv) { true })
    }

    @Test
    fun wordsOfTheExplanation() {
        fun line(title: Int) = made.first { it.preset.title == title }.line
        val war = line(swisseph.R.string.preset_war_3y)
        assertEquals(listOf("Mercury", "Venus", "Mars", "Jupiter", "Saturn"), Explain.bodies(war))
        assertEquals(null, Explain.other(war))
        val pair = line(swisseph.R.string.preset_jupiter_nodes_sidereal)
        assertEquals(listOf("Jupiter") to "true Node", Explain.bodies(pair) to Explain.other(pair))
        assertEquals("3", Explain.step(pair))
        // each preset names its bodies; the zodiac is named where longitudes are printed
        made.filter { it.preset.source == null && "-p" in it.line && "-po" !in it.line && "-pb" !in it.line }.forEach { assertTrue(it.line, Explain.bodies(it.line).isNotEmpty()) }
        assertTrue(Explain.zodiacal(line(swisseph.R.string.preset_chart_now)))
        listOf(pair, line(swisseph.R.string.preset_obliquity_today), line(swisseph.R.string.preset_retrograde_3y), line(swisseph.R.string.preset_solar_eclipses_3y))
            .forEach { assertTrue(it, !Explain.zodiacal(it)) }
        assertEquals(76, made.size)
        assertEquals(76, made.map { it.preset.title }.toSet().size)
    }

    /** 23.12.2026: a check is the command of its message on any day and in any place, and runs without a missing file or an error */
    @Test
    fun checksAreFixed() {
        fun checks(t: Today) = makePresets(t).filter { it.preset.set == PresetSet.Checks }
        val here = checks(today)
        assertEquals(16, here.size)
        assertEquals(here.map { it.line }, checks(Today(ZonedDateTime.of(2031, 7, 1, 3, 0, 0, 0, ZoneOffset.UTC), regionOf("ja", "JP"))).map { it.line })
        assertEquals(here.map { it.preset }, made.filter { it.preset.source != null }.map { it.preset })
        here.forEach { m ->
            val notes = Rules.check(Parser.parse(m.line).state).notes
            assertTrue("${m.line}: $notes", notes.none { it.level == org.swisseph.builder.Note.Level.Error })
        }
    }

    /** few events: from 1900 to 2050 and not further; swetest stops after 36525 rows */
    @Test
    fun wideWindows() {
        val wide = made.filter { "-b1.1.1900 " in it.line }
        assertEquals(8, wide.size)
        wide.forEach { m ->
            fun number(key: String) = m.line.split(' ').first { it.startsWith(key) && it.drop(2).all(Char::isDigit) }.drop(2).toLong()
            val last = java.time.LocalDate.of(1900, 1, 1).plusDays((number("-n") - 1) * number("-s"))
            assertEquals(m.line, 2049, last.year)
            assertTrue(m.line, number("-n") <= 36525)
        }
    }

    /** the builder reads each line as it is and writes it back unchanged: a button of a card does not reorder it */
    @Test
    fun linesAreCanonical() {
        val wrong = made.mapNotNull { m ->
            val line = m.line.removePrefix("swetest ")
            val read = Parser.parse(line)
            val surprises = read.issues.filter { it.kind != Issue.Kind.Conflict }
            val written = CommandLine.display(Writer.write(Rules.check(read.state).state)).removePrefix("swetest ")
            "$line\n  -> $written $surprises".takeIf { surprises.isNotEmpty() || written != line }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    @Test
    fun daysBeginAtLocalMidnight() {
        assertEquals("-b20.12.2026 -ut22:00", today.midnight(today.date))
        assertEquals("-b21.12.2026 -ut10:15", today.current())
        assertEquals(31 * 24 + 1, today.monthHours)
        assertEquals(3 * 365 + 1, today.daysFrom(2025, 2028))
        assertEquals("30.516667,50.45", today.geo)
        assertEquals("-geopos30.516667,50.45,179", today.geopos)
        assertEquals("-at995.2,9,40,0", today.atmosphere)
    }

    /** 23.12.2026: the digits of an Arabic, Persian, Marathi… system are not ASCII, and swetest read "12:٣٤" as 12:00 */
    @Test
    fun linesDoNotDependOnTheLanguage() {
        val before = Locale.getDefault()
        try {
            for (tag in listOf("ar-EG", "fa-IR", "mr-IN", "bn-BD", "ne-NP", "my-MM")) {
                Locale.setDefault(Locale.forLanguageTag(tag))
                assertEquals(tag, made.map { it.line }, makePresets(today).map { it.line })
                assertEquals(tag, "sepl_18.se1", Julian.fileName("sepl", Julian.day(2026, 12, 23)))
                assertEquals(tag, "seplm06.se1", Julian.fileName("sepl", Julian.day(-500, 1, 1, 0.0, false)))
                assertEquals(tag, listOf("se00433.se1", "se00433s.se1", "s123456.se1"), listOf(Rules.asteroidFile(433), Rules.asteroidFile(433, true), Rules.asteroidFile(123456)))
            }
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun regionsFallBack() {
        assertEquals("Київ, Україна", regionOf("uk", "").name)
        assertEquals(REGIONS.getValue(""), regionOf("xx", "YY"))
        assertEquals(REGIONS.getValue("en-GB"), regionOf("en", "GB"))
        // no region: the prime meridian
        assertEquals(0.0, regionOf("xx", "").longitude, 0.0)
        // the codes Android gives and the resources name otherwise
        assertEquals(REGIONS.getValue("in"), regionOf("id", "ID"))
        assertEquals(REGIONS.getValue("no"), regionOf("nb", "NO"))
    }

    /**
     * For the host check of the workspace (`tools/presets_check/check.sh`): with `PRESETS_DIR` set, writes `lines.txt` (title id, change,
     * line), and for each `NN.out` swetest wrote there, `NN.changes` — "only the changes" of that output.
     */
    @Test
    fun hostCheck() {
        val dir = System.getenv("PRESETS_DIR")?.let { File(it) } ?: return
        File(dir, "lines.txt").writeText(made.joinToString("\n") { "${it.preset.set}\t${it.preset.change}\t${it.line}" } + "\n")
        val names = ChangeNames(
            (1..12).map { "S$it" }, (1..27).map { "N$it" }, (1..30).map { "T$it" }, (1..11).map { "K$it" },
            (1..27).map { "Y$it" }, (1..4).map { "P$it" }, listOf("D", "R"), "Ketu",
        )
        made.forEachIndexed { i, m ->
            val out = File(dir, "%02d.out".format(i + 1)).takeIf { it.exists() } ?: return@forEachIndexed
            val change = m.preset.change ?: return@forEachIndexed
            val text = out.readText()
            val possible = Changes.possible(m.line, text)
            assertTrue("${m.line}: $possible", change in possible)
            val shown = Changes.format(text, change, names, today.zone)
            File(dir, "%02d.changes".format(i + 1)).writeText(shown + "\n")
            assertTrue(m.line, shown.lines().size >= 2)
        }
    }
}
