@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.hrslauncher.ui.library

import com.hrslauncher.ui.components.specialTileBrush
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.hrslauncher.ui.components.OptionsKeys
import com.hrslauncher.ui.components.UiSounds
import com.hrslauncher.ui.components.animateFocus
import com.hrslauncher.ui.components.focusRing
import com.hrslauncher.ui.components.focusSound
import com.hrslauncher.ui.components.onKeysDown
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.theme.LocalTemplate
import com.hrslauncher.ui.theme.UiTemplate
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties

/**
 * Figma library header (82:1869): the previous home tile peeking at the left edge, then the
 * enlarged library tile with its label beside it.
 */
@Composable
fun LibraryHeader(prevIcon: ImageVector, icon: ImageVector, title: String, onPrevious: () -> Unit) {
    Row(
        Modifier.offset(x = (-118).u).padding(top = 16.u),
        verticalAlignment = Alignment.Bottom,
    ) {
        // The tile to the left leads back to the home row (select it, or tap it).
        val src = remember { MutableInteractionSource() }
        val focused by src.collectIsFocusedAsState()
        val ring by animateFocus(focused)
        val prevShape = RoundedCornerShape(14.u)
        Box(
            Modifier
                .padding(bottom = 74.u)
                .size(106.u)
                .focusRing(ring, prevShape, 3.u, 10.u)
                .alpha(if (focused) 1f else 0.75f)
                .clip(prevShape)
                .background(specialTileBrush())
                // Alone on its row: left/right must not fall through to the sort button or the grid.
                .focusProperties {
                    left = FocusRequester.Cancel
                    right = FocusRequester.Cancel
                }
                .focusSound()
                .clickable(interactionSource = src, indication = null) {
                    UiSounds.back()
                    onPrevious()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(prevIcon, "Home", tint = Ps.Text, modifier = Modifier.size(48.u))
        }
        Spacer(Modifier.width(12.u))
        val shape = RoundedCornerShape(20.u)
        Box(
            Modifier
                .size(180.u)
                .clip(shape)
                .background(specialTileBrush()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = Ps.Text, modifier = Modifier.size(84.u))
        }
        Text(title, style = psStyle(26), modifier = Modifier.padding(start = 22.u, bottom = 4.u))
    }
}

/** "Console storage: 20 ........ Sort by: Name (A - Z)" row. */
@Composable
fun CountsRow(left: String, right: String, onRight: () -> Unit) {
    Row(
        // The PS5 header leaves room above; the Nintendo header sits right on top.
        Modifier.fillMaxWidth().padding(top = if (LocalTemplate.current == UiTemplate.PS5) 150.u else 10.u, bottom = 6.u),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(left, style = psStyle(24), modifier = Modifier.weight(1f))
        val src = remember { MutableInteractionSource() }
        val focused by src.collectIsFocusedAsState()
        val shape = RoundedCornerShape(6.u)
        Box(
            Modifier
                .clip(shape)
                .background(if (focused) Ps.Text.copy(alpha = 0.16f) else Color.Transparent)
                // Alone on its row: left/right must not fall through to the header or the grid.
                .focusProperties {
                    this.left = FocusRequester.Cancel
                    this.right = FocusRequester.Cancel
                }
                .focusSound()
                .clickable(interactionSource = src, indication = null) {
                    UiSounds.select()
                    onRight()
                }
                .padding(horizontal = 10.u, vertical = 6.u)
        ) {
            Text(right, style = psStyle(24, if (focused) FontWeight.Medium else FontWeight.Normal))
        }
    }
}

/**
 * A square library tile with its name below. [overlay] draws badges on top of the art.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryTile(
    name: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onOptions: (() -> Unit)? = null,
    dimName: Boolean = false,
    art: @Composable BoxScope.() -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val ring by animateFocus(focused)
    val scale by animateFloatAsState(if (focused) 1.04f else 1f, label = "libScale")
    val shape = RoundedCornerShape(14.u)
    Column(
        modifier
            .focusSound()
            .then(if (onOptions != null) Modifier.onKeysDown(OptionsKeys) { onOptions() } else Modifier)
            .combinedClickable(
                interactionSource = src,
                indication = null,
                onLongClick = onOptions,
                onClick = {
                    UiSounds.select()
                    onClick()
                },
            )
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .focusRing(ring, shape, 3.u, 12.u)
                .clip(shape),
            content = art,
        )
        Text(
            name,
            style = psStyle(22, color = if (focused) Ps.Text else if (dimName) Ps.TextDim.copy(alpha = 0.6f) else Ps.TextDim),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 12.u, start = 2.u),
        )
    }
}

@Composable
fun SpecialArt(icon: ImageVector, caption: String? = null) {
    Box(
        Modifier
            .fillMaxSize()
            .background(specialTileBrush()),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = Ps.Text, modifier = Modifier.size(96.u))
            if (caption != null) {
                Spacer(Modifier.height(10.u))
                Text(caption, style = psStyle(24, FontWeight.Medium))
            }
        }
    }
}

enum class SortMode(val label: String) {
    NAME("Name (A - Z)"),
    RECENT("Recently Played"),
    ADDED("Recently Added"),
    PLAYTIME("Play Time");

    fun next(): SortMode = entries[(ordinal + 1) % entries.size]
}
