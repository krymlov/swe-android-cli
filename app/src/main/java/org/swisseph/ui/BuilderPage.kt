package org.swisseph.ui

import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import org.swisseph.builder.Card
import org.swisseph.builder.Cards
import org.swisseph.builder.Checked
import org.swisseph.builder.CommandState
import org.swisseph.builder.Ephemeris
import org.swisseph.builder.Issue
import org.swisseph.builder.Note
import org.swisseph.builder.Parser
import org.swisseph.builder.Rules
import org.swisseph.builder.Task
import org.swisseph.builder.withHouses
import org.swisseph.builder.withZodiac
import org.swisseph.data.EpheCatalog
import org.swisseph.runner.CommandLine
import org.swisseph.runner.Engine
import swisseph.R

private val TWO_COLUMNS = 600.dp
private const val HIGHLIGHT_MILLIS = 1_500L
/** from this font scale on the command panel shows two lines, not four */
private const val LARGE_FONT = 1.5f

/**
 * Stage 4: the cards of the builder over the line (ARCHITECTURE.md, 4-6). The line stays the truth: a card reads
 * it, changes the state and writes it again; the panel below shows what will run and opens the card of an option.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BuilderPage(
    vm: CliViewModel,
    isTv: Boolean,
    low: Boolean,
    onRun: (String) -> Unit,
    takeFocus: Boolean = false,
    onFocusTaken: () -> Unit = {},
) {
    // [takeFocus]: "Edit" brought the page, its button is gone; a remote goes on from the line's card
    val lineFocus = remember { FocusRequester() }
    val inputMode = LocalInputModeManager.current
    LaunchedEffect(takeFocus) {
        if (takeFocus) {
            if (inputMode.inputMode == InputMode.Keyboard) runCatching { lineFocus.requestFocus() }
            onFocusTaken()
        }
    }
    val engine by vm.engine.collectAsStateWithLifecycle()
    val files by vm.files.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (vm.files.value == null) vm.loadFiles() }

    val draft = vm.draft
    val parsed = remember(draft) { Parser.parse(draft) }
    val checked = remember(parsed, files, engine) { Rules.check(parsed.state, vm.env()) }
    val state = checked.state
    val open = vm.openCard
    // the line has its own switch: it stays open beside a card
    val textOpen = vm.lineOpen
    val cards = Cards.of(state)
    // a card the task does not show sends to the line
    val show: (Card) -> Unit = { if (it == Card.Text || it !in cards) vm.openLine(true) else vm.open(it) }

    val remarks = remarks(vm, checked, parsed.issues).entries
        .groupBy({ if (it.key in cards) it.key else Card.Text }, { it.value })
        .mapValues { it.value.flatten() }

    // the "Run" button, and on a TV the remote's Play key from any card (stage 7: one press, ARCHITECTURE 7)
    val runNow: () -> Unit = {
        if (checked.runnable) {
            onRun(vm.draft)
        } else {
            val error = checked.notes.firstOrNull { it.level == Note.Level.Error }
            show(error?.let { Cards.of(it, checked.state.task) } ?: Card.Text)
        }
    }
    Column(
        Modifier.fillMaxSize().onPreviewKeyEvent {
            val play = it.key == Key.MediaPlay || it.key == Key.MediaPlayPause
            if (play && it.type == KeyEventType.KeyUp && CommandLine.parse(vm.draft).isNotEmpty()) runNow()
            play
        },
    ) {
        // a low window has no room for a fixed row: there it scrolls away with the cards
        if (!low && !(isTv && WindowInsets.isImeVisible)) PresetBanner(vm, Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp))
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val two = maxWidth >= TWO_COLUMNS
            val card: @Composable (Card) -> Unit = { c ->
                OneCard(c, state, vm, isTv, engine, remarks[c].orEmpty(), if (c == Card.Text) textOpen else open == c, lineFocus, {
                    if (c == Card.Text) vm.openLine(!textOpen) else vm.open(if (open == c) null else c)
                }, parsed.issues, onRun)
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (low) PresetBanner(vm)
                card(Card.Text)
                val options = cards - Card.Text
                if (two) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(0, 1).forEach { side ->
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                options.filterIndexed { i, _ -> i % 2 == side }.forEach { card(it) }
                            }
                        }
                    }
                } else {
                    options.forEach { card(it) }
                }
            }
        }
        // a TV keyboard takes half the screen: the panel would leave the field being typed no room at all
        if (!(isTv && WindowInsets.isImeVisible)) {
            HorizontalDivider()
            CommandPanel(vm, checked, remarks, engine, isTv, low, show, runNow)
        }
    }
}

@Composable
private fun OneCard(
    card: Card,
    s: CommandState,
    vm: CliViewModel,
    isTv: Boolean,
    engine: Engine?,
    remarks: List<Remark>,
    open: Boolean,
    lineFocus: FocusRequester,
    toggle: () -> Unit,
    issues: List<Issue>,
    onRun: (String) -> Unit,
) {
    val title = stringResource(
        when (card) {
            Card.Task -> R.string.card_task
            Card.Event -> R.string.card_event
            Card.Moment -> R.string.card_moment
            Card.Steps -> R.string.card_steps
            Card.Bodies -> R.string.card_bodies
            Card.Houses -> R.string.card_houses
            Card.Place -> R.string.card_place
            Card.Observer -> R.string.card_observer
            Card.Zodiac -> R.string.card_zodiac
            Card.Columns -> R.string.card_columns
            Card.Layout -> R.string.card_layout
            Card.Precision -> R.string.card_precision
            Card.Atmosphere -> R.string.card_atmosphere
            Card.Eye -> R.string.card_eye
            Card.Ephemeris -> R.string.card_ephemeris
            Card.Text -> R.string.card_text
        },
    )
    val summary = when (card) {
        Card.Task -> taskSummary(s.task)
        Card.Event -> eventSummary(s)
        Card.Moment -> momentSummary(s, vm.zone)
        Card.Steps -> stepsSummary(s)
        Card.Bodies -> bodiesSummary(s)
        Card.Houses -> housesSummary(s)
        Card.Place -> placeSummary(s)
        Card.Observer -> observerSummary(s)
        Card.Zodiac -> zodiacSummary(s)
        Card.Columns -> columnsSummary(s)
        Card.Layout -> layoutSummary(s)
        Card.Precision -> precisionSummary(s)
        Card.Atmosphere -> atmosphereSummary(s)
        Card.Eye -> eyeSummary(s)
        Card.Ephemeris -> stringResource(used(s, engine).label())
        // 26.12.2026 (author): the task is in its own card; here only that the line cannot be taken apart
        Card.Text -> if (s.task == Task.Raw) stringResource(R.string.task_raw) else ""
    }
    val default = CommandState()
    val reset: (() -> Unit)? = when (card) {
        Card.Moment, Card.Task, Card.Event, Card.Ephemeris, Card.Text -> null
        Card.Steps -> ({ vm.change { it.copy(steps = default.steps) } })
        Card.Bodies -> ({ vm.change { it.copy(task = it.task.withBodies(org.swisseph.builder.Catalog.MAIN_SET), objects = default.objects) } })
        Card.Houses -> ({ vm.change { it.copy(task = it.task.withHouses(null)) } })
        Card.Place -> ({ vm.change { it.copy(place = null, observer = if (it.observer == org.swisseph.builder.Observer.Topocentric) org.swisseph.builder.Observer.Geocentric else it.observer) } })
        Card.Observer -> ({ vm.change { it.copy(observer = default.observer) } })
        Card.Zodiac -> ({ vm.change { it.withZodiac(default.zodiac) } })
        Card.Columns -> ({ vm.change { it.copy(output = it.output.copy(columns = org.swisseph.builder.Catalog.DEFAULT_COLUMNS)) } })
        Card.Layout -> ({ vm.change { it.copy(output = default.output.copy(columns = it.output.columns)) } })
        Card.Precision -> ({ vm.change { it.copy(corrections = default.corrections, speed = default.speed) } })
        Card.Atmosphere -> ({ vm.change { it.copy(atmosphere = null) } })
        Card.Eye -> ({ vm.change { it.copy(eye = null) } })
    }
    BuilderCard("card_${card.name}", title, summary, open, toggle, remarks, reset, lineFocus.takeIf { card == Card.Text }) {
        when (card) {
            Card.Task -> TaskCard(s, vm)
            Card.Event -> EventCard(s, vm)
            Card.Moment -> MomentCard(s, vm)
            Card.Steps -> StepsCard(s, vm)
            Card.Bodies -> BodiesCard(s, vm)
            Card.Houses -> HousesCard(s, vm)
            Card.Place -> PlaceCard(s, vm, isTv)
            Card.Observer -> ObserverCard(s, vm)
            Card.Zodiac -> ZodiacCard(s, vm)
            Card.Columns -> ColumnsCard(s, vm)
            Card.Layout -> LayoutCard(s, vm)
            Card.Precision -> PrecisionCard(s, vm)
            Card.Atmosphere -> AtmosphereCard(s, vm)
            Card.Eye -> EyeCard(s, vm)
            Card.Ephemeris -> EphemerisCard(s, vm, engine)
            Card.Text -> TextCard(s, vm, issues, onRun)
        }
    }
}

/** the line itself: what has no card is edited here */
@Composable
private fun TextCard(s: CommandState, vm: CliViewModel, issues: List<Issue>, onRun: (String) -> Unit) {
    val focus = LocalFocusManager.current
    var typed by remember { mutableStateOf(TextFieldValue(vm.draft, TextRange(vm.draft.length))) }
    var focused by remember { mutableStateOf(false) }
    // The line may also come from a card, a preset or the history. A field with the focus scrolls the page to its cursor at
    // every new text, and a chip far below would send the page up: the focus goes first, the text comes after it.
    LaunchedEffect(vm.draft) {
        if (typed.text != vm.draft) {
            if (focused) focus.clearFocus()
            typed = TextFieldValue(vm.draft, TextRange(vm.draft.length))
        }
    }
    val ready = CommandLine.parse(vm.draft).isNotEmpty()
    val edit = rememberRemoteEdit()

    OutlinedTextField(
        value = typed,
        onValueChange = {
            typed = it
            if (it.text != vm.draft) vm.edit(it.text)
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag("command")
            .onFocusChanged { focused = it.isFocused }
            .remoteEdit(edit)
            // the cursor takes all arrows; without this a remote could never leave the field
            .onPreviewKeyEvent {
                when {
                    it.type != KeyEventType.KeyDown || !typed.selection.collapsed -> false
                    it.key == Key.DirectionDown && typed.selection.end == typed.text.length -> focus.moveFocus(FocusDirection.Down)
                    it.key == Key.DirectionUp && typed.selection.end == 0 -> focus.moveFocus(FocusDirection.Up)
                    else -> false
                }
            },
        label = { Text(stringResource(R.string.command_label)) },
        supportingText = { Text(stringResource(R.string.command_hint)) },
        textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
        minLines = 2,
        maxLines = 8,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            keyboardType = KeyboardType.Ascii,
            imeAction = ImeAction.Go,
        ),
        keyboardActions = KeyboardActions(onGo = { if (ready) onRun(vm.draft) }),
        readOnly = edit.readOnly,
    )

    if (s.task == Task.Raw) {
        val stop = issues.firstOrNull { it.kind == Issue.Kind.Illegal }?.arg ?: s.extra.firstOrNull().orEmpty()
        Hint(stringResource(R.string.b_task_raw, stop), MaterialTheme.colorScheme.error)
    }
    if (s.task != Task.Raw && s.extra.isNotEmpty()) Hint(stringResource(R.string.text_others, s.extra.joinToString(" ")))
    issues.forEach { Hint(issueText(it), warningColor()) }

    val activePreset = vm.activePreset
    var saving by rememberSaveable { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { onRun(vm.draft) }, enabled = ready) { Text(stringResource(R.string.text_run_anyway)) }
        if (activePreset != null) {
            Button(onClick = { vm.saveActivePreset(vm.draft) }, enabled = ready) {
                Text(stringResource(R.string.act_save))
            }
            OutlinedButton(onClick = { vm.resetActivePreset() }, enabled = vm.draft != activePreset.originalLine) {
                Text(stringResource(R.string.act_reset))
            }
            OutlinedButton(onClick = { saving = true }, Modifier.testTag("save_preset")) {
                Text(stringResource(R.string.save_preset_as))
            }
            // 26.12.2026 (author): one that comes with the app can be put away; the menu shows those too
            activePreset.key?.let { key ->
                val away = key in vm.hiddenPresets
                OutlinedButton(onClick = { vm.hide(key, !away) }, Modifier.testTag("hide_preset")) {
                    Text(stringResource(if (away) R.string.act_unhide else R.string.act_hide))
                }
            }
            // a built-in preset is made anew each day: only the user's own can be deleted
            if (activePreset.id != null) OutlinedButton(
                onClick = { vm.deleteActivePreset() },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("delete_preset"),
            ) {
                Text(stringResource(R.string.act_delete))
            }
        } else {
            OutlinedButton(onClick = { saving = true }, Modifier.testTag("save_preset")) {
                Text(stringResource(R.string.save_preset))
            }
        }
    }
    if (saving) {
        val context = LocalContext.current
        val baseName = activePreset?.name ?: stringResource(taskName(s.task)).replaceFirstChar { it.uppercase() }
        val commands by vm.commands.collectAsStateWithLifecycle()
        val suggestedName = remember(baseName, commands) {
            vm.generateSuggestedPresetName(baseName, context)
        }
        ValueDialog(
            stringResource(R.string.save_name), suggestedName, null,
            read = { it.trim().takeIf { t -> t.isNotEmpty() } },
            onDone = { name -> vm.save(name, vm.draft); saving = false },
            onDismiss = { saving = false },
        )
    }
}

