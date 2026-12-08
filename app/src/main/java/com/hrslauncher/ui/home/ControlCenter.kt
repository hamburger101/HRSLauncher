package com.hrslauncher.ui.home

import com.hrslauncher.ui.theme.UiTemplate
import com.hrslauncher.ui.theme.LocalTemplate
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.hrslauncher.data.Category
import com.hrslauncher.data.LauncherData
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.Screen
import com.hrslauncher.ui.components.RestoreFocusOnClose
import com.hrslauncher.ui.components.TrackOverlay
import com.hrslauncher.ui.components.Avatar
import com.hrslauncher.ui.components.ClockText
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.Scrim
import com.hrslauncher.ui.components.UiSounds
import com.hrslauncher.ui.components.absorbTaps
import com.hrslauncher.ui.components.findActivity
import com.hrslauncher.ui.components.focusSound
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.components.trapFocus
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** PS-button Control Center: a bottom bar of quick actions available from any screen. */
@Composable
fun ControlCenter(vm: LauncherViewModel, data: LauncherData) {
    val activity = LocalContext.current.findActivity()
    val profile = vm.activeProfile(data)
    val close = { vm.controlCenterOpen = false }
    BackHandler(onBack = close)
    RestoreFocusOnClose()
    TrackOverlay()
    val first = remember { FocusRequester() }
    RequestInitialFocus(first)

    Box(Modifier.fillMaxSize()) {
        Scrim(0.45f, close)
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Ps.PanelTop.copy(alpha = 0.95f), Ps.PanelBottom.copy(alpha = 0.98f))))
                .absorbTaps()
                .trapFocus()
                .padding(horizontal = 86.u, vertical = 36.u)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (profile != null) {
                    Avatar(profile, 56.u)
                    Spacer(Modifier.width(18.u))
                    Text(profile.name, style = psStyle(26, FontWeight.Medium))
                }
                Spacer(Modifier.weight(1f))
                Text(
                    LocalDate.now().format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())),
                    style = psStyle(24, color = Ps.TextDim),
                )
                Spacer(Modifier.width(24.u))
                ClockText(data.settings.use24h, size = 26)
            }
            Spacer(Modifier.height(32.u))
            Row {
                CcButton(Icons.Filled.Home, "Home", Modifier.focusRequester(first)) { vm.goHome() }
                CcButton(Icons.Filled.Apps, "Game Library") {
                    vm.resetTo(Screen.Home, Screen.Library(Category.GAME))
                }
                CcButton(Icons.Filled.Search, "Search") {
                    vm.resetTo(Screen.Home, Screen.Search)
                }
                CcButton(Icons.Filled.SwitchAccount, "Switch User") { vm.switchUser() }
                CcButton(Icons.Filled.Settings, "Settings") {
                    vm.resetTo(Screen.Home, Screen.Settings)
                }
                CcButton(
                    if (data.settings.sounds) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                    if (data.settings.sounds) "Sound On" else "Sound Off",
                ) {
                    vm.updateSettings { it.copy(sounds = !it.sounds) }
                }
                CcButton(Icons.Filled.PowerSettingsNew, "Exit") {
                    vm.controlCenterOpen = false
                    vm.confirmExit = true
                }
            }
        }
    }
}

@Composable
private fun CcButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.08f else 1f, label = "cc")
    val ps5 = LocalTemplate.current == UiTemplate.PS5
    val focusFill = if (ps5) Color.White else Ps.Accent
    val focusInk = if (ps5) Color.Black else Color.White
    Column(
        modifier
            .width(170.u)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                onClick()
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .size(104.u)
                .clip(CircleShape)
                .background(if (focused) focusFill else Ps.Text.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, label, tint = if (focused) focusInk else Ps.Text, modifier = Modifier.size(46.u))
        }
        Spacer(Modifier.height(14.u))
        Text(label, style = psStyle(20, color = if (focused) Ps.Text else Ps.TextDim), maxLines = 1)
    }
}
