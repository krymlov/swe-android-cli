package org.swisseph

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.onLast
import org.swisseph.ui.BODY_LETTERS
import org.swisseph.ui.CliViewModel
import org.swisseph.data.CommandRow
import org.swisseph.data.RunRow
import androidx.lifecycle.SavedStateHandle
import org.swisseph.ui.ActivePreset
import androidx.lifecycle.ViewModelProvider
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasAnySibling
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.SemanticsMatcher
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import swisseph.R

/** The sections on a phone or a tablet: needs a window narrower than 840 dp or wider, both work. */
class CliUiTest {
    @get:Rule(order = 0)
    val shown = ShownPresetsRule()

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private fun text(id: Int) = rule.activity.getString(id)

    private val app get() = rule.activity.application as CliApplication

    /** stage 6: the database lives longer than a test; each test starts with nothing remembered */
    @Before
    fun forget() = runBlocking(Dispatchers.IO) { app.db.clearAllTables() }

    private fun isShown(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun shows(text: String) = rule.waitUntil(20_000) { isShown(text) }

    /**
     * For a button of a card while the command has the focus: its keyboard may rise between the scroll and the press,
     * and the button is then no longer where the press lands.
     */
    private fun pressUntil(button: SemanticsMatcher, done: () -> Boolean) {
        repeat(3) {
            rule.onNode(button).performScrollTo().performClick()
            try {
                return rule.waitUntil(3_000, done)
            } catch (_: ComposeTimeoutException) {
                // the press has missed: once more, the keyboard is up now
            }
        }
        throw AssertionError("three presses did nothing")
    }

    private fun type(line: String) {
        rule.onNodeWithText(text(R.string.section_builder)).performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("command").fetchSemanticsNodes().isNotEmpty() }
        write("command", line)
    }

    private val isTv get() = rule.activity.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    /** a real key, as a remote sends it */
    private fun press(code: Int) {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(code)
        rule.waitForIdle()
    }

    private fun focused(what: SemanticsMatcher) = rule.waitUntil(20_000) {
        rule.onAllNodes(isFocused() and what, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }

    /** stage 7: on a TV a field is read-only until OK; its keyboard hides the panel with "Run", so it is closed again */
    private fun write(tag: String, line: String) {
        val writable = hasTestTag(tag) and hasSetTextAction()
        if (isTv && rule.onAllNodes(writable).fetchSemanticsNodes().isEmpty()) {
            rule.onNodeWithTag(tag).requestFocus()
            press(KeyEvent.KEYCODE_DPAD_CENTER)
            rule.waitUntil(5_000) { rule.onAllNodes(writable).fetchSemanticsNodes().isNotEmpty() }
        }
        rule.onNodeWithTag(tag).performTextReplacement(line)
        // on a phone it rises some time after the text is in, moves the cards and takes the press meant for one of them
        Espresso.closeSoftKeyboard()
    }

    private fun effective() = rule.onAllNodesWithTag("effective").fetchSemanticsNodes()
        .map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString() }

    /** a press that has to change the line; pressed again only while the line is as it was, so "+1 day" is never two days */
    private fun pressForLine(button: SemanticsMatcher) {
        val before = effective()
        pressUntil(button) { effective() != before }
    }

    private fun run() {
        // the panel of the command is fixed; only the phone's pager is a scrolling parent (none on a TV)
        rule.onNodeWithTag("run").performClick()
    }

    @Test
    fun presetShowsItsOutput() {
        rule.onNodeWithTag("presets").performScrollToNode(hasText(text(R.string.preset_chart_now)))
        // the tropical tile on the left; the sidereal one on the right has a name of its own
        val title = text(R.string.preset_chart_now)
        rule.onAllNodesWithText(text(R.string.preset_chart_now_sidereal)).assertCountEquals(1)
        rule.onNodeWithText(title).performClick()
        shows("Mercury")
        rule.onAllNodesWithTag("summary").onFirst().assertTextContains("0", substring = true)
        rule.onNodeWithTag("output_preset").assertTextContains(title)
        // the history names the preset, and a run from there keeps the name
        val vm = ViewModelProvider(rule.activity)[CliViewModel::class.java]
        rule.waitUntil(5_000) { vm.history.value.firstOrNull()?.presetName == title }
        assertEquals(title, vm.presetOf(vm.history.value.first())?.name)
        // 22.12.2026 (author): what the command does is said in words, but not of a line edited by hand
        rule.onNodeWithTag("about").assertExists()
        val run = vm.history.value.first()
        val preset = vm.presetOf(run)
        rule.runOnUiThread { vm.run(run.line.replace("-fPZs", "-fPZ"), preset) }
        rule.waitUntil(30_000) { vm.output.value.let { it.running.isEmpty() && it.finished?.line?.contains("-fPZ ") == true } }
        rule.waitUntil(10_000) { rule.onAllNodesWithTag("about").fetchSemanticsNodes().isEmpty() }
        rule.onNodeWithTag("output_preset").assertTextContains(title)
    }

    /** 23.12.2026 (author): the system presets have a switch of their own in the menu, apart from the two zodiacs */
    @Test
    fun theSystemPresetsHaveASwitch() {
        val vm = ViewModelProvider(rule.activity)[CliViewModel::class.java]
        val check = text(R.string.preset_check_spica)
        fun flip(vararg names: Int) {
            rule.onNodeWithContentDescription(text(R.string.action_menu)).performClick()
            names.forEach { rule.onNodeWithText(text(it)).performClick() }
            Espresso.pressBack()
            rule.waitForIdle()
        }
        // a sidereal check stays without the zodiacs: only its own switch hides it
        flip(R.string.preset_toggle_tropical, R.string.preset_toggle_sidereal)
        rule.onAllNodesWithText(text(R.string.presets_sidereal)).assertCountEquals(0)
        rule.onNodeWithTag("presets").performScrollToNode(hasText(check))
        flip(R.string.preset_toggle_system)
        rule.onAllNodesWithText(check).assertCountEquals(0)
        flip(R.string.preset_toggle_system, R.string.preset_toggle_tropical, R.string.preset_toggle_sidereal)
        rule.onNodeWithTag("presets").performScrollToNode(hasText(check))
        rule.onNodeWithText(check).performClick()
        rule.waitUntil(30_000) { vm.output.value.finished?.line?.contains("-xfSpica") == true }
    }

