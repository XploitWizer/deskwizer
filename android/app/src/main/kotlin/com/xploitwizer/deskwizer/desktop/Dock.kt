package com.xploitwizer.deskwizer.desktop

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.xploitwizer.deskwizer.R
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos

/** Sizes shared with the window layout and the minimize animation, in dp. */
object DockSize {
    const val ICON = 48
    const val GAP = 10
    const val HEIGHT = 66
    const val MARGIN = 8
    /** Room above the dock for enlarged icons, window previews and menus. */
    const val STRIP = 340
    const val GROWTH = 0.42f
}

/** State the dock shares with the rest of the desktop. */
class DockState {
    /** A window lies where the dock is, so it stays out of the way until the mouse comes for it. */
    var covered by mutableStateOf(false)
    /** Where each app's icon is while the mouse is elsewhere. Read by the minimize animation. */
    val places = HashMap<String, Rect>()
    /** Ends a menu or preview, for example after a click somewhere else. */
    var menuFor by mutableStateOf<String?>(null)
}

/**
 * The dock floats at the bottom of a transparent strip. Icons grow around the mouse; only their
 * layout runs while it moves, nothing is recomposed.
 */
@Composable
fun Dock(desk: Desk, state: DockState, touch: TouchArea, lively: Boolean, iconPlace: (String) -> Box?, onApps: () -> Unit, onOverview: () -> Unit) {
    val look = LocalLook.current
    val density = LocalDensity.current
    val items = desk.dock
    var mouseInside by remember { mutableStateOf(false) }
    var mouseX by remember { mutableFloatStateOf(0f) }
    var hovered by remember { mutableStateOf<String?>(null) }
    var glass by remember { mutableStateOf(Rect.Zero) }
    val centers = remember { HashMap<String, Float>() }

    // Hiding waits a moment, so a slip of the mouse does not lose the dock.
    var awake by remember { mutableStateOf(false) }
    var touched by remember { mutableIntStateOf(0) }
    var seen by remember { mutableIntStateOf(0) }
    LaunchedEffect(mouseInside, state.menuFor, touched) {
        if (mouseInside || state.menuFor != null) { delay(60); awake = true; return@LaunchedEffect }
        // A finger cannot hover, so it gets time to pick an icon.
        if (touched > seen) { seen = touched; awake = true; delay(3_500) }
        delay(450)
        awake = false
    }
    val hidden = state.covered && !awake
    val slide by animateFloatAsState(if (hidden) 1f else 0f, tween(240, easing = FastOutSlowInEasing))
    val growth by animateFloatAsState(if (mouseInside && lively && !hidden) 1f else 0f, tween(140))

    Box(
        Modifier.fillMaxSize().pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.first()
                    if (change.type != PointerType.Mouse) {
                        if (event.type == PointerEventType.Press) { mouseInside = false; hovered = null; touched++ }
                        continue
                    }
                    when (event.type) {
                        PointerEventType.Exit -> { mouseInside = false; hovered = null }
                        else -> {
                            mouseInside = true
                            mouseX = change.position.x
                            if (change.position.y > size.height - 120.dp.toPx()) {
                                hovered = centers.minByOrNull { abs(it.value - mouseX) }?.takeIf { abs(it.value - mouseX) < 44.dp.toPx() }?.key
                            }
                        }
                    }
                }
            }
        },
    ) {
        val icon = with(density) { DockSize.ICON.dp.toPx() }
        val gap = with(density) { DockSize.GAP.dp.toPx() }
        val height = with(density) { DockSize.HEIGHT.dp.toPx() }
        val margin = with(density) { DockSize.MARGIN.dp.toPx() }

        Layout(
            modifier = Modifier.fillMaxSize().graphicsLayer { translationY = slide * (height + margin * 3) },
            content = {
                Box(Modifier.glass(RoundedCornerShape(20.dp)).onGloballyPositioned { glass = it.boundsInRoot() })
                Box(Modifier.background(look.line))
                Tool(Icons.apps, stringResource(R.string.apps), listOf(look.accent, lerp(look.accent, Color.Black, 0.28f)), onApps)
                Tool(Icons.windows, stringResource(R.string.all_windows), listOf(Color(0xFF8A93A6), Color(0xFF5A6274)), onOverview)
                for (item in items) key(item.app.packageName) {
                    DockIcon(item, { state.menuFor = null; hovered = null; desk.toggle(item.app, iconPlace(item.app.packageName)) }) { state.menuFor = item.app.packageName }
                }
            },
        ) { parts, box ->
            val names = listOf(TOOL_APPS, TOOL_WINDOWS) + items.map { it.app.packageName }
            val separator = gap + 1.dp.toPx()
            // Two passes: at rest, then with every icon grown by its distance from the mouse.
            fun extra(i: Int) = if (i == 2) separator else 0f
            val total = names.indices.sumOf { (icon + gap + extra(it)).toDouble() }.toFloat() - gap
            val start = (box.maxWidth - total) / 2
            val rest = FloatArray(names.size)
            var x = start
            for (i in names.indices) { x += extra(i); rest[i] = x; x += icon + gap }
            val reach = (icon + gap) * 2.4f
            val sizes = FloatArray(names.size) { i ->
                val distance = (mouseX - rest[i] - icon / 2) / reach
                val bump = if (abs(distance) < 1) cos(distance * Math.PI.toFloat() / 2).let { it * it } else 0f
                icon * (1 + DockSize.GROWTH * growth * bump)
            }
            // The spot under the mouse stays under the mouse; the dock grows to both sides of it.
            var before = 0f
            for (i in names.indices) before += (sizes[i] - icon) * ((mouseX - rest[i]) / icon).coerceIn(0f, 1f)

            // Each takes clicks up to halfway to its neighbours and down to the edge of the dock.
            val pad = 9.dp.roundToPx()
            val items = parts.drop(2).mapIndexed { i, part -> part.measure(Constraints.fixed((sizes[i] + gap).toInt(), (sizes[i] + pad).toInt())) }
            val grown = total + sizes.sum() - icon * sizes.size
            val background = parts[0].measure(Constraints.fixed(grown.toInt() + 2 * pad, height.toInt()))
            val line = parts[1].measure(Constraints.fixed(1.dp.roundToPx(), (icon * 0.7f).toInt()))
            val floor = (box.maxHeight - margin - height + pad + icon).toInt()
            for (i in 2 until names.size) state.places[names[i]] = Rect(rest[i], box.maxHeight - margin - height + pad, rest[i] + icon, box.maxHeight - margin - height + pad + icon)
            layout(box.maxWidth, box.maxHeight) {
                var at = start - before
                background.place(at.toInt() - pad, (box.maxHeight - margin - height).toInt())
                centers.clear()
                for (i in names.indices) {
                    if (i == 2) { line.place((at + (gap + 1) / 2 - gap / 2 + 1).toInt(), floor - (icon * 0.85f).toInt()); at += separator }
                    items[i].place((at - gap / 2).toInt(), floor + pad - items[i].height)
                    centers[names[i]] = at + sizes[i] / 2
                    at += sizes[i] + gap
                }
            }
        }

        // Android's familiar line at the bottom edge shows where the dock went.
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(148.dp, 4.dp).graphicsLayer { alpha = slide * 0.9f }
                .background(Color.White, CircleShape).drawBehind { drawRoundRect(Color.Black.copy(alpha = 0.35f), cornerRadius = CornerRadius(9f), style = androidx.compose.ui.graphics.drawscope.Stroke(1f)) },
        )

        val menu = items.find { it.app.packageName == state.menuFor }
        val pointed = items.find { it.app.packageName == hovered }
        val name = when (hovered) { TOOL_APPS -> stringResource(R.string.apps); TOOL_WINDOWS -> stringResource(R.string.all_windows); else -> pointed?.app?.label }
        val above = with(density) { (margin + height + icon * DockSize.GROWTH).toDp() + 2.dp }
        when {
            menu != null -> Floating({ centers[menu.app.packageName] }, above, touch) {
                Menu(menuFor(desk, menu), Modifier.appearing(TransformOrigin(0.5f, 1f))) { state.menuFor = null; hovered = null }
            }
            hidden || name == null -> Unit
            pointed?.window != null -> Floating({ centers[pointed.app.packageName] }, above, touch) {
                key(pointed.app.packageName) { Preview(desk, pointed.app.label, pointed.window) { hovered = null } }
            }
            else -> Floating({ centers[hovered] }, above, null) { Label(name) }
        }
        if (menu == null && pointed?.window == null) SideEffect { touch[CARD] = null as Rect? }

        LaunchedEffect(hidden, mouseInside, glass) {
            val screen = with(density) { DockSize.STRIP.dp.toPx() }
            // The line is a target for fingers, which miss a narrow edge.
            val middle = glass.center.x
            val line = with(density) { 110.dp.toPx() to 18.dp.toPx() }
            touch["line"] = if (hidden) Rect(middle - line.first, screen - line.second, middle + line.first, screen) else null
            touch["dock"] = when {
                hidden -> Rect(glass.left, screen - with(density) { 5.dp.toPx() }, glass.right, screen)
                // Enlarged icons stick out. A fixed, generous area avoids telling Android at every step.
                mouseInside -> Rect(glass.left - icon, glass.top - icon * DockSize.GROWTH - gap, glass.right + icon, screen)
                else -> Rect(glass.left, glass.top, glass.right, screen)
            }
        }
    }
}

