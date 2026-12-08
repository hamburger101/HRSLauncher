package com.hrslauncher.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.hrslauncher.ui.ApkState
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u

/** Dialogs for the Browse APK -> install -> add flow. */
@Composable
fun ApkFlowOverlay(vm: LauncherViewModel) {
    val activity = LocalContext.current.findActivity()
    when (val s = vm.apkState) {
        ApkState.Idle -> Unit
        ApkState.Reading -> PsBusy("Reading APK…")
        is ApkState.Installing -> PsBusy("Installing ${s.meta.label}…")
        is ApkState.Confirm -> PsDialog(
            title = "Install ${s.meta.label}?",
            message = "This APK will be installed on your device and added to your library.",
            confirmLabel = "Install",
            onConfirm = vm::confirmInstall,
            onDismiss = vm::dismissApk,
            extra = {
                Spacer(Modifier.height(28.u))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.meta.label, style = psStyle(28, FontWeight.Medium))
                    Spacer(Modifier.width(16.u))
                    Text(
                        listOfNotNull(s.meta.versionName?.let { "v$it" }, s.meta.packageName).joinToString("  ·  "),
                        style = psStyle(20, color = Ps.TextDim),
                    )
                }
            },
        )
        is ApkState.NeedsPermission -> PsDialog(
            title = "Allow installing apps",
            message = "To install APK files, turn on \"Allow from this source\" for HRSLauncher, then come back. " +
                "The install continues automatically.",
            confirmLabel = "Open Settings",
            onConfirm = { vm.openUnknownSourcesSettings(activity) },
            onDismiss = vm::dismissApk,
        )
        is ApkState.Failed -> PsDialog(
            title = "Couldn't add the APK",
            message = s.message,
            confirmLabel = "OK",
            onConfirm = vm::dismissApk,
            onDismiss = vm::dismissApk,
            dismissLabel = null,
        )
    }
}
