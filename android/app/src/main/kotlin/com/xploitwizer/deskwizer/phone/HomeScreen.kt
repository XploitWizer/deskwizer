package com.xploitwizer.deskwizer.phone

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.xploitwizer.deskwizer.R
import com.xploitwizer.deskwizer.ScreenConnection
import com.xploitwizer.deskwizer.desktop.Danger
import com.xploitwizer.deskwizer.desktop.Icons
import com.xploitwizer.deskwizer.desktop.LocalLook
import com.xploitwizer.deskwizer.desktop.Symbol
import com.xploitwizer.deskwizer.helper.ScreenState
import com.xploitwizer.deskwizer.remote.Remote
import com.xploitwizer.deskwizer.start.Starter
import com.xploitwizer.deskwizer.tv.DesktopView
import com.xploitwizer.deskwizer.tv.Tvs

/** Where the desktop can be seen. */
private enum class Place(val icon: ImageVector, val label: Int) {
    LAPTOP(Icons.laptop, R.string.place_laptop),
    TV(Icons.tv, R.string.place_tv),
    TABLET(Icons.tablet, R.string.place_tablet),
    PHONE(Icons.phone, R.string.place_phone),
}

/** The computer is on: its live picture, where to see it, and a dock with what one needs at hand. */
@Composable
fun HomeScreen(state: ScreenState, remote: Remote, onTouchpad: () -> Unit) {
    var place by rememberSaveable { mutableStateOf(Place.LAPTOP) }
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 120.dp),
            Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                if (DesktopView.isSupported) LiveMonitor(remote, stringResource(R.string.place_phone)) { ScreenConnection.showOnPhone() }
                else PaintedMonitor()
                Status(state)
                Say(stringResource(R.string.where), Words.title, Modifier.fillMaxWidth().padding(top = 4.dp))
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
                    for (choice in Place.entries) if (choice != Place.PHONE || DesktopView.isSupported) PlaceTile(choice, choice == place) { place = choice }
                }
                AnimatedContent(place, transitionSpec = { (fadeIn() + slideInVertically { it / 10 }) togetherWith fadeOut() }) { shown ->
                    Column(Modifier.fillMaxWidth().pane().padding(20.dp), Arrangement.spacedBy(16.dp)) {
                        when (shown) {
                            Place.LAPTOP -> OnLaptop(state)
                            Place.TABLET -> OnTablet(state)
                            Place.TV -> OnTv()
                            Place.PHONE -> OnPhone()
                        }
                    }
                }
                StartHereNextTime()
                LicencesLink()
            }
        }
        PhoneDock(state, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), onTouchpad)
    }
}

@Composable
private fun Status(state: ScreenState) {
    val look = LocalLook.current
    val tvs = Tvs.connected.values
    val live = state.connected > 0 || tvs.isNotEmpty()
    val text = when {
        tvs.isNotEmpty() -> stringResource(R.string.tv_showing, tvs.joinToString())
        state.connected > 0 -> pluralStringResource(R.plurals.screens_connected, state.connected, state.connected)
        else -> stringResource(R.string.no_screens)
    }
    Row(Modifier.pane(CircleShape).padding(horizontal = 16.dp, vertical = 9.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        Box(Modifier.size(9.dp).background(if (live) Color(0xFF2EB872) else look.dim.copy(alpha = 0.5f), CircleShape))
        Say(text, Words.strong)
    }
}

@Composable
private fun RowScope.PlaceTile(place: Place, chosen: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    val background by animateColorAsState(if (chosen) look.accent else if (look.dark) Color(0xFF1A1E2B).copy(alpha = 0.82f) else Color.White.copy(alpha = 0.80f))
    val ink by animateColorAsState(if (chosen) look.onAccent else look.text)
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(20.dp)).background(background).clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = chosen }.padding(vertical = 14.dp, horizontal = 4.dp),
        Arrangement.spacedBy(7.dp), Alignment.CenterHorizontally,
    ) {
        Symbol(place.icon, ink, 28.dp)
        Say(stringResource(place.label), Words.small, color = ink, align = TextAlign.Center)
    }
}

@Composable
private fun OnLaptop(state: ScreenState) {
    val address = state.addresses.firstOrNull() ?: return NoNetwork()
    Point(1, stringResource(R.string.laptop_network))
    Point(2, stringResource(R.string.laptop_open)) {
        SelectionContainer {
            Say(
                "http://$address", Words.title.copy(fontFamily = FontFamily.Monospace),
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(LocalLook.current.hover).padding(14.dp), align = TextAlign.Center,
            )
        }
    }
    Point(3, stringResource(R.string.laptop_allow))
}

@Composable
private fun OnTablet(state: ScreenState) {
    val address = state.addresses.firstOrNull() ?: return NoNetwork()
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
        QrCode("http://$address/#token=${state.token}", Modifier.widthIn(max = 240.dp).fillMaxWidth())
        Say(stringResource(R.string.connect_scan), align = TextAlign.Center)
        Say(stringResource(R.string.connect_private), Words.small, color = LocalLook.current.dim, align = TextAlign.Center)
    }
}

