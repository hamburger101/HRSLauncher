package com.hrslauncher.data

import android.content.Context
import android.util.Log
import androidx.core.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

/**
 * Single source of truth for profiles, their game libraries and settings.
 * Everything lives in one small JSON file that is rewritten atomically on each change.
 */
class LauncherRepository(context: Context) {
    private val app = context.applicationContext
    private val file = AtomicFile(File(context.filesDir, "launcher.json"))
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    /** The saved copy the library was brought back from at start-up, if launcher.json couldn't be used. */
    var recoveredFrom: LibraryCopy? = null
        private set

    private val _data = MutableStateFlow(load())
    val data: StateFlow<LauncherData> = _data.asStateFlow()

    init {
        // First start on a version with backups (or after a reinstall + restore): copy the library right away.
        if (!LibraryBackups.hasMirror(app)) {
            LibraryBackups.mirror(app, _data.value)
            LibraryBackups.snapshot(app, _data.value, "start")
        }
    }

    // AtomicFile keeps the previous version until a new one is fully written and synced to disk,
    // and falls back to it if a write was interrupted (power loss, crash).
    private fun load(): LauncherData {
        val exists = file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()
        if (exists) {
            try {
                return json.decodeFromString<LauncherData>(file.readFully().decodeToString())
            } catch (e: Exception) {
                Log.e(TAG, "launcher.json is unreadable; looking for a saved copy", e)
                // Keep the unreadable file (it may still be read leniently below, or by hand).
                file.baseFile.renameTo(File(file.baseFile.parentFile, "launcher.corrupt.${System.currentTimeMillis()}.json"))
            }
        }
        // Never start empty while a saved copy of the library exists: a snapshot, 1.1's
        // temporary file, or the unreadable file read leniently.
        val copy = LibraryBackups.copies(app).firstOrNull() ?: return LauncherData()
        Log.w(TAG, "Library restored from ${copy.file.name}")
        recoveredFrom = copy
        val restored = LibraryBackups.relinkImages(app, copy.data)
        write(restored)
        return restored
    }

    private fun write(data: LauncherData): Boolean {
        var out: java.io.FileOutputStream? = null
        return try {
            out = file.startWrite()
            out.write(json.encodeToString(LauncherData.serializer(), data).encodeToByteArray())
            file.finishWrite(out)
            true
        } catch (e: Exception) {
            out?.let { file.failWrite(it) }
            Log.e(TAG, "Failed to save launcher.json", e)
            false
        }
    }

    @Synchronized
    private fun update(transform: (LauncherData) -> LauncherData) {
        val old = _data.value
        val new = transform(old)
        if (new == old) return
        _data.value = new
        if (write(new)) {
            LibraryBackups.mirror(app, new)
            LibraryBackups.dailySnapshot(app, new)
        }
    }

    /** Replaces the whole library with a backup (after keeping a snapshot of the current one). */
    @Synchronized
    fun replaceAll(data: LauncherData) {
        LibraryBackups.snapshot(app, _data.value, "before-restore")
        _data.value = data
        if (write(data)) {
            LibraryBackups.mirror(app, data)
            LibraryBackups.snapshot(app, data, "restored")
        }
    }

    private fun updateProfile(profileId: String, transform: (Profile) -> Profile) = update { d ->
        d.copy(profiles = d.profiles.map { if (it.id == profileId) transform(it) else it })
    }

    private fun findGame(profileId: String, gameId: String): GameEntry? =
        _data.value.profiles.find { it.id == profileId }?.games?.find { it.id == gameId }

    // ---- Profiles ----

    /** Adds a profile (there's no limit on how many) and returns its id. */
    fun createProfile(name: String, avatarPath: String?, colorIndex: Int): String {
        val p = Profile(
            id = UUID.randomUUID().toString(),
            name = name,
            avatarPath = avatarPath,
            colorIndex = colorIndex,
            createdAt = System.currentTimeMillis(),
        )
        update { d -> d.copy(profiles = d.profiles + p) }
        return p.id
    }

