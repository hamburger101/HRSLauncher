package com.hrslauncher.ui.library

import com.hrslauncher.input.PadButton
import com.hrslauncher.ui.components.Hint
import androidx.compose.material.icons.filled.Home
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hrslauncher.data.Category
import com.hrslauncher.data.GameEntry
import com.hrslauncher.data.InstalledApps
import com.hrslauncher.data.LauncherData
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.Screen
import com.hrslauncher.ui.components.ArtImage
import com.hrslauncher.ui.components.BottomFade
import com.hrslauncher.ui.components.ControllerHints
import com.hrslauncher.ui.components.LibraryBackground
import com.hrslauncher.ui.components.PsDialog
import com.hrslauncher.ui.components.PsMenu
import com.hrslauncher.ui.components.PsMenuItem
import com.hrslauncher.ui.components.PsPillButton
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.TopBar
import com.hrslauncher.ui.components.findActivity
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.components.safeRequest
import com.hrslauncher.ui.nintendo.NintendoHeader
import com.hrslauncher.ui.theme.LocalTemplate
import com.hrslauncher.ui.theme.UiTemplate
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.focus.onFocusChanged
import com.hrslauncher.ui.components.register
import com.hrslauncher.ui.components.rememberFocus
import com.hrslauncher.ui.components.rememberFocusMemory

