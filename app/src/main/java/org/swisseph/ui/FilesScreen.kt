package org.swisseph.ui

import android.content.ActivityNotFoundException
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.swisseph.data.CatalogFile
import org.swisseph.data.Download
import org.swisseph.data.DownloadProblem
import org.swisseph.builder.NumberedBodies
import org.swisseph.data.EpheCatalog
import org.swisseph.data.EpheFile
import swisseph.R

/** the years people ask for; the other blocks of the catalogue open on demand */
private val NEAR_YEARS = -3000..2999

/** `1200–1799`; years before Christ as swetest writes them: 0 = 1 BC, -1 = 2 BC */
fun years(start: Int, end: Int): String = if (start < 0) "$start … $end" else "$start–$end"

@Composable
private fun size(bytes: Long): String = Formatter.formatFileSize(LocalContext.current, bytes)

@Composable
private fun DownloadProblem.text(): String = stringResource(
    when (this) {
        DownloadProblem.Network -> R.string.download_Network
        DownloadProblem.Server -> R.string.download_Server
        DownloadProblem.NotFound -> R.string.download_NotFound
        DownloadProblem.NoSpace -> R.string.download_NoSpace
        DownloadProblem.Damaged -> R.string.download_Damaged
        DownloadProblem.NotWritten -> R.string.store_NotWritten
    },
)

/** The ephemeris files: what is there, what can be added, the downloads, the import and the deletion. */
@Composable
fun FilesScreen(vm: CliViewModel) {
    val ephe by vm.epheState.collectAsStateWithLifecycle()
    LaunchedEffect(ephe) { vm.loadFiles() }
    val files by vm.files.collectAsStateWithLifecycle()
    val imports by vm.imports.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.import(it) }

    var allYears by rememberSaveable { mutableStateOf(false) }
    var moons by rememberSaveable { mutableStateOf(false) }
    var asteroid by rememberSaveable { mutableStateOf(false) }
    var number by rememberSaveable { mutableStateOf(false) }
    var license by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }

    // the row of a deleted file is gone, and with it the focus of a remote: it goes to the next one
    val remote = LocalRemote.current
    val focus = remember { FocusRequester() }
    var neighbour by remember { mutableStateOf<String?>(null) }
    var gone by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(files) {
        if (gone != null && files.orEmpty().none { it.path == gone }) {
            withFrameNanos { }
            if (remote) runCatching { focus.requestFocus() }
            gone = null
        }
    }

    val names = files.orEmpty().map { it.path.substringAfterLast('/') }.toSet()
    val active = downloads.active.filter { it.problem == null }.map { it.path }.toSet()
    val numbered = numberedNames()

    LazyColumn(Modifier.fillMaxSize().testTag("files"), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.files_hint), style = MaterialTheme.typography.bodyMedium)
                files?.let { list ->
                    val covered = list.filter { it.path.startsWith("sepl") }.mapNotNull { EpheCatalog.startYear(it.path) }.sorted()
                    Text(
                        stringResource(R.string.files_years, covered.joinToString(", ") { years(it, it + 599) }) + "\n" +
                            stringResource(R.string.files_space, size(list.sumOf { it.size }), size(remember(list) { vm.freeSpace })),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            try {
                                pick.launch(arrayOf("*/*"))
                            } catch (_: ActivityNotFoundException) {
                                toast(context, R.string.no_app)
                            }
                        },
                        enabled = imports.active == null,
                    ) { Text(stringResource(R.string.action_import)) }
                    OutlinedButton(onClick = { license = true }) { Text(stringResource(R.string.files_license)) }
                }
                imports.active?.let {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(R.string.import_active, it, size(imports.bytes)))
                }
                imports.messages.forEach { Text(it, color = MaterialTheme.colorScheme.primary) }
            }
            HorizontalDivider()
        }

        if (downloads.active.isNotEmpty()) {
            header("downloads", R.string.files_downloads)
            items(downloads.active, key = { "d:" + it.path }) { DownloadRow(it, vm) }
        }

        header("years", R.string.files_by_years)
        // above its rows: they would push it, and the focus of a remote, off the screen
        item("all years") {
            val all = years(EpheCatalog.blocks.first().start, EpheCatalog.blocks.last().end)
            Fold(if (allYears) stringResource(R.string.files_less) else stringResource(R.string.files_all_years, all)) { allYears = !allYears }
        }
        items(EpheCatalog.blocks.filter { allYears || it.start in NEAR_YEARS }, key = { "y:${it.start}" }) { block ->
            CatalogRow(years(block.start, block.end), null, block.files, names, active) { vm.ask(it) }
        }

        header("bodies", R.string.files_bodies)
        item("asteroid") {
            ListItem(
                supportingContent = { Text(stringResource(R.string.files_asteroid_text)) },
                modifier = Modifier.clickable { asteroid = true }.testTag("add_asteroid"),
            ) { Text(stringResource(R.string.files_asteroid)) }
        }
        item("names") {
            CatalogRow(stringResource(R.string.files_names), EpheCatalog.names.name, listOf(EpheCatalog.names), names, active) { vm.ask(it) }
        }
        item("moons") {
            Fold(if (moons) stringResource(R.string.files_less) else stringResource(R.string.files_moons, EpheCatalog.moons.size)) { moons = !moons }
        }
        if (moons) items(EpheCatalog.moons, key = { "m:" + it.path }) { f ->
            val n = f.name.substringBefore('.').filter { it.isDigit() }.toInt()
            val name = numbered[n]?.let { "$n  $it" } ?: "$n"
            CatalogRow(name, f.name, listOf(f), names, active) { vm.ask(it) }
        }

        header("jpl", R.string.files_jpl)
        item("de440") {
            CatalogRow("DE440 · 1550–2650", stringResource(R.string.files_jpl_text), listOf(EpheCatalog.de440), names, active) { vm.ask(it) }
        }

        header("installed", R.string.files_installed)
        items(files.orEmpty(), key = { it.path }) {
            InstalledRow(it, if (it.path == neighbour) Modifier.focusRequester(focus) else Modifier) { deleting = it.path }
        }
    }

    if (asteroid) ListDialog(
        stringResource(R.string.files_asteroid), NumberedBodies.ASTEROIDS, { "${it.number}  ${numbered[it.number]}" },
        onPick = { asteroid = false; vm.askAsteroid(it.number) },
        onDismiss = { asteroid = false },
        extra = stringResource(R.string.files_number) to { asteroid = false; number = true },
    )
    if (number) ValueDialog(
        stringResource(R.string.files_number), "", "1–999999",
        read = { it.trim().toIntOrNull()?.takeIf { n -> EpheCatalog.asteroid(n) != null } },
        onDone = { number = false; vm.askAsteroid(it) },
        onDismiss = { number = false }, number = true,
    )
    deleting?.let { path ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.file_delete_title, path.substringAfterLast('/'))) },
            text = { Text(stringResource(R.string.file_delete_text, size(files.orEmpty().firstOrNull { it.path == path }?.size ?: 0))) },
            confirmButton = { TextButton(onClick = {
                val all = files.orEmpty().map { it.path }
                val i = all.indexOf(path)
                neighbour = all.getOrNull(i + 1) ?: all.getOrNull(i - 1)
                gone = path
                deleting = null
                vm.delete(path)
            }) { Text(stringResource(R.string.file_delete)) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.dialog_cancel)) } },
        )
    }
    if (license) {
        val text = remember { runCatching { context.assets.open("ephe/LICENSE").bufferedReader().use { it.readText() } }.getOrDefault("") }
        AlertDialog(
            onDismissRequest = { license = false },
            title = { Text(stringResource(R.string.files_license)) },
            text = { Text(text, Modifier.remoteStop().verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall) },
            confirmButton = { TextButton(onClick = { license = false }) { Text(stringResource(R.string.dialog_ok)) } },
        )
    }
}

