package com.hrslauncher.ui.home

import com.hrslauncher.input.PadButton
import com.hrslauncher.ui.components.Hint
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwitchAccount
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hrslauncher.data.Category
import com.hrslauncher.data.GameEntry
import com.hrslauncher.data.InstalledApps
import com.hrslauncher.data.LauncherData
import com.hrslauncher.data.Profile
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.Screen
import com.hrslauncher.ui.components.ArtImage
import com.hrslauncher.ui.components.ControllerHints
import com.hrslauncher.ui.components.GameBackdrop
import com.hrslauncher.ui.components.HoldInput
import com.hrslauncher.ui.components.LibraryBackground
import com.hrslauncher.ui.components.OptionsKeys
import com.hrslauncher.ui.components.PsChip
import com.hrslauncher.ui.components.PsDialog
import com.hrslauncher.ui.components.PsMenu
import com.hrslauncher.ui.components.PsMenuItem
import com.hrslauncher.ui.components.PsPillButton
import com.hrslauncher.ui.components.PsRoundButton
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.TopBar
import com.hrslauncher.ui.components.UiSounds
import com.hrslauncher.ui.components.absorbTaps
import com.hrslauncher.ui.components.animateFocus
import com.hrslauncher.ui.components.findActivity
import com.hrslauncher.ui.components.focusRing
import com.hrslauncher.ui.components.focusSound
import com.hrslauncher.ui.components.formatAgo
import com.hrslauncher.ui.components.formatPlayTime
import com.hrslauncher.ui.components.onKeysDown
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.components.safeRequest
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt
import com.hrslauncher.ui.components.rememberScreenFocusKey
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.wrapContentWidth

private sealed interface RowItem {
    val key: String

    data class Game(val entry: GameEntry) : RowItem {
        override val key: String get() = entry.id
    }

    data object Add : RowItem {
        override val key = "__add"
    }

    data object Library : RowItem {
        override val key = "__library"
    }
}

/**
 * Figma Home (Games 1:2 / 81:1558, Media 139:4223): top bar, a row of square tiles where the
 * focused one grows with its name beside it, and the focused game's hero, Play button and stats.
 */
