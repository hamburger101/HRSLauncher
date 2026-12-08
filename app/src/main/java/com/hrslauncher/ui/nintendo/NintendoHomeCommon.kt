package com.hrslauncher.ui.nintendo

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.hrslauncher.data.Category
import com.hrslauncher.data.GameEntry
import com.hrslauncher.data.InstalledApps
import com.hrslauncher.data.Profile
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.Screen
import com.hrslauncher.ui.components.PsDialog
import com.hrslauncher.ui.components.PsMenu
import com.hrslauncher.ui.components.PsMenuItem
import com.hrslauncher.ui.components.findActivity
import com.hrslauncher.ui.components.formatPlayTime
import kotlinx.coroutines.delay

/** Menus, dialogs and the launch hand-off shared by both Nintendo home screens. */
@Stable
class NintendoHomeState {
    var menuFor by mutableStateOf<GameEntry?>(null)
    var profileMenu by mutableStateOf(false)
    var statsOpen by mutableStateOf(false)
    var confirmRemove by mutableStateOf<GameEntry?>(null)
    var launching by mutableStateOf<GameEntry?>(null)

    /** Start a game (or offer to remove it when it was uninstalled). */
    fun play(vm: LauncherViewModel, game: GameEntry, installed: Boolean) {
        when {
            !installed -> confirmRemove = game
            vm.beginPlay(game) -> launching = game
        }
    }
}

@Composable
fun NintendoHomeOverlays(
    vm: LauncherViewModel,
    profile: Profile,
    state: NintendoHomeState,
    isInstalled: (GameEntry) -> Boolean,
    restoreFocus: () -> Unit,
    /** A game is about to leave the row (removed or moved to Media): pick where the cursor goes. */
    onGameLeaving: (GameEntry) -> Unit,
    gameMenuAlignment: Alignment,
    gameMenuOffset: Pair<Dp, Dp>,
    profileMenuAlignment: Alignment,
    profileMenuOffset: Pair<Dp, Dp>,
) {
    val activity = LocalContext.current.findActivity()

    state.launching?.let { game ->
        NintendoLaunchOverlay(game)
        LaunchedEffect(game.id) {
            delay(420)
            vm.launch(activity, game)
            delay(900)
            state.launching = null
        }
    }

    state.menuFor?.let { game ->
        val close = {
            state.menuFor = null
            restoreFocus()
        }
        PsMenu(
            title = game.name,
            items = listOf(
                PsMenuItem("Start", Icons.Filled.PlayArrow) {
                    state.menuFor = null
                    state.play(vm, game, isInstalled(game))
                },
                PsMenuItem("Customize", Icons.Filled.Edit) {
                    state.menuFor = null
                    vm.navigate(Screen.Customize(game.id))
                },
                PsMenuItem(if (game.category == Category.GAME) "Move to Media" else "Move to Games", Icons.Filled.SwapHoriz) {
                    state.menuFor = null
                    onGameLeaving(game)
                    vm.moveGame(game)
                },
                PsMenuItem("App Info", Icons.Filled.Info) {
                    close()
                    runCatching { activity.startActivity(InstalledApps.detailsIntent(game.packageName)) }
                },
                PsMenuItem("Remove from Library", Icons.Filled.Delete) {
                    state.menuFor = null
                    state.confirmRemove = game
                },
            ),
            onDismiss = close,
            alignment = gameMenuAlignment,
            offsetX = gameMenuOffset.first,
            offsetY = gameMenuOffset.second,
        )
    }

    if (state.profileMenu) {
        val close = {
            state.profileMenu = false
            restoreFocus()
        }
        PsMenu(
            title = profile.name,
            items = listOf(
                PsMenuItem("Profile", Icons.Filled.Person) {
                    state.profileMenu = false
                    vm.navigate(Screen.EditProfile(profile.id))
                },
                PsMenuItem("Play Activity", Icons.Filled.BarChart, trailing = formatPlayTime(profile.games.sumOf { it.playTimeMs })) {
                    state.profileMenu = false
                    state.statsOpen = true
                },
                PsMenuItem("Change User", Icons.Filled.SwitchAccount) { vm.switchUser() },
                PsMenuItem("Log Out", Icons.AutoMirrored.Filled.Logout) { vm.logOut() },
            ),
            onDismiss = close,
            alignment = profileMenuAlignment,
            offsetX = profileMenuOffset.first,
            offsetY = profileMenuOffset.second,
            width = 420,
        )
    }

    if (state.statsOpen) {
        NintendoPlayStats(profile) {
            state.statsOpen = false
            restoreFocus()
        }
    }

    state.confirmRemove?.let { game ->
        PsDialog(
            title = "Remove ${game.name}?",
            message = if (isInstalled(game)) {
                "It will be removed from ${profile.name}'s HOME Menu. The app stays installed on your device."
            } else {
                "This app is no longer installed on your device."
            },
            confirmLabel = "Remove",
            destructive = true,
            onConfirm = {
                state.confirmRemove = null
                onGameLeaving(game)
                vm.removeGame(game)
            },
            onDismiss = {
                state.confirmRemove = null
                restoreFocus()
            },
        )
    }
}
