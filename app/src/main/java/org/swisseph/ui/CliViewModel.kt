package org.swisseph.ui

import android.app.Application
import android.net.ConnectivityManager
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.runBlocking
import java.time.ZoneId
import java.time.ZoneOffset
import org.swisseph.AppLanguage
import org.swisseph.CliApplication
import org.swisseph.builder.Card
import org.swisseph.builder.Catalog
import org.swisseph.builder.CommandState
import org.swisseph.builder.Env
import org.swisseph.builder.Ephemeris
import org.swisseph.builder.Parser
import org.swisseph.builder.Place
import org.swisseph.builder.Recall
import org.swisseph.builder.Rules
import org.swisseph.builder.Task
import org.swisseph.builder.WallTime
import org.swisseph.builder.Writer
import swisseph.R
import org.swisseph.data.CatalogFile
import org.swisseph.data.CommandRow
import org.swisseph.data.Download
import org.swisseph.data.DownloadException
import org.swisseph.data.DownloadList
import org.swisseph.data.DownloadProblem
import org.swisseph.data.EpheCatalog
import org.swisseph.data.EpheFile
import org.swisseph.data.MemoryDao
import org.swisseph.data.MomentRow
import org.swisseph.data.PlaceRow
import org.swisseph.data.RegionPlace
import org.swisseph.data.regionOf
import org.swisseph.data.RunRow
import org.swisseph.data.StoreException
import org.swisseph.data.isStorage
import org.swisseph.data.retryStorage
import org.swisseph.data.StoreProblem
import org.swisseph.data.ShownPresets
import org.swisseph.runner.CommandLine
import org.swisseph.runner.Engine
import org.swisseph.runner.SwetestResult

/** a finished run; [error] instead of [output] when swetest could not be called at all; [preset] the line came from */
class Finished(val line: String, val output: OutputText?, val exitCode: Int, val millis: Long, val error: String? = null, val preset: ActivePreset? = null)

/** @param running the lines that are running or waiting, the first one is running */
data class OutputState(val running: List<String> = emptyList(), val finished: Finished? = null)


data class ImportState(val active: String? = null, val bytes: Long = 0, val messages: List<String> = emptyList())

/**
 * The preset a line comes from.
 *
 * @param id of the user's own
 * @param change what "only the changes" shows of its output first
 * @param key of a built-in one
 */
data class ActivePreset(
    val id: Long? = null,
    val name: String,
    val originalLine: String,
    val change: Change? = null,
    val key: String? = null,
)

/**
 * The question before a download.
 *
 * @param loading the sizes are being asked
 * @param problem why there is nothing to download
 */
data class DownloadAsk(
    val files: List<CatalogFile>, val jpl: String? = null, val loading: Boolean = false, val problem: DownloadProblem? = null,
    val metered: Boolean = false, val online: Boolean = true, val fits: Boolean = true,
) {
    /** its number, if it is an asteroid: it has a short and a long file */
    val asteroid: Int? get() = files.singleOrNull()?.takeIf { it.path.startsWith("ast") }?.name
        ?.substringBefore('.')?.filter { it.isDigit() }?.toIntOrNull()
}

class CliViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as CliApplication

    private val problemState = MutableStateFlow<String?>(null)

    /** why something was not kept or not read: a phone without space must not stop the app */
    val problem = problemState.asStateFlow()
    fun dismissProblem() { problemState.value = null }

    private fun storageFailed(e: Throwable) {
        Log.e(CliApplication.TAG, "storage", e)
        problemState.value = app.getString(R.string.storage_failed, app.describe(e))
    }

    /** Every coroutine of the screens. Only a failure of the storage is told; any other is a mistake of the app and still ends it. */
    private val scope: CoroutineScope = viewModelScope + CoroutineExceptionHandler { _, e ->
        if (e.isStorage()) storageFailed(e) else Thread.currentThread().let { it.uncaughtExceptionHandler?.uncaughtException(it, e) }
    }

    /** what a screen shows of a database */
    private fun <T> Flow<T>.stored(empty: T): StateFlow<T> = retryStorage { storageFailed(it) }.stateIn(scope, SharingStarted.Eagerly, empty)

    val epheState = app.epheState
    val engine: StateFlow<Engine?> = app.settings.engine.stateIn(scope, SharingStarted.Eagerly, null)

    var draft by mutableStateOf(saved.get<String>(DRAFT) ?: DEFAULT_LINE)
        private set

    /**
     * The switches of the menu and the presets put away, kept after the app is closed (23.12.2026, author). Read before the first drawing: hidden
     * tiles would flash, and the focus of a remote would land on one. It is a small file; a slow storage does not hold the app.
     */
    private var shownPresets by mutableStateOf(
        runBlocking { withTimeoutOrNull(500) { app.settings.shownPresets.first() } } ?: ShownPresets()
    )

    val showTropicalPresets get() = shownPresets.tropical
    val showSiderealPresets get() = shownPresets.sidereal

    /** 23.12.2026 (author): the checks of the library, whatever their zodiac */
    val showSystemPresets get() = shownPresets.system

    fun toggleShowTropicalPresets() = show(shownPresets.copy(tropical = !shownPresets.tropical))
    fun toggleShowSiderealPresets() = show(shownPresets.copy(sidereal = !shownPresets.sidereal))
    fun toggleShowSystemPresets() = show(shownPresets.copy(system = !shownPresets.system))

    /** 26.12.2026 (author): not everyone wants to see all that comes with the app */
    val showHiddenPresets get() = shownPresets.hidden
    fun toggleShowHiddenPresets() = show(shownPresets.copy(hidden = !shownPresets.hidden))

    /** the keys of the built-in presets put away */
    val hiddenPresets: Set<String> get() = shownPresets.away
    fun hide(key: String, away: Boolean) = show(shownPresets.copy(away = if (away) shownPresets.away + key else shownPresets.away - key))

    private fun show(shown: ShownPresets) {
        shownPresets = shown
        scope.launch { app.settings.setShownPresets(shown) }
    }

    private val outputState = MutableStateFlow(OutputState())
    val output = outputState.asStateFlow()

    private val memory = app.memory

    /** stage 6: runs, places, moments and the user's presets live in Room; the pinned and the favourites first */
    val history: StateFlow<List<RunRow>> = memory.runs().stored(emptyList())
    val places: StateFlow<List<PlaceRow>> = memory.places().stored(emptyList())
    val moments: StateFlow<List<MomentRow>> = memory.moments().stored(emptyList())
    val commands: StateFlow<List<CommandRow>> = memory.commands().stored(emptyList())

    private fun remembering(what: suspend MemoryDao.() -> Unit) {
        scope.launch { memory.what() }
    }

    fun pin(run: RunRow) = remembering { pinRun(run.id, !run.pinned) }
    fun forget(run: RunRow) = remembering { deleteRun(run.id) }
    fun clearHistory() = remembering { clearHistory() }

    /** a remembered place goes into the line; using it moves it up */
    fun use(place: PlaceRow) {
        change { Recall.withPlace(it, Place(place.longitude, place.latitude, place.altitude)) }
        remembering { usePlace(place.longitude, place.latitude, place.altitude, null, System.currentTimeMillis()) }
    }

    /** a place found by its name: kept with the name at once, not only after a run */
    fun found(place: Place, name: String) {
        change { Recall.withPlace(it, place) }
        remembering { usePlace(place.longitude, place.latitude, place.altitude, name, System.currentTimeMillis()) }
    }

    fun favorite(place: PlaceRow) = remembering { update(place.copy(favorite = !place.favorite)) }
    fun rename(place: PlaceRow, name: String) = remembering { update(place.copy(name = name.trim().ifEmpty { null })) }
    fun forget(place: PlaceRow) = remembering { deletePlace(place.id) }

    fun use(moment: MomentRow) {
        change { Recall.withMoment(it, moment.args) }
        showIn(moment.zone)
        remembering { useMoment(moment.args, moment.zone, System.currentTimeMillis()) }
    }

    fun favorite(moment: MomentRow) = remembering { update(moment.copy(favorite = !moment.favorite)) }
    fun rename(moment: MomentRow, name: String) = remembering { update(moment.copy(name = name.trim().ifEmpty { null })) }
    fun forget(moment: MomentRow) = remembering { deleteMoment(moment.id) }

    var activePreset: ActivePreset? by mutableStateOf(
        saved.get<String>(ACTIVE_PRESET_NAME)?.let { name ->
            ActivePreset(
                id = saved.get<Long>(ACTIVE_PRESET_ID),
                name = name,
                originalLine = saved.get<String>(ACTIVE_PRESET_LINE).orEmpty(),
                change = builtIn(saved[ACTIVE_PRESET_KEY])?.change,
                key = saved[ACTIVE_PRESET_KEY],
            )
        }
    )
        private set

    private fun updateActivePreset(preset: ActivePreset?) {
        activePreset = preset
        saved[ACTIVE_PRESET_NAME] = preset?.name
        saved[ACTIVE_PRESET_LINE] = preset?.originalLine
        saved[ACTIVE_PRESET_ID] = preset?.id
        saved[ACTIVE_PRESET_KEY] = preset?.key
    }

    /** the place of the built-in presets: by the language and the country of the device (holidates-regions), not by the language chosen for the app */
    val region: RegionPlace
        get() = AppLanguage.ofDevice(app).let { regionOf(it.language, it.country) }

    /** the clock of the built-in presets; a test sets its own */
    internal var now: () -> java.time.ZonedDateTime = java.time.ZonedDateTime::now

    /** the built-in presets as the page lays them out; what a tile runs is [lineNow] */
    fun presetsForNow(): List<MadePreset> = makePresets(Today(now(), region))

    /** the line of a built-in preset for the moment of the press: the page may have been drawn hours or days ago */
    fun lineNow(preset: Preset): String = preset.make(Today(now(), region))

    /** where a command is when it does not say it: the region of the device, the prime meridian without one */
    val defaultPlace: Place get() = region.let { Place(it.longitude, it.latitude, it.altitude) }

    private fun builtIn(key: String?): Preset? = key?.let { PRESETS.firstOrNull { p -> p.key == it } }

    /**
     * The preset a run of the history came from; null if it had none. A run of before 23.12.2026 has only the name: a built-in
     * preset if the line is its own, else the user's one of this name, but only if there is just one, else none: "Save" would
     * write over the wrong one.
     */
    fun presetOf(run: RunRow): ActivePreset? {
        val name = run.presetName ?: return null
        val titled = PRESETS.filter { app.getString(it.title) == name }
        val made = builtIn(run.presetKey) ?: titled.firstOrNull { run.presetId == null && it.makes(run.line, region) }
        if (made != null) return ActivePreset(null, app.getString(made.title), run.line, made.change, made.key)
        val own = commands.value.let { all -> if (run.presetId != null) all.find { it.id == run.presetId } else all.filter { it.name == name }.singleOrNull() }
        // a deleted one keeps its id: "Save" makes it anew
        return ActivePreset(own?.id ?: run.presetId, own?.name ?: name, run.line, titled.firstOrNull()?.change)
    }

    /** the title of a run: a built-in preset in the language of now, one of the user's own as it was called then; null if it had none */
    fun titleOf(run: RunRow): String? = builtIn(run.presetKey)?.let { app.getString(it.title) } ?: run.presetName

    /**
     * A line brought into the builder from elsewhere (history, output, a tile). The banner of the preset stays only if
     * the line is that preset's: otherwise "Save" would write a foreign line over it. A tile, or a run made from a [preset], brings its own.
     */
    fun open(line: String, preset: ActivePreset? = null) {
        if (preset != null) updateActivePreset(preset) else if (activePreset?.originalLine != line) updateActivePreset(null)
        edit(line)
    }

    fun clearActivePreset() {
        updateActivePreset(null)
    }

    fun resetActivePreset() {
        val current = activePreset ?: return
        edit(current.originalLine)
    }

    fun saveActivePreset(line: String) {
        val current = activePreset ?: return
        val trimmedLine = line.trim()
        scope.launch {
            val all = memory.commands().first()
            // by its id; a built-in one becomes the user's own of the same name. Two of that name: neither is known to be meant, a new one is made
            val existing = if (current.id != null) all.find { it.id == current.id }
            else all.filter { it.name.equals(current.name, ignoreCase = true) }.singleOrNull()
            val id = if (existing != null) {
                memory.update(existing.copy(line = trimmedLine))
                existing.id
            } else {
                memory.insert(CommandRow(name = current.name, line = trimmedLine, position = (all.maxOfOrNull { it.position } ?: 0) + 1))
            }
            updateActivePreset(current.copy(id = id, originalLine = trimmedLine, key = null))
        }
    }

    /** only a preset of the user's own: a built-in one has no id and nothing to delete */
    fun deleteActivePreset() {
        val commandId = activePreset?.id ?: return
        scope.launch {
            memory.deleteCommand(commandId)
            updateActivePreset(null)
        }
    }

    fun generateSuggestedPresetName(baseName: String, context: android.content.Context): String {
        val builtinNames = PRESETS.map { context.getString(it.title) }.toSet()
        val userNames = commands.value.map { it.name }.toSet()
        return generateSuggestedPresetName(baseName, builtinNames, userNames)
    }

    /** "Save as preset": the line as typed, without the ephemeris the screen adds */
    fun save(name: String, line: String) {
        val trimmedName = name.trim()
        val trimmedLine = line.trim()
        scope.launch {
            val newId = memory.insert(CommandRow(name = trimmedName, line = trimmedLine, position = (commands.value.maxOfOrNull { it.position } ?: 0) + 1))
            updateActivePreset(ActivePreset(newId, trimmedName, trimmedLine, activePreset?.change))
        }
    }

    fun pin(command: CommandRow) = remembering { update(command.copy(pinned = !command.pinned)) }
    fun rename(command: CommandRow, name: String) {
        val new = name.trim().ifEmpty { command.name }
        // it may be the one in the builder, whose banner has the name
        activePreset?.takeIf { it.id == command.id }?.let { updateActivePreset(it.copy(name = new)) }
        remembering { update(command.copy(name = new)) }
    }
    fun resize(command: CommandRow) = remembering { update(command.copy(size = if (command.size == 1) 2 else 1)) }
    fun forget(command: CommandRow) = remembering { deleteCommand(command.id) }

    /**
     * Stage 7: a tile moves one place earlier (-1) or later (+1) among the tiles of its group (pinned or not), by menu,
     * so that a remote can do it too. The group is numbered anew: old rows may share a position.
     */
    fun move(command: CommandRow, by: Int) {
        val all = commands.value
        val from = all.indexOfFirst { it.id == command.id }
        moved(all, from, from + by) { it.pinned }?.let(::reorder)
    }

    /**
     * Stage 6: the tiles in the order shown after a drag by touch (or [move]); each group is numbered anew from 0,
     * in one write, only the rows whose place changed.
     */
    fun reorder(order: List<CommandRow>) = remembering {
        val changed = order.groupBy { it.pinned }.values.flatMap { group ->
            group.mapIndexedNotNull { i, c -> c.copy(position = i).takeIf { c.position != i } }
        }
        if (changed.isNotEmpty()) update(changed)
    }

    private val importState = MutableStateFlow(ImportState())
    val imports = importState.asStateFlow()

    private val filesState = MutableStateFlow<List<EpheFile>?>(null)
    val files = filesState.asStateFlow()

    private val helpState = MutableStateFlow<OutputText?>(null)
    val help = helpState.asStateFlow()

    fun edit(line: String) {
        draft = line
        saved[DRAFT] = line
    }

    /**
     * The time zone the builder shows the time in; null = UT. The command itself always says `-ut`: the zone
     * belongs to the screen, not to swetest. Until another is picked it is that of the region (21.12.2026, the author).
     */
    val zone: String? get() = when (val z = pickedZone) {
        null -> region.zone
        "" -> null
        else -> z
    }

    /** "" = UT, null = nothing picked */
    private var pickedZone by mutableStateOf(saved.get<String>(ZONE))

    fun showIn(zone: String?) {
        pickedZone = zone.orEmpty()
        saved[ZONE] = pickedZone
    }

    /** the clock of "only the changes": the zone of the builder, else of the region. The output itself is never rewritten (21.12.2026, the author) */
    val changesZone: ZoneId get() = WallTime.zone(zone ?: region.zone) ?: ZoneOffset.UTC


    /**
     * What is open on the sections. Not `rememberSaveable` in the pages: its key depends on the place in the layout,
     * and a split screen moves a page between the pair, the rail and the pager, which would close the card.
     */
    var openCard by mutableStateOf(saved.get<String>(OPEN_CARD)?.let(Card::valueOf))
        private set
    var lineOpen by mutableStateOf(saved.get<Boolean>(LINE_OPEN) ?: true)
        private set
    var outputSize by mutableIntStateOf(saved.get<Int>(OUTPUT_SIZE) ?: 12)
        private set
    var kept by mutableStateOf(saved.get<String>(KEPT)?.let(Kept::valueOf) ?: Kept.Runs)
        private set

    fun open(card: Card?) {
        openCard = card
        saved[OPEN_CARD] = card?.name
    }

    fun openLine(open: Boolean) {
        lineOpen = open
        saved[LINE_OPEN] = open
    }

    fun resizeOutput(by: Int) {
        outputSize = (outputSize + by).coerceIn(6, 28)
        saved[OUTPUT_SIZE] = outputSize
    }

    fun showKept(what: Kept) {
        kept = what
        saved[KEPT] = what.name
    }

    /** what the rules know of this device */
    fun env(): Env = Env(
        files = files.value?.map { it.path.substringAfterLast('/') }?.toSet().orEmpty(),
        engine = when (engine.value) {
            Engine.Moshier -> Ephemeris.Moshier
            Engine.Jpl -> Ephemeris.Jpl()
            else -> Ephemeris.Swiss
        },
        place = defaultPlace,
    )

    /** A card changed something: the line is read, changed and written again, so the line stays the truth. */
    fun change(how: (CommandState) -> CommandState) {
        val now = Parser.parse(draft).state
        val wanted = how(now).let {
            // without a place swetest would take Greenwich for an event or a local time; the positions ask for theirs
            if (it.place == null && it.task !is Task.Positions && Catalog.Part.Place in Catalog.parts(it)) it.copy(place = defaultPlace) else it
        }
        val next = Rules.check(wanted, env()).state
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
        scope.launch { app.settings.setEngine(engine) }
    }

    fun retryEphe() = app.prepareEphe()

    /** Never blocks: the run waits for the files, then for the earlier runs, on the thread of the runner. */
    fun run(line: String, preset: ActivePreset? = null) {
        val typed = CommandLine.parse(line)
        val shown = CommandLine.display(typed)
        // also "Run as written", the history and the user's own tiles: such a day would kill the process, not just the run
        Rules.wildDay(Parser.parse(typed).state)?.let { day ->
            outputState.update { it.copy(finished = Finished(shown, null, -1, 0, app.getString(R.string.note_BadDate, "JD $day"), preset)) }
            return
        }
        outputState.update { it.copy(running = it.running + shown) }
        scope.launch {
            val finished = try {
                val args = effective(typed)
                val result = app.runner.run(args)
                val full = CommandLine.display(args)
                remember(full, typed, result, preset)
                Finished(full, splitOutput(result.text), result.exitCode, result.millis, preset = preset)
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
        scope.launch {
            helpState.value = try {
                splitOutput(app.runner.run(listOf("-h")).text)
            } catch (e: LinkageError) {
                Log.e(CliApplication.TAG, "help", e)
                splitOutput(e.toString())
            }
        }
    }

    fun loadFiles() {
        scope.launch {
            app.awaitEphe()
            filesState.value = withContext(Dispatchers.IO) { app.ephe.list() }
        }
    }

    val downloads: StateFlow<DownloadList> = app.downloads.flow.stored(DownloadList())
    val freeSpace: Long get() = app.ephe.free

    init {
        scope.launch {
            downloads.map { it.done }.distinctUntilChanged().filter { it.isNotEmpty() }.collect { loadFiles() }
        }
    }

    private val askState = MutableStateFlow<DownloadAsk?>(null)
    val asked = askState.asStateFlow()
    private var asking: Job? = null

    /** Shows what would be downloaded; the size of an asteroid is asked from its server. @param jpl goes to the line */
    fun ask(files: List<CatalogFile>, jpl: String? = null) {
        asking?.cancel()
        askState.value = DownloadAsk(files, jpl, loading = true)
        asking = scope.launch {
            askState.value = try {
                val sized = files.map { app.downloader.sized(it) }
                val network = app.getSystemService(ConnectivityManager::class.java)
                val need = sized.sumOf { it.size - app.downloader.arrived(it.path) }
                DownloadAsk(
                    sized, jpl,
                    metered = network.isActiveNetworkMetered, online = network.activeNetwork != null,
                    fits = withContext(Dispatchers.IO) { app.ephe.fits(need) },
                )
            } catch (e: DownloadException) {
                Log.w(CliApplication.TAG, "size", e)
                DownloadAsk(files, jpl, problem = e.problem)
            }
        }
    }

    fun askAsteroid(number: Int, short: Boolean = true) {
        EpheCatalog.asteroid(number, short)?.let { ask(listOf(it)) }
    }

    fun dismissAsk() {
        asking?.cancel()
        askState.value = null
    }

    /** the user has agreed. @param free wait for a network that costs nothing */
    fun download(free: Boolean) {
        val ask = askState.value ?: return
        dismissAsk()
        ask.files.forEach { app.downloads.start(it, free) }
        ask.jpl?.let(::useJpl)
    }

    fun cancel(list: List<Download>) {
        scope.launch { list.forEach { app.downloads.cancel(it) } }
    }

    /** "-ejpl" alone means DE441: another file is named in the line */
    fun useJpl(file: String) = change { it.copy(ephemeris = Ephemeris.Jpl(file)) }

    fun delete(path: String) {
        scope.launch {
            try {
                withContext(Dispatchers.IO) { app.ephe.delete(path) }
            } catch (e: IOException) {
                importState.update { it.copy(messages = it.messages + (e.message ?: e.toString())) }
            }
            loadFiles()
        }
    }

    fun import(uris: List<Uri>) {
        if (uris.isEmpty() || importState.value.active != null) return
        importState.value = ImportState(active = "")
        scope.launch {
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
            val input = app.contentResolver.openInputStream(uri) ?: throw StoreException(StoreProblem.NotOpened, "Cannot open $name")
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
            app.getString(R.string.import_failed, name, app.describe(e))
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

    private fun remember(line: String, typed: List<String>, result: SwetestResult, preset: ActivePreset?) {
        val at = System.currentTimeMillis()
        val zone = zone
        scope.launch {
            memory.insert(RunRow(line = line, at = at, millis = result.millis, exitCode = result.exitCode, presetName = preset?.name, presetId = preset?.id, presetKey = preset?.key))
            memory.trimRuns(HISTORY_LIMIT)
            // a place or a moment is kept only when swetest took the line
            if (result.exitCode == 0) {
                val found = withContext(Dispatchers.Default) { Recall.of(CommandLine.display(typed)) }
                found.place?.let { memory.usePlace(it.longitude, it.latitude, it.altitude, null, at) }
                found.momentArgs?.let { memory.useMoment(it, zone, at) }
            }
        }
    }

    private suspend fun splitOutput(text: String) = withContext(Dispatchers.Default) { OutputText.of(text) }

    companion object {
        /** more than this over a network that costs money is asked about */
        const val BIG_DOWNLOAD = 20L * 1000 * 1000
        private const val DRAFT = "draft"
        private const val ZONE = "zone"
        private const val ACTIVE_PRESET_ID = "active_preset_id"
        private const val ACTIVE_PRESET_NAME = "active_preset_name"
        private const val ACTIVE_PRESET_KEY = "active_preset_key"
        private const val ACTIVE_PRESET_LINE = "active_preset_line"
        private const val OPEN_CARD = "open_card"
        private const val LINE_OPEN = "line_open"
        private const val OUTPUT_SIZE = "output_size"
        private const val KEPT = "kept"
        private const val BEFORE_TASK = "before_task"
        private const val AFTER_TASK = "after_task"
        private const val DEFAULT_LINE = "swetest -b1.1.2000 -ut12:00:00 -p0123456789t -fPZRS"
        private const val HISTORY_LIMIT = 200
        private const val PROGRESS_STEP = 1L shl 20

        fun generateSuggestedPresetName(baseName: String, builtinNames: Set<String>, userNames: Set<String>): String {
            val allNames = builtinNames + userNames
            val cleanBase = baseName.replace(Regex("""\s*\(\d+\)$"""), "").trim()
            if (cleanBase !in allNames) return cleanBase
            var index = 1
            while (true) {
                val candidate = "$cleanBase ($index)"
                if (candidate !in allNames) return candidate
                index++
            }
        }
    }
}
