package com.xploitwizer.deskwizer.desktop

import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.xploitwizer.deskwizer.R

/** Every app, over the whole screen. Typing searches at once; Enter opens the marked app. */
@Composable
fun Launcher(desk: Desk, leaving: Boolean, onDone: () -> Unit) {
    val look = LocalLook.current
    var query by remember { mutableStateOf("") }
    var marked by remember { mutableIntStateOf(0) }
    var menu by remember { mutableStateOf<Pair<AppEntry, Offset>?>(null) }
    val keyboard = remember { FocusRequester() }
    val grid = rememberLazyGridState()
    val found = remember(query, desk.catalog) { desk.catalog.apps.filter { it.isCalled(query.trim()) } }
    val places = remember { HashMap<AppEntry, Offset>() }
    fun open(app: AppEntry) {
        onDone()
        desk.open(app, places[app]?.let { Box(it.x.toInt(), it.y.toInt(), it.x.toInt() + 150, it.y.toInt() + 120) })
    }

    var arrived by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { arrived = true; keyboard.requestFocus() }
    LaunchedEffect(marked) { if (found.isNotEmpty() && grid.layoutInfo.visibleItemsInfo.none { it.index == marked }) grid.animateScrollToItem(marked) }
    val shown by animateFloatAsState(if (arrived && !leaving) 1f else 0f, tween(LAUNCHER_MS))

    fun key(e: androidx.compose.ui.input.key.KeyEvent): Boolean {
        val step = when (e.key) {
            Key.DirectionLeft -> -1
            Key.DirectionRight -> 1
            Key.DirectionUp -> -COLUMNS
            Key.DirectionDown -> COLUMNS
            Key.Enter, Key.NumPadEnter, Key.Escape, Key.Back -> 0
            else -> return false
        }
        if (step != 0) {
            if (e.type == KeyEventType.KeyDown && marked + step in found.indices) marked += step
        } else if (e.type == KeyEventType.KeyUp) {
            when {
                (e.key == Key.Escape || e.key == Key.Back) && menu != null -> menu = null
                e.key == Key.Escape || e.key == Key.Back -> onDone()
                else -> found.getOrNull(marked)?.let(::open)
            }
        }
        return true
    }

    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = shown }.glass(RectangleShape, look.glass.copy(alpha = if (look.dark) 0.45f else 0.30f), shadow = false)
            .onPreviewKeyEvent(::key).clickable(null, null) { if (menu != null) menu = null else onDone() },
    ) {
        Column(
            Modifier.fillMaxSize().graphicsLayer { val s = 1.06f - 0.06f * shown; scaleX = s; scaleY = s }.padding(top = 64.dp),
            Arrangement.spacedBy(36.dp), Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.width(420.dp).background(look.card, CircleShape).padding(horizontal = 16.dp, vertical = 11.dp),
                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
            ) {
                Symbol(Icons.search, look.dim)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) BasicText(stringResource(R.string.search_apps), style = Type.strong.copy(color = look.dim))
                    BasicTextField(
                        query, { query = it; marked = 0; menu = null }, Modifier.fillMaxWidth().focusRequester(keyboard),
                        singleLine = true, textStyle = Type.strong.copy(color = look.text), cursorBrush = SolidColor(look.accent),
                    )
                }
            }
            if (found.isEmpty() && query.isNotBlank()) BasicText(stringResource(R.string.no_apps_found), style = Type.strong.copy(color = look.dim))
            LazyVerticalGrid(
                GridCells.Fixed(COLUMNS), Modifier.widthIn(max = 1240.dp), grid, PaddingValues(start = 24.dp, end = 24.dp, bottom = 64.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                itemsIndexed(found, { _, app -> app.component.flattenToString() }) { i, app ->
                    var at by remember { mutableStateOf(Offset.Zero) }
                    val highlighted = i == marked && query.isNotBlank() || i == marked && marked > 0
                    Column(
                        Modifier.focusProperties { canFocus = false }.onGloballyPositioned { at = it.positionInRoot(); places[app] = at }
                            .onMenu { menu = app to at }
                            .clip(RoundedCornerShape(18.dp)).background(if (highlighted) look.hover else androidx.compose.ui.graphics.Color.Transparent)
                            .button(RoundedCornerShape(18.dp), { if (menu != null) menu = null else open(app) }).padding(vertical = 14.dp, horizontal = 8.dp),
                        Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
                    ) {
                        Image(app.icon, null, Modifier.size(76.dp))
                        BasicText(app.label, Modifier.fillMaxWidth(), style = Type.body.copy(color = look.text, textAlign = TextAlign.Center), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        menu?.let { (app, at) ->
            val pinned = desk.isPinned(app)
            Menu(
                listOf(
                    MenuEntry(stringResource(R.string.open)) { open(app) },
                    MenuEntry(stringResource(if (pinned) R.string.unpin else R.string.pin)) { desk.pin(app, !pinned) },
                    MenuEntry(stringResource(R.string.app_details)) { onDone(); desk.openDetails(app) },
                ),
                Modifier.offset { IntOffset(at.x.toInt() + 100.dp.roundToPx(), at.y.toInt() + 60.dp.roundToPx()) }.appearing(),
            ) { menu = null }
        }
    }
}

const val LAUNCHER_MS = 180
private const val COLUMNS = 7
