package com.hrslauncher.ui.keyboard

import android.os.SystemClock
import android.os.Looper
import android.os.Handler
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.KeyboardHide
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import com.hrslauncher.input.PadButton
import com.hrslauncher.ui.components.FocusFallback
import com.hrslauncher.ui.components.FocusFallbackTarget
import com.hrslauncher.ui.components.Hint
import com.hrslauncher.ui.components.ControllerHints
import com.hrslauncher.ui.components.PadGlyph
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.Scrim
import com.hrslauncher.ui.components.UiSounds
import com.hrslauncher.ui.components.absorbTaps
import com.hrslauncher.ui.components.focusEdgeColor
import com.hrslauncher.ui.components.focusRing
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.components.safeRequest
import com.hrslauncher.ui.components.trapFocus
import com.hrslauncher.ui.theme.LocalPalette
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.RingStyle
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A text field asking the HRSLauncher keyboard to edit its value. */
class KeyboardRequest(
    val owner: Any,
    val title: String,
    val initial: String,
    val maxLength: Int,
    val singleLine: Boolean,
    val restoreFocus: FocusRequester?,
    val onChange: (String) -> Unit,
    val onDone: () -> Unit,
)

/** Opens/closes the on-screen keyboard. One keyboard for the whole app; Android's IME is never used. */
@Stable
class HrsKeyboardController {
    var request by mutableStateOf<KeyboardRequest?>(null)
        private set

    fun open(request: KeyboardRequest) {
        this.request = request
    }

    fun close() {
        request = null
    }

    fun isEditing(owner: Any) = request?.owner === owner
}

val LocalHrsKeyboard = staticCompositionLocalOf { HrsKeyboardController() }

/** Read by the activity: while the keyboard is up, holding ✕/A repeats keys (e.g. Backspace). */
object KeyboardFlag {
    @Volatile
    var open = false
}

private enum class Shift { OFF, ONCE, LOCK }

private enum class Action { BACKSPACE, DONE, SHIFT, SYMBOLS, SPACE, LEFT, RIGHT, CLOSE }

/** One key: a character, or an action. [units] is its width in key widths. */
private data class KbKey(val char: String? = null, val action: Action? = null, val units: Float = 1f)

private fun chars(s: String) = s.split(" ").map { KbKey(char = it) }

private val letterRows = listOf(
    chars("1 2 3 4 5 6 7 8 9 0") + KbKey(action = Action.BACKSPACE, units = 2f),
    chars("q w e r t y u i o p @ -"),
    chars("a s d f g h j k l '") + KbKey(action = Action.DONE, units = 2f),
    listOf(KbKey(action = Action.SHIFT)) + chars("z x c v b n m , . ? !"),
    listOf(
        KbKey(action = Action.SYMBOLS, units = 2f),
        KbKey(action = Action.SPACE, units = 6f),
        KbKey(action = Action.LEFT),
        KbKey(action = Action.RIGHT),
        KbKey(action = Action.CLOSE, units = 2f),
    ),
)

private val symbolRows = listOf(
    chars("1 2 3 4 5 6 7 8 9 0") + KbKey(action = Action.BACKSPACE, units = 2f),
    chars("! @ # $ % ^ & * ( ) - ="),
    chars("~ ` | \\ / : ; \" < >") + KbKey(action = Action.DONE, units = 2f),
    chars("[ ] { } _ + ' , . ? € £"),
    letterRows[4],
)

/** Renders the keyboard while a field is being edited. Place it above the screens. */
@Composable
fun HrsKeyboardHost(controller: HrsKeyboardController) {
    val req = controller.request ?: return
    key(req) {
        HrsKeyboard(req) { controller.close() }
    }
}

private val KeyW = 112
private val KeyH = 76
private val Gap = 10