@Composable
private fun issueText(i: Issue): String = when (i.kind) {
    Issue.Kind.Illegal -> stringResource(R.string.issue_Illegal, i.arg)
    Issue.Kind.Misread -> stringResource(R.string.issue_Misread, i.arg, i.note.orEmpty())
    Issue.Kind.Glued -> stringResource(R.string.issue_Glued, i.arg, i.note.orEmpty())
    Issue.Kind.Overridden -> stringResource(R.string.issue_Overridden, i.arg, i.note.orEmpty())
    Issue.Kind.Conflict -> stringResource(R.string.issue_Conflict, i.arg)
    Issue.Kind.NoEffect -> stringResource(R.string.issue_NoEffect, i.arg)
}

/** the remarks of the rules by card; Auto is done silently, the issues of the text belong to the line */
@Composable
private fun remarks(vm: CliViewModel, checked: Checked, issues: List<Issue>): Map<Card, List<Remark>> {
    val out = mutableMapOf<Card, MutableList<Remark>>()
    val (files, notes) = checked.notes.filter { it.level != Note.Level.Auto }
        .partition { it.code == Note.Code.MissingFile || it.code == Note.Code.AsteroidFile }
    notes.forEach { n ->
        val text = noteText(n) ?: return@forEach
        out.getOrPut(Cards.of(n, checked.state.task)) { mutableListOf() } +=
            Remark(text, n.level == Note.Level.Error, if (n.code == Note.Code.NeedsFile) neededFile(vm, n.detail) else null)
    }
    // a long table may need dozens of files: one remark for all that can be downloaded, one for the others
    val (asteroids, planets) = files.partition { it.code == Note.Code.AsteroidFile }
    val (known, unknown) = planets.map { it.detail to EpheCatalog.find(it.detail) }.partition { it.second != null }
    val missing = known.mapNotNull { it.second }
    val missingAsteroids = asteroids.mapNotNull { EpheCatalog.find(it.detail) }
    fun names(all: List<String>) = all.take(3).joinToString(", ") + if (all.size > 3) ", …" else ""
    val place = Cards.of(Note.Code.MissingFile, checked.state.task)
    if (missing.isNotEmpty()) {
        val starts = missing.mapNotNull { EpheCatalog.startYear(it.name) }
        out.getOrPut(place) { mutableListOf() } += Remark(
            stringResource(R.string.note_MissingYears, years(starts.min(), starts.max() + 599)), false,
            {
                // one download for both; Moshier has no asteroids
                val moshier = { vm.change { it.copy(ephemeris = Ephemeris.Moshier) } }
                FilesOffer(vm, missing + missingAsteroids, onMoshier = moshier.takeIf { asteroids.isEmpty() })
            },
        )
    }
    if (unknown.isNotEmpty()) {
        out.getOrPut(place) { mutableListOf() } += Remark(stringResource(R.string.note_MissingFile, names(unknown.map { it.first })), false)
    }
    if (asteroids.isNotEmpty()) {
        val offer: (@Composable () -> Unit)? = if (missing.isEmpty() && missingAsteroids.isNotEmpty()) ({ FilesOffer(vm, missingAsteroids) }) else null
        out.getOrPut(place) { mutableListOf() } +=
            Remark(stringResource(R.string.note_AsteroidFile, names(asteroids.map { it.detail })), asteroids.any { it.level == Note.Level.Error }, offer)
    }
    if (issues.isNotEmpty()) out.getOrPut(Card.Text) { mutableListOf() }
    return out
}

