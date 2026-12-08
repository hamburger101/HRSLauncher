@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.hrslauncher.ui.customize

import com.hrslauncher.ui.theme.LocalPalette
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.hrslauncher.data.Category
import com.hrslauncher.data.ImageStore
import com.hrslauncher.data.InstalledApps
import com.hrslauncher.data.LauncherData
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.Screen
import com.hrslauncher.ui.components.ArtImage
import com.hrslauncher.ui.components.GameBackdrop
import com.hrslauncher.ui.components.PsDialog
import com.hrslauncher.ui.components.PsPillButton
import com.hrslauncher.ui.components.PsSegment
import com.hrslauncher.ui.components.PsTextField
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.focusRing
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.launch
import androidx.compose.ui.focus.focusProperties

/** Steam-style shortcut properties: rename, describe, custom icon and background, Games/Media. */
@Composable
fun CustomizeScreen(vm: LauncherViewModel, data: LauncherData, gameId: String) {
    val profile = vm.activeProfile(data)
    val game = profile?.games?.find { it.id == gameId }
    if (game == null) {
        // Only leave if we're still on top (not while animating out after Remove).
        LaunchedEffect(Unit) { if (vm.current == Screen.Customize(gameId)) vm.back() }
        return
    }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaultName = remember(game.packageName) { InstalledApps.label(ctx, game.packageName) ?: game.name }
    var name by rememberSaveable { mutableStateOf(game.name) }
    var description by rememberSaveable { mutableStateOf(game.description) }
    var iconPath by rememberSaveable { mutableStateOf(game.iconPath) }
    var bgPath by rememberSaveable { mutableStateOf(game.backgroundPath) }
    var category by rememberSaveable { mutableStateOf(game.category) }
    val imported = remember { mutableStateListOf<String>() }
    var confirmRemove by remember { mutableStateOf(false) }

    fun pick(square: Boolean, uri: Uri) {
        scope.launch {
            val path = if (square) ImageStore.importSquare(ctx, uri, 512, "icon") else ImageStore.importCover(ctx, uri, "bg")
            if (path == null) {
                vm.showToast("Couldn't use that picture.")
                return@launch
            }
            imported += path
            if (square) iconPath = path else bgPath = path
        }
    }

    val iconPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pick(true, uri)
    }
    val bgPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) pick(false, uri)
    }
    val imagesOnly = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    fun cancel() {
        imported.forEach(ImageStore::delete)
        vm.back()
    }

    fun save() {
        imported.filter { it != iconPath && it != bgPath }.forEach(ImageStore::delete)
        vm.updateGame(
            game.copy(
                name = name.trim().ifBlank { defaultName },
                description = description.trim(),
                iconPath = iconPath,
                backgroundPath = bgPath,
                category = category,
            )
        )
        vm.homeTab = category
        vm.homeSelection[category] = game.id
        vm.back()
    }

    BackHandler { cancel() }
    // Start on Save so the on-screen keyboard doesn't cover the page on arrival.
    val saveFocus = remember { FocusRequester() }
    RequestInitialFocus(saveFocus)
    val preview = game.copy(name = name.ifBlank { defaultName }, iconPath = iconPath, backgroundPath = bgPath)

    Box(Modifier.fillMaxSize()) {
        // Live preview of the hero behind everything, dimmed.
        GameBackdrop(preview)
        Box(Modifier.fillMaxSize().background(LocalPalette.current.background.copy(alpha = 0.8f)))

        Column(Modifier.padding(start = 86.u, top = 60.u)) {
            Text("Customize", style = psStyle(44, FontWeight.Light))
            Text(game.packageName, style = psStyle(20, color = Ps.TextDim))
        }

        Row(
            Modifier
                .fillMaxSize()
                .padding(start = 183.u, top = 210.u, end = 120.u, bottom = 40.u)
        ) {
            // Previews: home tile (focused look) and hero.
            Column(Modifier.width(640.u)) {
                Text("Preview", style = psStyle(22, color = Ps.TextDim))
                Spacer(Modifier.height(16.u))
                val heroShape = RoundedCornerShape(14.u)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(360.u)
                        .clip(heroShape)
                ) {
                    GameBackdrop(preview)
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent))
                        )
                    )
                    Column(Modifier.align(Alignment.BottomStart).padding(26.u)) {
                        val tileShape = RoundedCornerShape(12.u)
                        ArtImage(
                            game.packageName,
                            iconPath,
                            Modifier.size(110.u).focusRing(1f, tileShape, 2.u, 6.u).clip(tileShape),
                        )
                        Spacer(Modifier.height(16.u))
                        Text(preview.name, style = psStyle(34, FontWeight.Light, Color.White), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (description.isNotBlank()) {
                            Text(description, style = psStyle(18, color = Color.White.copy(alpha = 0.8f)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Spacer(Modifier.height(30.u))
                // Nothing above or below these in this column: up/down mustn't jump diagonally into
                // the fields (Right from Remove goes there).
                val buttonRow = Modifier.focusProperties {
                    up = FocusRequester.Cancel
                    down = FocusRequester.Cancel
                }
                Row {
                    PsPillButton(
                        "Save", ::save, buttonRow.focusProperties { left = FocusRequester.Cancel }.focusRequester(saveFocus),
                        strong = true, width = 200, height = 72, textSize = 26,
                    )
                    Spacer(Modifier.width(18.u))
                    PsPillButton("Cancel", ::cancel, buttonRow, width = 200, height = 72, textSize = 26)
                    Spacer(Modifier.width(18.u))
                    PsPillButton("Remove", { confirmRemove = true }, buttonRow, width = 200, height = 72, textSize = 26)
                }
            }
            Spacer(Modifier.width(80.u))
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                FieldLabel("Name")
                PsTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = defaultName,
                    title = "Name",
                    maxLength = 40,
                    modifier = Modifier.fillMaxWidth(),
                )
                FieldLabel("Description")
                PsTextField(
                    value = description,
                    onValueChange = { description = it },
                    placeholder = "Shown under the title on the home screen",
                    title = "Description",
                    maxLength = 160,
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth(),
                )
                FieldLabel("Icon")
                Row {
                    PsPillButton("Choose Image", { iconPicker.launch(imagesOnly) }, icon = Icons.Filled.Image, width = 300, height = 72, textSize = 26)
                    Spacer(Modifier.width(18.u))
                    PsPillButton("Use App Icon", { iconPath = null }, icon = Icons.Filled.Restore, width = 300, height = 72, textSize = 26)
                }
                FieldLabel("Background Art")
                Row {
                    PsPillButton("Choose Image", { bgPicker.launch(imagesOnly) }, icon = Icons.Filled.Wallpaper, width = 300, height = 72, textSize = 26)
                    Spacer(Modifier.width(18.u))
                    PsPillButton("Use Default", { bgPath = null }, icon = Icons.Filled.Restore, width = 300, height = 72, textSize = 26)
                }
                FieldLabel("Show In")
                Row {
                    PsSegment("Games", category == Category.GAME, { category = Category.GAME })
                    Spacer(Modifier.width(18.u))
                    PsSegment("Media", category == Category.MEDIA, { category = Category.MEDIA })
                }
                Spacer(Modifier.height(40.u))
            }
        }

        if (confirmRemove) {
            PsDialog(
                title = "Remove ${game.name}?",
                message = "It will be removed from your library. The app stays installed on your device.",
                confirmLabel = "Remove",
                destructive = true,
                onConfirm = {
                    confirmRemove = false
                    imported.forEach(ImageStore::delete)
                    vm.removeGame(game)
                    vm.back()
                },
                onDismiss = { confirmRemove = false },
            )
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Spacer(Modifier.height(34.u))
    Text(text, style = psStyle(24, color = Ps.TextDim))
    Spacer(Modifier.height(14.u))
}
