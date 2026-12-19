package org.swisseph.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.swisseph.CliApplication
import org.swisseph.builder.CommandState
import org.swisseph.builder.Env
import org.swisseph.builder.Ephemeris
import org.swisseph.builder.Parser
import org.swisseph.builder.Rules
import org.swisseph.builder.Writer
import swisseph.R
import org.swisseph.data.EpheFile
import org.swisseph.runner.CommandLine
import org.swisseph.runner.Engine
import org.swisseph.runner.SwetestResult

/** a finished run; [error] instead of [output] when swetest could not be called at all */
class Finished(val line: String, val output: OutputText?, val exitCode: Int, val millis: Long, val error: String? = null)

/** @param running the lines that are running or waiting, the first one is running */
data class OutputState(val running: List<String> = emptyList(), val finished: Finished? = null)

class HistoryEntry(val id: Long, val line: String, val at: Long, val millis: Long, val exitCode: Int, val preview: String)

data class ImportState(val active: String? = null, val bytes: Long = 0, val messages: List<String> = emptyList())

class CliViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as CliApplication

    val epheState = app.epheState
    val engine: StateFlow<Engine?> = app.settings.engine.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    var draft by mutableStateOf(saved.get<String>(DRAFT) ?: DEFAULT_LINE)
        private set

    private val outputState = MutableStateFlow(OutputState())
    val output = outputState.asStateFlow()

    private val historyState = MutableStateFlow<List<HistoryEntry>>(emptyList())
    val history = historyState.asStateFlow()

    private val importState = MutableStateFlow(ImportState())
    val imports = importState.asStateFlow()

    private val filesState = MutableStateFlow<List<EpheFile>?>(null)
    val files = filesState.asStateFlow()

    private val helpState = MutableStateFlow<OutputText?>(null)
    val help = helpState.asStateFlow()

    private var lastId = 0L

    fun edit(line: String) {
        draft = line
        saved[DRAFT] = line
    }

    /**
     * The time zone the builder shows the time in; null = UT. The command itself always says `-ut`: the zone
     * belongs to the screen, not to swetest.
     */
    var zone by mutableStateOf(saved.get<String>(ZONE))
        private set

    fun showIn(zone: String?) {
        this.zone = zone
        saved[ZONE] = zone
    }

    /** what the rules know of this device */
    fun env(): Env = Env(
        files = files.value?.map { it.path.substringAfterLast('/') }?.toSet().orEmpty(),
        engine = when (engine.value) {
            Engine.Moshier -> Ephemeris.Moshier
            Engine.Jpl -> Ephemeris.Jpl()
            else -> Ephemeris.Swiss
        },
    )

    /** A card changed something: the line is read, changed and written again, so the line stays the truth. */
    fun change(how: (CommandState) -> CommandState) {
        val now = Parser.parse(draft).state
        val next = Rules.check(how(now), env()).state
        edit(CommandLine.display(Writer.write(next)))
    }

    /** the line before the last change of task, for "Back"; null = nothing to go back to */
    private var beforeTask by mutableStateOf(saved.get<String>(BEFORE_TASK))
    private var afterTask: String? = saved.get<String>(AFTER_TASK)

    /** "Back" only while nothing else has changed since */
    val canGoBack: Boolean get() = beforeTask != null && draft == afterTask

    /** Another task: the cards of the old one may drop parts of the line, so the line before is kept for "Back". */
    fun switchTask(task: (CommandState) -> CommandState) {
        val before = draft
        change(task)
        beforeTask = before.takeIf { it != draft }
        afterTask = draft
        saved[BEFORE_TASK] = beforeTask
        saved[AFTER_TASK] = afterTask
    }

    fun backToTask() {
        beforeTask?.let(::edit)
        beforeTask = null
        saved[BEFORE_TASK] = null
    }

    fun choose(engine: Engine) {
        viewModelScope.launch { app.settings.setEngine(engine) }
    }

    fun retryEphe() = app.prepareEphe()

    /** Never blocks: the run waits for the files, then for the earlier runs, on the thread of the runner. */
    fun run(line: String) {
        val typed = CommandLine.parse(line)
        val shown = CommandLine.display(typed)
        outputState.update { it.copy(running = it.running + shown) }
        viewModelScope.launch {
            val finished = try {
                val args = effective(typed)
                val result = app.runner.run(args)
                val full = CommandLine.display(args)
                remember(full, result)
                Finished(full, splitOutput(result.text), result.exitCode, result.millis)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed(shown, e)
            } catch (e: LinkageError) {
                failed(shown, e)
            }
            outputState.update { OutputState(it.running - shown, finished) }
        }
    }

    fun loadHelp() {
        if (helpState.value != null) return
        viewModelScope.launch {
            helpState.value = try {
                splitOutput(app.runner.run(listOf("-h")).text)
            } catch (e: LinkageError) {
                Log.e(CliApplication.TAG, "help", e)
                splitOutput(e.toString())
            }
        }
    }

    fun loadFiles() {
        viewModelScope.launch {
            app.awaitEphe()
            filesState.value = withContext(Dispatchers.IO) { app.ephe.list() }
        }
    }

    fun import(uris: List<Uri>) {
        if (uris.isEmpty() || importState.value.active != null) return
        importState.value = ImportState(active = "")
        viewModelScope.launch {
            app.awaitEphe()
            for (uri in uris) {
                val message = withContext(Dispatchers.IO) { importOne(uri) }
                importState.update { it.copy(messages = it.messages + message) }
            }
            importState.update { it.copy(active = null, bytes = 0) }
            loadFiles()
        }
    }

    private suspend fun importOne(uri: Uri): String {
        var name = uri.lastPathSegment.orEmpty()
        return try {
            var size = -1L
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
                if (it.moveToFirst()) {
                    if (!it.isNull(0)) name = it.getString(0)
                    if (!it.isNull(1)) size = it.getLong(1)
                }
            }
            importState.update { it.copy(active = name, bytes = 0) }
            val input = app.contentResolver.openInputStream(uri) ?: throw IOException("Cannot open $name")
            var shownBytes = 0L
            val stored = input.use {
                app.ephe.import(name, size, it) { bytes ->
                    if (bytes - shownBytes >= PROGRESS_STEP) {
                        shownBytes = bytes
                        importState.update { state -> state.copy(bytes = bytes) }
                    }
                }
            }
            app.getString(R.string.import_done, stored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) { // the document belongs to another app: it may throw anything
            Log.w(CliApplication.TAG, "import of $name", e)
            app.getString(R.string.import_failed, name, e.message ?: e.toString())
        }
    }

    private suspend fun effective(typed: List<String>): List<String> {
        app.awaitEphe()
        return CommandLine.effective(typed, app.settings.engine.first(), app.ephe.dir.absolutePath)
    }

    private fun failed(line: String, e: Throwable): Finished {
        Log.e(CliApplication.TAG, "swetest", e)
        return Finished(line, null, -1, 0, e.toString())
    }

    private fun remember(line: String, result: SwetestResult) {
        // the first line of the output repeats the command
        val preview = result.text.lineSequence().drop(1).filter { it.isNotBlank() }.take(2).joinToString("\n") { it.take(120) }
        val entry = HistoryEntry(++lastId, line, System.currentTimeMillis(), result.millis, result.exitCode, preview)
        historyState.update { (listOf(entry) + it).take(HISTORY_LIMIT) }
    }

    private suspend fun splitOutput(text: String) = withContext(Dispatchers.Default) { OutputText.of(text) }

    private companion object {
        const val DRAFT = "draft"
        const val ZONE = "zone"
        const val BEFORE_TASK = "before_task"
        const val AFTER_TASK = "after_task"
        const val DEFAULT_LINE = "swetest -b1.1.2000 -ut12:00:00 -p0123456789t -fPZRS"
        const val HISTORY_LIMIT = 200
        const val PROGRESS_STEP = 1L shl 20
    }
}
