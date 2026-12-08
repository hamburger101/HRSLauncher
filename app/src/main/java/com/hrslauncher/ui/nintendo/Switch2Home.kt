@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)

package com.hrslauncher.ui.nintendo

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hrslauncher.data.Category
import com.hrslauncher.data.GameEntry
import com.hrslauncher.data.LauncherData
import com.hrslauncher.data.Profile
import com.hrslauncher.input.PadButton
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.Screen
import com.hrslauncher.ui.components.ArtImage
import com.hrslauncher.ui.components.Avatar
import com.hrslauncher.ui.components.ControllerHints
import com.hrslauncher.ui.components.Hint
import com.hrslauncher.ui.components.OptionsKeys
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.TemplateBackground
import com.hrslauncher.ui.components.animateFocus
import com.hrslauncher.ui.components.focusRing
import com.hrslauncher.ui.components.focusSound
import com.hrslauncher.ui.components.onKeysDown
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.components.safeRequest
import com.hrslauncher.ui.theme.LocalPalette
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.dp
import com.hrslauncher.ui.components.FocusFallbackTarget
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SportsEsports
import com.hrslauncher.ui.components.rememberScreenFocusKey

private const val ADD_TILE = "__add"
private const val ALL_TILE = "__all"
private const val AVATAR = "__avatar"

private const val TILE = 383
private const val DOCK_ICON = 96
private const val DOCK_GAP = 28
private const val DOCK_PAD = 30

private data class DockItem(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val tint: Color,
    val filled: Boolean = false,
    val action: () -> Unit,
)

/**
 * "Nintendo Switch UI" home, after the Nintendo Switch 2 design (Figma community file
 * 1499364784125208935): light grey home, a row of large square tiles with the title above the
 * selected one, a rainbow cursor and a white dock of round icons.
 */
