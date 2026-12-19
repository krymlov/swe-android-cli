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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import swisseph.R
import org.swisseph.runner.CommandLine
import org.swisseph.runner.Engine

private val GAP = 10.dp
private val MIN_TILE_WIDTH = 150.dp
private const val MAX_COLUMNS = 4
private const val MAX_COLUMNS_TV = 6

@Composable
fun PresetsPage(isTv: Boolean, firstFocus: FocusRequester, onRun: (String) -> Unit, onEdit: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = maxWidth - GAP * 2
        val columns = ((width + GAP) / (MIN_TILE_WIDTH + GAP)).toInt()
            .coerceIn(2, if (isTv) MAX_COLUMNS_TV else MAX_COLUMNS)
        LazyVerticalGrid(
            GridCells.Fixed(columns),
            Modifier.testTag("presets"),
            contentPadding = PaddingValues(GAP),
            horizontalArrangement = Arrangement.spacedBy(GAP),
            verticalArrangement = Arrangement.spacedBy(GAP),
        ) {
            itemsIndexed(PRESETS, key = { _, it -> it.line }) { index, preset ->
                CommandCard(
                    title = stringResource(preset.title),
                    line = preset.line,
                    note = preset.needs?.let { stringResource(R.string.preset_needs, it) },
                    onRun = { onRun(preset.line) },
                    onEdit = { onEdit(preset.line) },
                    focus = if (index == 0) firstFocus else null,
                )
            }
        }
    }
}

/** Stage 2: the line by hand and the ephemeris; the cards of options come on stage 4. */
@Composable
fun BuilderPage(vm: CliViewModel, onRun: (String) -> Unit) {
    val engine by vm.engine.collectAsStateWithLifecycle()
    val args = CommandLine.parse(vm.draft)
    val ready = args.isNotEmpty()
    val focus = LocalFocusManager.current
    var typed by remember { mutableStateOf(TextFieldValue(vm.draft, TextRange(vm.draft.length))) }
    // the line may also come from a preset or the history
    val field = if (typed.text == vm.draft) typed else TextFieldValue(vm.draft, TextRange(vm.draft.length))

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = field,
            onValueChange = {
                typed = it
                if (it.text != vm.draft) vm.edit(it.text)
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("command")
                // the cursor takes all arrows; without this a remote could never leave the field
                .onPreviewKeyEvent {
                    when {
                        it.type != KeyEventType.KeyDown || !field.selection.collapsed -> false
                        it.key == Key.DirectionDown && field.selection.end == field.text.length -> focus.moveFocus(FocusDirection.Down)
                        it.key == Key.DirectionUp && field.selection.end == 0 -> focus.moveFocus(FocusDirection.Up)
                        else -> false
                    }
                },
            label = { Text(stringResource(R.string.command_label)) },
            supportingText = { Text(stringResource(R.string.command_hint)) },
            textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
            minLines = 3,
            maxLines = 8,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Ascii,
                imeAction = ImeAction.Go,
            ),
            keyboardActions = KeyboardActions(onGo = { if (ready) onRun(vm.draft) }),
        )

        Text(stringResource(R.string.engine_title), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Engine.entries.forEach {
                FilterChip(
                    selected = it == engine,
                    onClick = { vm.choose(it) },
                    label = { Text(stringResource(it.label())) },
                )
            }
        }
        Text(
            stringResource(R.string.engine_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.command_result), style = MaterialTheme.typography.titleSmall)
                Text(
                    if (ready) CommandLine.display(CommandLine.effective(args, engine ?: Engine.Swiss, ""))
                    else stringResource(R.string.command_empty),
                    Modifier.testTag("effective"),
                    fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(
                    onClick = { onRun(vm.draft) },
                    enabled = ready,
                    modifier = Modifier.align(Alignment.End).testTag("run"),
                ) {
                    Text(stringResource(R.string.action_run))
                }
            }
        }
    }
}

private fun Engine.label(): Int = when (this) {
    Engine.Swiss -> R.string.engine_swiss
    Engine.Moshier -> R.string.engine_moshier
    Engine.Jpl -> R.string.engine_jpl
}

@Composable
fun HistoryPage(vm: CliViewModel, onRun: (String) -> Unit, onEdit: (String) -> Unit) {
    val history by vm.history.collectAsStateWithLifecycle()
    val context = LocalContext.current
    if (history.isEmpty()) {
        Text(
            stringResource(R.string.history_empty),
            Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(GAP),
        verticalArrangement = Arrangement.spacedBy(GAP),
    ) {
        items(history, key = { it.id }) {
            CommandCard(
                title = stringResource(
                    R.string.history_title,
                    DateUtils.formatDateTime(context, it.at, DateUtils.FORMAT_SHOW_TIME),
                    it.millis,
                    it.exitCode,
                ),
                line = it.line,
                note = it.preview.ifEmpty { null },
                monoNote = true,
                onRun = { onRun(it.line) },
                onEdit = { onEdit(it.line) },
            )
        }
    }
}

/** A tap runs the line; a long press or the pencil opens it in the builder. */
@Composable
private fun CommandCard(
    title: String,
    line: String,
    note: String?,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    monoNote: Boolean = false,
    focus: FocusRequester? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh),
        // a shadow alone cannot be seen from three metres
        border = if (focused) BorderStroke(3.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant),
    ) {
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
            Text(
                note.orEmpty(),
                Modifier.weight(1f),
                color = if (monoNote) colors.onSurfaceVariant else colors.tertiary,
                fontFamily = if (monoNote) FontFamily.Monospace else null,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onEdit) {
                Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.action_edit_named, title))
            }
        }
    }
}
