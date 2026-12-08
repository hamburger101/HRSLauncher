package com.hrslauncher.ui.nintendo

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import coil.compose.AsyncImage
import com.hrslauncher.data.GameEntry
import com.hrslauncher.data.Profile
import com.hrslauncher.ui.components.ArtImage
import com.hrslauncher.ui.components.ClockText
import com.hrslauncher.ui.components.GameBackdrop
import com.hrslauncher.ui.components.HoldInput
import com.hrslauncher.ui.components.PsDialog
import com.hrslauncher.ui.components.UiSounds
import com.hrslauncher.ui.components.absorbTaps
import com.hrslauncher.ui.components.animateFocus
import com.hrslauncher.ui.components.focusRing
import com.hrslauncher.ui.components.focusSound
import com.hrslauncher.ui.components.formatPlayTime
import com.hrslauncher.ui.components.psStyle
import com.hrslauncher.ui.theme.LocalPalette
import com.hrslauncher.ui.theme.Ps
import com.hrslauncher.ui.theme.u
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import android.content.Intent
import android.content.IntentFilter
import android.hardware.input.InputManager
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hrslauncher.ui.components.rememberArtColors

/** The HOME Menu row shows the most recently played titles, up to this many (as on the Switch). */
internal const val MAX_HOME_TITLES = 12

private data class DeviceStatus(val battery: Int?, val charging: Boolean, val network: Network)

private enum class Network { WIFI, CELLULAR, NONE }

private fun readStatus(context: Context): DeviceStatus {
    val battery = context.getSystemService(BatteryManager::class.java)
    // TV boxes and some handhelds on mains power have no battery: show none instead of "100%".
    val present = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)
    }.getOrNull() ?: true
    val level = if (present) battery?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } else null
    val charging = battery?.isCharging ?: false
    val cm = context.getSystemService(ConnectivityManager::class.java)
    val caps = runCatching { cm?.getNetworkCapabilities(cm.activeNetwork) }.getOrNull()
    val network = when {
        caps == null -> Network.NONE
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> Network.WIFI
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> Network.CELLULAR
        else -> Network.NONE
    }
    return DeviceStatus(level, charging, network)
}

/** Switch-style top-right status: time, Wi-Fi and the real battery level. */
@Composable
fun StatusCluster(use24h: Boolean, modifier: Modifier = Modifier, color: Color = Ps.Text) {
    val context = LocalContext.current.applicationContext
    val status by produceState(readStatus(context)) {
        while (true) {
            delay(20_000)
            value = readStatus(context)
        }
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        ClockText(use24h, size = 30)
        Spacer(Modifier.width(20.u))
        val net = when (status.network) {
            Network.WIFI -> Icons.Filled.Wifi
            Network.CELLULAR -> Icons.Filled.SignalCellularAlt
            Network.NONE -> Icons.Filled.WifiOff
        }
        Icon(net, null, tint = color, modifier = Modifier.size(32.u))
        status.battery?.let { level ->
            Spacer(Modifier.width(16.u))
            Text("$level%", style = psStyle(26, color = color))
            Spacer(Modifier.width(10.u))
            BatteryIcon(level, status.charging, color)
        }
    }
}

@Composable
private fun BatteryIcon(level: Int, charging: Boolean, color: Color) {
    val fill = if (charging) Ps.Online else color
    Canvas(Modifier.size(46.u, 24.u)) {
        val body = Size(size.width * 0.88f, size.height)
        val stroke = size.height * 0.1f
        drawRoundRect(color, size = body, cornerRadius = CornerRadius(stroke * 2), style = Stroke(stroke))
        drawRoundRect(
            color,
            topLeft = Offset(body.width + stroke * 0.4f, size.height * 0.3f),
            size = Size(size.width - body.width - stroke * 0.4f, size.height * 0.4f),
            cornerRadius = CornerRadius(stroke),
        )
        val inset = stroke * 2
        drawRoundRect(
            fill,
            topLeft = Offset(inset, inset),
            size = Size((body.width - inset * 2) * (level / 100f), body.height - inset * 2),
            cornerRadius = CornerRadius(stroke),
        )
    }
}

