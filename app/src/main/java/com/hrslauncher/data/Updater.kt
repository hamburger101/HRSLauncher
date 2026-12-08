package com.hrslauncher.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.IntentCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hrslauncher.HrsApp
import com.hrslauncher.MainActivity
import com.hrslauncher.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/** Whether HRSLauncher is the app on screen right now (kept by MainActivity). */
object AppVisibility {
    @Volatile
    var resumed = false
}

/** The update feed (`update.json`, attached to every GitHub release by release.sh). */
@Serializable
data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val apkUrl: String,
    val sha256: String,
    val notes: String = "",
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class Ready(val info: UpdateInfo) : UpdateState
    data class Installing(val info: UpdateInfo) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Self-updates from the GitHub releases of [REPO]. A newer version is downloaded in the
 * background and checked against its SHA-256; HRSLauncher then asks "Restart Now / Restart
 * Later". Restart Now installs it with PackageInstaller and reopens HRSLauncher. After Restart
 * Later it installs by itself (Android 12+, no confirmation tap) the next time HRSLauncher isn't
 * on screen and no game started from it is running. Older Android versions show the system's
 * "Update?" prompt.
 */
object Updater {
    const val REPO = "hamburger101/HRSLauncher"
    private const val FEED_URL = "https://github.com/$REPO/releases/latest/download/update.json"
    const val ACTION_INSTALL_UPDATE = "com.hrslauncher.action.INSTALL_UPDATE"
    private const val PREFS = "updater"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_REOPEN = "reopen_after_update"
    private const val KEY_SEEN_VERSION = "seen_version"
    private const val KEY_DEFERRED = "deferred_version"
    private const val CHANNEL = "updates"
    private const val NOTIFICATION_ID = 9
    private const val WORK_NAME = "hrs-update-check"
    private const val INSTALL_WORK_NAME = "hrs-update-install"
    private const val TAG = "Updater"

    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun installedVersionCode(context: Context): Long =
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))

    fun installedVersionName(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "?"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Checks twice a day in the background (when there's a network). */
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(12, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(10, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun checkedRecently(context: Context, withinMs: Long): Boolean =
        System.currentTimeMillis() - prefs(context).getLong(KEY_LAST_CHECK, 0) < withinMs

    /** "Restart Later": this version may install by itself once HRSLauncher isn't in use. */
    fun defer(context: Context, info: UpdateInfo) {
        prefs(context).edit().putLong(KEY_DEFERRED, info.versionCode).apply()
    }

    fun isDeferred(context: Context, info: UpdateInfo): Boolean =
        prefs(context).getLong(KEY_DEFERRED, 0) == info.versionCode

    /**
     * After a restart of HRSLauncher: an update downloaded earlier is ready again right away,
     * without asking the server (call off the main thread; it re-checks the file).
     */
    fun restoreDownloaded(context: Context) {
        if (_state.value !is UpdateState.Idle) return
        downloadedUpdate(context)?.let { _state.value = UpdateState.Ready(it) }
    }

    /** Returns the version name once after HRSLauncher was updated (for a "Updated to …" message). */
    fun consumeJustUpdated(context: Context): String? {
        val p = prefs(context)
        val current = installedVersionCode(context)
        val seen = p.getLong(KEY_SEEN_VERSION, 0)
        if (seen == current) return null
        p.edit().putLong(KEY_SEEN_VERSION, current).apply()
        return if (seen != 0L && current > seen) installedVersionName(context) else null
    }

    /** Looks for a newer release and downloads it. Returns the update once it's ready to install. */
    suspend fun checkAndDownload(context: Context): UpdateInfo? = mutex.withLock {
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            _state.value = UpdateState.Checking
            val info = try {
                json.decodeFromString<UpdateInfo>(readText(FEED_URL))
            } catch (e: Exception) {
                Log.w(TAG, "Update check failed", e)
                _state.value = UpdateState.Failed("Couldn't reach the update server.")
                return@withContext null
            }
            prefs(app).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
            if (info.versionCode <= installedVersionCode(app)) {
                updatesDir(app).listFiles()?.forEach { it.delete() }
                _state.value = UpdateState.UpToDate
                return@withContext null
            }
            val file = apkFile(app, info)
            if (!(file.exists() && sha256(file).equals(info.sha256, ignoreCase = true))) {
                updatesDir(app).listFiles()?.forEach { it.delete() }
                try {
                    download(info, file)
                } catch (e: Exception) {
                    Log.w(TAG, "Download failed", e)
                    file.delete()
                    _state.value = UpdateState.Failed("The download didn't finish. It will try again later.")
                    return@withContext null
                }
                if (!sha256(file).equals(info.sha256, ignoreCase = true)) {
                    file.delete()
                    _state.value = UpdateState.Failed("The downloaded update was damaged. It will try again later.")
                    return@withContext null
                }
            }
            runCatching { infoFile(app).writeText(json.encodeToString(UpdateInfo.serializer(), info)) }
            _state.value = UpdateState.Ready(info)
            info
        }
    }

    /**
     * The update already downloaded and verified, if it's still newer than this version. Needs no
     * network: a backgrounded app may not get any (Android restricts it), and an update the player
     * put off must still install then.
     */
    fun downloadedUpdate(context: Context): UpdateInfo? {
        val app = context.applicationContext
        val info = runCatching { json.decodeFromString<UpdateInfo>(infoFile(app).readText()) }.getOrNull() ?: return null
        if (info.versionCode <= installedVersionCode(app)) return null
        val file = apkFile(app, info)
        return info.takeIf { file.exists() && sha256(file).equals(it.sha256, ignoreCase = true) }
    }

    /** True when an update can go in now without interrupting anyone and without a confirmation tap. */
    fun canInstallQuietly(context: Context): Boolean =
        Build.VERSION.SDK_INT >= 31 &&
            context.packageManager.canRequestPackageInstalls() &&
            !AppVisibility.resumed &&
            !SessionWatcherService.running &&
            !GameSession.inGame(context)

    /**
     * Installs a downloaded update. HRSLauncher closes while Android replaces it; with [reopen]
     * it opens again afterwards (when the user started the update from inside the app).
     */
    fun install(context: Context, info: UpdateInfo, reopen: Boolean): Boolean {
        val app = context.applicationContext
        val file = apkFile(app, info)
        if (!file.exists()) return false
        // Before anything is replaced: a snapshot of the library, and the backup file in Downloads,
        // which even survives uninstalling.
        val library = (app as HrsApp).repository.data.value
        LibraryBackups.snapshot(app, library, "before-update-${info.versionName}")
        LibraryBackups.exportIfChanged(app, library)
        val installer = app.packageManager.packageInstaller
        var sessionId = -1
        return try {
            prefs(app).edit().putBoolean(KEY_REOPEN, reopen).commit()
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(app.packageName)
                if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                file.inputStream().use { input ->
                    session.openWrite("base.apk", 0, file.length()).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
                val intent = Intent(app, UpdateResultReceiver::class.java).putExtra(EXTRA_VERSION, info.versionName)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                session.commit(PendingIntent.getBroadcast(app, sessionId, intent, flags).intentSender)
            }
            _state.value = UpdateState.Installing(info)
            true
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't start the update install", e)
            if (sessionId != -1) runCatching { installer.abandonSession(sessionId) }
            clearReopen(app)
            _state.value = UpdateState.Failed("Couldn't install the update.")
            false
        }
    }

    /** Installs a ready update a few minutes from now, if HRSLauncher still isn't in use by then. */
    fun scheduleQuietInstall(context: Context) {
        val request = OneTimeWorkRequestBuilder<UpdateWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(5, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(INSTALL_WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    internal fun clearReopen(context: Context) {
        prefs(context).edit().putBoolean(KEY_REOPEN, false).apply()
    }

    /** Called by the new version after an update: reopen HRSLauncher if the user was in it. */
    fun takeReopenRequest(context: Context): Boolean {
        val p = prefs(context)
        val reopen = p.getBoolean(KEY_REOPEN, false)
        if (reopen) p.edit().putBoolean(KEY_REOPEN, false).apply()
        return reopen
    }

    internal fun onInstallStopped(info: UpdateInfo?, message: String?) {
        _state.value = when {
            message != null -> UpdateState.Failed(message)
            info != null -> UpdateState.Ready(info)
            else -> UpdateState.Idle
        }
    }

    /** "Update ready" notification for when Android needs a tap and HRSLauncher isn't on screen. */
    fun notifyReady(context: Context, versionName: String) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Updates", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            context, 2,
            Intent(context, MainActivity::class.java).setAction(ACTION_INSTALL_UPDATE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("HRSLauncher update available")
            .setContentText("Version $versionName is ready. Tap to restart and update.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(NOTIFICATION_ID, n) }
    }

    fun cancelNotification(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
    }

    // Not in filesDir: an APK has no business in Android's backups of HRSLauncher's data.
    private fun updatesDir(context: Context) = File(context.noBackupFilesDir, "updates").apply { mkdirs() }

    private fun apkFile(context: Context, info: UpdateInfo) = File(updatesDir(context), "HRSLauncher-${info.versionCode}.apk")

    private fun infoFile(context: Context) = File(updatesDir(context), "update.json")

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "HRSLauncher-Updater")
            setRequestProperty("Cache-Control", "no-cache")
        }

    private fun readText(url: String): String {
        val c = open(url)
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun download(info: UpdateInfo, target: File) {
        val c = open(info.apkUrl)
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            val total = c.contentLengthLong.takeIf { it > 0 }
            val tmp = File(target.parentFile, target.name + ".part")
            c.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var lastReport = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total != null && done - lastReport > 256 * 1024) {
                            lastReport = done
                            _state.value = UpdateState.Downloading(info, done.toFloat() / total)
                        }
                    }
                }
            }
            if (!tmp.renameTo(target)) error("Couldn't save the update")
        } finally {
            c.disconnect()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    internal const val EXTRA_VERSION = "com.hrslauncher.extra.UPDATE_VERSION"
}

/**
 * Background check, twice a day: downloads updates. HRSLauncher asks before installing one; an
 * update the user put off with "Restart Later" installs here once nobody is using HRSLauncher.
 */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        // With automatic updates off, nothing is checked or downloaded in the background.
        if (!(app as HrsApp).repository.data.value.settings.autoUpdate) return Result.success()
        // An update the player put off with Restart Later installs from the copy already downloaded.
        Updater.downloadedUpdate(app)?.takeIf { Updater.isDeferred(app, it) }?.let { waiting ->
            if (Updater.canInstallQuietly(app)) Updater.install(app, waiting, reopen = false)
            return Result.success()
        }
        val info = Updater.checkAndDownload(app)
            // No connection after all (Android may cut a backgrounded app off): try again in a while.
            ?: return if (Updater.state.value is UpdateState.Failed) Result.retry() else Result.success()
        val deferred = Updater.isDeferred(app, info)
        when {
            deferred && Updater.canInstallQuietly(app) -> Updater.install(app, info, reopen = false)
            // Not asked yet: HRSLauncher asks when it's next on screen (the notification opens it).
            !deferred && !AppVisibility.resumed -> Updater.notifyReady(app, info.versionName)
            // Otherwise it's installed on a later run, once HRSLauncher and its games aren't in use.
        }
        return Result.success()
    }
}

/** Result of an update install session. */
class UpdateResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val version = intent.getStringExtra(Updater.EXTRA_VERSION) ?: ""
        val ready = (Updater.state.value as? UpdateState.Installing)?.info
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                Updater.onInstallStopped(ready, null)
                if (confirm != null && AppVisibility.resumed) {
                    // HRSLauncher is on screen: show Android's "Update?" prompt right away.
                    runCatching { context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                } else {
                    Updater.notifyReady(context, version)
                }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.onInstallStopped(null, null)
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                Updater.clearReopen(context)
                Updater.onInstallStopped(ready, null)
            }
            else -> {
                Updater.clearReopen(context)
                Log.w("Updater", "Update failed: ${intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)}")
                Updater.onInstallStopped(
                    null,
                    if (status == PackageInstaller.STATUS_FAILURE_CONFLICT || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE) {
                        "This update can't replace the installed HRSLauncher. Don't uninstall it yet: back up your library " +
                            "first (Settings → Back Up Library)."
                    } else {
                        "The update couldn't be installed."
                    },
                )
            }
        }
    }
}
