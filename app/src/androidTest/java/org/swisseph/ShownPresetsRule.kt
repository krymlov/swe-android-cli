package org.swisseph

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.rules.ExternalResource
import org.swisseph.data.ShownPresets

/** The settings live longer than a test, and the page reads them when it starts: to be set before the activity, by order = 0. */
class ShownPresetsRule(private val shown: ShownPresets = ALL) : ExternalResource() {
    private fun set(shown: ShownPresets) = runBlocking {
        (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as CliApplication).settings.setShownPresets(shown)
    }

    override fun before() = set(shown)
    override fun after() = set(ShownPresets())

    companion object {
        /** at first the app shows only the system ones (26.12.2026, author); the tests need the tiles of all kinds */
        val ALL = ShownPresets(tropical = true, sidereal = true, system = true)
    }
}