@Composable
fun Switch2Home(vm: LauncherViewModel, data: LauncherData) {
    val profile = vm.activeProfile(data)
    if (profile == null) {
        LaunchedEffect(Unit) { if (vm.current == Screen.Home) vm.switchUser() }
        return
    }
    val scope = rememberCoroutineScope()
    val games = remember(profile.games) { profile.gamesIn(Category.GAME) }
    // Like the real HOME Menu: the 12 most recent titles, then Add Software (and All Software when there are more).
    val keys = remember(games) {
        games.take(MAX_HOME_TITLES).map { it.id } + ADD_TILE + (if (games.size > MAX_HOME_TITLES) listOf(ALL_TILE) else emptyList())
    }
    val apps by vm.apps.collectAsStateWithLifecycle()
    val installed = remember(apps) { apps.map { it.packageName }.toSet() }
    fun isInstalled(g: GameEntry) = !vm.appsLoaded || g.packageName in installed

    var selectedKey by remember { mutableStateOf(vm.homeSelection[Category.GAME]?.takeIf { it in keys } ?: keys.first()) }
    val selected = selectedKey.takeIf { it in keys } ?: keys.first()
    LaunchedEffect(selected) { vm.homeSelection[Category.GAME] = selected }

    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }
    // Where the cursor was (tile, dock or avatar). Kept while another screen is open on top, so Back
    // from System Settings returns to that icon; menus, dialogs and the Control Center return here too.
    var lastFocus by rememberScreenFocusKey()
    var dockKey by remember { mutableStateOf(lastFocus?.takeIf { it.startsWith("dock:") } ?: "dock:library") }
    var dockFocused by remember { mutableStateOf<String?>(null) }
    RequestInitialFocus { listOfNotNull(lastFocus?.let { requester(it) }, requester(selected)) }

    val state = remember { NintendoHomeState() }

    // Reads the current state when it runs, not what was selected when it was scheduled.
    fun refocus() {
        scope.launch {
            delay(40)
            if (lastFocus?.let { requester(it).safeRequest() } != true) requester(selectedKey).safeRequest()
        }
    }

    // When a game leaves the row, its neighbour takes the cursor once the row has updated.
    var pendingFocus by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingFocus, keys) {
        val key = pendingFocus ?: return@LaunchedEffect
        delay(40)
        requester(key).safeRequest()
        pendingFocus = null
    }
    fun leaveRow(id: String) {
        val i = keys.indexOf(id)
        val next = keys.getOrNull(i + 1) ?: keys.getOrNull(i - 1) ?: keys.first()
        selectedKey = next
        lastFocus = next
        pendingFocus = next
    }

    fun activate(key: String) {
        if (key == ADD_TILE) {
            vm.navigate(Screen.AddGame(Category.GAME))
        } else if (key == ALL_TILE) {
            vm.navigate(Screen.Library(Category.GAME))
        } else {
            val game = games.firstOrNull { it.id == key } ?: return
            state.play(vm, game, isInstalled(game))
        }
    }

    val dock = listOf(
        DockItem("dock:library", "Game Library", Icons.Filled.Apps, Color(0xFFE60012), filled = true) {
            vm.navigate(Screen.Library(Category.GAME))
        },
        DockItem("dock:search", "Search", Icons.Outlined.Search, Color(0xFFF07F1E)) { vm.navigate(Screen.Search) },
        DockItem("dock:media", "Media Apps", Icons.Outlined.PlayCircle, Color(0xFF2EA43A)) { vm.navigate(Screen.Library(Category.MEDIA)) },
        DockItem("dock:add", "Add Software", Icons.Outlined.ShoppingBag, Color(0xFFE60012)) { vm.navigate(Screen.AddGame(Category.GAME)) },
        DockItem("dock:stats", "Play Activity", Icons.Outlined.BarChart, Color(0xFF1E5BD8)) { state.statsOpen = true },
        DockItem("dock:users", "Change User", Icons.Outlined.Group, Color(0xFF20B9D8)) { vm.switchUser() },
        DockItem("dock:pads", "Controllers", Icons.Outlined.SportsEsports, Color(0xFF6E6E73)) { vm.navigate(Screen.Controller) },
        DockItem("dock:settings", "System Settings", Icons.Outlined.Settings, Color(0xFF6E6E73)) { vm.navigate(Screen.Settings) },
        DockItem("dock:power", "Power", Icons.Outlined.PowerSettingsNew, Color(0xFF6E6E73)) { vm.toggleControlCenter() },
    )
    val overlayOpen = state.menuFor != null || state.profileMenu || state.statsOpen || state.confirmRemove != null || state.launching != null

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { e ->
                // Once per press: a held button mustn't keep acting on the next screen.
                if (e.type != KeyEventType.KeyDown || overlayOpen || e.nativeKeyEvent.repeatCount > 0) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.ButtonY -> { vm.navigate(Screen.Search); true }
                    Key.ButtonX -> { vm.switchUser(); true }
                    else -> false
                }
            }
    ) {
        val stageTop = ((maxHeight - 1080.u) / 2).coerceAtLeast(0.dp)
        TemplateBackground()

        // 1920x1080 design stage.
        Box(Modifier.fillMaxWidth().height(1080.u).align(Alignment.Center)) {
            TopAvatar(
                profile = profile,
                modifier = Modifier
                    .offset(x = 80.u, y = 80.u)
                    .focusRequester(requester(AVATAR))
                    .focusProperties {
                        down = requester(selected)
                        left = FocusRequester.Cancel
                        right = FocusRequester.Cancel
                    }
                    .onFocusChanged { if (it.isFocused) lastFocus = AVATAR },
                onClick = { state.profileMenu = true },
            )
            StatusCluster(data.settings.use24h, Modifier.align(Alignment.TopEnd).padding(top = 100.u, end = 80.u))

            // Tile row: title strip (64) + gap (10) + tiles, so the tiles start at y = 300.
            val placeholders = (5 - keys.size).coerceAtLeast(1)
            Row(
                Modifier
                    .padding(top = 226.u)
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 166.u, end = 166.u),
                horizontalArrangement = Arrangement.spacedBy(22.u),
            ) {
                keys.forEachIndexed { index, k ->
                    key(k) {
                        val game = games.firstOrNull { it.id == k }
                        HomeTile(
                            game = game,
                            allSoftware = k == ALL_TILE,
                            index = index,
                            selected = k == selected,
                            installed = game == null || isInstalled(game),
                            requester = requester(k),
                            upTarget = requester(AVATAR),
                            downTarget = requester(dockKey),
                            isFirst = index == 0,
                            isLast = index == keys.lastIndex,
                            onFocused = {
                                selectedKey = k
                                lastFocus = k
                            },
                            onClick = {
                                if (k == selected) {
                                    activate(k)
                                } else {
                                    // A tap selects without focusing; the next controller press continues from here.
                                    selectedKey = k
                                    lastFocus = k
                                }
                            },
                            onOptions = { if (game != null) state.menuFor = game },
                        )
                    }
                }
                repeat(placeholders) {
                    Column {
                        Spacer(Modifier.height(74.u))
                        Box(
                            Modifier
                                .size(TILE.u)
                                .clip(RoundedCornerShape(14.u))
                                .background(Color.White.copy(alpha = 0.75f))
                        )
                    }
                }
            }

            // Dock.
            val dockWidth = dock.size * DOCK_ICON + (dock.size - 1) * DOCK_GAP + DOCK_PAD * 2
            Row(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = 765.u)
                    .height(134.u)
                    .padding(horizontal = DOCK_PAD.u),
                horizontalArrangement = Arrangement.spacedBy(DOCK_GAP.u),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                dock.forEachIndexed { i, item ->
                    RoundIcon(
                        icon = item.icon,
                        label = item.label,
                        tint = item.tint,
                        size = DOCK_ICON,
                        filled = item.filled,
                        background = Color.White,
                        elevation = 5.u,
                        modifier = Modifier
                            .focusRequester(requester(item.key))
                            .focusProperties {
                                up = requester(selected)
                                down = FocusRequester.Cancel
                                if (i == 0) left = FocusRequester.Cancel
                                if (i == dock.lastIndex) right = FocusRequester.Cancel
                            },
                        onFocusChange = { f ->
                            if (f) {
                                dockKey = item.key
                                dockFocused = item.key
                                lastFocus = item.key
                            } else if (dockFocused == item.key) {
                                dockFocused = null
                            }
                        },
                        onClick = item.action,
                    )
                }
            }
            // Label under the focused dock icon.
            val labelIndex = dock.indexOfFirst { it.key == dockFocused }
            if (labelIndex >= 0) {
                val centerX = DOCK_PAD + labelIndex * (DOCK_ICON + DOCK_GAP) + DOCK_ICON / 2
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = 924.u)
                        .width(dockWidth.u)
                ) {
                    Box(Modifier.offset(x = (centerX - 220).u).width(440.u), contentAlignment = Alignment.TopCenter) {
                        Text(dock[labelIndex].label, style = psStyle(28, FontWeight.SemiBold, Ps.Accent), textAlign = TextAlign.Center)
                    }
                }
            }

            ControllerIndicator(Modifier.align(Alignment.BottomStart).padding(start = 70.u, bottom = 46.u))
            ControllerHints(
                listOf(
                    Hint(PadButton.OPTIONS, "Options"),
                    Hint(PadButton.CONFIRM, "OK"),
                ),
                Modifier.align(Alignment.BottomEnd).padding(end = 70.u, bottom = 46.u),
            )
        }

        NintendoHomeOverlays(
            vm = vm,
            profile = profile,
            state = state,
            isInstalled = ::isInstalled,
            restoreFocus = ::refocus,
            onGameLeaving = { game -> leaveRow(game.id) },
            gameMenuAlignment = Alignment.TopStart,
            // Positions in the 1920x1080 stage, which is centred on taller (16:10) screens.
            gameMenuOffset = 600.u to 300.u + stageTop,
            profileMenuAlignment = Alignment.TopStart,
            profileMenuOffset = 80.u to 190.u + stageTop,
        )
    }
}