@Composable
private fun OnTv() {
    val context = LocalContext.current
    if (!DesktopView.isSupported) return Way(Icons.tv, R.string.tv_app_title, R.string.tv_app_body)
    Way(Icons.cast, R.string.tv_cast_title, R.string.tv_cast_body) {
        MainButton(stringResource(R.string.tv_cast_open), Modifier.fillMaxWidth()) { openCasting(context) }
        QuietButton(stringResource(R.string.tv_mirror_open), Modifier.fillMaxWidth()) { ScreenConnection.showOnPhone() }
    }
    Way(Icons.tv, R.string.tv_app_title, R.string.tv_app_body)
    Way(Icons.cable, R.string.tv_cable_title, R.string.tv_cable_body)
}

@Composable
private fun OnPhone() {
    Say(stringResource(R.string.phone_body))
    MainButton(stringResource(R.string.phone_open), Modifier.fillMaxWidth()) { ScreenConnection.showOnPhone() }
}

@Composable
private fun NoNetwork() = Say(stringResource(R.string.no_network))

@Composable
fun Point(number: Int, text: String, extra: (@Composable () -> Unit)? = null) {
    val look = LocalLook.current
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(26.dp).background(look.accent, CircleShape), Alignment.Center) { Say("$number", Words.small.copy(fontWeight = Words.strong.fontWeight), color = look.onAccent) }
        Column(Modifier.weight(1f).padding(top = 2.dp), Arrangement.spacedBy(10.dp)) {
            Say(text)
            extra?.invoke()
        }
    }
}

@Composable
private fun Way(icon: ImageVector, title: Int, body: Int, actions: (@Composable () -> Unit)? = null) {
    val look = LocalLook.current
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.size(42.dp).background(look.hover, RoundedCornerShape(13.dp)), Alignment.Center) { Symbol(icon, look.text, 22.dp) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Say(stringResource(title), Words.strong)
            Say(stringResource(body), Words.small, color = look.dim)
            if (actions != null) Column(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp)) { actions() }
        }
    }
}

/** Always at hand, like the dock on the desktop. */
@Composable
private fun PhoneDock(state: ScreenState, modifier: Modifier, onTouchpad: () -> Unit) {
    val context = LocalContext.current
    val look = LocalLook.current
    val solid = if (look.dark) Color(0xFF202534) else Color.White
    Row(modifier.pane(RoundedCornerShape(28.dp), solid).padding(8.dp), Arrangement.spacedBy(6.dp)) {
        DockButton(Icons.mouse, stringResource(R.string.touchpad), look.accent, look.onAccent, onTouchpad)
        val onScreen = state.soundOnScreen
        DockButton(if (onScreen) Icons.screen else Icons.phone, stringResource(R.string.sound), look.hover, look.text) {
            ScreenConnection.setSoundOnScreen(context, !onScreen)
            Toast.makeText(context, if (onScreen) R.string.sound_on_phone else R.string.sound_on_screen, Toast.LENGTH_SHORT).show()
        }
        DockButton(Icons.power, stringResource(R.string.stop), Danger.copy(alpha = 0.16f), Danger) { ScreenConnection.stop() }
    }
}

@Composable
private fun DockButton(icon: ImageVector, label: String, background: Color, ink: Color, onClick: () -> Unit) {
    Column(
        Modifier.clip(RoundedCornerShape(21.dp)).clickable(role = Role.Button, onClick = onClick).size(102.dp, 68.dp).padding(top = 5.dp),
        Arrangement.spacedBy(5.dp), Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(58.dp, 34.dp).background(background, CircleShape), Alignment.Center) { Symbol(icon, ink, 21.dp) }
        Say(label, Words.small, align = TextAlign.Center)
    }
}

/** Offered while a computer-started desktop runs, so that next time no computer is needed. */
@Composable
private fun StartHereNextTime() {
    val context = LocalContext.current
    val busy = Starter.state as? Starter.State.Busy
    if (Starter.isPaired(context) && busy == null) return
    Column(Modifier.fillMaxWidth().pane().padding(20.dp), Arrangement.spacedBy(12.dp)) {
        Say(stringResource(R.string.pair_offer), Words.strong)
        Say(busy?.let { stringResource(it.step) } ?: stringResource(R.string.pair_offer_body), Words.small, color = LocalLook.current.dim)
        Problem(Starter.state)
        if (busy == null) QuietButton(stringResource(R.string.pair_offer_yes), Modifier.fillMaxWidth()) { Starter.pairWithHelper(context) }
    }
}

/** Always dark on white: many scanners cannot read inverted codes. */
@Composable
private fun QrCode(text: String, modifier: Modifier) {
    val matrix = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0)) }
    val description = stringResource(R.string.qr_description)
    Box(modifier.aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Color.White).semantics { contentDescription = description }) {
        Canvas(Modifier.padding(22.dp).fillMaxSize()) {
            val cell = size.width / matrix.width
            for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
                // Slight overlap hides hairlines between cells.
                if (matrix[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}

/** The page where the phone finds wireless TVs. Makers hide it in different places. */
private fun openCasting(context: Context) {
    for (action in listOf("com.samsung.wfd.LAUNCH_WFD_PICKER_DLG", Settings.ACTION_CAST_SETTINGS, "android.settings.WIFI_DISPLAY_SETTINGS")) {
        try {
            return context.startActivity(Intent(action))
        } catch (_: ActivityNotFoundException) {
        } catch (_: SecurityException) {
        }
    }
    Toast.makeText(context, R.string.tv_cast_missing, Toast.LENGTH_LONG).show()
}