/** what helps when swetest cannot do without [name]; null = only an import */
private fun neededFile(vm: CliViewModel, name: String): (@Composable () -> Unit)? {
    EpheCatalog.find(name)?.let { return { FilesOffer(vm, listOf(it)) } }
    if (!name.endsWith(".eph")) return null
    // "-ejpl" alone means DE441 (2.6 GB, not offered); DE440 does the same for 1550..2650
    val de440 = EpheCatalog.de440
    return {
        val files by vm.files.collectAsStateWithLifecycle()
        if (files.orEmpty().any { it.path == de440.path }) {
            OutlinedButton(onClick = { vm.useJpl(de440.name) }) { Text(stringResource(R.string.jpl_use, de440.name)) }
        } else {
            FilesOffer(vm, listOf(de440), jpl = de440.name)
        }
    }
}

@Composable
private fun noteText(n: Note): String? {
    val id = when (n.code) {
        Note.Code.MissingFile -> R.string.note_MissingFile
        Note.Code.AsteroidFile -> R.string.note_AsteroidFile
        Note.Code.OutsideMoshier -> R.string.note_OutsideMoshier
        Note.Code.LineLimit -> R.string.note_LineLimit
        Note.Code.ManyEvents -> R.string.note_ManyEvents
        Note.Code.SkippedBody -> R.string.note_SkippedBody
        Note.Code.LatNotConverted -> R.string.note_LatNotConverted
        Note.Code.LmtReadAsUt -> R.string.note_LmtReadAsUt
        Note.Code.LocalTimeOfEvents -> R.string.note_LocalTimeOfEvents
        Note.Code.LatOfLocalEclipse -> R.string.note_LatOfLocalEclipse
        Note.Code.LmtWithoutHeader -> R.string.note_LmtWithoutHeader
        Note.Code.JulianDayClock -> R.string.note_JulianDayClock
        Note.Code.OddClock -> R.string.note_OddClock
        Note.Code.HousesInTT -> R.string.note_HousesInTT
        Note.Code.RelationInList -> R.string.note_RelationInList
        Note.Code.SecondBodyIsZero -> R.string.note_SecondBodyIsZero
        Note.Code.CenterWithoutMoshier -> R.string.note_CenterWithoutMoshier
        Note.Code.CentralityFindsNothing -> R.string.note_CentralityFindsNothing
        Note.Code.SeveralKinds -> R.string.note_SeveralKinds
        Note.Code.HybridOfPlace -> R.string.note_HybridOfPlace
        Note.Code.AnnularOccultation -> R.string.note_AnnularOccultation
        Note.Code.PartialOfStar -> R.string.note_PartialOfStar
        Note.Code.MonthOverflow -> R.string.note_MonthOverflow
        Note.Code.FrameWithSidereal -> R.string.note_FrameWithSidereal
        Note.Code.SiderealElements -> R.string.note_SiderealElements
        Note.Code.SiderealGates -> R.string.note_SiderealGates
        Note.Code.ConflictKept -> R.string.note_ConflictKept
        Note.Code.RawDate -> R.string.note_RawDate
        Note.Code.NoDate -> R.string.note_NoDate
        Note.Code.BadDate -> R.string.note_BadDate
        Note.Code.NeedsPlace -> R.string.note_NeedsPlace
        Note.Code.BadHouseSystem -> R.string.note_BadHouseSystem
        Note.Code.BadHouseMethod -> R.string.note_BadHouseMethod
        Note.Code.BadAyanamsa -> R.string.note_BadAyanamsa
        Note.Code.BadBody -> R.string.note_BadBody
        Note.Code.NoBodies -> R.string.note_NoBodies
        Note.Code.NeedsNumber -> R.string.note_NeedsNumber
        Note.Code.BadTarget -> R.string.note_BadTarget
        Note.Code.FractionalStep -> R.string.note_FractionalStep
        Note.Code.BadCount -> R.string.note_BadCount
        Note.Code.IllegalOption -> R.string.note_IllegalOption
        Note.Code.NeedsFile -> R.string.note_NeedsFile
        Note.Code.BadHeliacalEvent -> R.string.note_BadHeliacalEvent
        Note.Code.DroppedPart, Note.Code.HinduDisc, Note.Code.LmtHeader, Note.Code.UnusedObject -> return null
    }
    return stringResource(id, n.detail)
}

