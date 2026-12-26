package org.swisseph

import android.app.Application
import android.content.Context
import android.content.res.Resources
import android.util.Log
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.swisseph.data.BundledFiles
import org.swisseph.data.Downloads
import org.swisseph.data.EpheDownloader
import org.swisseph.data.EpheStore
import org.swisseph.data.StoreException
import org.swisseph.data.StoreProblem
import swisseph.R
import org.swisseph.data.MemoryDb
import org.swisseph.data.Settings
import org.swisseph.runner.InProcessSwetestRunner
import org.swisseph.runner.SwetestRunner

sealed interface EpheState {
    data object Preparing : EpheState

    /** @param moving the file that is being moved from the folder of the older versions */
    data class Ready(val moving: String? = null, val problems: List<String> = emptyList()) : EpheState
    data class Failed(val message: String) : EpheState
}

/** What lives as long as the process: the `swetest` thread, the ephemeris files, the settings. */
class CliApplication : Application() {
    /** the texts the app itself takes, in the language chosen for it; before Android 13 only, later the system does it */
    private var inLanguage: Context? = null

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        languageChanged()
    }

    internal fun languageChanged() {
        inLanguage = AppLanguage.override(baseContext)?.let(baseContext::createConfigurationContext)
    }

    override fun getResources(): Resources = inLanguage?.resources ?: super.getResources()

    val runner: SwetestRunner by lazy { InProcessSwetestRunner() }
    val settings by lazy { Settings(this) }
    val db by lazy { MemoryDb.open(this) }
    val memory get() = db.dao()
    val ephe by lazy {
        val info = packageManager.getPackageInfo(packageName, 0)
        EpheStore(File(noBackupFilesDir, EPHE), AssetFiles(), "${info.versionName} ${info.lastUpdateTime}") { rename ->
            runner.exclusive(rename)
        }
    }

    val downloader by lazy { EpheDownloader(ephe, File(noBackupFilesDir, PARTS)) }
    val downloads by lazy { Downloads(this, downloader) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val state = MutableStateFlow<EpheState>(EpheState.Preparing)
    val epheState: StateFlow<EpheState> = state.asStateFlow()

    override fun onCreate() {
        super.onCreate()
        prepareEphe()
    }

    fun prepareEphe() {
        state.value = EpheState.Preparing
        scope.launch {
            try {
                ephe.unpack()
                downloader.clean(System.currentTimeMillis() - PARTS_LIFE)
                state.value = EpheState.Ready()
                val problems = ephe.adopt(getExternalFilesDir(null)?.resolve(EPHE), ::describe) { state.value = EpheState.Ready(it) }
                problems.forEach { Log.w(TAG, "not moved: $it") }
                state.value = EpheState.Ready(problems = problems)
            } catch (e: IOException) {
                Log.e(TAG, "ephemeris files", e)
                state.value = EpheState.Failed(describe(e))
            }
        }
    }

    /** an error in the language of the screen; what the system says itself stays as it is */
    fun describe(e: Throwable): String = if (e !is StoreException) e.message ?: e.toString() else getString(
        when (e.problem) {
            StoreProblem.BadName -> R.string.store_BadName
            StoreProblem.BuiltIn -> R.string.store_BuiltIn
            StoreProblem.NoSpace -> R.string.download_NoSpace
            StoreProblem.Empty -> R.string.store_Empty
            StoreProblem.Cut -> R.string.store_Cut
            StoreProblem.NotOpened -> R.string.store_NotOpened
            StoreProblem.NotWritten -> R.string.store_NotWritten
            StoreProblem.NotDeleted -> R.string.store_NotDeleted
        },
    )

    /** waits until the bundled files are in place, or it is known that they are not */
    suspend fun awaitEphe(): EpheState = epheState.first { it != EpheState.Preparing }

    private inner class AssetFiles : BundledFiles {
        override fun names(): List<String> = assets.list(EPHE).orEmpty().toList()
        override fun open(name: String): InputStream = assets.open("$EPHE/$name")
    }

    companion object {
        const val TAG = "swisseph.cli"
        private const val EPHE = "ephe"
        private const val PARTS = "ephe-parts"
        private const val PARTS_LIFE = 14L * 24 * 3600 * 1000
    }
}
