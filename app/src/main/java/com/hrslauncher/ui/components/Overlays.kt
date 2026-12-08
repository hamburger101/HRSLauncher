package com.hrslauncher.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.foundation.focusable
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.delay
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.setValue

data class PsMenuItem(
    val label: String,
    val icon: ImageVector? = null,
    val trailing: String? = null,
    val onClick: () -> Unit,
)

/** Full-screen click-catcher that dismisses an overlay when tapped outside its panel. */
@Composable
fun Scrim(alpha: Float, onDismiss: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = alpha))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
    )
}

/** Swallows taps on a panel's empty areas so they don't fall through to the scrim. Not focusable. */
fun Modifier.absorbTaps(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

/** Keeps D-pad focus inside an overlay panel (like a real modal on PS5). */
@OptIn(ExperimentalComposeUiApi::class)
fun Modifier.trapFocus(): Modifier = focusProperties { exit = { FocusRequester.Cancel } }.focusGroup()

/** Dark gradient panel used by menus, dialogs and the profile overlay. */
@Composable
fun PsPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(10.u)
    Column(
        modifier
            .shadow(24.dp, shape)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Ps.PanelTop, Ps.PanelBottom)))
            .absorbTaps()
            .trapFocus(),
        content = content,
    )
}

/** PS5 options list (Options button / long-press / "⋯"). */
@Composable
fun PsMenu(
    title: String?,
    items: List<PsMenuItem>,
    onDismiss: () -> Unit,
    alignment: Alignment = Alignment.TopStart,
    offsetX: Dp = 0.dp,
    offsetY: Dp = 0.dp,
    width: Int = 440,
    initialIndex: Int = 0,
) {
    BackHandler(onBack = onDismiss)
    RestoreFocusOnClose()
    TrackOverlay()
    val first = remember { FocusRequester() }
    RequestInitialFocus(first)
    Box(Modifier.fillMaxSize()) {
        Scrim(0.35f, onDismiss)
        PsPanel(
            Modifier
                .align(alignment)
                .offset(offsetX, offsetY)
                .width(width.u)
                .padding(vertical = 0.dp)
        ) {
            Spacer(Modifier.height(10.u))
            if (title != null) {
                Text(
                    title,
                    style = psStyle(22, color = Ps.TextDim),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 26.u, vertical = 10.u),
                )
            }
            items.forEachIndexed { i, item ->
                PsMenuRow(item, if (i == initialIndex.coerceIn(0, items.lastIndex)) Modifier.focusRequester(first) else Modifier)
            }
            Spacer(Modifier.height(10.u))
        }
    }
}

@Composable
fun PsMenuRow(item: PsMenuItem, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(6.u)
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 10.u, vertical = 2.u)
            .height(72.u)
            .clip(shape)
            .background(if (focused) Ps.Text.copy(alpha = 0.10f) else Color.Transparent)
            .then(if (focused) Modifier.border(2.u, focusEdgeColor(), shape) else Modifier)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                item.onClick()
            }
            .padding(horizontal = 18.u),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item.icon != null) {
            Icon(item.icon, contentDescription = null, tint = Ps.Text, modifier = Modifier.size(30.u))
            Spacer(Modifier.width(18.u))
        }
        Text(item.label, style = psStyle(26), maxLines = 1, modifier = Modifier.weight(1f))
        if (item.trailing != null) Text(item.trailing, style = psStyle(22, color = Ps.TextDim))
    }
}

/**
 * Centered confirmation dialog. Destructive dialogs start with focus on Cancel. A dialog that can
 * pop up on its own sets [inputDelayMs], so a press meant for the screen underneath can't answer it.
 */