/** Physical game controllers connected right now; updates as they connect and disconnect. */
@Composable
private fun rememberConnectedPads(): Int {
    val context = LocalContext.current
    val count = remember { mutableIntStateOf(countPads()) }
    DisposableEffect(Unit) {
        val input = context.getSystemService(InputManager::class.java)
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) { count.intValue = countPads() }
            override fun onInputDeviceRemoved(deviceId: Int) { count.intValue = countPads() }
            override fun onInputDeviceChanged(deviceId: Int) { count.intValue = countPads() }
        }
        input?.registerInputDeviceListener(listener, Handler(Looper.getMainLooper()))
        onDispose { input?.unregisterInputDeviceListener(listener) }
    }
    return count.intValue
}

private fun countPads(): Int = InputDevice.getDeviceIds().count { id ->
    val d = InputDevice.getDevice(id) ?: return@count false
    !d.isVirtual && (
        d.sources and InputDevice.SOURCE_GAMEPAD == InputDevice.SOURCE_GAMEPAD ||
            d.sources and InputDevice.SOURCE_JOYSTICK == InputDevice.SOURCE_JOYSTICK
        )
}

/**
 * Bottom-left controller indicator, like the Switch's: one controller icon per connected pad
 * (up to four), each with its player lights. Hidden when no controller is connected.
 */
@Composable
fun ControllerIndicator(modifier: Modifier = Modifier) {
    val pads = rememberConnectedPads().coerceAtMost(4)
    if (pads == 0) return
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        repeat(pads) { player ->
            if (player > 0) Spacer(Modifier.width(18.u))
            Column {
                repeat(4) { i ->
                    Box(
                        Modifier
                            .padding(vertical = 2.u)
                            .size(10.u)
                            .clip(RoundedCornerShape(2.u))
                            .background(if (i == player) Color(0xFF2BD34D) else Ps.Text.copy(alpha = 0.25f))
                    )
                }
            }
            Spacer(Modifier.width(8.u))
            Icon(Icons.Filled.SportsEsports, "Player ${player + 1} controller", tint = Ps.Text, modifier = Modifier.size(56.u))
        }
    }
}

/**
 * Portrait "box art" card for the Switch Inspired template. Uses the custom background art when
 * set; otherwise the game's colors with its tile art in the middle. The name sits at the bottom.
 */
@Composable
fun BoxArt(game: GameEntry, dim: Boolean, modifier: Modifier = Modifier) {
    Box(modifier) {
        val bg = game.backgroundPath
        if (bg != null) {
            AsyncImage(
                model = File(bg),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val colors = rememberArtColors(game.packageName, game.iconPath)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(colors.accent, colors.deep))))
            val artShape = RoundedCornerShape(24.u)
            ArtImage(
                game.packageName,
                game.iconPath,
                Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 56.u)
                    .fillMaxWidth(0.66f)
                    .aspectRatio(1f)
                    .shadow(18.u, artShape)
                    .clip(artShape),
                dim = dim,
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.78f)))
        )
        Text(
            game.name,
            style = psStyle(28, FontWeight.Bold, Color.White),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 22.u, vertical = 20.u),
        )
        if (dim) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))
    }
}

/** Round icon button of the Switch side menu / dock, with the template's focus ring. */
@Composable
fun RoundIcon(
    icon: ImageVector,
    label: String,
    tint: Color,
    size: Int,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    background: Color = Ps.Text.copy(alpha = 0.1f),
    elevation: Dp = 0.dp,
    onFocusChange: (Boolean) -> Unit = {},
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    LaunchedEffect(focused) { onFocusChange(focused) }
    val ring by animateFocus(focused)
    Box(
        modifier
            .size(size.u)
            .focusRing(ring, CircleShape, 3.u, 8.u)
            .shadow(elevation, CircleShape)
            .clip(CircleShape)
            .background(if (filled) tint else if (focused && LocalPalette.current.isLight) Color.White else background)
            .focusSound()
            .clickable(interactionSource = src, indication = null) {
                UiSounds.select()
                onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = if (filled) Color.White else tint, modifier = Modifier.size((size * 0.5f).u))
    }
}

