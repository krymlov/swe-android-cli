package org.swisseph.data

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.swisseph.runner.Engine

private val Context.dataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class Settings(context: Context) {
    private val store = context.applicationContext.dataStore

    val engine: Flow<Engine> = store.data.map { Engine.byName(it[ENGINE]) }

    suspend fun setEngine(engine: Engine) {
        store.edit { it[ENGINE] = engine.name }
    }

    private companion object {
        val ENGINE = stringPreferencesKey("engine")
    }
}
