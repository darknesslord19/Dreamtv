// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.music.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kestrel.feature.music.model.ExtensionCompatibility
import com.kestrel.feature.music.model.InstalledMornyeExtension
import com.kestrel.feature.music.model.MornyeRegistryExtension
import com.kestrel.feature.music.model.MusicCardItem
import com.kestrel.feature.music.model.MusicCollectionDetail
import com.kestrel.feature.music.model.MusicExtensionCategoryFilter
import com.kestrel.feature.music.model.MusicHomeSectionConfig
import com.kestrel.feature.music.model.MusicHomeSectionType
import com.kestrel.feature.music.model.MusicLibrarySection
import com.kestrel.feature.music.model.MusicNavTab
import com.kestrel.feature.music.model.MusicOnboardingState
import com.kestrel.feature.music.model.MusicSettingsState
import com.kestrel.feature.music.model.MusicShelf
import com.kestrel.feature.music.model.MusicTrack
import com.kestrel.feature.music.model.RadioStation
import java.util.Calendar

data class MusicExperienceCallbacks(
    val onOpenSettings: () -> Unit,
    val onOpenStats: () -> Unit,
    val onOpenEqualizer: () -> Unit,
    val onOpenTelegramSearch: () -> Unit,
    val onPlayTrack: (MusicTrack) -> Unit,
    val onPlayQueue: (List<MusicTrack>, Int) -> Unit,
    val onOpenCollection: (MusicCardItem) -> Unit,
    val onPlayStation: (RadioStation) -> Unit,
    val onToggleFavouriteStation: (RadioStation) -> Unit,
    val onSelectRadioGenre: (String) -> Unit,
    val onSelectRadioCountry: (String) -> Unit,
    val onSearchSubmit: (String, String?) -> Unit,
    val onToggleLikeTrack: (MusicTrack) -> Unit,
    val onDownloadTrack: (MusicTrack) -> Unit,
    val onTogglePlayPause: () -> Unit,
    val onNextTrack: () -> Unit,
    val onPrevTrack: () -> Unit,
    val onSeekTo: (Long) -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeat: () -> Unit,
    val onRefreshMornyeRegistry: () -> Unit,
    val onInstallMornyeExtension: (MornyeRegistryExtension) -> Unit,
    val onUninstallMornyeExtension: (String) -> Unit,
    val onToggleMornyeExtension: (String, Boolean) -> Unit,
    val onMoveHomeSection: (Int, Int) -> Unit,
    val onToggleHomeSection: (MusicHomeSectionType) -> Unit,
    val onSaveOnboarding: (MusicOnboardingState) -> Unit,
    val onDismissDetail: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicExperienceScreen(
    settings: MusicSettingsState,
    onboarding: MusicOnboardingState,
    homeSections: List<MusicHomeSectionConfig>,
    homeShelves: List<MusicShelf>,
    recentlyPlayed: List<MusicTrack>,
    likedTracks: List<MusicTrack>,
    downloadedTracks: List<MusicTrack>,
    searchResults: List<MusicCardItem>,
    searchQuery: String,
    isSearching: Boolean,
    providerOptions: List<Pair<String?, String>>,
    selectedProviderId: String?,
    featuredStations: List<RadioStation>,
    popularStations: List<RadioStation>,
    favouriteStations: List<RadioStation>,
    radioGenres: List<String>,
    radioCountries: List<Pair<String, String>>,
    isRadioLoading: Boolean,
    radioError: String?,
    mornyeCatalogue: List<MornyeRegistryExtension>,
    mornyeInstalled: List<InstalledMornyeExtension>,
    isMornyeLoading: Boolean,
    mornyeError: String?,
    currentTrack: MusicTrack?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffleEnabled: Boolean,
    qualityBadge: String,
    activeDetail: MusicCollectionDetail?,
    callbacks: MusicExperienceCallbacks,
    modifier: Modifier = Modifier
) {
    val tokens = rememberMusicMintTokens(settings)
    MusicStatusBarController(hideStatusBar = settings.hideStatusBar, isLightSurface = !tokens.isDark)
    var selectedTab by rememberSaveable { mutableStateOf(MusicNavTab.HOME) }
    var isPlayerExpanded by rememberSaveable { mutableStateOf(false) }
    var showEditHome by rememberSaveable { mutableStateOf(false) }
    var showOnboarding by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (mornyeCatalogue.isEmpty() && !isMornyeLoading) {
            callbacks.onRefreshMornyeRegistry()
        }
    }

    CompositionLocalProvider(LocalMusicMintTokens provides tokens) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(tokens.background)
        ) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        fadeIn(MusicMotion.pageTween(tokens.reducedMotion)) togetherWith
                            fadeOut(MusicMotion.pageTween(tokens.reducedMotion, 160))
                    },
                    modifier = Modifier.weight(1f),
                    label = "music_tab_content"
                ) { tab ->
                    when (tab) {
                        MusicNavTab.HOME -> MusicHomeTab(
                            settings = settings,
                            homeSections = homeSections,
                            shelves = homeShelves,
                            recentlyPlayed = recentlyPlayed,
                            likedTracks = likedTracks,
                            featuredStations = featuredStations,
                            currentTrack = currentTrack,
                            isPlaying = isPlaying,
                            positionMs = positionMs,
                            durationMs = durationMs,
                            callbacks = callbacks,
                            onEditHome = { showEditHome = true },
                            onOpenOnboarding = { showOnboarding = true },
                            onOpenSearchTab = { selectedTab = MusicNavTab.SEARCH }
                        )
                        MusicNavTab.LIBRARY -> MusicLibraryTab(
                            settings = settings,
                            likedTracks = likedTracks,
                            recentlyPlayed = recentlyPlayed,
                            downloadedTracks = downloadedTracks,
                            callbacks = callbacks
                        )
                        MusicNavTab.RADIO -> MusicRadioTab(
                            featured = featuredStations,
                            popular = popularStations,
                            favourites = favouriteStations,
                            genres = radioGenres,
                            countries = radioCountries,
                            isLoading = isRadioLoading,
                            error = radioError,
                            coverShape = settings.coverShape,
                            callbacks = callbacks
                        )
                        MusicNavTab.EXTENSIONS -> MusicExtensionsTab(
                            catalogue = mornyeCatalogue,
                            installed = mornyeInstalled,
                            isLoading = isMornyeLoading,
                            error = mornyeError,
                            providers = providerOptions,
                            selectedProviderId = selectedProviderId,
                            callbacks = callbacks
                        )
                        MusicNavTab.SEARCH -> MusicSearchTab(
                            query = searchQuery,
                            isSearching = isSearching,
                            results = searchResults,
                            shelves = homeShelves,
                            providers = providerOptions,
                            selectedProviderId = selectedProviderId,
                            coverShape = settings.coverShape,
                            callbacks = callbacks
                        )
                    }
                }
            }

            MusicFloatingDockAndMiniPlayer(
                selectedTab = selectedTab,
                showRadioTab = settings.radioTabEnabled,
                coverShape = settings.coverShape,
                currentTrack = currentTrack,
                isPlaying = isPlaying,
                progressFraction = if (durationMs > 0L) positionMs.toFloat() / durationMs else 0f,
                glassClarity = settings.glassClarity,
                onSelectTab = { selectedTab = it },
                onTogglePlayPause = callbacks.onTogglePlayPause,
                onNextTrack = callbacks.onNextTrack,
                onExpandPlayer = { isPlayerExpanded = true },
                modifier = Modifier.align(Alignment.BottomCenter)
            )

            AnimatedVisibility(
                visible = isPlayerExpanded && currentTrack != null,
                enter = slideInVertically(MusicMotion.pageTween(tokens.reducedMotion, 300)) { it } + fadeIn(),
                exit = slideOutVertically(MusicMotion.pageTween(tokens.reducedMotion, 240)) { it } + fadeOut()
            ) {
                if (currentTrack != null) {
                    MusicFullPlayerOverlay(
                        track = currentTrack,
                        isPlaying = isPlaying,
                        positionMs = positionMs,
                        durationMs = durationMs,
                        shuffleEnabled = shuffleEnabled,
                        qualityBadge = qualityBadge,
                        isLiked = likedTracks.any { it.videoId == currentTrack.videoId },
                        coverShape = settings.coverShape,
                        onCollapse = { isPlayerExpanded = false },
                        onTogglePlayPause = callbacks.onTogglePlayPause,
                        onPrev = callbacks.onPrevTrack,
                        onNext = callbacks.onNextTrack,
                        onSeekTo = callbacks.onSeekTo,
                        onToggleShuffle = callbacks.onToggleShuffle,
                        onCycleRepeat = callbacks.onCycleRepeat,
                        onToggleLike = { callbacks.onToggleLikeTrack(currentTrack) },
                        onDownload = { callbacks.onDownloadTrack(currentTrack) },
                        onOpenEqualizer = callbacks.onOpenEqualizer
                    )
                }
            }

            if (showEditHome) {
                ModalBottomSheet(
                    onDismissRequest = { showEditHome = false },
                    containerColor = tokens.surfaceCard
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Ana Sayfayı Düzenle", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                        Text("Müzik ana sayfası bölümlerini sırala veya gizle. Değişiklikler otomatik kaydedilir.", fontSize = 12.5.sp, color = tokens.textSecondary)
                        homeSections.sortedBy { it.order }.forEachIndexed { idx, section ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(tokens.surface)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(section.type.title, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                                    Text(section.type.description, fontSize = 11.5.sp, color = tokens.textSecondary)
                                }
                                IconButton(
                                    enabled = idx > 0,
                                    onClick = { callbacks.onMoveHomeSection(idx, idx - 1) }
                                ) { Icon(Icons.Rounded.ArrowUpward, "Move up", tint = tokens.textPrimary) }
                                IconButton(
                                    enabled = idx < homeSections.lastIndex,
                                    onClick = { callbacks.onMoveHomeSection(idx, idx + 1) }
                                ) { Icon(Icons.Rounded.ArrowDownward, "Move down", tint = tokens.textPrimary) }
                                Switch(
                                    checked = section.visible,
                                    onCheckedChange = { callbacks.onToggleHomeSection(section.type) }
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }
            }

            if (showOnboarding) {
                var selectedGenres by remember(onboarding) { mutableStateOf(onboarding.preferredGenres.toSet()) }
                val genresList = listOf("Pop", "Lo-Fi", "Rock", "Hip-Hop", "Jazz", "Classical", "Electronic", "Indie", "Ambient", "R&B")
                ModalBottomSheet(
                    onDismissRequest = { showOnboarding = false },
                    containerColor = tokens.surfaceCard
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Müziği Kişiselleştir", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                        Text("Önerileri ayarlamak için sevdiğin türleri seç.", fontSize = 13.sp, color = tokens.textSecondary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(genresList) { genre ->
                                val active = genre in selectedGenres
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(if (active) tokens.accent else tokens.surface)
                                        .clickable {
                                            selectedGenres = if (active) selectedGenres - genre else selectedGenres + genre
                                        }
                                        .padding(horizontal = 16.dp, vertical = 9.dp)
                                ) {
                                    Text(genre, color = if (active) tokens.onAccent else tokens.textPrimary, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                        Button(
                            onClick = {
                                callbacks.onSaveOnboarding(
                                    onboarding.copy(completed = true, preferredGenres = selectedGenres.toList())
                                )
                                showOnboarding = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Text("Tercihleri Kaydet")
                        }
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }

            if (activeDetail != null) {
                ModalBottomSheet(
                    onDismissRequest = callbacks.onDismissDetail,
                    containerColor = tokens.surfaceCard
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                AsyncImage(
                                    model = activeDetail.thumbnailUrl,
                                    contentDescription = activeDetail.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(86.dp).clip(coverShapeFor(settings.coverShape))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(activeDetail.title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                                    Text(activeDetail.subtitle, fontSize = 13.sp, color = tokens.textSecondary)
                                    Text("${activeDetail.tracks.size} parça", fontSize = 12.sp, color = tokens.textMuted)
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { if (activeDetail.tracks.isNotEmpty()) callbacks.onPlayQueue(activeDetail.tracks, 0) },
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Tümünü çal")
                                }
                                Button(
                                    onClick = {
                                        if (activeDetail.tracks.isNotEmpty()) {
                                            callbacks.onPlayQueue(activeDetail.tracks.shuffled(), 0)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accentSoft, contentColor = tokens.accent),
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Karıştır")
                                }
                            }
                        }
                        itemsIndexed(activeDetail.tracks) { idx, track ->
                            MusicTrackRow(
                                track = track,
                                coverShape = settings.coverShape,
                                isLiked = likedTracks.any { it.videoId == track.videoId },
                                onPlay = { callbacks.onPlayQueue(activeDetail.tracks, idx) },
                                onToggleLike = { callbacks.onToggleLikeTrack(track) },
                                onDownload = { callbacks.onDownloadTrack(track) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicHomeTab(
    settings: MusicSettingsState,
    homeSections: List<MusicHomeSectionConfig>,
    shelves: List<MusicShelf>,
    recentlyPlayed: List<MusicTrack>,
    likedTracks: List<MusicTrack>,
    featuredStations: List<RadioStation>,
    currentTrack: MusicTrack?,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    callbacks: MusicExperienceCallbacks,
    onEditHome: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenSearchTab: () -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    val heroTrack = currentTrack ?: recentlyPlayed.firstOrNull() ?: likedTracks.firstOrNull()
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 5..11 -> "Good morning"
            in 12..17 -> "Good afternoon"
            else -> "Time to unwind"
        }
    }
    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("DreamTV Music", color = tokens.accent, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IconButton(
                        onClick = callbacks.onOpenSettings,
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(tokens.surface)
                    ) { Icon(Icons.Outlined.Settings, "Music settings", tint = tokens.textPrimary) }
                    IconButton(
                        onClick = onOpenOnboarding,
                        modifier = Modifier.size(40.dp).clip(CircleShape).background(tokens.accentSoft)
                    ) { Icon(Icons.Outlined.Person, "Profile & preferences", tint = tokens.accent) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(greeting, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickActionPill(Icons.Outlined.BarChart, "Listening statistics", callbacks.onOpenStats)
                QuickActionPill(Icons.Outlined.CloudQueue, "Equalizer", callbacks.onOpenEqualizer)
            }
        }

        if (heroTrack != null) {
            item(key = "mornye_hero") {
                val isHeroCurrent = currentTrack?.videoId == heroTrack.videoId
                MornyeMusicHomeHeroCard(
                    track = heroTrack,
                    isPlaying = isHeroCurrent && isPlaying,
                    positionMs = if (isHeroCurrent) positionMs else 0L,
                    durationMs = if (isHeroCurrent && durationMs > 0L) durationMs else heroTrack.durationSeconds * 1000L,
                    onPlayClick = {
                        if (isHeroCurrent) callbacks.onTogglePlayPause() else callbacks.onPlayTrack(heroTrack)
                    }
                )
            }
        }
        item(key = "mornye_moods") {
            MornyeMoodGenreGrid { mood ->
                onOpenSearchTab()
                callbacks.onSearchSubmit(mood, "saavn")
            }
        }

        homeSections.filter { it.visible }.sortedBy { it.order }.forEach { section ->
            when (section.type) {
                MusicHomeSectionType.QUICK_PLAY -> {
                    val quick = recentlyPlayed.take(6).ifEmpty { likedTracks.take(6) }
                    if (quick.isNotEmpty()) {
                        item(key = "sec_quick_play") {
                            SectionHeader("Quick play")
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(quick, key = { it.videoId }) { track ->
                                    Row(
                                        modifier = Modifier
                                            .width(210.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(tokens.surfaceCard)
                                            .clickable { callbacks.onPlayTrack(track) }
                                            .padding(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        AsyncImage(
                                            model = track.thumbnailUrl,
                                            contentDescription = track.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(46.dp).clip(coverShapeFor(settings.coverShape))
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(track.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(track.artist, fontSize = 11.5.sp, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                MusicHomeSectionType.RECENTLY_ADDED -> {
                    item(key = "sec_recent_added") {
                        SectionHeader("Recently added", trailing = "Today")
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            val topTrack = recentlyPlayed.firstOrNull() ?: likedTracks.firstOrNull()
                            if (topTrack != null) {
                                Column(
                                    modifier = Modifier.weight(1f).clickable { callbacks.onPlayTrack(topTrack) }
                                ) {
                                    AsyncImage(
                                        model = topTrack.thumbnailUrl,
                                        contentDescription = topTrack.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(tokens.surface)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(topTrack.title, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(topTrack.artist, fontSize = 12.sp, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(tokens.surfaceCard)
                                        .border(1.dp, tokens.divider, RoundedCornerShape(22.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Outlined.LibraryMusic, null, tint = tokens.accent, modifier = Modifier.size(34.dp))
                                }
                                Spacer(Modifier.height(6.dp))
                                Text("Kitaplık", fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, color = tokens.textPrimary)
                                Text("${likedTracks.size} kayıtlı", fontSize = 12.sp, color = tokens.textSecondary)
                            }
                        }
                    }
                }
                MusicHomeSectionType.RECOMMENDED -> {
                    shelves.take(3).forEach { shelf ->
                        item(key = "shelf_${shelf.id}") {
                            SectionHeader(shelf.title)
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(shelf.items, key = { it.id }) { card ->
                                    Column(
                                        modifier = Modifier
                                            .width(142.dp)
                                            .clickable {
                                                card.toTrackOrNull()?.let(callbacks.onPlayTrack)
                                                    ?: callbacks.onOpenCollection(card)
                                            }
                                    ) {
                                        AsyncImage(
                                            model = card.thumbnailUrl,
                                            contentDescription = card.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(142.dp).clip(coverShapeFor(settings.coverShape)).background(tokens.surface)
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(card.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(card.subtitle, fontSize = 11.5.sp, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }
                MusicHomeSectionType.RADIO -> {
                    if (featuredStations.isNotEmpty()) {
                        item(key = "sec_radio_home") {
                            SectionHeader("Live Radio Picks")
                            Spacer(Modifier.height(10.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(featuredStations.take(8), key = { it.stationUuid }) { st ->
                                    RadioStationCard(st, settings.coverShape, onClick = { callbacks.onPlayStation(st) })
                                }
                            }
                        }
                    }
                }
                else -> Unit
            }
        }

        item {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                QuickActionPill(Icons.Outlined.Edit, "Edit Home", onEditHome)
            }
        }
    }
}

@Composable
private fun MusicLibraryTab(
    settings: MusicSettingsState,
    likedTracks: List<MusicTrack>,
    recentlyPlayed: List<MusicTrack>,
    downloadedTracks: List<MusicTrack>,
    callbacks: MusicExperienceCallbacks
) {
    val tokens = LocalMusicMintTokens.current
    var section by rememberSaveable { mutableStateOf(MusicLibrarySection.SONGS) }
    var filterText by rememberSaveable { mutableStateOf("") }

    val baseList = when (section) {
        MusicLibrarySection.RECENT -> recentlyPlayed
        MusicLibrarySection.DOWNLOADS -> downloadedTracks
        else -> likedTracks
    }
    val filtered = remember(baseList, filterText) {
        val q = filterText.trim().lowercase()
        if (q.isEmpty()) baseList else baseList.filter {
            it.title.lowercase().contains(q) || it.artist.lowercase().contains(q)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(12.dp))
        Text("Kitaplık", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(MusicLibrarySection.entries) { s ->
                val active = s == section
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (active) tokens.accent else tokens.surface)
                        .clickable { section = s }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(s.label, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = if (active) tokens.onAccent else tokens.textPrimary)
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        RoundedSearchField(
            value = filterText,
            placeholder = "Filter your library...",
            onValueChange = { filterText = it },
            onSubmit = {}
        )
        Spacer(Modifier.height(12.dp))
        if (filtered.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("${section.label} içinde henüz parça yok.", color = tokens.textSecondary)
            }
        } else if (settings.libraryGridView && section == MusicLibrarySection.ALBUMS) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(bottom = 156.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(filtered, key = { it.videoId }) { track ->
                    Column(modifier = Modifier.clickable { callbacks.onPlayTrack(track) }) {
                        AsyncImage(
                            model = track.thumbnailUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(coverShapeFor(settings.coverShape))
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(track.title, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, fontSize = 12.sp, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 156.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(filtered, key = { _, t -> t.videoId }) { idx, track ->
                    MusicTrackRow(
                        track = track,
                        coverShape = settings.coverShape,
                        isLiked = likedTracks.any { it.videoId == track.videoId },
                        onPlay = { callbacks.onPlayQueue(filtered, idx) },
                        onToggleLike = { callbacks.onToggleLikeTrack(track) },
                        onDownload = { callbacks.onDownloadTrack(track) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicRadioTab(
    featured: List<RadioStation>,
    popular: List<RadioStation>,
    favourites: List<RadioStation>,
    genres: List<String>,
    countries: List<Pair<String, String>>,
    isLoading: Boolean,
    error: String?,
    coverShape: com.kestrel.feature.music.model.MusicCoverShape,
    callbacks: MusicExperienceCallbacks
) {
    val tokens = LocalMusicMintTokens.current
    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { Text("Radyo", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary) }
        if (isLoading) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = tokens.accent) } }
        }
        if (!error.isNullOrBlank()) {
            item {
                Text(error, color = tokens.textSecondary, modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(tokens.warmPink.copy(alpha = 0.35f)).padding(14.dp))
            }
        }
        if (favourites.isNotEmpty()) {
            item {
                SectionHeader("Favourite Stations")
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(favourites, key = { it.stationUuid }) { st ->
                        RadioStationCard(st, coverShape) { callbacks.onPlayStation(st) }
                    }
                }
            }
        }
        if (genres.isNotEmpty()) {
            item {
                SectionHeader("Browse by Genre")
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(genres) { genre ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(tokens.surface)
                                .clickable { callbacks.onSelectRadioGenre(genre) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) { Text(genre.replaceFirstChar { it.uppercase() }, color = tokens.textPrimary, fontSize = 12.5.sp) }
                    }
                }
            }
        }
        if (countries.isNotEmpty()) {
            item {
                SectionHeader("Browse by Country")
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(countries) { (name, code) ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(tokens.surfaceCard)
                                .border(1.dp, tokens.divider, RoundedCornerShape(18.dp))
                                .clickable { callbacks.onSelectRadioCountry(code) }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) { Text(name, color = tokens.textPrimary, fontSize = 12.5.sp) }
                    }
                }
            }
        }
        if (featured.isNotEmpty()) {
            item {
                SectionHeader("Featured Stations")
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    featured.take(12).forEach { st ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(tokens.surfaceCard)
                                .clickable { callbacks.onPlayStation(st) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AsyncImage(
                                model = st.faviconUrl.ifBlank { null },
                                contentDescription = st.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(46.dp).clip(coverShapeFor(coverShape)).background(tokens.accentSoft)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(st.name, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOfNotNull(
                                        st.country.takeIf { it.isNotBlank() },
                                        st.codec.takeIf { it.isNotBlank() },
                                        st.bitrateKbps.takeIf { it > 0 }?.let { "${it} kbps" }
                                    ).joinToString(" • "),
                                    fontSize = 11.5.sp,
                                    color = tokens.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { callbacks.onToggleFavouriteStation(st) }) {
                                Icon(
                                    imageVector = if (favourites.any { it.stationUuid == st.stationUuid }) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                                    contentDescription = "Favourite station",
                                    tint = tokens.accent
                                )
                            }
                        }
                    }
                }
            }
        }
        if (popular.isNotEmpty()) {
            item {
                SectionHeader("Popular Worldwide")
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(popular.take(10), key = { it.stationUuid }) { st ->
                        RadioStationCard(st, coverShape) { callbacks.onPlayStation(st) }
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicExtensionsTab(
    catalogue: List<MornyeRegistryExtension>,
    installed: List<InstalledMornyeExtension>,
    isLoading: Boolean,
    error: String?,
    providers: List<Pair<String?, String>>,
    selectedProviderId: String?,
    callbacks: MusicExperienceCallbacks
) {
    val tokens = LocalMusicMintTokens.current
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(MusicExtensionCategoryFilter.ALL) }

    val filtered = remember(catalogue, filter, search) {
        val q = search.trim().lowercase()
        catalogue.filter { ext ->
            val tags = ext.tags.map { it.lowercase() }
            val catOk = when (filter) {
                MusicExtensionCategoryFilter.ALL -> true
                MusicExtensionCategoryFilter.SONGS -> ext.category.equals("download", true) || "search" in tags || "streaming" in tags
                MusicExtensionCategoryFilter.LYRICS -> "lyrics" in tags || "lyrics" in ext.description.lowercase()
                MusicExtensionCategoryFilter.NEW_MUSIC -> "homefeed" in tags || "playlist" in tags
                MusicExtensionCategoryFilter.COVERS -> "metadata" in tags || "artwork" in ext.description.lowercase()
            }
            val qOk = q.isEmpty() || ext.displayName.lowercase().contains(q) || ext.description.lowercase().contains(q)
            catOk && qOk
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 228.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Eklentiler / Depo", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                    Text("Active engines & Mornye Official Registry", fontSize = 12.sp, color = tokens.textSecondary)
                }
                IconButton(
                    onClick = callbacks.onRefreshMornyeRegistry,
                    modifier = Modifier.size(40.dp).clip(CircleShape).background(tokens.surface)
                ) { Icon(Icons.Outlined.Refresh, "Refresh registry", tint = tokens.accent) }
            }
            Spacer(Modifier.height(10.dp))
            // Instant Music Source Selector (fixes "can't select music provider"!)
            Text("ETKİN MÜZİK KAYNAĞI", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tokens.textSecondary)
            Spacer(Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(providers) { (id, label) ->
                    val active = id == selectedProviderId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (active) tokens.accent else tokens.surfaceCard)
                            .border(1.dp, if (active) tokens.accent else tokens.divider, RoundedCornerShape(18.dp))
                            .clickable { callbacks.onSearchSubmit("", id) }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = if (active) "✓ $label" else label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) tokens.onAccent else tokens.textPrimary
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            RoundedSearchField(value = search, placeholder = "Search music extensions...", onValueChange = { search = it }, onSubmit = {})
            Spacer(Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(MusicExtensionCategoryFilter.entries) { c ->
                    val active = c == filter
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (active) tokens.accent else tokens.surface)
                            .clickable { filter = c }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) { Text(c.label, fontSize = 12.sp, color = if (active) tokens.onAccent else tokens.textPrimary) }
                }
            }
        }
        if (isLoading) {
            item { Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = tokens.accent) } }
        }
        if (!error.isNullOrBlank()) {
            item { Text(error, color = tokens.textSecondary, modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(tokens.accentSoft).padding(14.dp)) }
        }
        items(filtered, key = { it.id }) { ext ->
            val inst = installed.firstOrNull { it.id == ext.id }
            val isCompatible = inst?.compatibility == ExtensionCompatibility.COMPATIBLE
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(tokens.surfaceCard)
                    .border(1.dp, tokens.divider, RoundedCornerShape(20.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsyncImage(
                        model = ext.iconUrl,
                        contentDescription = ext.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(tokens.accentSoft)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(ext.displayName, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = tokens.textPrimary)
                        Text("v${ext.version} • ${ext.category}", fontSize = 11.5.sp, color = tokens.textSecondary)
                    }
                    if (inst == null) {
                        Button(
                            onClick = { callbacks.onInstallMornyeExtension(ext) },
                            colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) { Text("Kur", fontSize = 12.sp) }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isCompatible && inst.enabled) tokens.accent else tokens.accentSoft)
                                    .clickable(enabled = isCompatible) {
                                        callbacks.onToggleMornyeExtension(ext.id, !inst.enabled)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = when {
                                        !isCompatible -> "Runtime N/A"
                                        inst.enabled -> "Active ✓"
                                        else -> "Use"
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isCompatible && inst.enabled) tokens.onAccent else tokens.textPrimary
                                )
                            }
                            IconButton(onClick = { callbacks.onUninstallMornyeExtension(ext.id) }) {
                                Icon(Icons.Outlined.DeleteOutline, "Remove", tint = tokens.textSecondary)
                            }
                        }
                    }
                }
                if (ext.description.isNotBlank()) {
                    Text(ext.description, fontSize = 12.sp, color = tokens.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                if (inst != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(tokens.accentSoft)
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isCompatible) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(inst.compatibilityNote, fontSize = 11.sp, color = tokens.textPrimary, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicSearchTab(
    query: String,
    isSearching: Boolean,
    results: List<MusicCardItem>,
    shelves: List<MusicShelf>,
    providers: List<Pair<String?, String>>,
    selectedProviderId: String?,
    coverShape: com.kestrel.feature.music.model.MusicCoverShape,
    callbacks: MusicExperienceCallbacks
) {
    val tokens = LocalMusicMintTokens.current
    var draft by rememberSaveable(query) { mutableStateOf(query) }
    var menuOpen by remember { mutableStateOf(false) }
    val selectedName = providers.firstOrNull { it.first == selectedProviderId }?.second ?: "YouTube Music"

    LazyColumn(
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 156.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text("Ara", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(22.dp))
                            .background(tokens.surfaceCard)
                            .border(1.dp, tokens.divider, RoundedCornerShape(22.dp))
                            .clickable { menuOpen = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = shortMusicProviderLabel(selectedName),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = tokens.accent,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = tokens.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        providers.forEach { (id, label) ->
                            DropdownMenuItem(
                                text = { Text(label) },
                                onClick = {
                                    menuOpen = false
                                    callbacks.onSearchSubmit(draft, id)
                                }
                            )
                        }
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    RoundedSearchField(
                        value = draft,
                        placeholder = "Songs, artists, albums...",
                        onValueChange = { draft = it },
                        onSubmit = { callbacks.onSearchSubmit(draft, selectedProviderId) }
                    )
                }
                IconButton(
                    onClick = callbacks.onOpenTelegramSearch,
                    modifier = Modifier.size(42.dp).clip(CircleShape).background(tokens.accentSoft)
                ) { Icon(Icons.Outlined.Send, "Telegram search", tint = tokens.accent, modifier = Modifier.size(18.dp)) }
            }
        }
        if (isSearching) {
            item { Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = tokens.accent) } }
        }
        if (results.isNotEmpty()) {
            items(results, key = { it.id }) { item ->
                val track = item.toTrackOrNull()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(tokens.surfaceCard)
                        .clickable { if (track != null) callbacks.onPlayTrack(track) else callbacks.onOpenCollection(item) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AsyncImage(
                        model = item.thumbnailUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(48.dp).clip(coverShapeFor(coverShape))
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.subtitle, fontSize = 12.sp, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        } else if (shelves.isNotEmpty()) {
            item {
                SectionHeader("Featured & Song Mixes")
                Spacer(Modifier.height(10.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(end = 28.dp)
                ) {
                    items(shelves.flatMap { it.items }.take(12), key = { it.id }) { card ->
                        Box(
                            modifier = Modifier
                                .width(220.dp)
                                .height(250.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .clickable {
                                    card.toTrackOrNull()?.let(callbacks.onPlayTrack) ?: callbacks.onOpenCollection(card)
                                }
                        ) {
                            AsyncImage(
                                model = card.thumbnailUrl,
                                contentDescription = card.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .background(tokens.background.copy(alpha = 0.82f))
                                    .padding(12.dp)
                            ) {
                                Text(card.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(card.subtitle, fontSize = 12.sp, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicFullPlayerOverlay(
    track: MusicTrack,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    shuffleEnabled: Boolean,
    qualityBadge: String,
    isLiked: Boolean,
    coverShape: com.kestrel.feature.music.model.MusicCoverShape,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
    onOpenEqualizer: () -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onCollapse, modifier = Modifier.clip(CircleShape).background(tokens.surface)) {
                Icon(Icons.Rounded.Close, "Minimize player", tint = tokens.textPrimary)
            }
            Text(qualityBadge, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tokens.accent, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(tokens.accentSoft).padding(horizontal = 12.dp, vertical = 6.dp))
            IconButton(onClick = onOpenEqualizer, modifier = Modifier.clip(CircleShape).background(tokens.surface)) {
                Icon(Icons.Rounded.QueueMusic, "Equalizer", tint = tokens.textPrimary)
            }
        }
        Spacer(Modifier.height(28.dp))
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(coverShapeFor(coverShape))
                .background(tokens.surface)
        )
        Spacer(Modifier.height(28.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.displaySubtitle, fontSize = 14.sp, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onToggleLike) {
                Icon(if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder, "Like", tint = tokens.accent)
            }
            IconButton(onClick = onDownload) {
                Icon(Icons.Outlined.Download, "Download", tint = tokens.textPrimary)
            }
        }
        Spacer(Modifier.height(14.dp))
        Slider(
            value = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
            onValueChange = { frac -> if (durationMs > 0L) onSeekTo((frac * durationMs).toLong()) },
            colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent, inactiveTrackColor = tokens.divider)
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatMs(positionMs), fontSize = 12.sp, color = tokens.textMuted)
            Text(formatMs(durationMs), fontSize = 12.sp, color = tokens.textMuted)
        }
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onToggleShuffle) {
                Icon(Icons.Rounded.Shuffle, "Shuffle", tint = if (shuffleEnabled) tokens.accent else tokens.textMuted)
            }
            IconButton(onClick = onPrev, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = tokens.textPrimary, modifier = Modifier.size(34.dp))
            }
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(tokens.accent)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play/Pause", tint = tokens.onAccent, modifier = Modifier.size(38.dp))
            }
            IconButton(onClick = onNext, modifier = Modifier.size(52.dp)) {
                Icon(Icons.Rounded.SkipNext, "Next", tint = tokens.textPrimary, modifier = Modifier.size(34.dp))
            }
            IconButton(onClick = onCycleRepeat) {
                Icon(Icons.Rounded.Repeat, "Repeat", tint = tokens.textPrimary)
            }
        }
    }
}

@Composable
private fun QuickActionPill(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val tokens = LocalMusicMintTokens.current
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(tokens.surfaceCard)
            .border(if (focused) 2.dp else 1.dp, if (focused) tokens.accent else tokens.divider, RoundedCornerShape(22.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
    }
}

@Composable
private fun SectionHeader(title: String, trailing: String? = null) {
    val tokens = LocalMusicMintTokens.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
        if (!trailing.isNullOrBlank()) Text(trailing, fontSize = 12.sp, color = tokens.textMuted)
    }
}

@Composable
private fun RadioStationCard(
    station: RadioStation,
    coverShape: com.kestrel.feature.music.model.MusicCoverShape,
    onClick: () -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    Column(modifier = Modifier.width(128.dp).clickable(onClick = onClick)) {
        Box(
            modifier = Modifier.size(128.dp).clip(coverShapeFor(coverShape)).background(tokens.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            if (station.faviconUrl.isNotBlank()) {
                AsyncImage(model = station.faviconUrl, contentDescription = station.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Outlined.Radio, null, tint = tokens.accent, modifier = Modifier.size(34.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(station.name, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(station.country.ifBlank { station.tags }, fontSize = 11.sp, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MusicTrackRow(
    track: MusicTrack,
    coverShape: com.kestrel.feature.music.model.MusicCoverShape,
    isLiked: Boolean,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(tokens.surfaceCard)
            .clickable(onClick = onPlay)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AsyncImage(
            model = track.thumbnailUrl,
            contentDescription = track.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(46.dp).clip(coverShapeFor(coverShape)).background(tokens.surface)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, fontSize = 12.sp, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onToggleLike, modifier = Modifier.size(34.dp)) {
            Icon(if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder, "Like", tint = tokens.accent, modifier = Modifier.size(19.dp))
        }
        IconButton(onClick = onDownload, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Outlined.Download, "Download", tint = tokens.textSecondary, modifier = Modifier.size(19.dp))
        }
    }
}

@Composable
private fun RoundedSearchField(
    value: String,
    placeholder: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(tokens.surfaceCard)
            .border(1.dp, tokens.divider, RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Rounded.Search, null, tint = tokens.textMuted, modifier = Modifier.size(19.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (value.isEmpty()) Text(placeholder, color = tokens.textMuted, fontSize = 13.5.sp)
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = tokens.textPrimary, fontSize = 13.5.sp),
                cursorBrush = SolidColor(tokens.accent),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            IconButton(onClick = onSubmit, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.Search, "Go", tint = tokens.accent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%d:%02d".format(m, s)
}

@Composable
private fun MornyeMusicHomeHeroCard(
    track: MusicTrack,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    onPlayClick: () -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    val pulse by animateFloatAsState(
        targetValue = if (isPlaying) 1.03f else 1f,
        animationSpec = MusicMotion.pillSpring(tokens.reducedMotion),
        label = "hero_play_scale"
    )
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0.12f
    val remainingSec = ((durationMs - positionMs).coerceAtLeast(0L) / 1000L).toInt()
    val remText = if (durationMs > 0L) "${remainingSec / 60}:${(remainingSec % 60).toString().padStart(2, '0')} left" else "Tap to play"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(276.dp)
            .clickable(onClick = onPlayClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 12.dp, end = 6.dp)
                .clip(RoundedCornerShape(34.dp))
                .background(tokens.surfaceElevated)
        ) {
            AsyncImage(
                model = track.thumbnailUrl,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0.25f to Color.Transparent,
                            0.72f to tokens.background.copy(alpha = 0.65f),
                            1f to tokens.background.copy(alpha = 0.94f)
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 22.dp, end = 98.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = track.title.uppercase(),
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = tokens.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist}, $remText",
                    fontSize = 13.sp,
                    color = tokens.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(tokens.textPrimary.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(5.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(tokens.accent)
                    )
                }
            }
        }
        // Signature overlapping 10-point scalloped Play cutout badge
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(86.dp)
                .scale(pulse)
                .clip(com.kestrel.core.designsystem.MornyeScallopShape(lobes = 10, depth = 0.085f))
                .background(tokens.accent)
                .border(4.dp, tokens.background, com.kestrel.core.designsystem.MornyeScallopShape(lobes = 10, depth = 0.085f))
                .clickable(onClick = onPlayClick),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = tokens.onAccent,
                modifier = Modifier.size(34.dp)
            )
        }
    }
}

@Composable
private fun MornyeMoodGenreGrid(onPickMood: (String) -> Unit) {
    val tokens = LocalMusicMintTokens.current
    val isLight = !tokens.isDark
    val moods = if (isLight) {
        listOf(
            Triple("Chill", Color(0xFFEAF2EC), Color(0xFFB8CEBF)),
            Triple("Commute", Color(0xFFE3ECE6), Color(0xFFAEC5B6)),
            Triple("Energize", Color(0xFFDEE9E1), Color(0xFF9EB8A7)),
            Triple("Feel good", Color(0xFFEBF2ED), Color(0xFFC1D5C7)),
            Triple("Focus", Color(0xFFD9E5DD), Color(0xFF90AC99)),
            Triple("Gaming", Color(0xFFE1EBE4), Color(0xFFA4BCA9)),
            Triple("Party", Color(0xFFE7F0EA), Color(0xFFB4CBB9)),
            Triple("Romance", Color(0xFFDBE7DF), Color(0xFF97B2A0))
        )
    } else {
        listOf(
            Triple("Chill", Color(0xFF1A251F), Color(0xFF33493C)),
            Triple("Commute", Color(0xFF1E2B24), Color(0xFF3B5445)),
            Triple("Energize", Color(0xFF18221D), Color(0xFF2F4438)),
            Triple("Feel good", Color(0xFF202D26), Color(0xFF415C4C)),
            Triple("Focus", Color(0xFF1C2822), Color(0xFF364D3F)),
            Triple("Gaming", Color(0xFF19241E), Color(0xFF31473A)),
            Triple("Party", Color(0xFF1F2C25), Color(0xFF3E5748)),
            Triple("Romance", Color(0xFF17211C), Color(0xFF2D4236))
        )
    }
    val ink = if (isLight) Color(0xFF152019) else Color(0xFFEDF4EF)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Ruh hâli ve türler", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
        moods.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (label, bg, blob) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(66.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(bg)
                            .clickable { onPickMood(label) }
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(68.dp)
                                .padding(top = 6.dp)
                                .clip(com.kestrel.core.designsystem.MornyeScallopShape(lobes = 7, depth = 0.14f))
                                .background(blob)
                        )
                        Text(
                            text = label,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = ink,
                            modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun shortMusicProviderLabel(fullName: String): String {
    val stripped = fullName
        .substringBefore("(")
        .trim()
        .ifBlank { fullName.trim() }
    return when {
        stripped.equals("YouTube Music", ignoreCase = true) -> "YT Music"
        stripped.contains("JioSaavn", ignoreCase = true) -> "JioSaavn"
        stripped.contains("Mornye", ignoreCase = true) -> "Mornye"
        stripped.contains("SoundCloud", ignoreCase = true) -> "SoundCloud"
        stripped.contains("Spotify", ignoreCase = true) -> "Spotify"
        stripped.contains("Radio", ignoreCase = true) -> "Radio"
        stripped.length > 12 -> stripped.take(12).trimEnd()
        else -> stripped
    }
}
