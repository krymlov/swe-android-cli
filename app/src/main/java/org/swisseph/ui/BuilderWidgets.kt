package org.swisseph.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import swisseph.R

/** the remarks of the rules: yellow for "runs, but", red for "does not run" */
val WARNING_LIGHT = Color(0xFF8A5A00)
val WARNING_DARK = Color(0xFFFFC94D)

/** true on a TV: there the remote reaches a field long before anyone means to type in it */
val LocalRemote = staticCompositionLocalOf { false }

/**
 * On a TV a field is read-only until OK: the D-pad passes through it on its way down the page, and a writable field
 * would bring a keyboard over half the screen (`showKeyboardOnFocus = false` does not stop the TextFieldValue field).
 * OK makes it writable and brings the keyboard; leaving the field makes it read-only again.
 */
@Stable
class RemoteEdit(private val remote: Boolean) {
    var editing by mutableStateOf(!remote)
        private set
    val readOnly get() = !editing

    fun modifier(keyboard: SoftwareKeyboardController?, focus: FocusManager, singleLine: Boolean): Modifier =
        if (!remote) Modifier else Modifier
            .onFocusChanged { if (!it.isFocused) editing = false }
            .onPreviewKeyEvent {
                when {
                    // a one-line field keeps Up and Down for its cursor: the remote could never reach the dialog's buttons
                    singleLine && (it.key == Key.DirectionDown || it.key == Key.DirectionUp) -> {
                        if (it.type == KeyEventType.KeyDown) {
                            focus.moveFocus(if (it.key == Key.DirectionDown) FocusDirection.Down else FocusDirection.Up)
                        }
                        true
                    }
                    editing || it.key != Key.DirectionCenter -> false
                    else -> {
                        if (it.type == KeyEventType.KeyUp) { editing = true; keyboard?.show() }
                        true
                    }
                }
            }
}

@Composable
fun rememberRemoteEdit(): RemoteEdit {
    val remote = LocalRemote.current
    return remember(remote) { RemoteEdit(remote) }
}

/** A row without an action is a stop for the remote (and only for it): otherwise a long list would not scroll on a TV. */
@Composable
fun Modifier.remoteStop(): Modifier {
    if (!LocalRemote.current) return this
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    return border(3.dp, if (focused) MaterialTheme.colorScheme.primary else Color.Transparent)
        .focusable(interactionSource = interaction)
}

/** the field's modifier for [edit] */
@Composable
fun Modifier.remoteEdit(edit: RemoteEdit, singleLine: Boolean = false): Modifier =
    this.then(edit.modifier(LocalSoftwareKeyboardController.current, LocalFocusManager.current, singleLine))

@Composable
fun warningColor(): Color = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) WARNING_DARK else WARNING_LIGHT

private fun Color.luminance() = 0.2126f * red + 0.7152f * green + 0.0722f * blue

/** a remark shown on a card or in the panel */
class Remark(val text: String, val error: Boolean, val action: (@Composable () -> Unit)? = null)

/** for a screen reader: whether it is an error or a warning is otherwise only a colour or a sign */
@Composable
fun Remark.spoken(): String = stringResource(if (error) R.string.say_error else R.string.say_warning, text)

/** "★" of a remembered place or moment is said in a word */
@Composable
fun Modifier.sayStarred(label: String, starred: Boolean): Modifier {
    if (!starred) return this
    val said = label + ", " + stringResource(R.string.state_starred)
    return semantics { contentDescription = said }
}

/** A card of the builder: the header opens and closes it; the remarks stay visible when it is closed. */
@Composable
fun BuilderCard(
    tag: String,
    title: String,
    summary: String,
    open: Boolean,
    onToggle: () -> Unit,
    remarks: List<Remark>,
    onReset: (() -> Unit)?,
    focus: FocusRequester? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    // an offer goes away when it is done; the focus of a remote that was on it stays in the card
    val remote = LocalRemote.current
    val header = focus ?: remember { FocusRequester() }
    val unfolded = stringResource(if (open) R.string.state_open else R.string.state_closed)
    val offers by rememberUpdatedState(remarks.any { it.action != null })
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(offers) {
        if (!offers && held && remote) {
            withFrameNanos { }
            header.requestFocus()
        }
        held = false
    }
    Card(
        Modifier.fillMaxWidth().testTag(tag),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh),
        border = if (focused) BorderStroke(3.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .focusRequester(header)
                .clickable(interaction, null, role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = unfolded }
                .heightIn(min = 48.dp)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
                if (summary.isNotEmpty()) Text(
                    summary,
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = if (open) 4 else 2,
                )
            }
            Text(if (open) "▴" else "▾", Modifier.clearAndSetSemantics { }, color = colors.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
        }
        if (remarks.isNotEmpty()) {
            Column(
                Modifier.onFocusChanged { if (offers) held = it.hasFocus }.padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                remarks.forEach {
                    val said = it.spoken()
                    Text(
                        (if (it.error) "✕ " else "! ") + it.text,
                        Modifier.semantics { contentDescription = said },
                        color = if (it.error) colors.error else warningColor(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    it.action?.invoke()
                }
            }
        }
        if (open) {
            Column(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = {
                    content()
                    if (onReset != null) {
                        TextButton(onClick = onReset, Modifier.align(Alignment.End)) { Text(stringResource(R.string.card_reset)) }
                    }
                },
            )
        }
    }
}

@Composable
fun Label(text: String, heading: Boolean = false) {
    Text(text, if (heading) Modifier.semantics { heading() } else Modifier, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Hint(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = color)
}

/** chips of which one is chosen */
@Composable
fun <T> Choice(items: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit) {
    FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (value, label) ->
            // a chip calls itself a checkbox; here only one of them can be chosen
            FilterChip(value == selected, { onSelect(value) }, { Text(label) }, Modifier.semantics { role = Role.RadioButton })
        }
    }
}

