package org.swisseph.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import swisseph.R

@Composable
fun OutputPage(
    vm: CliViewModel,
    isTv: Boolean,
    onRun: (String, ActivePreset?) -> Unit,
    onEdit: (String, ActivePreset?) -> Unit,
    takeFocus: Boolean = false,
    onFocusTaken: () -> Unit = {},
) {
    val state by vm.output.collectAsStateWithLifecycle()
    val done = state.finished
    val size = vm.outputSize
    // [takeFocus]: a run brought the page; once the result is in, a remote lands on its text
    val linesFocus = remember { FocusRequester() }
    val repeatFocus = remember { FocusRequester() }
    val inputMode = LocalInputModeManager.current
    val idle = state.running.isEmpty()
    val output = done?.output
    // 21.12.2026: a table with a step shows, on demand, only the rows where something changes
    val possible = remember(done) { if (output != null) Changes.possible(done.line, output.text) else emptyList() }
    var change by remember(done) { mutableStateOf(done?.preset?.change?.takeIf { it in possible }) }
    // 22.12.2026 (the author): what the command does, in words, while it is the one a preset makes
    val resources = LocalResources.current
    // a built-in one by its key, whatever the language; one of the user's own, or an old run, by the name
    val from: (Preset) -> Boolean = { p -> done?.preset?.let { if (it.key != null) p.key == it.key else resources.getString(p.title) == it.name } == true }
    val preset = remember(done, resources) {
        if (output == null) null else Explain.presetOf(done.line, vm.region, from)
    }
    // the tithis have no "-sid" in their line: they are the same in both zodiacs, only the words differ, by the tile they come from
    val sidereal = remember(done, resources) {
        done != null && ("-sid" in done.line || (preset ?: PRESETS.firstOrNull(from))?.set == PresetSet.Sidereal)
    }
    val names = changeNames(sidereal)
    val note = stringResource(
        when {
            change?.transit == true -> R.string.changes_note_transits
            change == Change.Lagna -> R.string.changes_note_lagna
            else -> R.string.changes_note
        },
        "UT",
    )
    // 22.12.2026 (the author): "lines: 5484" above 36 events needs a word on where the others are and why
    val hidden = change?.let { stringResource(R.string.changes_hidden, output?.lines?.size ?: 0, stringResource(changeName(it, sidereal))) }
    val explained = if (preset != null && done != null) explanation(preset, done.line, change, names, sidereal) else null
    val about = listOfNotNull(explained, hidden, note.takeIf { change != null })
    // a table of 150 years takes a while to read: not on the main thread
    var shown by remember(done) { mutableStateOf<Shown?>(null) }
    LaunchedEffect(done, change) {
        val what = change
        if (output != null) shown = withContext(Dispatchers.Default) {
            if (what == null) Shown(output, output.text, null, null) else {
                val events = Changes.format(output.text, what, names, null)
                val head = about.flatMap { it.lines() }.joinToString("\n") { Changes.folded(it) }
                Shown(OutputText.of(events), "$head\n\n$events", what, if (events.isEmpty()) 0 else events.lines().size)
            }
        }
    }
    val ready = output == null || shown != null
    LaunchedEffect(takeFocus, done, idle, ready) {
        if (takeFocus && idle && done != null && ready) {
            if (inputMode.inputMode == InputMode.Keyboard) {
                runCatching { (if (done.output != null) linesFocus else repeatFocus).requestFocus() }
            }
            onFocusTaken()
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (state.running.isNotEmpty()) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            if (done != null) Text(
                stringResource(R.string.output_running, state.running.first()),
                Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            if (state.running.size > 1) {
                Text(
                    stringResource(R.string.output_queue, state.running.size - 1),
                    Modifier.padding(horizontal = 16.dp),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        // always there: only a text that changes in place is said by itself, a new one is not
        Summary(done, shown?.events, state.running.firstOrNull())
        if (done != null) {
            Actions(
                shown?.copy.orEmpty(),
                repeatFocus,
                onRepeat = { onRun(done.line, done.preset) },
                onEdit = { onEdit(done.line, done.preset) },
                onSize = vm::resizeOutput,
            )
            shown?.let { s ->
                if (possible.isNotEmpty()) ChangeChips(possible, change, sidereal) { change = it }
                // a new result starts at its beginning
                key(done, s.change) { Lines(s.text, isTv, size, linesFocus, about) }
            }
        }
    }
}

/**
 * What the page shows: the output as swetest wrote it, or only its [change]s, so many [events].
 *
 * @param copy what goes to the clipboard or a file: the events with the notes about them, the output of swetest untouched
 */
private class Shown(val text: OutputText, val copy: String, val change: Change?, val events: Int?)

@Composable
private fun ChangeChips(possible: List<Change>, change: Change?, sidereal: Boolean, onChange: (Change?) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("changes"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.changes_only), style = MaterialTheme.typography.labelMedium)
        possible.forEach { c ->
            FilterChip(selected = c == change, onClick = { onChange(if (c == change) null else c) }, label = { Text(stringResource(changeName(c, sidereal))) })
        }
    }
}

@Composable
private fun changeNames(sidereal: Boolean = false) = ChangeNames(
    signs = stringArrayResource(if (sidereal) R.array.names_rashis else R.array.names_signs).toList(),
    nakshatras = stringArrayResource(R.array.names_nakshatras).toList(),
    tithis = stringArrayResource(R.array.names_tithis).toList(),
    karanas = stringArrayResource(R.array.names_karanas).toList(),
    yogas = stringArrayResource(R.array.names_yogas).toList(),
    phases = stringArrayResource(R.array.names_phases).toList(),
    motion = stringArrayResource(R.array.names_motion).toList(),
    ketu = stringResource(if (sidereal) R.string.name_ketu else R.string.name_south_node),
    rahu = stringResource(if (sidereal) R.string.name_rahu else R.string.name_north_node),
    bodies = bodyWords(sidereal),
    conjunction = stringResource(R.string.event_conjunction),
    opposition = stringResource(R.string.event_opposition),
    sextile = stringResource(R.string.aspect_sextile),
    square = stringResource(R.string.aspect_square),
    trine = stringResource(R.string.aspect_trine),
    drishtiOf = stringResource(R.string.event_drishti),
    combust = stringResource(if (sidereal) R.string.event_combust_sidereal else R.string.event_combust),
    war = stringResource(if (sidereal) R.string.event_war_sidereal else R.string.event_war),
    winnerOf = stringResource(R.string.event_winner),
    sadeSati = stringResource(R.string.event_sade_sati),
    returned = stringResource(R.string.event_return),
)

/** the places of `R.array.body_names` under the names of swetest */
private val SWETEST_NAMES = mapOf(
    "Sun" to 0, "Moon" to 1, "Mercury" to 2, "Venus" to 3, "Mars" to 4, "Jupiter" to 5, "Saturn" to 6, "Uranus" to 7, "Neptune" to 8,
    "Pluto" to 9, "mean Apogee" to 12, "osc. Apogee" to 13, "intp. Apogee" to 14, "intp. Perigee" to 15, "Earth" to 16, "Chiron" to 17,
    "Pholus" to 18, "Ceres" to 19, "Pallas" to 20, "Juno" to 21, "Vesta" to 22,
)

/** the grahas have names of their own in the sidereal zodiac; the rest is the same in both */
@Composable
private fun bodyWords(sidereal: Boolean): Map<String, String> {
    val words = stringArrayResource(R.array.body_names)
    return SWETEST_NAMES.mapValues { words[it.value] } + if (!sidereal) mapOf("Ascendant" to stringResource(R.string.name_ascendant)) else mapOf(
        "Sun" to stringResource(R.string.name_sun_sidereal),
        "Moon" to stringResource(R.string.name_moon_sidereal),
        "Mercury" to stringResource(R.string.name_mercury_sidereal),
        "Venus" to stringResource(R.string.name_venus_sidereal),
        "Mars" to stringResource(R.string.name_mars_sidereal),
        "Jupiter" to stringResource(R.string.name_jupiter_sidereal),
        "Saturn" to stringResource(R.string.name_saturn_sidereal),
        "Ascendant" to stringResource(R.string.name_ascendant_sidereal),
    )
}

@Composable
private fun Summary(done: Finished?, events: Int?, running: String?) {
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
        done?.preset?.let { Text(it.name, Modifier.testTag("output_preset"), style = MaterialTheme.typography.titleMedium) }
        if (done != null) Text(
            done.line,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (done == null) {
                if (running == null) stringResource(R.string.output_empty) else stringResource(R.string.output_running, running)
            } else stringResource(R.string.output_summary, done.millis, done.exitCode, done.output?.lines?.size ?: 0) +
                events?.let { " · " + stringResource(R.string.output_events, it) }.orEmpty(),
            (if (done == null) Modifier else Modifier.testTag("summary")).semantics { liveRegion = LiveRegionMode.Polite },
            style = if (done == null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        (done?.output?.warnings.orEmpty() + listOfNotNull(done?.error)).forEach {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, maxLines = 3)
        }
    }
}

@Composable
private fun Actions(text: String, first: FocusRequester, onRepeat: () -> Unit, onEdit: () -> Unit, onSize: (Int) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch { save(context, uri, text) }
    }
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onRepeat, Modifier.focusRequester(first)) { Icon(painterResource(R.drawable.ic_repeat), stringResource(R.string.action_repeat)) }
        IconButton(onClick = onEdit) { Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.action_edit)) }
        IconButton(onClick = { copy(context, text) }, enabled = text.isNotEmpty()) {
            Icon(painterResource(R.drawable.ic_copy), stringResource(R.string.action_copy))
        }
        IconButton(
            onClick = {
                try {
                    save.launch("swetest.txt")
                } catch (_: ActivityNotFoundException) {
                    toast(context, R.string.no_app)
                }
            },
            enabled = text.isNotEmpty(),
        ) { Icon(painterResource(R.drawable.ic_save), stringResource(R.string.action_save)) }
        val smaller = stringResource(R.string.action_smaller)
        val larger = stringResource(R.string.action_larger)
        TextButton(onClick = { onSize(-1) }, Modifier.semantics { contentDescription = smaller }) { Text("A−") }
        TextButton(onClick = { onSize(1) }, Modifier.semantics { contentDescription = larger }) { Text("A+") }
    }
}

