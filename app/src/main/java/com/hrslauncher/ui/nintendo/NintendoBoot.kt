package com.hrslauncher.ui.nintendo

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.TemplateBackground
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.ui.graphics.graphicsLayer

/** Switch-style lock screen: big clock and date; any button or tap continues. */
@Composable
fun NintendoBoot(use24h: Boolean, onContinue: () -> Unit) {
    val focus = remember { FocusRequester() }
    RequestInitialFocus(focus)
    var done by remember { mutableStateOf(false) }
    val go = {
        if (!done) {
            done = true
            onContinue()
        }
    }
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(1_000)
        }
    }
    val pulse = rememberInfiniteTransition(label = "lockPulse")
    val hintAlpha = pulse.animateFloat(0.45f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "hint")

    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .onKeyEvent { e ->
                if (e.type == KeyEventType.KeyDown && e.key != Key.Back && !isSystemKey(e.nativeKeyEvent.keyCode)) {
                    go()
                    true
                } else {
                    false
                }
            }
            .focusable()
            .pointerInput(Unit) { detectTapGestures { go() } }
    ) {
        TemplateBackground()
        StatusCluster(use24h, Modifier.align(Alignment.TopEnd).padding(top = 50.u, end = 70.u))
        Column(Modifier.align(Alignment.Center).offset(y = (-40).u), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                now.format(DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm", Locale.getDefault())),
                style = psStyle(190, FontWeight.Light),
            )
            Text(
                now.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())),
                style = psStyle(36, color = Ps.TextDim),
            )
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 90.u), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("HRSLauncher", style = psStyle(24, FontWeight.SemiBold, Ps.TextDim))
            Spacer(Modifier.height(14.u))
            Text("Press any button to continue.", style = psStyle(30, FontWeight.Medium), modifier = Modifier.graphicsLayer { alpha = hintAlpha.value })
        }
    }
}

/** Volume, mute and media keys belong to Android, not "press any button". */
internal fun isSystemKey(keyCode: Int): Boolean =
    android.view.KeyEvent.isMediaSessionKey(keyCode) || keyCode in listOf(
        android.view.KeyEvent.KEYCODE_VOLUME_UP,
        android.view.KeyEvent.KEYCODE_VOLUME_DOWN,
        android.view.KeyEvent.KEYCODE_VOLUME_MUTE,
        android.view.KeyEvent.KEYCODE_MUTE,
    )
