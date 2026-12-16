package com.xploitwizer.deskwizer.phone

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.xploitwizer.deskwizer.R
import com.xploitwizer.deskwizer.desktop.Icons
import com.xploitwizer.deskwizer.desktop.LocalLook
import com.xploitwizer.deskwizer.desktop.Symbol
import com.xploitwizer.deskwizer.desktop.Wallpaper
import com.xploitwizer.deskwizer.remote.Remote
import com.xploitwizer.deskwizer.tv.DesktopView
import kotlinx.coroutines.delay

private val Bezel = Color(0xFF0C0E14)

/** A small computer screen on the phone. What it shows depends on whether the computer is on. */
@Composable
private fun Monitor(glow: Float, content: @Composable BoxScope.() -> Unit) {
    val look = LocalLook.current
    Column(
        Modifier.fillMaxWidth().drawBehind {
            // Light on the wall behind it, once it is on.
            if (glow > 0f) drawCircle(
                Brush.radialGradient(listOf(look.accent.copy(alpha = 0.55f * glow), Color.Transparent), Offset(size.width / 2, size.height * 0.42f), size.width * 0.72f),
                size.width * 0.72f, Offset(size.width / 2, size.height * 0.42f),
            )
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Bezel).padding(8.dp)) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).drawWithContent {
                    drawContent()
                    // The live picture has square corners, so the frame covers them.
                    val r = CornerRadius(13.dp.toPx())
                    val corners = Path().apply {
                        fillType = PathFillType.EvenOdd
                        addRect(Rect(Offset.Zero, size))
                        addRoundRect(RoundRect(Rect(Offset.Zero, size), r))
                    }
                    drawPath(corners, Bezel)
                },
                content = content,
            )
        }
        // The stand
        Box(Modifier.size(86.dp, 22.dp).drawBehind {
            val neck = Path().apply {
                moveTo(size.width * 0.30f, 0f); lineTo(size.width * 0.70f, 0f)
                lineTo(size.width * 0.76f, size.height * 0.75f); lineTo(size.width * 0.24f, size.height * 0.75f); close()
            }
            drawPath(neck, Brush.verticalGradient(listOf(Color(0xFF1B1E28), Color(0xFF343A49))))
            drawRoundRect(Color(0xFF343A49), Offset(0f, size.height * 0.75f), Size(size.width, size.height * 0.25f), CornerRadius(size.height * 0.12f))
        })
    }
}

/** The real desktop, live. It is the same picture a TV gets, so showing it costs next to nothing. */
@Composable
fun LiveMonitor(remote: Remote, label: String, onClick: () -> Unit) {
    var on by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(150); on = true }
    val light by animateFloatAsState(if (on) 1f else 0f, tween(700))
    Monitor(light) {
        AndroidView({ DesktopView(it, remote) }, Modifier.fillMaxSize())
        // Like a screen warming up. It also takes the touches, which are meant for the app here.
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 1f - light)).clickable(null, null, role = Role.Button, onClickLabel = label, onClick = onClick))
    }
}

/** On phones that cannot show it live: the same wallpaper, so one still sees that it is on. */
@Composable
fun PaintedMonitor() = Monitor(1f) {
    Wallpaper.picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}

/** Switched off, with a power button where the picture would be. */
@Composable
fun DarkMonitor(busy: String?, ready: Boolean, onPower: () -> Unit) = Monitor(0f) {
    val look = LocalLook.current
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF1A1F2E), Color(0xFF0D1018), Color(0xFF0D1018)))), Alignment.Center) {
        when {
            busy != null -> Column(Modifier.padding(24.dp), Arrangement.spacedBy(18.dp), Alignment.CenterHorizontally) {
                CircularProgressIndicator(Modifier.size(44.dp), color = Color.White, trackColor = Color.White.copy(alpha = 0.12f), strokeWidth = 3.dp)
                Say(busy, Words.small, color = Color.White.copy(alpha = 0.8f), align = TextAlign.Center)
            }
            ready -> Box(
                Modifier.size(92.dp).drawBehind { drawCircle(Brush.radialGradient(listOf(look.accent.copy(alpha = 0.7f), Color.Transparent)), size.width * 0.95f) }
                    .padding(6.dp).clip(CircleShape).background(look.accent).clickable(role = Role.Button, onClick = onPower),
                Alignment.Center,
            ) { Symbol(Icons.power, look.onAccent, 38.dp, stringResource(R.string.start)) }
            else -> Symbol(Icons.logo, Color.White.copy(alpha = 0.22f), 64.dp)
        }
    }
}
