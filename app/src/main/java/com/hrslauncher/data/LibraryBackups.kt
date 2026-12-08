package com.hrslauncher.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A saved copy of the library that could replace the current one. */
data class LibraryCopy(val file: File, val data: LauncherData, val savedAt: Long) {
    val users: Int get() = data.profiles.size
    val apps: Int get() = data.appCount
}

val LauncherData.appCount: Int get() = profiles.sumOf { it.games.size }

/**
 * Keeps the library (users, their games and apps, settings, pictures) safe:
 * - Snapshots inside HRSLauncher's own storage, taken before every update and once a day. They
 *   survive updates, and start-up falls back to them if launcher.json can't be read.
 * - A backup file in Downloads/HRSLauncher (Android 10+), refreshed before every update and
 *   whenever HRSLauncher is left after a change. Uninstalling deletes everything else, so this is
 *   what "Restore Backup" on the welcome screen reads after a reinstall.
 */
object LibraryBackups {
    private const val TAG = "LibraryBackups"
    private const val KEEP = 10
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    const val EXPORT_NAME = "HRSLauncher-backup.zip"
    const val EXPORT_FOLDER = "Download/HRSLauncher"
    private const val PREFS = "backups"
    private const val KEY_EXPORT_URI = "export_uri"
    private const val KEY_EXPORTED_HASH = "exported_hash"
    private const val KEY_DISMISSED = "dismissed_offer"

    /** Reads copies written by any version, even with fields it doesn't know or odd values. */
    private val lenient = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun snapshotDir(context: Context) = File(context.filesDir, "backups").apply { mkdirs() }

    fun imagesDir(context: Context) = File(context.filesDir, "images").apply { mkdirs() }

    fun decode(text: String): LauncherData? = runCatching { lenient.decodeFromString<LauncherData>(text) }.getOrNull()

    private fun encode(data: LauncherData) = lenient.encodeToString(LauncherData.serializer(), data)

    // ---- Snapshots in HRSLauncher's storage ----

    /**
     * Saves a copy of [data]. A library with no apps isn't saved: if the library was ever emptied by
     * mistake, copies of the empty one mustn't push the good copies out.
     */
    fun snapshot(context: Context, data: LauncherData, tag: String) {
        if (data.appCount == 0) return
        runCatching {
            val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            File(snapshotDir(context), "launcher-$stamp-$tag.json").writeText(encode(data))
            snapshotDir(context).listFiles { f -> f.name.startsWith("launcher-") }.orEmpty()
                .sortedByDescending { it.lastModified() }
                .drop(KEEP)
                .forEach { it.delete() }
        }.onFailure { Log.w(TAG, "Snapshot failed", it) }
    }

    /**
     * A copy of the library as last saved, refreshed with every change (written aside, then
     * renamed into place, so a cut-off write never leaves it half-written).
     */
    fun mirror(context: Context, data: LauncherData) {
        if (data.appCount == 0) return
        runCatching {
            val dir = snapshotDir(context)
            val tmp = File(dir, "latest.json.part")
            tmp.writeText(encode(data))
            if (!tmp.renameTo(File(dir, "latest.json"))) tmp.delete()
        }.onFailure { Log.w(TAG, "Mirror failed", it) }
    }

    fun hasMirror(context: Context): Boolean = File(snapshotDir(context), "latest.json").exists()

    /** A snapshot a day, taken after a change. */
    fun dailySnapshot(context: Context, data: LauncherData) {
        val newest = snapshotDir(context).listFiles { f -> f.name.startsWith("launcher-") }.orEmpty().maxOfOrNull { it.lastModified() } ?: 0L
        if (System.currentTimeMillis() - newest > DAY_MS) snapshot(context, data, "daily")
    }

    /**
     * Every readable saved copy, newest first: snapshots, the temporary file version 1.1 wrote
     * through, and files that an earlier start-up couldn't read (set aside as launcher.corrupt…).
     */
    fun copies(context: Context): List<LibraryCopy> {
        val files = snapshotDir(context).listFiles().orEmpty().toList() +
            context.filesDir.listFiles { f -> f.name.startsWith("launcher.corrupt") || f.name == "launcher.json.tmp" }.orEmpty()
        // (snapshotDir holds latest.json, the daily and before-update snapshots; .part files never parse.)
        return files.mapNotNull { f ->
            runCatching { decode(f.readText()) }.getOrNull()
                ?.takeIf { it.profiles.isNotEmpty() }
                ?.let { LibraryCopy(f, it, f.lastModified()) }
        }.sortedByDescending { it.savedAt }
    }

