package com.hrslauncher.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.SystemClock
import com.hrslauncher.HrsApp

/**
 * Facts about the game launch that hasn't been matched with a return to HRSLauncher yet (the
 * persisted [ActiveSession]), worked out from Android's usage history when Usage access is on.
 * Persisted, so the answers survive HRSLauncher's process being killed during a game.
 */
object GameSession {
    private const val ACTIVITY_STOPPED = 23 // UsageEvents.Event.ACTIVITY_STOPPED (API 29)
    private const val ACTIVITY_DESTROYED = 24 // Reported since API 29; the constant is hidden.
    private const val DEVICE_SHUTDOWN = 26 // UsageEvents.Event.DEVICE_SHUTDOWN (API 29)
    private const val LOOKBACK_MS = 6 * 60 * 60 * 1000L

    private fun repo(context: Context) = (context.applicationContext as HrsApp).repository

    private fun gamePackage(context: Context, s: ActiveSession): String? =
        repo(context).data.value.profiles.find { it.id == s.profileId }?.games?.find { it.id == s.gameId }?.packageName

    /** When the device last started, in wall-clock time. */
    fun bootTime(): Long = System.currentTimeMillis() - SystemClock.elapsedRealtime()

    /**
     * True while the player is (probably) in the game they started from HRSLauncher: the session
     * is open and, when Usage access allows checking, the game is the last app that was on screen.
     */
    fun inGame(context: Context): Boolean {
        val s = repo(context).data.value.session ?: return false
        val now = System.currentTimeMillis()
        if (now - s.startedAt > MAX_SESSION_MS || s.startedAt < bootTime()) return false
        if (!SessionWatcherService.hasUsageAccess(context)) return true
        val pkg = gamePackage(context, s) ?: return false
        val usage = context.getSystemService(UsageStatsManager::class.java) ?: return true
        val events = usage.queryEvents(maxOf(s.startedAt - 2_000, now - LOOKBACK_MS), now + 1)
        val event = UsageEvents.Event()
        var lastApp: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED && event.packageName != context.packageName) {
                lastApp = event.packageName
            }
        }
        return lastApp == null || lastApp == pkg
    }

    /**
     * How long the session's game was actually on screen between its launch and [now], from usage
     * events (needs Usage access); null when that can't be measured.
     */
    fun foregroundMs(context: Context, s: ActiveSession, now: Long = System.currentTimeMillis()): Long? {
        if (!SessionWatcherService.hasUsageAccess(context)) return null
        val pkg = gamePackage(context, s) ?: return null
        val usage = context.getSystemService(UsageStatsManager::class.java) ?: return null
        val events = usage.queryEvents(s.startedAt - 2_000, now + 1)
        val event = UsageEvents.Event()
        var shownSince = -1L
        var total = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val ts = event.timeStamp
            when {
                event.eventType == DEVICE_SHUTDOWN -> if (shownSince >= 0) {
                    total += ts - shownSince
                    shownSince = -1
                }
                event.packageName != pkg -> Unit
                event.eventType == UsageEvents.Event.ACTIVITY_RESUMED -> if (shownSince < 0) shownSince = maxOf(ts, s.startedAt)
                event.eventType == UsageEvents.Event.ACTIVITY_PAUSED ||
                    event.eventType == ACTIVITY_STOPPED ||
                    event.eventType == ACTIVITY_DESTROYED -> if (shownSince >= 0) {
                    total += ts - shownSince
                    shownSince = -1
                }
            }
        }
        if (shownSince >= 0) total += now - shownSince
        return total.coerceIn(0L, MAX_SESSION_MS)
    }
}
