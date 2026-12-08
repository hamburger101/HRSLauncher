package com.hrslauncher.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.focus.focusProperties
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.focusable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.focusRequester
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import com.hrslauncher.ui.theme.LocalPalette
import com.hrslauncher.ui.theme.Palettes
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.RingStyle
import com.hrslauncher.ui.keyboard.KeyboardFlag
import com.hrslauncher.ui.theme.ts
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow

/** Text style in design units (see [ts]). SST stand-in: the system sans with light weights. */
@Composable
@ReadOnlyComposable
fun psStyle(size: Int, weight: FontWeight = FontWeight.Normal, color: Color = Ps.Text): TextStyle =
    TextStyle(
        color = color,
        fontSize = size.ts,
        lineHeight = (size * 1.28f).ts,
        fontWeight = weight,
        fontFamily = FontFamily.SansSerif,
    )

fun FocusRequester.safeRequest(): Boolean = try {
    requestFocus()
    true
} catch (e: IllegalStateException) {
    false
}

/**
 * Where the first gamepad press should go when nothing has focus. After touch input Android is
 * in touch mode and focus is dropped; without this the first D-pad press would land on whatever
 * sits top-left instead of the element the screen (or open overlay) cares about. Each entry
 * lists candidates in order of preference (e.g. the last focused item, then the screen's first).
 */
object FocusFallback {
    /** Updated by the root composable. */
    var rootHasFocus = false

    /** Updated by [FocusCatcher]: focus is parked on it, not on anything the player can see. */
    var catcherHasFocus = false

    /** No visible element has focus, so the next controller press should bring the cursor back. */
    val cursorLost: Boolean get() = !rootHasFocus || catcherHasFocus

    private val stack = mutableListOf<() -> List<FocusRequester>>()

    fun push(entry: () -> List<FocusRequester>) {
        stack += entry
    }

    fun remove(entry: () -> List<FocusRequester>) {
        stack.remove(entry)
    }

    fun restore(): Boolean = candidates().any { it.safeRequest() }

    /** Where focus should go right now, best first. */
    fun candidates(): List<FocusRequester> = stack.lastOrNull()?.invoke().orEmpty()
}

/** Registers [requester] as this screen's/overlay's fallback focus target while composed. */
@Composable
fun FocusFallbackTarget(requester: FocusRequester) = FocusFallbackTarget { listOf(requester) }

/** Registers fallback focus targets, best first, while composed. */
@Composable
fun FocusFallbackTarget(candidates: () -> List<FocusRequester>) {
    val current by rememberUpdatedState(candidates)
    DisposableEffect(Unit) {
        val entry = { current() }
        FocusFallback.push(entry)
        onDispose { FocusFallback.remove(entry) }
    }
}

/**
 * Where the cursor was on one screen of the back stack. A screen leaves composition when another
 * opens on top of it; this outlives that, so Back returns to the element the player left from
 * (like a console) instead of the screen's first element. Provided per screen by the root.
 */
class ScreenFocus(private val load: () -> Any?, private val save: (Any?) -> Unit) {
    var key: Any?
        get() = load()
        set(value) = save(value)
}

val LocalScreenFocus = staticCompositionLocalOf<ScreenFocus?> { null }

/**
 * A screen's own "where the cursor is" key for screens that track focus themselves (the homes):
 * it starts where the cursor was when the player left this screen for one on top, and is kept in
 * [LocalScreenFocus] as it changes.
 */
@Composable
fun rememberScreenFocusKey(): MutableState<String?> {
    val saved = LocalScreenFocus.current
    val state = remember { mutableStateOf(saved?.key as? String) }
    LaunchedEffect(saved) { snapshotFlow { state.value }.collect { saved?.key = it } }
    return state
}

/**
 * Remembers which element of a screen had focus last, so focus can go back there (instead of to
 * the screen's first element) after a menu, dialog, the keyboard or the Control Center closes,
 * and after Back from a screen opened from here. Attach with [rememberFocus]; open the screen
 * with [focusOnOpen], or [register] it after the screen's own RequestInitialFocus.
 */
class FocusMemory(private val saved: ScreenFocus? = null) {
    private val requesters = mutableMapOf<Any, FocusRequester>()
    var last: Any? = saved?.key
        private set

    fun requester(key: Any): FocusRequester = requesters.getOrPut(key) { FocusRequester() }

    fun onFocused(key: Any) {
        last = key
        saved?.key = key
    }

    fun lastRequester(): FocusRequester? = last?.let { requesters[it] }

    /** Focuses the remembered element; false if there's none or it's gone (e.g. scrolled away). */
    fun restore(): Boolean = lastRequester()?.safeRequest() ?: false
}

@Composable
fun rememberFocusMemory(): FocusMemory {
    val saved = LocalScreenFocus.current
    return remember { FocusMemory(saved) }
}

/** The focus memory of the screen being composed, for shared rows that remember themselves. */
val LocalFocusMemory = compositionLocalOf<FocusMemory?> { null }

