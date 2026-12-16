package com.xploitwizer.deskwizer.phone

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xploitwizer.deskwizer.R
import com.xploitwizer.deskwizer.ScreenConnection
import com.xploitwizer.deskwizer.desktop.LocalLook
import com.xploitwizer.deskwizer.helper.ScreenState

/** Asks whether a new screen may connect. Only a button answers; a stray tap must not decide anything. */
@Composable
fun ApprovalSheet(state: ScreenState) {
    val look = LocalLook.current
    val digits = state.code.toString().padStart(6, '0')
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = 420f)) }
    BackHandler { ScreenConnection.decide(state.requestId, false) }
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown.value.coerceIn(0f, 1f) }.background(Color.Black.copy(alpha = 0.55f)).clickable(null, null) {}, Alignment.BottomCenter) {
        Column(
            Modifier.navigationBarsPadding().padding(12.dp).widthIn(max = 520.dp).graphicsLayer { translationY = (1 - shown.value) * 400f }
                .pane(RoundedCornerShape(32.dp), if (look.dark) Color(0xFF1B1F2C) else Color.White).padding(24.dp),
            Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally,
        ) {
            Say(stringResource(R.string.allow_title), Words.title)
            Row(
                Modifier.clearAndSetSemantics { text = AnnotatedString("${digits.take(3)} ${digits.drop(3)}") },
                Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
            ) {
                digits.forEachIndexed { i, digit ->
                    Box(
                        Modifier.padding(start = if (i == 3) 10.dp else 0.dp).width(44.dp).background(look.hover, RoundedCornerShape(14.dp)).padding(vertical = 10.dp),
                        Alignment.Center,
                    ) { Say("$digit", Words.hero.copy(fontSize = 32.sp), color = look.accent) }
                }
            }
            Say(stringResource(R.string.allow_body), color = look.dim, align = TextAlign.Center)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuietButton(stringResource(R.string.refuse), Modifier.weight(1f)) { ScreenConnection.decide(state.requestId, false) }
                MainButton(stringResource(R.string.allow), Modifier.weight(1f)) { ScreenConnection.decide(state.requestId, true) }
            }
        }
    }
}
