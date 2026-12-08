package com.hrslauncher.ui.nintendo

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hrslauncher.data.LauncherData
import com.hrslauncher.data.Profile
import com.hrslauncher.input.PadButton
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.Screen
import com.hrslauncher.ui.components.Avatar
import com.hrslauncher.ui.components.ControllerHints
import com.hrslauncher.ui.components.FocusFallbackTarget
import com.hrslauncher.ui.components.Hint
import com.hrslauncher.ui.components.OptionsKeys
import com.hrslauncher.ui.components.PsDialog
import com.hrslauncher.ui.components.PsMenu
import com.hrslauncher.ui.components.PsMenuItem
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.TemplateBackground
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

/** Nintendo-style "Who's playing?" user picker: large round icons, Add User at the end. */
@Composable
fun NintendoProfileSelect(vm: LauncherViewModel, data: LauncherData) {
    val profiles = data.profiles
    val keys = profiles.map { it.id } + ADD_KEY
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
    val scope = rememberCoroutineScope()
    val rowScroll = rememberScrollState()
    val slotPx = with(LocalDensity.current) { 320.u.toPx() }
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
    RequestInitialFocus(requester(initialKey))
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
        TemplateBackground()
        StatusCluster(data.settings.use24h, Modifier.align(Alignment.TopEnd).padding(top = 50.u, end = 70.u))
        Column(Modifier.align(Alignment.TopCenter).padding(top = 170.u), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (profiles.isEmpty()) "Welcome!" else "Who's playing?", style = psStyle(56, FontWeight.Bold))
            Spacer(Modifier.height(16.u))
            Text(
                if (profiles.isEmpty()) "Add a user to get started." else "Select a user.",
                style = psStyle(28, color = Ps.TextDim),
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 420.u)) {
            val slot = 320.u
            val side = ((maxWidth - slot) / 2).coerceAtLeast(0.dp)
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rowScroll)
                    .padding(horizontal = side)
            ) {
                keys.forEach { k ->
                    key(k) {
                        val profile = profiles.find { it.id == k }
                        UserSlot(
                            profile = profile,
                            current = focusedKey == k,
                            requester = requester(k),
                            isFirst = k == keys.first(),
                            isLast = k == keys.last(),
                            onFocused = {
                                focusedKey = k
                                centerOn(k)
                            },
                            onClick = { if (profile == null) vm.navigate(Screen.EditProfile(null)) else vm.selectProfile(profile.id) },
                            onOptions = { if (profile != null) optionsFor = profile },
                            modifier = Modifier.width(slot),
                        )
                    }
                }
            }
        }
        ControllerHints(
            listOfNotNull(
                if (profiles.isEmpty()) Hint(PadButton.NORTH, "Restore Backup") { restoreBackup() } else Hint(PadButton.OPTIONS, "Options"),
                if (vm.switchedFrom != null) Hint(PadButton.BACK, "Back") { vm.cancelSwitchUser() } else null,
                Hint(PadButton.CONFIRM, "OK"),
            ),
            Modifier.align(Alignment.BottomEnd).padding(end = 70.u, bottom = 50.u),
        )

        optionsFor?.let { p ->
            PsMenu(
                title = p.name,
                items = listOf(
                    PsMenuItem("Edit User", Icons.Filled.Edit) {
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
                offsetX = 330.u,
                offsetY = 120.u,
            )
        }
        confirmDelete?.let { p ->
            PsDialog(
                title = "Delete ${p.name}?",
                message = "This removes the user, their icon and their whole game library from HRSLauncher. " +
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
private fun UserSlot(
    profile: Profile?,
    current: Boolean,
    requester: FocusRequester,
    isFirst: Boolean,
    isLast: Boolean,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    onOptions: () -> Unit,
    modifier: Modifier,
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val ring by animateFocus(focused || current)
    val diameter by animateDpAsState(
        if (current) 230.u else 196.u,
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "userSize",
    )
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
        Box(Modifier.size(260.u), contentAlignment = Alignment.Center) {
            if (profile == null) {
                Box(
                    Modifier
                        .size(diameter)
                        .focusRing(ring, CircleShape, 4.u, 10.u)
                        .clip(CircleShape)
                        .background(Ps.Text.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Filled.Add, "Add User", tint = Ps.Text, modifier = Modifier.size(80.u))
                }
            } else {
                Avatar(profile, diameter, Modifier.focusRing(ring, CircleShape, 4.u, 10.u))
            }
        }
        Spacer(Modifier.height(20.u))
        Text(
            profile?.name ?: "Add User",
            style = psStyle(30, if (current) FontWeight.Bold else FontWeight.Medium, if (current) Ps.Accent else Ps.Text),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