/** Makes this element the one [memory] returns to when it last had focus. */
fun Modifier.rememberFocus(memory: FocusMemory, key: Any): Modifier =
    focusRequester(memory.requester(key)).onFocusChanged { if (it.isFocused) memory.onFocused(key) }

/** Registers [memory] (then [initial]) as where focus goes back to on this screen. */
@Composable
fun FocusMemory.register(initial: FocusRequester) = FocusFallbackTarget { listOfNotNull(lastRequester(), initial) }

/**
 * Opens the screen on the element that had focus when the player last left it for a screen on
 * top (else [initial]), and makes both where focus goes back to after overlays.
 */
@Composable
fun FocusMemory.focusOnOpen(initial: FocusRequester) = RequestInitialFocus { listOfNotNull(lastRequester(), initial) }

/**
 * For overlays: when this leaves composition, focus (which was inside the overlay) goes back to
 * the screen underneath instead of being dropped, so the next gamepad press isn't lost.
 */
@Composable
fun RestoreFocusOnClose() {
    // Taken when the overlay opens. The moment a focused overlay disappears, Android hands focus to
    // the screen's first element (e.g. the avatar), which would also become its "last focused";
    // so where to return is decided up front.
    val before = remember { FocusFallback.candidates() }
    DisposableEffect(Unit) {
        onDispose {
            Handler(Looper.getMainLooper()).post {
                if (before.none { it.safeRequest() }) FocusFallback.restore()
            }
        }
    }
}

/**
 * Invisible first element of the app. When a focused element disappears (a menu or dialog
 * closing), Compose drops focus and Android immediately hands it back to the first focusable
 * element on screen — a real button, which would then flash, tick, scroll its list and become
 * the screen's "last focused". This catches that hand-back instead and forwards focus to where
 * the screen wants it. It only accepts focus while an overlay is open (overlays keep the D-pad
 * inside them) or nothing has focus, so D-pad navigation never lands on it.
 */
@Composable
fun FocusCatcher() {
    Box(
        Modifier
            .size(1.dp)
            // Plain (non-snapshot) reads on purpose: changing this while focused mustn't re-trigger anything.
            .focusProperties { canFocus = OpenOverlays.open || KeyboardFlag.open || !FocusFallback.rootHasFocus }
            .onFocusChanged {
                FocusFallback.catcherHasFocus = it.isFocused
                if (it.isFocused) Handler(Looper.getMainLooper()).post { FocusFallback.restore() }
            }
            .focusable()
    )
}

/**
 * How many modal overlays (menus, dialogs, busy screens, the keyboard, launch animations) are
 * open. The Control Center only opens when none are, so it never ends up hidden underneath one.
 */
object OpenOverlays {
    @Volatile
    private var count = 0
    val any: Boolean get() = count > 0

    /** Same as [any]; read by [FocusCatcher]. */
    val open: Boolean get() = count > 0

    internal fun opened() {
        count++
    }

    internal fun closed() {
        count = (count - 1).coerceAtLeast(0)
    }
}

/** Counts this overlay in [OpenOverlays] while it's composed. */
@Composable
fun TrackOverlay() {
    DisposableEffect(Unit) {
        OpenOverlays.opened()
        onDispose { OpenOverlays.closed() }
    }
}

/** Gives [requester] focus once its node is attached (retrying briefly while the screen animates in). */
@Composable
fun RequestInitialFocus(requester: FocusRequester, key: Any? = Unit) = RequestInitialFocus(key) { listOf(requester) }

/**
 * Gives focus to the first of [candidates] whose node is attached (retrying briefly while the
 * screen animates in), and registers them as where focus goes back to. Runs again when [key] changes.
 */
@Composable
fun RequestInitialFocus(key: Any? = Unit, candidates: () -> List<FocusRequester>) {
    FocusFallbackTarget(candidates)
    val current by rememberUpdatedState(candidates)
    LaunchedEffect(key) {
        delay(30)
        repeat(12) {
            if (current().any { it.safeRequest() }) return@LaunchedEffect
            delay(40)
        }
    }
}

@Composable
fun animateFocus(focused: Boolean): State<Float> =
    animateFloatAsState(if (focused) 1f else 0f, tween(160), label = "focus")

/**
 * Focus outline in the active template's style ([progress] is 0..1):
 * - PS5: a crisp white outline just outside the element, a thin dark gap so it shows on white
 *   art, and a faint outer glow.
 * - Switch Inspired: a solid cyan outline.
 * - Switch 2: a rotating rainbow outline with a white gap. It only animates while it's visible.
 */
