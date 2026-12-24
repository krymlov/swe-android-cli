package org.swisseph

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import org.swisseph.builder.Ayanamsas
import org.swisseph.builder.Card
import org.swisseph.runner.Engine
import org.swisseph.ui.BODY_LETTERS
import org.swisseph.ui.COLUMN_KEYS
import org.swisseph.ui.CliViewModel
import swisseph.R

/**
 * Every option of `swetest` that has an element in the builder, one test for each: the element can be reached on its card,
 * a press of it puts the option into the command, and the element itself shows that it is chosen.
 *
 * What the option does, and that the line is right, is for `BuilderRequirementsTest`. `-speed` has no element: it is what
 * `swetest` does without it.
 */
@RunWith(Parameterized::class)
class BuilderElementsTest(private val option: String) {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val app get() = rule.activity.application as CliApplication

    @Before
    fun forget() = runBlocking(Dispatchers.IO) { app.db.clearAllTables() }

    /** the engine outlives a test */
    @After
    fun swiss() = engine(Engine.Swiss)

    private fun engine(e: Engine) = runBlocking(Dispatchers.IO) { app.settings.setEngine(e) }

    @Test
    fun writes() = ELEMENTS.getValue(option)()

    // ---------------------------------------------------------------- the steps

    private fun text(id: Int) = rule.activity.getString(id)

    private fun body(c: Char) = rule.activity.resources.getStringArray(R.array.body_names)[BODY_LETTERS.indexOf(c)]

    private fun column(key: String) = rule.activity.resources.getStringArray(R.array.column_names)[COLUMN_KEYS.indexOf(key)]

    /** the command as the panel below the cards shows it */
    private fun shown(): List<String> = rule.onAllNodesWithTag("effective").fetchSemanticsNodes()
        .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.flatMap { it.text.split(' ') }

    private fun open(line: String) {
        rule.onNodeWithText(text(R.string.section_builder)).performClick()
        rule.runOnUiThread { ViewModelProvider(rule.activity)[CliViewModel::class.java].open(line) }
        rule.waitUntil(10_000) { shown().containsAll(line.split(' ')) }
    }

    private var card = Card.Text

    /** opened by its header, as a finger does it */
    private fun on(c: Card) {
        card = c
        val isOpen = here(hasStateDescription(text(R.string.state_open)))
        val closed = here(hasStateDescription(text(R.string.state_closed)))
        rule.waitUntil(10_000) { rule.onAllNodes(isOpen).size + rule.onAllNodes(closed).size > 0 }
        repeat(3) {
            if (rule.onAllNodes(isOpen).size > 0) return
            rule.onNode(closed).performScrollTo().performClick()
            rule.waitForIdle()
        }
        rule.onNode(isOpen).assertExists()
    }

    private val androidx.compose.ui.test.SemanticsNodeInteractionCollection.size get() = fetchSemanticsNodes().size

    private fun here(what: SemanticsMatcher) = what and hasClickAction() and hasAnyAncestor(hasTestTag("card_${card.name}"))

    private fun reach(what: SemanticsMatcher): SemanticsNodeInteraction = rule.onNode(here(what)).performScrollTo().assertIsDisplayed()

    /** chosen or not, on or off; null = a button */
    private fun state(what: SemanticsMatcher): Any? = rule.onAllNodes(here(what)).fetchSemanticsNodes().firstOrNull()?.config
        ?.let { it.getOrNull(SemanticsProperties.ToggleableState) ?: it.getOrNull(SemanticsProperties.Selected) }

    /** a press that leaves the line as it is: "More", a dialog */
    private fun tap(what: SemanticsMatcher) {
        reach(what).performClick()
        rule.waitForIdle()
    }

    /** a press after which the line has an argument it did not have: [wanted], whole. Pressed again only while the line is as it was. */
    private fun press(what: SemanticsMatcher, wanted: String) {
        val before = shown()
        val was = state(what)
        for (attempt in 1..3) {
            reach(what).performClick()
            try {
                rule.waitUntil(3_000) { shown() != before }
                break
            } catch (e: ComposeTimeoutException) {
                if (attempt == 3) throw AssertionError("$option: three presses did not change $before", e)
            }
        }
        writes(wanted, before)
        if (was != null && state(what) != null) assertNotEquals("$option: the element looks as before", was, state(what))
    }

    private fun writes(wanted: String, before: List<String>) {
        rule.waitForIdle()
        val now = shown()
        assertTrue("$option: no new $wanted in $now, before it was $before", (now - before.toSet()).any { Regex(wanted).matches(it) })
    }