/** Header of secondary screens in the Nintendo templates: back button, title and status. */
@Composable
fun NintendoHeader(title: String, use24h: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(130.u)
            .padding(start = 60.u, end = 70.u),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIcon(Icons.AutoMirrored.Filled.ArrowBack, "Back", Ps.Text, 72, onClick = onBack)
        Spacer(Modifier.width(26.u))
        Text(title, style = psStyle(42, FontWeight.SemiBold), modifier = Modifier.weight(1f))
        StatusCluster(use24h)
    }
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 60.u)
            .height(2.u)
            .background(Ps.Text.copy(alpha = 0.12f))
    )
}

/** Switch launch: the tile grows a little while the screen fades to the template background. */
@Composable
fun NintendoLaunchOverlay(game: GameEntry) {
    HoldInput()
    val fade = remember { Animatable(0f) }
    val pop = remember { Animatable(0.9f) }
    LaunchedEffect(game.id) {
        launch { pop.animateTo(1.06f, tween(380)) }
        fade.animateTo(1f, tween(380))
    }
    val bg = LocalPalette.current.background
    Box(
        Modifier
            .fillMaxSize()
            .background(bg.copy(alpha = fade.value))
            .absorbTaps(),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ArtImage(
                game.packageName,
                game.iconPath,
                Modifier
                    .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                    .size(300.u)
                    .clip(RoundedCornerShape(26.u)),
            )
            Spacer(Modifier.height(32.u))
            Text(game.name, style = psStyle(40, FontWeight.SemiBold), modifier = Modifier.alpha(fade.value))
        }
    }
}

/** Totals and most-played list, shared by the Nintendo home screens. */
@Composable
fun NintendoPlayStats(profile: Profile, onDismiss: () -> Unit) {
    val top = remember(profile.games) { profile.games.filter { it.playTimeMs > 0 }.sortedByDescending { it.playTimeMs }.take(5) }
    PsDialog(
        title = "${profile.name}'s Play Activity",
        message = "${profile.games.size} in library  ·  ${formatPlayTime(profile.games.sumOf { it.playTimeMs })} played  ·  " +
            "${profile.games.sumOf { it.launchCount }} launches",
        confirmLabel = "Close",
        onConfirm = onDismiss,
        onDismiss = onDismiss,
        dismissLabel = null,
        extra = {
            Spacer(Modifier.height(26.u))
            if (top.isEmpty()) Text("Nothing played yet.", style = psStyle(24, color = Ps.TextDim))
            top.forEach { g ->
                Row(Modifier.padding(vertical = 8.u), verticalAlignment = Alignment.CenterVertically) {
                    ArtImage(g.packageName, g.iconPath, Modifier.size(64.u).clip(RoundedCornerShape(12.u)))
                    Spacer(Modifier.width(20.u))
                    Text(g.name, style = psStyle(26), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(formatPlayTime(g.playTimeMs), style = psStyle(24, color = Ps.TextDim))
                }
            }
        },
    )
}

/** Click (and optional long-press for Options) with the navigation sound and no ripple. */
@OptIn(ExperimentalFoundationApi::class)
internal fun Modifier.nintendoClickable(src: MutableInteractionSource, onClick: () -> Unit, onLongClick: (() -> Unit)? = null) =
    combinedClickable(
        interactionSource = src,
        indication = null,
        onLongClick = onLongClick,
        onClick = {
            UiSounds.select()
            onClick()
        },
    )
