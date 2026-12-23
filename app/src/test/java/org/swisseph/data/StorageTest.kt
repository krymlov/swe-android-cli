package org.swisseph.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.swisseph.runner.Engine

/** a phone without space, or with a broken file, must not stop the app (AUDIT-OPUS56.md, C6) */
class StorageTest {
    /** fails [times] times, then has a value */
    private fun failing(times: Int, e: Exception): Flow<String> {
        var left = times
        return flow { if (left-- > 0) throw e; emit("read") }
    }

    @Test
    fun aFlowIsReadAgainAndTheFailureIsToldOnce() = runBlocking {
        val told = mutableListOf<String?>()
        assertEquals(listOf("read"), failing(3, IOException("full")).retryStorage(1) { told += it.message }.toList())
        assertEquals(listOf("full"), told)
    }

    @Test
    fun aMistakeOfTheAppIsNotHidden() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking { failing(1, IllegalStateException("bug")).retryStorage(1) {}.toList() }
        }
    }

    @Test
    fun aCommandHasAnEngineWhenTheSettingsCannotBeRead() = runBlocking {
        class Store(override val data: Flow<Preferences>) : DataStore<Preferences> {
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = throw IOException("full")
        }
        val told = mutableListOf<Throwable>()
        assertEquals(Engine.byName(null), Settings(Store(flow { throw IOException("unreadable") })) { told += it }.engine.first())
        assertEquals(1, told.size)
        val moshier = preferencesOf(stringPreferencesKey("engine") to Engine.Moshier.name)
        assertEquals(Engine.Moshier, Settings(Store(flow { emit(moshier) })) { told += it }.engine.first())
        assertEquals(1, told.size)
        assertEquals(Engine.byName(null), Settings(Store(flow { emit(emptyPreferences()) })) { told += it }.engine.first())
    }
}
