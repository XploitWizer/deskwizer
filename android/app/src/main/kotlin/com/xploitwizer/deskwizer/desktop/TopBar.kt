package com.xploitwizer.deskwizer.desktop

import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.xploitwizer.deskwizer.R
import com.xploitwizer.deskwizer.ScreenConnection
import java.text.DateFormatSymbols
import java.util.Calendar


enum class Panel { MENU, CONTROLS, CALENDAR }

@Composable
fun TopBar(desk: Desk, phone: PhoneStatus, onPanel: (Panel) -> Unit) {
    val look = LocalLook.current
    val context = LocalContext.current
    val current = desk.current
    Row(
        Modifier.fillMaxSize().glass(RectangleShape, shadow = false).padding(horizontal = 8.dp),
        Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
    ) {
        Item({ onPanel(Panel.MENU) }) { Symbol(Icons.logo, look.text, 17.dp, stringResource(R.string.app_name)) }
        BasicText(
            current?.let { desk.catalog[it.packageName]?.label } ?: stringResource(R.string.app_name),
            Modifier.padding(start = 4.dp), style = Type.body.copy(color = look.text, fontWeight = FontWeight.Bold), maxLines = 1,
        )
        Spacer(Modifier.weight(1f))
        Item({ onPanel(Panel.CONTROLS) }) {
            if (phone.wifi) Symbol(Icons.wifi, look.text, 16.dp)
            Symbol(if (phone.volume > 0) Icons.volume else Icons.muted, look.text, 16.dp)
            BasicText("${phone.battery}%", style = Type.body.copy(color = look.text))
            Battery(phone.battery, phone.charging)
        }
        Item({ onPanel(Panel.CALENDAR) }) {
            val pattern = DateFormat.getBestDateTimePattern(LocalConfiguration.current.locales[0], "EEEdMMM")
            BasicText(DateFormat.format(pattern, phone.now).toString(), style = Type.body.copy(color = look.text))
            BasicText(DateFormat.getTimeFormat(context).format(phone.now), style = Type.body.copy(color = look.text, fontWeight = FontWeight.Bold))
        }
    }
}

@Composable
private fun Item(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) = Row(
    Modifier.height(26.dp).button(RoundedCornerShape(7.dp), onClick).padding(horizontal = 9.dp),
    Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content,
)

@Composable
private fun Battery(percent: Int, charging: Boolean) {
    val look = LocalLook.current
    Box(
        Modifier.size(26.dp, 12.dp).drawBehind {
            val body = Size(size.width - 3.dp.toPx(), size.height)
            drawRoundRect(look.dim, size = body, cornerRadius = CornerRadius(3.5.dp.toPx()), style = Stroke(1.dp.toPx()))
            drawRoundRect(look.dim, Offset(size.width - 2.dp.toPx(), size.height * 0.3f), Size(2.dp.toPx(), size.height * 0.4f), CornerRadius(1.dp.toPx()))
            val pad = 2.dp.toPx()
            val color = if (charging) Color(0xFF34B95A) else if (percent <= 15) Danger else look.text
            drawRoundRect(color, Offset(pad, pad), Size((body.width - 2 * pad) * percent / 100f, body.height - 2 * pad), CornerRadius(2.dp.toPx()))
        },
        Alignment.Center,
    ) { if (charging) Symbol(Icons.bolt, if (percent > 40) Color.White else look.text, 11.dp, modifier = Modifier.padding(end = 3.dp)) }
}

