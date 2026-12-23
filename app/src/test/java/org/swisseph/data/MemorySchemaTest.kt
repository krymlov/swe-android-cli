package org.swisseph.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The schemas Room writes to app/schemas on every build. A version that has been given out never changes: another table means
 * a new [MemoryDb.VERSION] with a migration, and a line here; else the app would crash on the databases people have.
 */
class MemorySchemaTest {
    private val versions = mapOf(
        1 to "df900d3e3beaf698aee1ceb480476f33",
        2 to "0278e60f338e7b99d5b7693fa80c84c4",
        3 to "3cfaf0fd4292cbe84a367e136a76a946",
    )

    @Test
    fun theSchemasOfTheVersionsStay() {
        val files = File("schemas/org.swisseph.data.MemoryDb").listFiles().orEmpty().associate { f ->
            f.name.removeSuffix(".json").toInt() to Regex(""""identityHash": "(\w+)"""").find(f.readText())?.groupValues?.get(1)
        }
        assertEquals(versions, files.toSortedMap())
        assertEquals(versions.keys.max(), MemoryDb.VERSION)
    }

    @Test
    fun everyOldVersionHasAMigration() =
        assertEquals((1 until MemoryDb.VERSION).map { it to it + 1 }, MemoryDb.MIGRATIONS.map { it.startVersion to it.endVersion })
}