@Composable
private fun Floating(center: () -> Float?, above: androidx.compose.ui.unit.Dp, touch: TouchArea?, content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().layout { part, box ->
            val card = part.measure(Constraints(maxWidth = box.maxWidth, maxHeight = box.maxHeight))
            layout(box.maxWidth, box.maxHeight) {
                val x = ((center() ?: 0f) - card.width / 2).toInt().coerceIn(8, (box.maxWidth - card.width - 8).coerceAtLeast(8))
                card.place(x, box.maxHeight - above.roundToPx() - card.height)
            }
        },
    ) {
        // The gap down to the dock belongs to the card, so the mouse can travel there.
        Box(Modifier.onGloballyPositioned { touch?.set(CARD, it.boundsInRoot().let { r -> Rect(r.left, r.top, r.right, r.bottom + 60) }) }) { content() }
    }
}

@Composable
private fun Tool(icon: ImageVector, label: String, colors: List<Color>, onClick: () -> Unit) {
    Box(
        Modifier.focusProperties { canFocus = false }.clickable(null, null, onClickLabel = label, onClick = onClick).padding(SLOT).drawBehind {
            val edge = size.width * 0.06f
            drawRoundRect(Brush.verticalGradient(colors), Offset(edge, edge), Size(size.width - 2 * edge, size.height - 2 * edge), CornerRadius(size.width * 0.22f))
        },
        Alignment.Center,
    ) {
        Image(icon, label, Modifier.fillMaxSize(0.52f), colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.White))
    }
}