@Composable
fun HomeScreen(vm: LauncherViewModel, data: LauncherData) {
    val profile = vm.activeProfile(data)
    if (profile == null) {
        // Profile deleted out from under us; ignore while animating out after Switch User / Log Out.
        LaunchedEffect(Unit) { if (vm.current == Screen.Home) vm.switchUser() }
        return
    }
    val activity = LocalContext.current.findActivity()
    val scope = rememberCoroutineScope()
    val tab = vm.homeTab
    val games = remember(profile.games, tab) { profile.gamesIn(tab) }
    val items: List<RowItem> = remember(games) { games.map { RowItem.Game(it) } + RowItem.Add + RowItem.Library }
    val apps by vm.apps.collectAsStateWithLifecycle()
    val installed = remember(apps) { apps.map { it.packageName }.toSet() }
    fun isInstalled(g: GameEntry) = !vm.appsLoaded || g.packageName in installed

    var selectedKey by remember(tab) { mutableStateOf(vm.homeSelection[tab] ?: items.first().key) }
    val selected = items.firstOrNull { it.key == selectedKey } ?: items.first()
    LaunchedEffect(selected.key, tab) { vm.homeSelection[tab] = selected.key }

    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }
    val primaryFocus = remember { FocusRequester() }
    val moreFocus = remember { FocusRequester() }
    val gamesTab = remember { FocusRequester() }
    val mediaTab = remember { FocusRequester() }
    val avatarFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    val customizeFocus = remember { FocusRequester() }
    // The top-bar button the cursor is on (null: the row or the buttons under it). Kept while
    // another screen is open on top, so Back from Settings or Search returns to that button.
    var topFocus by rememberScreenFocusKey()
    fun topRequester(name: String): FocusRequester? = when (name) {
        "games" -> gamesTab
        "media" -> mediaTab
        "search" -> searchFocus
        "settings" -> settingsFocus
        "avatar" -> avatarFocus
        else -> null
    }
    val leftTopBar = Modifier.onFocusChanged { if (it.hasFocus) topFocus = null }
    // Switching tabs puts the cursor on that tab's row.
    fun switchTab(to: Category) {
        topFocus = null
        vm.homeTab = to
    }
    RequestInitialFocus(key = tab) { listOfNotNull(topFocus?.let(::topRequester), requester(selected.key)) }

    var menuFor by remember { mutableStateOf<Pair<GameEntry, Boolean>?>(null) } // game, opened from tile
    var profileMenu by remember { mutableStateOf(false) }
    var statsOpen by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf<GameEntry?>(null) }
    var launching by remember { mutableStateOf<GameEntry?>(null) }

    fun refocus(target: FocusRequester) {
        scope.launch {
            delay(40)
            target.safeRequest()
        }
    }

    /** The tile that takes over when [key] leaves the row: the next one, or else the previous one. */
    fun neighbourOf(key: String): String {
        val i = items.indexOfFirst { it.key == key }
        return (items.getOrNull(i + 1) ?: items.getOrNull(i - 1) ?: items.first()).key
    }

    val overlayOpen = menuFor != null || profileMenu || statsOpen || confirmRemove != null || launching != null

    fun activate(item: RowItem) {
        when (item) {
            is RowItem.Game -> when {
                !isInstalled(item.entry) -> confirmRemove = item.entry
                vm.beginPlay(item.entry) -> launching = item.entry
            }
            RowItem.Add -> vm.navigate(Screen.AddGame(tab))
            RowItem.Library -> vm.navigate(Screen.Library(tab))
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { e ->
                // Not while a menu or dialog is open, and only once per press.
                if (e.type != KeyEventType.KeyDown || overlayOpen || e.nativeKeyEvent.repeatCount > 0) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.ButtonL1 -> { switchTab(Category.GAME); true }
                    Key.ButtonR1 -> { switchTab(Category.MEDIA); true }
                    Key.ButtonY -> { vm.navigate(Screen.Search); true }
                    else -> false
                }
            }
            // Options anywhere on Home (Play button, top bar...) opens the selected game's menu;
            // the tiles handle it themselves first.
            .onKeysDown(OptionsKeys) {
                val item = selected
                if (!overlayOpen && item is RowItem.Game) menuFor = item.entry to false
            }
    ) {
        // Hero art for the focused tile.
        Crossfade(targetState = selected.key, animationSpec = tween(450), label = "hero") { key ->
            when (val item = items.firstOrNull { it.key == key }) {
                is RowItem.Game -> GameBackdrop(item.entry)
                else -> LibraryBackground()
            }
        }
        // Legibility scrims (left text column, top bar, bottom).
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.78f),
                    0.55f to Color.Black.copy(alpha = 0.18f),
                    1f to Color.Transparent,
                )
            )
        )
        Box(
            Modifier.fillMaxWidth().height(330.u)
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
        )
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.32f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f))))
        )

        // 1920x1080 design stage.
        Box(Modifier.fillMaxWidth().height(1080.u).align(Alignment.Center)) {
            TopBar(
                profile = profile,
                use24h = data.settings.use24h,
                tab = tab,
                onTab = ::switchTab,
                onSearch = { vm.navigate(Screen.Search) },
                onSettings = { vm.navigate(Screen.Settings) },
                onAvatar = { profileMenu = true },
                gamesRequester = gamesTab,
                mediaRequester = mediaTab,
                avatarRequester = avatarFocus,
                searchRequester = searchFocus,
                settingsRequester = settingsFocus,
                downTarget = requester(selected.key),
                onItemFocused = { topFocus = it },
            )

            GameRow(
                items = items,
                selectedKey = selected.key,
                tab = tab,
                isInstalled = ::isInstalled,
                requester = ::requester,
                downTarget = primaryFocus,
                upTarget = if (tab == Category.GAME) gamesTab else mediaTab,
                // Focus or a tap: the next controller press after touch continues from this tile.
                onSelect = {
                    selectedKey = it
                    topFocus = null
                },
                onActivate = ::activate,
                onOptions = { item -> if (item is RowItem.Game) menuFor = item.entry to true },
                modifier = leftTopBar.padding(top = 131.u),
            )

            // Left info column.
            AnimatedContent(
                targetState = selected.key,
                transitionSpec = {
                    (fadeIn(tween(260, delayMillis = 80)) + slideInVertically(tween(300)) { it / 14 }) togetherWith
                        fadeOut(tween(120))
                },
                label = "info",
                modifier = leftTopBar.padding(start = 183.u, top = 404.u),
            ) { key ->
                val item = items.firstOrNull { it.key == key } ?: return@AnimatedContent
                HeroInfo(
                    item, tab, profile,
                    isInstalled = item !is RowItem.Game || isInstalled(item.entry),
                    linkModifier = Modifier
                        .focusRequester(customizeFocus)
                        .focusProperties {
                            up = requester(selected.key)
                            down = primaryFocus
                        },
                ) {
                    if (item is RowItem.Game) vm.navigate(Screen.Customize(item.entry.id))
                }
            }

            // Play Game + ⋯
            Row(
                leftTopBar.padding(start = 183.u, top = 812.u),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Up goes to the Customize link above (games), else straight to the tile.
                val upToTile = Modifier.focusProperties { up = if (selected is RowItem.Game) customizeFocus else requester(selected.key) }
                when (val item = selected) {
                    is RowItem.Game -> {
                        val ok = isInstalled(item.entry)
                        PsPillButton(
                            text = if (ok) "Play Game" else "Remove",
                            onClick = { activate(item) },
                            modifier = upToTile.focusRequester(primaryFocus),
                            icon = if (ok) null else Icons.Filled.Delete,
                        )
                        Spacer(Modifier.width(22.u))
                        PsRoundButton(
                            Icons.Filled.MoreHoriz,
                            "Options",
                            { menuFor = item.entry to false },
                            upToTile.focusRequester(moreFocus),
                        )
                    }
                    RowItem.Add -> PsPillButton(
                        if (tab == Category.GAME) "Add Game" else "Add App",
                        { activate(item) },
                        upToTile.focusRequester(primaryFocus),
                        icon = Icons.Filled.Add,
                    )
                    RowItem.Library -> PsPillButton(
                        "Open Library",
                        { activate(item) },
                        upToTile.focusRequester(primaryFocus),
                        icon = Icons.Filled.Apps,
                    )
                }
            }

            if (selected is RowItem.Game) {
                StatsCard(
                    selected.entry,
                    Modifier.align(Alignment.TopEnd).padding(top = 362.u, end = 173.u),
                )
            }

            ControllerHints(
                listOf(
                    Hint(PadButton.CONFIRM, "Select"),
                    Hint(PadButton.OPTIONS, "Options"),
                    Hint(PadButton.NORTH, "Search") { vm.navigate(Screen.Search) },
                ),
                Modifier.align(Alignment.BottomEnd).padding(end = 69.u, bottom = 40.u),
            )
            // Touch handle for the Control Center (gamepad: PS / Select button).
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.u)
                    .focusProperties { canFocus = false }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        vm.toggleControlCenter()
                    }
                    .padding(horizontal = 40.u, vertical = 16.u)
            ) {
                Box(
                    Modifier.width(120.u).height(8.u).clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.35f))
                )
            }
        }

        launching?.let { game ->
            LaunchOverlay(game)
            LaunchedEffect(game.id) {
                delay(420)
                vm.launch(activity, game)
                delay(900)
                launching = null
            }
        }

        menuFor?.let { (game, fromTile) ->
            // Back where Options was pressed: the tile, the top bar or the buttons under the hero.
            val origin = topFocus?.let(::topRequester) ?: if (fromTile) requester(game.id) else moreFocus
            val close = {
                menuFor = null
                refocus(origin)
            }
            PsMenu(
                title = game.name,
                items = listOf(
                    PsMenuItem("Play Game", Icons.Filled.PlayArrow) {
                        menuFor = null
                        activate(RowItem.Game(game))
                    },
                    PsMenuItem("Customize", Icons.Filled.Edit) {
                        menuFor = null
                        vm.navigate(Screen.Customize(game.id))
                    },
                    PsMenuItem(
                        if (game.category == Category.GAME) "Move to Media" else "Move to Games",
                        Icons.Filled.SwapHoriz,
                    ) {
                        // The game leaves this row: its neighbour takes over the cursor.
                        val next = neighbourOf(game.id)
                        menuFor = null
                        selectedKey = next
                        vm.moveGame(game)
                        refocus(requester(next))
                    },
                    PsMenuItem("App Info", Icons.Filled.Info) {
                        close()
                        runCatching { activity.startActivity(InstalledApps.detailsIntent(game.packageName)) }
                    },
                    PsMenuItem("Remove from Library", Icons.Filled.Delete) {
                        menuFor = null
                        confirmRemove = game
                    },
                ),
                onDismiss = close,
                offsetX = if (fromTile) 183.u else 640.u,
                offsetY = if (fromTile) 340.u else 470.u,
            )
        }

        if (profileMenu) {
            val close = {
                profileMenu = false
                refocus(avatarFocus)
            }
            PsMenu(
                title = profile.name,
                items = listOf(
                    PsMenuItem("Profile", Icons.Filled.Person) {
                        profileMenu = false
                        vm.navigate(Screen.EditProfile(profile.id))
                    },
                    PsMenuItem("Play Stats", Icons.Filled.BarChart, trailing = formatPlayTime(profile.games.sumOf { it.playTimeMs })) {
                        profileMenu = false
                        statsOpen = true
                    },
                    PsMenuItem("Switch User", Icons.Filled.SwitchAccount) { vm.switchUser() },
                    PsMenuItem("Log Out", Icons.AutoMirrored.Filled.Logout) { vm.logOut() },
                ),
                onDismiss = close,
                alignment = Alignment.TopEnd,
                offsetX = (-150).u,
                offsetY = 118.u,
                width = 420,
            )
        }

        if (statsOpen) {
            PlayStatsDialog(profile) {
                statsOpen = false
                refocus(avatarFocus)
            }
        }

        confirmRemove?.let { game ->
            PsDialog(
                title = "Remove ${game.name}?",
                message = if (isInstalled(game)) {
                    "It will be removed from ${profile.name}'s library. The app stays installed on your device."
                } else {
                    "This app is no longer installed on your device."
                },
                confirmLabel = "Remove",
                destructive = true,
                onConfirm = {
                    confirmRemove = null
                    selectedKey = neighbourOf(game.id)
                    vm.removeGame(game)
                    refocus(requester(selectedKey))
                },
                onDismiss = {
                    confirmRemove = null
                    refocus(requester(selected.key))
                },
            )
        }
    }
}

