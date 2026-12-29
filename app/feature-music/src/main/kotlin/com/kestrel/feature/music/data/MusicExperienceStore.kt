// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.music.data

import android.content.Context
import com.kestrel.feature.music.model.MusicHomeSectionConfig
import com.kestrel.feature.music.model.MusicHomeSectionType
import com.kestrel.feature.music.model.MusicListeningRecord
import com.kestrel.feature.music.model.MusicListeningStatsSummary
import com.kestrel.feature.music.model.MusicOnboardingState
import com.kestrel.feature.music.model.MusicSettingsState
import com.kestrel.feature.music.model.MusicStatsBucket
import com.kestrel.feature.music.model.RadioStation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persistent storage for the Music experience:
 * - Onboarding choices & Edit Home section order/visibility
 * - Radio favourites & recently played stations
 * - Real listening statistics (never fabricated; supports clear-history & privacy toggle)
 * - Complete Music Settings state
 * - Real cache size inspection & clearing
 */
@Singleton
class MusicExperienceStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    companion object {
        private const val PREFS = "kizaku_music_experience_prefs"
        private const val KEY_SETTINGS = "music_settings_json"
        private const val KEY_ONBOARDING = "music_onboarding_json"
        private const val KEY_HOME_SECTIONS = "music_home_sections_json"
        private const val KEY_RADIO_FAVS = "music_radio_favs_json"
        private const val KEY_RADIO_RECENT = "music_radio_recent_json"
        private const val KEY_STATS_HISTORY = "music_listening_history_json"
        private const val MAX_HISTORY_ENTRIES = 2000

        fun defaultHomeSections(): List<MusicHomeSectionConfig> =
            MusicHomeSectionType.entries.mapIndexed { idx, type ->
                MusicHomeSectionConfig(type = type, visible = true, order = idx)
            }
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<MusicSettingsState> = _settings.asStateFlow()

    private val _onboarding = MutableStateFlow(loadOnboarding())
    val onboarding: StateFlow<MusicOnboardingState> = _onboarding.asStateFlow()

    private val _homeSections = MutableStateFlow(loadHomeSections())
    val homeSections: StateFlow<List<MusicHomeSectionConfig>> = _homeSections.asStateFlow()

    private val _favouriteStations = MutableStateFlow(loadRadioList(KEY_RADIO_FAVS))
    val favouriteStations: StateFlow<List<RadioStation>> = _favouriteStations.asStateFlow()

    private val _recentStations = MutableStateFlow(loadRadioList(KEY_RADIO_RECENT))
    val recentStations: StateFlow<List<RadioStation>> = _recentStations.asStateFlow()

    private val _listeningHistory = MutableStateFlow(loadHistory())
    val listeningHistory: StateFlow<List<MusicListeningRecord>> = _listeningHistory.asStateFlow()

    fun updateSettings(transform: (MusicSettingsState) -> MusicSettingsState) {
        _settings.update { cur ->
            transform(cur).also { next ->
                prefs.edit().putString(KEY_SETTINGS, json.encodeToString(next)).apply()
            }
        }
    }

    fun updateOnboarding(transform: (MusicOnboardingState) -> MusicOnboardingState) {
        _onboarding.update { cur ->
            transform(cur).also { next ->
                prefs.edit().putString(KEY_ONBOARDING, json.encodeToString(next)).apply()
            }
        }
    }

    fun saveHomeSections(sections: List<MusicHomeSectionConfig>) {
        val normalized = sections.sortedBy { it.order }.mapIndexed { idx, s -> s.copy(order = idx) }
        _homeSections.value = normalized
        prefs.edit().putString(KEY_HOME_SECTIONS, json.encodeToString(normalized)).apply()
    }

    fun moveHomeSection(fromIndex: Int, toIndex: Int) {
        val list = _homeSections.value.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        saveHomeSections(list.mapIndexed { idx, s -> s.copy(order = idx) })
    }

    fun toggleHomeSectionVisibility(type: MusicHomeSectionType) {
        saveHomeSections(_homeSections.value.map { if (it.type == type) it.copy(visible = !it.visible) else it })
    }

    fun toggleFavouriteStation(station: RadioStation): Boolean {
        val exists = _favouriteStations.value.any { it.stationUuid == station.stationUuid }
        val next = if (exists) {
            _favouriteStations.value.filterNot { it.stationUuid == station.stationUuid }
        } else {
            listOf(station.copy(isFavourite = true)) + _favouriteStations.value
        }
        _favouriteStations.value = next
        prefs.edit().putString(KEY_RADIO_FAVS, json.encodeToString(next)).apply()
        return !exists
    }

    fun recordStationPlayed(station: RadioStation) {
        val next = (listOf(station) + _recentStations.value.filterNot { it.stationUuid == station.stationUuid }).take(30)
        _recentStations.value = next
        prefs.edit().putString(KEY_RADIO_RECENT, json.encodeToString(next)).apply()
    }

    fun recordListeningProgress(
        trackId: String,
        title: String,
        artist: String,
        thumbnailUrl: String,
        listenedSeconds: Long
    ) {
        if (!_settings.value.recordListeningStats || listenedSeconds <= 0L) return
        val entry = MusicListeningRecord(
            trackId = trackId,
            title = title,
            artist = artist.ifBlank { "Unknown Artist" },
            thumbnailUrl = thumbnailUrl,
            playedAtEpochMs = System.currentTimeMillis(),
            listenedSeconds = listenedSeconds
        )
        val next = (listOf(entry) + _listeningHistory.value).take(MAX_HISTORY_ENTRIES)
        _listeningHistory.value = next
        prefs.edit().putString(KEY_STATS_HISTORY, json.encodeToString(next)).apply()
    }

