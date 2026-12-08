package com.hrslauncher.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.core.content.IntentCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import java.io.File

data class ApkMeta(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val file: File,
)

sealed interface InstallEvent {
    data class NeedsUserAction(val intent: Intent) : InstallEvent
    data class Success(val packageName: String?) : InstallEvent
    data object Canceled : InstallEvent
    data class Failed(val message: String) : InstallEvent
}

/** Install results travel from the receiver to the activity through this buffered channel. */
object InstallEvents {
    val channel = Channel<InstallEvent>(Channel.UNLIMITED)
}

/** "Browse APK" support: read an APK picked from storage and install it with PackageInstaller. */
object ApkInstaller {
    const val EXTRA_TARGET = "com.hrslauncher.extra.TARGET_PACKAGE"
    private const val TAG = "ApkInstaller"

    suspend fun read(context: Context, uri: Uri): ApkMeta? = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "apk").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, "pending_${System.currentTimeMillis()}.apk")
            val copied = context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { input.copyTo(it) }
            }
            if (copied == null) return@withContext null
            val pm = context.packageManager
            val info = pm.getPackageArchiveInfo(file.absolutePath, 0) ?: return@withContext null
            val ai = info.applicationInfo ?: return@withContext null
            // Needed so the label/icon resolve from the archive itself.
            ai.sourceDir = file.absolutePath
            ai.publicSourceDir = file.absolutePath
            ApkMeta(info.packageName, ai.loadLabel(pm).toString(), info.versionName, file)
        } catch (e: Exception) {
            Log.e(TAG, "Couldn't read APK", e)
            null
        }
    }

    fun install(context: Context, meta: ApkMeta) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(meta.packageName)
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
            meta.file.inputStream().use { input ->
                session.openWrite("base.apk", 0, meta.file.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val intent = Intent(context, InstallResultReceiver::class.java).putExtra(EXTRA_TARGET, meta.packageName)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, sessionId, intent, flags)
            session.commit(pending.intentSender)
            }
        } catch (e: Exception) {
            // Don't leave a half-written session (and its staged bytes) behind.
            runCatching { installer.abandonSession(sessionId) }
            throw e
        }
    }
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val event = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java)
                    ?.let { InstallEvent.NeedsUserAction(it) }
                    ?: InstallEvent.Failed("The system installer couldn't be opened.")
            PackageInstaller.STATUS_SUCCESS -> InstallEvent.Success(intent.getStringExtra(ApkInstaller.EXTRA_TARGET))
            PackageInstaller.STATUS_FAILURE_ABORTED -> InstallEvent.Canceled
            else -> InstallEvent.Failed(
                intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Install failed (code $status)."
            )
        }
        InstallEvents.channel.trySend(event)
    }
}