    /** 23.12.2026 (author): the three switches outlive the app: a new start has no saved state, only the settings */
    @Test
    fun theSwitchesOfThePresetsOutliveTheApp() {
        val vm = ViewModelProvider(rule.activity)[CliViewModel::class.java]
        fun afterStart(): List<Boolean> {
            var shown = emptyList<Boolean>()
            rule.runOnUiThread { CliViewModel(rule.activity.application, SavedStateHandle()).let { shown = listOf(it.showTropicalPresets, it.showSiderealPresets, it.showSystemPresets) } }
            return shown
        }
        assertEquals(listOf(true, true, true), afterStart())
        val switches = listOf(vm::toggleShowTropicalPresets, vm::toggleShowSiderealPresets, vm::toggleShowSystemPresets)
        switches.forEachIndexed { i, toggle ->
            rule.runOnUiThread { toggle() }
            rule.waitUntil(5_000) { afterStart() == List(3) { it != i } }
            rule.runOnUiThread { toggle() }
            rule.waitUntil(5_000) { afterStart() == listOf(true, true, true) }
        }
    }

    /** 23.12.2026: the page may have been drawn yesterday; "now" is the moment of the press, to run and to edit */
    @Test
    fun aPresetIsMadeWhenItIsPressed() {
        val vm = ViewModelProvider(rule.activity)[CliViewModel::class.java]
        val title = text(R.string.preset_chart_now)
        rule.onNodeWithTag("presets").performScrollToNode(hasText(title))
        rule.runOnUiThread { vm.now = { ZonedDateTime.of(2031, 5, 7, 9, 4, 0, 0, ZoneOffset.UTC) } }
        rule.onNodeWithText(title).performClick()
        rule.waitUntil(30_000) { vm.output.value.finished?.line?.contains("-b7.5.2031 -ut9:04 ") == true }

        rule.onNodeWithText(text(R.string.section_presets)).performClick()
        rule.waitUntil(5_000) { isShown(title) }
        rule.runOnUiThread { vm.now = { ZonedDateTime.of(2031, 5, 8, 21, 40, 0, 0, ZoneOffset.UTC) } }
        rule.onNodeWithText(title).performTouchInput { longClick() }
        rule.waitUntil(5_000) { "-b8.5.2031 -ut21:40 " in vm.draft }
        assertEquals(vm.draft, vm.activePreset?.originalLine)
    }

    /** 22.12.2026 (author): "lines: 6077" above a dozen events — the page says how many are shown and why; without the filter it does not */
    @Test
    fun aFilteredTableSaysWhatIsHidden() {
        val title = text(R.string.preset_ascendants_today)
        rule.onNodeWithTag("presets").performScrollToNode(hasText(title))
        rule.onNodeWithText(title).performClick()
        val events = rule.activity.getString(R.string.output_events, 0).removeSuffix("0")
        val lagna = text(R.string.name_ascendant)
        fun summary() = rule.onAllNodes(hasTestTag("summary") and hasText(events, substring = true)).fetchSemanticsNodes().size
        rule.waitUntil(60_000) { summary() == 1 }
        shows(rule.activity.getString(R.string.changes_hidden, 0, lagna).substringBefore(" ("))
        rule.onNode(hasText(lagna) and hasClickAction()).performClick()
        rule.waitUntil(10_000) { summary() == 0 }
    }

    /** 21.12.2026 (author): a tile has no pencil; 26.12.2026: no "⋮" either: a long press opens the preset in the builder, under its name */
    @Test
    fun aLongPressEditsAPreset() {
        val title = text(R.string.preset_chart_now)
        rule.onNodeWithTag("presets").performScrollToNode(hasText(title))
        val dots = rule.activity.getString(R.string.act_more, "")
        rule.onAllNodesWithContentDescription(dots, substring = true).assertCountEquals(0)
        rule.onNodeWithText(title).performTouchInput { longClick() }
        val banner = rule.activity.getString(R.string.editing_preset_title, title)
        shows(banner)
        // a built-in preset is not deleted, and a line from elsewhere (history, output) is not saved over it
        rule.onAllNodesWithTag("delete_preset").assertCountEquals(0)
        val vm = ViewModelProvider(rule.activity)[CliViewModel::class.java]
        rule.runOnUiThread { vm.open("-b1.1.2027 -p0") }
        rule.waitUntil(5_000) { rule.onAllNodes(hasText(banner)).fetchSemanticsNodes().isEmpty() }
    }