    fun clearListeningHistory() {
        _listeningHistory.value = emptyList()
        prefs.edit().remove(KEY_STATS_HISTORY).apply()
    }

    fun computeStats(rangeDays: Int): MusicListeningStatsSummary {
        val records = _listeningHistory.value
        val now = System.currentTimeMillis()
        val cutoff = now - rangeDays * 86_400_000L
        val filtered = records.filter { it.playedAtEpochMs >= cutoff }
        val total = filtered.sumOf { it.listenedSeconds }
        val firstDay = records.minOfOrNull { it.playedAtEpochMs }

        val cal = Calendar.getInstance()
        val dayFmt = SimpleDateFormat("EEE", Locale.US)
        val monthFmt = SimpleDateFormat("MMM", Locale.US)

        val buckets = if (rangeDays <= 7) {
            (6 downTo 0).map { offset ->
                val dayCal = (cal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, -offset)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val startMs = dayCal.timeInMillis
                val endMs = startMs + 86_400_000L
                val secs = filtered.filter { it.playedAtEpochMs in startMs until endMs }.sumOf { it.listenedSeconds }
                val label = if (offset == 0) "Today" else dayFmt.format(Date(startMs))
                MusicStatsBucket(label = label, totalSeconds = secs)
            }
        } else if (rangeDays <= 30) {
            (4 downTo 0).map { weekOffset ->
                val endMs = now - weekOffset * 6L * 86_400_000L
                val startMs = endMs - 6L * 86_400_000L
                val secs = filtered.filter { it.playedAtEpochMs in startMs until endMs }.sumOf { it.listenedSeconds }
                MusicStatsBucket(label = "W${5 - weekOffset}", totalSeconds = secs)
            }
        } else {
            (11 downTo 0).map { mOffset ->
                val mCal = (cal.clone() as Calendar).apply {
                    add(Calendar.MONTH, -mOffset)
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val startMs = mCal.timeInMillis
                mCal.add(Calendar.MONTH, 1)
                val endMs = mCal.timeInMillis
                val secs = filtered.filter { it.playedAtEpochMs in startMs until endMs }.sumOf { it.listenedSeconds }
                MusicStatsBucket(label = monthFmt.format(Date(startMs)), totalSeconds = secs)
            }
        }

        val topArtists = filtered
            .groupBy { it.artist }
            .mapValues { (_, list) -> list.sumOf { it.listenedSeconds } }
            .entries
            .sortedByDescending { it.value }
            .take(5)
            .map { it.key to it.value }

        return MusicListeningStatsSummary(
            rangeDays = rangeDays,
            totalSeconds = total,
            firstDayEpochMs = firstDay,
            buckets = buckets,
            topArtists = topArtists,
            recentRecords = filtered.take(40)
        )
    }

    fun getAppCacheBytes(): Long = directorySize(context.cacheDir)

    fun getCoverCacheBytes(): Long = directorySize(File(context.cacheDir, "image_cache"))

    fun clearAllCaches(): Long {
        val before = getAppCacheBytes()
        context.cacheDir.listFiles()?.forEach { child ->
            if (!child.name.contains("torrent")) {
                runCatching { child.deleteRecursively() }
            }
        }
        return before
    }

    fun clearCoverCache(): Long {
        val dir = File(context.cacheDir, "image_cache")
        val before = directorySize(dir)
        runCatching { dir.deleteRecursively() }
        return before
    }

    private fun directorySize(dir: File): Long {
        if (!dir.exists()) return 0L
        var sum = 0L
        dir.walkTopDown().forEach { if (it.isFile) sum += it.length() }
        return sum
    }

    private fun loadSettings(): MusicSettingsState =
        prefs.getString(KEY_SETTINGS, null)?.let {
            runCatching { json.decodeFromString<MusicSettingsState>(it) }.getOrNull()
        } ?: MusicSettingsState()

    private fun loadOnboarding(): MusicOnboardingState =
        prefs.getString(KEY_ONBOARDING, null)?.let {
            runCatching { json.decodeFromString<MusicOnboardingState>(it) }.getOrNull()
        } ?: MusicOnboardingState()

    private fun loadHomeSections(): List<MusicHomeSectionConfig> =
        prefs.getString(KEY_HOME_SECTIONS, null)?.let { raw ->
            runCatching { json.decodeFromString<List<MusicHomeSectionConfig>>(raw) }.getOrNull()
        }?.takeIf { it.isNotEmpty() } ?: defaultHomeSections()

    private fun loadRadioList(key: String): List<RadioStation> =
        prefs.getString(key, null)?.let { raw ->
            runCatching { json.decodeFromString<List<RadioStation>>(raw) }.getOrDefault(emptyList())
        }.orEmpty()

    private fun loadHistory(): List<MusicListeningRecord> =
        prefs.getString(KEY_STATS_HISTORY, null)?.let { raw ->
            runCatching { json.decodeFromString<List<MusicListeningRecord>>(raw) }.getOrDefault(emptyList())
        }.orEmpty()
}
