package com.hrslauncher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import com.hrslauncher.ui.theme.LocalPalette
import com.hrslauncher.ui.theme.LocalTemplate
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.UiTemplate
import kotlin.math.sin
import kotlin.random.Random

private class Particle(
    val x: Float,
    val y: Float,
    val r: Float,
    val alpha: Float,
    val speed: Float,
    val phase: Float,
    val twinkle: Float,
)

/** Seconds since this composable started; read it inside draw lambdas so only drawing reruns. */
@Composable
fun rememberFrameTime(): State<Float> {
    val time = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { time.floatValue = (it - start) / 1_000_000_000f }
        }
    }
    return time
}

/** Drifting golden bokeh, as on the PS5 boot and library screens. */
@Composable
fun BokehLayer(
    modifier: Modifier = Modifier,
    count: Int = 90,
    bandCenter: Float = 0.6f,
    bandSpread: Float = 0.22f,
    color: Color = Ps.Gold,
    seed: Int = 7,
) {
    val particles = remember(count, bandCenter, bandSpread, seed) {
        val rnd = Random(seed)
        List(count) {
            val spread = (rnd.nextFloat() - 0.5f) * 2f * bandSpread * (0.35f + rnd.nextFloat() * 0.65f)
            Particle(
                x = rnd.nextFloat(),
                y = (bandCenter + spread).coerceIn(0f, 1f),
                r = 0.6f + rnd.nextFloat() * rnd.nextFloat() * 7f,
                alpha = 0.12f + rnd.nextFloat() * 0.55f,
                speed = 0.002f + rnd.nextFloat() * 0.008f,
                phase = rnd.nextFloat() * 6.28f,
                twinkle = 0.4f + rnd.nextFloat(),
            )
        }
    }
    val time = rememberFrameTime()
    Canvas(modifier.fillMaxSize()) {
        val t = time.value
        val unit = size.height / 1080f
        particles.forEach { p ->
            val x = ((p.x + t * p.speed) % 1f) * size.width
            val y = (p.y + sin(t * 0.25f + p.phase) * 0.012f) * size.height
            val tw = 0.6f + 0.4f * sin(t * p.twinkle + p.phase)
            val a = (p.alpha * tw).coerceIn(0f, 1f)
            val radius = p.r * unit * 2.4f
            val center = Offset(x, y)
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(color.copy(alpha = a), color.copy(alpha = 0f)),
                    center = center,
                    radius = radius * 2f,
                ),
                radius = radius * 2f,
                center = center,
            )
            if (p.r > 4f) drawCircle(color.copy(alpha = a * 0.35f), radius * 0.9f, center)
        }
    }
}

/** Boot / settings backdrop: dark gradient, warm beam from the top-left, bokeh band. */
@Composable
fun BeamBackground(modifier: Modifier = Modifier, particles: Boolean = true) {
    if (LocalTemplate.current != UiTemplate.PS5) return TemplateBackground(modifier)
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(Brush.verticalGradient(listOf(Color(0xFF16181F), Color(0xFF0C0E15), Color(0xFF07080D))))
                val origin = Offset(size.width * 0.13f, 0f)
                drawRect(
                    Brush.radialGradient(
                        listOf(Color(0x55EBD3B8), Color(0x00EBD3B8)),
                        center = origin,
                        radius = size.height * 0.95f,
                    )
                )
                rotate(degrees = -24f, pivot = origin) {
                    drawRect(
                        brush = Brush.horizontalGradient(
                            listOf(Color(0x00FFFFFF), Color(0x26FFF2E0), Color(0x00FFFFFF)),
                            startX = origin.x - size.width * 0.07f,
                            endX = origin.x + size.width * 0.07f,
                        ),
                        topLeft = Offset(origin.x - size.width * 0.07f, -size.height * 0.2f),
                        size = Size(size.width * 0.14f, size.height * 1.6f),
                    )
                }
                drawRect(Brush.verticalGradient(0.65f to Color.Transparent, 1f to Color(0x332C3A58)))
            }
    ) {
        if (particles) BokehLayer(bandCenter = 0.6f, bandSpread = 0.24f)
    }
}

/** Game / App Library backdrop: black with gold bokeh everywhere. */
@Composable
fun LibraryBackground(modifier: Modifier = Modifier) {
    if (LocalTemplate.current != UiTemplate.PS5) return TemplateBackground(modifier)
    Box(modifier.fillMaxSize().background(Color.Black)) {
        BokehLayer(count = 110, bandCenter = 0.5f, bandSpread = 0.5f, seed = 11)
    }
}

/** The flat deep navy of the "Who's using this controller?" screen. */
@Composable
fun ProfileBackground(modifier: Modifier = Modifier) {
    if (LocalTemplate.current != UiTemplate.PS5) return TemplateBackground(modifier)
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B0F1D), Color(0xFF070912))))
    )
}

/** Plain backdrop of the Nintendo templates: a soft charcoal gradient (Inspired) or flat light grey (Switch 2). */
@Composable
fun TemplateBackground(modifier: Modifier = Modifier) {
    val palette = LocalPalette.current
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(palette.backgroundAlt, palette.background)))
    )
}