fun Modifier.focusRing(progress: Float, shape: Shape, ring: Dp, glow: Dp): Modifier = composed {
    val palette = LocalPalette.current
    if (palette.ring == RingStyle.RAINBOW) {
        val phase = if (progress > 0.01f) {
            rememberInfiniteTransition(label = "ring")
                .animateFloat(0f, 360f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "ringPhase")
        } else {
            null
        }
        return@composed rainbowRing(progress, phase, shape, ring, palette.ringGap)
    }
    drawWithContent {
        drawContent()
        if (progress <= 0.01f) return@drawWithContent
        val r = ring.toPx()
        fun outlineAt(e: Float) = shape.createOutline(Size(size.width + e * 2, size.height + e * 2), layoutDirection, this)
        if (palette.ring == RingStyle.PS5) {
            val gap = r
            val g = glow.toPx()
            val steps = 6
            for (i in steps downTo 1) {
                val e = gap + r + g * i / steps
                val fade = 1f - (i - 1f) / steps
                translate(-e, -e) {
                    drawOutline(outlineAt(e), Color.White.copy(alpha = 0.05f * fade * progress), style = Stroke(width = g / steps + 1f))
                }
            }
            val inner = gap / 2
            translate(-inner, -inner) {
                drawOutline(outlineAt(inner), palette.ringGap.copy(alpha = palette.ringGap.alpha * progress), style = Stroke(width = gap))
            }
            val e = gap + r / 2
            translate(-e, -e) { drawOutline(outlineAt(e), palette.ringColor.copy(alpha = progress), style = Stroke(width = r)) }
        } else {
            val w = r * 1.5f
            val g = glow.toPx() * 0.6f
            translate(-(w + g / 2), -(w + g / 2)) {
                drawOutline(outlineAt(w + g / 2), palette.ringColor.copy(alpha = 0.18f * progress), style = Stroke(width = g))
            }
            val e = w / 2 + r * 0.3f
            translate(-e, -e) { drawOutline(outlineAt(e), palette.ringColor.copy(alpha = progress), style = Stroke(width = w)) }
        }
    }
}

/** The Switch 2 cursor: the gradient shader is built once per size and only its rotation changes per frame. */
private fun Modifier.rainbowRing(progress: Float, phase: State<Float>?, shape: Shape, ring: Dp, gapColor: Color): Modifier =
    drawWithCache {
        val r = ring.toPx()
        val gap = r * 1.2f
        val w = r * 1.6f
        val inner = gap / 2
        val e = gap + w / 2
        val innerOutline = shape.createOutline(Size(size.width + inner * 2, size.height + inner * 2), layoutDirection, this)
        val outerOutline = shape.createOutline(Size(size.width + e * 2, size.height + e * 2), layoutDirection, this)
        val cx = size.width / 2 + e
        val cy = size.height / 2 + e
        val shader = android.graphics.SweepGradient(cx, cy, Palettes.RainbowArgb, null)
        val matrix = android.graphics.Matrix()
        val brush = ShaderBrush(shader)
        onDrawWithContent {
            drawContent()
            if (progress <= 0.01f) return@onDrawWithContent
            matrix.setRotate(phase?.value ?: 0f, cx, cy)
            shader.setLocalMatrix(matrix)
            translate(-inner, -inner) { drawOutline(innerOutline, gapColor.copy(alpha = progress), style = Stroke(width = gap)) }
            translate(-e, -e) { drawOutline(outerOutline, brush, alpha = progress, style = Stroke(width = w)) }
        }
    }

/** Edge color for focused rows and fields: white on PS5, the cursor color on the Nintendo templates. */
@Composable
@ReadOnlyComposable
fun focusEdgeColor(): Color = LocalPalette.current.let { if (it.ring == RingStyle.PS5) it.text else it.ringColor }

/** Background of special tiles (Add, Library, Browse): slate on PS5, the template's tile color otherwise. */
@Composable
@ReadOnlyComposable
fun specialTileBrush(): Brush = LocalPalette.current.let {
    if (it.ring == RingStyle.PS5) Brush.verticalGradient(listOf(Color(0xFF3A3E4A), Color(0xFF23262F))) else SolidColor(it.tile)
}

/** Plays the navigation tick when this element receives focus. */
fun Modifier.focusSound(): Modifier = onFocusChanged { if (it.isFocused) UiSounds.move() }

/** Runs [action] on key-down of any of [keys] while this element (or a child) has focus. */
fun Modifier.onKeysDown(keys: List<Key>, action: () -> Unit): Modifier = onKeyEvent { e ->
    if (e.type == KeyEventType.KeyDown && keys.any { it == e.key }) {
        action()
        true
    } else {
        false
    }
}

/** Start / Menu — the PS5 "Options" button. */
val OptionsKeys = listOf(Key.ButtonStart, Key.Menu)

fun Context.findActivity(): Activity {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    error("No Activity in context chain")
}

fun formatPlayTime(ms: Long): String {
    if (ms <= 0L) return "—"
    val minutes = TimeUnit.MILLISECONDS.toMinutes(ms)
    if (minutes < 1) return "< 1m"
    val h = minutes / 60
    val m = minutes % 60
    return if (h > 0) "${h}h ${m}m" else "${m}m"
}

fun formatAgo(timestamp: Long, now: Long = System.currentTimeMillis()): String {
    if (timestamp <= 0L) return "Never"
    val minutes = TimeUnit.MILLISECONDS.toMinutes(now - timestamp)
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 60 * 24 -> "${minutes / 60}h ago"
        minutes < 60 * 48 -> "Yesterday"
        minutes < 60 * 24 * 30 -> "${minutes / (60 * 24)} days ago"
        else -> "${minutes / (60 * 24 * 30)} mo ago"
    }
}
