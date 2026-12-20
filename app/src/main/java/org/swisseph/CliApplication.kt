package org.swisseph

import android.app.Application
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
                val problems = ephe.adopt(getExternalFilesDir(null)?.resolve(EPHE)) { state.value = EpheState.Ready(it) }
                problems.forEach { Log.w(TAG, "not moved: $it") }
                state.value = EpheState.Ready(problems = problems)
            } catch (e: IOException) {
                Log.e(TAG, "ephemeris files", e)
                state.value = EpheState.Failed(e.message ?: e.toString())
            }
        }
    }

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