@Composable
private fun TopAvatar(profile: Profile, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val ring by animateFocus(focused)
    Box(
        modifier
            .size(86.u)
            .focusRing(ring, CircleShape, 4.u, 10.u)
            .clip(CircleShape)
            .background(Color.White)
            .focusSound()
            .nintendoClickable(src, onClick),
        contentAlignment = Alignment.Center,
    ) {
        Avatar(profile, 78.u)
    }
}

@Composable
private fun HomeTile(
    game: GameEntry?,
    allSoftware: Boolean,
    index: Int,
    selected: Boolean,
    installed: Boolean,
    requester: FocusRequester,
    upTarget: FocusRequester,
    downTarget: FocusRequester,
    isFirst: Boolean,
    isLast: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onOptions: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val ring by animateFocus(focused)
    val bring = remember { BringIntoViewRequester() }
    // Keep some room around the selected item instead of parking it on the screen edge.
    val keepVisible = with(LocalDensity.current) { Rect(-60.u.toPx(), 0f, (TILE + 100).u.toPx(), TILE.u.toPx()) }
    // Also when it changes place (a game just played jumps to the front of the row).
    LaunchedEffect(selected, index) {
        if (selected) {
            delay(60)
            bring.bringIntoView(keepVisible)
        }
    }
    val titleAlpha by animateFloatAsState(if (selected) 1f else 0f, tween(if (selected) 200 else 90), label = "title")
    val shape = RoundedCornerShape(14.u)
    Column(Modifier.width(TILE.u)) {
        // Title strip above the selected tile, like the Switch HOME Menu.
        Box(Modifier.height(64.u).fillMaxWidth(), contentAlignment = Alignment.BottomStart) {
            if (titleAlpha > 0f) {
                Row(
                    Modifier
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .alpha(titleAlpha),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.SdCard, null, tint = Ps.Accent, modifier = Modifier.size(32.u))
                    Spacer(Modifier.width(10.u))
                    Text(
                        game?.name ?: if (allSoftware) "All Software" else "Add Software",
                        style = psStyle(32, FontWeight.SemiBold, Ps.Accent),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 1100.u),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.u))
        Box(
            Modifier
                .bringIntoViewRequester(bring)
                .size(TILE.u)
                .focusRequester(requester)
                .focusProperties {
                    up = upTarget
                    down = downTarget
                    if (isFirst) left = FocusRequester.Cancel
                    if (isLast) right = FocusRequester.Cancel
                }
                .onFocusChanged { if (it.isFocused) onFocused() }
                .focusSound()
                .onKeysDown(OptionsKeys) { onOptions() }
                .focusRing(ring, shape, 5.u, 12.u)
                .clip(shape)
                .nintendoClickable(src, onClick, onOptions),
        ) {
            if (game != null) {
                ArtImage(game.packageName, game.iconPath, Modifier.fillMaxSize(), dim = !installed)
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(Color.White)
                        .border(2.u, Ps.Text.copy(alpha = 0.08f), shape),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier
                            .size(130.u)
                            .clip(CircleShape)
                            .background(Ps.Accent.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(if (allSoftware) Icons.Filled.Apps else Icons.Filled.Add, null, tint = Ps.Accent, modifier = Modifier.size(80.u))
                    }
                    Spacer(Modifier.height(22.u))
                    Text(if (allSoftware) "All Software" else "Add Software", style = psStyle(28, FontWeight.SemiBold, Ps.TextDim))
                }
            }
        }
    }
}
