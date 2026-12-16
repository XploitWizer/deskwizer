package com.xploitwizer.deskwizer.desktop

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.xploitwizer.deskwizer.R
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

/** A window with the picture it had when the overview opened. */
class OverviewItem(val window: DeskFrame, val app: AppEntry?, val picture: Bitmap?)

/** Arranges boxes of these sizes in rows inside [area], as large as they fit but never enlarged. */
fun arrange(boxes: List<Box>, area: Box, gap: Int): List<Box> {
    if (boxes.isEmpty()) return emptyList()
    val columns = ceil(sqrt(boxes.size.toDouble())).toInt()
    val rows = ceil(boxes.size / columns.toDouble()).toInt()
    val cellWidth = (area.width - gap * (columns - 1)) / columns
    val cellHeight = (area.height - gap * (rows - 1)) / rows
    return boxes.mapIndexed { i, box ->
        val row = i / columns
        val inRow = min(columns, boxes.size - row * columns)
        val scale = minOf(cellWidth / box.width.toFloat(), cellHeight / box.height.toFloat(), 0.8f)
        val w = (box.width * scale).toInt()
        val h = (box.height * scale).toInt()
        val rowLeft = area.left + (area.width - inRow * cellWidth - (inRow - 1) * gap) / 2
        val x = rowLeft + i % columns * (cellWidth + gap) + (cellWidth - w) / 2
        val y = area.top + row * (cellHeight + gap) + (cellHeight - h) / 2
        Box(x, y, x + w, y + h)
    }
}

/**
 * All windows side by side. It shows pictures of them over a copy of the wallpaper, starting exactly
 * where the windows are, so the real ones seem to move while in fact nothing but pictures does.
 */
@Composable
fun Overview(items: List<OverviewItem>, bar: Int, onPick: (DeskFrame) -> Unit, onClose: (DeskFrame) -> Unit, onDone: () -> Unit) {
    val look = LocalLook.current
    val screen = LocalPlace.current.screen
    val scope = rememberCoroutineScope()
    val spread = remember { Animatable(0f) }
    val keyboard = remember { FocusRequester() }
    var left by remember { mutableStateOf(items) }
    var picked by remember { mutableStateOf<DeskFrame?>(null) }
    val targets = remember(left) { arrange(left.map { it.window.box }, Box(screen.width / 12, screen.height / 9, screen.width * 11 / 12, screen.height * 10 / 11), screen.width / 24) }

    fun leave(window: DeskFrame?) {
        if (spread.targetValue == 0f && spread.isRunning) return
        picked = window
        window?.let(onPick)
        scope.launch { spread.animateTo(0f, tween(MOVE_MS, easing = FastOutSlowInEasing)); onDone() }
    }
    LaunchedEffect(Unit) { keyboard.requestFocus(); spread.animateTo(1f, tween(MOVE_MS, easing = FastOutSlowInEasing)) }

    Box(
        Modifier.fillMaxSize()
            .onPreviewKeyEvent { e -> (e.key == Key.Escape || e.key == Key.Back).also { if (it && e.type == KeyEventType.KeyUp) leave(null) } }
            .focusRequester(keyboard).focusable().clickable(null, null) { leave(null) },
    ) {
        Wallpaper.picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
        Wallpaper.blurred?.let {
            Image(
                it.asImageBitmap(), null,
                Modifier.fillMaxSize().graphicsLayer { alpha = spread.value }.drawWithContent { drawContent(); drawRect(look.glass) }, contentScale = ContentScale.FillBounds,
            )
        }
        if (left.isEmpty()) BasicText(stringResource(R.string.no_windows), Modifier.align(Alignment.Center), style = Type.title.copy(color = look.text))
        left.forEachIndexed { i, item ->
            val source = remember { MutableInteractionSource() }
            val hovered by source.collectIsHoveredAsState()
            val from = item.window.box
            val to = targets[i]
            val vanishes = item.window.minimized && item.window !== picked
            Box(
                Modifier.zIndex(if (item.window === picked) 99f else (left.size - i).toFloat())
                    .layout { part, _ ->
                        val t = spread.value
                        fun mix(a: Int, b: Int) = (a + (b - a) * t).toInt()
                        val p = part.measure(Constraints.fixed(mix(from.width, to.width).coerceAtLeast(1), mix(from.height, to.height).coerceAtLeast(1)))
                        layout(0, 0) { p.place(mix(from.left, to.left), mix(from.top, to.top)) }
                    }
                    .graphicsLayer { alpha = if (vanishes) spread.value else 1f }
                    .border(3.dp, if (hovered) look.accent else Color.Transparent, RoundedCornerShape(14.dp))
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (look.dark) Color(0xFF20232B) else Color(0xFFF6F7FA))
                    .hoverable(source).clickable(source, null) { leave(item.window) },
                Alignment.Center,
            ) {
                if (item.picture != null) Image(item.picture.asImageBitmap(), item.app?.label, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds)
                else item.app?.let { Image(it.icon, it.label, Modifier.size(72.dp)) }
                if (hovered) Box(
                    Modifier.align(Alignment.TopEnd).padding(8.dp).size(30.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.55f))
                        .button(CircleShape, { onClose(item.window); left = left - item }, Danger),
                    Alignment.Center,
                ) { Symbol(Icons.close, Color.White, 18.dp, stringResource(R.string.close)) }
            }
            Row(
                Modifier.zIndex(100f).layout { part, _ ->
                    val p = part.measure(Constraints())
                    layout(0, 0) { p.place(to.left + (to.width - p.width) / 2, to.bottom + 10.dp.roundToPx()) }
                }.graphicsLayer { alpha = (spread.value - 0.6f).coerceAtLeast(0f) / 0.4f },
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                item.app?.let { Image(it.icon, null, Modifier.size(26.dp)) }
                BasicText(item.app?.label ?: item.window.packageName, style = Type.strong.copy(color = look.text))
            }
        }
    }
}

private const val MOVE_MS = 240
