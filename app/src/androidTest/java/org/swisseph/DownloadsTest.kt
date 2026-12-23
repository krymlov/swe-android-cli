package org.swisseph

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.swisseph.data.CatalogFile
import org.swisseph.data.DownloadList
import org.swisseph.data.DownloadProblem

/** the list of downloads in the real WorkManager; files the catalogue does not know fail without a request to a server */
class DownloadsTest {
    private val downloads = (InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as CliApplication).downloads
    private val files = listOf("test_a.se1", "test_b.se1", "test_c.se1").map { CatalogFile(it, 10, null, "https://localhost/$it") }

    private suspend fun list(ready: (DownloadList) -> Boolean) = withTimeout(30_000) { downloads.flow.first(ready) }

    private fun DownloadList.failed() = active.filter { it.problem == DownloadProblem.NotFound }.map { it.path }

    @After
    fun clear() = runBlocking {
        for (d in downloads.flow.first().active.filter { it.path.startsWith("test_") }) downloads.cancel(d)
    }

    @Test
    fun droppingAFailedDownloadKeepsTheOthers() = runBlocking {
        files.forEach { downloads.start(it, free = false) }
        val all = list { it.failed().size == 3 }
        downloads.cancel(all.active.first { it.path == "test_b.se1" })
        assertEquals(listOf("test_a.se1", "test_c.se1"), list { it.active.size != 3 }.failed())
        // it can be asked for again
        downloads.start(files[1], free = false)
        assertEquals(3, list { it.failed().size == 3 }.active.size)
    }
}