/** Quick settings. Everything here is the phone's own switch, not a copy of it. */
@Composable
fun Controls(desk: Desk, phone: PhoneStatus, onScene: (Scene) -> Unit, onDone: () -> Unit) {
    val look = LocalLook.current
    val context = LocalContext.current
    val onScreen = ScreenConnection.state?.soundOnScreen ?: true
    fun settings(action: String) { onDone(); desk.openSettings(action) }
    Column(
        Modifier.appearing(TransformOrigin(0.85f, 0f)).glass(RoundedCornerShape(22.dp), look.denseGlass).width(340.dp).padding(14.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(Icons.wifi, stringResource(R.string.wifi), stringResource(if (phone.wifi) R.string.connected else R.string.off), phone.wifi) { settings(Settings.ACTION_WIFI_SETTINGS) }
            Tile(Icons.bluetooth, stringResource(R.string.bluetooth), stringResource(R.string.settings), false) { settings(Settings.ACTION_BLUETOOTH_SETTINGS) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tile(Icons.moon, stringResource(R.string.dark), stringResource(if (look.dark) R.string.on else R.string.off), look.dark) { desk.setDark(!look.dark) }
            Tile(if (onScreen) Icons.screen else Icons.volume, stringResource(R.string.sound), stringResource(if (onScreen) R.string.on_this_screen else R.string.on_the_phone), onScreen) {
                ScreenConnection.setSoundOnScreen(context, !onScreen)
            }
        }
        Row(
            Modifier.fillMaxWidth().background(look.card, RoundedCornerShape(16.dp)).padding(12.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Symbol(if (phone.volume > 0) Icons.volume else Icons.muted, look.text, 20.dp, stringResource(R.string.volume))
            Slider(phone.volume, phone::changeVolume)
        }
        Column(Modifier.fillMaxWidth().background(look.card, RoundedCornerShape(16.dp)).padding(12.dp), Arrangement.spacedBy(10.dp)) {
            BasicText(stringResource(R.string.wallpaper), style = Type.body.copy(color = look.text))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (scene in Scene.entries) {
                    val small = remember(scene, look.dark) { Wallpaper.paint(scene, 136, 84, look.dark).asImageBitmap() }
                    val chosen = scene == Wallpaper.scene
                    Image(
                        small, scene.name.lowercase(),
                        Modifier.weight(1f).height(42.dp)
                            .border(2.dp, if (chosen) look.accent else Color.Transparent, RoundedCornerShape(11.dp)).padding(3.dp)
                            .clip(RoundedCornerShape(8.dp)).clickable(null, null) { onScene(scene) },
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
    }
}

@Composable
private fun RowScope.Tile(icon: ImageVector, title: String, detail: String, on: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    Row(
        Modifier.weight(1f).background(look.card, RoundedCornerShape(16.dp)).button(RoundedCornerShape(16.dp), onClick).padding(10.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).background(if (on) look.accent else look.hover, CircleShape), Alignment.Center) {
            Symbol(icon, if (on) look.onAccent else look.text)
        }
        Column {
            BasicText(title, style = Type.body.copy(color = look.text), maxLines = 1)
            BasicText(detail, style = Type.small.copy(color = look.dim), maxLines = 1)
        }
    }
}

@Composable
private fun Slider(value: Float, onChange: (Float) -> Unit) {
    val look = LocalLook.current
    Box(
        Modifier.fillMaxWidth().height(22.dp)
            .pointerInput(Unit) { detectTapGestures(onPress = { onChange((it.x / size.width).coerceIn(0f, 1f)) }) }
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> onChange((change.position.x / size.width).coerceIn(0f, 1f)) } }
            .drawBehind {
                val r = CornerRadius(size.height / 2)
                drawRoundRect(look.hover, cornerRadius = r)
                val knob = size.height / 2
                val x = knob + (size.width - 2 * knob) * value
                drawRoundRect(look.accent, size = Size(x + knob, size.height), cornerRadius = r)
                drawCircle(Color.White, knob - 2.dp.toPx(), Offset(x, knob))
            },
    )
}

@Composable
fun Month(phone: PhoneStatus) {
    val look = LocalLook.current
    var offset by remember { mutableIntStateOf(0) }
    val today = Calendar.getInstance().apply { time = phone.now }
    val month = (today.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1); add(Calendar.MONTH, offset) }
    val blank = (month[Calendar.DAY_OF_WEEK] - month.firstDayOfWeek + 7) % 7
    val days = month.getActualMaximum(Calendar.DAY_OF_MONTH)
    Column(
        Modifier.appearing(TransformOrigin(0.9f, 0f)).glass(RoundedCornerShape(22.dp), look.denseGlass).width(300.dp).padding(16.dp),
        Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val pattern = DateFormat.getBestDateTimePattern(LocalConfiguration.current.locales[0], "MMMMyyyy")
            BasicText(DateFormat.format(pattern, month).toString(), Modifier.weight(1f).padding(start = 6.dp), style = Type.strong.copy(color = look.text))
            for ((icon, step) in listOf(Icons.back to -1, Icons.next to 1)) {
                Box(Modifier.size(28.dp).button(CircleShape, { offset += step }), Alignment.Center) { Symbol(icon, look.text, 20.dp) }
            }
        }
        val names = DateFormatSymbols.getInstance().shortWeekdays
        Row { for (i in 0..6) Cell(names[(month.firstDayOfWeek - 1 + i) % 7 + 1].take(2), look.dim) }
        for (week in 0 until (blank + days + 6) / 7) Row {
            for (i in 0..6) {
                val day = week * 7 + i - blank + 1
                val isToday = offset == 0 && day == today[Calendar.DAY_OF_MONTH]
                Cell(if (day in 1..days) "$day" else "", if (isToday) look.onAccent else look.text, if (isToday) look.accent else Color.Transparent)
            }
        }
    }
}

@Composable
private fun RowScope.Cell(text: String, ink: Color, background: Color = Color.Transparent) {
    Box(Modifier.weight(1f).height(32.dp), Alignment.Center) {
        Box(Modifier.size(30.dp).background(background, CircleShape), Alignment.Center) {
            BasicText(text, style = Type.body.copy(color = ink, textAlign = TextAlign.Center))
        }
    }
}

/** Asked twice, because stopping disconnects the screen the user is looking at. */
@Composable
fun MainMenu(onApps: () -> Unit, onOverview: () -> Unit, onSettings: () -> Unit, onDone: () -> Unit) {
    var sure by remember { mutableStateOf(false) }
    val stop = stringResource(if (sure) R.string.stop_sure else R.string.stop)
    Menu(
        listOf(
            MenuEntry(stringResource(R.string.apps)) { onDone(); onApps() },
            MenuEntry(stringResource(R.string.all_windows)) { onDone(); onOverview() },
            MenuEntry(stringResource(R.string.phone_settings)) { onDone(); onSettings() },
            null,
            MenuEntry(stop, danger = true) { if (sure) ScreenConnection.stop() else sure = true },
        ),
        Modifier.appearing(TransformOrigin(0.1f, 0f)),
        onDone = {},
    )
}