private fun LazyListScope.header(key: String, title: Int) = item("h:$key") {
    Text(
        stringResource(title),
        Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall,
    )
}

/** as wide as the rows around it: "down" of a remote passes by a narrow button */
@Composable
private fun Fold(text: String, onClick: () -> Unit) =
    ListItem(modifier = Modifier.clickable(onClick = onClick)) { Text(text, color = MaterialTheme.colorScheme.primary) }

/** what can be added; a press asks, it does not download yet */
@Composable
private fun CatalogRow(
    title: String, text: String?, files: List<CatalogFile>, installed: Set<String>, active: Set<String>, onAsk: (List<CatalogFile>) -> Unit,
) {
    val missing = files.filter { it.name !in installed }
    val coming = missing.any { it.path in active }
    val asks = missing.isNotEmpty() && !coming
    val state = when {
        missing.isEmpty() -> stringResource(R.string.files_have)
        coming -> stringResource(R.string.files_coming)
        else -> size(missing.sumOf { it.size })
    }
    ListItem(
        supportingContent = text?.let { { Text(it) } },
        trailingContent = { Text(state) },
        // for a remote the row stays the same stop while its file arrives: another modifier would lose the focus
        modifier = if (asks || LocalRemote.current) Modifier.clickable(onClickLabel = stringResource(R.string.download_action)) { if (asks) onAsk(missing) } else Modifier,
    ) { Text(title) }
}

@Composable
private fun InstalledRow(file: EpheFile, modifier: Modifier, onDelete: () -> Unit) {
    val context = LocalContext.current
    ListItem(
        supportingContent = {
            val date = DateUtils.formatDateTime(
                context, file.modified,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME,
            )
            Text(stringResource(if (file.bundled) R.string.file_bundled else R.string.file_imported) + " · " + date)
        },
        trailingContent = { Text(size(file.size)) },
        modifier = modifier.then(if (file.bundled) Modifier.remoteStop() else Modifier.clickable(onClickLabel = stringResource(R.string.file_delete), onClick = onDelete)),
    ) { Text(file.path, fontFamily = FontFamily.Monospace) }
}

