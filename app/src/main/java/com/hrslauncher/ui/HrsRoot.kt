package com.hrslauncher.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hrslauncher.ui.addgame.AddGameScreen
import com.hrslauncher.ui.boot.BootScreen
import com.hrslauncher.input.Gamepads
import com.hrslauncher.ui.components.ApkFlowOverlay
import com.hrslauncher.ui.components.FocusCatcher
import com.hrslauncher.ui.components.FocusFallback
import com.hrslauncher.ui.components.LocalPadStyle
import com.hrslauncher.ui.components.LocalScreenFocus
import com.hrslauncher.ui.components.PadStyle
import com.hrslauncher.ui.components.PsDialog
import com.hrslauncher.ui.components.ReturnSetupDialog
import com.hrslauncher.ui.keyboard.HrsKeyboardController
import com.hrslauncher.ui.keyboard.HrsKeyboardHost
import com.hrslauncher.ui.keyboard.LocalHrsKeyboard
import com.hrslauncher.ui.settings.ControllerScreen
import com.hrslauncher.ui.components.ToastHost
import com.hrslauncher.ui.components.UiSounds
import com.hrslauncher.ui.components.findActivity
import com.hrslauncher.ui.customize.CustomizeScreen
import com.hrslauncher.ui.home.ControlCenter
import com.hrslauncher.ui.home.HomeScreen
import com.hrslauncher.ui.library.LibraryScreen
import com.hrslauncher.ui.nintendo.NintendoBoot
import com.hrslauncher.ui.nintendo.NintendoProfileSelect
import com.hrslauncher.ui.nintendo.Switch2Home
import com.hrslauncher.ui.nintendo.SwitchInspiredHome
import com.hrslauncher.ui.profiles.ProfileEditorScreen
import com.hrslauncher.ui.profiles.ProfileSelectScreen
import com.hrslauncher.ui.search.SearchScreen
import com.hrslauncher.ui.settings.SettingsScreen
import com.hrslauncher.ui.theme.LocalPalette
import com.hrslauncher.ui.theme.LocalTemplate
import com.hrslauncher.ui.theme.Palettes
import com.hrslauncher.ui.theme.ProvideUiScale
import com.hrslauncher.ui.theme.UiTemplate
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.hrslauncher.ui.components.PsBusy

