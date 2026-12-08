package com.hrslauncher.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.hrslauncher.ui.keyboard.KeyboardRequest
import com.hrslauncher.ui.keyboard.LocalHrsKeyboard
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.focus.focusProperties
import com.hrslauncher.data.Profile
import com.hrslauncher.input.Gamepads
import com.hrslauncher.input.GlyphKind
import com.hrslauncher.input.GlyphSpec
import com.hrslauncher.input.PadButton
import com.hrslauncher.input.PadFamily
import com.hrslauncher.ui.theme.LocalPalette
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.RingStyle
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.delay
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The PS5 pill button. Idle: translucent white with white text. Focused (or [strong]):
 * solid white with black text, slightly enlarged.
 */
@Composable
fun PsPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    width: Int = 360,
    height: Int = 80,
    enabled: Boolean = true,
    strong: Boolean = false,
    textSize: Int = 30,
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val palette = LocalPalette.current
    val bg by animateColorAsState(
        when {
            !enabled -> palette.text.copy(alpha = 0.08f)
            focused -> palette.pillFocusBg
            strong -> palette.pillStrongBg
            else -> palette.pillIdleBg
        },
        label = "pillBg",
    )
    val fg = when {
        !enabled -> palette.text.copy(alpha = 0.35f)
        focused -> palette.pillFocusFg
        strong -> palette.pillStrongFg
        else -> palette.pillIdleFg
    }
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "pillScale")
    val ps5 = palette.ring == RingStyle.PS5
    val ring by animateFocus(focused && !ps5)
    val pill = RoundedCornerShape(50)
    Row(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .widthIn(min = width.u)
            .height(height.u)
            .focusRing(ring, pill, 2.u, 8.u)
            .clip(pill)
            .background(bg)
            .then(if (focused && ps5) Modifier.border(2.u, palette.text, pill) else Modifier)
            .focusSound()
            .clickable(interactionSource = src, indication = null, enabled = enabled) {
                UiSounds.select()
                onClick()
            }
            .padding(horizontal = 36.u),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size((textSize * 1.15f).u))
            Spacer(Modifier.width(14.u))
        }
        Text(text, style = psStyle(textSize, FontWeight.Medium, fg), maxLines = 1)
    }
}

/** Round icon button, e.g. the "⋯" next to Play Game. */
@Composable
fun PsRoundButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Int = 80,
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val palette = LocalPalette.current
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "roundScale")
    val ring by animateFocus(focused && palette.ring != RingStyle.PS5)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .size(size.u)
            .focusRing(ring, CircleShape, 2.u, 8.u)
            .clip(CircleShape)
            .background(if (focused) palette.pillFocusBg else palette.pillIdleBg)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = if (focused) palette.pillFocusFg else palette.pillIdleFg,
            modifier = Modifier.size((size * 0.45f).u),
        )
    }
}

/** Small outlined label, like the Figma "Official News" chip. */
@Composable
fun PsChip(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .border(1.5f.u, Ps.Outline, RoundedCornerShape(6.u))
            .padding(horizontal = 16.u, vertical = 6.u)
    ) {
        Text(text, style = psStyle(18, FontWeight.Medium))
    }
}

/** Toggle-style choice pill (Games / Media). */
@Composable
fun PsSegment(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val ring by animateFocus(focused)
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .focusRing(ring, shape, 2.u, 8.u)
            .clip(shape)
            .background(if (selected) LocalPalette.current.pillStrongBg else Ps.PillIdle)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                onClick()
            }
            .padding(horizontal = 40.u, vertical = 14.u),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = psStyle(26, FontWeight.Medium, if (selected) LocalPalette.current.pillStrongFg else Ps.Text))
    }
}

/**
 * PS5-style text box. It never shows Android's keyboard: selecting it (✕/A, Enter or a tap)
 * opens the HRSLauncher on-screen keyboard, which edits [value] live.
 * [autoOpen] opens the keyboard as soon as the field appears (e.g. Search).
 */
