@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.hrslauncher.ui.profiles

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.core.content.FileProvider
import com.hrslauncher.data.ImageStore
import com.hrslauncher.data.LauncherData
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.components.Avatar
import com.hrslauncher.ui.components.BeamBackground
import com.hrslauncher.ui.components.PsPillButton
import com.hrslauncher.ui.components.PsTextField
import com.hrslauncher.ui.components.RequestInitialFocus
import com.hrslauncher.ui.components.UiSounds
import com.hrslauncher.ui.components.animateFocus
import com.hrslauncher.ui.components.focusRing
import com.hrslauncher.ui.components.focusSound
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.launch
import java.io.File
import androidx.compose.runtime.DisposableEffect
import com.hrslauncher.ui.components.safeRequest
import kotlinx.coroutines.delay
import com.hrslauncher.ui.Screen
import androidx.compose.ui.focus.focusProperties

/** Create / edit a user: name, photo from the device (gallery or camera) and a fallback color. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileEditorScreen(vm: LauncherViewModel, data: LauncherData, profileId: String?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val choosePhotoFocus = remember { FocusRequester() }
    // Back on the user picker, focus this user rather than the last signed-in one.
    DisposableEffect(profileId) {
        onDispose { if (profileId != null && vm.current == Screen.Profiles && vm.profileFocusId == null) vm.profileFocusId = profileId }
    }
    val existing = remember(profileId) { data.profiles.find { it.id == profileId } }
    var name by rememberSaveable { mutableStateOf(existing?.name ?: "") }
    var colorIndex by rememberSaveable { mutableIntStateOf(existing?.colorIndex ?: (data.profiles.size % Ps.avatarColorCount)) }
    var avatarPath by rememberSaveable { mutableStateOf(existing?.avatarPath) }
    // Pictures imported during this edit; whichever isn't kept gets deleted.
    val imported = remember { mutableStateListOf<String>() }
    var cameraFile by remember { mutableStateOf<File?>(null) }

    fun importPicture(uri: Uri) {
        scope.launch {
            val path = ImageStore.importSquare(ctx, uri, 512, "avatar")
            if (path != null) {
                imported += path
                avatarPath = path
            } else {
                vm.showToast("Couldn't use that picture.")
            }
        }
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importPicture(uri)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile
        if (ok && f != null) importPicture(Uri.fromFile(f))
    }

    fun takePhoto() {
        val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
        val f = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        cameraFile = f
        try {
            camera.launch(FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f))
        } catch (e: ActivityNotFoundException) {
            vm.showToast("No camera app is available.")
        }
    }

    fun cancel() {
        imported.forEach(ImageStore::delete)
        vm.back()
    }

    fun save() {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            vm.showToast("Enter a name for this user.")
            return
        }
        imported.filter { it != avatarPath }.forEach(ImageStore::delete)
        vm.saveProfile(profileId, trimmed.take(16), avatarPath, colorIndex)
    }

    BackHandler { cancel() }
    val nameFocus = remember { FocusRequester() }
    RequestInitialFocus(nameFocus)
    // Up and down move between the name, the chosen color and Save, instead of to whatever lies
    // nearest below (a random color, Cancel, or the photo buttons on the left).
    val saveFocus = remember { FocusRequester() }
    val swatchFocus = remember { List(Ps.avatarColorCount) { FocusRequester() } }

    Box(Modifier.fillMaxSize()) {
        BeamBackground(particles = false)
        Text(
            if (existing == null) "Add User" else "Edit Profile",
            style = psStyle(44, FontWeight.Light),
            modifier = Modifier.padding(start = 86.u, top = 70.u),
        )
        Row(
            Modifier
                .fillMaxSize()
                .padding(start = 183.u, top = 200.u, end = 120.u, bottom = 60.u)
        ) {
            Column(Modifier.width(560.u), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(existing, 340.u, path = avatarPath, colorIndex = colorIndex, name = name)
                Spacer(Modifier.height(40.u))
                PsPillButton(
                    "Choose Photo",
                    { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    Modifier.focusRequester(choosePhotoFocus),
                    icon = Icons.Filled.PhotoLibrary, width = 420, height = 72, textSize = 26,
                )
                Spacer(Modifier.height(18.u))
                PsPillButton("Take Photo", ::takePhoto, icon = Icons.Filled.PhotoCamera, width = 420, height = 72, textSize = 26)
                if (avatarPath != null) {
                    Spacer(Modifier.height(18.u))
                    PsPillButton(
                        "Remove Photo",
                        {
                            avatarPath = null
                            // This button disappears: keep the cursor nearby.
                            scope.launch {
                                delay(40)
                                choosePhotoFocus.safeRequest()
                            }
                        },
                        icon = Icons.Filled.Delete, width = 420, height = 72, textSize = 26,
                    )
                }
            }
            Spacer(Modifier.width(110.u))
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("Name", style = psStyle(24, color = Ps.TextDim))
                Spacer(Modifier.height(14.u))
                PsTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = "Enter a name",
                    title = "User Name",
                    maxLength = 16,
                    autoOpen = existing == null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(nameFocus)
                        .focusProperties { down = swatchFocus[colorIndex.coerceIn(swatchFocus.indices)] },
                )
                Spacer(Modifier.height(44.u))
                Text("Color (shown when there's no photo)", style = psStyle(24, color = Ps.TextDim))
                Spacer(Modifier.height(18.u))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(22.u), verticalArrangement = Arrangement.spacedBy(22.u)) {
                    repeat(Ps.avatarColorCount) { i ->
                        ColorSwatch(
                            Ps.avatarColor(i),
                            selected = i == colorIndex,
                            modifier = Modifier
                                .focusRequester(swatchFocus[i])
                                .focusProperties {
                                    up = nameFocus
                                    down = saveFocus
                                },
                        ) { colorIndex = i }
                    }
                }
                Spacer(Modifier.height(60.u))
                val bottomRow = Modifier.focusProperties {
                    up = swatchFocus[colorIndex.coerceIn(swatchFocus.indices)]
                    down = FocusRequester.Cancel
                }
                Row {
                    PsPillButton("Save", ::save, bottomRow.focusRequester(saveFocus), strong = true, width = 260, height = 76)
                    Spacer(Modifier.width(24.u))
                    PsPillButton("Cancel", ::cancel, bottomRow.focusProperties { right = FocusRequester.Cancel }, width = 260, height = 76)
                }
            }
        }
    }
}

@Composable
private fun ColorSwatch(color: Color, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val ring by animateFocus(focused)
    Box(
        modifier
            .size(72.u)
            .focusRing(ring, CircleShape, 3.u, 10.u)
            .clip(CircleShape)
            .background(color)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(40.u))
    }
}
