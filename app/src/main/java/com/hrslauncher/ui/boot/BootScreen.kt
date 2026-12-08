package com.hrslauncher.ui.boot

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import com.hrslauncher.ui.components.BeamBackground
import com.hrslauncher.ui.components.HrsMonogram
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.theme.u
import com.hrslauncher.ui.nintendo.isSystemKey

/** Figma splash (node 87:2034): "Press the PS button…" with a white logo button over the beam. */
@Composable
fun BootScreen(onContinue: () -> Unit) {
    val focus = remember { FocusRequester() }
    RequestInitialFocus(focus)
    var done by remember { mutableStateOf(false) }
    val go = {
        if (!done) {
            done = true
            onContinue()
        }
    }
    val pulse = rememberInfiniteTransition(label = "pulse")
    val glow by pulse.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Reverse),
        label = "glow",
    )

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
        BeamBackground()
        Text(
            "Press any button to start.",
            style = psStyle(22, color = Color.White.copy(alpha = 0.9f)),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 236.u),
        )
        Box(
            Modifier
                .align(Alignment.Center)
                .offset(y = 22.u)
                .size(170.u)
                .drawBehind {
                    drawCircle(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = glow * 0.5f), Color.Transparent),
                            center = Offset(size.width / 2, size.height / 2),
                            radius = size.minDimension / 2,
                        )
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(84.u)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center,
            ) {
                HrsMonogram(56.u, Color.Black)
            }
        }
        Text(
            "HRSLauncher",
            style = psStyle(20, color = Color.White.copy(alpha = 0.45f)),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 54.u),
        )
    }
}
