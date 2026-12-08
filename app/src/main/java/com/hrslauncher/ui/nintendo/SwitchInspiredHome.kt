@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)

package com.hrslauncher.ui.nintendo

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PowerSettingsNew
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
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hrslauncher.data.Category
import com.hrslauncher.data.GameEntry
import com.hrslauncher.data.LauncherData
import com.hrslauncher.data.Profile
import com.hrslauncher.input.PadButton
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.Screen
import com.hrslauncher.ui.components.Avatar
import com.hrslauncher.ui.components.ControllerHints
import com.hrslauncher.ui.components.GameBackdrop
import com.hrslauncher.ui.components.Hint
import com.hrslauncher.ui.components.OptionsKeys
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.TemplateBackground
import com.hrslauncher.ui.components.UiSounds
import com.hrslauncher.ui.components.animateFocus
import com.hrslauncher.ui.components.focusRing
import com.hrslauncher.ui.components.focusSound
import com.hrslauncher.ui.components.formatAgo
import com.hrslauncher.ui.components.formatPlayTime
import com.hrslauncher.ui.components.onKeysDown
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.components.safeRequest
import com.hrslauncher.ui.theme.LocalPalette
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.hrslauncher.ui.components.FocusFallbackTarget
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import com.hrslauncher.ui.components.rememberScreenFocusKey

private sealed interface Card {
    val key: String

    data class Game(val entry: GameEntry) : Card {
        override val key: String get() = entry.id
    }

    data object Media : Card {
        override val key = "__media"
    }

    data object Add : Card {
        override val key = "__add"
    }

    data object All : Card {
        override val key = "__all"
    }
}

private data class SideItem(val key: String, val label: String, val icon: ImageVector, val tint: Color, val action: () -> Unit)

private const val SIDE_TOP = 250
private const val SIDE_PITCH = 92
private const val SIDE_SIZE = 66

/**
 * "Nintendo Switch Inspired UI" home (Figma community file 1125344754941134608): a dark home with a
 * round-icon side menu on the left, the focused game's title on top and a row of portrait
 * box-art cards that grow when selected.
 */
