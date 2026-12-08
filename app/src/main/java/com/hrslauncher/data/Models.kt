package com.hrslauncher.data

import kotlinx.serialization.Serializable

/** Longest single play session we credit, in case the launcher never saw the game exit. */
const val MAX_SESSION_MS = 12L * 60 * 60 * 1000

@Serializable
enum class Category { GAME, MEDIA }

/** An app the user added to a profile's library, with their customizations. */
@Serializable
data class GameEntry(
    val id: String,
    val packageName: String,
    val name: String,
    val description: String = "",
    val iconPath: String? = null,
    val backgroundPath: String? = null,
    val category: Category = Category.GAME,
    val addedAt: Long = 0L,
    val lastPlayedAt: Long = 0L,
    val playTimeMs: Long = 0L,
    val launchCount: Int = 0,
) {
    /** PS5 order: most recently played (or newly added) first. */
    val recency: Long get() = maxOf(lastPlayedAt, addedAt)
}

@Serializable
data class Profile(
    val id: String,
    val name: String,
    val avatarPath: String? = null,
    val colorIndex: Int = 0,
    val createdAt: Long = 0L,
    val games: List<GameEntry> = emptyList(),
) {
    fun gamesIn(category: Category): List<GameEntry> =
        games.filter { it.category == category }.sortedByDescending { it.recency }
}

/** A launch that hasn't been matched with a return to the launcher yet. */
@Serializable
data class ActiveSession(val profileId: String, val gameId: String, val startedAt: Long)

@Serializable
data class LauncherSettings(
    val sounds: Boolean = true,
    val use24h: Boolean = false,
    /** "AUTO" (detect from the controller in use) or a PadFamily name. Drives button icons and default layout. */
    val controllerType: String = "AUTO",
    /** Custom button assignments per controller family: family -> (PadButton name -> Android key code). */
    val buttonMaps: Map<String, Map<String, Int>> = emptyMap(),
    /** Look of the launcher: a UiTemplate name (PS5, SWITCH_INSPIRED, SWITCH). */
    val uiTemplate: String = "PS5",
    /** Reopen HRSLauncher when a game started from it is closed (like a PC game launcher). */
    val returnAfterPlaying: Boolean = true,
    /** The one-time "come back after playing" permission prompt was answered. */
    val returnPromptDone: Boolean = false,
    /** When HRSLauncher opens by itself: an AutoOpen name (OFF, STARTUP, UNLOCK). */
    val autoOpen: String = "STARTUP",
    /** Install updates from GitHub by themselves while HRSLauncher isn't in use. */
    val autoUpdate: Boolean = true,
)

@Serializable
data class LauncherData(
    val profiles: List<Profile> = emptyList(),
    val lastProfileId: String? = null,
    val session: ActiveSession? = null,
    val settings: LauncherSettings = LauncherSettings(),
)
