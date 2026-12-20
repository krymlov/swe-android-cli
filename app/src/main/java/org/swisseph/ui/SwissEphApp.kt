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
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.drop
import org.swisseph.EpheState
import swisseph.R

enum class Section(@param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    Presets(R.string.section_presets, R.drawable.ic_presets),
    Builder(R.string.section_builder, R.drawable.ic_builder),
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
                    TopBar(
                        title = stringResource(shown?.title ?: R.string.app_name),
                        menuFocus = menuFocus,
                        onBack = if (shown != null) ({ screen = null }) else null,
                        onOpen = { screen = it },
                    )
                    when (shown) {
                        Screen.Files -> FilesScreen(vm)
                        Screen.Help -> HelpScreen(vm, isTv)
                        Screen.About -> AboutScreen()
                        null -> {
                            EpheBanner(vm)
                            Sections(vm, isTv, rail, twoPane, section, firstFocus) { section = it }
                        }
                    }
                }
            }
        }
    } }
}

@Composable
private fun TopBar(title: String, menuFocus: FocusRequester, onBack: (() -> Unit)?, onOpen: (Screen) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.action_back)) }
        }
        Text(
            title,
            Modifier.weight(1f).padding(start = if (onBack == null) 12.dp else 4.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
        )
        Box {
            IconButton(onClick = { menu = true }, Modifier.focusRequester(menuFocus)) {
                Icon(painterResource(R.drawable.ic_more), stringResource(R.string.action_menu))
            }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                Screen.entries.forEach {
                    DropdownMenuItem(text = { Text(stringResource(it.title)) }, onClick = { menu = false; onOpen(it) })
                }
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
    section: Section,
    firstFocus: FocusRequester,
    onSection: (Section) -> Unit,
) {
    // stage 7: from 840 dp only the builder and the output stand side by side (ARCHITECTURE, 7); the tiles and the
    // history keep the whole width, so that a TV has its six columns of tiles and a tablet its four
    val paired = twoPane && (section == Section.Builder || section == Section.Output)
    // a run that switches to the output takes the remote's focus there: the pressed tile is gone with its page
    var outputFocus by remember { mutableStateOf(false) }
    val run: (String) -> Unit = { line ->
        vm.run(line)
        if (!(twoPane && section == Section.Builder) && section != Section.Output) {
            outputFocus = true
            onSection(Section.Output)
        }
    }
    var builderFocus by remember { mutableStateOf(false) }
    val edit: (String) -> Unit = { line ->
        vm.edit(line)
        builderFocus = true
        onSection(Section.Builder)
    }
    val page: @Composable (Section) -> Unit = {
        when (it) {
            Section.Presets -> PresetsPage(vm, isTv, firstFocus, run, edit)
            Section.Builder -> BuilderPage(vm, isTv, run, builderFocus) { builderFocus = false }
            Section.Output -> OutputPage(vm, isTv, run, edit, outputFocus) { outputFocus = false }
            Section.History -> HistoryPage(vm, run, edit) { onSection(Section.Builder) }
        }
    }

    if (!rail) {
        PrimaryScrollableTabRow(
            selectedTabIndex = section.ordinal,
            containerColor = MaterialTheme.colorScheme.background,
            edgePadding = 0.dp,
            // the default 90 dp per tab pushes "History" off a 360 dp phone in Ukrainian; a large font still scrolls
            minTabWidth = 0.dp,
        ) {
            Section.entries.forEach {
                Tab(
                    selected = it == section,
                    onClick = { onSection(it) },
                    text = { Text(stringResource(it.title), maxLines = 1) },
                )
            }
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
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (error) colors.errorContainer else colors.secondaryContainer)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            Modifier.weight(1f),
            color = if (error) colors.onErrorContainer else colors.onSecondaryContainer,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (error) TextButton(onClick = vm::retryEphe) { Text(stringResource(R.string.action_retry)) }
    }
}