@Composable
private fun GameRow(
    items: List<RowItem>,
    selectedKey: String,
    tab: Category,
    isInstalled: (GameEntry) -> Boolean,
    requester: (String) -> FocusRequester,
    downTarget: FocusRequester,
    upTarget: FocusRequester,
    onSelect: (String) -> Unit,
    onActivate: (RowItem) -> Unit,
    onOptions: (RowItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Like the PS5: the selected game sits in the first slot and the row slides under it.
    // Tiles before the selected one are all small, so its scroll offset is index × (tile + gap).
    val rowScroll = rememberScrollState()
    val step = with(LocalDensity.current) { (106.u + 12.u).toPx() }
    val selectedIndex = items.indexOfFirst { it.key == selectedKey }.coerceAtLeast(0)
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(selectedIndex, step) {
        val target = (selectedIndex * step).roundToInt()
        if (placed) {
            rowScroll.animateScrollTo(target, spring(dampingRatio = 0.9f, stiffness = Spring.StiffnessMediumLow))
        } else {
            rowScroll.scrollTo(target)
            placed = true
        }
    }
    Row(
        modifier
            .fillMaxWidth()
            .horizontalScroll(rowScroll)
            // Room after the last tile so it too can slide into the first slot.
            .padding(start = 183.u, end = 1920.u),
        horizontalArrangement = Arrangement.spacedBy(12.u),
        verticalAlignment = Alignment.Top,
    ) {
        items.forEachIndexed { index, item ->
            key(item.key) {
                val label = when (item) {
                    is RowItem.Game -> item.entry.name
                    RowItem.Add -> if (tab == Category.GAME) "Add Game" else "Add App"
                    RowItem.Library -> if (tab == Category.GAME) "Game Library" else "App Library"
                }
                RowTile(
                    item = item,
                    label = label,
                    selected = item.key == selectedKey,
                    installed = item !is RowItem.Game || isInstalled(item.entry),
                    requester = requester(item.key),
                    downTarget = downTarget,
                    upTarget = upTarget,
                    onFocused = { onSelect(item.key) },
                    onClick = { if (item.key == selectedKey) onActivate(item) else onSelect(item.key) },
                    onOptions = { onOptions(item) },
                    isFirst = index == 0,
                    isLast = index == items.lastIndex,
                    index = index,
                    passed = index < selectedIndex,
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun RowTile(
    item: RowItem,
    label: String,
    selected: Boolean,
    installed: Boolean,
    requester: FocusRequester,
    downTarget: FocusRequester,
    upTarget: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onOptions: () -> Unit,
    isFirst: Boolean,
    isLast: Boolean,
    index: Int,
    passed: Boolean,
) {
    // Games before the selected one slide out to the left and fade, as on the PS5.
    val shown by animateFloatAsState(if (passed) 0f else 1f, tween(220), label = "passed")
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val size by animateDpAsState(
        if (selected) 180.u else 106.u,
        spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "tileSize",
    )
    val ring by animateFocus(focused)
    val labelAlpha by animateFloatAsState(
        if (selected) 1f else 0f,
        if (selected) tween(220, delayMillis = 60) else tween(90),
        label = "name",
    )
    Row(
        Modifier
            .graphicsLayer { alpha = shown }
            .focusRequester(requester)
            .focusProperties {
                down = downTarget
                up = upTarget
                // The row stops at its ends like on PS5 instead of jumping to the top bar.
                if (isFirst) left = FocusRequester.Cancel
                if (isLast) right = FocusRequester.Cancel
            }
            .onFocusChanged { if (it.isFocused) onFocused() }
            .focusSound()
            .onKeysDown(OptionsKeys) { onOptions() }
            .combinedClickable(
                interactionSource = src,
                indication = null,
                onLongClick = onOptions,
                onClick = {
                    UiSounds.select()
                    onClick()
                },
            ),
        verticalAlignment = Alignment.Bottom,
    ) {
        val shape = RoundedCornerShape(if (selected) 20.u else 14.u)
        Box(
            Modifier
                .size(size)
                .focusRing(ring, shape, 3.u, 12.u)
                .clip(shape),
            contentAlignment = Alignment.Center,
        ) {
            when (item) {
                is RowItem.Game -> ArtImage(item.entry.packageName, item.entry.iconPath, Modifier.fillMaxSize(), dim = !installed)
                RowItem.Add -> SpecialTile(Icons.Filled.Add)
                RowItem.Library -> SpecialTile(Icons.Filled.Apps)
            }
        }
        // The name hangs off the tile's lower right, below the smaller tiles that follow, and takes
        // no room in the row: the next game sits right after the focused one however long the name is.
        Box(Modifier.width(0.dp)) {
            if (labelAlpha > 0f) {
                Text(
                    label,
                    style = psStyle(26),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .graphicsLayer { alpha = labelAlpha }
                        .padding(start = 22.u, bottom = 4.u)
                        .widthIn(max = 460.u),
                )
            }
        }
    }
}

@Composable
private fun SpecialTile(icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF3A3E4A), Color(0xFF23262F)))),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.fillMaxSize(0.46f))
    }
}