    /** 26.12.2026 (author): a preset that comes with the app is put away in the builder; the menu shows it again, and there it can come back */
    @Test
    fun aBuiltInPresetIsPutAwayAndComesBack() {
        val vm = ViewModelProvider(rule.activity)[CliViewModel::class.java]
        val title = text(R.string.preset_chart_now)
        fun open() {
            rule.onNodeWithTag("presets").performScrollToNode(hasText(title))
            rule.onNodeWithText(title).performTouchInput { longClick() }
            rule.waitUntil(5_000) { rule.onAllNodesWithTag("hide_preset").fetchSemanticsNodes().isNotEmpty() }
        }
        fun hideOrShow(after: Set<String>, says: Int) {
            pressUntil(hasTestTag("hide_preset")) { vm.hiddenPresets == after }
            rule.onNodeWithTag("hide_preset").assertTextContains(text(says))
            rule.onNodeWithText(text(R.string.section_presets)).performClick()
            rule.waitForIdle()
        }
        fun tiles() = rule.onAllNodes(hasText(title) and hasClickAction() and hasAnyAncestor(hasTestTag("presets"))).fetchSemanticsNodes().size
        open()
        hideOrShow(setOf("chart_now"), R.string.act_unhide)
        rule.onNodeWithTag("presets").performScrollToIndex(0)
        // its neighbours have stayed
        shows(text(R.string.preset_chart_now_sidereal))
        assertEquals(0, tiles())
        // kept: a new start does not bring it back
        rule.waitUntil(5_000) { runBlocking { app.settings.shownPresets.first().away == setOf("chart_now") } }

        rule.onNodeWithContentDescription(text(R.string.action_menu)).performClick()
        rule.onNodeWithText(text(R.string.preset_toggle_hidden)).performClick()
        Espresso.pressBack()
        rule.onNodeWithTag("presets").performScrollToNode(hasText(title))
        rule.onNodeWithText(title).assertTextContains(text(R.string.preset_hidden), substring = true)
        open()
        hideOrShow(emptySet(), R.string.act_hide)
        rule.onNodeWithTag("presets").performScrollToNode(hasText(title))
        rule.onAllNodesWithText(text(R.string.preset_hidden), substring = true).assertCountEquals(0)
    }