/**
 * What will run, with the options as links to their cards (not on a TV: a remote cannot reach a link in a
 * text), the first remark and Run. Run on an error opens the card that can settle it. In a [low] window (split
 * screen, a keyboard over a phone on its side) all of it is one row: the remark if there is one, else the line.
 */
@Composable
private fun CommandPanel(
    vm: CliViewModel,
    checked: Checked,
    remarks: Map<Card, List<Remark>>,
    engine: Engine?,
    isTv: Boolean,
    low: Boolean,
    show: (Card) -> Unit,
    onRun: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val args = CommandLine.parse(vm.draft)
    val ready = args.isNotEmpty()
    var before by remember { mutableStateOf(args) }
    var changed by remember { mutableStateOf(emptySet<String>()) }
    LaunchedEffect(args) {
        if (args != before) {
            changed = args.toSet() - before.toSet()
            before = args
            delay(HIGHLIGHT_MILLIS)
            changed = emptySet()
        }
    }
    val effective = CommandLine.effective(args, engine ?: Engine.Swiss, "").filterNot { it.startsWith("-edir") }
    val link = TextLinkStyles(SpanStyle(color = colors.primary))
    val text: AnnotatedString = buildAnnotatedString {
        append("swetest")
        effective.forEachIndexed { i, a ->
            append(' ')
            val shown = CommandLine.display(listOf(a)).removePrefix("swetest ")
            // the defaults of the app come in front of the typed arguments
            val typed = i >= effective.size - args.size
            val mark = if (typed && a in changed) SpanStyle(background = colors.tertiaryContainer) else null
            val body: () -> Unit = { if (mark != null) withStyle(mark) { append(shown) } else append(shown) }
            if (!isTv && typed) {
                withLink(LinkAnnotation.Clickable(a, link) { show(Cards.of(a, checked.state.task)) }) { body() }
            } else {
                body()
            }
        }
    }

    val all = remarks.values.flatten().sortedBy { !it.error }
    val first = all.firstOrNull()
    val line: @Composable (Modifier, Int) -> Unit = { modifier, lines ->
        Text(
            if (ready) text else AnnotatedString(stringResource(R.string.command_empty)),
            modifier.testTag("effective"),
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = lines,
            overflow = TextOverflow.Ellipsis,
        )
    }
    // said by itself when it changes: the panel is far from the card one works in
    val more = if (all.size > 1) " · " + stringResource(R.string.panel_more, all.size - 1) else ""
    val said = first?.let { it.spoken() + more }
    val status: @Composable (Modifier) -> Unit = { modifier ->
        val ready = stringResource(R.string.panel_ready)
        Text(
            // 26.12.2026 (author): nothing to see while all is well; a screen reader still says when a remark has gone
            if (first == null) "" else first.text + more,
            modifier.testTag("status").semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = said ?: ready
            },
            color = when {
                first == null -> colors.onSurfaceVariant
                first.error -> colors.error
                else -> warningColor()
            },
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
    val run: @Composable () -> Unit = {
        Button(onClick = onRun, enabled = ready, modifier = Modifier.padding(start = 8.dp).testTag("run")) {
            Text(stringResource(R.string.action_run))
        }
    }
    Surface(color = colors.surfaceContainer) {
        if (low) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (first == null) line(Modifier.weight(1f), 1) else status(Modifier.weight(1f))
                run()
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // a large font: two lines, or the panel eats most of a phone; the whole line is in its own card
                line(Modifier, if (LocalDensity.current.fontScale >= LARGE_FONT) 2 else 4)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    status(Modifier.weight(1f))
                    run()
                }
            }
        }
    }
}

/** the preset the line comes from: at the top of the page, so that one always sees what is being changed */
@Composable
private fun PresetBanner(vm: CliViewModel, modifier: Modifier = Modifier) {
    val preset = vm.activePreset ?: return
    val mine by vm.commands.collectAsStateWithLifecycle()
    val own = preset.id?.let { id -> mine.find { it.id == id } }
    var renaming by remember { mutableStateOf(false) }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth().testTag("preset_banner"),
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.editing_preset_title, preset.name),
                Modifier.weight(1f).padding(vertical = 6.dp),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            // 26.12.2026: what "⋮" of its tile had
            if (own != null) MoreMenu(preset.name, ownPresetActions(vm, own, mine) { renaming = true })
            IconButton(onClick = vm::clearActivePreset) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.act_leave_preset), Modifier.size(20.dp))
            }
        }
    }
    if (renaming && own != null) ValueDialog(
        stringResource(R.string.act_rename), own.name, null,
        read = { it.trim().takeIf { t -> t.isNotEmpty() } },
        onDone = { name -> vm.rename(own, name); renaming = false },
        onDismiss = { renaming = false },
    )
}
