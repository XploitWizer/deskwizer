package com.xploitwizer.deskwizer.remote

import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager.LayoutParams
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.xploitwizer.deskwizer.R
import com.xploitwizer.deskwizer.desktop.Icons
import com.xploitwizer.deskwizer.desktop.Symbol
import kotlinx.coroutines.delay

/** The whole phone as touchpad and keyboard. Always dark, and almost off when nobody touches it. */
@Composable
fun TouchpadScreen(remote: Remote, title: String, onClose: () -> Unit) {
    val activity = LocalActivity.current
    var used by remember { mutableIntStateOf(0) }
    var dimmed by remember { mutableStateOf(false) }
    var touchpad by remember { mutableStateOf<Touchpad?>(null) }
    BackHandler(onBack = onClose)
    LaunchedEffect(used) {
        dimmed = false
        delay(DIM_AFTER_MS)
        dimmed = true
    }
    DisposableEffect(activity) {
        val window = activity?.window ?: return@DisposableEffect onDispose {}
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        // Otherwise a finger at the edge would leave the app instead of moving the pointer.
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        // Most phones switch a TV off together with their own screen.
        window.addFlags(LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            bars.show(WindowInsetsCompat.Type.systemBars())
            window.clearFlags(LayoutParams.FLAG_KEEP_SCREEN_ON)
            window.attributes = window.attributes.apply { screenBrightness = LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
        }
    }
    LaunchedEffect(dimmed) {
        activity?.window?.let { it.attributes = it.attributes.apply { screenBrightness = if (dimmed) 0.01f else LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(12.dp), Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f).padding(start = 8.dp), color = Ink, fontSize = 16.sp, maxLines = 1)
            Key(Icons.close, stringResource(R.string.touchpad_close), onClick = onClose)
        }
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Surface), Alignment.Center) {
            Text(stringResource(R.string.touchpad_help), Modifier.padding(32.dp), color = Ink.copy(alpha = 0.45f), fontSize = 14.sp, textAlign = TextAlign.Center)
            AndroidView({ context -> Touchpad(context, remote) { used++ }.also { touchpad = it } }, Modifier.fillMaxSize())
        }
        // Real buttons make dragging easy: hold one here, move with another finger above.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MouseButton(stringResource(R.string.touchpad_left), remote, MotionEvent.BUTTON_PRIMARY, 2f) { used++ }
            MouseButton(stringResource(R.string.touchpad_right), remote, MotionEvent.BUTTON_SECONDARY, 1f) { used++ }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Key(Icons.back, stringResource(R.string.back), Modifier.weight(1f)) { used++; remote.tap(KeyEvent.KEYCODE_BACK) }
            Key(Icons.apps, stringResource(R.string.apps), Modifier.weight(1f)) { used++; remote.onApps() }
            Key(Icons.keyboard, stringResource(R.string.touchpad_keyboard), Modifier.weight(1f)) { used++; touchpad?.toggleKeyboard() }
        }
    }
}

@Composable
private fun Key(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.height(52.dp).clip(RoundedCornerShape(16.dp)).background(Surface).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        Symbol(icon, Ink, 20.dp)
        Text(label, color = Ink, fontSize = 14.sp, maxLines = 1)
    }
}

@Composable
private fun RowScope.MouseButton(label: String, remote: Remote, button: Int, weight: Float, onUse: () -> Unit) {
    var held by remember { mutableStateOf(false) }
    Box(
        Modifier.weight(weight).height(60.dp).clip(RoundedCornerShape(16.dp)).background(if (held) Color(0xFF3A3F4B) else Surface)
            .pointerInput(remote, button) {
                awaitEachGesture {
                    awaitFirstDown()
                    onUse()
                    held = true
                    remote.press(button)
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        held = false
                        remote.release(button)
                    }
                }
            },
        Alignment.Center,
    ) { Text(label, color = Ink.copy(alpha = 0.8f), fontSize = 14.sp) }
}

private const val DIM_AFTER_MS = 20_000L
private val Ink = Color(0xFFE8EAF0)
private val Surface = Color(0xFF15171D)
