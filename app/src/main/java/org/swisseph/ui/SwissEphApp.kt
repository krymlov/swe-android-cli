package org.swisseph.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.drop
import org.swisseph.EpheState
import swisseph.R

enum class Section(@param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    Builder(R.string.section_builder, R.drawable.ic_builder),
    Presets(R.string.section_presets, R.drawable.ic_presets),
    Output(R.string.section_output, R.drawable.ic_output),
    History(R.string.section_history, R.drawable.ic_history),
}

/** opened from the menu, in place of the sections */
enum class Screen(@param:StringRes val title: Int) {
    Files(R.string.screen_files),
    Help(R.string.screen_help),
    About(R.string.screen_about),
}

private val MEDIUM_WIDTH = 600.dp
private val EXPANDED_WIDTH = 840.dp

/** what the bars and the keyboard leave: below LOW the title gives way to the tabs, below TIGHT the tabs go too */
private val LOW_HEIGHT = 320.dp
private val TIGHT_HEIGHT = 160.dp

/**
 * The layout follows the width of the window (ARCHITECTURE, 7): tabs and swipe below 600 dp, a rail from 600 dp,
 * the output beside the other sections from 840 dp. TV: tabs on top, no swipe, everything within reach of a D-pad.
 */
@Composable
fun SwissEphApp(isTv: Boolean, vm: CliViewModel = viewModel()) {
    var section by rememberSaveable { mutableStateOf(Section.Presets) }
    var screen by rememberSaveable { mutableStateOf<Screen?>(null) }
    val inputMode = LocalInputModeManager.current
    val menuFocus = remember { FocusRequester() }
    val firstFocus = remember { FocusRequester() }
    var screenWasOpen by remember { mutableStateOf(false) }

    BackHandler(enabled = screen == null && section != Section.Presets) { section = Section.Presets }
    BackHandler(enabled = screen != null) { screen = null }

    // a remote has no pointer: after a screen of the menu is closed the focus returns to the menu
    LaunchedEffect(screen) {
        if (screen != null) {
            screenWasOpen = true
        } else if (screenWasOpen && inputMode.inputMode == InputMode.Keyboard) {
            runCatching { menuFocus.requestFocus() }
        }
    }
    LaunchedEffect(Unit) {
        if (isTv) runCatching { firstFocus.requestFocus() }
    }

    CompositionLocalProvider(LocalRemote provides isTv) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(if (isTv) Modifier.padding(horizontal = 48.dp, vertical = 27.dp) else Modifier) {
            val rail = !isTv && maxWidth >= MEDIUM_WIDTH
            val twoPane = maxWidth >= EXPANDED_WIDTH
            // a split screen or a phone on its side; not a TV, whose builder has its own rule for the keyboard
            val density = LocalDensity.current
            val insets = WindowInsets.safeDrawing
            val window = maxHeight
            val free = remember(density, insets, window) { { window - with(density) { (insets.getTop(this) + insets.getBottom(this)).toDp() } } }
            // derived: the keyboard moves frame by frame, the layout changes only twice
            val low by remember(free) { derivedStateOf { !isTv && free() < LOW_HEIGHT } }
            val tight by remember(free) { derivedStateOf { !isTv && free() < TIGHT_HEIGHT } }

            NavigationSuiteScaffold(
                navigationSuiteItems = {
                    Section.entries.forEach {
                        item(
                            selected = screen == null && section == it,
                            onClick = { screen = null; section = it },
                            icon = { Icon(painterResource(it.icon), contentDescription = null) },
                            label = { Text(stringResource(it.title), maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                },
                layoutType = if (rail) NavigationSuiteType.NavigationRail else NavigationSuiteType.None,
                containerColor = MaterialTheme.colorScheme.background,
            ) {
                Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                    val shown = screen
                    // the menu moves into the row of the tabs; with the rail there is no such row, the title stays
                    if (shown != null || (if (rail) !tight else !low)) {
                        TopBar(
                            title = stringResource(shown?.title ?: R.string.app_title),
                            vm = vm,
                            menuFocus = menuFocus,
                            onBack = if (shown != null) ({ screen = null }) else null,
                            onOpen = { screen = it },
                        )
                    }
                    StorageBanner(vm)
                    when (shown) {
                        Screen.Files -> FilesScreen(vm)
                        Screen.Help -> HelpScreen(vm, isTv)
                        Screen.About -> AboutScreen()
                        null -> {
                            EpheBanner(vm)
                            if (!rail && !tight) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    SectionTabs(section, low, Modifier.weight(1f)) { section = it }
                                    if (low) MenuButton(menuFocus, vm) { screen = it }
                                }
                            }
                            Sections(vm, isTv, rail, twoPane, low, section, firstFocus) { section = it }
                        }
                    }
                }
            }
        }
        DownloadDialog(vm)
    } }
}

