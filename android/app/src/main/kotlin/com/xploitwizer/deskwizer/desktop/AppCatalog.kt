package com.xploitwizer.deskwizer.desktop

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.os.LocaleList
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import androidx.core.net.toUri
import java.util.Locale

class AppEntry(val label: String, private val englishLabel: String?, val packageName: String, val component: ComponentName, val bitmap: Bitmap) {
    val icon: ImageBitmap = bitmap.asImageBitmap()

    /** Many people read their language but type in English, so both names count. */
    fun isCalled(query: String) = label.contains(query, ignoreCase = true) || englishLabel?.contains(query, ignoreCase = true) == true
}

/** The apps a person can open, sorted by name. */
class AppCatalog private constructor(val apps: List<AppEntry>) {
    private val byPackage = apps.associateBy { it.packageName }

    operator fun get(packageName: String): AppEntry? = byPackage[packageName]

    /** What most people reach for first, as far as this phone has it. */
    fun suggested(context: Context): List<String> {
        fun category(name: String) = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, name)
        val wanted = listOf(
            Intent(Intent.ACTION_VIEW, "https://example.com".toUri()),
            category(Intent.CATEGORY_APP_FILES),
            category(Intent.CATEGORY_APP_GALLERY),
            category(Intent.CATEGORY_APP_EMAIL),
            category(Intent.CATEGORY_APP_CALENDAR),
            category(Intent.CATEGORY_APP_MESSAGING),
        ).mapNotNull { context.packageManager.resolveActivity(it, 0)?.activityInfo?.packageName }
        return (wanted + listOf("com.whatsapp", "com.google.android.youtube", "com.android.settings")).distinct().filter { it in byPackage }
    }

    companion object {
        val EMPTY = AppCatalog(emptyList())

        /** Reads every app's name and icon, so call it off the main thread. */
        fun load(context: Context, iconSize: Int): AppCatalog {
            val packages = context.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val plate = Plate(iconSize)
            val apps = packages.queryIntentActivities(intent, 0)
                .filter { it.activityInfo.packageName != context.packageName }
                .map {
                    val info = it.activityInfo
                    AppEntry(
                        label = it.loadLabel(packages).toString(),
                        englishLabel = englishLabel(context, info),
                        packageName = info.packageName,
                        component = ComponentName(info.packageName, info.name),
                        bitmap = plate.draw(it.loadIcon(packages)),
                    )
                }
            return AppCatalog(apps.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label }))
        }

        /** Null for a name that is not in the app's list of texts; it is the same in every language. */
        private fun englishLabel(context: Context, info: ActivityInfo): String? {
            val text = if (info.labelRes != 0) info.labelRes else info.applicationInfo.labelRes
            if (text == 0) return null
            val english = Configuration(context.resources.configuration).apply { setLocales(LocaleList(Locale.ENGLISH)) }
            return try {
                context.createPackageContext(info.packageName, 0).createConfigurationContext(english).getString(text)
            } catch (_: PackageManager.NameNotFoundException) {
                null // removed this very moment
            } catch (_: Resources.NotFoundException) {
                null
            }
        }
    }

    /** Gives every app icon the same soft square, whatever shape the phone's maker chose. */
    private class Plate(private val size: Int) {
        private val edge = size * 0.06f
        private val shape = Path().apply { addRoundRect(edge, edge, size - edge, size - edge, size * 0.22f, size * 0.22f, Path.Direction.CW) }
        private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(70, 0, 0, 0)
            maskFilter = BlurMaskFilter(edge * 0.7f, BlurMaskFilter.Blur.NORMAL)
        }
        private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        fun draw(icon: Drawable): Bitmap {
            val bitmap = createBitmap(size, size)
            val canvas = Canvas(bitmap)
            canvas.save()
            canvas.translate(0f, edge * 0.5f)
            canvas.drawPath(shape, shadow)
            canvas.restore()
            if (icon is AdaptiveIconDrawable) {
                // Both layers are larger than what is meant to be seen.
                val inner = size - 2 * edge
                val spare = (inner * AdaptiveIconDrawable.getExtraInsetFraction()).toInt()
                val from = edge.toInt() - spare
                val to = (size - edge).toInt() + spare
                canvas.withClip(shape) {
                    drawColor(Color.WHITE)
                    for (layer in listOfNotNull(icon.background, icon.foreground)) {
                        layer.setBounds(from, from, to, to)
                        layer.draw(this)
                    }
                }
            } else {
                canvas.drawPath(shape, white)
                val inset = (size * 0.17f).toInt()
                icon.setBounds(inset, inset, size - inset, size - inset)
                icon.draw(canvas)
            }
            return bitmap
        }
    }
}
