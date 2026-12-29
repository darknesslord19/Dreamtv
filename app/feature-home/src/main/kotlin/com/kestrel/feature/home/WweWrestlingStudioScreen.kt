// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SportsMma
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.kestrel.core.designsystem.KestrelTheme
import com.kestrel.core.designsystem.tvFocusable
import com.kestrel.domain.model.MediaDetails
import com.kestrel.domain.model.MediaType
import com.kestrel.domain.model.ResolvedLinks
import com.kestrel.domain.model.StreamSource
import com.kestrel.domain.playback.PlaybackSession
import com.kestrel.domain.playback.PlaybackSessionManager
import com.kestrel.pluginhost.wrestling.WweSection
import com.kestrel.pluginhost.wrestling.WweVideoItem
import com.kestrel.pluginhost.wrestling.WweYouTubeCatalogueProvider
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

private val WweGoldAccent = Color(0xFFF5A623)

data class WweStudioUiState(
    val selectedSection: WweSection = WweSection.WWE,
    val searchQuery: String = "",
    val videos: List<WweVideoItem> = emptyList(),
    val resolvingVideoId: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null
)

@HiltViewModel
class WweWrestlingStudioViewModel @Inject constructor(
    okHttpClient: OkHttpClient,
    private val playbackSessionManager: PlaybackSessionManager
) : ViewModel() {

    private val provider = WweYouTubeCatalogueProvider(okHttpClient)
    private val _uiState = MutableStateFlow(WweStudioUiState())
    val uiState: StateFlow<WweStudioUiState> = _uiState.asStateFlow()

    init {
        loadSection(WweSection.WWE, "")
    }

    fun selectSection(section: WweSection) {
        loadSection(section, _uiState.value.searchQuery)
    }

    fun updateQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun submitSearch() {
        val st = _uiState.value
        loadSection(st.selectedSection, st.searchQuery)
    }

    fun refresh() {
        val st = _uiState.value
        loadSection(st.selectedSection, st.searchQuery)
    }

    private fun loadSection(section: WweSection, query: String) {
        _uiState.update {
            it.copy(
                selectedSection = section,
                isLoading = true,
                errorMessage = null
            )
        }
        viewModelScope.launch {
            provider.fetchSection(section = section, customQuery = query)
                .onSuccess { list ->
                    _uiState.update {
                        it.copy(
                            videos = list,
                            isLoading = false,
                            errorMessage = if (list.isEmpty()) "No WWE videos matched ${section.title}." else null
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            videos = emptyList(),
                            isLoading = false,
                            errorMessage = err.message ?: "Failed to load WWE YouTube catalogue."
                        )
                    }
                }
        }
    }

    fun playVideo(video: WweVideoItem, onPlayReady: () -> Unit) {
        if (_uiState.value.resolvingVideoId != null) return
        _uiState.update { it.copy(resolvingVideoId = video.videoId, errorMessage = null) }
        viewModelScope.launch {
            provider.resolveStream(video)
                .onSuccess { resolved ->
                    val source = StreamSource(
                        id = "wwe_yt_${video.videoId}",
                        providerId = "wwe_youtube",
                        providerName = "WWE YouTube",
                        extractorName = "YouTube · ${resolved.qualityLabel}",
                        url = resolved.streamUrl,
                        qualityLabel = resolved.qualityLabel,
                        format = resolved.format,
                        headers = resolved.headers,
                        referer = null,
                        companionAudioUrl = resolved.companionAudioUrl
                    )
                    val watchUrl = "https://www.youtube.com/watch?v=${video.videoId}"
                    val details = MediaDetails(
                        id = "wwe_yt_${video.videoId}",
                        providerId = "wwe_youtube",
                        providerName = "WWE YouTube",
                        title = video.title,
                        url = watchUrl,
                        posterUrl = video.thumbnailUrl,
                        type = MediaType.MOVIE,
                        playDataUrl = watchUrl
                    )
                    playbackSessionManager.startSession(
                        PlaybackSession(
                            details = details,
                            selectedEpisode = null,
                            selectedSource = source,
                            links = ResolvedLinks(streams = listOf(source)),
                            isManuallySelected = true
                        )
                    )
                    _uiState.update { it.copy(resolvingVideoId = null) }
                    onPlayReady()
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            resolvingVideoId = null,
                            errorMessage = err.message ?: "Could not play this WWE YouTube video inside Kizaku."
                        )
                    }
                }
        }
    }
}

