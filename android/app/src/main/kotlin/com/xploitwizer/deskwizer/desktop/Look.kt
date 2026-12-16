package com.xploitwizer.deskwizer.desktop

import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The colours of everything Deskwizer draws on the desktop. */
class Look(val dark: Boolean, accent: Color) {
    val accent = if (dark) lerp(accent, Color.White, 0.28f) else accent
    val onAccent = if (dark) Color(0xFF0B0E14) else Color.White
    val text = if (dark) Color(0xFFF3F4F8) else Color(0xFF15181F)
    val dim = text.copy(alpha = if (dark) 0.68f else 0.62f)
    val glass = if (dark) Color(0xFF171A22).copy(alpha = 0.66f) else Color.White.copy(alpha = 0.62f)
    /** For surfaces with a lot of small text. */
    val denseGlass = glass.copy(alpha = if (dark) 0.80f else 0.80f)
    val card = if (dark) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.60f)
    val hover = text.copy(alpha = if (dark) 0.12f else 0.08f)
    val edge = Color.White.copy(alpha = if (dark) 0.14f else 0.55f)
    val line = text.copy(alpha = 0.12f)
}

val LocalLook = staticCompositionLocalOf { Look(false, Color.Blue) }

/** Where the overlay window that is being drawn lies on the screen, and how big the screen is. */
class Place(val left: Int, val top: Int, val screen: IntSize)

val LocalPlace = staticCompositionLocalOf { Place(0, 0, IntSize(1, 1)) }

val Danger = Color(0xFFE5484D)

object Type {
    val small = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    val body = TextStyle(fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
    val strong = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    val title = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
}

/**
 * Texts in the language chosen for this app. Android applies that choice to the phone's own screen,
 * but not to windows on other displays, which stay in the phone's language.
 */
@Composable
private fun rememberAppLanguage(): Context {
    val here = LocalContext.current
    val app = here.applicationContext
    var chosen by remember { mutableStateOf(app.resources.configuration.locales) }
    DisposableEffect(app) {
        val changes = object : ComponentCallbacks {
            override fun onConfigurationChanged(configuration: Configuration) { chosen = configuration.locales }
            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = Unit
        }
        app.registerComponentCallbacks(changes)
        onDispose { app.unregisterComponentCallbacks(changes) }
    }
    val configuration = LocalConfiguration.current
    return remember(here, chosen, configuration) { here.createConfigurationContext(Configuration(configuration).apply { setLocales(chosen) }) }
}

@Composable
fun DeskTheme(place: Place, content: @Composable () -> Unit) {
    val look = Look(isSystemInDarkTheme(), Color(Wallpaper.scene.accent))
    val language = rememberAppLanguage()
    CompositionLocalProvider(
        LocalLook provides look, LocalPlace provides place,
        LocalContext provides language, LocalConfiguration provides language.resources.configuration, LocalResources provides language.resources,
        content = content,
    )
}

/**
 * Frosted glass. It shows the blurred wallpaper behind it rather than blurring the screen live,
 * which looks the same on the desktop and costs a small phone nothing.
 */
@Composable
fun Modifier.glass(shape: Shape, tint: Color = LocalLook.current.glass, shadow: Boolean = true): Modifier {
    val look = LocalLook.current
    val place = LocalPlace.current
    val blurred = Wallpaper.blurred?.let { remember(it) { it.asImageBitmap() } }
    var at by remember { mutableStateOf(Offset.Zero) }
    val lifted = if (shadow) dropShadow(shape, Shadow(24.dp, Color.Black.copy(alpha = if (look.dark) 0.45f else 0.22f), offset = DpOffset(0.dp, 8.dp))) else this
    return lifted
        .onGloballyPositioned { at = it.positionInRoot() }
        .clip(shape)
        .drawBehind {
            if (blurred != null) {
                withTransform({
                    translate(-at.x - place.left, -at.y - place.top)
                    scale(place.screen.width / blurred.width.toFloat(), place.screen.height / blurred.height.toFloat(), Offset.Zero)
                }) { drawImage(blurred) }
            }
            drawRect(tint)
        }
        .then(if (shadow) Modifier.border(BorderStroke(1.dp, look.edge), shape) else Modifier)
}

/** Lets a panel grow out of the thing that opened it. */
@Composable
fun Modifier.appearing(origin: TransformOrigin = TransformOrigin.Center, from: Float = 0.94f): Modifier {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(170, easing = FastOutSlowInEasing)) }
    return graphicsLayer {
        alpha = shown.value
        scaleX = from + (1 - from) * shown.value
        scaleY = scaleX
        transformOrigin = origin
    }
}