@Composable
fun PsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    title: String = placeholder,
    maxLength: Int = 40,
    singleLine: Boolean = true,
    onDone: () -> Unit = {},
    leading: ImageVector? = null,
    autoOpen: Boolean = false,
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val keyboard = LocalHrsKeyboard.current
    val owner = remember { Any() }
    val requester = remember { FocusRequester() }
    val editing = keyboard.isEditing(owner)
    val currentValue by rememberUpdatedState(value)
    val change by rememberUpdatedState(onValueChange)
    val done by rememberUpdatedState(onDone)
    val open = {
        keyboard.open(
            KeyboardRequest(
                owner = owner,
                title = title,
                initial = currentValue,
                maxLength = maxLength,
                singleLine = singleLine,
                restoreFocus = requester,
                onChange = { change(it) },
                onDone = { done() },
            )
        )
    }
    LaunchedEffect(autoOpen) {
        if (autoOpen) {
            delay(250)
            open()
        }
    }
    DisposableEffect(owner) {
        onDispose { if (keyboard.isEditing(owner)) keyboard.close() }
    }
    val shape = RoundedCornerShape(8.u)
    val lit = focused || editing
    Row(
        modifier
            .focusRequester(requester)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                open()
            }
            .fillMaxWidth()
            .heightIn(min = 84.u)
            .clip(shape)
            .background(if (LocalPalette.current.isLight) Color.White else Ps.Text.copy(alpha = if (lit) 0.14f else 0.07f))
            .border(
                if (lit) 3.u else 1.u,
                if (lit && LocalPalette.current.ring != RingStyle.PS5) Ps.Accent else Ps.Text.copy(alpha = if (lit) 1f else 0.3f),
                shape,
            )
            .padding(horizontal = 26.u, vertical = 16.u),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Icon(leading, null, tint = Ps.TextDim, modifier = Modifier.size(34.u))
            Spacer(Modifier.width(18.u))
        }
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) {
                Text(placeholder, style = psStyle(30, color = Ps.TextDim), maxLines = 1, overflow = TextOverflow.Ellipsis)
            } else {
                Text(
                    value,
                    style = psStyle(30),
                    maxLines = if (singleLine) 1 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (editing) {
            Spacer(Modifier.width(14.u))
            Icon(Icons.Filled.Keyboard, null, tint = Ps.TextDim, modifier = Modifier.size(30.u))
        }
    }
}

/** Circular profile picture, or an initial on the profile's color when there's no photo. */
@Composable
fun Avatar(
    profile: Profile?,
    size: Dp,
    modifier: Modifier = Modifier,
    path: String? = profile?.avatarPath,
    colorIndex: Int = profile?.colorIndex ?: 0,
    name: String = profile?.name ?: "",
) {
    val color = Ps.avatarColor(colorIndex)
    val density = LocalDensity.current
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(color, color.copy(red = color.red * 0.45f, green = color.green * 0.45f, blue = color.blue * 0.45f)))),
        contentAlignment = Alignment.Center,
    ) {
        if (path != null) {
            AsyncImage(
                model = File(path),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                name.trim().take(1).uppercase().ifEmpty { "?" },
                style = TextStyle(
                    color = Color.White,
                    fontSize = with(density) { (size * 0.44f).toSp() / fontScale },
                    fontWeight = FontWeight.Light,
                ),
            )
        }
    }
}

/** Clock in the top-right corner, refreshed on the minute. */
@Composable
fun ClockText(use24h: Boolean, modifier: Modifier = Modifier, size: Int = 28) {
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50)
        }
    }
    val pattern = if (use24h) "HH:mm" else "h:mm a"
    Text(now.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault())), style = psStyle(size), modifier = modifier)
}

/** Controller in use plus its button layout; decides which glyph every hint shows. */
data class PadStyle(val family: PadFamily, val mapping: Map<PadButton, Int>)

val LocalPadStyle = staticCompositionLocalOf {
    PadStyle(PadFamily.PLAYSTATION, Gamepads.defaults(PadFamily.PLAYSTATION))
}

/** The glyph of whichever physical button is assigned to [button] on the controller in use. */
@Composable
fun PadGlyph(button: PadButton, size: Dp, modifier: Modifier = Modifier) {
    val style = LocalPadStyle.current
    val key = style.mapping[button] ?: return
    KeyGlyph(Gamepads.glyph(style.family, key), size, modifier)
}

