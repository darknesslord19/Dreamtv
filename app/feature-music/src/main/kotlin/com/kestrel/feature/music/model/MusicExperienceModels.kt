// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.music.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

enum class MusicNavTab(val label: String) {
    HOME("Home"),
    LIBRARY("Library"),
    RADIO("Radio"),
    EXTENSIONS("Repo"),
    SEARCH("Search")
}

enum class MusicLibrarySection(val label: String) {
    SONGS("Songs"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    GENRES("Genres"),
    PLAYLISTS("Playlists"),
    RECENT("Recent"),
    DOWNLOADS("Downloads")
}

enum class MusicHomeSectionType(val title: String, val description: String) {
    QUICK_PLAY("Quick play", "Jump straight back into your top tracks"),
    RECENTLY_ADDED("Recently added", "Latest songs & library additions"),
    RECOMMENDED("Recommended", "Personalized mixes from active providers"),
    ALBUMS("Albums", "Saved & discovered albums"),
    ARTISTS("Artists", "Your favourite & trending artists"),
    PLAYLISTS("Playlists", "Curated & personal playlists"),
    RADIO("Radio picks", "Live stations matching your taste")
}

@Immutable
@Serializable
data class MusicHomeSectionConfig(
    val type: MusicHomeSectionType,
    val visible: Boolean = true,
    val order: Int = 0
)

@Immutable
@Serializable
data class MusicOnboardingState(
    val completed: Boolean = false,
    val favouriteArtists: List<String> = emptyList(),
    val preferredGenres: List<String> = emptyList(),
    val localMusicFolderUri: String? = null
)

@Immutable
@Serializable
data class RadioStation(
    val stationUuid: String,
    val name: String,
    val streamUrl: String,
    val faviconUrl: String = "",
    val country: String = "",
    val countryCode: String = "",
    val tags: String = "",
    val codec: String = "",
    val bitrateKbps: Int = 0,
    val votes: Int = 0,
    val isFavourite: Boolean = false
)

enum class MusicCoverShape(val label: String) {
    SHAPES("Shapes"),
    ROUNDED("Rounded"),
    CIRCLE("Circle")
}

enum class MusicDownloadCountMode(val label: String) {
    SONGS("Songs"),
    PERCENT("Percent"),
    OFF("Off")
}

enum class MusicCoverFadeDuration(val label: String, val durationMs: Int) {
    SHORT("Short", 180),
    MEDIUM("Medium", 350),
    LONG("Long", 600)
}

enum class MusicAppThemeStyle(val label: String) {
    MATERIAL("Material"),
    MORNYE("Mornye")
}

enum class MusicThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class HeadphoneAutoPlayMode(val label: String) {
    OFF("Off"),
    RECONNECT("Reconnect"),
    ALWAYS("Always")
}

enum class MusicCoverPresentation(val label: String) {
    CARD("Card"),
    FULL_SCREEN("Full screen")
}

enum class LyricsProviderSource(val label: String) {
    LRCLIB("LRCLIB"),
    ECHO_PROVIDER("Active Extension")
}

@Immutable
@Serializable
data class MusicSettingsState(
    // Appearance
    val appStyle: MusicAppThemeStyle = MusicAppThemeStyle.MATERIAL,
    val themeMode: MusicThemeMode = MusicThemeMode.SYSTEM,
    val softerBackground: Boolean = false,
    val amoledDark: Boolean = false,
    val dynamicColor: Boolean = false,
    val matchAppIconColor: Boolean = false,
    val glassClarity: Float = 0.72f,
    val fontScale: Float = 1.0f,
    val reducedMotion: Boolean = false,
    // Layout
    val uiScale: Float = 1.0f,
    val hideStatusBar: Boolean = false,
    val libraryGridView: Boolean = true,
    val continueListeningEnabled: Boolean = true,
    val recommendationsEnabled: Boolean = true,
    val radioTabEnabled: Boolean = true,
    // Player
    val coverPresentation: MusicCoverPresentation = MusicCoverPresentation.FULL_SCREEN,
    val coverFadeEnabled: Boolean = true,
    val coverFadeDuration: MusicCoverFadeDuration = MusicCoverFadeDuration.MEDIUM,
    val wholeCoverDisplay: Boolean = false,
    val compactPlayerWhenHidden: Boolean = false,
    val animatedArtwork: Boolean = true,
    val movingBackground: Boolean = true,
    val lockScreenArtwork: Boolean = true,
    val lockScreenControls: Boolean = true,
    // Playback
    val gaplessPlayback: Boolean = true,
    val autoMix: Boolean = false,
    val autoplayFromLibrary: Boolean = true,
    val personalizedAutoplay: Boolean = true,
    val musicHaptics: Boolean = true,
    val headphoneAutoPlay: HeadphoneAutoPlayMode = HeadphoneAutoPlayMode.OFF,
    val pauseWhenMuted: Boolean = true,
    val shuffleLibraryWhenEmpty: Boolean = true,
    val useExternalPlayer: Boolean = false,
    val externalPlayerPackage: String = "",
    // Lyrics
    val lyricsTextSizePercent: Int = 100,
    val keepScreenOnForLyrics: Boolean = true,
    val lyricsTimingOffsetMs: Int = 0,
    val lyricLineInPlayer: Boolean = true,
    val preferredLyricsLanguage: String = "System",
    val translationEnabled: Boolean = false,
    val lyricsSourcePriority: List<LyricsProviderSource> = listOf(
        LyricsProviderSource.ECHO_PROVIDER,
        LyricsProviderSource.LRCLIB
    ),
    // General & Notifications/Widgets
    val saveDownloadHistory: Boolean = true,
    val coverShape: MusicCoverShape = MusicCoverShape.SHAPES,
    val coverProgressColors: Boolean = true,
    val coversInNotifications: Boolean = true,
    val downloadCountMode: MusicDownloadCountMode = MusicDownloadCountMode.SONGS,
    val verificationBrowserInApp: Boolean = true,
    // Podcasts / Books / Backup / Stats privacy
    val recordListeningStats: Boolean = true,
    val checkNewEpisodes: Boolean = false,
    val downloadNewEpisodes: Boolean = false,
    val removeEpisodesAfterListen: Boolean = false,
    val backupIncludeHistory: Boolean = true,
    val backupIncludeExtensions: Boolean = true,
    val backupIncludeCredentials: Boolean = false,
    val backupAutomatic: Boolean = false,
    // Profile
    val profileName: String = "",
    val profileAvatarUri: String = ""
)

@Immutable
@Serializable
data class MusicListeningRecord(
    val trackId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String = "",
    val playedAtEpochMs: Long,
    val listenedSeconds: Long
)

@Immutable
data class MusicStatsBucket(
    val label: String,
    val totalSeconds: Long
)

@Immutable
data class MusicListeningStatsSummary(
    val rangeDays: Int,
    val totalSeconds: Long,
    val firstDayEpochMs: Long?,
    val buckets: List<MusicStatsBucket>,
    val topArtists: List<Pair<String, Long>>,
    val recentRecords: List<MusicListeningRecord>
)

enum class ExtensionCompatibility {
    COMPATIBLE,
    REQUIRES_MORNYE_RUNTIME,
    APP_VERSION_TOO_OLD,
    HASH_MISMATCH,
    INVALID_PACKAGE
}

enum class MusicExtensionCategoryFilter(val label: String) {
    ALL("All"),
    SONGS("Songs"),
    LYRICS("Lyrics"),
    NEW_MUSIC("New Music"),
    COVERS("Covers")
}

@Immutable
@Serializable
data class MornyeRegistryExtension(
    val id: String,
    val name: String,
    val displayName: String,
    val version: String,
    val description: String = "",
    val downloadUrl: String = "",
    val sha256: String = "",
    val iconUrl: String? = null,
    val category: String = "integration",
    val tags: List<String> = emptyList(),
    val updatedAt: String = "",
    val minAppVersion: String = ""
)

@Immutable
@Serializable
data class InstalledMornyeExtension(
    val id: String,
    val displayName: String,
    val version: String,
    val localPath: String,
    val sha256Verified: Boolean,
    val enabled: Boolean,
    val compatibility: ExtensionCompatibility,
    val missingRuntimeFeatures: List<String> = emptyList(),
    val compatibilityNote: String = ""
)

@Immutable
data class MusicRepoSource(
    val id: String,
    val name: String,
    val url: String,
    val isBuiltInDefault: Boolean = false
)