@Composable
private fun HeroInfo(
    item: RowItem,
    tab: Category,
    profile: Profile,
    isInstalled: Boolean,
    linkModifier: Modifier,
    onCustomize: () -> Unit,
) {
    Column(Modifier.width(1100.u)) {
        when (item) {
            is RowItem.Game -> {
                val g = item.entry
                PsChip(
                    when {
                        !isInstalled -> "Not Installed"
                        g.category == Category.GAME -> "Game"
                        else -> "Media"
                    }
                )
                Spacer(Modifier.height(20.u))
                Text(g.name, style = psStyle(64, FontWeight.Light), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(12.u))
                Text(
                    g.description.ifBlank {
                        when {
                            !isInstalled -> "This app is no longer installed on this device."
                            g.launchCount == 0 -> "Ready to play. Press Play Game to launch it."
                            else -> "Last played ${formatAgo(g.lastPlayedAt).lowercase()}  ·  ${formatPlayTime(g.playTimeMs)} played"
                        }
                    },
                    style = psStyle(28, color = Color.White.copy(alpha = 0.86f)),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 940.u),
                )
                Spacer(Modifier.height(24.u))
                TextLink("Customize", onCustomize, linkModifier)
            }
            RowItem.Add -> {
                PsChip("HRSLauncher")
                Spacer(Modifier.height(20.u))
                Text(if (tab == Category.GAME) "Add a Game" else "Add an App", style = psStyle(64, FontWeight.Light))
                Spacer(Modifier.height(12.u))
                Text(
                    "Pick apps installed on this device or browse for an APK file. " +
                        "Then give it your own name, icon and background.",
                    style = psStyle(28, color = Color.White.copy(alpha = 0.86f)),
                    maxLines = 2,
                    modifier = Modifier.widthIn(max = 940.u),
                )
            }
            RowItem.Library -> {
                val count = profile.games.count { it.category == tab }
                PsChip(profile.name)
                Spacer(Modifier.height(20.u))
                Text(if (tab == Category.GAME) "Game Library" else "App Library", style = psStyle(64, FontWeight.Light))
                Spacer(Modifier.height(12.u))
                Text(
                    when (count) {
                        0 -> "Nothing here yet."
                        1 -> "1 item in your collection."
                        else -> "$count items in your collection."
                    },
                    style = psStyle(28, color = Color.White.copy(alpha = 0.86f)),
                )
            }
        }
    }
}

