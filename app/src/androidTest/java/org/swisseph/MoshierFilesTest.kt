package org.swisseph

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.swisseph.runner.CommandLine
import org.swisseph.runner.Engine
import org.swisseph.runner.InProcessSwetestRunner
import swisseph.TestEphe

/**
 * The state of the library belongs to the thread, and a new runner has a thread of its own: its first command is the
 * first one after a start of the app.
 */
@RunWith(AndroidJUnit4::class)
class MoshierFilesTest {
    private val folder = TestEphe.folder().absolutePath

    private fun InProcessSwetestRunner.text(line: String, engine: Engine) =
        runBlocking { run(CommandLine.effective(CommandLine.parse(line), engine, folder)).text }

    @Test
    fun theFirstCommandWithMoshierReadsTheFiles() {
        for (body in listOf("-pF" to "Ceres", "-ps -xs1" to "Ceres", "-p4 -dD" to "Mar-Chi", "-pf -xfRegulus" to "Regulus")) {
            val out = InProcessSwetestRunner().text("-b1.1.2027 ${body.first} -fPl", Engine.Moshier)
            assertTrue(out, body.second in out)
            assertFalse(out, "not found" in out)
        }
    }

    /** the table of delta T is read once, by the first command */
    @Test
    fun deltaTDoesNotDependOnTheFirstCommand() {
        for (engines in listOf(listOf(Engine.Moshier, Engine.Swiss), listOf(Engine.Swiss, Engine.Moshier))) {
            val runner = InProcessSwetestRunner()
            for (engine in engines) {
                val out = runner.text("-b29.2.2024 -p0", engine)
                assertTrue(out, "delta t: 69.170974 sec" in out)
            }
        }
    }
}
