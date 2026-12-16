package com.xploitwizer.deskwizer.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/** A click target that lights up under the mouse. Keys always go to apps, so it never takes focus. */
fun Modifier.button(shape: Shape, onClick: () -> Unit, hover: Color? = null, label: String? = null): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    focusProperties { canFocus = false }
        .clip(shape)
        .background(if (hovered) hover ?: LocalLook.current.hover else Color.Transparent)
        .hoverable(source)
        .clickable(source, indication = null, onClickLabel = label, onClick = onClick)
}

/** The right mouse button, or a long press where there is no mouse. */
fun Modifier.onMenu(open: () -> Unit): Modifier = composed {
    val action by rememberUpdatedState(open)
    pointerInput(Unit) {
        awaitEachGesture {
            // Ahead of the click handler inside, which would take any button.
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type != PointerEventType.Press) return@awaitEachGesture
            val finger = event.changes.first()
            if (event.buttons.isSecondaryPressed) {
                event.changes.forEach { it.consume() }
                action()
            } else if (finger.type == PointerType.Touch) {
                val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val change = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                        if (!change.pressed || (change.position - finger.position).getDistance() > viewConfiguration.touchSlop) break
                    }
                }
                if (ended != null) return@awaitEachGesture
                action()
                // Lifting the finger is not a click anymore.
                while (true) if (awaitPointerEvent(PointerEventPass.Initial).changes.onEach { it.consume() }.none { it.pressed }) break
            }
        }
    }
}

class MenuEntry(val label: String, val danger: Boolean = false, val action: () -> Unit)

@Composable
fun Menu(entries: List<MenuEntry?>, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val look = LocalLook.current
    Column(modifier.glass(RoundedCornerShape(12.dp), look.denseGlass).width(IntrinsicSize.Max).widthIn(min = 180.dp).padding(6.dp)) {
        for (entry in entries) {
            if (entry == null) {
                Spacer(Modifier.padding(horizontal = 10.dp, vertical = 5.dp).fillMaxWidth().height(1.dp).background(look.line))
                continue
            }
            val source = remember { MutableInteractionSource() }
            val hovered by source.collectIsHoveredAsState()
            val ink = if (hovered) (if (entry.danger) Color.White else look.onAccent) else if (entry.danger) Danger else look.text
            BasicText(
                entry.label,
                Modifier.fillMaxWidth().focusProperties { canFocus = false }.clip(RoundedCornerShape(7.dp))
                    .background(if (!hovered) Color.Transparent else if (entry.danger) Danger else look.accent)
                    .hoverable(source).clickable(source, null) { onDone(); entry.action() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                style = Type.body.copy(color = ink), maxLines = 1,
            )
        }
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    Row(modifier.glass(RoundedCornerShape(8.dp), look.denseGlass).padding(horizontal = 10.dp, vertical = 5.dp), Arrangement.Center) {
        BasicText(text, style = Type.body.copy(color = look.text), maxLines = 1)
    }
}
