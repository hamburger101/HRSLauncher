package com.hrslauncher.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import com.hrslauncher.data.Category
import com.hrslauncher.data.Profile
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import androidx.compose.ui.focus.onFocusChanged

/**
 * Figma home top bar: "Games  Media" on the left (x≈86), then search, settings,
 * avatar with online dot and the clock on the right, centered at y≈59.
 */
@Composable
fun TopBar(
    profile: Profile,
    use24h: Boolean,
    tab: Category?,
    onTab: (Category) -> Unit,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onAvatar: () -> Unit,
    modifier: Modifier = Modifier,
    gamesRequester: FocusRequester = remember { FocusRequester() },
    mediaRequester: FocusRequester = remember { FocusRequester() },
    avatarRequester: FocusRequester = remember { FocusRequester() },
    searchRequester: FocusRequester = remember { FocusRequester() },
    settingsRequester: FocusRequester = remember { FocusRequester() },
    downTarget: FocusRequester? = null,
    /** Called with "games", "media", "search", "settings" or "avatar" when that button gets focus. */
    onItemFocused: (String) -> Unit = {},
) {
    val down = Modifier.focusProperties { if (downTarget != null) down = downTarget }
    fun item(name: String, requester: FocusRequester) =
        down.focusRequester(requester).onFocusChanged { if (it.isFocused) onItemFocused(name) }
    Row(
        modifier
            .fillMaxWidth()
            .height(118.u)
            .padding(start = 66.u, end = 69.u),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabLabel("Games", tab == Category.GAME, { onTab(Category.GAME) }, item("games", gamesRequester))
        Spacer(Modifier.width(8.u))
        TabLabel("Media", tab == Category.MEDIA, { onTab(Category.MEDIA) }, item("media", mediaRequester))
        Spacer(Modifier.weight(1f))
        TopIcon(Icons.Filled.Search, "Search", onSearch, item("search", searchRequester))
        Spacer(Modifier.width(18.u))
        TopIcon(Icons.Filled.Settings, "Settings", onSettings, item("settings", settingsRequester))
        Spacer(Modifier.width(18.u))
        AvatarButton(profile, onAvatar, item("avatar", avatarRequester))
        Spacer(Modifier.width(34.u))
        ClockText(use24h)
    }
}

@Composable
private fun TabLabel(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val shape = RoundedCornerShape(8.u)
    Box(
        modifier
            .clip(shape)
            .background(if (focused) Color.White.copy(alpha = 0.16f) else Color.Transparent)
            .then(if (focused) Modifier.border(2.u, Color.White, shape) else Modifier)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                onClick()
            }
            .padding(horizontal = 20.u, vertical = 8.u)
    ) {
        Text(
            text,
            style = psStyle(
                28,
                if (selected) FontWeight.SemiBold else FontWeight.Normal,
                if (selected) Color.White else Ps.TextDim,
            ),
        )
    }
}

@Composable
private fun TopIcon(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Box(
        modifier
            .size(64.u)
            .clip(CircleShape)
            .background(if (focused) Color.White else Color.Transparent)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = if (focused) Color.Black else Color.White, modifier = Modifier.size(34.u))
    }
}

@Composable
private fun AvatarButton(profile: Profile, onClick: () -> Unit, modifier: Modifier) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    Box(
        modifier
            .size(64.u)
            .clip(CircleShape)
            .then(if (focused) Modifier.border(3.u, Color.White, CircleShape) else Modifier)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Avatar(profile, 50.u)
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset((-4).u, (-4).u)
                .size(16.u)
                .clip(CircleShape)
                .background(Color.Black)
                .padding(2.u)
                .clip(CircleShape)
                .background(Ps.Online)
        )
    }
}
