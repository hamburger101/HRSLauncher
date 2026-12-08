package com.hrslauncher.data

import android.app.AppOpsManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.hrslauncher.MainActivity
import com.hrslauncher.R

/**
 * Epic-Games-launcher behavior: while a game started from HRSLauncher is open, this foreground
 * service watches which app is on screen (Usage access). When the player leaves the game — Back,
 * Home / swipe up, or closing it from Recents — it brings HRSLauncher back (allowed through the
 * "Display over other apps" permission, which on Android 15+ also needs a visible overlay window,
 * so a 1×1 transparent one is shown during the session). Apps opened anywhere else never start it.
 */
class SessionWatcherService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var game: String? = null
    private var since = 0L
    private var startedAt = 0L
    /** When the game was launched; HRSLauncher's own resumes before that don't mean the player came back. */
    private var launchedAt = 0L
    private var gameSeen = false
    private var leftGameAt = 0L
    /** Game activities currently started (resumed and not yet stopped). */
    private val gameShowing = mutableSetOf<String>()
    private val overlay = OverlayAnchor(this)
    private var homePackages: Set<String> = emptySet()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val pkg = intent?.getStringExtra(EXTRA_PACKAGE)
        val label = intent?.getStringExtra(EXTRA_LABEL) ?: "your game"
        // Always go foreground first: stopping before that would crash the app.
        val foreground = try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification(label),
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
            )
            true
        } catch (e: Exception) {
            Log.w(TAG, "Not allowed to run in the foreground", e)
            false
        }
        // HRSLauncher came back before the service got going (e.g. the game failed to open).
        if (!gate.onStarted() || !foreground || pkg == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        game = pkg
        homePackages = homeScreenPackages(this)
        startedAt = System.currentTimeMillis()
        launchedAt = intent.getLongExtra(EXTRA_LAUNCHED_AT, startedAt)
        since = startedAt - 2_000
        gameSeen = false
        leftGameAt = 0L
        gameShowing.clear()
        overlay.show()
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, POLL_MS)
        return START_NOT_STICKY
    }

    private val tick = object : Runnable {
        override fun run() {
            if (check()) handler.postDelayed(this, POLL_MS)
        }
    }

    /** Returns false once the session is over. */
    private fun check(): Boolean {
        val now = System.currentTimeMillis()
        if (now - startedAt > MAX_SESSION_MS) return finish()
        val usage = getSystemService(UsageStatsManager::class.java) ?: return finish()
        val events = usage.queryEvents(since, now + 1)
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.timeStamp >= since) since = event.timeStamp
            val pkg = event.packageName
            val cls = event.className ?: ""
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> when {
                    // Back in HRSLauncher (Back from the game, or the user opened it): nothing to do.
                    pkg == packageName -> if (event.timeStamp >= launchedAt) return finish()
                    pkg == game -> {
                        gameSeen = true
                        gameShowing += cls
                        leftGameAt = 0L
                    }
                    isHomeOrRecents(pkg, cls) -> if (gameSeen) leftGameAt = event.timeStamp
                    // The player went to the home screen or Recents and picked another app: they
                    // switched apps on purpose, so don't pull them back later.
                    leftGameAt > 0 -> return finish()
                    // Another app came up from inside the game (sign-in page, share sheet...): keep watching.
                    else -> Unit
                }
                ACTIVITY_STOPPED, ACTIVITY_DESTROYED -> when {
                    pkg == game -> gameShowing -= cls
                    // The home screen / Recents was left again (e.g. back into the game from Recents).
                    isHomeOrRecents(pkg, cls) -> leftGameAt = 0L
                }
            }
        }
        // Recents shows a live preview, so the game keeps running while it's open: only count it as
        // closed once the game has stopped (Home, Back, or swiped away in Recents). Before Android 10
        // there are no stop events, so there the home screen / Recents coming up is enough.
        val gameClosed = Build.VERSION.SDK_INT < 29 || gameShowing.isEmpty()
        // A short grace period so a quick trip through the home screen back into the game doesn't count.
        if (leftGameAt > 0 && gameClosed && now - leftGameAt >= GRACE_MS) {
            bringBackLauncher()
            return finish()
        }
        return true
    }

    private fun isHomeOrRecents(pkg: String, cls: String?): Boolean =
        pkg in homePackages || (pkg == "com.android.systemui" && cls?.contains("Recents") == true)

    private fun bringBackLauncher() {
        val intent = Intent(this, MainActivity::class.java)
            .setAction(ACTION_RETURN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't reopen HRSLauncher", e)
        }
    }

    private fun finish(): Boolean {
        stopSelf()
        return false
    }

    override fun onDestroy() {
        gate.onDestroyed()
        running = false
        handler.removeCallbacks(tick)
        overlay.hide()
        super.onDestroy()
    }

    private fun notification(label: String): android.app.Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26 && nm?.getNotificationChannel(CHANNEL) == null) {
            nm?.createNotificationChannel(
                NotificationChannel(CHANNEL, "Playing", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shown while HRSLauncher waits for a game to close"
                    setShowBadge(false)
                }
            )
        }
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).setAction(ACTION_RETURN),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Playing $label")
            .setContentText("HRSLauncher opens again when you close it.")
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        const val ACTION_RETURN = "com.hrslauncher.action.RETURN_FROM_GAME"

        /** True while a game started from HRSLauncher is being watched. */
        @Volatile
        var running = false
            private set
        private const val EXTRA_PACKAGE = "package"
        private const val EXTRA_LABEL = "label"
        private const val EXTRA_LAUNCHED_AT = "launched_at"
        private const val CHANNEL = "session"
        private const val NOTIFICATION_ID = 7
        private const val POLL_MS = 400L
        private const val GRACE_MS = 900L
        private const val TAG = "SessionWatcher"
        private val gate = ForegroundGate()
        private const val ACTIVITY_STOPPED = 23 // UsageEvents.Event.ACTIVITY_STOPPED (API 29)
        private const val ACTIVITY_DESTROYED = 24 // Reported since API 29; the constant is hidden.

        fun start(context: Context, packageName: String, label: String, launchedAt: Long) {
            val intent = Intent(context, SessionWatcherService::class.java)
                .putExtra(EXTRA_PACKAGE, packageName)
                .putExtra(EXTRA_LABEL, label)
                .putExtra(EXTRA_LAUNCHED_AT, launchedAt)
            try {
                gate.requestStart()
                ContextCompat.startForegroundService(context, intent)
            } catch (e: Exception) {
                gate.onStartFailed()
                Log.w(TAG, "Couldn't start the session watcher", e)
            }
        }

        fun stop(context: Context) {
            gate.requestStop { context.stopService(Intent(context, SessionWatcherService::class.java)) }
        }

        fun hasUsageAccess(context: Context): Boolean {
            val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
            val mode = if (Build.VERSION.SDK_INT >= 29) {
                ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            } else {
                @Suppress("DEPRECATION")
                ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            }
            return mode == AppOpsManager.MODE_ALLOWED
        }

        fun canReopen(context: Context): Boolean = Settings.canDrawOverlays(context)

        fun usageAccessIntent(context: Context): Intent =
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${context.packageName}"))

        fun overlayIntent(context: Context): Intent =
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

        /** Packages showing the phone's home screen / Recents (the system launchers). */
        fun homeScreenPackages(context: Context): Set<String> {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            return context.packageManager.queryIntentActivities(intent, 0)
                // Skip Settings' "FallbackHome" (negative priority): opening Settings isn't leaving the game.
                .filter { it.priority >= 0 }
                .map { it.activityInfo.packageName }
                .filter { it != context.packageName }
                .toSet()
        }
    }
}
