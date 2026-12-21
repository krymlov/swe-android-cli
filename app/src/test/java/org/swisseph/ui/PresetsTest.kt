package org.swisseph.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.swisseph.builder.Issue
import org.swisseph.builder.Parser
import org.swisseph.builder.Rules
import org.swisseph.builder.Writer
import org.swisseph.data.REGIONS
import org.swisseph.data.regionOf
import org.swisseph.runner.CommandLine
import java.io.File
import java.time.ZoneOffset
import java.time.ZonedDateTime

class PresetsTest {
    private val kyiv = regionOf("uk", "UA")
    private val today = Today(ZonedDateTime.of(2026, 12, 21, 10, 15, 30, 0, ZoneOffset.UTC), kyiv)
    private val made = makePresets(today)

    @Test
    fun twoSetsOfAtMostTwenty() {
        PresetSet.entries.forEach { z -> assertTrue(z.name, made.count { it.preset.set == z } in 1..20) }
        made.filter { it.preset.set == PresetSet.Tropical }.forEach { assertTrue(it.line, "-sid" !in it.line) }
        made.filter { it.preset.set == PresetSet.Sidereal && "-f" in it.line && "-pb" !in it.line }
            .filter { it.preset.change.let { c -> c != null && c != Change.Motion && c != Change.Tithi && c != Change.Karana } }
            .forEach { assertTrue(it.line, "-sid27 -true" in it.line) }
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

    @Test
    fun regionsFallBack() {
        assertEquals("Київ, Україна", regionOf("uk", "").name)
        assertEquals(REGIONS.getValue(""), regionOf("xx", "YY"))
        assertEquals(REGIONS.getValue("en-GB"), regionOf("en", "GB"))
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
