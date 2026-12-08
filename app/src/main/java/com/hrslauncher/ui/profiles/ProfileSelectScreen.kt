package com.hrslauncher.ui.profiles

import com.hrslauncher.input.PadButton
import com.hrslauncher.ui.components.Hint
import com.hrslauncher.ui.components.PadGlyph
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hrslauncher.data.LauncherData
import com.hrslauncher.data.Profile
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.Screen
import com.hrslauncher.ui.components.Avatar
import com.hrslauncher.ui.components.ClockText
import com.hrslauncher.ui.components.ControllerHints
import com.hrslauncher.ui.components.FocusFallbackTarget
import com.hrslauncher.ui.components.OptionsKeys
import com.hrslauncher.ui.components.ProfileBackground
import com.hrslauncher.ui.components.PsDialog
import com.hrslauncher.ui.components.PsMenu
import com.hrslauncher.ui.components.PsMenuItem
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.UiSounds
import com.hrslauncher.ui.components.animateFocus
import com.hrslauncher.ui.components.focusRing
import com.hrslauncher.ui.components.focusSound
import com.hrslauncher.ui.components.onKeysDown
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.components.safeRequest
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.input.key.Key
import com.hrslauncher.ui.components.rememberRestorePicker

private const val ADD_KEY = "__add_user"

/**
 * Figma "Login page" (148:7202): Welcome Back / Who's using this controller?
 * Add User on the left, profiles to the right, the focused one centered and enlarged.
 */
