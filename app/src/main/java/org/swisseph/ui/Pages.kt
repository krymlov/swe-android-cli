package org.swisseph.ui

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import org.swisseph.builder.Parser
import org.swisseph.builder.TimeScale
import org.swisseph.builder.Writer
import org.swisseph.data.CommandRow
import org.swisseph.data.MomentRow
import org.swisseph.data.PlaceRow
import swisseph.R
import org.swisseph.runner.CommandLine
import org.swisseph.runner.Engine

private val GAP = 10.dp
private val MIN_TILE_WIDTH = 150.dp
/** times the font scale: at 2.0 a 360 dp phone gets one column, not two that break words in half */
private val MIN_TILE_WIDTH_PER_SCALE = 120.dp
private const val MAX_COLUMNS = 4
private const val MAX_COLUMNS_TV = 6

@Composable
fun PresetsPage(vm: CliViewModel, isTv: Boolean, firstFocus: FocusRequester, onRun: (String, ActivePreset?) -> Unit, onEdit: (String, ActivePreset?) -> Unit) {
    val stored by vm.commands.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<CommandRow?>(null) }
    val grid = rememberLazyGridState()
    val drag = remember(grid) { TileDrag(grid) }
    // the memory has the order the finger left: the grid shows the memory again
    LaunchedEffect(stored) { if (drag.key == null) drag.settle() }
    val mine = drag.order ?: stored
    val storedNow by rememberUpdatedState(stored)
    val haptic = LocalHapticFeedback.current
    val edge = with(LocalDensity.current) { 56.dp.toPx() }
    val mineKey: (CommandRow) -> Any = { "mine_${it.id}" }
    // at the top the top stays in view: the memory answers after the first frame, and the grid would otherwise keep the
    // first tile it saw there and hide the tiles of the user's own above it
    // once for each change of the tiles, and without reading the position for the composition: asked at every drawing of the page,
    // the scroll drew the page again, without end (23.12.2026)
    remember(mine, vm.showTropicalPresets, vm.showSiderealPresets, vm.showSystemPresets, vm.showHiddenPresets, vm.hiddenPresets) {
        Snapshot.withoutReadObservation {
            if (grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0) grid.requestScrollToItem(0)
        }
        true
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth - GAP * 2
        val tile = maxOf(MIN_TILE_WIDTH, MIN_TILE_WIDTH_PER_SCALE * LocalDensity.current.fontScale)
        val columns = ((width + GAP) / (tile + GAP)).toInt()
            .coerceIn(if (tile > MIN_TILE_WIDTH) 1 else 2, if (isTv) MAX_COLUMNS_TV else MAX_COLUMNS)
            // two halves: tropical and sidereal
            .let { if (it == 1) 1 else it / 2 * 2 }
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.testTag("presets"),
            state = grid,
            contentPadding = PaddingValues(GAP),
            horizontalArrangement = Arrangement.spacedBy(GAP),
            verticalArrangement = Arrangement.spacedBy(GAP),
        ) {
            // stage 6: the user's own presets first, the pinned ones before them
            if (mine.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Label(stringResource(R.string.presets_mine), heading = true) }
            itemsIndexed(mine, key = { _, it -> mineKey(it) }, span = { _, it -> GridItemSpan(it.size.coerceAtMost(maxLineSpan)) }) { index, c ->
                val preset = ActivePreset(c.id, c.name, c.line)
                val key = mineKey(c)
                val dragging = drag.key == key
                // stage 6: by touch, a handle; a remote (and TalkBack) keeps "Earlier" / "Later" in the menu
                val handle: (@Composable () -> Unit)? = if (isTv || mine.count { it.pinned == c.pinned } < 2) null else {
                    {
                        Box(
                            Modifier
                                .width(30.dp)
                                .fillMaxHeight()
                                .testTag("drag_${c.id}")
                                .pointerInput(c.id) {
                                    detectDragGestures(
                                        onDragStart = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            drag.begin(key, storedNow)
                                        },
                                        onDrag = { change, by -> change.consume(); drag.drag(by, edge, mineKey) },
                                        onDragEnd = {
                                            val order = drag.end()
                                            if (order == null || order.map { it.id } == storedNow.map { it.id }) drag.settle()
                                            else vm.reorder(order)
                                        },
                                        onDragCancel = { drag.end(); drag.settle() },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(painterResource(R.drawable.ic_drag), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Box(
                    Modifier
                        .animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = if (dragging) null else androidx.compose.animation.core.spring())
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            val o = drag.offset(key)
                            translationX = o.x
                            translationY = o.y
                            if (dragging) { shadowElevation = 12.dp.toPx(); shape = RoundedCornerShape(20.dp); clip = false }
                        },
                ) {
                CommandCard(
                    title = c.name,
                    line = c.line,
                    note = if (c.pinned) stringResource(R.string.pinned) else null,
                    // 21.12.2026 (author): a tap runs and shows the output; the editing is a long press or the menu, no pencil
                    onRun = { onRun(c.line, preset) },
                    onEdit = { onEdit(c.line, preset) },
                    focus = if (index == 0) firstFocus else null,
                    showLine = false,
                    showEditIcon = false,
                    // 26.12.2026 (author): no "⋮" on a tile; the same is in the banner of the builder, and here for a screen reader
                    spoken = ownPresetActions(vm, c, mine) { renaming = c } + (stringResource(R.string.act_delete) to { vm.forget(c) }),
                    handle = handle,
                )
                }
            }
            // the halves start on a line of their own: after an odd row of the user's tiles they would change sides
            val left = mineRowRest(mine.map { it.size }, columns)
            if (left > 0) item(span = { GridItemSpan(left) }, key = "mine_rest") { Spacer(Modifier) }
            // 21.12.2026 (author): on the left only the tropical presets, on the right only the sidereal ones
            // 26.12.2026 (author): without those put away, unless the menu asks for them too
            val away = vm.hiddenPresets
            val allMade = vm.presetsForNow().filter { vm.showHiddenPresets || it.preset.key !in away }
            // 23.12.2026 (author): the checks have a switch, and so a section, of their own below the two zodiacs
            val (allChecks, ofZodiacs) = allMade.partition { it.preset.set == PresetSet.Checks }
            val checks = if (vm.showSystemPresets) allChecks else emptyList()
            val made = ofZodiacs.filter { m ->
                if (m.sidereal) vm.showSiderealPresets else vm.showTropicalPresets
            }
            val place = vm.region.name
            val first = made.firstOrNull { !it.sidereal } ?: made.firstOrNull() ?: checks.firstOrNull()
            val tile: @Composable (MadePreset) -> Unit = { m ->
                val title = stringResource(m.preset.title)
                // made anew at each press: "now" and "today" are not those of the drawing of the page
                fun press(what: (String, ActivePreset?) -> Unit) {
                    val line = vm.lineNow(m.preset)
                    what(line, ActivePreset(null, title, line, m.preset.change, m.preset.key))
                }
                val open = { press(onEdit) }
                val hidden = m.preset.key in away
                CommandCard(
                    title = title,
                    line = m.line,
                    // a check has a place of its own
                    note = listOfNotNull(
                        stringResource(R.string.preset_hidden).takeIf { hidden },
                        place.takeIf { m.preset.source == null && ("-geopos" in m.line || "-house" in m.line) },
                    ).joinToString(" · "),
                    onRun = { press(onRun) },
                    onEdit = open,
                    focus = if (mine.isEmpty() && m === first) firstFocus else null,
                    showLine = false,
                    showEditIcon = false,
                    faded = hidden,
                    spoken = listOf(stringResource(if (hidden) R.string.act_unhide else R.string.act_hide) to { vm.hide(m.preset.key, !hidden) }),
                )
            }
            val showBoth = vm.showTropicalPresets && vm.showSiderealPresets
            val sides = if (showBoth) {
                listOf(
                    made.filter { !it.sidereal },
                    made.filter { it.sidereal },
                )
            } else {
                listOf(made)
            }
            val label: @Composable (Int) -> Unit = { sideIndex ->
                val isSidereal = if (showBoth) sideIndex == 1 else vm.showSiderealPresets
                val zodiac = stringResource(if (isSidereal) R.string.presets_sidereal else R.string.presets_tropical)
                Label(zodiac, heading = true)
            }

            if (columns == 1 || !showBoth) {
                sides.forEachIndexed { side, list ->
                    if (list.isNotEmpty()) {
                        item(key = "label_$side") { label(side) }
                        itemsIndexed(list, key = { index, it -> "single_${side}_${index}_${it.preset.title}" }) { _, it -> tile(it) }
                    }
                }
            } else {
                val half = columns / 2
                sides.indices.forEach { side -> item(span = { GridItemSpan(half) }, key = "label_$side") { label(side) } }
                val rows = sides.maxOf { (it.size + half - 1) / half }
                for (row in 0 until rows) sides.forEachIndexed { side, list ->
                    for (k in row * half until (row + 1) * half) {
                        val m = list.getOrNull(k)
                        item(key = if (m != null) "grid_${side}_${row}_${k}_${m.preset.title}" else "gap_${side}_${row}_${k}") {
                            if (m != null) tile(m) else Spacer(Modifier)
                        }
                    }
                }
            }
            if (mine.isEmpty() && made.isEmpty() && checks.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "none") { Empty(stringResource(R.string.presets_none)) }
            }
            if (checks.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "label_system") { Label(stringResource(R.string.presets_system), heading = true) }
                items(checks, key = { "system_${it.preset.key}" }) { tile(it) }
            }
        }
    }
    renaming?.let { c ->
        ValueDialog(
            stringResource(R.string.act_rename), c.name, null,
            read = { it.trim().takeIf { t -> t.isNotEmpty() } },
            onDone = { name -> vm.rename(c, name); renaming = null },
            onDismiss = { renaming = null },
        )
    }
}

