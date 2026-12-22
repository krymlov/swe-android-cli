package org.swisseph.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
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