@Composable
private fun DownloadRow(d: Download, vm: CliViewModel) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(d.path, fontFamily = FontFamily.Monospace)
        Progress(listOf(d))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (d.problem != null) {
                OutlinedButton(onClick = { EpheCatalog.find(d.path.substringAfterLast('/'))?.let { vm.ask(listOf(it)) } }) {
                    Text(stringResource(R.string.action_retry))
                }
            }
            OutlinedButton(onClick = { vm.cancel(listOf(d)) }) {
                Text(stringResource(if (d.problem == null) R.string.dialog_cancel else R.string.download_drop))
            }
        }
    }
}

/** how far the downloads of one request are; a failed one says why */
@Composable
private fun Progress(list: List<Download>) {
    val problem = list.firstNotNullOfOrNull { it.problem }
    if (problem != null) {
        Text(problem.text(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        return
    }
    val bytes = list.sumOf { it.bytes }
    val total = list.sumOf { it.size }.coerceAtLeast(1)
    LinearProgressIndicator({ (bytes.toFloat() / total).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
    Text(
        stringResource(if (list.any { it.running }) R.string.download_running else R.string.download_waiting, size(bytes), size(total)),
        style = MaterialTheme.typography.bodySmall,
    )
}

/**
 * Beside a remark of the builder about missing files: the download, or how far it is.
 *
 * @param jpl the files are for `-ejpl` and the line must name them
 * @param onMoshier the way out without files; null where Moshier has no such body
 */
@Composable
fun FilesOffer(vm: CliViewModel, files: List<CatalogFile>, jpl: String? = null, onMoshier: (() -> Unit)? = null) {
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val mine = downloads.active.filter { d -> files.any { it.path == d.path } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (mine.isNotEmpty()) Progress(mine)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // one button for both: another one in its place would lose the focus of a remote
            val busy = mine.isNotEmpty() && mine.none { it.problem != null }
            Button(onClick = { if (busy) vm.cancel(mine) else vm.ask(files, jpl) }, Modifier.testTag("offer")) {
                val known = files.all { it.size > 0 }
                Text(
                    if (busy) stringResource(R.string.dialog_cancel)
                    else stringResource(R.string.download_action) + if (known) " · " + size(files.sumOf { it.size }) else "",
                )
            }
            if (onMoshier != null) OutlinedButton(onClick = onMoshier) { Text(stringResource(R.string.download_moshier)) }
        }
    }
}

/** What will be downloaded, how much and from where: nothing starts without it. */
@Composable
fun DownloadDialog(vm: CliViewModel) {
    val state by vm.asked.collectAsStateWithLifecycle()
    val ask = state ?: return
    val total = ask.files.sumOf { it.size }
    val ready = !ask.loading && ask.problem == null && ask.fits
    val big = total > CliViewModel.BIG_DOWNLOAD
    AlertDialog(
        onDismissRequest = vm::dismissAsk,
        title = { Text(stringResource(R.string.download_title)) },
        text = {
            Column(Modifier.testTag("download").verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (ask.files.size > 1) Text(stringResource(R.string.download_total, size(total)))
                ask.files.forEach {
                    Text(it.name + if (it.size > 0) " · " + size(it.size) else "", fontFamily = FontFamily.Monospace)
                }
                Text(
                    stringResource(R.string.download_from, ask.files.map(EpheCatalog::source).distinct().joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall,
                )
                ask.asteroid?.let { n ->
                    Toggle(stringResource(R.string.download_long), !ask.files.first().name.endsWith("s.se1")) { long -> vm.askAsteroid(n, !long) }
                }
                if (ask.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                val trouble = ask.problem?.text() ?: if (ask.fits) null else DownloadProblem.NoSpace.text()
                if (trouble != null) Text(trouble, color = MaterialTheme.colorScheme.error)
                if (ready && !ask.online) Hint(stringResource(R.string.download_offline), warningColor())
                if (ready && big && ask.online) {
                    Hint(stringResource(if (ask.metered) R.string.download_mobile else R.string.download_wifi), warningColor())
                }
            }
        },
        confirmButton = {
            val choice = ready && big && ask.metered && ask.online
            if (choice) TextButton(onClick = { vm.download(false) }) { Text(stringResource(R.string.download_by_mobile)) }
            TextButton(onClick = { vm.download(big) }, enabled = ready, modifier = Modifier.testTag("download_ok")) {
                Text(stringResource(if (choice) R.string.download_by_wifi else R.string.download_action))
            }
        },
        dismissButton = { TextButton(onClick = vm::dismissAsk) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}
