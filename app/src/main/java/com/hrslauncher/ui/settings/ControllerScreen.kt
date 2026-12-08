package com.hrslauncher.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import com.hrslauncher.data.LauncherData
import com.hrslauncher.input.Gamepads
import com.hrslauncher.input.PadButton
import com.hrslauncher.input.PadFamily
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.components.BeamBackground
import com.hrslauncher.ui.components.BottomFade
import com.hrslauncher.ui.components.ControllerHints
import com.hrslauncher.ui.components.Hint
import com.hrslauncher.ui.components.HoldInput
import com.hrslauncher.ui.components.KeyGlyph
import com.hrslauncher.ui.components.PsPanel
import com.hrslauncher.ui.components.PsPillButton
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.Scrim
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.components.safeRequest
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.delay

/**
 * Settings > Controller: which brand's icons/layout to use and custom button assignments,
 * kept separately for PlayStation, Xbox, Nintendo Switch and other controllers.
 */
@Composable
fun ControllerScreen(vm: LauncherViewModel, data: LauncherData) {
    val settings = data.settings
    val active = vm.padFamily(settings)
    var editing by rememberSaveable { mutableStateOf(active) }
    val mapping = remember(settings.buttonMaps, editing) { Gamepads.mapping(settings, editing) }
    val first = remember { FocusRequester() }
    RequestInitialFocus(first)
    // After a capture, put focus back on the row that was being reassigned.
    val rowFocus = remember { PadButton.entries.associateWith { FocusRequester() } }
    var lastRow by remember { mutableStateOf<PadButton?>(null) }
    LaunchedEffect(vm.remapTarget) {
        val row = lastRow
        if (vm.remapTarget == null && row != null) {
            delay(60)
            rowFocus.getValue(row).safeRequest()
        }
    }

    val types = listOf("AUTO") + PadFamily.entries.map { it.name }
    fun typeLabel(t: String) = if (t == "AUTO") {
        "Automatic (${vm.detectedPad?.label ?: "no controller yet"})"
    } else {
        PadFamily.valueOf(t).label
    }

    Box(Modifier.fillMaxSize()) {
        BeamBackground(particles = false)
        Text("Controller", style = psStyle(40, FontWeight.Light), modifier = Modifier.padding(start = 86.u, top = 78.u))
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 170.u, bottom = 120.u)
                .widthIn(max = 1334.u)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            Text(
                vm.detectedPadName?.let { "Controller in use: $it" }
                    ?: "No controller used yet. PlayStation, Xbox and Nintendo Switch controllers are detected automatically.",
                style = psStyle(22, color = Ps.TextDim),
                modifier = Modifier.padding(horizontal = 26.u, vertical = 12.u),
            )
            SettingsRow(
                Icons.Filled.SportsEsports,
                "Controller Type",
                typeLabel(settings.controllerType),
                Modifier.focusRequester(first),
                subtitle = "Sets the button icons and default layout",
            ) {
                val next = types[(types.indexOf(settings.controllerType) + 1) % types.size]
                vm.updateSettings { it.copy(controllerType = next) }
                runCatching { PadFamily.valueOf(next) }.getOrNull()?.let { editing = it }
            }
            SettingsRow(
                Icons.Filled.Tune,
                "Edit Button Assignments For",
                editing.label,
                subtitle = "Each controller brand keeps its own layout",
            ) {
                editing = PadFamily.entries[(editing.ordinal + 1) % PadFamily.entries.size]
            }
            Spacer(Modifier.height(24.u))
            Text(
                "Button Assignments · ${editing.label}",
                style = psStyle(24, FontWeight.Medium),
                modifier = Modifier.padding(horizontal = 26.u, vertical = 8.u),
            )
            PadButton.entries.forEach { button ->
                val key = mapping[button]
                SettingsRow(
                    icon = null,
                    label = button.title,
                    value = key?.let { Gamepads.buttonName(editing, it) },
                    modifier = Modifier.focusRequester(rowFocus.getValue(button)),
                    subtitle = button.use,
                    trailing = { if (key != null) KeyGlyph(Gamepads.glyph(editing, key), 40.u) },
                ) {
                    lastRow = button
                    vm.startRemap(editing, button)
                }
            }
            SettingsRow(Icons.Filled.Restore, "Reset ${editing.label} Buttons to Default", null, divider = false) {
                vm.resetRemap(editing)
            }
        }
        BottomFade(Modifier.align(Alignment.BottomCenter), height = 160)
        ControllerHints(
            listOf(Hint(PadButton.CONFIRM, "Select"), Hint(PadButton.BACK, "Back") { vm.back() }),
            Modifier.align(Alignment.BottomEnd).padding(end = 69.u, bottom = 40.u),
        )

        vm.remapTarget?.let { (family, button) -> RemapCapture(family, button, onCancel = vm::cancelRemap) }
    }
}

/** "Press the button you want to use for …" — the next controller button press is captured by the activity. */
@Composable
private fun RemapCapture(family: PadFamily, button: PadButton, onCancel: () -> Unit) {
    BackHandler(onBack = onCancel)
    var seconds by remember { mutableIntStateOf(10) }
    LaunchedEffect(family, button) {
        while (seconds > 0) {
            delay(1000)
            seconds--
        }
        onCancel()
    }
    // Every controller button is captured right now, so nothing here takes controller focus.
    HoldInput()
    Box(Modifier.fillMaxSize()) {
        Scrim(0.6f, onCancel)
        PsPanel(Modifier.align(Alignment.Center).width(860.u)) {
            Column(Modifier.padding(48.u), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Assign ${button.title}", style = psStyle(38, FontWeight.Light))
                Spacer(Modifier.height(16.u))
                Text(
                    "Press the button on your ${family.label} controller that should do: ${button.use.lowercase()}.",
                    style = psStyle(24, color = Ps.TextDim),
                )
                Spacer(Modifier.height(28.u))
                Text("$seconds", style = psStyle(56, FontWeight.Light))
                Spacer(Modifier.height(8.u))
                Text("To keep the current button, wait for the countdown or tap Cancel.", style = psStyle(20, color = Ps.TextDim))
                Spacer(Modifier.height(24.u))
                Row {
                    PsPillButton(
                        "Cancel",
                        onCancel,
                        Modifier.focusProperties { canFocus = false },
                        width = 240, height = 68, textSize = 26,
                    )
                }
            }
        }
    }
}
