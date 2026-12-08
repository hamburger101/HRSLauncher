package com.hrslauncher

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.hrslauncher.data.AppVisibility
import com.hrslauncher.data.InstallEvents
import com.hrslauncher.data.Updater
import com.hrslauncher.input.PadButton
import com.hrslauncher.ui.HrsRoot
import com.hrslauncher.ui.LauncherViewModel
import com.hrslauncher.ui.components.FocusFallback
import com.hrslauncher.ui.keyboard.KeyboardFlag
import com.hrslauncher.ui.theme.HrsTheme
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import java.lang.ref.WeakReference
import kotlin.math.max

class MainActivity : ComponentActivity() {
    private val vm: LauncherViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Only ever keep one launcher screen alive (e.g. if Android started a second copy).
        latest?.get()?.takeIf { it !== this && !it.isFinishing && !it.isDestroyed }?.finish()
        latest = WeakReference(this)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        hideSystemBars()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                InstallEvents.channel.receiveAsFlow().collect { vm.onInstallEvent(this@MainActivity, it) }
            }
        }

        setContent {
            HrsTheme {
                HrsRoot(vm)
            }
        }
        // Not when Android recreates the activity, or reopens it from Recents with its old intent.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
            handleIntent(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** "Update available" notification: asks Restart Now / Restart Later. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Updater.ACTION_INSTALL_UPDATE) {
            intent.action = null
            vm.showUpdatePrompt()
        }
    }

    override fun onStart() {
        super.onStart()
        // Coming back from a launched game (Back, or reopened by the session watcher) lands here.
        vm.onForeground()
    }

    override fun onResume() {
        super.onResume()
        AppVisibility.resumed = true
    }

    override fun onPause() {
        AppVisibility.resumed = false
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        vm.onBackground(isChangingConfigurations)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    /**
     * Every controller button goes through the active layout (PlayStation, Xbox, Nintendo or the
     * user's remap) and reaches the UI as its logical button. The original press is always consumed,
     * so Android's own fallback keys (Start -> Center, Y -> Back) never fire.
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        val first = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
        if (first) leaveTouchMode(code)
        val gamepadButton = KeyEvent.isGamepadButton(code)
        if (first && (gamepadButton || event.isFromSource(InputDevice.SOURCE_GAMEPAD))) vm.onControllerInput(event.device)
        if (!gamepadButton) return dispatchToUi(event)

        if (!synthesizingTrigger && (code == KeyEvent.KEYCODE_BUTTON_L2 || code == KeyEvent.KEYCODE_BUTTON_R2)) {
            devicesWithTriggerKeys += event.deviceId
        }
        // A release always does what its press did: after a remap (or a layout change) the new
        // meaning of the button must not fire when the old press is let go.
        val id = (event.deviceId.toLong() shl 32) or code.toLong()
        if (vm.remapTarget != null) {
            if (first) {
                vm.completeRemap(code)
                pressed[id] = null
            }
            return true
        }
        val button = when {
            event.action == KeyEvent.ACTION_UP && pressed.containsKey(id) -> pressed.remove(id)
            event.action == KeyEvent.ACTION_DOWN && pressed.containsKey(id) && !first -> pressed[id]
            else -> vm.resolvePad(event.device, code).also { if (first) pressed[id] = it }
        }
        when (button) {
            null -> Unit
            PadButton.MENU -> if (event.action == KeyEvent.ACTION_UP) vm.toggleControlCenter()
            PadButton.BACK -> if (event.action == KeyEvent.ACTION_UP && !event.isCanceled) onBackPressedDispatcher.onBackPressed()
            else -> dispatchToUi(
                KeyEvent(
                    event.downTime, event.eventTime, event.action, button.canonicalKey, event.repeatCount,
                    event.metaState, event.deviceId, event.scanCode, event.flags, event.source,
                )
            )
        }
        return true
    }

    private fun dispatchToUi(event: KeyEvent): Boolean {
        val confirm = event.keyCode in CONFIRM_KEYS
        // A confirm press is delivered below as a complete press+release, so the physical release is
        // dropped: by then the press may have closed a menu or changed screens, and the release must
        // not "click" whatever got focus next.
        if (confirm && event.action == KeyEvent.ACTION_UP) return true
        // Holding confirm only repeats on the on-screen keyboard (e.g. holding Backspace).
        if (confirm && event.repeatCount > 0 && !KeyboardFlag.open) return true

        // After touch input nothing is focused; send the first press to the screen's main element.
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode in NAVIGATION &&
            FocusFallback.cursorLost && FocusFallback.restore()
        ) {
            return true
        }
        val handled = super.dispatchKeyEvent(event)
        if (confirm) super.dispatchKeyEvent(KeyEvent.changeAction(event, KeyEvent.ACTION_UP))
        return handled
    }

    /**
     * Android starts in touch mode (and returns to it on every tap), and in touch mode Compose
     * won't focus buttons, so A, Options and the rest would do nothing until a D-pad press. Only
     * the D-pad leaves touch mode by itself; any other button does here.
     */
    private fun leaveTouchMode(code: Int) {
        if (!window.decorView.isInTouchMode || KeyEvent.isMediaSessionKey(code) || code in SYSTEM_KEYS) return
        (currentFocus ?: findViewById(android.R.id.content))?.requestFocusFromTouch()
    }

    /** The logical button each held physical button (device, key code) was resolved to when pressed. */
    private val pressed = mutableMapOf<Long, PadButton?>()

    // Xbox and some other controllers report L2/R2 only as analog axes; turn them into button presses.
    // Tracked per controller, so a second pad's stick movement doesn't release the first pad's trigger.
    private val triggerPressed = mutableMapOf<Pair<Int, Int>, Boolean>()
    private val devicesWithTriggerKeys = mutableSetOf<Int>()
    private var synthesizingTrigger = false

    override fun dispatchGenericMotionEvent(ev: MotionEvent): Boolean {
        if (ev.isFromSource(InputDevice.SOURCE_JOYSTICK) && ev.action == MotionEvent.ACTION_MOVE &&
            ev.deviceId !in devicesWithTriggerKeys
        ) {
            trigger(ev, KeyEvent.KEYCODE_BUTTON_L2, max(ev.getAxisValue(MotionEvent.AXIS_LTRIGGER), ev.getAxisValue(MotionEvent.AXIS_BRAKE)))
            trigger(ev, KeyEvent.KEYCODE_BUTTON_R2, max(ev.getAxisValue(MotionEvent.AXIS_RTRIGGER), ev.getAxisValue(MotionEvent.AXIS_GAS)))
        }
        // Unhandled stick / hat motion is turned into D-pad presses by Android itself.
        return super.dispatchGenericMotionEvent(ev)
    }

    private fun trigger(ev: MotionEvent, keyCode: Int, value: Float) {
        val key = ev.deviceId to keyCode
        val wasDown = triggerPressed[key] == true
        val isDown = if (wasDown) value > 0.3f else value > 0.6f
        if (isDown == wasDown) return
        triggerPressed[key] = isDown
        val now = SystemClock.uptimeMillis()
        synthesizingTrigger = true
        dispatchKeyEvent(
            KeyEvent(
                now, now, if (isDown) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, keyCode, 0, 0,
                ev.deviceId, 0, 0, InputDevice.SOURCE_GAMEPAD,
            )
        )
        synthesizingTrigger = false
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private companion object {
        var latest: WeakReference<MainActivity>? = null

        val CONFIRM_KEYS = setOf(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER)

        val SYSTEM_KEYS = setOf(
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE,
            KeyEvent.KEYCODE_MUTE,
            KeyEvent.KEYCODE_POWER,
            KeyEvent.KEYCODE_BRIGHTNESS_UP,
            KeyEvent.KEYCODE_BRIGHTNESS_DOWN,
        )

        val NAVIGATION = setOf(
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT,
            KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
        )
    }
}