@Composable
fun ProfileSelectScreen(vm: LauncherViewModel, data: LauncherData) {
    val profiles = data.profiles
    val keys = buildList {
        add(ADD_KEY)
        profiles.forEach { add(it.id) }
    }
    val initialKey = remember {
        listOf(vm.profileFocusId, data.lastProfileId, profiles.firstOrNull()?.id)
            .firstOrNull { id -> id != null && profiles.any { it.id == id } } ?: ADD_KEY
    }
    var focusedKey by remember { mutableStateOf(initialKey) }
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requester(key: String) = requesters.getOrPut(key) { FocusRequester() }
    var optionsFor by remember { mutableStateOf<Profile?>(null) }
    val restoreBackup = rememberRestorePicker(vm)
    var confirmDelete by remember { mutableStateOf<Profile?>(null) }
    val rowScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    // Every slot is the same width and the row is padded by half a screen, so slot i is
    // centered when the row is scrolled by i slot widths.
    val slotPx = with(LocalDensity.current) { 350.u.toPx() }
    fun centerOn(key: String, animate: Boolean = true) {
        val target = (keys.indexOf(key).coerceAtLeast(0) * slotPx).roundToInt()
        scope.launch { if (animate) rowScroll.animateScrollTo(target) else rowScroll.scrollTo(target) }
    }

    LaunchedEffect(Unit) {
        vm.profileFocusId = null
        centerOn(initialKey, animate = false)
    }
    // Restoring a backup fills this screen while it's open: the cursor goes to the restored user.
    LaunchedEffect(profiles) {
        val id = vm.profileFocusId?.takeIf { id -> profiles.any { it.id == id } } ?: return@LaunchedEffect
        vm.profileFocusId = null
        focusedKey = id
        delay(60)
        centerOn(id)
        requester(id).safeRequest()
    }
    RequestInitialFocus(requester(if (initialKey in keys) initialKey else keys.first()))
    FocusFallbackTarget(requester(if (focusedKey in keys) focusedKey else keys.first()))

    fun restoreFocus() {
        scope.launch {
            delay(30)
            requester(if (focusedKey in keys) focusedKey else keys.first()).safeRequest()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onKeysDown(listOf(Key.ButtonY)) { if (profiles.isEmpty()) restoreBackup() }
    ) {
        ProfileBackground()
        ClockText(
            data.settings.use24h,
            Modifier.align(Alignment.TopEnd).padding(top = 40.u, end = 69.u),
        )
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 172.u),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                if (profiles.isEmpty()) "Welcome to HRSLauncher" else "Welcome Back to HRSLauncher",
                style = psStyle(58, FontWeight.Light),
            )
            Spacer(Modifier.height(26.u))
            Text(
                if (profiles.isEmpty()) "Create a user to get started." else "Who's using this controller?",
                style = psStyle(28, color = Color.White.copy(alpha = 0.85f)),
            )
        }

        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 400.u)) {
            val slot = 350.u
            val side = ((maxWidth - slot) / 2).coerceAtLeast(0.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rowScroll)
                    .padding(horizontal = side)
            ) {
                keys.forEach { key -> key(key) {
                    val profile = profiles.find { it.id == key }
                    ProfileSlot(
                        profile = profile,
                        focusedKey = focusedKey,
                        slotKey = key,
                        requester = requester(key),
                        onFocused = {
                            focusedKey = key
                            centerOn(key)
                        },
                        onClick = {
                            if (profile == null) vm.navigate(Screen.EditProfile(null)) else vm.selectProfile(profile.id)
                        },
                        onOptions = { if (profile != null) optionsFor = profile },
                        isFirst = key == keys.first(),
                        isLast = key == keys.last(),
                        modifier = Modifier.width(slot),
                    )
                } }
            }
        }

        ControllerHints(
            listOfNotNull(
                Hint(PadButton.CONFIRM, "Select"),
                if (profiles.isEmpty()) Hint(PadButton.NORTH, "Restore Backup") { restoreBackup() } else Hint(PadButton.OPTIONS, "Options"),
                if (vm.switchedFrom != null) Hint(PadButton.BACK, "Back") { vm.cancelSwitchUser() } else null,
            ),
            Modifier.align(Alignment.BottomEnd).padding(end = 69.u, bottom = 44.u),
        )

        optionsFor?.let { p ->
            PsMenu(
                title = p.name,
                items = listOf(
                    PsMenuItem("Edit Profile", Icons.Filled.Edit) {
                        optionsFor = null
                        vm.navigate(Screen.EditProfile(p.id))
                    },
                    PsMenuItem("Delete User", Icons.Filled.Delete) {
                        optionsFor = null
                        confirmDelete = p
                    },
                ),
                onDismiss = {
                    optionsFor = null
                    restoreFocus()
                },
                alignment = Alignment.Center,
                offsetX = 360.u,
                offsetY = 60.u,
            )
        }
        confirmDelete?.let { p ->
            PsDialog(
                title = "Delete ${p.name}?",
                message = "This removes the user, their picture and their whole game library from HRSLauncher. " +
                    "Installed apps stay on the device.",
                confirmLabel = "Delete",
                destructive = true,
                onConfirm = {
                    confirmDelete = null
                    // The neighbouring user takes the cursor (Add User when it was the only one).
                    val i = keys.indexOf(p.id)
                    focusedKey = listOfNotNull(keys.getOrNull(i + 1), keys.getOrNull(i - 1))
                        .firstOrNull { it != ADD_KEY } ?: ADD_KEY
                    vm.deleteProfile(p.id)
                    restoreFocus()
                },
                onDismiss = {
                    confirmDelete = null
                    restoreFocus()
                },
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalComposeUiApi::class)
@Composable
private fun ProfileSlot(
    profile: Profile?,
    focusedKey: String,
    slotKey: String,
    requester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onOptions: () -> Unit,
    isFirst: Boolean,
    isLast: Boolean,
    modifier: Modifier,
) {
    val src = remember { MutableInteractionSource() }
    val hasFocus by src.collectIsFocusedAsState()
    val isCurrent = focusedKey == slotKey
    val big = if (profile == null) 230.u else 258.u
    val small = 190.u
    val diameter by animateDpAsState(
        if (isCurrent) big else small,
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "avatar",
    )
    val ring by animateFocus(hasFocus || isCurrent)

    Column(
        modifier
            .focusRequester(requester)
            .focusProperties {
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
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Controller "1" marker above the focused user.
        val markerAlpha by animateFloatAsState(if (isCurrent && profile != null) 1f else 0f, label = "marker")
        Box(Modifier.height(100.u).alpha(markerAlpha), contentAlignment = Alignment.BottomCenter) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("1", style = psStyle(16, FontWeight.Medium))
                Icon(Icons.Filled.SportsEsports, null, tint = Color.White, modifier = Modifier.size(44.u))
            }
        }
        Box(Modifier.size(276.u), contentAlignment = Alignment.Center) {
            if (profile == null) {
                Box(
                    Modifier
                        .size(diameter)
                        .focusRing(ring, CircleShape, 3.u, 12.u)
                        .clip(CircleShape)
                        .background(Color(0xFF3A3D46)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Add, "Add User", tint = Color.White, modifier = Modifier.size(70.u))
                }
            } else {
                Avatar(profile, diameter, Modifier.focusRing(ring, CircleShape, 4.u, 14.u))
            }
        }
        Spacer(Modifier.height(18.u))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                profile?.name ?: "Add User",
                style = psStyle(24, if (isCurrent) FontWeight.Medium else FontWeight.Normal),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.u))
        Box(Modifier.height(30.u)) {
            if (isCurrent && profile != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PadGlyph(PadButton.OPTIONS, 24.u)
                    Spacer(Modifier.width(6.u))
                    Text("Options", style = psStyle(17, color = Ps.TextDim))
                }
            }
        }
    }
}
