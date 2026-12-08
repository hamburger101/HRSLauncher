package com.hrslauncher.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.hrslauncher.data.SessionWatcherService
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u

/**
 * One-time setup for "Return to HRSLauncher after playing": explains the feature and walks the
 * user through the two Android permissions it needs. Opened before the first game launch (with
 * that game waiting) or from Settings.
 */
@Composable
fun ReturnSetupDialog(vm: LauncherViewModel) {
    val setup = vm.returnSetup ?: return
    val activity = LocalContext.current.findActivity()
    // Statuses refresh when the user comes back from Android's settings pages.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshSystemState() }
    BackHandler { vm.closeReturnSetup(activity, playAfter = false) }
    TrackOverlay()
    RestoreFocusOnClose()

    fun open(primary: Intent, fallback: Intent) {
        try {
            activity.startActivity(primary)
        } catch (e: ActivityNotFoundException) {
            runCatching { activity.startActivity(fallback) }
        }
    }

    val usageFocus = remember { FocusRequester() }
    val overlayFocus = remember { FocusRequester() }
    val doneFocus = remember { FocusRequester() }
    RequestInitialFocus(
        when {
            !vm.hasUsageAccess -> usageFocus
            !vm.canReopen -> overlayFocus
            else -> doneFocus
        },
        key = vm.hasUsageAccess to vm.canReopen,
    )

    Box(Modifier.fillMaxSize()) {
        Scrim(0.6f) { }
        PsPanel(Modifier.align(Alignment.Center).width(1040.u)) {
            Column(Modifier.padding(horizontal = 52.u, vertical = 44.u)) {
                Text("Come back to HRSLauncher after playing", style = psStyle(38, FontWeight.Light))
                Spacer(Modifier.height(18.u))
                Text(
                    "Like a PC game launcher: when you close a game you started here — with Back, by swiping " +
                        "home, or from Recents — HRSLauncher opens again. Apps you open anywhere else aren't affected.",
                    style = psStyle(24, color = Ps.Text.copy(alpha = 0.82f)),
                )
                Spacer(Modifier.height(12.u))
                Text("Android needs two permissions for this:", style = psStyle(22, color = Ps.TextDim))
                Spacer(Modifier.height(18.u))
                PermissionRow(
                    title = "Usage access",
                    detail = "Lets HRSLauncher notice when the game closes.",
                    granted = vm.hasUsageAccess,
                    buttonModifier = Modifier.focusRequester(usageFocus),
                ) {
                    open(
                        SessionWatcherService.usageAccessIntent(activity),
                        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                    )
                }
                PermissionRow(
                    title = "Display over other apps",
                    detail = "Lets HRSLauncher reopen itself when the game closes.",
                    granted = vm.canReopen,
                    buttonModifier = Modifier.focusRequester(overlayFocus),
                ) {
                    open(
                        SessionWatcherService.overlayIntent(activity),
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                    )
                }
                Spacer(Modifier.height(34.u))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    if (setup.game != null) {
                        PsPillButton(
                            "Not Now",
                            { vm.closeReturnSetup(activity, playAfter = true) },
                            width = 220, height = 68, textSize = 26,
                        )
                        Spacer(Modifier.width(20.u))
                        PsPillButton(
                            "Play ${setup.game.name.let { if (it.length > 16) it.take(15) + "…" else it }}",
                            { vm.closeReturnSetup(activity, playAfter = true) },
                            Modifier.focusRequester(doneFocus),
                            strong = vm.returnReady,
                            width = 300, height = 68, textSize = 26,
                        )
                    } else {
                        PsPillButton(
                            "Done",
                            { vm.closeReturnSetup(activity, playAfter = false) },
                            Modifier.focusRequester(doneFocus),
                            strong = vm.returnReady,
                            width = 220, height = 68, textSize = 26,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    detail: String,
    granted: Boolean,
    buttonModifier: Modifier,
    onAllow: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 12.u),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = psStyle(28, FontWeight.Medium))
            Text(detail, style = psStyle(21, color = Ps.TextDim))
        }
        if (granted) {
            Icon(Icons.Filled.CheckCircle, null, tint = Ps.Online, modifier = Modifier.size(38.u))
            Spacer(Modifier.width(10.u))
            Text("Allowed", style = psStyle(24, FontWeight.Medium, Ps.Online))
        } else {
            PsPillButton("Allow", onAllow, buttonModifier, width = 200, height = 64, textSize = 24)
        }
    }
}
