package com.hrslauncher.ui.components

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import com.hrslauncher.data.LibraryBackups
import com.hrslauncher.ui.LauncherViewModel

/** Opens Android's file picker for an HRSLauncher backup (the .zip from Download/HRSLauncher). */
@Composable
fun rememberRestorePicker(vm: LauncherViewModel): () -> Unit {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.onBackupPicked(uri)
    }
    return {
        runCatching { picker.launch(arrayOf("*/*")) }.onFailure { vm.showToast("This device has no file picker.") }
    }
}

/** Back Up Library: straight to Download/HRSLauncher on Android 10+, else to a file the player names. */
@Composable
fun rememberBackupAction(vm: LauncherViewModel): () -> Unit {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.backUpTo(uri)
    }
    return {
        if (Build.VERSION.SDK_INT >= 29) {
            vm.backUpNow()
        } else {
            runCatching { picker.launch(LibraryBackups.EXPORT_NAME) }.onFailure { vm.showToast("This device has no file picker.") }
        }
    }
}
