package com.hrslauncher.ui.components

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import com.hrslauncher.data.GameEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset

/** Square tile art for apps (full-bleed adaptive icons) and user images, cached in memory. */
object ArtCache {
    private val bitmaps = object : LruCache<String, Bitmap>(48 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }
    private val palettes = LruCache<String, Palette>(128)

    fun key(pkg: String?, customPath: String?) = customPath ?: "pkg:$pkg"

    fun peek(pkg: String?, customPath: String?): Bitmap? = bitmaps.get(key(pkg, customPath))

    fun invalidate(pkg: String) {
        bitmaps.remove("pkg:$pkg")
        palettes.remove("pkg:$pkg")
    }

    suspend fun load(context: Context, pkg: String?, customPath: String?): Bitmap? = withContext(Dispatchers.IO) {
        val k = key(pkg, customPath)
        bitmaps.get(k) ?: run {
            val bmp = when {
                customPath != null -> runCatching { BitmapFactory.decodeFile(customPath) }.getOrNull()
                pkg != null -> renderAppTile(context, pkg, 384)
                else -> null
            }
            bmp?.also { bitmaps.put(k, it) }
        }
    }

    suspend fun palette(key: String, bmp: Bitmap): Palette = withContext(Dispatchers.Default) {
        palettes.get(key) ?: Palette.from(bmp).maximumColorCount(16).generate().also { palettes.put(key, it) }
    }

    /**
     * Console-style square tile for an installed app. Adaptive icons are drawn edge to edge
     * (the 72dp visible area fills the tile); legacy icons sit on a color sampled from them.
     */
    private fun renderAppTile(context: Context, pkg: String, size: Int): Bitmap? {
        val pm = context.packageManager
        val drawable = try {
            pm.getApplicationIcon(pkg)
        } catch (e: PackageManager.NameNotFoundException) {
            return null
        }
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        if (drawable is AdaptiveIconDrawable) {
            val inset = (size * 18f / 72f).toInt()
            val bounds = android.graphics.Rect(-inset, -inset, size + inset, size + inset)
            val bg = drawable.background
            if (bg != null) {
                bg.bounds = bounds
                bg.draw(canvas)
            } else {
                canvas.drawColor(android.graphics.Color.WHITE)
            }
            drawable.foreground?.let {
                it.bounds = bounds
                it.draw(canvas)
            }
        } else {
            val icon = drawable.toBitmap(size, size)
            val p = Palette.from(icon).generate()
            canvas.drawColor(p.getDarkMutedColor(p.getDominantColor(0xFF20232D.toInt())))
            val iconSize = (size * 0.68f).toInt()
            val offset = ((size - iconSize) / 2).toFloat()
            canvas.drawBitmap(Bitmap.createScaledBitmap(icon, iconSize, iconSize, true), offset, offset, null)
        }
        return out
    }
}

@Composable
fun rememberArt(pkg: String?, customPath: String?): ImageBitmap? {
    val ctx = LocalContext.current.applicationContext
    val art by produceState(ArtCache.peek(pkg, customPath)?.asImageBitmap(), pkg, customPath) {
        value = ArtCache.peek(pkg, customPath)?.asImageBitmap()
        if (value == null) value = ArtCache.load(ctx, pkg, customPath)?.asImageBitmap()
    }
    return art
}

data class ArtColors(val deep: Color, val accent: Color) {
    companion object {
        val Default = ArtColors(Color(0xFF0B1630), Color(0xFF1E3A70))
    }
}

@Composable
fun rememberArtColors(pkg: String?, customPath: String?): ArtColors {
    val ctx = LocalContext.current.applicationContext
    val colors by produceState(ArtColors.Default, pkg, customPath) {
        val bmp = ArtCache.load(ctx, pkg, customPath) ?: return@produceState
        val p = ArtCache.palette(ArtCache.key(pkg, customPath), bmp)
        val fallback = 0xFF0B1630.toInt()
        value = ArtColors(
            deep = Color(p.getDarkVibrantColor(p.getDarkMutedColor(fallback))),
            accent = Color(p.getVibrantColor(p.getDominantColor(fallback))),
        )
    }
    return colors
}

private val grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** Square tile artwork for a game/app; [dim] greys it out (e.g. app uninstalled). */
@Composable
fun ArtImage(pkg: String?, customPath: String?, modifier: Modifier = Modifier, dim: Boolean = false) {
    val art = rememberArt(pkg, customPath)
    Box(modifier.background(Color(0xFF1A1D27))) {
        if (art != null) {
            Image(
                bitmap = art,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                colorFilter = if (dim) grayscale else null,
                alpha = if (dim) 0.55f else 1f,
            )
        }
    }
}

/**
 * Full-screen hero art behind the home screen. Uses the custom background if the user set one,
 * otherwise a soft blur of the tile art over a palette gradient.
 */
@Composable
fun GameBackdrop(game: GameEntry, modifier: Modifier = Modifier) {
    val bg = game.backgroundPath
    if (bg != null) {
        AsyncImage(
            model = File(bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.fillMaxSize(),
        )
        return
    }
    val art = rememberArt(game.packageName, game.iconPath)
    val colors = rememberArtColors(game.packageName, game.iconPath)
    // An 8x8 thumbnail drawn with bilinear filtering is a cheap, API-independent blur.
    val tiny = remember(art) {
        art?.let { Bitmap.createScaledBitmap(it.asAndroidBitmap(), 8, 8, true).asImageBitmap() }
    }
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.deep, Color.Black)))
            // Soft glows of the art's main color, like the PS5's ambient game backgrounds.
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(colors.accent.copy(alpha = 0.8f), Color.Transparent),
                        center = Offset(size.width * 0.72f, size.height * 0.18f),
                        radius = size.maxDimension * 0.75f,
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(colors.accent.copy(alpha = 0.3f), Color.Transparent),
                        center = Offset(size.width * 0.12f, size.height * 0.95f),
                        radius = size.maxDimension * 0.5f,
                    )
                )
            }
    ) {
        if (tiny != null) {
            Image(
                bitmap = tiny,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                // A hint of the art's shapes; more turns multi-colored icons into mud.
                alpha = 0.3f,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (Build.VERSION.SDK_INT >= 31) Modifier.blur(40.dp, BlurredEdgeTreatment.Rectangle) else Modifier),
            )
        }
    }
}
