package org.swisseph.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.swisseph.CliApplication
import org.swisseph.runner.Engine

private val Context.dataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

/**
 * Which built-in presets the page shows: the switches of the menu. 26.12.2026 (author): at first only the system ones.
 *
 * @param hidden also those the user has put away
 * @param away the keys of those, [org.swisseph.ui.Preset.key]
 */
data class ShownPresets(
    val tropical: Boolean = false,
    val sidereal: Boolean = false,
    val system: Boolean = true,
    val hidden: Boolean = false,
    val away: Set<String> = emptySet(),
)

class Settings(private val store: DataStore<Preferences>, private val onFailure: (Throwable) -> Unit) {
    constructor(context: Context) : this(context.applicationContext.dataStore, { Log.e(CliApplication.TAG, "settings", it) })

    /** a file that cannot be read is read again later; until then everything is the default, so that a command does not wait */
    private val read: Flow<Preferences> = store.data.retryStorage { onFailure(it); emit(emptyPreferences()) }

    val engine: Flow<Engine> = read.map { Engine.byName(it[ENGINE]) }

    val shownPresets: Flow<ShownPresets> = read.map {
        val first = ShownPresets()
        ShownPresets(
            it[TROPICAL] ?: first.tropical, it[SIDEREAL] ?: first.sidereal, it[SYSTEM] ?: first.system,
            it[HIDDEN] ?: first.hidden, it[AWAY] ?: first.away,
        )
    }

    suspend fun setEngine(engine: Engine) {
        store.edit { it[ENGINE] = engine.name }
    }

    suspend fun setShownPresets(shown: ShownPresets) {
        store.edit {
            it[TROPICAL] = shown.tropical
            it[SIDEREAL] = shown.sidereal
            it[SYSTEM] = shown.system
            it[HIDDEN] = shown.hidden
            it[AWAY] = shown.away
        }
    }

    private companion object {
        val ENGINE = stringPreferencesKey("engine")
        val TROPICAL = booleanPreferencesKey("show_tropical_presets")
        val SIDEREAL = booleanPreferencesKey("show_sidereal_presets")
        val SYSTEM = booleanPreferencesKey("show_system_presets")
        val HIDDEN = booleanPreferencesKey("show_hidden_presets")
        val AWAY = stringSetPreferencesKey("hidden_presets")
    }
}