/** Draws one controller button: PlayStation shapes, Xbox colored letters, Switch letters/+/−, or a labelled pill. */
@Composable
fun KeyGlyph(spec: GlyphSpec, size: Dp, modifier: Modifier = Modifier) {
    val white = Ps.Text
    when (spec.kind) {
        GlyphKind.PILL -> Box(
            modifier
                .height(size)
                .widthIn(min = size * 1.3f)
                .clip(RoundedCornerShape(size / 3))
                .background(white.copy(alpha = 0.18f))
                .padding(horizontal = size / 4),
            contentAlignment = Alignment.Center,
        ) {
            val density = LocalDensity.current
            Text(
                spec.text,
                style = TextStyle(
                    color = white,
                    fontSize = with(density) { (size * 0.46f).toSp() / fontScale },
                    fontWeight = FontWeight.SemiBold,
                ),
                maxLines = 1,
            )
        }
        GlyphKind.LETTER -> Box(
            modifier
                .size(size)
                .clip(CircleShape)
                .background(if (spec.color != null) Color(0xFF1A1C22) else white.copy(alpha = 0.18f))
                .then(if (spec.color != null) Modifier.border(size * 0.06f, Color(spec.color), CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            val density = LocalDensity.current
            Text(
                spec.text,
                style = TextStyle(
                    color = spec.color?.let { Color(it) } ?: white,
                    fontSize = with(density) { (size * 0.56f).toSp() / fontScale },
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
        else -> Canvas(modifier.size(size)) {
            val s = this.size.minDimension
            val stroke = Stroke(width = s * 0.1f, cap = StrokeCap.Round)
            val c = Offset(s / 2, s / 2)
            drawCircle(white.copy(alpha = 0.18f), radius = s / 2, center = c)
            val r = s * 0.24f
            when (spec.kind) {
                GlyphKind.CROSS -> {
                    drawLine(white, Offset(c.x - r, c.y - r), Offset(c.x + r, c.y + r), stroke.width, StrokeCap.Round)
                    drawLine(white, Offset(c.x + r, c.y - r), Offset(c.x - r, c.y + r), stroke.width, StrokeCap.Round)
                }
                GlyphKind.CIRCLE -> drawCircle(white, radius = r, center = c, style = stroke)
                GlyphKind.SQUARE -> drawRect(white, topLeft = Offset(c.x - r, c.y - r), size = Size(r * 2, r * 2), style = stroke)
                GlyphKind.TRIANGLE -> {
                    val path = Path().apply {
                        moveTo(c.x, c.y - r)
                        lineTo(c.x + r * 1.1f, c.y + r * 0.8f)
                        lineTo(c.x - r * 1.1f, c.y + r * 0.8f)
                        close()
                    }
                    drawPath(path, white, style = stroke)
                }
                GlyphKind.LINES -> {
                    val w = r * 1.1f
                    for (i in -1..1) {
                        val y = c.y + i * r * 0.6f
                        drawLine(white, Offset(c.x - w, y), Offset(c.x + w, y), s * 0.08f, StrokeCap.Round)
                    }
                }
                GlyphKind.PLUS -> {
                    drawLine(white, Offset(c.x - r, c.y), Offset(c.x + r, c.y), stroke.width, StrokeCap.Round)
                    drawLine(white, Offset(c.x, c.y - r), Offset(c.x, c.y + r), stroke.width, StrokeCap.Round)
                }
                GlyphKind.MINUS -> drawLine(white, Offset(c.x - r, c.y), Offset(c.x + r, c.y), stroke.width, StrokeCap.Round)
                GlyphKind.VIEW -> {
                    val w = r * 1.0f
                    val h = r * 0.75f
                    drawRect(white, Offset(c.x - w, c.y - h), Size(w * 1.3f, h * 1.3f), style = Stroke(s * 0.07f))
                    drawRect(white, Offset(c.x - w * 0.3f, c.y - h * 0.3f), Size(w * 1.3f, h * 1.3f), style = Stroke(s * 0.07f))
                }
                else -> Unit
            }
        }
    }
}

/** Dark fade along the bottom edge so hints and floating buttons stay readable over grids. */
@Composable
fun BottomFade(modifier: Modifier = Modifier, height: Int = 220) {
    Box(
        modifier
            .fillMaxWidth()
            .height(height.u)
            .background(Brush.verticalGradient(listOf(Color.Transparent, LocalPalette.current.background.copy(alpha = 0.92f))))
    )
}

/** One legend entry. With [onClick] it is also a touch button (e.g. Back for touch-only users). */
data class Hint(val button: PadButton, val label: String, val onClick: (() -> Unit)? = null)

/** Bottom-right legend of controller buttons, e.g. ✕ Select  ○ Back, in the style of the controller in use. */
@Composable
fun ControllerHints(hints: List<Hint>, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        hints.forEachIndexed { i, hint ->
            if (i > 0) Spacer(Modifier.width(16.u))
            val tap = hint.onClick
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .then(
                        if (tap != null) {
                            Modifier
                                .background(Ps.Text.copy(alpha = 0.08f))
                                .focusProperties { canFocus = false }
                                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                                    if (hint.button == PadButton.BACK) UiSounds.back() else UiSounds.select()
                                    tap()
                                }
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 12.u, vertical = 6.u),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PadGlyph(hint.button, 34.u)
                Spacer(Modifier.width(10.u))
                Text(hint.label, style = psStyle(20, color = Ps.Text.copy(alpha = 0.85f)))
            }
        }
    }
}

/** The HRSLauncher mark: a ring with an "H". */
@Composable
fun HrsMonogram(size: Dp, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val c = Offset(s / 2, s / 2)
        drawCircle(color, radius = s * 0.46f, center = c, style = Stroke(width = s * 0.07f))
        val bar = s * 0.1f
        val h = s * 0.46f
        val top = c.y - h / 2
        val left = c.x - s * 0.2f
        val right = c.x + s * 0.2f - bar
        drawRect(color, Offset(left, top), Size(bar, h))
        drawRect(color, Offset(right, top), Size(bar, h))
        drawRect(color, Offset(left, c.y - bar / 2), Size(right - left + bar, bar))
    }
}