@Composable
private fun HrsKeyboard(req: KeyboardRequest, onClose: () -> Unit) {
    var text by remember { mutableStateOf(req.initial) }
    var cursor by remember { mutableIntStateOf(req.initial.length) }
    var shift by remember { mutableStateOf(if (req.initial.isEmpty()) Shift.ONCE else Shift.OFF) }
    var symbols by remember { mutableStateOf(false) }

    fun set(newText: String, newCursor: Int) {
        text = newText
        cursor = newCursor.coerceIn(0, newText.length)
        req.onChange(newText)
    }

    fun insert(s: String) {
        if (text.length + s.length > req.maxLength) return
        val typed = if (shift != Shift.OFF && !symbols) s.uppercase() else s
        set(text.substring(0, cursor) + typed + text.substring(cursor), cursor + typed.length)
        if (shift == Shift.ONCE && s.isNotBlank()) shift = Shift.OFF
    }

    fun backspace() {
        if (cursor > 0) set(text.removeRange(cursor - 1, cursor), cursor - 1)
    }

    fun move(delta: Int) {
        cursor = (cursor + delta).coerceIn(0, text.length)
    }

    fun toggleShift() {
        shift = when (shift) {
            Shift.OFF -> Shift.ONCE
            Shift.ONCE -> Shift.LOCK
            Shift.LOCK -> Shift.OFF
        }
    }

    fun done() {
        onClose()
        req.onDone()
    }

    fun perform(k: KbKey) {
        val c = k.char
        if (c != null) {
            insert(c)
            return
        }
        when (k.action) {
            Action.BACKSPACE -> backspace()
            Action.DONE -> done()
            Action.SHIFT -> toggleShift()
            Action.SYMBOLS -> symbols = !symbols
            Action.SPACE -> insert(" ")
            Action.LEFT -> move(-1)
            Action.RIGHT -> move(1)
            Action.CLOSE -> onClose()
            null -> Unit
        }
    }

    BackHandler(onBack = onClose)
    // Buttons already held down when the keyboard opened (e.g. the one that opened Search) don't type.
    val openedAt = remember { SystemClock.uptimeMillis() }
    DisposableEffect(Unit) {
        KeyboardFlag.open = true
        onDispose {
            KeyboardFlag.open = false
            // Hand focus back to the text field that was being edited.
            Handler(Looper.getMainLooper()).post {
                if (req.restoreFocus?.safeRequest() != true) FocusFallback.restore()
            }
        }
    }
    val firstKey = remember { FocusRequester() }
    RequestInitialFocus(firstKey)
    FocusFallbackTarget(firstKey)

    val slide = remember { Animatable(1f) }
    LaunchedEffect(Unit) { slide.animateTo(0f, tween(220)) }

    Box(Modifier.fillMaxSize()) {
        Scrim(0.3f, onClose)
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer { translationY = size.height * slide.value }
                .background(Brush.verticalGradient(listOf(Ps.PanelTop.copy(alpha = 0.97f), Ps.PanelBottom.copy(alpha = 0.99f))))
                .absorbTaps()
                .trapFocus()
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (e.nativeKeyEvent.downTime < openedAt) return@onPreviewKeyEvent true
                    val firstPress = e.nativeKeyEvent.repeatCount == 0
                    when (e.key) {
                        Key.ButtonX, Key.Backspace -> { backspace(); true }
                        Key.ButtonY -> { insert(" "); true }
                        Key.ButtonL1 -> { move(-1); true }
                        Key.ButtonR1 -> { move(1); true }
                        Key.ButtonL2 -> { if (e.nativeKeyEvent.repeatCount == 0) toggleShift(); true }
                        Key.ButtonR2, Key.ButtonStart, Key.Enter, Key.NumPadEnter -> { if (firstPress) done(); true }
                        Key.ButtonThumbLeft -> { if (firstPress) symbols = !symbols; true }
                        Key.MoveHome -> { cursor = 0; true }
                        Key.MoveEnd -> { cursor = text.length; true }
                        else -> {
                            // Typing on a hardware keyboard.
                            val native = e.nativeKeyEvent
                            val ch = native.unicodeChar
                            if (ch != 0 && !Character.isISOControl(ch) && !native.isFromSource(android.view.InputDevice.SOURCE_GAMEPAD)) {
                                val s = String(Character.toChars(ch))
                                if (text.length + s.length <= req.maxLength) {
                                    set(text.substring(0, cursor) + s + text.substring(cursor), cursor + s.length)
                                }
                                true
                            } else {
                                false
                            }
                        }
                    }
                }
                .padding(top = 22.u, bottom = 18.u),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Preview(req, text, cursor)
            Spacer(Modifier.height(18.u))
            val rows = if (symbols) symbolRows else letterRows
            Column(verticalArrangement = Arrangement.spacedBy(Gap.u)) {
                rows.forEachIndexed { r, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Gap.u)) {
                        row.forEachIndexed { i, k ->
                            KeyView(
                                k = k,
                                shift = shift,
                                symbols = symbols,
                                modifier = if (r == 1 && i == 0) Modifier.focusRequester(firstKey) else Modifier,
                                onPress = { perform(k) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.u))
            ControllerHints(
                listOf(
                    Hint(PadButton.WEST, "Backspace"),
                    Hint(PadButton.NORTH, "Space"),
                    Hint(PadButton.L2, "Shift"),
                    Hint(PadButton.L3, if (symbols) "ABC" else "@#:"),
                    Hint(PadButton.R2, "Done"),
                    Hint(PadButton.BACK, "Close", onClose),
                ),
            )
        }
    }
}

/** Top strip: which field is being edited, its text with a blinking caret, and the character count. */
@Composable
private fun Preview(req: KeyboardRequest, text: String, cursor: Int) {
    val blink = rememberInfiniteTransition(label = "caret")
    val caretAlpha = blink.animateFloat(1f, 0f, infiniteRepeatable(tween(530), RepeatMode.Reverse), label = "caretAlpha")
    val width = KeyW * 12 + Gap * 11
    val shape = RoundedCornerShape(10.u)
    Column(Modifier.width(width.u)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(req.title, style = psStyle(20, color = Ps.TextDim), modifier = Modifier.weight(1f))
            Text("${text.length}/${req.maxLength}", style = psStyle(18, color = Ps.TextDim))
        }
        Spacer(Modifier.height(8.u))
        Box(
            Modifier
                .fillMaxWidth()
                .height(78.u)
                .clip(shape)
                .background(if (LocalPalette.current.isLight) Color.White else Ps.Text.copy(alpha = 0.08f))
                .border(2.u, focusEdgeColor(), shape)
                .padding(horizontal = 24.u),
            contentAlignment = Alignment.CenterStart,
        ) {
            // Keep the caret in view for long text: at most 40 characters (even wide ones fit) before it.
            val start = (cursor - 40).coerceAtLeast(0)
            val before = (if (start > 0) "…" else "") + text.substring(start, cursor)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(before, style = psStyle(32), maxLines = 1, softWrap = false)
                Box(
                    Modifier
                        .padding(horizontal = 2.u)
                        .size(3.u, 40.u)
                        .graphicsLayer { alpha = caretAlpha.value }
                        .background(Ps.Accent)
                )
                Text(text.substring(cursor), style = psStyle(32), maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
            }
        }
    }
}

