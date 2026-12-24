package org.swisseph.builder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * What the builder owes to every option of `swetest`, one test for each line of `builder_requirements.tsv`: the option by
 * the task, every value a card offers, the kinds of eclipses, the remarks. The expectations are measured on `swetest` 2.10.04.
 *
 * A requirement that is `open` is known not to hold yet: it is skipped, and passes as soon as it holds.
 */
@RunWith(Parameterized::class)
class BuilderRequirementsTest(private val r: Requirement) {
    data class Requirement(val id: String, val open: Boolean, val option: String, val line: String, val expect: String, val canonical: String) {
        override fun toString() = id
    }

    @Test
    fun holds() {
        val wrong = wrong()
        if (r.open) assumeTrue("$wrong", wrong == null)
        assertEquals("${r.line} -> ${r.expect}", null, wrong)
    }

    /** null = it holds */
    private fun wrong(): String? {
        // after "@" are the only files the rules know of
        val (line, files) = (r.line.split('@') + "").let { it[0] to it[1].split(',').filter(String::isNotEmpty).toSet() }
        val parsed = Parser.parse(line)
        val checked = Rules.check(parsed.state, Env(files = files))
        val s = checked.state
        val written = Writer.write(s)
        val issues = parsed.issues.map { it.kind.name }
        val notes = checked.notes.map { "${it.level.name.lowercase()}:${it.code}" }
        val shown = Cards.of(s)
        val own = written.filter { it.startsWith(r.option) }
        val told = issues.isNotEmpty() || checked.notes.any { it.level != Note.Level.Auto }
        val answer = "${written.joinToString(" ")} $notes $issues"
        val canonical = r.canonical.isNotEmpty() && written.joinToString(" ") == r.canonical
        val what = r.expect.substringBefore(':')
        val detail = r.expect.substringAfter(':', "")
        val holds = when (what) {
            // nothing refused, the card is there, and the line is the one `swetest` was seen to print the same for
            "same" -> checked.runnable && canonical && (detail.isEmpty() || Card.valueOf(detail) in shown)
            // the same, and the option itself is still in the line and belongs to that card
            "kept" -> checked.runnable && canonical && own.any { Cards.of(it, s.task).name == detail } && Card.valueOf(detail) in shown
            // the option does nothing there: no element for it, or a remark
            "hidden" -> own.isEmpty() || told || !hasElement(s)
            "said" -> told
            "issue" -> detail in issues
            "error" -> if (detail.isEmpty()) !checked.runnable else r.expect in notes
            "warning", "auto" -> r.expect in notes
            else -> error("unknown expectation: ${r.expect}")
        }
        return if (holds) null else answer
    }

    /** as the card of the layout and that of the steps ask it (`ui/BuilderCards.kt`); the other elements go with their card */
    private fun hasElement(s: CommandState): Boolean = when {
        r.option.startsWith("-glp") -> false
        r.option.startsWith("-g") && !r.option.startsWith("-geopos") -> Catalog.hasSeparator(s.task)
        r.option in setOf("-hor", "-roundsec", "-roundmin", "-ep") -> Catalog.hasNumbers(s.task)
        r.option == "-dms" -> Catalog.Part.Columns in Catalog.parts(s)
        Regex("""-s[\d.-].*""").matches(r.option) -> Catalog.Part.StepSize in Catalog.parts(s)
        else -> true
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun requirements(): List<Requirement> {
            val text = BuilderRequirementsTest::class.java.getResourceAsStream("/builder_requirements.tsv")!!.reader().readText()
            return text.lines().drop(1).filter { it.isNotEmpty() }.map { line ->
                val c = line.split('\t')
                assertTrue(line, c.size == 6 && c[1] in setOf("holds", "open"))
                Requirement(c[0], c[1] == "open", c[2], c[3], c[4], c[5])
            }
        }
    }
}