private val STEP_BUTTON = Modifier.size(48.dp)

/** − value + ; the value opens a dialog when [onValue] is given */
@Composable
fun Stepper(label: String, value: String, onMinus: () -> Unit, onPlus: () -> Unit, onValue: (() -> Unit)? = null) {
    Column {
        Label(label)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val less = stringResource(R.string.value_less, label)
            val more = stringResource(R.string.value_more, label)
            OutlinedButton(onClick = onMinus, STEP_BUTTON.semantics { contentDescription = less; stateDescription = value }, contentPadding = PaddingValues(0.dp)) { Text("−") }
            if (onValue != null) {
                val change = stringResource(R.string.value_change, label)
                TextButton(onClick = onValue, Modifier.widthIn(min = 56.dp).semantics { contentDescription = "$change: $value" }) {
                    Text(value, fontFamily = FontFamily.Monospace)
                }
            } else {
                Text(value, Modifier.widthIn(min = 56.dp).padding(horizontal = 8.dp), fontFamily = FontFamily.Monospace)
            }
            OutlinedButton(onClick = onPlus, STEP_BUTTON.semantics { contentDescription = more; stateDescription = value }, contentPadding = PaddingValues(0.dp)) { Text("+") }
        }
    }
}

@Composable
fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 48.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * A phone on its side or a low split: there the keyboard leaves a dialog about 100 dp, and the title and the buttons
 * of an AlertDialog push the field or themselves out. The window without the keyboard is measured, so that the dialog
 * does not change under the typing hand.
 */
@Composable
private fun lowWindow(): Boolean =
    with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 420.dp && !LocalRemote.current

/** only the content, without a title and buttons of its own */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LowDialog(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = BasicAlertDialog(onDismiss) {
    Surface(shape = RoundedCornerShape(16.dp), color = AlertDialogDefaults.containerColor, tonalElevation = AlertDialogDefaults.TonalElevation) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), content = content)
    }
}

@Composable
private fun CloseButton(onDismiss: () -> Unit) {
    val cancel = stringResource(R.string.dialog_cancel)
    TextButton(onDismiss, Modifier.size(48.dp).semantics { contentDescription = cancel }, contentPadding = PaddingValues(0.dp)) { Text("✕") }
}

/** A value typed in a dialog: [read] returns null for what it does not understand. */
@Composable
fun <T> ValueDialog(
    title: String,
    initial: String,
    hint: String?,
    read: (String) -> T?,
    onDone: (T) -> Unit,
    onDismiss: () -> Unit,
    number: Boolean = false,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    var bad by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val edit = rememberRemoteEdit()
    val done = {
        val value = read(text)
        if (value == null) bad = true else onDone(value)
    }
    val low = lowWindow()
    val note = if (bad) stringResource(R.string.dialog_bad) else hint.orEmpty()
    val field: @Composable (Modifier) -> Unit = {
        OutlinedTextField(
            text,
            { text = it; bad = false },
            it.focusRequester(focus).remoteEdit(edit, singleLine = true).testTag("value").semantics { if (bad) error(note) },
            singleLine = true,
            isError = bad,
            label = if (!low) null else ({
                Text(if (note.isEmpty()) title else if (bad) note else "$title · $note", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }),
            supportingText = if (low) null else ({ Text(note, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }),
            keyboardOptions = KeyboardOptions(
                autoCorrectEnabled = false,
                keyboardType = if (number) KeyboardType.Text else KeyboardType.Ascii,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { done() }),
            readOnly = edit.readOnly,
        )
    }
    if (low) LowDialog(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            field(Modifier.weight(1f))
            CloseButton(onDismiss)
            TextButton(onClick = done) { Text(stringResource(R.string.dialog_ok)) }
        }
    } else AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { field(Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = done) { Text(stringResource(R.string.dialog_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
}

/** A long list with a search; [extra] is a first row such as "a number". */
@Composable
fun <T> ListDialog(
    title: String,
    items: List<T>,
    label: (T) -> String,
    onPick: (T) -> Unit,
    onDismiss: () -> Unit,
    extra: Pair<String, () -> Unit>? = null,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val edit = rememberRemoteEdit()
    val shown = remember(query, items) { items.filter { query.isBlank() || label(it).contains(query.trim(), ignoreCase = true) } }
    val low = lowWindow()
    val keyboard = LocalSoftwareKeyboardController.current
    val search: @Composable (Modifier) -> Unit = {
        OutlinedTextField(
            query,
            { query = it },
            it.remoteEdit(edit, singleLine = true),
            singleLine = true,
            label = { Text(stringResource(R.string.dialog_search)) },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Search),
            // the list is filtered already; the key only uncovers it
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            readOnly = edit.readOnly,
        )
    }
    val list: @Composable (Modifier) -> Unit = { modifier ->
        LazyColumn(modifier) {
            if (extra != null) {
                item { TextButton(onClick = extra.second) { Text(extra.first) } }
            }
            items(shown) {
                Text(
                    label(it),
                    Modifier.fillMaxWidth().clickable { onPick(it) }.heightIn(min = 48.dp).wrapContentHeight().padding(vertical = 10.dp, horizontal = 4.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
    if (low) LowDialog(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            search(Modifier.weight(1f))
            CloseButton(onDismiss)
        }
        list(Modifier.weight(1f, fill = false))
    } else AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                search(Modifier.fillMaxWidth())
                list(Modifier.heightIn(max = 360.dp))
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}