@Composable
private fun KeyView(k: KbKey, shift: Shift, symbols: Boolean, modifier: Modifier, onPress: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.07f else 1f, tween(110), label = "keyScale")
    val press by rememberUpdatedState(onPress)
    val scope = rememberCoroutineScope()
    val repeats = k.action == Action.BACKSPACE || k.action == Action.LEFT || k.action == Action.RIGHT
    val units = k.units
    val width: Dp = (KeyW * units + Gap * (units - 1)).u
    val shape = RoundedCornerShape(10.u)
    val isDone = k.action == Action.DONE
    val palette = LocalPalette.current
    val active = (k.action == Action.SHIFT && shift != Shift.OFF) || (k.action == Action.SYMBOLS && symbols)
    val bg = when {
        focused -> palette.keyFocusBg
        pressed -> palette.keyBg.copy(alpha = 0.6f)
        isDone -> Ps.Accent
        active -> palette.text.copy(alpha = 0.22f)
        else -> palette.keyBg
    }
    val fg = when {
        focused -> palette.keyFocusFg
        isDone -> Color.White
        else -> palette.keyFg
    }

    Box(
        modifier
            .zIndex(if (focused) 1f else 0f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .size(width, KeyH.u)
            // The cursor is drawn outside the key, so it goes before the clip.
            .focusRing(if (focused && palette.ring != RingStyle.PS5) 1f else 0f, shape, 2.u, 6.u)
            .clip(shape)
            .background(bg)
            .then(if (focused && palette.ring == RingStyle.PS5) Modifier.border(2.u, Color.White, shape) else Modifier)
            .onKeyEvent { e ->
                val center = e.key == Key.DirectionCenter
                if (center && e.type == KeyEventType.KeyDown) {
                    if (e.nativeKeyEvent.repeatCount == 0 || repeats) {
                        UiSounds.move()
                        press()
                    }
                    true
                } else {
                    center
                }
            }
            .focusable(interactionSource = src)
            .pointerInput(repeats) {
                detectTapGestures(onPress = {
                    pressed = true
                    UiSounds.move()
                    press()
                    var job: Job? = null
                    if (repeats) {
                        job = scope.launch {
                            delay(420)
                            while (true) {
                                press()
                                delay(60)
                            }
                        }
                    }
                    tryAwaitRelease()
                    job?.cancel()
                    pressed = false
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        val c = k.char
        if (c != null) {
            val label = if (shift != Shift.OFF && !symbols) c.uppercase() else c
            Text(label, style = psStyle(32, FontWeight.Normal, fg))
        } else {
            val (icon, label) = when (k.action) {
                Action.BACKSPACE -> Icons.AutoMirrored.Filled.Backspace to null
                Action.DONE -> null to "Done"
                Action.SHIFT -> Icons.Filled.ArrowUpward to null
                Action.SYMBOLS -> null to if (symbols) "ABC" else "@#:"
                Action.SPACE -> Icons.Filled.SpaceBar to null
                Action.LEFT -> Icons.AutoMirrored.Filled.KeyboardArrowLeft to null
                Action.RIGHT -> Icons.AutoMirrored.Filled.KeyboardArrowRight to null
                Action.CLOSE -> Icons.Filled.KeyboardHide to null
                null -> null to null
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) Icon(icon as ImageVector, null, tint = fg, modifier = Modifier.size(38.u))
                if (label != null) Text(label, style = psStyle(28, FontWeight.Medium, fg))
            }
            // Shortcut badge, like the PS5 keyboard's button hints.
            val shortcut = when (k.action) {
                Action.BACKSPACE -> PadButton.WEST
                Action.SPACE -> PadButton.NORTH
                Action.SHIFT -> PadButton.L2
                Action.DONE -> PadButton.R2
                Action.SYMBOLS -> PadButton.L3
                Action.LEFT -> PadButton.L1
                Action.RIGHT -> PadButton.R1
                Action.CLOSE -> PadButton.BACK
                null -> null
            }
            if (shortcut != null) {
                PadGlyph(
                    shortcut,
                    24.u,
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset((-6).u, 6.u),
                )
            }
            if (k.action == Action.SHIFT && shift == Shift.LOCK) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.u)
                        .size(22.u, 4.u)
                        .clip(RoundedCornerShape(50))
                        .background(fg)
                )
            }
        }
    }
}