/** Figma "Learn more" style link. */
@Composable
private fun TextLink(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(6.u)
    Box(
        modifier
            .clip(shape)
            .background(if (focused) Color.White.copy(alpha = 0.16f) else Color.Transparent)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                onClick()
            }
            .padding(horizontal = 6.u, vertical = 4.u)
    ) {
        Text(text, style = psStyle(28, FontWeight.SemiBold))
    }
}

/** Right-hand card (Figma add-on/trophy card) with this game's play stats. */
@Composable
private fun StatsCard(game: GameEntry, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.u)
    Column(
        modifier
            .width(372.u)
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.55f))
    ) {
        ArtImage(game.packageName, game.iconPath, Modifier.fillMaxWidth().aspectRatio(1f))
        Column(Modifier.padding(horizontal = 26.u, vertical = 22.u)) {
            Row {
                Stat("Play time", formatPlayTime(game.playTimeMs), Modifier.weight(1f))
                Stat("Launches", game.launchCount.toString(), Modifier.weight(1f))
            }
            Spacer(Modifier.height(16.u))
            Stat("Last played", formatAgo(game.lastPlayedAt))
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = psStyle(19, color = Ps.TextDim))
        Text(value, style = psStyle(30, FontWeight.Medium), maxLines = 1)
    }
}

