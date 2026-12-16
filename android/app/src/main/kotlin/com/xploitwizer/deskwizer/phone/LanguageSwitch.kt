package com.xploitwizer.deskwizer.phone

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Every language by its own name, so people find theirs whatever the phone is set to. */
private val LANGUAGES = listOf("en" to "English", "hi" to "हिन्दी")

/**
 * Offers the next language. Many people whose first language is Hindi keep their phone in English.
 * Before Android 13 apps follow the phone.
 */
@Composable
fun LanguageSwitch(modifier: Modifier) {
    if (Build.VERSION.SDK_INT < 33) return
    val context = LocalContext.current
    val current = LANGUAGES.indexOfFirst { it.first == LocalConfiguration.current.locales[0].language }.coerceAtLeast(0)
    val (tag, name) = LANGUAGES[(current + 1) % LANGUAGES.size]
    Say(
        name, Words.strong,
        modifier.pane(CircleShape).clickable(role = Role.Button) {
            context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
        }.padding(horizontal = 18.dp, vertical = 10.dp),
    )
}