/** Figma Game Library / App Library page: header, counts + sort, 5-column grid. */
@Composable
fun LibraryScreen(vm: LauncherViewModel, data: LauncherData, category: Category) {
    val profile = vm.activeProfile(data) ?: return
    val activity = LocalContext.current.findActivity()
    val scope = rememberCoroutineScope()
    var sort by rememberSaveable { mutableStateOf(SortMode.NAME) }
    val games = remember(profile.games, category, sort) {
        val list = profile.games.filter { it.category == category }
        when (sort) {
            SortMode.NAME -> list.sortedBy { it.name.lowercase() }
            SortMode.RECENT -> list.sortedByDescending { it.lastPlayedAt }
            SortMode.ADDED -> list.sortedByDescending { it.addedAt }
            SortMode.PLAYTIME -> list.sortedByDescending { it.playTimeMs }
        }
    }
    val apps by vm.apps.collectAsStateWithLifecycle()
    val installed = remember(apps) { apps.map { it.packageName }.toSet() }
    fun isInstalled(g: GameEntry) = !vm.appsLoaded || g.packageName in installed

    val firstFocus = remember { FocusRequester() }
    val memory = rememberFocusMemory()
    // Come back to the game you were on last time (e.g. after Customize or a game).
    val rememberedId = remember(category) { vm.libraryFocus[category]?.takeIf { id -> games.any { it.id == id } } }
    val headerItems = if (LocalTemplate.current == UiTemplate.PS5) 2 else 1
    val grid = rememberLazyGridState(
        initialFirstVisibleItemIndex = rememberedId
            ?.let { id -> games.indexOfFirst { it.id == id } }
            // The first two rows are visible with the header; further down, keep a row above it.
            ?.let { i -> if (i < 10) 0 else headerItems + i - 5 } ?: 0,
    )
    // Back from Search or Settings opened from the top bar returns to that button; otherwise to the game you were on.
    RequestInitialFocus(key = category) {
        listOfNotNull(memory.lastRequester(), rememberedId?.let { memory.requester(it) }, firstFocus)
    }
    var menuFor by remember { mutableStateOf<GameEntry?>(null) }
    var confirmRemove by remember { mutableStateOf<GameEntry?>(null) }
    val isGames = category == Category.GAME

    fun launch(g: GameEntry) {
        when {
            !isInstalled(g) -> confirmRemove = g
            vm.beginPlay(g) -> vm.launch(activity, g)
        }
    }

    val ps5 = LocalTemplate.current == UiTemplate.PS5
    Box(Modifier.fillMaxSize()) {
        LibraryBackground()
        Column(Modifier.fillMaxSize()) {
            if (!ps5) {
                NintendoHeader(if (isGames) "Game Library" else "App Library", data.settings.use24h, onBack = { vm.back() })
                Spacer(Modifier.height(24.u))
            } else TopBar(
                profile = profile,
                use24h = data.settings.use24h,
                tab = category,
                // Like the PS5: the Games / Media tabs take you back to that home screen.
                onTab = {
                    vm.homeTab = it
                    vm.goHome()
                },
                onSearch = { vm.navigate(Screen.Search) },
                onSettings = { vm.navigate(Screen.Settings) },
                onAvatar = { vm.goHome() },
                gamesRequester = memory.requester("top:games"),
                mediaRequester = memory.requester("top:media"),
                avatarRequester = memory.requester("top:avatar"),
                searchRequester = memory.requester("top:search"),
                settingsRequester = memory.requester("top:settings"),
                onItemFocused = { memory.onFocused("top:$it") },
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                state = grid,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 131.u, end = 194.u, bottom = 140.u),
                horizontalArrangement = Arrangement.spacedBy(20.u),
                verticalArrangement = Arrangement.spacedBy(24.u),
            ) {
                if (ps5) item(span = { GridItemSpan(maxLineSpan) }) {
                    LibraryHeader(
                        Icons.Filled.Home,
                        Icons.Filled.Apps,
                        if (isGames) "Game Library" else "App Library",
                        onPrevious = { vm.back() },
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    CountsRow(
                        left = "${if (isGames) "Games" else "Apps"}: ${games.size}",
                        right = "Sort by: ${sort.label}",
                        onRight = { sort = sort.next() },
                    )
                }
                if (games.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.padding(top = 40.u)) {
                            Text(
                                if (isGames) "No games yet." else "No media apps yet.",
                                style = psStyle(40, FontWeight.Light),
                            )
                            Spacer(Modifier.height(30.u))
                            PsPillButton(
                                if (isGames) "Add Game" else "Add App",
                                { vm.replaceTop(Screen.AddGame(category)) },
                                Modifier.focusRequester(firstFocus),
                                icon = Icons.Filled.Add,
                            )
                        }
                    }
                }
                items(games, key = { it.id }) { g ->
                    val ok = isInstalled(g)
                    LibraryTile(
                        name = g.name,
                        modifier = (if (g.id == games.first().id) Modifier.focusRequester(firstFocus) else Modifier)
                            .rememberFocus(memory, g.id)
                            .onFocusChanged { if (it.isFocused) vm.libraryFocus[category] = g.id },
                        onClick = { launch(g) },
                        onOptions = { menuFor = g },
                        dimName = !ok,
                    ) {
                        ArtImage(g.packageName, g.iconPath, Modifier.fillMaxSize(), dim = !ok)
                        if (!ok) {
                            Text(
                                "Not installed",
                                style = psStyle(20, FontWeight.Medium, Color.White),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(14.u)
                                    .clip(RoundedCornerShape(6.u))
                                    .background(Color.Black.copy(alpha = 0.7f))
                                    .padding(horizontal = 10.u, vertical = 4.u),
                            )
                        }
                    }
                }
            }
        }
        BottomFade(Modifier.align(Alignment.BottomCenter), height = 160)
        ControllerHints(
            listOf(
                Hint(PadButton.CONFIRM, "Play"),
                Hint(PadButton.OPTIONS, "Options"),
                Hint(PadButton.BACK, "Back") { vm.back() },
            ),
            Modifier.align(Alignment.BottomEnd).padding(end = 69.u, bottom = 40.u),
        )

        menuFor?.let { g ->
            // Closing the menu hands focus back to the remembered tile (see FocusMemory).
            val close = { menuFor = null }
            // When the game leaves this list, its neighbour takes over the cursor.
            fun moveCursorOffGame() {
                val i = games.indexOfFirst { it.id == g.id }
                (games.getOrNull(i + 1) ?: games.getOrNull(i - 1))?.let { memory.onFocused(it.id) }
            }
            PsMenu(
                title = g.name,
                items = listOf(
                    PsMenuItem("Play Game", Icons.Filled.PlayArrow) {
                        menuFor = null
                        launch(g)
                    },
                    PsMenuItem("Customize", Icons.Filled.Edit) {
                        menuFor = null
                        vm.navigate(Screen.Customize(g.id))
                    },
                    PsMenuItem(if (isGames) "Move to Media" else "Move to Games", Icons.Filled.SwapHoriz) {
                        moveCursorOffGame()
                        close()
                        vm.moveGame(g)
                    },
                    PsMenuItem("App Info", Icons.Filled.Info) {
                        close()
                        runCatching { activity.startActivity(InstalledApps.detailsIntent(g.packageName)) }
                    },
                    PsMenuItem("Remove from Library", Icons.Filled.Delete) {
                        menuFor = null
                        confirmRemove = g
                    },
                ),
                onDismiss = close,
                alignment = Alignment.Center,
            )
        }
        confirmRemove?.let { g ->
            PsDialog(
                title = "Remove ${g.name}?",
                message = "It will be removed from ${profile.name}'s library. Installed apps stay on your device.",
                confirmLabel = "Remove",
                destructive = true,
                onConfirm = {
                    val i = games.indexOfFirst { it.id == g.id }
                    (games.getOrNull(i + 1) ?: games.getOrNull(i - 1))?.let { memory.onFocused(it.id) }
                    confirmRemove = null
                    vm.removeGame(g)
                },
                onDismiss = { confirmRemove = null },
            )
        }
    }
}