@Composable
private fun TopBar(title: String, vm: CliViewModel, menuFocus: FocusRequester, onBack: (() -> Unit)?, onOpen: (Screen) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back)) }
        }
        Text(
            title,
            Modifier.weight(1f).padding(start = if (onBack == null) 12.dp else 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        MenuButton(menuFocus, vm, onOpen)
    }
}

/** the "✓" of a menu row, for a screen reader */
private fun Modifier.checked(on: Boolean) = semantics { role = Role.Checkbox; toggleableState = ToggleableState(on) }

@Composable
private fun MenuButton(focus: FocusRequester, vm: CliViewModel, onOpen: (Screen) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    var language by remember { mutableStateOf(false) }
    if (language) LanguageDialog { language = false }
    Box {
        IconButton(onClick = { menu = true }, Modifier.focusRequester(focus)) {
            Icon(painterResource(R.drawable.ic_more), stringResource(R.string.action_menu))
        }
        DropdownMenu(menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.preset_toggle_tropical), style = MaterialTheme.typography.bodyMedium) },
                onClick = { vm.toggleShowTropicalPresets() },
                modifier = Modifier.checked(vm.showTropicalPresets),
                leadingIcon = { Text(if (vm.showTropicalPresets) "✓" else "", Modifier.clearAndSetSemantics { }) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.preset_toggle_sidereal), style = MaterialTheme.typography.bodyMedium) },
                onClick = { vm.toggleShowSiderealPresets() },
                modifier = Modifier.checked(vm.showSiderealPresets),
                leadingIcon = { Text(if (vm.showSiderealPresets) "✓" else "", Modifier.clearAndSetSemantics { }) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.preset_toggle_system), style = MaterialTheme.typography.bodyMedium) },
                onClick = { vm.toggleShowSystemPresets() },
                modifier = Modifier.checked(vm.showSystemPresets),
                leadingIcon = { Text(if (vm.showSystemPresets) "✓" else "", Modifier.clearAndSetSemantics { }) },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.preset_toggle_hidden), style = MaterialTheme.typography.bodyMedium) },
                onClick = { vm.toggleShowHiddenPresets() },
                modifier = Modifier.checked(vm.showHiddenPresets),
                leadingIcon = { Text(if (vm.showHiddenPresets) "✓" else "", Modifier.clearAndSetSemantics { }) },
            )
            HorizontalDivider()
            DropdownMenuItem(text = { Text(stringResource(R.string.language)) }, onClick = { menu = false; language = true })
            Screen.entries.forEach {
                DropdownMenuItem(text = { Text(stringResource(it.title)) }, onClick = { menu = false; onOpen(it) })
            }
        }
    }
}

/** @param narrow the menu stands beside the tabs: less padding, so that all four still fit 360 dp */
@Composable
private fun SectionTabs(section: Section, narrow: Boolean, modifier: Modifier, onSection: (Section) -> Unit) {
    PrimaryScrollableTabRow(
        selectedTabIndex = section.ordinal,
        modifier = modifier.testTag("tabs"),
        containerColor = MaterialTheme.colorScheme.background,
        edgePadding = 0.dp,
        // the default 90 dp per tab pushes "History" off a 360 dp phone in Ukrainian; a large font still scrolls
        minTabWidth = 0.dp,
    ) {
        Section.entries.forEach {
            if (narrow) {
                Tab(selected = it == section, onClick = { onSection(it) }) {
                    Text(
                        stringResource(it.title),
                        Modifier.padding(horizontal = 9.dp, vertical = 14.dp),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                    )
                }
            } else {
                Tab(
                    selected = it == section,
                    onClick = { onSection(it) },
                    text = { Text(stringResource(it.title), maxLines = 1) },
                )
            }
        }
    }
}

