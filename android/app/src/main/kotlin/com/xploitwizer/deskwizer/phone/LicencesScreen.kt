package com.xploitwizer.deskwizer.phone

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.xploitwizer.deskwizer.LicencesActivity
import com.xploitwizer.deskwizer.R
import com.xploitwizer.deskwizer.desktop.LocalLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A quiet way to the licences, at the end of a screen. */
@Composable
fun LicencesLink(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Say(
        stringResource(R.string.licences_link), Words.small,
        modifier.clip(CircleShape).clickable(role = Role.Button) { context.startActivity(Intent(context, LicencesActivity::class.java)) }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        color = LocalLook.current.dim,
    )
}

@Composable
fun LicencesScreen() {
    val context = LocalContext.current
    val paragraphs by produceState(emptyList<String>()) { value = withContext(Dispatchers.IO) { paragraphs(context) } }
    // The text is as long as a book. Only what is visible gets drawn.
    LazyColumn(
        Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp).pane(),
        contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Say(stringResource(R.string.licences_title), Words.hero) }
        item { Say(stringResource(R.string.licences_body)) }
        items(paragraphs) { Say(it, Words.small, color = LocalLook.current.dim) }
    }
}

/** Written by scripts/licences.mjs. */
private fun paragraphs(context: Context): List<String> =
    context.assets.open("licences.txt").bufferedReader().use { it.readText() }.split(Regex("\n\\s*\n")).map { it.replace(WRAP, " ") }

/** The end of a full line inside a paragraph. The texts are wrapped for screens wider than a phone. */
private val WRAP = Regex("(?<=[^\n]{50})\n(?=[A-Za-z\"'])(?!Copyright)")