    fun editProfile(id: String, name: String, avatarPath: String?, colorIndex: Int) {
        val old = _data.value.profiles.find { it.id == id } ?: return
        if (old.avatarPath != avatarPath) ImageStore.delete(old.avatarPath)
        updateProfile(id) { it.copy(name = name, avatarPath = avatarPath, colorIndex = colorIndex) }
    }

    fun deleteProfile(id: String) {
        val p = _data.value.profiles.find { it.id == id } ?: return
        ImageStore.delete(p.avatarPath)
        p.games.forEach {
            ImageStore.delete(it.iconPath)
            ImageStore.delete(it.backgroundPath)
        }
        update { d ->
            d.copy(
                profiles = d.profiles.filterNot { it.id == id },
                lastProfileId = d.lastProfileId.takeIf { it != id },
                session = d.session?.takeIf { it.profileId != id },
            )
        }
    }

    fun setLastProfile(id: String) = update { it.copy(lastProfileId = id) }

    // ---- Games ----

    /** Adds (packageName, label) pairs that aren't already in the library. Returns the new entry ids in order. */
    fun addGames(profileId: String, apps: List<Pair<String, String>>, category: Category): List<String> {
        val ids = mutableListOf<String>()
        val now = System.currentTimeMillis()
        updateProfile(profileId) { p ->
            val existing = p.games.map { it.packageName }.toSet()
            val added = apps.filter { it.first !in existing }
                .distinctBy { it.first }
                .mapIndexed { i, (pkg, label) ->
                    GameEntry(
                        id = UUID.randomUUID().toString(),
                        packageName = pkg,
                        name = label,
                        category = category,
                        addedAt = now - i,
                    )
                }
            ids += added.map { it.id }
            p.copy(games = p.games + added)
        }
        return ids
    }

    fun updateGame(profileId: String, game: GameEntry) {
        val old = findGame(profileId, game.id) ?: return
        if (old.iconPath != game.iconPath) ImageStore.delete(old.iconPath)
        if (old.backgroundPath != game.backgroundPath) ImageStore.delete(old.backgroundPath)
        updateProfile(profileId) { p -> p.copy(games = p.games.map { if (it.id == game.id) game else it }) }
    }

    fun removeGame(profileId: String, gameId: String) {
        val g = findGame(profileId, gameId) ?: return
        ImageStore.delete(g.iconPath)
        ImageStore.delete(g.backgroundPath)
        updateProfile(profileId) { p -> p.copy(games = p.games.filterNot { it.id == gameId }) }
    }

    // ---- Play sessions ----

    fun startSession(profileId: String, gameId: String) {
        val now = System.currentTimeMillis()
        update { d ->
            d.copy(
                session = ActiveSession(profileId, gameId, now),
                profiles = d.profiles.map { p ->
                    if (p.id != profileId) p else p.copy(games = p.games.map { g ->
                        if (g.id == gameId) g.copy(lastPlayedAt = now, launchCount = g.launchCount + 1) else g
                    })
                },
            )
        }
    }

    fun clearSession() = update { it.copy(session = null) }

    /**
     * Credits play time for the launch that just ended. [playedMs] is how long the game was on
     * screen when that could be measured. Otherwise the time since the launch counts, unless the
     * device was restarted since: then there's no telling how long it was played, so nothing is
     * added. Returns the game's id, if a session was open.
     */
    fun finishSession(playedMs: Long?): String? {
        val s = _data.value.session ?: return null
        val now = System.currentTimeMillis()
        val guess = if (s.startedAt < GameSession.bootTime()) 0L else now - s.startedAt
        val elapsed = (playedMs ?: guess).coerceIn(0L, MAX_SESSION_MS)
        update { d ->
            d.copy(
                session = null,
                profiles = d.profiles.map { p ->
                    if (p.id != s.profileId) p else p.copy(games = p.games.map { g ->
                        if (g.id == s.gameId) g.copy(playTimeMs = g.playTimeMs + elapsed, lastPlayedAt = now) else g
                    })
                },
            )
        }
        return s.gameId
    }

    fun updateSettings(transform: (LauncherSettings) -> LauncherSettings) =
        update { it.copy(settings = transform(it.settings)) }

    private companion object {
        const val TAG = "LauncherRepository"
    }
}