@Composable
fun SwitchInspiredHome(vm: LauncherViewModel, data: LauncherData) {
    val profile = vm.activeProfile(data)
    if (profile == null) {
        LaunchedEffect(Unit) { if (vm.current == Screen.Home) vm.switchUser() }
        return
    }
    val scope = rememberCoroutineScope()
    val games = remember(profile.games) { profile.gamesIn(Category.GAME) }
    val cards: List<Card> = remember(games) { games.take(MAX_HOME_TITLES).map { Card.Game(it) } + Card.Media + Card.Add + Card.All }
    val apps by vm.apps.collectAsStateWithLifecycle()
    val installed = remember(apps) { apps.map { it.packageName }.toSet() }
    fun isInstalled(g: GameEntry) = !vm.appsLoaded || g.packageName in installed

    var selectedKey by remember { mutableStateOf(vm.homeSelection[Category.GAME] ?: cards.first().key) }
    val selected = cards.firstOrNull { it.key == selectedKey } ?: cards.first()
    LaunchedEffect(selected.key) { vm.homeSelection[Category.GAME] = selected.key }

    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }
    // Where the cursor was (side menu or card). Kept while another screen is open on top, so Back
    // from System Settings returns to that icon; menus, dialogs and the Control Center return here too.
    var lastFocus by rememberScreenFocusKey()
    RequestInitialFocus { listOfNotNull(lastFocus?.let { requester(it) }, requester(selected.key)) }

    val state = remember { NintendoHomeState() }
    var sideFocus by remember { mutableStateOf<String?>(null) }

    // Reads the current state when it runs, not what was selected when it was scheduled.
    fun refocus() {
        scope.launch {
            delay(40)
            if (lastFocus?.let { requester(it).safeRequest() } != true) requester(selectedKey).safeRequest()
        }
    }

    // When a game leaves the row, its neighbour takes the cursor once the row has updated.
    var pendingFocus by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingFocus, cards) {
        val key = pendingFocus ?: return@LaunchedEffect
        delay(40)
        requester(key).safeRequest()
        pendingFocus = null
    }
    fun leaveRow(id: String) {
        val i = cards.indexOfFirst { it.key == id }
        val next = (cards.getOrNull(i + 1) ?: cards.getOrNull(i - 1) ?: cards.first()).key
        selectedKey = next
        lastFocus = next
        pendingFocus = next
    }

    fun activate(card: Card) {
        when (card) {
            is Card.Game -> state.play(vm, card.entry, isInstalled(card.entry))
            Card.Media -> vm.navigate(Screen.Library(Category.MEDIA))
            Card.Add -> vm.navigate(Screen.AddGame(Category.GAME))
            Card.All -> vm.navigate(Screen.Library(Category.GAME))
        }
    }

    val side = listOf(
        SideItem("side:all", "All Software", Icons.Filled.Apps, Color(0xFFE8504A)) { vm.navigate(Screen.Library(Category.GAME)) },
        SideItem("side:add", "Add Software", Icons.Filled.ShoppingBag, Color(0xFFF2B630)) { vm.navigate(Screen.AddGame(Category.GAME)) },
        SideItem("side:search", "Search", Icons.Filled.Search, Color(0xFF3C8DF0)) { vm.navigate(Screen.Search) },
        SideItem("side:pads", "Controllers", Icons.Filled.SportsEsports, Ps.Text) { vm.navigate(Screen.Controller) },
        SideItem("side:settings", "System Settings", Icons.Filled.Settings, Ps.Text) { vm.navigate(Screen.Settings) },
        SideItem("side:power", "Power", Icons.Filled.PowerSettingsNew, Ps.Text) { vm.toggleControlCenter() },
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
        Crossfade(targetState = selected.key, animationSpec = tween(450), label = "inspiredHero") { key ->
            when (val card = cards.firstOrNull { it.key == key }) {
                is Card.Game -> GameBackdrop(card.entry)
                else -> TemplateBackground()
            }
        }
        // Lets the game's colors through in the middle; darker at the top and bottom for the text.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.6f),
                    0.35f to Color.Black.copy(alpha = 0.3f),
                    0.75f to Color.Black.copy(alpha = 0.32f),
                    1f to Color.Black.copy(alpha = 0.66f),
                )
            )
        )
        // Side menu strip, full height on any aspect ratio.
        Box(
            Modifier
                .width(118.u)
                .fillMaxHeight()
                .background(Color.Black.copy(alpha = 0.32f))
        )

        // 1920x1080 design stage.
        Box(Modifier.fillMaxWidth().height(1080.u).align(Alignment.Center)) {
            // Side menu.
            SideAvatar(
                profile = profile,
                modifier = Modifier
                    .offset(x = 22.u, y = 52.u)
                    .focusRequester(requester("side:avatar"))
                    .focusProperties { right = requester(selected.key) }
                    .onFocusChanged {
                        if (it.isFocused) {
                            sideFocus = "side:avatar"
                            lastFocus = "side:avatar"
                        } else if (sideFocus == "side:avatar") {
                            sideFocus = null
                        }
                    },
                onClick = { state.profileMenu = true },
            )
            side.forEachIndexed { i, item ->
                RoundIcon(
                    icon = item.icon,
                    label = item.label,
                    tint = item.tint,
                    size = SIDE_SIZE,
                    modifier = Modifier
                        .offset(x = ((118 - SIDE_SIZE) / 2).u, y = (SIDE_TOP + i * SIDE_PITCH).u)
                        .focusRequester(requester(item.key))
                        .focusProperties {
                            right = requester(selected.key)
                            if (i == side.lastIndex) down = FocusRequester.Cancel
                        },
                    onFocusChange = { f ->
                        if (f) {
                            sideFocus = item.key
                            lastFocus = item.key
                        } else if (sideFocus == item.key) {
                            sideFocus = null
                        }
                    },
                    onClick = item.action,
                )
            }
            // Label of the focused side item.
            val labelIndex = side.indexOfFirst { it.key == sideFocus }
            val label = if (sideFocus == "side:avatar") profile.name else side.getOrNull(labelIndex)?.label
            if (label != null) {
                val y = if (labelIndex < 0) 52 + 37 - 28 else SIDE_TOP + labelIndex * SIDE_PITCH + SIDE_SIZE / 2 - 28
                SideTooltip(label, Modifier.offset(x = 124.u, y = y.u).zIndex(1f))
            }

            StatusCluster(data.settings.use24h, Modifier.align(Alignment.TopEnd).padding(top = 56.u, end = 70.u))

            // Title and info of the selected card.
            AnimatedContent(
                targetState = selected.key,
                transitionSpec = { fadeIn(tween(260, delayMillis = 60)) togetherWith fadeOut(tween(120)) },
                label = "inspiredInfo",
                modifier = Modifier
                    .padding(start = 118.u, top = 150.u)
                    .fillMaxWidth(),
            ) { key ->
                val card = cards.firstOrNull { it.key == key } ?: return@AnimatedContent
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        cardTitle(card),
                        style = psStyle(64, FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 1500.u),
                    )
                    Spacer(Modifier.height(34.u))
                    Text(
                        cardInfo(card, profile.games.count { it.category == Category.MEDIA }, games.size, ::isInstalled),
                        style = psStyle(28, color = Ps.TextDim),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Box-art row, centred on y = 651.
            val rowScroll = rememberScrollState()
            Row(
                Modifier
                    // The row scrolls in the area right of the side menu.
                    .padding(start = 118.u, top = 361.u)
                    .height(580.u)
                    .fillMaxWidth()
                    .horizontalScroll(rowScroll)
                    .padding(start = 37.u, end = 420.u),
                horizontalArrangement = Arrangement.spacedBy(30.u),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                cards.forEachIndexed { index, card ->
                    key(card.key) {
                        CardTile(
                            card = card,
                            detail = cardInfo(card, profile.games.count { it.category == Category.MEDIA }, games.size, ::isInstalled),
                            index = index,
                            selected = card.key == selected.key,
                            installed = card !is Card.Game || isInstalled(card.entry),
                            requester = requester(card.key),
                            upTarget = requester("side:avatar"),
                            leftTarget = if (index == 0) requester("side:all") else null,
                            isLast = index == cards.lastIndex,
                            onFocused = {
                                selectedKey = card.key
                                lastFocus = card.key
                            },
                            onClick = {
                                if (card.key == selected.key) {
                                    activate(card)
                                } else {
                                    // A tap selects without focusing; the next controller press continues from here.
                                    selectedKey = card.key
                                    lastFocus = card.key
                                }
                            },
                            onOptions = { if (card is Card.Game) state.menuFor = card.entry },
                        )
                    }
                }
            }

            ControllerHints(
                listOf(
                    Hint(PadButton.WEST, "Change User"),
                    Hint(PadButton.NORTH, "Search") { vm.navigate(Screen.Search) },
                    Hint(PadButton.OPTIONS, "Options"),
                    Hint(PadButton.CONFIRM, "Start"),
                ),
                Modifier.align(Alignment.BottomEnd).padding(end = 70.u, bottom = 44.u),
            )
            ControllerIndicator(Modifier.align(Alignment.BottomStart).padding(start = 150.u, bottom = 40.u))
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
            gameMenuOffset = 560.u to 330.u + stageTop,
            profileMenuAlignment = Alignment.TopStart,
            profileMenuOffset = 132.u to 40.u + stageTop,
        )
    }
}