/** PS5 launch: the tile pops forward and the screen fades to black. */
@Composable
private fun LaunchOverlay(game: GameEntry) {
    HoldInput()
    val fade = remember { Animatable(0f) }
    val pop = remember { Animatable(0.85f) }
    LaunchedEffect(game.id) {
        launch { pop.animateTo(1.12f, tween(420)) }
        fade.animateTo(1f, tween(420))
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = fade.value))
            .absorbTaps(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ArtImage(
                game.packageName,
                game.iconPath,
                Modifier
                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                    .size(260.u)
                    .clip(RoundedCornerShape(24.u)),
            )
            Spacer(Modifier.height(36.u))
            Text(game.name, style = psStyle(40, FontWeight.Light), modifier = Modifier.alpha(fade.value))
        }
    }
}

@Composable
private fun PlayStatsDialog(profile: Profile, onDismiss: () -> Unit) {
    val top = remember(profile.games) { profile.games.filter { it.playTimeMs > 0 }.sortedByDescending { it.playTimeMs }.take(5) }
    PsDialog(
        title = "${profile.name}'s Play Stats",
        message = "${profile.games.size} in library  ·  ${formatPlayTime(profile.games.sumOf { it.playTimeMs })} played  ·  " +
            "${profile.games.sumOf { it.launchCount }} launches",
        confirmLabel = "Close",
        onConfirm = onDismiss,
        onDismiss = onDismiss,
        dismissLabel = null,
        extra = {
            Spacer(Modifier.height(26.u))
            if (top.isEmpty()) {
                Text("Nothing played yet.", style = psStyle(24, color = Ps.TextDim))
            }
            top.forEach { g ->
                Row(Modifier.padding(vertical = 8.u), verticalAlignment = Alignment.CenterVertically) {
                    ArtImage(g.packageName, g.iconPath, Modifier.size(64.u).clip(RoundedCornerShape(10.u)))
                    Spacer(Modifier.width(20.u))
                    Text(g.name, style = psStyle(26), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatPlayTime(g.playTimeMs), style = psStyle(24, color = Ps.TextDim))
                }
            }
        },
    )
}