/**
 * What can be done with a preset of the user's own besides running, editing and deleting it: "⋮" of the banner in the builder,
 * and the actions of its tile for a screen reader. Stage 7: the order too, so that a remote can change it.
 *
 * @param mine all of them in the order of the page
 */
@Composable
fun ownPresetActions(vm: CliViewModel, c: CommandRow, mine: List<CommandRow>, onRename: () -> Unit): List<Pair<String, () -> Unit>> {
    val index = mine.indexOfFirst { it.id == c.id }
    fun beside(by: Int) = index >= 0 && mine.getOrNull(index + by)?.pinned == c.pinned
    return listOfNotNull(
        stringResource(if (c.pinned) R.string.act_unpin else R.string.act_pin) to { vm.pin(c) },
        (stringResource(R.string.act_earlier) to { vm.move(c, -1) }).takeIf { beside(-1) },
        (stringResource(R.string.act_later) to { vm.move(c, 1) }).takeIf { beside(1) },
        stringResource(R.string.act_rename) to onRename,
        stringResource(if (c.size == 1) R.string.act_wider else R.string.act_narrower) to { vm.resize(c) },
    )
}

/** the cells left free in the last line of tiles of [sizes] columns each in a grid of [columns]; 0 if it is full */
internal fun mineRowRest(sizes: List<Int>, columns: Int): Int {
    var at = 0
    for (size in sizes) {
        val s = size.coerceIn(1, columns)
        // a tile that does not fit goes to the next line, as in LazyVerticalGrid
        if (at + s > columns) at = 0
        at = (at + s) % columns
    }
    return if (at == 0) 0 else columns - at
}