private fun cardTitle(card: Card): String = when (card) {
    is Card.Game -> card.entry.name
    Card.Media -> "Media"
    Card.Add -> "Add Software"
    Card.All -> "All Software"
}

private fun cardInfo(card: Card, mediaCount: Int, gameCount: Int, isInstalled: (GameEntry) -> Boolean): String = when (card) {
    is Card.Game -> {
        val g = card.entry
        when {
            !isInstalled(g) -> "Not installed on this device"
            g.launchCount == 0 -> "Not played yet"
            else -> "Played for ${formatPlayTime(g.playTimeMs)}  ·  Last played ${formatAgo(g.lastPlayedAt).lowercase()}"
        }
    }
    Card.Media -> if (mediaCount == 1) "1 app" else "$mediaCount apps"
    Card.Add -> "Add installed apps or an APK file"
    Card.All -> if (gameCount == 1) "1 title" else "$gameCount titles"
}

@Composable
private fun SideAvatar(profile: Profile, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val ring by animateFocus(focused)
    Avatar(
        profile,
        74.u,
        modifier
            .focusRing(ring, CircleShape, 3.u, 8.u)
            .focusSound()
            .nintendoClickable(src, onClick),
    )
}

@Composable
private fun CardTile(
    card: Card,
    detail: String,
    index: Int,
    selected: Boolean,
    installed: Boolean,
    requester: FocusRequester,
    upTarget: FocusRequester,
    leftTarget: FocusRequester?,
    isLast: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onOptions: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val ring by animateFocus(focused)
    val spec = spring<Dp>(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
    val w by animateDpAsState(if (selected) 374.u else 336.u, spec, label = "cardW")
    val h by animateDpAsState(if (selected) 551.u else 502.u, spec, label = "cardH")
    val bring = remember { BringIntoViewRequester() }
    // Keep some room around the selected item instead of parking it on the screen edge.
    val keepVisible = with(LocalDensity.current) { Rect(-60.u.toPx(), 0f, (374 + 160).u.toPx(), 551.u.toPx()) }
    // Also when it changes place (a game just played jumps to the front of the row).
    LaunchedEffect(selected, index) {
        if (selected) {
            delay(260)
            bring.bringIntoView(keepVisible)
        }
    }
    val shape = RoundedCornerShape(16.u)
    Box(
        Modifier
            .bringIntoViewRequester(bring)
            .size(w, h)
            .focusRequester(requester)
            .focusProperties {
                up = upTarget
                down = FocusRequester.Cancel
                if (leftTarget != null) left = leftTarget
                if (isLast) right = FocusRequester.Cancel
            }
            .onFocusChanged { if (it.isFocused) onFocused() }
            .focusSound()
            .onKeysDown(OptionsKeys) { onOptions() }
            .focusRing(ring, shape, 5.u, 14.u)
            .clip(shape)
            .nintendoClickable(src, onClick, onOptions),
    ) {
        when (card) {
            is Card.Game -> BoxArt(card.entry, dim = !installed, modifier = Modifier.fillMaxSize())
            Card.Media -> SpecialCard(Icons.Filled.Folder, "Media", detail, Color(0xFF2EA43A), folder = true)
            Card.Add -> SpecialCard(Icons.Filled.Add, "Add Software", null, Color(0xFFF2B630))
            Card.All -> SpecialCard(Icons.Filled.Apps, "All Software", detail, Color(0xFFE8504A))
        }
    }
}

@Composable
private fun SpecialCard(icon: ImageVector, label: String, detail: String?, tint: Color, folder: Boolean = false) {
    // Frosted glass over the background, like the design's "collection" folder; folders get a tab.
    val glass = Color.White.copy(alpha = 0.13f)
    val edge = Color.White.copy(alpha = 0.2f)
    val bodyShape = RoundedCornerShape(16.u)
    Box(Modifier.fillMaxSize()) {
        if (folder) {
            Box(
                Modifier
                    .padding(start = 22.u)
                    .size(150.u, 32.u)
                    .clip(RoundedCornerShape(topStart = 14.u, topEnd = 14.u))
                    .background(glass)
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = if (folder) 30.u else 0.u)
                .clip(bodyShape)
                .background(glass)
                .border(1.u, edge, bodyShape)
        )
        Box(
            Modifier
                .align(Alignment.Center)
                .padding(bottom = 60.u)
                .size(140.u)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(78.u))
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 22.u, vertical = 20.u)
        ) {
            Text(label, style = psStyle(30, FontWeight.Bold))
            if (detail != null) Text(detail, style = psStyle(22, color = Ps.Text.copy(alpha = 0.72f)))
        }
    }
}

/** Label of the focused side-menu item: a speech-bubble tooltip pointing at it. */
@Composable
private fun SideTooltip(text: String, modifier: Modifier) {
    val bg = LocalPalette.current.panelTop
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(12.u, 22.u)) {
            drawPath(
                Path().apply {
                    moveTo(size.width, 0f)
                    lineTo(0f, size.height / 2)
                    lineTo(size.width, size.height)
                    close()
                },
                bg,
            )
        }
        Box(
            Modifier
                .height(56.u)
                .shadow(6.u, RoundedCornerShape(50))
                .clip(RoundedCornerShape(50))
                .background(bg)
                .padding(horizontal = 24.u),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, style = psStyle(24, FontWeight.SemiBold))
        }
    }
}