    /**
     * When the library has no apps at all (it looks erased) but a saved copy has some: the newest
     * such copy, unless the player already said no to it. Removing games on purpose never triggers this.
     */
    fun recoveryOffer(context: Context, current: LauncherData): LibraryCopy? {
        if (current.appCount > 0) return null
        val best = copies(context).firstOrNull { it.apps > 0 } ?: return null
        if (prefs(context).getString(KEY_DISMISSED, null) == offerKey(best)) return null
        return best
    }

    /** "Not Now" applies to that one copy; a later copy is offered again. */
    fun dismissOffer(context: Context, copy: LibraryCopy) {
        prefs(context).edit().putString(KEY_DISMISSED, offerKey(copy)).apply()
    }

    private fun offerKey(copy: LibraryCopy) = "${copy.file.name}@${copy.savedAt}"

    // ---- Backup file in Downloads (survives uninstalling) ----

    /** Writes Downloads/HRSLauncher/HRSLauncher-backup.zip if the library changed since the last time. */
    fun exportIfChanged(context: Context, data: LauncherData): Boolean {
        if (data.profiles.isEmpty()) return false
        val hash = encode(data).hashCode().toString()
        if (prefs(context).getString(KEY_EXPORTED_HASH, null) == hash) return true
        return export(context, data).also { ok -> if (ok) prefs(context).edit().putString(KEY_EXPORTED_HASH, hash).apply() }
    }

    /** Android 10+ only: older versions need a storage permission (the player can still use Back Up Library). */
    fun export(context: Context, data: LauncherData): Boolean {
        if (Build.VERSION.SDK_INT < 29 || data.profiles.isEmpty()) return false
        val resolver = context.contentResolver
        val p = prefs(context)
        return runCatching {
            // Rewrite our own file when it's still there; after a reinstall (or if it was deleted) make a new one.
            val known = p.getString(KEY_EXPORT_URI, null)?.let(Uri::parse)
            val out = known?.let { runCatching { resolver.openOutputStream(it, "wt") }.getOrNull() } ?: run {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, EXPORT_NAME)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/HRSLauncher")
                }
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("No Downloads")
                p.edit().putString(KEY_EXPORT_URI, uri.toString()).apply()
                resolver.openOutputStream(uri, "wt")
            } ?: error("Can't write the backup")
            out.use { writeZip(context, data, it) }
            true
        }.getOrElse {
            Log.w(TAG, "Backup to Downloads failed", it)
            false
        }
    }

    /** Writes a backup to a file the player picked. */
    fun exportTo(context: Context, uri: Uri, data: LauncherData): Boolean = runCatching {
        context.contentResolver.openOutputStream(uri, "wt")!!.use { writeZip(context, data, it) }
        true
    }.getOrElse {
        Log.w(TAG, "Backup to file failed", it)
        false
    }

    private fun writeZip(context: Context, data: LauncherData, out: java.io.OutputStream) {
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("launcher.json"))
            zip.write(encode(data).encodeToByteArray())
            zip.closeEntry()
            imagesDir(context).listFiles().orEmpty().filter { it.isFile }.forEach { img ->
                zip.putNextEntry(ZipEntry("images/${img.name}"))
                img.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Reads a backup file (the .zip from Downloads, or a bare launcher.json). Its pictures are
     * copied into HRSLauncher's storage and the library is pointed at them. Null if it isn't a backup.
     */
    fun readBackup(context: Context, uri: Uri): LauncherData? = runCatching {
        val bytes = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
        val isZip = bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (!isZip) return@runCatching decode(bytes.decodeToString())?.let { relinkImages(context, it) }
        var json: String? = null
        ZipInputStream(bytes.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                when {
                    entry.name == "launcher.json" -> json = zip.readAll().decodeToString()
                    entry.name.startsWith("images/") && !entry.isDirectory -> {
                        val name = File(entry.name).name
                        // Only plain file names: nothing in a backup may write outside the images folder.
                        if (name.isNotBlank() && !name.contains("..")) File(imagesDir(context), name).writeBytes(zip.readAll())
                    }
                }
            }
        }
        json?.let(::decode)?.let { relinkImages(context, it) }
    }.getOrElse {
        Log.w(TAG, "Couldn't read backup", it)
        null
    }

    private fun InputStream.readAll(): ByteArray = ByteArrayOutputStream().also { copyTo(it) }.toByteArray()

    /** Points every picture at HRSLauncher's images folder (by file name); a missing one falls back to the app's own art. */
    fun relinkImages(context: Context, data: LauncherData): LauncherData {
        val dir = imagesDir(context)
        fun fix(path: String?): String? = path?.let { File(dir, File(it).name) }?.takeIf { it.exists() }?.absolutePath
        return data.copy(
            profiles = data.profiles.map { p ->
                p.copy(
                    avatarPath = fix(p.avatarPath),
                    games = p.games.map { g -> g.copy(iconPath = fix(g.iconPath), backgroundPath = fix(g.backgroundPath)) },
                )
            },
        )
    }
}
