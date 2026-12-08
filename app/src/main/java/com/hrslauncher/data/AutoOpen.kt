package com.hrslauncher.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.hrslauncher.HrsApp
import com.hrslauncher.MainActivity
import com.hrslauncher.R

/** When HRSLauncher opens by itself. */
enum class AutoOpen(val title: String, val detail: String) {
    OFF("Off", "Open HRSLauncher yourself from the app drawer."),
    STARTUP("When the Device Starts", "HRSLauncher opens as soon as you turn on the device."),
    UNLOCK(
        "Every Time You Unlock",
        "Opens when the device starts and each time you unlock it. A game you started from HRSLauncher keeps running.",
    ),
    ;

    companion object {
        fun of(name: String): AutoOpen = entries.firstOrNull { it.name == name } ?: STARTUP

        fun current(context: Context): AutoOpen =
            of((context.applicationContext as HrsApp).repository.data.value.settings.autoOpen)
    }
}

/**
 * A 1×1 invisible, untouchable overlay window. Android only lets an app with "Display over other
 * apps" start an activity from the background, and since Android 15 only while one of its overlay
 * windows is showing.
 */
class OverlayAnchor(private val context: Context) {
    private var view: View? = null

    val showing: Boolean get() = view != null

    fun show() {
        if (view != null || !Settings.canDrawOverlays(context)) return
        val wm = context.getSystemService(WindowManager::class.java) ?: return
        val params = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        val v = View(context)
        try {
            wm.addView(v, params)
            view = v
        } catch (e: Exception) {
            Log.w("OverlayAnchor", "Overlay unavailable", e)
        }
    }

    fun hide() {
        val v = view ?: return
        view = null
        runCatching { context.getSystemService(WindowManager::class.java)?.removeView(v) }
    }
}

/**
 * Starts [AutoOpenService] when the device finishes booting. After an update it keeps unlock mode
 * running and reopens HRSLauncher if the user started the update from inside it.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val mode = AutoOpen.current(context)
        when (intent.action) {
            // Android 15+ also sends BOOT_COMPLETED when an app is first opened after being
            // installed or force-stopped; that's not a device start, and HRSLauncher is opening anyway.
            Intent.ACTION_BOOT_COMPLETED ->
                if (mode != AutoOpen.OFF && SystemClock.elapsedRealtime() < REAL_BOOT_WINDOW_MS) {
                    AutoOpenService.start(context, openNow = true)
                }
            Intent.ACTION_MY_PACKAGE_REPLACED -> when {
                // The user updated from inside HRSLauncher: bring it back up.
                Updater.takeReopenRequest(context) -> AutoOpenService.start(context, openNow = true, force = true)
                mode == AutoOpen.UNLOCK -> AutoOpenService.start(context, openNow = false)
            }
        }
    }

    private companion object {
        /** BOOT_COMPLETED arriving later than this after the device started isn't a real start-up. */
        const val REAL_BOOT_WINDOW_MS = 10 * 60 * 1000L
    }
}

/**
 * Opens HRSLauncher by itself: once after the device starts, and — in [AutoOpen.UNLOCK] mode —
 * every time the screen is unlocked, unless a game started from HRSLauncher is in progress.
 * A foreground service, because only a running service can hear unlocks and show the overlay
 * window that Android requires for opening an activity from the background.
 */
class AutoOpenService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val overlay = OverlayAnchor(this)
    private var unlockReceiver: BroadcastReceiver? = null
    private var mode = AutoOpen.OFF

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        mode = AutoOpen.current(this)
        val force = intent?.getBooleanExtra(EXTRA_FORCE, false) == true
        val foreground = try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification(),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
            )
            true
        } catch (e: Exception) {
            // E.g. a sticky restart Android doesn't allow in the background; reopening HRSLauncher re-arms it.
            Log.w(TAG, "Not allowed to run in the foreground", e)
            false
        }
        if (!gate.onStarted() || !foreground || (mode == AutoOpen.OFF && !force) || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (mode == AutoOpen.UNLOCK) watchUnlocks()
        if (intent?.getBooleanExtra(EXTRA_OPEN_NOW, false) == true) {
            openLauncher()
        } else if (mode != AutoOpen.UNLOCK) {
            stopSelf()
        }
        // In unlock mode Android restarts the service if it has to kill it.
        return if (mode == AutoOpen.UNLOCK) START_STICKY else START_NOT_STICKY
    }

    private fun watchUnlocks() {
        if (unlockReceiver != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != Intent.ACTION_USER_PRESENT) return
                // Don't pull the player out of a game they started from HRSLauncher.
                if (SessionWatcherService.running || GameSession.inGame(context)) return
                openLauncher()
            }
        }
        // USER_PRESENT comes from System UI (not the system uid), so a not-exported receiver never
        // gets it. It's a protected broadcast: no other app can send it.
        ContextCompat.registerReceiver(this, receiver, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_EXPORTED)
        unlockReceiver = receiver
    }

    private fun openLauncher() {
        handler.removeCallbacksAndMessages(null)
        overlay.show()
        // Give the overlay a moment to be on screen; Android checks it when the activity starts.
        handler.postDelayed({
            try {
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .setAction(ACTION_AUTO_OPEN)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
                )
            } catch (e: Exception) {
                Log.w(TAG, "Couldn't open HRSLauncher", e)
            }
            handler.postDelayed({
                overlay.hide()
                if (mode != AutoOpen.UNLOCK) stopSelf()
            }, 1_500)
        }, OVERLAY_SETTLE_MS)
    }

    override fun onDestroy() {
        gate.onDestroyed()
        handler.removeCallbacksAndMessages(null)
        unlockReceiver?.let { runCatching { unregisterReceiver(it) } }
        unlockReceiver = null
        overlay.hide()
        super.onDestroy()
    }

    private fun notification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm?.getNotificationChannel(CHANNEL) == null) {
            nm?.createNotificationChannel(
                NotificationChannel(CHANNEL, "Open automatically", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shown while HRSLauncher is set to open when you unlock the device"
                    setShowBadge(false)
                }
            )
        }
        val open = PendingIntent.getActivity(
            this, 1,
            Intent(this, MainActivity::class.java).setAction(ACTION_AUTO_OPEN),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (mode == AutoOpen.UNLOCK) "HRSLauncher opens when you unlock" else "Opening HRSLauncher")
            .setContentText("Change this in HRSLauncher Settings → Open HRSLauncher Automatically.")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        const val ACTION_AUTO_OPEN = "com.hrslauncher.action.AUTO_OPEN"
        private const val EXTRA_OPEN_NOW = "open_now"
        private const val EXTRA_FORCE = "force"
        private const val CHANNEL = "auto_open"
        private const val NOTIFICATION_ID = 8
        private const val OVERLAY_SETTLE_MS = 350L
        private const val TAG = "AutoOpen"
        private val gate = ForegroundGate()

        /** [force] opens HRSLauncher even when auto-open is off (used after an in-app update). */
        fun start(context: Context, openNow: Boolean, force: Boolean = false) {
            val intent = Intent(context, AutoOpenService::class.java)
                .putExtra(EXTRA_OPEN_NOW, openNow)
                .putExtra(EXTRA_FORCE, force)
            try {
                gate.requestStart()
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                gate.onStartFailed()
                Log.w(TAG, "Couldn't start the auto-open service", e)
            }
        }

        fun stop(context: Context) {
            gate.requestStop { context.stopService(Intent(context, AutoOpenService::class.java)) }
        }
    }
}