@Composable
private fun Sections(
    vm: CliViewModel,
    isTv: Boolean,
    rail: Boolean,
    twoPane: Boolean,
    low: Boolean,
    section: Section,
    firstFocus: FocusRequester,
    onSection: (Section) -> Unit,
) {
    // stage 7: from 840 dp only the builder and the output stand side by side (ARCHITECTURE, 7); the tiles and the
    // history keep the whole width, so that a TV has its six columns of tiles and a tablet its four
    val paired = twoPane && (section == Section.Builder || section == Section.Output)
    // a run that switches to the output takes the remote's focus there: the pressed tile is gone with its page
    var outputFocus by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val run: (String, ActivePreset?) -> Unit = { line, preset ->
        // the output is what is looked at next: in a low window the keyboard would leave it three lines
        keyboard?.hide()
        vm.run(line, preset)
        if (!(twoPane && section == Section.Builder) && section != Section.Output) {
            outputFocus = true
            onSection(Section.Output)
        }
    }
    var builderFocus by remember { mutableStateOf(false) }
    val edit: (String, ActivePreset?) -> Unit = { line, preset ->
        vm.open(line, preset)
        builderFocus = true
        onSection(Section.Builder)
    }
    val page: @Composable (Section) -> Unit = {
        when (it) {
            Section.Presets -> PresetsPage(vm, isTv, firstFocus, run, edit)
            Section.Builder -> BuilderPage(vm, isTv, low, { line -> run(line, vm.activePreset) }, builderFocus) { builderFocus = false }
            Section.Output -> OutputPage(vm, isTv, run, edit, outputFocus) { outputFocus = false }
            Section.History -> HistoryPage(vm, run, edit) { onSection(Section.Builder) }
        }
    }

    // the open cards and the scroll of each section outlive a switch of sections (stage 7: the pager too)
    val holder = rememberSaveableStateHolder()
    if (!rail && !isTv) {
        // `section` is the truth; the pager follows it and reports a finished swipe
        val pager = rememberPagerState(section.ordinal) { Section.entries.size }
        LaunchedEffect(section) {
            if (pager.currentPage != section.ordinal) pager.animateScrollToPage(section.ordinal)
        }
        LaunchedEffect(pager) {
            snapshotFlow { pager.settledPage }.drop(1).collect { onSection(Section.entries[it]) }
        }
        HorizontalPager(pager, Modifier.fillMaxSize()) {
            val s = Section.entries[it]
            holder.SaveableStateProvider(s.name) { page(s) }
        }
        return
    }

    if (paired) {
        // the "Output" tab shows the same pair: the builder on the left, the output on the right
        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) { holder.SaveableStateProvider(Section.Builder.name) { page(Section.Builder) } }
            VerticalDivider()
            Box(Modifier.weight(1f)) { holder.SaveableStateProvider(Section.Output.name) { page(Section.Output) } }
        }
    } else {
        Box(Modifier.fillMaxSize()) { holder.SaveableStateProvider(section.name) { page(section) } }
    }
}

/** Without its files swetest turns to the less precise Moshier ephemeris: say so on every section. */
@Composable
private fun EpheBanner(vm: CliViewModel) {
    val state by vm.epheState.collectAsStateWithLifecycle()
    val (text, error) = when (val s = state) {
        EpheState.Preparing -> stringResource(R.string.ephe_preparing) to false
        is EpheState.Failed -> stringResource(R.string.ephe_failed, s.message) to true
        is EpheState.Ready -> when {
            s.moving != null -> stringResource(R.string.ephe_moving, s.moving) to false
            s.problems.isNotEmpty() -> stringResource(R.string.ephe_not_moved, s.problems.joinToString("\n")) to true
            else -> return
        }
    }
    Banner(text, error) {
        if (error) TextButton(onClick = vm::retryEphe) { Text(stringResource(R.string.action_retry)) }
    }
}

/** The database or the settings could not be written or read (no space): what was not kept is said, the app goes on. */
@Composable
private fun StorageBanner(vm: CliViewModel) {
    val problem by vm.problem.collectAsStateWithLifecycle()
    Banner(problem ?: return, true, Modifier.testTag("storage_problem")) {
        TextButton(onClick = vm::dismissProblem) { Text(stringResource(R.string.dialog_ok)) }
    }
}

@Composable
private fun Banner(text: String, error: Boolean, modifier: Modifier = Modifier, action: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .background(if (error) colors.errorContainer else colors.secondaryContainer)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            color = if (error) colors.onErrorContainer else colors.onSecondaryContainer,
            style = MaterialTheme.typography.bodyMedium,
        )
        action()
    }
}