@Composable
fun PsDialog(
    title: String,
    message: String?,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissLabel: String? = "Cancel",
    destructive: Boolean = false,
    inputDelayMs: Long = 0,
    extra: (@Composable ColumnScope.() -> Unit)? = null,
) {
    var armed by remember { mutableStateOf(inputDelayMs <= 0) }
    if (!armed) LaunchedEffect(Unit) {
        delay(inputDelayMs)
        armed = true
    }
    val confirm = { if (armed) onConfirm() }
    val dismiss = { if (armed) onDismiss() }
    BackHandler(onBack = dismiss)
    RestoreFocusOnClose()
    TrackOverlay()
    val confirmFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }
    RequestInitialFocus(if (destructive && dismissLabel != null) cancelFocus else confirmFocus)
    Box(Modifier.fillMaxSize()) {
        Scrim(0.55f, dismiss)
        PsPanel(Modifier.align(Alignment.Center).width(820.u)) {
            Column(Modifier.padding(horizontal = 48.u, vertical = 40.u)) {
                Text(title, style = psStyle(36, FontWeight.Light))
                if (message != null) {
                    Spacer(Modifier.height(18.u))
                    Text(
                        message,
                        style = psStyle(24, color = Ps.Text.copy(alpha = 0.8f)),
                        modifier = Modifier.heightIn(max = 460.u).verticalScroll(rememberScrollState()),
                    )
                }
                extra?.invoke(this)
                Spacer(Modifier.height(40.u))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (dismissLabel != null) {
                        PsPillButton(dismissLabel, dismiss, Modifier.focusRequester(cancelFocus), width = 220, height = 68, textSize = 26)
                        Spacer(Modifier.width(20.u))
                    }
                    PsPillButton(confirmLabel, confirm, Modifier.focusRequester(confirmFocus), width = 220, height = 68, textSize = 26)
                }
            }
        }
    }
}

/** Blocking spinner card, e.g. "Installing…". */
@Composable
fun PsBusy(message: String) {
    BackHandler { }
    HoldInput()
    Box(Modifier.fillMaxSize()) {
        Scrim(0.55f) { }
        PsPanel(Modifier.align(Alignment.Center).width(620.u)) {
            Row(Modifier.padding(40.u), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = Ps.Accent, strokeWidth = 3.dp, modifier = Modifier.size(52.u))
                Spacer(Modifier.width(30.u))
                Text(message, style = psStyle(28))
            }
        }
    }
}

/**
 * For busy screens and launch animations: takes focus and swallows every button while shown, so
 * nothing behind it can be used, then hands focus back. Counts as an open overlay.
 */
@Composable
fun HoldInput() {
    TrackOverlay()
    RestoreFocusOnClose()
    val hold = remember { FocusRequester() }
    RequestInitialFocus(hold)
    Box(
        Modifier
            .focusRequester(hold)
            .onKeyEvent { true }
            .focusable()
    )
}

data class ToastMessage(val text: String, val id: Long = System.nanoTime())

/** PS5-style notification card in the top-right corner. */
@Composable
fun BoxScope.ToastHost(toast: ToastMessage?, onDone: (Long) -> Unit) {
    // Keep showing the last text while the card animates out.
    val lastText = remember { mutableStateOf("") }
    if (toast != null) lastText.value = toast.text
    LaunchedEffect(toast?.id) {
        if (toast != null) {
            delay(3500)
            onDone(toast.id)
        }
    }
    AnimatedVisibility(
        visible = toast != null,
        enter = fadeIn() + slideInHorizontally { it / 3 },
        exit = fadeOut() + slideOutHorizontally { it / 3 },
        modifier = Modifier.align(Alignment.TopEnd).padding(top = 196.u, end = 60.u),
    ) {
        val shape = RoundedCornerShape(12.u)
        Row(
            Modifier
                .width(600.u)
                .shadow(16.dp, shape)
                .clip(shape)
                .background(Ps.PanelTop.copy(alpha = 0.97f))
                .padding(26.u),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Info, contentDescription = null, tint = Ps.Accent, modifier = Modifier.size(36.u))
            Spacer(Modifier.width(20.u))
            Text(lastText.value, style = psStyle(24))
        }
    }
}