    /** 26.12.2026: what the "⋮" of a tile of the user's own had is in the banner of the builder */
    @Test
    fun theBannerHasTheActionsOfATile() {
        val vm = ViewModelProvider(rule.activity)[CliViewModel::class.java]
        runBlocking(Dispatchers.IO) { listOf("Tile A", "Tile B").forEachIndexed { i, name -> app.memory.insert(CommandRow(name = name, line = "-b1.1.2027 -p$i", position = i)) } }
        shows("Tile B")
        rule.onNodeWithText("Tile B").performTouchInput { longClick() }
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("preset_banner").fetchSemanticsNodes().isNotEmpty() }
        rule.onAllNodesWithTag("hide_preset").assertCountEquals(0)
        fun act(name: String, what: Int) {
            rule.onNodeWithContentDescription(rule.activity.getString(R.string.act_more, name)).performClick()
            rule.onNodeWithText(text(what)).performClick()
        }
        act("Tile B", R.string.act_earlier)
        rule.waitUntil(5_000) { vm.commands.value.map { it.name } == listOf("Tile B", "Tile A") }
        act("Tile B", R.string.act_rename)
        write("value", "Tile C")
        rule.onNodeWithText(text(R.string.dialog_ok)).performClick()
        rule.waitUntil(5_000) { vm.commands.value.map { it.name } == listOf("Tile C", "Tile A") }
        rule.onNodeWithText(rule.activity.getString(R.string.editing_preset_title, "Tile C")).assertExists()
        act("Tile C", R.string.act_pin)
        rule.waitUntil(5_000) { vm.commands.value.first().pinned }
    }

    /** 26.12.2026 (author): the language is chosen in the menu; the place of the presets stays that of the device */
    @Test
    fun theLanguageIsChosenInTheMenu() {
        fun vm() = ViewModelProvider(rule.activity)[CliViewModel::class.java]
        val before = AppLanguage.chosen(rule.activity)
        val place = AppLanguage.ofDevice(app)
        fun choose(tag: String) {
            rule.onNodeWithContentDescription(text(R.string.action_menu)).performClick()
            rule.onNodeWithText(text(R.string.language)).performClick()
            rule.onNodeWithTag("language_$tag").performScrollTo().performClick()
        }
        try {
            for ((tag, presets, now) in listOf(Triple("de", "Tropisch", "de"), Triple("uk", "Тропічні", "uk"))) {
                choose(tag)
                shows(presets)
                assertEquals(now, AppLanguage.chosen(rule.activity))
                // the texts the app takes itself, for the history and the messages
                rule.waitUntil(5_000) { app.getString(R.string.presets_tropical) == presets }
                assertEquals(now, java.util.Locale.getDefault().language)
                if (before == null) assertEquals(place, AppLanguage.ofDevice(app))
            }
            choose("system")
            rule.waitUntil(20_000) { AppLanguage.chosen(rule.activity) == null }
            shows(vm().let { text(R.string.presets_tropical) })
            assertEquals(place.language, java.util.Locale.getDefault().language)
        } finally {
            rule.runOnUiThread { if (AppLanguage.chosen(rule.activity) != before) AppLanguage.choose(rule.activity, before) }
        }
    }

    /** 26.12.2026 (author): a run of the history is its name and its line; "Edit" is in its "⋮", there is no pencil and no time or status */
    @Test
    fun aRunOfTheHistoryIsEditedFromItsMenu() {
        val line = "-b1.1.2027 -p0"
        runBlocking(Dispatchers.IO) { app.memory.insert(RunRow(line = line, at = 1, millis = 17, exitCode = 0)) }
        rule.onNodeWithText(text(R.string.section_history)).performClick()
        shows(line)
        rule.onAllNodesWithText("17 ms", substring = true).assertCountEquals(0)
        rule.onAllNodesWithContentDescription(text(R.string.action_edit), substring = true).assertCountEquals(0)
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.act_more, line)).performClick()
        rule.onNodeWithText(text(R.string.action_edit)).performClick()
        effectiveShows(line)
    }

    private fun effectiveShows(text: String) = try {
        rule.waitUntil(5_000) {
            rule.onAllNodes(hasTestTag("effective") and hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    } catch (e: Throwable) {
        val shown = rule.onAllNodesWithTag("effective").fetchSemanticsNodes()
            .map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString() }
        throw AssertionError("the line does not show \"$text\": $shown", e)
    }

    /**
     * Clicks the header until the card says it is open: the files load beside the test and may move the cards
     * between the scroll and the click, so one click can land on the gap or on another card.
     */
    private fun openCard(title: Int) {
        val header = hasText(text(title)) and hasClickAction()
        repeat(3) {
            if (rule.onAllNodes(header and hasStateDescription(text(R.string.state_open))).fetchSemanticsNodes().isNotEmpty()) return
            rule.onNode(header).performScrollTo().performClick()
            rule.waitForIdle()
        }
        rule.onNode(header and hasStateDescription(text(R.string.state_open))).assertExists()
    }

    @Test
    fun theChosenEphemerisIsInTheCommandUnlessTyped() {
        type("-b1.1.2000 -p0")
        openCard(R.string.card_ephemeris)
        rule.onNodeWithTag("engine_Moshier").performScrollTo().performClick()
        effectiveShows("swetest -emos -b1.1.2000 -p0")
        write("command", "-b1.1.2000 -p0 -eswe")
        rule.onNodeWithTag("effective").assertTextContains("swetest -b1.1.2000 -p0 -eswe")
        // the choice on the screen takes the place of the command's own option
        rule.onNodeWithTag("engine_Swiss").performScrollTo().performClick()
        effectiveShows("swetest -eswe -b1.1.2000 -p0")
    }

    /** stage 4: positions and tables without typing */
    @Test
    fun theCardsWriteTheLine() {
        type("-b1.1.2000 -ut12 -p0")
        openCard(R.string.card_moment)
        pressForLine(hasContentDescription(rule.activity.getString(R.string.value_more, text(R.string.moment_day))))
        effectiveShows("-b2.1.2000 -ut12:00 -p0")
        openCard(R.string.card_bodies)
        pressForLine(hasText(rule.activity.resources.getStringArray(R.array.body_names)[1]))
        effectiveShows("-p01")
        openCard(R.string.card_steps)
        pressForLine(hasText("10"))
        effectiveShows("-n10")
        openCard(R.string.card_columns)
        pressForLine(hasText(text(R.string.cols_csv)))
        effectiveShows("-fTPlbrs")
        effectiveShows("-g,")
        effectiveShows("-head")
        // 26.12.2026 (author): nothing is written while all is well, a screen reader still says it
        rule.onNodeWithTag("status").assertTextEquals("")
        rule.onNodeWithTag("status").assertContentDescriptionEquals(text(R.string.panel_ready))
    }

    /** 24.12.2026: the cursor stays in the command after typing; a chip far below must not send the page back up to it */
    @Test
    fun aChipKeepsThePageWhereItIs() {
        type("-b1.1.2000 -ut12 -p4 -fPl")
        openCard(R.string.card_columns)
        val chip = hasText(rule.activity.resources.getStringArray(R.array.column_names).last()) and hasClickAction()
        // on a TV the field is left with the first press of the remote; here the finger leaves the focus in it
        if (!isTv) rule.onNodeWithTag("command").assertIsFocused()
        val page = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasAnyDescendant(chip)
        fun scrolled(): Float {
            rule.waitForIdle()
            return rule.onNode(page).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        }
        rule.onNode(chip).performScrollTo()
        val before = scrolled()
        assertTrue("the chip is below the first screen: $before", before > 0)
        pressForLine(chip)
        effectiveShows("-fPlV")
        assertEquals(before, scrolled())
        rule.onNodeWithTag("command").assertIsNotFocused()
        // typing goes on as before
        write("command", "-b1.1.2000 -ut12 -p4 -fPV")
        effectiveShows("-fPV")
    }

    /** stage 5: another task keeps the date; its options are chips; "Back" returns the line before */
    @Test
    fun theTaskCardSwitchesAndGoesBack() {
        type("-b1.1.2027 -p0 -n7 -geopos30.52,50.45,180")
        openCard(R.string.card_task)
        pressForLine(hasTestTag("task_rise"))
        effectiveShows("-b1.1.2027 -rise -p0 -n7 -geopos30.52,50.45,180")
        openCard(R.string.card_event)
        pressForLine(hasText(text(R.string.rise_hindu)))
        effectiveShows("-rise -p0 -hindu")
        openCard(R.string.card_task)
        pressForLine(hasTestTag("task_solecl"))
        effectiveShows("-b1.1.2027 -solecl -n7")
        pressForLine(hasText(text(R.string.task_back)))
        effectiveShows("-rise -p0 -hindu -n7 -geopos30.52,50.45,180")
    }

    /** 23.12.2026: the local time of an eclipse of the whole Earth brings the card of the place; the separator is offered too */
    @Test
    fun anEclipseIsGivenInLocalTime() {
        type("-b1.1.2027 -ut12 -solecl")
        openCard(R.string.card_moment)
        pressForLine(hasText("LMT"))
        effectiveShows("-b1.1.2027 -lmt12 -solecl -geopos")
        openCard(R.string.card_layout)
        pressForLine(hasText("|"))
        effectiveShows("-g|")
        type("-b1.1.2027 -lmt12 -solecl -geopos30.5,50.45,180 -g|")
        run()
        // 15:59:38 UT and two hours and two minutes
        shows("annular solar| 6.02.2027|  18: 1:38.4|")
    }

    /** 24.12.2026: the local time of -ay brings its place, and the card to change it; with UT both go */
    @Test
    fun anAyanamsaIsGivenInLocalTime() {
        type("-b1.1.2000 -ut12 -ay1")
        openCard(R.string.card_moment)
        pressForLine(hasText("LMT"))
        effectiveShows("-b1.1.2000 -lmt12 -geopos")
        openCard(R.string.card_place)
        type("-b1.1.2000 -lmt12 -geopos30,50,0 -ay1")
        run()
        shows("UT:  2451544.916666667")
        type("-b1.1.2000 -ut12 -geopos30,50,0 -ay1")
        rule.onNodeWithText(text(R.string.card_place)).assertDoesNotExist()
    }

    /** 24.12.2026: the zodiac of -ay goes with its ayanamsa, and the observer is there for an ayanamsa of a star only */
    @Test
    fun anAyanamsaKeepsItsZodiac() {
        type("-b1.1.2000 -ut12 -ay1 -sidt05")
        openCard(R.string.card_event)
        pressForLine(hasText("True Citra"))
        effectiveShows("-ay27 -sidt027")
        openCard(R.string.card_observer)
        pressForLine(hasText(text(R.string.obs_helio)))
        effectiveShows("-hel")
        rule.onNodeWithText(text(R.string.obs_planet)).assertDoesNotExist()
        openCard(R.string.card_zodiac)
        pressForLine(hasText(text(R.string.zod_tropical)))
        rule.onNodeWithText(text(R.string.card_zodiac)).assertDoesNotExist()
        type("-b1.1.2000 -ut12 -ay1 -sidudef2451545,25")
        run()
        shows("24°59'46.0686")
    }

    /** 24.12.2026: the line of the position of -orbel has its columns, its second body and its observer */
    @Test
    fun theElementsOfAnOrbitHaveColumnsAndASecondBody() {
        type("-b1.1.2000 -ut12 -p4 -d3 -orbel -fPl")
        openCard(R.string.card_bodies)
        rule.onNodeWithText(text(R.string.relation_D)).performScrollTo().performClick()
        effectiveShows("-D3")
        openCard(R.string.card_observer)
        pressForLine(hasText(text(R.string.obs_topo)))
        effectiveShows("-topo")
        openCard(R.string.card_place)
        type("-b1.1.2000 -ut12 -p4 -d0 -orbel")
        run()
        shows("Mar-Sun")
    }

    /** 23.12.2026: Chiron as the second body, Hades from the list of all; for -dh a body that has a heliocentric place */
    @Test
    fun theSecondBodyIsAnyBody() {
        type("-b1.1.2027 -p4 -d0 -head -fPl")
        openCard(R.string.card_bodies)
        val names = rule.activity.resources.getStringArray(R.array.body_names)
        rule.onAllNodes(hasText(names[BODY_LETTERS.indexOf('D')]) and hasClickAction()).onLast().performScrollTo().performClick()
        effectiveShows("-dD")
        rule.onNodeWithText(text(R.string.bodies_all)).performScrollTo().performClick()
        val hades = hasText("K  " + names[BODY_LETTERS.indexOf('K')])
        rule.onAllNodes(hasScrollToNodeAction()).onLast().performScrollToNode(hades)
        rule.onNode(hades).performClick()
        effectiveShows("-dK")
        rule.onNodeWithText(text(R.string.relation_dh)).performScrollTo().performClick()
        effectiveShows("-dhK")
        type("-b1.1.2027 -p4 -d0 -head -fPl")
        openCard(R.string.card_bodies)
        rule.onNodeWithText(text(R.string.relation_dh)).performScrollTo().performClick()
        effectiveShows("-dh4")
    }

    /** 23.12.2026: the digit after -hsyX; a system that does not know it drops it */
    @Test
    fun theMethodOfTheHousePositionIsChosen() {
        val methods = rule.activity.resources.getStringArray(R.array.house_methods)
        fun method(i: Int) = hasText(methods[i]) and hasClickAction()
        fun system(c: Char) = hasText("($c)", substring = true) and hasClickAction() and hasAnySibling(hasText("(K)", substring = true))
        type("-b1.1.2027 -ut12 -p1 -geopos30.52,50.45,180 -fPj -head -hsyG")
        openCard(R.string.card_houses)
        pressForLine(method(2))
        effectiveShows("-hsyG2")
        run()
        shows("21.8523909")
        type("-b1.1.2027 -ut12 -p1 -geopos30.52,50.45,180 -fPj -head -hsyG2")
        openCard(R.string.card_houses)
        pressForLine(system('P'))
        effectiveShows("-hsyP")
        rule.onNode(method(2)).assertDoesNotExist()
        pressForLine(method(1))
        effectiveShows("-hsyP1")
        pressForLine(system('W'))
        effectiveShows("-hsyW")
        rule.onNode(method(1)).assertDoesNotExist()
    }

    /** 23.12.2026: a node and an apogee rise and pass the meridian; another task that cannot have them takes a planet */
    @Test
    fun aNodeIsTheTargetOfARise() {
        val names = rule.activity.resources.getStringArray(R.array.body_names)
        fun name(c: Char) = hasText(names[BODY_LETTERS.indexOf(c)]) and hasClickAction()
        type("-b1.1.2027 -ut0 -rise -p0 -geopos30,50,0")
        openCard(R.string.card_event)
        rule.onNode(name('c')).assertDoesNotExist()
        pressForLine(name('A'))
        effectiveShows("-rise -pA")
        pressForLine(name('t'))
        effectiveShows("-rise -pt")
        openCard(R.string.card_task)
        pressForLine(hasTestTag("task_metr"))
        effectiveShows("-metr -pt")
        run()
        shows("itransit  1.01.2027")
        type("-b1.1.2027 -ut0 -metr -pt -geopos30,50,0")
        openCard(R.string.card_task)
        pressForLine(hasTestTag("task_occult"))
        effectiveShows("-occult -p3")
        // Chiron can be hidden by the Moon, but swetest finds no heliacal rising of it, nor of Pluto
        openCard(R.string.card_event)
        pressForLine(name('D'))
        effectiveShows("-occult -pD")
        openCard(R.string.card_task)
        pressForLine(hasTestTag("task_hev"))
        effectiveShows("-hev0 -p3")
        openCard(R.string.card_event)
        rule.onNode(name('5')).assertExists()
        rule.onNode(name('D')).assertDoesNotExist()
        rule.onNode(name('9')).assertDoesNotExist()
    }

    /** 23.12.2026: swetest ignores an orb wider than 1 degree, so the card does not give one */
    @Test
    fun theOrbOfTheAsteroidsEndsAtOneDegree() {
        type("-b1.1.2027 -astpos30,0.9")
        openCard(R.string.card_event)
        val more = hasContentDescription(rule.activity.getString(R.string.value_more, text(R.string.astpos_orb)))
        pressForLine(more)
        effectiveShows("-astpos30,1")
        rule.onNode(more).performScrollTo().performClick()
        rule.waitForIdle()
        effectiveShows("-astpos30,1")
        rule.onNode(hasContentDescription(rule.activity.getString(R.string.value_change, text(R.string.astpos_orb)), substring = true)).performScrollTo().performClick()
        write("value", "1.5")
        rule.onNodeWithText(text(R.string.dialog_ok)).performClick()
        shows(text(R.string.dialog_bad))
        write("value", "0,25")
        rule.onNodeWithText(text(R.string.dialog_ok)).performClick()
        effectiveShows("-astpos30,0.25")
    }

    /** an error does not run: Run opens the card that can settle it */
    @Test
    fun runOnAnErrorOpensItsCard() {
        type("-b1.1.2000 -p")
        rule.onNodeWithTag("status").assertTextContains(text(R.string.note_NoBodies), substring = true)
        run()
        rule.waitUntil(5_000) { rule.onAllNodes(hasText(text(R.string.set_d))).fetchSemanticsNodes().isNotEmpty() }
    }

    /** 23.12.2026: a run cannot be stopped: too many events are warned of before it */
    @Test
    fun tooManyEventsAreWarnedOf() {
        type("-b1.1.2000 -solecl -n50000")
        openCard(R.string.card_steps)
        shows(rule.activity.getString(R.string.note_ManyEvents, "50000"))
    }

    /** "Run as written" goes past the rules, but not with a day that kills the process */
    @Test
    fun aWildDayIsNotRunEvenAsWritten() {
        type("-bj1e300 -pt -emos")
        rule.onNodeWithText(text(R.string.text_run_anyway)).performScrollTo().performClick()
        shows(rule.activity.getString(R.string.note_BadDate, "JD 1.0E300"))
    }

    /** stage 6: a place is typed once; after a run it is a chip of the card */
    @Test
    fun aPlaceOfARunComesBackAsAChip() {
        type("-b1.1.2027 -ut12 -p0 -geopos30.52,50.45,180")
        run()
        rule.waitUntil(20_000) { runBlocking { app.memory.places().first().isNotEmpty() && app.memory.moments().first().isNotEmpty() } }
        type("-b1.1.2000 -p0")
        openCard(R.string.card_place)
        rule.onNodeWithText("30.52°E 50.45°N 180 m").performScrollTo().performClick()
        effectiveShows("-b1.1.2000 -p0 -geopos30.52,50.45,180")
        openCard(R.string.card_moment)
        rule.onNodeWithText("-b1.1.2027 -ut12").performScrollTo().performClick()
        effectiveShows("-b1.1.2027 -ut12 -p0 -geopos30.52,50.45,180")
    }

    /** stage 6: the line becomes a tile of the user's own */
    @Test
    fun aSavedLineIsATile() {
        type("-b1.1.2027 -p0")
        rule.onNodeWithTag("save_preset").performScrollTo().performClick()
        write("value", "My Sun")
        rule.onNodeWithText(text(R.string.dialog_ok)).performClick()
        // the user's own preset can be deleted
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("delete_preset").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(text(R.string.section_presets)).performClick()
        shows("My Sun")
        rule.onNodeWithText(text(R.string.presets_mine)).assertExists()
    }

    /** 23.12.2026: two tiles may have one name; what is saved from the history goes into the one that ran */
    @Test
    fun aRunKnowsItsPresetAmongTwoOfTheSameName() {
        val vm = ViewModelProvider(rule.activity)[CliViewModel::class.java]
        fun lines() = runBlocking(Dispatchers.IO) { app.memory.commands().first().map { it.line } }
        val second = runBlocking(Dispatchers.IO) {
            app.memory.insert(CommandRow(name = "Twin", line = "-b1.1.2027 -p0", position = 0))
            app.memory.insert(CommandRow(name = "Twin", line = "-b1.1.2027 -p1", position = 1))
        }
        rule.waitUntil(5_000) { vm.commands.value.size == 2 }
        rule.runOnUiThread { vm.run("-b1.1.2027 -p1", ActivePreset(second, "Twin", "-b1.1.2027 -p1")) }
        rule.waitUntil(30_000) { vm.history.value.isNotEmpty() }
        val run = vm.history.value.first()
        assertEquals(second, run.presetId)
        rule.runOnUiThread { vm.open(run.line, vm.presetOf(run)); vm.saveActivePreset("-b1.1.2027 -p2") }
        rule.waitUntil(5_000) { "-b1.1.2027 -p2" in lines() }
        assertEquals(listOf("-b1.1.2027 -p0", "-b1.1.2027 -p2"), lines())

        // a run of the version before has only the name: neither of the two is written over
        val old = RunRow(line = "-b1.1.2027 -p1", at = 1, millis = 1, exitCode = 0, presetName = "Twin")
        rule.runOnUiThread { assertEquals(null, vm.presetOf(old)?.id); vm.open(old.line, vm.presetOf(old)); vm.saveActivePreset("-b1.1.2027 -p3") }
        rule.waitUntil(5_000) { lines().size == 3 }
        assertEquals(listOf("-b1.1.2027 -p0", "-b1.1.2027 -p2", "-b1.1.2027 -p3"), lines())
    }

    /** 23.12.2026: a built-in preset is known by its key: the name in the history may be in another language */
    @Test
    fun aRunKnowsItsBuiltInPresetInAnyLanguage() {
        val vm = ViewModelProvider(rule.activity)[CliViewModel::class.java]
        val title = text(R.string.preset_chart_now)
        rule.runOnUiThread {
            val line = vm.presetsForNow().first { it.preset.key == "chart_now" }.line
            val run = RunRow(line = line, at = 1, millis = 1, exitCode = 0, presetName = "名前", presetKey = "chart_now")
            assertEquals(title, vm.titleOf(run))
            assertEquals(ActivePreset(null, title, line, null, "chart_now"), vm.presetOf(run))
            // a run of the version before: by the name, while the line is what the preset makes
            assertEquals("chart_now", vm.presetOf(run.copy(presetName = title, presetKey = null))?.key)
            // the user's own of the same name stays the user's own, and still opens with "only the changes" of the built-in one
            val month = vm.presetsForNow().first { it.preset.key == "moon_signs_month" }
            val own = vm.presetOf(RunRow(line = month.line, at = 1, millis = 1, exitCode = 0, presetName = text(R.string.preset_moon_signs_month), presetId = 77))
            assertEquals(Triple(77L, null, month.preset.change), Triple(own?.id, own?.key, own?.change))
        }
    }

    /** 23.12.2026: a phone without space: what was not kept is said, the app goes on. SQLite itself refuses to grow the file */
    @Test
    fun aFullStorageIsToldAndDoesNotStopTheApp() {
        val vm = ViewModelProvider(rule.activity)[CliViewModel::class.java]
        fun pages(max: Long) = runBlocking(Dispatchers.IO) {
            // in a transaction: the pragma belongs to one connection, the one that writes
            app.db.runInTransaction { app.db.openHelper.writableDatabase.query("PRAGMA max_page_count = $max").use { it.moveToFirst() } }
        }
        rule.waitUntil(20_000) { vm.commands.value.isEmpty() }
        pages(1)
        try {
            rule.runOnUiThread { vm.save("Big", "-b1.1.2027 " + "x".repeat(1_000_000)) }
            rule.waitUntil(10_000) { rule.onAllNodesWithTag("storage_problem").fetchSemanticsNodes().isNotEmpty() }
            assertEquals(null, vm.activePreset)
            rule.onNodeWithText(text(R.string.dialog_ok)).performClick()
            rule.waitUntil(5_000) { rule.onAllNodesWithTag("storage_problem").fetchSemanticsNodes().isEmpty() }
        } finally {
            pages(1_073_741_823)
        }
        // there is space again: the same database takes a tile
        rule.runOnUiThread { vm.save("Small", "-b1.1.2027 -p0") }
        shows("Small")
    }

    /** stage 6: by touch a tile of the user's own is dragged by its handle onto the place of another; one write keeps the order */
    @Test
    fun aTileIsDraggedByItsHandle() {
        assumeTrue(!isTv)
        val ids = runBlocking(Dispatchers.IO) {
            listOf("Tile A", "Tile B", "Tile C").mapIndexed { i, name ->
                app.memory.insert(CommandRow(name = name, line = "-b1.1.2027 -p$i", position = i))
            }
        }
        shows("Tile C")
        fun centre(id: Long) = rule.onNodeWithTag("drag_$id").fetchSemanticsNode().boundsInRoot.center
        val by = centre(ids[0]) - centre(ids[2])
        rule.onNodeWithTag("drag_${ids[2]}").performTouchInput {
            down(center)
            // in steps, as a finger: the grid places the tiles anew while it moves
            repeat(20) { moveBy(by / 20f); advanceEventTime(16) }
            up()
        }
        rule.waitUntil(5_000) { runBlocking { app.memory.commands().first().map { it.id } == listOf(ids[2], ids[0], ids[1]) } }
        // a tap on the handle is no drag and runs nothing
        rule.onNodeWithTag("drag_${ids[1]}").performClick()
        rule.waitForIdle()
        SystemClock.sleep(500)
        assertTrue(runBlocking { app.memory.runs().first().isEmpty() })
    }

    /** the main thread keeps answering while swetest works for seconds */
    @Test
    fun aLongCommandDoesNotBlockTheScreen() {
        type("-b1.1.1900 -hev -p2 -geopos8.55,47.38,400 -n60")
        val worst = AtomicLong()
        val probes = AtomicInteger()
        val main = Handler(Looper.getMainLooper())
        // asks from outside and with pauses: a message always waiting would never let Espresso go on
        val watch = thread {
            try {
                while (true) {
                    val asked = SystemClock.uptimeMillis()
                    val answered = CountDownLatch(1)
                    main.postAtFrontOfQueue { answered.countDown() }
                    answered.await()
                    worst.accumulateAndGet(SystemClock.uptimeMillis() - asked, ::maxOf)
                    probes.incrementAndGet()
                    Thread.sleep(50)
                }
            } catch (_: InterruptedException) {
            }
        }
        run()
        rule.waitUntil(60_000) { rule.onAllNodesWithTag("summary").fetchSemanticsNodes().isNotEmpty() }
        watch.interrupt()
        watch.join()
        val summary = rule.onAllNodesWithTag("summary").onFirst().fetchSemanticsNode().config[SemanticsProperties.Text]
        Log.i("CliUiTest", "longest wait for the main thread: $worst ms, $probes probes, $summary")
        assertTrue("too short a command to tell: $probes probes", probes.get() > 20)
        assertTrue("the main thread was busy for $worst ms", worst.get() < 1_000)
    }

    @Test
    fun theMenuOpensFilesAndHelp() {
        val menu = text(R.string.action_menu)
        rule.onNodeWithContentDescription(menu).performClick()
        rule.onNodeWithText(text(R.string.screen_files)).performClick()
        // stage 7: on a TV (540 dp high) the file is below the fold, and a lazy list does not compose it
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("files").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("files").performScrollToNode(hasText("sepl_18.se1"))
        shows("sepl_18.se1")
        rule.onNodeWithContentDescription(menu).performClick()
        rule.onNodeWithText(text(R.string.screen_help)).performClick()
        shows("Swetest computes")
        rule.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        rule.onNodeWithText(text(R.string.section_builder)).assertExists()
    }

    private fun openFiles() {
        rule.onNodeWithContentDescription(text(R.string.action_menu)).performClick()
        rule.onNodeWithText(text(R.string.screen_files)).performClick()
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("files").fetchSemanticsNodes().isNotEmpty() }
    }

    /** stage 8: a press on the catalogue says what would be downloaded and from where, and downloads nothing yet */
    @Test
    fun theCatalogueAsksBeforeADownload() {
        openFiles()
        rule.onNodeWithTag("files").performScrollToNode(hasText("1200–1799"))
        rule.onNodeWithText("1200–1799").performClick()
        shows("sepl_12.se1")
        shows("github.com/aloistr/swisseph/tree/master/ephe")
        rule.onNodeWithText(text(R.string.dialog_cancel)).performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("download").fetchSemanticsNodes().isEmpty() }
        assertTrue(runBlocking { app.downloads.flow.first().active.isEmpty() })
    }

    /** stage 8: the card names the years it has no files for, and Moshier is one press away */
    @Test
    fun aYearWithoutFilesOffersThem() {
        type("-b1.1.1700 -p0")
        shows(rule.activity.getString(R.string.note_MissingYears, "1200–1799"))
        pressUntil(hasTestTag("offer")) { isShown("sepl_12.se1") }
        rule.onNodeWithText(text(R.string.dialog_cancel)).performClick()
        pressUntil(hasText(text(R.string.download_moshier))) { rule.onAllNodesWithTag("offer").fetchSemanticsNodes().isEmpty() }
        effectiveShows("-emos")
        rule.onAllNodesWithTag("offer").assertCountEquals(0)
    }

    /** 23.12.2026: Moshier is no way out for an asteroid, and one download brings both files */
    @Test
    fun anAsteroidWithoutItsFileIsNotLeftToMoshier() {
        type("-b1.1.1700 -pD")
        shows(rule.activity.getString(R.string.note_AsteroidFile, "seas_12.se1"))
        rule.onAllNodesWithText(text(R.string.download_moshier)).assertCountEquals(0)
        pressUntil(hasTestTag("offer")) { isShown("seas_12.se1") && isShown("sepl_12.se1") }
        rule.onNodeWithText(text(R.string.dialog_cancel)).performClick()
        type("-b1.1.1700 -pD -emos")
        shows(rule.activity.getString(R.string.note_AsteroidFile, "seas_12.se1"))
    }

    /** stage 8: JPL without its file offers DE440 */
    @Test
    fun jplOffersDe440() {
        type("-b1.1.2000 -p0 -ejpl")
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("offer").fetchSemanticsNodes().isNotEmpty() }
        pressUntil(hasTestTag("offer")) { isShown("de440.eph") }
        shows("ssd.jpl.nasa.gov")
    }

    /** stage 8: what the user has added can be deleted, after a question */
    @Test
    fun anAddedFileIsDeleted() {
        val file = app.ephe.dir.resolve("seas_99.se1")
        file.writeText("not a real file")
        openFiles()
        rule.onNodeWithTag("files").performScrollToNode(hasText(file.name))
        rule.onNodeWithText(file.name).performClick()
        rule.onNodeWithText(text(R.string.file_delete)).performClick()
        rule.waitUntil(5_000) { !file.exists() }
    }

    /** stage 7: the focus of a remote goes on where a press has sent it, and a field neither traps it nor opens a keyboard */
    @Test
    fun aRemoteIsNeverLostNorTrapped() {
        assumeTrue("needs a TV", isTv)
        // in touch mode the first press would only end that mode
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        rule.waitForIdle()
        rule.onNodeWithTag("presets").performScrollToNode(hasText(text(R.string.preset_ayanamsa_today)))
        rule.onNodeWithText(text(R.string.preset_ayanamsa_today)).requestFocus()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        focused(hasAnyDescendant(hasTestTag("lines")))

        rule.onNodeWithText(text(R.string.section_builder)).performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("command").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("command").requestFocus()
        rule.onAllNodes(hasTestTag("command") and hasSetTextAction()).assertCountEquals(0)

        rule.onNodeWithTag("save_preset").performScrollTo().requestFocus()
        press(KeyEvent.KEYCODE_DPAD_CENTER)
        focused(hasTestTag("value"))
        press(KeyEvent.KEYCODE_DPAD_DOWN)
        rule.onNodeWithTag("value").assertIsNotFocused()
    }
}