    private fun press(label: Int, wanted: String) = press(hasText(text(label)), wanted)

    private fun press(label: String, wanted: String) = press(hasText(label), wanted)

    /** "+" of a value */
    private fun more(label: Int, wanted: String) = press(hasContentDescription(rule.activity.getString(R.string.value_more, text(label))), wanted)

    private fun task(kind: String, wanted: String) = press(hasTestTag("task_$kind"), wanted)

    /** the button of a numbered body, then its list: [search] leaves few lines of it, the one that starts with [item] is taken */
    private fun pick(letter: Char, search: String, item: String, wanted: String, now: String = "?") {
        tap(hasText("${body(letter)}: $now"))
        val before = shown()
        val line = hasClickAction() and hasAnyAncestor(isDialog()) and SemanticsMatcher("starts with $item") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.startsWith(item) }
        }
        if (search.isNotEmpty()) rule.onNode(hasSetTextAction() and hasAnyAncestor(isDialog())).performTextReplacement(search)
        rule.waitUntil(10_000) { rule.onAllNodes(line).size == 1 }
        rule.onNode(line).assertIsDisplayed().performClick()
        rule.waitUntil(5_000) { shown() != before }
        writes(wanted, before)
    }

    companion object {
        private const val T = "-b1.1.2000 -ut12"
        private const val P = "$T -p4"
        private const val G = "-geopos30.5,50.45,180"

        private fun on(line: String, card: Card, steps: BuilderElementsTest.() -> Unit): BuilderElementsTest.() -> Unit = {
            open(line)
            on(card)
            steps()
        }

        private fun one(line: String, card: Card, label: Int, wanted: String) = on(line, card) { press(label, wanted) }

        /** the scale of the time, and the hour in it */
        private fun scale(name: String, option: String, line: String = P) = on(line, Card.Moment) {
            press(name, "$option(12(:00)?)?")
            more(R.string.moment_hour, if (option == "-lat") "-t13:00" else "${option}13:00")
        }

        /** a task is chosen on its card and brings a card of its own */
        private fun event(kind: String, wanted: String, rare: Boolean = false, steps: BuilderElementsTest.() -> Unit) = on(P, Card.Task) {
            if (rare) tap(hasText(text(R.string.card_more)))
            task(kind, wanted)
            on(Card.Event)
            steps()
        }

        private val ELEMENTS: Map<String, BuilderElementsTest.() -> Unit> = mapOf(
            // the moment and the steps
            "-b" to on(P, Card.Moment) {
                more(R.string.moment_day, "-b2.1.2000")
                press(R.string.calendar_julian, "-b2.1.2000jul")
                press(R.string.calendar_gregorian, "-b2.1.2000greg")
                press(R.string.calendar_auto, "-b2.1.2000")
                press(R.string.moment_as_jd, "-bj2451546")
            },
            "-j" to on("-j2451545 -p4", Card.Moment) { more(R.string.moment_day, "-bj2451546") },
            "-t" to scale("TT", "-t"),
            "-ut" to scale("UT", "-ut", "-b1.1.2000 -t12 -p4"),
            "-utc" to scale("UTC", "-utc"),
            "-lmt" to scale("LMT", "-lmt", "$P $G"),
            "-lat" to scale("LAT", "-lat", "$P $G"),
            "-n" to on(P, Card.Steps) {
                press("10", "-n10")
                more(R.string.steps_count, "-n11")
            },
            "-s" to on("$P -n3", Card.Steps) {
                more(R.string.steps_size, "-s2")
                press(R.string.unit_minutes, "-s2m")
                press(R.string.unit_seconds, "-s2s")
                press(R.string.unit_months, "-s2mo")
                press(R.string.unit_years, "-s2y")
                press(R.string.unit_days, "-s2")
            },
            // the bodies
            "-p" to on(P, Card.Bodies) {
                press(body('1'), "-p(14|41)")
                press(R.string.set_d, "-pd")
            },
            "-xs" to on("$T -ps", Card.Bodies) { pick('s', "433", "433 ", "-xs433") },
            "-xv" to on("$T -pv", Card.Bodies) { pick('v', "9501", "9501 ", "-xv9501") },
            "-xf" to on("$T -pf", Card.Bodies) { pick('f', "Spica", "Spica (", "-xf(Spica|,alVir)") },
            "-xz" to on("$T -pz", Card.Bodies) { pick('z', "", "2 ", "-xz2") },
            "-x" to on("$T -pf -xSpica", Card.Bodies) { pick('f', "Regulus", "Regulus (", "-xf(Regulus|,alLeo)", now = "Spica") },
            "-d" to on(P, Card.Bodies) {
                tap(hasText(text(R.string.card_more)))
                press(R.string.relation_d, "-d\\w")
                press(R.string.relation_dh, "-dh\\w")
            },
            "-D" to on(P, Card.Bodies) {
                tap(hasText(text(R.string.card_more)))
                press(R.string.relation_D, "-D\\w")
            },
            // houses, place, observer, zodiac
            "-house" to on("$P $G", Card.Houses) {
                press(R.string.houses_show, "-house30.5,50.45,P")
                press(hasText("(K)", substring = true), "-house30.5,50.45,K")
            },
            "-hsy" to on("$P $G -fPg", Card.Houses) {
                press(R.string.houses_show, "-house30.5,50.45,P")
                press(R.string.houses_cusps, "-hsyP")
                press(rule.activity.resources.getStringArray(R.array.house_methods)[1], "-hsyP1")
                press(hasText("(K)", substring = true), "-hsyK.?")
            },
            "-geopos" to on(P, Card.Place) {
                press(R.string.place_set, "-geopos.+")
                more(R.string.place_longitude, "-geopos.+")
                more(R.string.place_latitude, "-geopos.+")
                more(R.string.place_altitude, "-geopos.+")
            },
            "-topo" to on("$P $G", Card.Place) {
                press(R.string.place_topo, "-topo30.5,50.45,180")
                on(Card.Observer)
                press(R.string.obs_geo, G)
                press(R.string.obs_topo, "-topo30.5,50.45,180")
            },
            "-hel" to one(P, Card.Observer, R.string.obs_helio, "-hel"),
            "-bary" to one(P, Card.Observer, R.string.obs_bary, "-bary"),
            "-pc" to on("$T -p0", Card.Observer) {
                press(R.string.obs_planet, "-pc4")
                press(body('5'), "-pc5")
            },
            "-sid" to on(P, Card.Zodiac) {
                press(R.string.zod_sidereal, "-sid1")
                val other = Ayanamsas.FREQUENT.first { it != 1 }
                press(Ayanamsas.name(other), "-sid$other")
            },
            "-sidt0" to one("$P -sid1", Card.Zodiac, R.string.plane_t0, "-sidt01"),
            "-sidsp" to one("$P -sid1", Card.Zodiac, R.string.plane_ss, "-sidsp1"),
            // the output
            "-f" to on(P, Card.Columns) {
                press(R.string.cols_short, "-fPZ")
                press(column("R"), "-fPZR")
            },
            "-g" to on(P, Card.Layout) {
                press(R.string.sep_tab, "-g")
                listOf(",", ";", "|").forEach { press(it, "[\"']?-g[$it][\"']?") }
            },
            "-head" to one(P, Card.Layout, R.string.header_never, "-head"),
            "+head" to one("$P -n3", Card.Layout, R.string.header_always, "\\+head"),
            "-hor" to one(P, Card.Layout, R.string.layout_hor, "-hor"),
            "-roundsec" to one(P, Card.Layout, R.string.round_sec, "-roundsec"),
            "-roundmin" to one(P, Card.Layout, R.string.round_min, "-roundmin"),
            "-ep" to one(P, Card.Layout, R.string.layout_ep, "-ep"),
            "-dms" to one("$P -fPl", Card.Layout, R.string.layout_dms, "-dms"),
            "-lim" to one(P, Card.Layout, R.string.layout_lim, "-lim"),
            "-short" to one("$T -solecl", Card.Layout, R.string.layout_short, "-short"),
            // the precision, the engine, the air and the eye
            "-true" to one(P, Card.Precision, R.string.corr_true, "-true"),
            "-noaberr" to one(P, Card.Precision, R.string.corr_noaberr, "-noaberr"),
            "-nodefl" to one(P, Card.Precision, R.string.corr_nodefl, "-nodefl"),
            "-nonut" to one(P, Card.Precision, R.string.corr_nonut, "-nonut"),
            "-j2000" to one(P, Card.Precision, R.string.corr_j2000, "-j2000"),
            "-icrs" to one(P, Card.Precision, R.string.corr_icrs, "-icrs"),
            "-cob" to one(P, Card.Precision, R.string.corr_cob, "-cob"),
            "-speed3" to one(P, Card.Precision, R.string.speed_3, "-speed3"),
            "-nospeed" to one(P, Card.Precision, R.string.speed_none, "-nospeed"),
            "-emos" to on(P, Card.Ephemeris) { press(hasTestTag("engine_Moshier"), "-emos") },
            "-ejpl" to on(P, Card.Ephemeris) { press(hasTestTag("engine_Jpl"), "-ejpl.*") },
            "-eswe" to {
                engine(Engine.Moshier)
                open(P)
                rule.waitUntil(5_000) { "-emos" in shown() }
                on(Card.Ephemeris)
                press(hasTestTag("engine_Swiss"), "-eswe")
            },
            "-at" to on(P, Card.Atmosphere) {
                press(R.string.atm_on, "-at.+")
                listOf(R.string.atm_pressure, R.string.atm_temp, R.string.atm_hum, R.string.atm_vis).forEach { more(it, "-at.+") }
            },
            "-obs" to on("$T -hev1 -p3 $G", Card.Eye) {
                press(R.string.eye_on, "-obs36,1")
                more(R.string.eye_age, "-obs37,1")
                more(R.string.eye_snellen, "-obs37,1.1")
            },
            // the tasks
            "-orbel" to on(P, Card.Task) { task("orbel", "-orbel") },
            "-ay" to event("ayanamsa", "-ay1") {
                val other = Ayanamsas.FREQUENT.first { it != 1 }
                press(Ayanamsas.name(other), "-ay$other")
            },
            "-solecl" to event("solecl", "-solecl") { reach(hasText(text(R.string.ecl_total))) },
            "-lunecl" to event("lunecl", "-lunecl") { reach(hasText(text(R.string.ecl_total))) },
            "-occult" to event("occult", "-occult") { press(body('5'), "-p5") },
            "-rise" to event("rise", "-rise") { press(body('1'), "-p1") },
            "-metr" to event("metr", "-metr") { press(body('1'), "-p1") },
            "-hev" to event("hev", "-hev1") {
                press(R.string.hev_2, "-hev2")
                press(R.string.hev_av, "-hev2AV")
            },
            "-astpos" to event("astpos", "-astpos0.*", rare = true) {
                more(R.string.astpos_lon, "-astpos1(,.+)?")
                more(R.string.astpos_orb, "-astpos1,.+")
            },
            "-testaa" to event("testaa", "-testaa95", rare = true) {
                press("1996", "-testaa96")
                press("1997", "-testaa97")
            },
            "-h" to event("help", "-h", rare = true) {
                press(R.string.help_cmd, "-hcmd")
                press(R.string.help_plan, "-hplan")
                press(R.string.help_form, "-hform")
                press(R.string.help_date, "-hdate")
                press(R.string.help_examp, "-hexamp")
            },
            "-?" to on("-?", Card.Event) {
                press(R.string.help_cmd, "-hcmd")
                press(R.string.help_all, "-h")
            },
            // the options of the events
            "-total" to one("$T -solecl", Card.Event, R.string.ecl_total, "-total"),
            "-annular" to one("$T -solecl", Card.Event, R.string.ecl_annular, "-annular"),
            "-anntot" to one("$T -solecl", Card.Event, R.string.ecl_anntot, "-anntot"),
            "-partial" to one("$T -solecl", Card.Event, R.string.ecl_partial, "-partial"),
            "-penumbral" to one("$T -lunecl", Card.Event, R.string.ecl_penumbral, "-penumbral"),
            "-central" to one("$T -solecl -total", Card.Event, R.string.central, "-central"),
            "-noncentral" to one("$T -solecl -total", Card.Event, R.string.noncentral, "-noncentral"),
            "-local" to one("$T -solecl", Card.Event, R.string.ev_local, "-local"),
            "-how" to one("$T -lunecl", Card.Event, R.string.scope_how, "-how"),
            "-bwd" to one("$T -solecl", Card.Event, R.string.ev_backward, "-bwd"),
            "-norefrac" to one("$T -rise -p0 $G", Card.Event, R.string.rise_refraction, "-norefrac"),
            "-disccenter" to one("$T -rise -p0 $G", Card.Event, R.string.rise_center, "-disccenter"),
            "-discbottom" to one("$T -rise -p0 $G", Card.Event, R.string.rise_bottom, "-discbottom"),
            "-hindu" to one("$T -rise -p0 $G", Card.Event, R.string.rise_hindu, "-hindu"),
        )

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun options(): List<String> = ELEMENTS.keys.toList()
    }
}
