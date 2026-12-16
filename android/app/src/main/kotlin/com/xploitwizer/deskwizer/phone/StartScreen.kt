package com.xploitwizer.deskwizer.phone

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xploitwizer.deskwizer.R
import com.xploitwizer.deskwizer.desktop.Danger
import com.xploitwizer.deskwizer.desktop.LocalLook
import com.xploitwizer.deskwizer.start.PairingService
import com.xploitwizer.deskwizer.start.Starter

/** The computer is off. One button switches it on, after a setup that leads through one step at a time. */
@Composable
fun StartScreen() {
    val context = LocalContext.current
    val state = Starter.state
    val ready = Starter.isPaired(context)
    val busy = (state as? Starter.State.Busy)?.let { stringResource(it.step) }
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 28.dp),
        Arrangement.spacedBy(22.dp), Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(22.dp), Alignment.CenterHorizontally) {
            LanguageSwitch(Modifier.align(Alignment.End))
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Say(stringResource(R.string.welcome_title), Words.hero, align = TextAlign.Center)
                Say(stringResource(if (ready) R.string.welcome_ready else R.string.setup_intro), color = LocalLook.current.dim, align = TextAlign.Center)
            }
            DarkMonitor(busy, ready) { Starter.start(context) }
            Problem(state)
            if (!ready && busy == null) Setup(context)
            LicencesLink()
        }
    }
}

@Composable
fun Problem(state: Starter.State) {
    if (state !is Starter.State.Failed) return
    Column(Modifier.fillMaxWidth().pane().padding(18.dp), Arrangement.spacedBy(4.dp)) {
        Say(stringResource(state.reason), Words.strong, color = Danger)
        state.detail?.let { Say(it, Words.small, color = LocalLook.current.dim) }
    }
}

@Composable
private fun Setup(context: Context) {
    val notifications = rememberLauncherForActivityResult(RequestPermission()) { allowed ->
        if (allowed) beginPairing(context) else Toast.makeText(context, R.string.setup_needs_notifications, Toast.LENGTH_LONG).show()
    }
    val developer = Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
    val step = if (!developer) 0 else if (!Starter.onWifi(context)) 1 else 2
    Column(Modifier.fillMaxWidth().pane().padding(22.dp), Arrangement.spacedBy(16.dp)) {
        Progress(step, 3)
        when (step) {
            0 -> {
                Say(stringResource(R.string.setup_developer_title), Words.title)
                stringArrayResource(R.array.setup_developer_steps).forEachIndexed { i, text -> Point(i + 1, text) }
                MainButton(stringResource(R.string.setup_open_about), Modifier.fillMaxWidth()) { open(context, Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) }
            }
            1 -> {
                Say(stringResource(R.string.setup_wifi_title), Words.title)
                Say(stringResource(R.string.setup_wifi_body))
                MainButton(stringResource(R.string.setup_open_wifi), Modifier.fillMaxWidth()) { open(context, Intent(Settings.ACTION_WIFI_SETTINGS)) }
            }
            else -> {
                Say(stringResource(R.string.setup_pair_title), Words.title)
                stringArrayResource(R.array.setup_pair_steps).forEachIndexed { i, text -> Point(i + 1, text) }
                MainButton(stringResource(R.string.setup_begin), Modifier.fillMaxWidth()) {
                    if (Build.VERSION.SDK_INT >= 33 &&
                        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else beginPairing(context)
                }
            }
        }
    }
}

/** How far the setup is: done, current and coming steps. */
@Composable
private fun Progress(step: Int, count: Int) {
    val look = LocalLook.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (i in 0 until count) Box(Modifier.weight(1f).height(5.dp).background(if (i <= step) look.accent else look.hover, CircleShape))
        }
        Say(stringResource(R.string.setup_progress, step + 1, count), Words.small, color = look.dim)
    }
}

private fun beginPairing(context: Context) {
    PairingService.start(context)
    // Android scrolls to this entry and highlights it, on phones that support it.
    val entry = "toggle_adb_wireless"
    open(
        context,
        Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
            .putExtra(":settings:fragment_args_key", entry)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", entry) }),
    )
}

private fun open(context: Context, intent: Intent) {
    try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
