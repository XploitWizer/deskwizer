package com.xploitwizer.deskwizer.phone

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xploitwizer.deskwizer.desktop.LocalLook
import com.xploitwizer.deskwizer.desktop.Look
import com.xploitwizer.deskwizer.desktop.Symbol
import com.xploitwizer.deskwizer.desktop.Wallpaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Text sizes for holding the phone in the hand; the desktop has smaller ones. */
object Words {
    val hero = TextStyle(fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold)
    val title = TextStyle(fontSize = 19.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 15.sp, lineHeight = 22.sp)
    val strong = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    val small = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
}

/** The phone app looks like a piece of the desktop: the same scenery, the same colours. */
@Composable
fun PhoneTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val scene = Wallpaper.scene
    CompositionLocalProvider(LocalLook provides remember(dark, scene) { Look(dark, Color(scene.accent)) }) {
        BoxWithConstraints(Modifier.fillMaxSize().background(if (dark) Color(0xFF10142A) else Color(0xFFDCE8FA))) {
            // Half the size is plenty behind cards, and takes a quarter of the memory.
            val width = constraints.maxWidth / 2
            val height = constraints.maxHeight / 2
            val picture by produceState<Bitmap?>(null, scene, dark, width, height) {
                value = withContext(Dispatchers.Default) { Wallpaper.paint(scene, width, height, dark) }
            }
            Crossfade(picture, animationSpec = tween(500)) { it?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } }
            content()
        }
    }
}

@Composable
fun Say(text: String, style: TextStyle = Words.body, modifier: Modifier = Modifier, color: Color = LocalLook.current.text, align: TextAlign = TextAlign.Start) =
    BasicText(text, modifier, style.copy(color = color, textAlign = align))

@Composable
fun Modifier.pane(shape: Shape = RoundedCornerShape(24.dp), color: Color = LocalLook.current.let { if (it.dark) Color(0xFF1A1E2B).copy(alpha = 0.82f) else Color.White.copy(alpha = 0.80f) }): Modifier =
    clip(shape).background(color).border(1.dp, LocalLook.current.edge, shape)

/** The one thing to do next. */
@Composable
fun MainButton(label: String, modifier: Modifier = Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    val look = LocalLook.current
    Row(
        modifier.clip(CircleShape).background(look.accent).clickable(role = Role.Button, onClick = onClick).heightIn(min = 52.dp).padding(horizontal = 26.dp, vertical = 12.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        icon?.let { Symbol(it, look.onAccent, 20.dp) }
        Say(label, Words.strong, color = look.onAccent, align = TextAlign.Center)
    }
}

@Composable
fun QuietButton(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val look = LocalLook.current
    Box(
        modifier.clip(CircleShape).background(look.hover).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 22.dp, vertical = 12.dp),
        Alignment.Center,
    ) { Say(label, Words.strong, align = TextAlign.Center) }
}
