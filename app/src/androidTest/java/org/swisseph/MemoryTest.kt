package org.swisseph

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.swisseph.data.CommandRow
import org.swisseph.data.MemoryDao
import org.swisseph.data.MemoryDb
import org.swisseph.data.MomentRow
import org.swisseph.data.PlaceRow
import org.swisseph.data.RunRow

/** stage 6: the rules of what the app keeps, on a database in memory */
class MemoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    @get:Rule
    val migrations = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), MemoryDb::class.java)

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
        val first = dao.insert(RunRow(line = "-p0", at = 0, millis = 1, exitCode = 0))
        dao.pinRun(first, true)
        for (i in 1..5) dao.insert(RunRow(line = "-p$i", at = i.toLong(), millis = 1, exitCode = 0))
        dao.trimRuns(3)
        val runs = dao.runs().first()
        assertEquals(listOf("-p0", "-p5", "-p4", "-p3"), runs.map { it.line })
    }

    @Test
    fun clearingKeepsThePinnedTheStarredAndThePresets() = runBlocking {
        val run = dao.insert(RunRow(line = "-p0", at = 0, millis = 1, exitCode = 0))
        dao.insert(RunRow(line = "-p1", at = 1, millis = 1, exitCode = 0))
        dao.pinRun(run, true)
        dao.usePlace(1.0, 2.0, 0.0, null, 1)
        dao.usePlace(3.0, 4.0, 0.0, null, 2)
        dao.update(dao.place(1.0, 2.0, 0.0)!!.copy(favorite = true))
        dao.useMoment("-b1.1.2000 -ut12", null, 1)
        dao.insert(CommandRow(name = "mine", line = "-p0"))
        dao.clearHistory()
        assertEquals(listOf("-p0"), dao.runs().first().map { it.line })
        assertEquals(listOf(1.0), dao.places().first().map { it.longitude })
        assertEquals(0, dao.moments().first().size)
        assertEquals(1, dao.commands().first().size)
    }

    /** the database [version] as Room made it then (app/schemas), with [rows]; migrated and compared with the schema of today */
    private fun migrated(version: Int, vararg rows: String): MemoryDb {
        val name = "migration_test.db"
        context.deleteDatabase(name)
        migrations.createDatabase(name, version).use { old -> rows.forEach(old::execSQL) }
        migrations.runMigrationsAndValidate(name, MemoryDb.VERSION, true, *MemoryDb.MIGRATIONS).close()
        return MemoryDb.open(context, name)
    }

    /** the rows of the tables that no migration changes */
    private val others = arrayOf(
        "INSERT INTO `place` (`id`, `name`, `longitude`, `latitude`, `altitude`, `favorite`, `usedAt`) VALUES (1, 'Kyiv', 30.52, 50.45, 180, 1, 2)",
        "INSERT INTO `moment` (`id`, `args`, `name`, `zone`, `favorite`, `usedAt`) VALUES (2, '-b1.1.2000 -ut12:00', NULL, 'Europe/Kyiv', 0, 3)",
        "INSERT INTO `command` (`id`, `name`, `line`, `pinned`, `position`, `size`) VALUES (3, 'Mine', '-p0', 0, 0, 1)",
    )

    private suspend fun MemoryDb.othersStay() {
        assertEquals(listOf(PlaceRow(1, "Kyiv", 30.52, 50.45, 180.0, true, 2)), dao().places().first())
        assertEquals(listOf(MomentRow(2, "-b1.1.2000 -ut12:00", null, "Europe/Kyiv", false, 3)), dao().moments().first())
        assertEquals(listOf(CommandRow(3, "Mine", "-p0")), dao().commands().first())
    }

    /** 21.12.2026: the runs of the first version stay, without the piece of their output; a new one has the name of its preset */
    @Test
    fun theFirstVersionIsMigrated() = runBlocking {
        val moved = migrated(1, "INSERT INTO `run` (`id`, `line`, `at`, `millis`, `exitCode`, `preview`, `pinned`) VALUES (7, '-p0', 5, 1, 0, 'Sun', 1)", *others)
        moved.dao().insert(RunRow(line = "-p1", at = 6, millis = 1, exitCode = 0, presetName = "Moon"))
        val runs = moved.dao().runs().first()
        moved.othersStay()
        moved.close()
        assertEquals(listOf(RunRow(7, "-p0", 5, 1, 0, pinned = true), RunRow(8, "-p1", 6, 1, 0, presetName = "Moon")), runs)
    }

    /** 23.12.2026: the runs of the second version keep everything; a new one knows its preset by the id or the key */
    @Test
    fun theSecondVersionIsMigrated() = runBlocking {
        val moved = migrated(2, "INSERT INTO `run` (`id`, `line`, `at`, `millis`, `exitCode`, `pinned`, `presetName`) VALUES (7, '-p0', 5, 1, 0, 1, 'Mine')", *others)
        moved.dao().insert(RunRow(line = "-p1", at = 6, millis = 1, exitCode = 0, presetName = "Mine", presetId = 3))
        val runs = moved.dao().runs().first()
        moved.othersStay()
        moved.close()
        assertEquals(listOf(RunRow(7, "-p0", 5, 1, 0, true, "Mine"), RunRow(8, "-p1", 6, 1, 0, false, "Mine", 3)), runs)
    }
}