@Composable
fun HrsRoot(vm: LauncherViewModel) {
    val data by vm.data.collectAsStateWithLifecycle()
    val activity = LocalContext.current.findActivity()

    LaunchedEffect(data.settings.sounds) { UiSounds.enabled = data.settings.sounds }

    // Registered first so every screen/overlay BackHandler takes priority over it.
    BackHandler {
        if (!vm.back()) {
            // Back on the boot or user screen leaves the launcher (it stays running, like a game
            // launcher), except right after Switch User: then it returns to that user's Home.
            when (vm.current) {
                Screen.Profiles -> if (!vm.cancelSwitchUser()) activity.moveTaskToBack(true)
                Screen.Boot -> activity.moveTaskToBack(true)
                else -> Unit
            }
        }
    }

    val keyboard = remember { HrsKeyboardController() }
    // Leaving a screen closes the keyboard that belonged to it.
    LaunchedEffect(vm.current) { keyboard.close() }

    val family = vm.padFamily(data.settings)
    val padStyle = remember(family, data.settings.buttonMaps) {
        PadStyle(family, Gamepads.mapping(data.settings, family))
    }

    val template = vm.template(data.settings)
    val palette = remember(template) { Palettes.of(template) }

    // Each screen in the back stack keeps its saved UI state (scroll position, selections, sort
    // order) while screens are open on top of it, and forgets it once it's closed. Home, Boot and
    // the user screen look different per template, so they're kept per template.
    val savedStates = rememberSaveableStateHolder()
    fun stateKey(screen: Screen): String =
        if (screen == Screen.Home || screen == Screen.Boot || screen == Screen.Profiles) "$screen:${template.name}" else screen.toString()
    val liveKeys = vm.backStack.map(::stateKey).toSet()
    val providedKeys = remember { mutableSetOf<String>() }
    LaunchedEffect(liveKeys) {
        (providedKeys - liveKeys).forEach(savedStates::removeState)
        providedKeys.retainAll(liveKeys)
    }
    ProvideUiScale {
        CompositionLocalProvider(
            LocalHrsKeyboard provides keyboard,
            LocalPadStyle provides padStyle,
            LocalTemplate provides template,
            LocalPalette provides palette,
            LocalContentColor provides palette.text,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(palette.background)
                    .onFocusChanged { FocusFallback.rootHasFocus = it.hasFocus }
            ) {
                FocusCatcher()
                AnimatedContent(
                    // Keyed on the screen only: switching templates in Settings re-themes it in place.
                    targetState = vm.current,
                    transitionSpec = {
                        if (template == UiTemplate.PS5) {
                            (fadeIn(tween(320, delayMillis = 60)) + scaleIn(tween(380), initialScale = 1.03f)) togetherWith
                                fadeOut(tween(180))
                        } else {
                            // The Switch moves between screens with short, plain fades.
                            fadeIn(tween(200, delayMillis = 40)) togetherWith fadeOut(tween(140))
                        }
                    },
                    label = "screen",
                ) { screen ->
                    val ps5 = template == UiTemplate.PS5
                    val screenFocus = remember(screen) { vm.focusMemoryFor(screen) }
                    val stateKey = stateKey(screen)
                    SideEffect { providedKeys += stateKey }
                    savedStates.SaveableStateProvider(stateKey) {
                    CompositionLocalProvider(LocalScreenFocus provides screenFocus) { when (screen) {
                        Screen.Boot -> if (ps5) {
                            BootScreen(onContinue = vm::finishBoot)
                        } else {
                            NintendoBoot(data.settings.use24h, onContinue = vm::finishBoot)
                        }
                        Screen.Profiles -> if (ps5) ProfileSelectScreen(vm, data) else NintendoProfileSelect(vm, data)
                        is Screen.EditProfile -> ProfileEditorScreen(vm, data, screen.profileId)
                        Screen.Home -> when (template) {
                            UiTemplate.PS5 -> HomeScreen(vm, data)
                            UiTemplate.SWITCH_INSPIRED -> SwitchInspiredHome(vm, data)
                            UiTemplate.SWITCH -> Switch2Home(vm, data)
                        }
                        is Screen.Library -> LibraryScreen(vm, data, screen.category)
                        is Screen.AddGame -> AddGameScreen(vm, data, screen.category)
                        is Screen.Customize -> CustomizeScreen(vm, data, screen.gameId)
                        Screen.Settings -> SettingsScreen(vm, data)
                        Screen.Controller -> ControllerScreen(vm, data)
                        Screen.Search -> SearchScreen(vm, data)
                    } }
                    }
                }

                HrsKeyboardHost(keyboard)
                ApkFlowOverlay(vm)
                ReturnSetupDialog(vm)
                // Waits for a calm moment: past the lock and user screens (where A is being pressed to
                // get in), and not over the keyboard, the Control Center or another of these dialogs.
                val updatePrompt = vm.updatePrompt
                val signingIn = vm.current == Screen.Boot || vm.current == Screen.Profiles || vm.current is Screen.EditProfile
                if (updatePrompt != null && !signingIn && keyboard.request == null && !vm.controlCenterOpen &&
                    vm.returnSetup == null && !vm.confirmExit && !vm.autoOpenSetup && vm.apkState == ApkState.Idle
                ) {
                    PsDialog(
                        title = "Update Available",
                        message = "HRSLauncher ${updatePrompt.versionName} is ready to install." +
                            updatePrompt.notes.takeIf { it.isNotBlank() }?.let { "\n\n$it" }.orEmpty() + "\n\n" +
                            if (vm.canReopen) {
                                "HRSLauncher restarts to finish the update. It only takes a few seconds."
                            } else {
                                "HRSLauncher closes to finish the update. Open it again from your app drawer afterwards."
                            },
                        confirmLabel = "Restart Now",
                        onConfirm = vm::restartToUpdate,
                        // Back, or a tap outside, also means later.
                        onDismiss = vm::restartLater,
                        dismissLabel = "Restart Later",
                        // It appears by itself: a press meant for the screen behind mustn't answer it.
                        inputDelayMs = 600,
                    )
                }
                if (vm.restartingForUpdate) PsBusy("Restarting to update…")
                vm.restoreOffer?.let { copy ->
                    if (vm.current != Screen.Boot && keyboard.request == null && !vm.controlCenterOpen && vm.updatePrompt == null) {
                        PsDialog(
                            title = "Restore Your Library?",
                            message = vm.restoreOfferText(copy),
                            confirmLabel = "Restore",
                            onConfirm = vm::acceptRestoreOffer,
                            onDismiss = vm::declineRestoreOffer,
                            dismissLabel = "Not Now",
                            inputDelayMs = 600,
                        )
                    }
                }
                vm.pendingRestore?.let { backup ->
                    PsDialog(
                        title = "Restore This Backup?",
                        message = vm.pendingRestoreText(backup),
                        confirmLabel = "Restore",
                        onConfirm = vm::confirmPendingRestore,
                        onDismiss = vm::cancelPendingRestore,
                    )
                }
                if (vm.confirmExit) {
                    PsDialog(
                        title = "Exit HRSLauncher?",
                        message = "It closes until you open it again. Games you started keep running.",
                        confirmLabel = "Exit",
                        onConfirm = {
                            vm.confirmExit = false
                            vm.exit(activity)
                        },
                        onDismiss = { vm.confirmExit = false },
                    )
                }
                if (vm.controlCenterOpen) ControlCenter(vm, data)
                ToastHost(vm.toast, vm::clearToast)
            }
        }
    }
}