/**
 * Up to 8 MB of text: only the visible rows are laid out. The arrows of a remote scroll by most of a screen.
 *
 * @param about words above the text; they wrap and scroll away with it
 */
@Composable
fun Lines(output: OutputText, isTv: Boolean, fontSize: Int, focus: FocusRequester? = null, about: List<String> = emptyList()) {
    val style = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontSize = fontSize.sp,
        lineHeight = (fontSize * 1.35f).sp,
        color = MaterialTheme.colorScheme.onSurface,
    )
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val column = remember(style, density) { measurer.measure("0".repeat(100), style).size.width / 100f }
    val list = rememberLazyListState()
    val across = rememberScrollState()
    val scope = rememberCoroutineScope()
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .border(3.dp, if (focused) MaterialTheme.colorScheme.primary else Color.Transparent)
            .onKeyEvent { event ->
                val down = when (event.key) {
                    Key.DirectionDown, Key.PageDown -> 1
                    Key.DirectionUp, Key.PageUp -> -1
                    else -> 0
                }
                val right = when (event.key) {
                    Key.DirectionRight -> 1
                    Key.DirectionLeft -> -1
                    else -> 0
                }
                // at the edge the key is left to the focus search, otherwise nobody could leave
                val can = when {
                    down > 0 -> list.canScrollForward
                    down < 0 -> list.canScrollBackward
                    right > 0 -> across.canScrollForward
                    right < 0 -> across.canScrollBackward
                    else -> false
                }
                if (can && event.type == KeyEventType.KeyDown) scope.launch {
                    if (down != 0) list.animateScrollBy(down * 0.8f * list.layoutInfo.viewportSize.height)
                    else across.animateScrollBy(right * 0.8f * across.viewportSize)
                }
                can
            }
            .then(if (focus != null) Modifier.focusRequester(focus) else Modifier)
            .focusable(interactionSource = interaction)
            .padding(horizontal = 12.dp),
    ) {
        val page = maxWidth
        val width = max(maxWidth, with(density) { (column * (output.widest + 2)).toDp() })
        val lines = @Composable {
            LazyColumn(Modifier.width(width).testTag("lines"), list) {
                if (about.isNotEmpty()) item {
                    Column(Modifier.width(page).padding(bottom = 8.dp).testTag("about"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        about.forEachIndexed { i, text ->
                            Text(
                                text,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (i == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                items(output.lines) { Text(it, style = style, softWrap = false, maxLines = 1) }
            }
        }
        Box(Modifier.fillMaxSize().horizontalScroll(across)) {
            // selecting needs a finger; for a remote the container would only be one more stop of the focus
            if (isTv) lines() else SelectionContainer { lines() }
        }
    }
}

@Composable
fun HelpScreen(vm: CliViewModel, isTv: Boolean) {
    LaunchedEffect(Unit) { vm.loadHelp() }
    val help by vm.help.collectAsStateWithLifecycle()
    val text = help
    if (text == null) LinearProgressIndicator(Modifier.fillMaxWidth()) else Lines(text, isTv, 12)
}

/** the clipboard goes through Binder, whose transactions are limited to 1 MB for the whole process */
private const val CLIPBOARD_LIMIT = 200_000

private fun copy(context: Context, text: String) {
    if (text.length > CLIPBOARD_LIMIT) {
        toast(context, R.string.copy_too_large)
        return
    }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("swetest", text))
    // Android 13 and later show the copied text themselves
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) toast(context, R.string.copied)
}

private suspend fun save(context: Context, uri: Uri, text: String) {
    val ok = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } != null
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
    toast(context, if (ok) R.string.saved else R.string.save_failed)
}

internal fun toast(context: Context, text: Int) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
