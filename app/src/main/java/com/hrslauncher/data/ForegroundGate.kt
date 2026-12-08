package com.hrslauncher.data

/**
 * Start/stop bookkeeping for a foreground service. Android kills the whole app if a service
 * started with startForegroundService() is stopped before it has called startForeground(), and
 * a start and a stop can easily arrive back to back (a broadcast starts it while the screen that
 * just opened stops it). A stop that arrives while a start is still pending is therefore
 * remembered and carried out by the service itself, right after it has gone foreground.
 * All calls happen on the main thread.
 */
class ForegroundGate {
    private var pending = false
    private var started = false
    private var cancelled = false

    /** Call just before startForegroundService(). */
    fun requestStart() {
        pending = true
        cancelled = false
    }

    /** Call in onStartCommand right after startForeground(). Returns false when the service should stop again. */
    fun onStarted(): Boolean {
        pending = false
        started = true
        val keep = !cancelled
        cancelled = false
        return keep
    }

    /** startForegroundService() threw: nothing is pending after all. */
    fun onStartFailed() {
        pending = false
        cancelled = false
    }

    fun onDestroyed() {
        started = false
    }

    /** Stops the service now if that's safe, otherwise as soon as it has started. */
    fun requestStop(stop: () -> Unit) {
        when {
            pending -> cancelled = true
            started -> stop()
        }
    }
}
