package org.swisseph

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.swisseph.data.MemoryDao
import org.swisseph.data.MemoryDb
import org.swisseph.data.RunRow

/** stage 6: the rules of what the app keeps, on a database in memory */
class MemoryTest {
    private lateinit var db: MemoryDb
    private lateinit var dao: MemoryDao

    @Before
    fun open() {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, MemoryDb::class.java).build()
        dao = db.dao()
    }

    @After
    fun close() = db.close()

    @Test
    fun theSamePlaceIsOneRowAndKeepsItsName() = runBlocking {
        dao.usePlace(30.52, 50.45, 180.0, "Kyiv", 1)
        dao.usePlace(30.52, 50.45, 180.0, null, 2)
        dao.usePlace(30.52, 50.45, 0.0, null, 3)
        val places = dao.places().first()
        assertEquals(2, places.size)
        assertEquals(0.0, places[0].altitude, 0.0) // the newest first
        assertEquals("Kyiv", places[1].name)
        assertEquals(2L, places[1].usedAt)
    }

    @Test
    fun theRunsKeepTheNewestAndThePinned() = runBlocking {
        val first = dao.insert(RunRow(line = "-p0", at = 0, millis = 1, exitCode = 0, preview = ""))
        dao.pinRun(first, true)
        for (i in 1..5) dao.insert(RunRow(line = "-p$i", at = i.toLong(), millis = 1, exitCode = 0, preview = ""))
        dao.trimRuns(3)
        val runs = dao.runs().first()
        assertEquals(listOf("-p0", "-p5", "-p4", "-p3"), runs.map { it.line })
    }

    @Test
    fun clearingKeepsThePinnedTheStarredAndThePresets() = runBlocking {
        val run = dao.insert(RunRow(line = "-p0", at = 0, millis = 1, exitCode = 0, preview = ""))
        dao.insert(RunRow(line = "-p1", at = 1, millis = 1, exitCode = 0, preview = ""))
        dao.pinRun(run, true)
        dao.usePlace(1.0, 2.0, 0.0, null, 1)
        dao.usePlace(3.0, 4.0, 0.0, null, 2)
        dao.update(dao.place(1.0, 2.0, 0.0)!!.copy(favorite = true))
        dao.useMoment("-b1.1.2000 -ut12", null, 1)
        dao.insert(org.swisseph.data.CommandRow(name = "mine", line = "-p0"))
        dao.clearHistory()
        assertEquals(listOf("-p0"), dao.runs().first().map { it.line })
        assertEquals(listOf(1.0), dao.places().first().map { it.longitude })
        assertEquals(0, dao.moments().first().size)
        assertEquals(1, dao.commands().first().size)
    }
}