@Composable
fun WweWrestlingStudioRoute(
    onBack: () -> Unit,
    onPlayReady: () -> Unit,
    viewModel: WweWrestlingStudioViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(onBack = onBack)
    WweWrestlingStudioScreen(
        selectedSection = state.selectedSection,
        searchQuery = state.searchQuery,
        videos = state.videos,
        resolvingVideoId = state.resolvingVideoId,
        isLoading = state.isLoading,
        errorMessage = state.errorMessage,
        onBack = onBack,
        onSelectSection = viewModel::selectSection,
        onQueryChange = viewModel::updateQuery,
        onSearch = viewModel::submitSearch,
        onRefresh = viewModel::refresh,
        onPlayVideo = { video -> viewModel.playVideo(video, onPlayReady) }
    )
}

@Composable
fun WweWrestlingStudioScreen(
    selectedSection: WweSection,
    searchQuery: String,
    videos: List<WweVideoItem>,
    resolvingVideoId: String?,
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onSelectSection: (WweSection) -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onRefresh: () -> Unit,
    onPlayVideo: (WweVideoItem) -> Unit
) {
    val colors = KestrelTheme.colors
    var showSearch by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .tvFocusable(shape = CircleShape)
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri", tint = colors.textPrimary)
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(WweGoldAccent.copy(alpha = 0.16f))
                    .border(1.dp, WweGoldAccent.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.SportsMma, contentDescription = null, tint = WweGoldAccent, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("WWE Hub", color = colors.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Black)
                Text("Built-in YouTube WWE catalogue · In-app playback", color = colors.textSecondary, fontSize = 11.sp)
            }
            IconButton(
                onClick = { showSearch = !showSearch },
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .tvFocusable(shape = CircleShape)
            ) {
                Icon(if (showSearch) Icons.Outlined.Close else Icons.Outlined.Search, contentDescription = "Ara", tint = colors.textPrimary)
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .tvFocusable(shape = CircleShape)
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Yenile", tint = WweGoldAccent)
            }
        }

        if (showSearch) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onQueryChange,
                    placeholder = { Text("WWE maçı, güreşçi, RAW ara...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = WweGoldAccent,
                        unfocusedBorderColor = colors.borderSubtle,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    )
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(WweGoldAccent)
                        .clickable { onSearch() }
                        .tvFocusable(shape = RoundedCornerShape(12.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Text("Git", color = Color.Black, fontWeight = FontWeight.Black, fontSize = 13.sp)
                }
            }
        }

        // Sections: WWE, RAW, SmackDown, NXT, WWE Highlights, WWE Shows
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(WweSection.entries) { section ->
                val selected = section == selectedSection
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) WweGoldAccent else colors.surface)
                        .border(
                            width = 1.dp,
                            color = if (selected) WweGoldAccent else colors.borderSubtle,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectSection(section) }
                        .tvFocusable(shape = RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = section.title,
                        color = if (selected) Color.Black else colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        errorMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFEF4444).copy(alpha = 0.12f))
                    .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Text(msg, color = Color(0xFFFCA5A5), fontSize = 12.sp)
            }
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = WweGoldAccent)
                    Text("${selectedSection.title} YouTube'dan yükleniyor...", color = colors.textSecondary, fontSize = 12.sp)
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 230.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(videos, key = { it.videoId }) { video ->
                    val isResolvingThis = resolvingVideoId == video.videoId
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
                            .clickable(enabled = resolvingVideoId == null) { onPlayVideo(video) }
                            .tvFocusable(shape = RoundedCornerShape(14.dp))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                        ) {
                            AsyncImage(
                                model = video.thumbnailUrl,
                                contentDescription = video.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                                        )
                                    )
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f))
                                    .border(1.dp, WweGoldAccent, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isResolvingThis) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = WweGoldAccent)
                                } else {
                                    Icon(Icons.Outlined.PlayArrow, contentDescription = "Oynat", tint = WweGoldAccent, modifier = Modifier.size(22.dp))
                                }
                            }
                            if (video.durationLabel.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black.copy(alpha = 0.8f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(video.durationLabel, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = video.title,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = video.channelName,
                                    color = WweGoldAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                val meta = listOf(video.viewsLabel, video.publishedLabel)
                                    .filter { it.isNotBlank() }
                                    .joinToString(" · ")
                                if (meta.isNotBlank()) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(meta, color = colors.textSecondary, fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