enum class Kept(val title: Int) { Runs(R.string.hist_runs), Places(R.string.hist_places), Moments(R.string.hist_moments) }

/** stage 6: the runs, places and moments the app keeps; the pinned and the starred first and kept by "Clear" */
@Composable
fun HistoryPage(vm: CliViewModel, onRun: (String, ActivePreset?) -> Unit, onEdit: (String, ActivePreset?) -> Unit, onBuilder: () -> Unit) {
    val history by vm.history.collectAsStateWithLifecycle()
    val places by vm.places.collectAsStateWithLifecycle()
    val moments by vm.moments.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val shown = vm.kept
    var clearing by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Any?>(null) }

    // what a remote pointed at goes away with the rows: the focus goes to the chosen filter, not to the first tab
    val filter = remember { FocusRequester() }
    var refocus by remember { mutableStateOf(false) }
    LaunchedEffect(history.size, places.size, moments.size) {
        if (refocus) { refocus = false; runCatching { filter.requestFocus() } }
    }
    LazyColumn(
        Modifier.fillMaxSize().testTag("history"),
        contentPadding = PaddingValues(GAP),
        verticalArrangement = Arrangement.spacedBy(GAP),
    ) {
        item {
            // one flow: with a large font "Clear history" moves to a line of its own instead of squeezing the chips
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                Kept.entries.forEach {
                    FilterChip(shown == it, { vm.showKept(it) }, { Text(stringResource(it.title)) }, (if (shown == it) Modifier.focusRequester(filter) else Modifier).testTag("kept_${it.name}"))
                }
                if (history.isNotEmpty() || places.isNotEmpty() || moments.isNotEmpty()) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { clearing = true }) { Text(stringResource(R.string.hist_clear)) }
                }
            }
        }
        when (shown) {
            Kept.Runs -> {
                if (history.isEmpty()) item { Empty(stringResource(R.string.history_empty)) }
                items(history, key = { "run_${it.id}" }) {
                    val ran = stringResource(
                        R.string.history_title,
                        DateUtils.formatDateTime(context, it.at, DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE),
                        it.millis,
                        it.exitCode,
                    ) + if (it.pinned) " · " + stringResource(R.string.pinned) else ""
                    // 21.12.2026 (author): the name of the preset and the command, no piece of the output
                    val title = vm.titleOf(it)
                    CommandCard(
                        title = title ?: ran,
                        line = it.line,
                        note = if (title != null) ran else null,
                        onRun = { onRun(it.line, vm.presetOf(it)) },
                        onEdit = { onEdit(it.line, vm.presetOf(it)) },
                        menu = listOf(
                            stringResource(if (it.pinned) R.string.act_unpin else R.string.act_pin) to { vm.pin(it) },
                            stringResource(R.string.act_delete) to { refocus = true; vm.forget(it) },
                        ),
                    )
                }
            }
            Kept.Places -> {
                if (places.isEmpty()) item { Empty(stringResource(R.string.hist_places_empty)) }
                items(places, key = { "place_${it.id}" }) {
                    KeptCard(
                        placeLabel(it), it.favorite, { vm.use(it); onBuilder() },
                        listOf(
                            stringResource(if (it.favorite) R.string.act_unfavorite else R.string.act_favorite) to { vm.favorite(it) },
                            stringResource(R.string.act_rename) to { renaming = it },
                            stringResource(R.string.act_delete) to { refocus = true; vm.forget(it) },
                        ),
                    )
                }
            }
            Kept.Moments -> {
                if (moments.isEmpty()) item { Empty(stringResource(R.string.hist_moments_empty)) }
                items(moments, key = { "moment_${it.id}" }) {
                    KeptCard(
                        momentLabel(it), it.favorite, { vm.use(it); onBuilder() },
                        listOf(
                            stringResource(if (it.favorite) R.string.act_unfavorite else R.string.act_favorite) to { vm.favorite(it) },
                            stringResource(R.string.act_rename) to { renaming = it },
                            stringResource(R.string.act_delete) to { refocus = true; vm.forget(it) },
                        ),
                    )
                }
            }
        }
    }

    if (clearing) {
        AlertDialog(
            onDismissRequest = { clearing = false },
            title = { Text(stringResource(R.string.hist_clear)) },
            text = { Text(stringResource(R.string.hist_clear_q)) },
            confirmButton = { TextButton(onClick = { refocus = true; vm.clearHistory(); clearing = false }) { Text(stringResource(R.string.hist_clear_ok)) } },
            dismissButton = { TextButton(onClick = { clearing = false }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
    when (val r = renaming) {
        is PlaceRow -> NameDialog(r.name.orEmpty(), { vm.rename(r, it) }) { renaming = null }
        is MomentRow -> NameDialog(r.name.orEmpty(), { vm.rename(r, it) }) { renaming = null }
    }
}

@Composable
private fun NameDialog(initial: String, onName: (String) -> Unit, onClose: () -> Unit) = ValueDialog(
    stringResource(R.string.act_rename), initial, stringResource(R.string.name_hint),
    read = { it },
    onDone = { onName(it); onClose() },
    onDismiss = onClose,
)

@Composable
private fun Empty(text: String) = Text(text, Modifier.padding(6.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

private fun degrees(v: Double, plus: Char, minus: Char) = Writer.num(kotlin.math.abs(v)) + "°" + if (v < 0) minus else plus

fun placeCoordinates(p: PlaceRow) =
    degrees(p.longitude, 'E', 'W') + " " + degrees(p.latitude, 'N', 'S') + if (p.altitude != 0.0) " " + Writer.num(p.altitude) + " m" else ""

fun placeLabel(p: PlaceRow) = p.name?.let { it + " · " + placeCoordinates(p) } ?: placeCoordinates(p)

/** on the clock of its zone; the options themselves are UT */
@Composable
fun momentLabel(m: MomentRow): String {
    val state = remember(m.args) { Parser.parse(m.args).state }
    val moment = if (m.zone != null && state.moment.scale == TimeScale.UT) momentSummary(state, m.zone) else m.args
    return (m.name?.let { "$it · " } ?: "") + moment
}

/** a remembered place or moment: a tap puts it into the line */
@Composable
private fun KeptCard(label: String, favorite: Boolean, onUse: () -> Unit, menu: List<Pair<String, () -> Unit>>) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh),
        border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                (if (favorite) "★ " else "") + label,
                Modifier.weight(1f).clickable(onClickLabel = stringResource(R.string.act_use), onClick = onUse).sayStarred(label, favorite).padding(14.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            MoreMenu(label, menu)
        }
    }
}

/** ⋮ with the actions of one card */
@Composable
fun MoreMenu(title: String, menu: List<Pair<String, () -> Unit>>) {
    if (menu.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        val more = stringResource(R.string.act_more, title)
        IconButton(onClick = { open = true }, Modifier.semantics { contentDescription = more }) { Text("⋮", style = MaterialTheme.typography.titleMedium) }
        DropdownMenu(open, { open = false }) {
            menu.forEach { (label, action) ->
                DropdownMenuItem(text = { Text(label) }, onClick = { open = false; action() })
            }
        }
    }
}

/**
 * A tap runs the line; a long press or the pencil opens it in the builder.
 *
 * @param faded a preset put away, shown because the menu asks for them
 * @param spoken actions a screen reader offers, with nothing to see
 */
@Composable
private fun CommandCard(
    title: String,
    line: String,
    note: String?,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    focus: FocusRequester? = null,
    menu: List<Pair<String, () -> Unit>> = emptyList(),
    showLine: Boolean = true,
    showEditIcon: Boolean = true,
    handle: (@Composable () -> Unit)? = null,
    faded: Boolean = false,
    spoken: List<Pair<String, () -> Unit>> = emptyList(),
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = if (faded) colors.background else colors.surfaceContainerHigh),
        // a shadow alone cannot be seen from three metres
        border = if (focused) BorderStroke(3.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        if (!showLine) {
            // 21.12.2026: "⋮" stands beside the clickable part, not in it: from inside, right on a remote passes it by
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                handle?.invoke()
                Column(
                    (if (focus != null) Modifier.focusRequester(focus) else Modifier)
                        .weight(1f)
                        .fillMaxHeight()
                        .combinedClickable(
                            interactionSource = interaction,
                            indication = LocalIndication.current,
                            onClickLabel = stringResource(R.string.action_run),
                            onLongClickLabel = stringResource(R.string.action_edit),
                            onLongClick = onEdit,
                            onClick = onRun,
                        )
                        .semantics { customActions = spoken.map { (label, action) -> CustomAccessibilityAction(label) { action(); true } } }
                        // as high as with the buttons it had beside it: the whole tile is what a finger presses
                        .heightIn(min = 48.dp)
                        .padding(start = if (handle != null) 2.dp else 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(title, color = if (faded) colors.onSurfaceVariant else Color.Unspecified, style = MaterialTheme.typography.titleSmall)
                    if (!note.isNullOrEmpty()) {
                        Text(
                            note,
                            color = colors.tertiary,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (showEditIcon) {
                    IconButton(onClick = onEdit) {
                        Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.action_edit_named, title))
                    }
                }
                MoreMenu(title, menu)
            }
        } else {
            Column(
                (if (focus != null) Modifier.focusRequester(focus) else Modifier)
                    .fillMaxWidth()
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = LocalIndication.current,
                        onClickLabel = stringResource(R.string.action_run),
                        onLongClickLabel = stringResource(R.string.action_edit),
                        onLongClick = onEdit,
                        onClick = onRun,
                    )
                    .padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    line,
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(Modifier.padding(start = 14.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                // an empty text would be a stop of a screen reader with nothing to say
                if (note.isNullOrEmpty()) Spacer(Modifier.weight(1f)) else Text(
                    note,
                    Modifier.weight(1f),
                    color = colors.tertiary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showEditIcon) {
                    IconButton(onClick = onEdit) {
                        Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.action_edit_named, title))
                    }
                }
                MoreMenu(title, menu)
            }
        }
    }
}
