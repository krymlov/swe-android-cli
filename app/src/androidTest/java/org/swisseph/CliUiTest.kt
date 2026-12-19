package org.swisseph

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.thread
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import swisseph.R

/** The sections on a phone or a tablet: needs a window narrower than 840 dp or wider, both work. */
class CliUiTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun text(id: Int) = rule.activity.getString(id)

    private fun shows(text: String) = rule.waitUntil(20_000) {
        rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun type(line: String) {
        rule.onNodeWithText(text(R.string.section_builder)).performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithTag("command").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag("command").performTextReplacement(line)
    }

    private fun run() {
        rule.onNodeWithTag("run").performScrollTo().performClick()
    }

    @Test
    fun presetShowsItsOutput() {
        rule.onNodeWithTag("presets").performScrollToNode(hasText("swetest -b1.1.1900"))
        rule.onNodeWithText("swetest -b1.1.1900").performClick()
        shows("Mercury")
        rule.onAllNodesWithTag("summary").onFirst().assertTextContains("0", substring = true)
    }

    private fun effectiveShows(text: String) = rule.waitUntil(5_000) {
        rule.onAllNodes(hasTestTag("effective") and hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun openCard(title: Int) {
        rule.onNodeWithText(text(title)).performScrollTo().performClick()
    }

    @Test
    fun theChosenEphemerisIsInTheCommandUnlessTyped() {
        type("-b1.1.2000 -p0")
        openCard(R.string.card_ephemeris)
        rule.onNodeWithTag("engine_Moshier").performScrollTo().performClick()
        effectiveShows("swetest -emos -b1.1.2000 -p0")
        rule.onNodeWithTag("command").performTextReplacement("-b1.1.2000 -p0 -eswe")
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
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.value_more, text(R.string.moment_day)))
            .performScrollTo().performClick()
        effectiveShows("-b2.1.2000 -ut12:00 -p0")
        openCard(R.string.card_bodies)
        rule.onNodeWithText(rule.activity.resources.getStringArray(R.array.body_names)[1]).performScrollTo().performClick()
        effectiveShows("-p01")
        openCard(R.string.card_steps)
        rule.onNodeWithText("10").performScrollTo().performClick()
        effectiveShows("-n10")
        openCard(R.string.card_columns)
        rule.onNodeWithText(text(R.string.cols_csv)).performScrollTo().performClick()
        effectiveShows("-fTPlbrs")
        effectiveShows("-g,")
        effectiveShows("-head")
        rule.onNodeWithTag("status").assertTextContains(text(R.string.panel_ready), substring = true)
    }

    /** an error does not run: Run opens the card that can settle it */
    @Test
    fun runOnAnErrorOpensItsCard() {
        type("-b1.1.2000 -p")
        rule.onNodeWithTag("status").assertTextContains(text(R.string.note_NoBodies), substring = true)
        run()
        rule.onNodeWithText(text(R.string.set_d)).assertExists()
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
        shows("sepl_18.se1")
        rule.onNodeWithContentDescription(menu).performClick()
        rule.onNodeWithText(text(R.string.screen_help)).performClick()
        shows("Swetest computes")
        rule.onNodeWithContentDescription(text(R.string.action_back)).performClick()
        rule.onNodeWithText(text(R.string.section_builder)).assertExists()
    }
}
