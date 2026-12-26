package org.swisseph.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import org.swisseph.AppLanguage
import swisseph.R

private class Link(val title: Int, val text: Int, val uri: String)

private val LINKS = listOf(
    Link(R.string.about_app_title, R.string.about_app_text, "https://github.com/krymlov/swe-android-cli"),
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
        item {
            ListItem(
                supportingContent = { Text(stringResource(R.string.about_history_text)) },
                modifier = Modifier.remoteStop(),
            ) { Text(stringResource(R.string.about_history_title)) }
        }
        item {
            ListItem(
                supportingContent = { Text(stringResource(R.string.about_net_text)) },
                modifier = Modifier.remoteStop(),
            ) { Text(stringResource(R.string.about_net_title)) }
        }
    }
}

/** 26.12.2026 (author): the language of the app, whatever that of the phone; each one is called as it calls itself */
@Composable
fun LanguageDialog(onClose: () -> Unit) {
    val activity = LocalActivity.current ?: return
    val chosen = remember { AppLanguage.chosen(activity) }
    val names = listOf<Pair<String?, String>>(null to stringResource(R.string.language_system)) + AppLanguage.TAGS.map { it to AppLanguage.nameOf(it) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.language)) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                names.forEach { (tag, name) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(tag == chosen, role = Role.RadioButton) {
                                onClose()
                                if (tag != chosen) AppLanguage.choose(activity, tag)
                            }
                            .testTag("language_${tag ?: "system"}")
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(tag == chosen, onClick = null)
                        Text(name, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.dialog_cancel)) } },
    )
}
