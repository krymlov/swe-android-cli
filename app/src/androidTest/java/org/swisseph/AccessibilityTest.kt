package org.swisseph

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.lifecycle.ViewModelProvider
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.checks.TextContrastCheck
import com.google.android.apps.common.testing.accessibility.framework.checks.TouchTargetSizeCheck
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityValidator
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.swisseph.builder.Card
import org.swisseph.builder.Cards
import org.swisseph.builder.Parser
import org.swisseph.ui.ActivePreset
import org.swisseph.ui.CliViewModel
import swisseph.R

/**
 * Stage 9: every page goes through the Accessibility Test Framework (names, touch targets, contrast, clickable text),
 * the engine of Google's Accessibility Scanner. All findings are collected and reported at once.
 */
class AccessibilityTest {
    @get:Rule(order = 0)
    val shown = ShownPresetsRule(ShownPresetsRule.ALL.copy(hidden = true, away = setOf("chart_now")))

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val found = sortedSetOf<String>()
    private var page = ""
    private var barsBottom = 0

    private fun text(id: Int) = rule.activity.getString(id)
    private val vm get() = ViewModelProvider(rule.activity)[CliViewModel::class.java]

    @Before
    fun prepare() {
        runBlocking(Dispatchers.IO) { (rule.activity.application as CliApplication).db.clearAllTables() }
        rule.enableAccessibilityChecks(
            AccessibilityValidator().setThrowExceptionFor(null).setCaptureScreenshots(true).addCheckListener { _, results ->
                results.filter {
                    val b = it.element?.boundsInScreen
                    // what is scrolled under the bars reaches 24 dp over them in the arithmetic of Compose; the bars are measured on a page not scrolled
                    val covered = page !in UNSCROLLED && it.sourceCheckClass == TouchTargetSizeCheck::class.java && b != null && b.bottom <= barsBottom
                    // 48 dp may lose one pixel to rounding: 83 px of 84 at 280 dpi with the font 1.3 (a TextButton on a real tablet)
                    val rounded = it.sourceCheckClass == TouchTargetSizeCheck::class.java && b != null && minOf(b.width, b.height) >= 48 * rule.density.density - 1
                    // of a text cut by the scroll only an edge of the letters is measured, and below 320 dpi a stroke is one blurred pixel:
                    // the colours themselves are checked by tools/contrast.py
                    val blurred = it.sourceCheckClass == TextContrastCheck::class.java &&
                        (rule.density.density < 2f || "only partially visible" in it.getMessage(Locale.ENGLISH).toString())
                    !covered && !rounded && !blurred && (it.type == AccessibilityCheckResultType.ERROR || it.type == AccessibilityCheckResultType.WARNING)
                }.forEach {
                    found += "$page: ${it.type} ${it.sourceCheckClass.simpleName}: ${it.getMessage(Locale.ENGLISH)} | " +
                        "${it.element?.text ?: it.element?.contentDescription} ${it.element?.boundsInScreen}"
                }
            },
        )
    }

    private fun check(name: String) {
        page = name
        rule.waitForIdle()
        val tabs = rule.onAllNodesWithTag("tabs").fetchSemanticsNodes().maxOfOrNull { it.positionOnScreen.y + it.size.height } ?: 0f
        val files = rule.onAllNodesWithTag("files").fetchSemanticsNodes().maxOfOrNull { it.positionOnScreen.y } ?: 0f
        barsBottom = maxOf(tabs, files).roundToInt()
        // a menu or a dialog is a root of its own, the last one
        rule.onAllNodes(isRoot()).onLast().tryPerformAccessibilityChecks()
    }

    private fun report() = assertEquals("", found.joinToString("\n"))

    private fun section(title: Int) = rule.onNodeWithText(text(title)).performClick()

