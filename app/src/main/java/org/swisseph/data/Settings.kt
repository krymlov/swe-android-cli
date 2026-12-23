package org.swisseph.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.swisseph.CliApplication
import org.swisseph.runner.Engine

private val Context.dataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class Settings(private val store: DataStore<Preferences>, private val onFailure: (Throwable) -> Unit) {
    constructor(context: Context) : this(context.applicationContext.dataStore, { Log.e(CliApplication.TAG, "settings", it) })

    /** a file that cannot be read is read again later; until then the engine is the default one, so that a command does not wait */
    val engine: Flow<Engine> = store.data.retryStorage { onFailure(it); emit(emptyPreferences()) }.map { Engine.byName(it[ENGINE]) }

    suspend fun setEngine(engine: Engine) {
        store.edit { it[ENGINE] = engine.name }
    }

    private companion object {
        val ENGINE = stringPreferencesKey("engine")
    }
}
