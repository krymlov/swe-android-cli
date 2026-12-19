package org.swisseph.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import swisseph.R

/** What is there, and the import; the catalogue and the downloads come on stage 8. */
@Composable
fun FilesScreen(vm: CliViewModel) {
    val ephe by vm.epheState.collectAsStateWithLifecycle()
    LaunchedEffect(ephe) { vm.loadFiles() }
    val files by vm.files.collectAsStateWithLifecycle()
    val imports by vm.imports.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.import(it) }

    LazyColumn(Modifier.fillMaxSize().testTag("files"), contentPadding = PaddingValues(bottom = 16.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.files_hint), style = MaterialTheme.typography.bodyMedium)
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
                imports.active?.let {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(stringResource(R.string.import_active, it, Formatter.formatFileSize(context, imports.bytes)))
                }
                imports.messages.forEach { Text(it, color = MaterialTheme.colorScheme.primary) }
            }
            HorizontalDivider()
        }
        items(files.orEmpty(), key = { it.path }) {
            ListItem(
                supportingContent = {
                    val date = DateUtils.formatDateTime(
                        context, it.modified,
                        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME,
                    )
                    Text(stringResource(if (it.bundled) R.string.file_bundled else R.string.file_imported) + " · " + date)
                },
                trailingContent = { Text(Formatter.formatFileSize(context, it.size)) },
                modifier = Modifier.remoteStop(),
            ) { Text(it.path, fontFamily = FontFamily.Monospace) }
        }
    }
}

private class Link(val title: Int, val text: Int, val uri: String)

private val LINKS = listOf(
    Link(R.string.about_se_title, R.string.about_se_text, "https://github.com/aloistr/swisseph"),
    Link(R.string.about_astro_title, R.string.about_astro_text, "https://www.astro.com/swisseph/swephinfo_e.htm"),
    Link(R.string.about_doc_title, R.string.about_doc_text, "https://www.astro.com/ftp/swisseph/doc/"),
    Link(R.string.about_mail_title, R.string.about_mail_text, "mailto:swisseph@groups.io"),
    Link(R.string.about_list_title, R.string.about_list_text, "https://groups.io/g/swisseph"),
)

@Composable
fun AboutScreen() {
    val context = LocalContext.current
    LazyColumn(Modifier.fillMaxSize()) {
        items(LINKS) {
            ListItem(
                supportingContent = { Text(stringResource(it.text)) },
                leadingContent = { Image(painterResource(R.drawable.swisseph), null, Modifier.size(40.dp)) },
                modifier = Modifier.clickable {
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, it.uri.toUri()))
                    } catch (_: ActivityNotFoundException) {
                        toast(context, R.string.no_app)
                    }
                },
            ) { Text(stringResource(it.title)) }
        }
    }
}