    @Test
    fun presetsOutputAndHistory() {
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("presets").fetchSemanticsNodes().isNotEmpty() }
        check("presets")
        rule.onNodeWithTag("presets").performScrollToIndex(20)
        check("presets below")
        val title = text(R.string.preset_ascendants_today)
        rule.onNodeWithTag("presets").performScrollToNode(hasText(title))
        rule.onNodeWithText(title).performClick()
        rule.waitUntil(60_000) { rule.onAllNodesWithTag("changes").fetchSemanticsNodes().isNotEmpty() && vm.output.value.running.isEmpty() }
        check("output")
        rule.runOnUiThread { vm.open("-b1.1.2027 -ut12 -p0 -geopos30.52,50.45,180"); vm.run(vm.draft) }
        rule.waitUntil(20_000) { vm.places.value.isNotEmpty() && vm.moments.value.isNotEmpty() }
        rule.runOnUiThread { vm.favorite(vm.places.value.first()) }
        section(R.string.section_history)
        check("history")
        rule.onNodeWithTag("kept_Places").performClick()
        check("places")
        rule.onNodeWithTag("kept_Moments").performClick()
        check("moments")
        report()
    }

    @Test
    fun everyCardOfTheBuilder() {
        // with the banner of a preset and its buttons; the line is changed: "Reset" is not grey then, and a grey one needs no contrast
        rule.runOnUiThread { vm.presetsForNow().first().let { vm.open(it.line, ActivePreset(null, "Preset", it.line, null, it.preset.key)); vm.edit(it.line + " -head") } }
        section(R.string.section_builder)
        check("a preset in the builder")
        listOf(
            "-b1.1.2000 -ut12 -p0 -geopos30.52,50.45,180 -sid1 -n5 -s1",
            "-b1.1.2027 -rise -p0 -n7 -geopos30.52,50.45,180",
            "-b1.1.2027 -hev -p2 -geopos8.55,47.38,400",
            "-b1.1.2000 -p",
            "-b1.1.2000 -ut12 -p0 -geopos30.52,50.45,180 -hsyG2 -fPg",
        ).forEachIndexed { i, line ->
            rule.runOnUiThread { vm.open(line) }
            val cards = Cards.of(Parser.parse(line).state)
            (if (i == 0) cards else cards.filter { it == Card.Event || it == Card.Atmosphere || it == Card.Eye || it == Card.Bodies || i == 4 && it == Card.Houses }).forEach { card ->
                rule.runOnUiThread { if (card == Card.Text) vm.openLine(true) else vm.open(card) }
                rule.waitForIdle()
                rule.onNodeWithTag("card_${card.name}").performScrollTo()
                check("$line: $card")
            }
        }
        report()
    }

    @Test
    fun theMenuAndItsScreens() {
        fun menu() = rule.onNodeWithContentDescription(text(R.string.action_menu)).performClick()
        menu()
        check("menu")
        rule.onNodeWithText(text(R.string.language)).performClick()
        check("language dialog")
        rule.onNodeWithText(text(R.string.dialog_cancel)).performClick()
        menu()
        rule.onNodeWithText(text(R.string.screen_files)).performClick()
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("files").fetchSemanticsNodes().isNotEmpty() }
        check("files")
        rule.onNodeWithTag("files").performScrollToNode(hasTestTag("add_asteroid"))
        check("files below")
        rule.onNodeWithTag("add_asteroid").performClick()
        check("list dialog")
        rule.onNodeWithText(text(R.string.files_number)).performClick()
        check("value dialog")
        rule.onNodeWithText(text(R.string.dialog_cancel)).performClick()
        rule.onNodeWithTag("files").performScrollToNode(hasText("1200–1799"))
        rule.onNodeWithText("1200–1799").performClick()
        check("download dialog")
        rule.onNodeWithText(text(R.string.dialog_cancel)).performClick()
        menu()
        rule.onNodeWithText(text(R.string.screen_help)).performClick()
        rule.waitUntil(20_000) { rule.onAllNodesWithTag("lines").fetchSemanticsNodes().isNotEmpty() }
        check("help")
        menu()
        rule.onNodeWithText(text(R.string.screen_about)).performClick()
        check("about")
        report()
    }

    /** what TalkBack says of a switch, a menu mark, a stepper and a wrong value: words, not only a picture */
    @Test
    fun statesAreSaid() {
        val signs = Regex("[▴▾✕★✓←→]")
        val spoken = SemanticsMatcher("a sign instead of a word") { n ->
            val said = n.config.getOrNull(SemanticsProperties.ContentDescription) ?: n.config.getOrNull(SemanticsProperties.Text)?.map { it.text }
            said.orEmpty().any { signs.containsMatchIn(it) }
        }
        section(R.string.section_builder)
        rule.runOnUiThread { vm.open("-b1.1.2000 -p0") }
        val silent = mutableListOf<String>()
        Cards.of(Parser.parse("-b1.1.2000 -p0").state).forEach { card ->
            rule.runOnUiThread { if (card == Card.Text) vm.openLine(true) else vm.open(card) }
            rule.waitForIdle()
            rule.onAllNodes(hasClickAction()).fetchSemanticsNodes().forEach { n ->
                val role = n.config.getOrNull(SemanticsProperties.Role)?.toString()
                val name = n.config.getOrNull(SemanticsProperties.Text)?.joinToString()
                if (role == "Switch" && n.config.getOrNull(SemanticsProperties.ToggleableState) == null) silent += "$card: switch \"$name\" has no state"
            }
            rule.onAllNodes(spoken).fetchSemanticsNodes().forEach { silent += "$card: sign in ${it.config.getOrNull(SemanticsProperties.Text)}" }
        }
        rule.onNodeWithContentDescription(text(R.string.action_menu)).performClick()
        rule.onAllNodes(hasText(text(R.string.preset_toggle_tropical), substring = true)).fetchSemanticsNodes().forEach {
            if (it.config.getOrNull(SemanticsProperties.ToggleableState) == null) silent += "menu: no state"
        }
        assertEquals("", silent.distinct().joinToString("\n"))
    }

    private companion object {
        val UNSCROLLED = setOf("presets", "files")
    }
}
