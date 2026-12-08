package com.hrslauncher.ui.addgame

import com.hrslauncher.input.PadButton
import com.hrslauncher.ui.components.Hint
import androidx.compose.material.icons.filled.Home
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hrslauncher.data.AppInfo
import com.hrslauncher.data.Category
import com.hrslauncher.data.LauncherData
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.Screen
import com.hrslauncher.ui.components.ArtImage
import com.hrslauncher.ui.components.BottomFade
import com.hrslauncher.ui.components.ControllerHints
import com.hrslauncher.ui.components.LibraryBackground
import com.hrslauncher.ui.components.OptionsKeys
import com.hrslauncher.ui.components.PsPillButton
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.TopBar
import com.hrslauncher.ui.components.onKeysDown
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.library.CountsRow
import com.hrslauncher.ui.library.LibraryHeader
import com.hrslauncher.ui.library.LibraryTile
import com.hrslauncher.ui.library.SpecialArt
import com.hrslauncher.ui.nintendo.NintendoHeader
import com.hrslauncher.ui.theme.LocalTemplate
import com.hrslauncher.ui.theme.UiTemplate
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import com.hrslauncher.ui.components.register
import com.hrslauncher.ui.components.rememberFocus
import com.hrslauncher.ui.components.rememberFocusMemory
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.toMutableStateList
import com.hrslauncher.ui.components.focusOnOpen

private enum class AppFilter(val label: String) { ALL("All Apps"), GAMES("Games Only") }

/**
 * "Add a Non-Steam Game", PS5 style: the Game Library grid of every installed app.
 * ✕ toggles a check on as many apps as you like, then Add Selected adds them all.
 * Browse APK… installs an APK file from storage and adds it.
 */
@Composable
fun AddGameScreen(vm: LauncherViewModel, data: LauncherData, category: Category) {
    val profile = vm.activeProfile(data) ?: return
    val apps by vm.apps.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(AppFilter.ALL) }
    val shown = remember(apps, filter) { apps.filter { filter == AppFilter.ALL || it.isGame } }
    val existing = remember(profile.games) { profile.games.map { it.packageName }.toSet() }
    // Survives Search or Settings opened from the top bar, so a selection in progress isn't lost.
    val selected = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() })) {
        mutableStateListOf<String>()
    }
    val isGames = category == Category.GAME

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.onApkPicked(uri, category)
    }
    LaunchedEffect(Unit) { vm.refreshApps() }
    val browseFocus = remember { FocusRequester() }
    // Back from Search or Settings opened from the top bar returns to where the cursor was.
    val memory = rememberFocusMemory()
    memory.focusOnOpen(browseFocus)

    fun commit() {
        if (selected.isEmpty()) return
        val chosen = selected.mapNotNull { pkg -> apps.find { it.packageName == pkg } }
        val ids = vm.addApps(chosen, category)
        when {
            ids.size == 1 -> vm.replaceTop(Screen.Customize(ids.first()))
            ids.isNotEmpty() -> {
                vm.showToast("Added ${ids.size} ${if (isGames) "games" else "apps"} to your library.")
                vm.back()
            }
        }
    }

    fun toggle(app: AppInfo) {
        if (app.packageName in existing) return
        if (app.packageName in selected) selected.remove(app.packageName) else selected.add(app.packageName)
    }

    val ps5 = LocalTemplate.current == UiTemplate.PS5
    Box(
        Modifier
            .fillMaxSize()
            .onKeysDown(OptionsKeys) { commit() }
    ) {
        LibraryBackground()
        Column(Modifier.fillMaxSize()) {
            if (!ps5) {
                NintendoHeader(if (isGames) "Add Game" else "Add App", data.settings.use24h, onBack = { vm.back() })
                Spacer(Modifier.height(24.u))
            } else TopBar(
                profile = profile,
                use24h = data.settings.use24h,
                tab = category,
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
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 131.u, end = 194.u, bottom = 200.u),
                horizontalArrangement = Arrangement.spacedBy(20.u),
                verticalArrangement = Arrangement.spacedBy(24.u),
            ) {
                if (ps5) item(span = { GridItemSpan(maxLineSpan) }) {
                    LibraryHeader(
                        Icons.Filled.Home,
                        Icons.Filled.Add,
                        if (isGames) "Add Game" else "Add App",
                        onPrevious = { vm.back() },
                    )
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    CountsRow(
                        left = buildString {
                            append("Installed apps: ${shown.size}")
                            if (selected.isNotEmpty()) append("   ·   Selected: ${selected.size}")
                        },
                        right = "Show: ${filter.label}",
                        onRight = { filter = if (filter == AppFilter.ALL) AppFilter.GAMES else AppFilter.ALL },
                    )
                }
                item(key = "__browse") {
                    LibraryTile(
                        name = "Browse APK…",
                        modifier = Modifier.focusRequester(browseFocus),
                        onClick = {
                            picker.launch(arrayOf("application/vnd.android.package-archive", "application/octet-stream"))
                        },
                    ) {
                        SpecialArt(Icons.Filled.FolderOpen, "APK")
                    }
                }
                if (!vm.appsLoaded) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(40.u), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Ps.Accent, strokeWidth = 3.dp)
                        }
                    }
                }
                items(shown, key = { it.packageName }) { app ->
                    val added = app.packageName in existing
                    val checked = app.packageName in selected
                    LibraryTile(
                        name = app.label,
                        modifier = Modifier.rememberFocus(memory, app.packageName),
                        onClick = { toggle(app) },
                        dimName = added,
                    ) {
                        ArtImage(app.packageName, null, Modifier.fillMaxSize(), dim = added)
                        if (added) {
                            Row(
                                Modifier
                                    .align(Alignment.Center)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.7f))
                                    .padding(horizontal = 22.u, vertical = 10.u),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Filled.Check, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(26.u))
                                Spacer(Modifier.width(8.u))
                                Text("Added", style = psStyle(22, FontWeight.Medium, Color.White.copy(alpha = 0.85f)))
                            }
                        }
                        if (checked) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(14.u)
                                    .size(58.u)
                                    .clip(CircleShape)
                                    .background(Ps.Accent),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Filled.Check, "Selected", tint = Color.White, modifier = Modifier.size(38.u))
                            }
                        }
                    }
                }
            }
        }

        BottomFade(Modifier.align(Alignment.BottomCenter), height = if (selected.isEmpty()) 160 else 260)
        if (selected.isNotEmpty()) {
            PsPillButton(
                text = "Add Selected (${selected.size})",
                onClick = ::commit,
                strong = true,
                icon = Icons.Filled.Add,
                modifier = Modifier.align(Alignment.BottomEnd).padding(end = 69.u, bottom = 100.u),
            )
        }
        ControllerHints(
            listOf(
                Hint(PadButton.CONFIRM, "Select"),
                Hint(PadButton.OPTIONS, "Add Selected"),
                Hint(PadButton.BACK, "Cancel") { vm.back() },
            ),
            Modifier.align(Alignment.BottomEnd).padding(end = 69.u, bottom = 36.u),
        )
    }
}