@Composable
private fun DockIcon(item: DockItem, onClick: () -> Unit, onMenu: () -> Unit) {
    val look = LocalLook.current
    // While an app starts, its icon hops: on a slow phone this can take seconds.
    val hop = if (item.launching && item.window == null) {
        rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(360, easing = FastOutSlowInEasing), RepeatMode.Reverse))
    } else null
    val open by animateFloatAsState(if (item.window == null) 0f else 1f)
    val width by animateFloatAsState(if (item.window?.focused == true && !item.window.minimized) 14f else 5f)
    Box(
        Modifier.onMenu(onMenu).focusProperties { canFocus = false }
            .clickable(null, null, onClickLabel = item.app.label, onClick = onClick).padding(SLOT)
            .drawBehind {
                val w = width.dp.toPx()
                val ink = if (item.window?.focused == true) look.accent else look.dim
                drawRoundRect(ink.copy(alpha = ink.alpha * open), Offset((size.width - w) / 2, size.height + 1.dp.toPx()), Size(w, 4.dp.toPx()), CornerRadius(2.dp.toPx()))
            },
    ) {
        Image(item.app.icon, item.app.label, Modifier.fillMaxSize().graphicsLayer {
            translationY = -(hop?.value ?: 0f) * 16.dp.toPx()
            alpha = if (item.window?.minimized == true) 0.75f else 1f
        })
    }
}

@Composable
private fun Preview(desk: Desk, label: String, window: DeskFrame, onDone: () -> Unit) {
    val look = LocalLook.current
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(window) {
        delay(350)
        desk.windows.photograph(window) { picture = it }
    }
    val image = picture ?: return Label(label)
    Column(
        Modifier.appearing(TransformOrigin(0.5f, 1f)).glass(RoundedCornerShape(14.dp), look.denseGlass)
            .button(RoundedCornerShape(14.dp), { onDone(); desk.windows.focus(window) }).padding(8.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Row(Modifier.width(220.dp), verticalAlignment = Alignment.CenterVertically) {
            BasicText(label, Modifier.weight(1f).padding(start = 4.dp), style = Type.body.copy(color = look.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.size(22.dp).button(CircleShape, { onDone(); desk.windows.close(window) }, Danger), Alignment.Center) {
                Symbol(Icons.close, look.text, 14.dp, stringResource(R.string.close))
            }
        }
        Box(Modifier.width(220.dp), Alignment.Center) {
            Image(image.asImageBitmap(), null, Modifier.widthIn(max = 220.dp).heightIn(max = 150.dp).clip(RoundedCornerShape(8.dp)))
        }
    }
}

@Composable
private fun menuFor(desk: Desk, item: DockItem): List<MenuEntry?> {
    val window = item.window
    val pinned = desk.isPinned(item.app)
    return listOfNotNull(
        MenuEntry(stringResource(if (window == null) R.string.open else R.string.show)) { desk.open(item.app) },
        window?.takeIf { !it.minimized }?.let { MenuEntry(stringResource(R.string.minimize)) { desk.windows.minimize(it) } },
    ) + null + listOf(
        MenuEntry(stringResource(if (pinned) R.string.unpin else R.string.pin)) { desk.pin(item.app, !pinned) },
        MenuEntry(stringResource(R.string.app_details)) { desk.openDetails(item.app) },
    ) + if (window == null) emptyList() else listOf(null, MenuEntry(stringResource(R.string.close), danger = true) { desk.windows.close(window) })
}

/** The part of an icon's click area that is not the icon. */
private val SLOT = PaddingValues(start = (DockSize.GAP / 2).dp, end = (DockSize.GAP / 2).dp, bottom = 9.dp)
private const val TOOL_APPS = "tool:apps"
private const val TOOL_WINDOWS = "tool:windows"
private const val CARD = "card"
