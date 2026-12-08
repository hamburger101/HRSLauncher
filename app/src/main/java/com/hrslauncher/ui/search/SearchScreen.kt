package com.hrslauncher.ui.search

import com.hrslauncher.ui.components.focusEdgeColor
import com.hrslauncher.input.PadButton
import com.hrslauncher.ui.components.Hint
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hrslauncher.data.AppInfo
import com.hrslauncher.data.Category
import com.hrslauncher.data.GameEntry
import com.hrslauncher.data.LauncherData
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.components.ArtImage
import com.hrslauncher.ui.components.BeamBackground
import com.hrslauncher.ui.components.BottomFade
import com.hrslauncher.ui.components.ControllerHints
import com.hrslauncher.ui.components.PsTextField
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.UiSounds
import com.hrslauncher.ui.components.animateFocus
import com.hrslauncher.ui.components.findActivity
import com.hrslauncher.ui.components.focusRing
import com.hrslauncher.ui.components.focusSound
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.LaunchedEffect
import com.hrslauncher.ui.components.register
import com.hrslauncher.ui.components.rememberFocus
import com.hrslauncher.ui.components.rememberFocusMemory
import com.hrslauncher.ui.components.safeRequest
import kotlinx.coroutines.delay

private enum class SearchTab(val label: String) { ALL("All"), GAMES("Games"), MEDIA("Media"), APPS("Not Added") }

private sealed interface Result {
    val key: String

    data class Owned(val game: GameEntry) : Result {
        override val key get() = "g:" + game.id
    }

    data class Installed(val app: AppInfo) : Result {
        override val key get() = "a:" + app.packageName
    }
}

/** Figma search page (141:6723): tabs, search field, 4-column card grid. */
@Composable
fun SearchScreen(vm: LauncherViewModel, data: LauncherData) {
    val profile = vm.activeProfile(data) ?: return
    val activity = LocalContext.current.findActivity()
    val apps by vm.apps.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(SearchTab.ALL) }
    val fieldFocus = remember { FocusRequester() }
    RequestInitialFocus(fieldFocus)
    val memory = rememberFocusMemory()
    memory.register(fieldFocus)
    val grid = rememberLazyGridState()
    var pendingFocus by remember { mutableStateOf<String?>(null) }

    val results = remember(profile.games, apps, query, tab) {
        val q = query.trim().lowercase()
        fun match(name: String) = q.isEmpty() || q in name.lowercase()
        val owned = profile.games
            .filter { match(it.name) }
            .filter {
                when (tab) {
                    SearchTab.ALL -> true
                    SearchTab.GAMES -> it.category == Category.GAME
                    SearchTab.MEDIA -> it.category == Category.MEDIA
                    SearchTab.APPS -> false
                }
            }
            .sortedByDescending { it.recency }
            .map { Result.Owned(it) }
        val ownedPkgs = profile.games.map { it.packageName }.toSet()
        val others = if (tab == SearchTab.ALL || tab == SearchTab.APPS) {
            apps.filter { it.packageName !in ownedPkgs && match(it.label) }.map { Result.Installed(it) }
        } else {
            emptyList()
        }
        owned + others
    }

    Box(Modifier.fillMaxSize()) {
        BeamBackground(particles = false)
        Column(Modifier.fillMaxSize().padding(start = 165.u, end = 95.u)) {
            Row(Modifier.padding(top = 40.u)) {
                SearchTab.entries.forEach { t ->
                    TabText(t.label, t == tab) { tab = t }
                    Spacer(Modifier.width(12.u))
                }
            }
            Spacer(Modifier.height(18.u))
            PsTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search your games and installed apps",
                title = "Search",
                leading = Icons.Filled.Search,
                autoOpen = true,
                modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus),
            )
            Spacer(Modifier.height(30.u))
            Text(
                if (query.isBlank()) "Recently Played & Installed" else "Results (${results.size})",
                style = psStyle(22, color = Ps.TextDim),
            )
            Spacer(Modifier.height(16.u))
            LaunchedEffect(pendingFocus, results) {
                val key = pendingFocus ?: return@LaunchedEffect
                val index = results.indexOfFirst { it.key == key }
                if (index >= 0) grid.scrollToItem(index)
                delay(40)
                memory.requester(key).safeRequest()
                pendingFocus = null
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                state = grid,
                contentPadding = PaddingValues(bottom = 140.u),
                horizontalArrangement = Arrangement.spacedBy(28.u),
                verticalArrangement = Arrangement.spacedBy(28.u),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (results.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text("No matches.", style = psStyle(30, FontWeight.Light), modifier = Modifier.padding(top = 30.u))
                    }
                }
                items(results, key = { it.key }) { r ->
                    when (r) {
                        is Result.Owned -> ResultCard(
                            modifier = Modifier.rememberFocus(memory, r.key),
                            pkg = r.game.packageName,
                            iconPath = r.game.iconPath,
                            name = r.game.name,
                            status = if (r.game.category == Category.GAME) "In your Games" else "In your Media",
                            actionIcon = Icons.Filled.PlayArrow,
                        ) { if (vm.beginPlay(r.game)) vm.launch(activity, r.game) }
                        is Result.Installed -> ResultCard(
                            modifier = Modifier.rememberFocus(memory, r.key),
                            pkg = r.app.packageName,
                            iconPath = null,
                            name = r.app.label,
                            status = "Installed · Add to library",
                            actionIcon = Icons.Filled.Add,
                        ) {
                            val cat = if (tab == SearchTab.MEDIA) Category.MEDIA else Category.GAME
                            vm.addApps(listOf(r.app), cat).firstOrNull()?.let { pendingFocus = "g:$it" }
                            vm.showToast("${r.app.label} added to your ${if (cat == Category.GAME) "Games" else "Media"}.")
                        }
                    }
                }
            }
        }
        BottomFade(Modifier.align(Alignment.BottomCenter), height = 160)
        ControllerHints(
            listOf(Hint(PadButton.CONFIRM, "Select"), Hint(PadButton.BACK, "Back") { vm.back() }),
            Modifier.align(Alignment.BottomEnd).padding(end = 69.u, bottom = 40.u),
        )
    }
}

@Composable
private fun TabText(text: String, selected: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(8.u)
    Box(
        Modifier
            .clip(shape)
            .background(if (focused) Ps.Text.copy(alpha = 0.16f) else Color.Transparent)
            .then(if (focused) Modifier.border(2.u, focusEdgeColor(), shape) else Modifier)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                onClick()
            }
            .padding(horizontal = 16.u, vertical = 8.u)
    ) {
        Text(
            text,
            style = psStyle(26, if (selected) FontWeight.SemiBold else FontWeight.Normal, if (selected) Ps.Text else Ps.TextDim),
        )
    }
}

@Composable
private fun ResultCard(
    modifier: Modifier,
    pkg: String,
    iconPath: String?,
    name: String,
    status: String,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val ring by animateFocus(focused)
    val shape = RoundedCornerShape(10.u)
    Column(
        modifier
            .focusRing(ring, shape, 3.u, 10.u)
            .clip(shape)
            .background(Ps.Tile)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                onClick()
            }
    ) {
        ArtImage(pkg, iconPath, Modifier.fillMaxWidth().aspectRatio(372f / 220f))
        Column(Modifier.padding(horizontal = 18.u, vertical = 14.u)) {
            Text(name, style = psStyle(22, FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.height(56.u))
            Spacer(Modifier.height(10.u))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(status, style = psStyle(17, color = Ps.TextDim), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(actionIcon, null, tint = Ps.Text, modifier = Modifier.size(28.u))
            }
        }
    }
}
