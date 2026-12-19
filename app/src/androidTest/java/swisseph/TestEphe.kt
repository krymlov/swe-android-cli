package swisseph

import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.swisseph.CliApplication
import org.swisseph.EpheState

/** The folder the app itself unpacks: without its files swetest would silently fall back to Moshier. */
object TestEphe {
    @JvmStatic
    fun folder(): File {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as CliApplication
        val state = runBlocking { app.awaitEphe() }
        check(state is EpheState.Ready) { "ephemeris files: $state" }
        return app.ephe.dir
    }
}
