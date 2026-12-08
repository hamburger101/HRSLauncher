package com.hrslauncher.ui.theme

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.max
import kotlin.math.min

/**
 * Shared colors. The themeable ones read the active UI template's [HrsPalette]; with the PS5
 * template they are the colors sampled from the PS5 Figma frames.
 */
object Ps {
    val Bg0 = Color(0xFF05070F)
    val Bg1 = Color(0xFF0B1022)
    val Navy = Color(0xFF0A0D1A)
    val Online = Color(0xFF2ECC71)
    val Gold = Color(0xFFE8B15A)
    val Danger = Color(0xFFE5484D)

    val Text: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.text
    val TextDim: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.textDim
    val Outline: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.text.copy(alpha = 0.6f)
    val PillIdle: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.pillIdleBg
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accent
    val Tile: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.tile
    val PanelTop: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.panelTop
    val PanelBottom: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.panelBottom

    private val avatarColors = listOf(
        Color(0xFF2D6CDF), Color(0xFF1FA39A), Color(0xFF7B4FD8), Color(0xFFC2417F), Color(0xFFE07A2E),
        Color(0xFFC93C3C), Color(0xFF3F9C4A), Color(0xFFC9A227), Color(0xFF4A5872), Color(0xFF2A9FD6),
    )
    val avatarColorCount get() = avatarColors.size
    fun avatarColor(index: Int): Color = avatarColors[((index % avatarColors.size) + avatarColors.size) % avatarColors.size]
}

/**
 * The Figma frames are 1920x1080. Every size in the UI is written in those design units and
 * converted with [u], so the layout keeps the same proportions on any landscape screen.
 */
val LocalUiScale = staticCompositionLocalOf { 0.5f }
private val LocalTextScale = staticCompositionLocalOf { 0.5f }

@Composable
fun ProvideUiScale(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val scale = min(maxHeight.value / 1080f, maxWidth.value / 1920f)
        CompositionLocalProvider(
            LocalUiScale provides scale,
            // Text gets a small floor so it stays readable on phone-sized screens.
            LocalTextScale provides max(scale, 0.42f),
        ) { content() }
    }
}

val Int.u: Dp
    @Composable @ReadOnlyComposable get() = (this * LocalUiScale.current).dp

val Float.u: Dp
    @Composable @ReadOnlyComposable get() = (this * LocalUiScale.current).dp

/** Design-unit text size; ignores the system font scale like a console UI does. */
val Int.ts: TextUnit
    @Composable @ReadOnlyComposable get() = (this * LocalTextScale.current / LocalDensity.current.fontScale).sp

val Float.ts: TextUnit
    @Composable @ReadOnlyComposable get() = (this * LocalTextScale.current / LocalDensity.current.fontScale).sp

@Composable
fun HrsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palettes.PS5.accent,
            onPrimary = Color.White,
            background = Ps.Bg0,
            onBackground = Color.White,
            surface = Palettes.PS5.panelBottom,
            onSurface = Color.White,
        ),
        content = content,
    )
}
