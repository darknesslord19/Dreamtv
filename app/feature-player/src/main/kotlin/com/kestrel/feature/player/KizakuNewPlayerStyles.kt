// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kestrel.core.network.DisguisedHlsMediaInterceptor
import com.kestrel.core.network.KestrelGlobalInterceptors
import com.kestrel.core.preferences.SubtitlePrefsStore
import com.kestrel.core.preferences.SubtitleVisualEffect
import com.kestrel.domain.model.StreamSource
import com.kestrel.domain.playback.PlaybackSession
import com.kestrel.feature.player.upscale.Anime4KPerfTier
import com.kestrel.feature.player.upscale.Anime4KShaderMode
import com.kestrel.feature.player.upscale.MaxUpscaleResolution
import com.kestrel.feature.player.upscale.UpscaleQualityProfile
import com.kestrel.feature.player.upscale.VideoUpscaleSettings
import java.util.Locale

private enum class CinemaInspectorTab(val shortLabel: String) {
    SERVERS("Servers"),
    UPSCALE("Upscale"),
    AUDIO("Audio"),
    SUBTITLES("Subs")
}

private val PLAYER_ACCENT = Color(0xFF9E6BFF)
private val PLAYER_SAGE_GREEN = Color(0xFF66E299)
private val PLAYER_GLASS_BG = Color(0xEB14151A)
private val PLAYER_SURFACE_CHIP = Color(0xFF23252C)

/**
 * Player Style A: Cinema Glass Inspector
 * - Real Servers, Video Quality (4K/1080p/720p/Auto), Audio tracks, Subtitle tracks & Online search
 * - Real OpenGL ES 2.0 Anime4K / 4K Upscaling hooked directly to UpscalePreferencesStore & UpscaleGlRenderer
 * - Real FFmpeg+ / Exo+ decoder engine switcher
 * - Zero tab/chip clipping & reports overlay visibility so Watch Party/AI Dub icons never overlap
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CinemaGlassPlayerHud(
    visible: Boolean,
    isLocked: Boolean,
    session: PlaybackSession,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    activeAudioLabel: String,
    activeSubtitleLabel: String,
    audioTracks: List<String> = emptyList(),
    subtitleTracks: List<String> = emptyList(),
    videoTracks: List<String> = emptyList(),
    activeVideoLabel: String = "Auto",
    upscaleSettings: VideoUpscaleSettings = VideoUpscaleSettings.DEFAULT,
    compareBeforeAfter: Boolean = false,
    internalEngineLabel: String? = null,
    isBackupEngineActive: Boolean = false,
    onUpdateUpscaleSettings: (VideoUpscaleSettings) -> Unit = {},
    onToggleCompare: (Boolean) -> Unit = {},
    onToggleInternalEngine: (() -> Unit)? = null,
    onBack: () -> Unit,
    onToggleLock: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekByMs: (Long) -> Unit,
    onSeekToFraction: (Float) -> Unit,
    onSelectSource: (StreamSource) -> Unit,
    onSelectAudioTrack: (String) -> Unit = {},
    onSelectSubtitleTrack: (String) -> Unit = {},
    onSelectVideoQuality: (String) -> Unit = {},
    onResetVideoAuto: () -> Unit = {},
    onOpenSpeedSheet: () -> Unit,
    onOpenEpisodesOnly: () -> Unit,
    onOpenColorShadersDrawer: () -> Unit,
    onRetryCloudflare: () -> Unit = {},
    onOverlayOpenChanged: (Boolean) -> Unit = {},
    onlineSubtitleContent: @Composable () -> Unit = {}
) {
    var inspectorOpen by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(CinemaInspectorTab.SERVERS) }
    var debugTelemetry by remember { mutableStateOf(false) }
    var subSourceTab by remember { mutableIntStateOf(1) } // 0=Source, 1=Embedded, 2=Online
    val subPrefs by SubtitlePrefsStore.state.collectAsStateWithLifecycle()

    val isUpscaleActive = upscaleSettings.upscaleEnabled || upscaleSettings.anime4kMode != Anime4KShaderMode.OFF
    val frac = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val remaining = (durationMs - positionMs).coerceAtLeast(0L)
    val allSources = remember(session.selectedSource.id, session.links.streams) {
        (listOf(session.selectedSource) + session.links.streams).distinctBy { it.id }
    }

    LaunchedEffect(inspectorOpen, isLocked) {
        onOverlayOpenChanged(inspectorOpen && !isLocked)
    }
    DisposableEffect(Unit) {
        onDispose { onOverlayOpenChanged(false) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = visible && !isLocked && !inspectorOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0x99000000), Color.Transparent, Color.Transparent, Color(0xBB000000))
                        )
                    )
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                // Top bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassCircleCtrl(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = session.details.title,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metaParts = buildList {
                            session.details.year?.let { add(it.toString()) }
                            add(activeVideoLabel.ifBlank { session.selectedSource.qualityLabel })
                            if (isUpscaleActive) {
                                add(
                                    if (upscaleSettings.anime4kMode != Anime4KShaderMode.OFF) {
                                        "Anime4K ${upscaleSettings.anime4kMode.displayName}"
                                    } else {
                                        "Upscale ${upscaleSettings.maxResolution.displayName}"
                                    }
                                )
                            }
                        }
                        Text(
                            text = metaParts.joinToString(" • "),
                            color = if (isUpscaleActive) PLAYER_SAGE_GREEN else Color(0xFFD0D5DD),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    GlassPillCtrl("${String.format(Locale.US, "%.1f", playbackSpeed)}x", onOpenSpeedSheet)
                    GlassCircleCtrl(onClick = { activeTab = CinemaInspectorTab.SERVERS; inspectorOpen = true }) {
                        Icon(Icons.Outlined.Dns, "Servers & Quality", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    GlassCircleCtrl(onClick = { activeTab = CinemaInspectorTab.SUBTITLES; inspectorOpen = true }) {
                        Icon(Icons.Outlined.ClosedCaption, "Subtitles", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                    GlassCircleCtrl(onClick = { activeTab = CinemaInspectorTab.AUDIO; inspectorOpen = true }) {
                        Icon(Icons.Outlined.GraphicEq, "Audio", tint = Color.White, modifier = Modifier.size(19.dp))
                    }
                    GlassCircleCtrl(onClick = { activeTab = CinemaInspectorTab.UPSCALE; inspectorOpen = true }) {
                        Icon(
                            Icons.Outlined.Settings,
                            "Upscale & Player Settings",
                            tint = if (isUpscaleActive) PLAYER_SAGE_GREEN else Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    GlassCircleCtrl(onClick = onToggleLock) {
                        Icon(Icons.Outlined.LockOpen, "Lock", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }

                // Center transport controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(26.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color(0x66000000))
                            .clickable { onSeekByMs(-10_000L) },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Outlined.Replay10, "Back 10s", tint = Color.White, modifier = Modifier.size(28.dp)) }
                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .background(Color(0x8833363C))
                            .clickable { onTogglePlayPause() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            contentDescription = "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(Color(0x66000000))
                            .clickable { onSeekByMs(10_000L) },
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Outlined.Forward10, "Forward 10s", tint = Color.White, modifier = Modifier.size(28.dp)) }
                }

                // Bottom seekbar + quick pills
                Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(fmtMs(positionMs), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Slider(
                            value = frac,
                            onValueChange = onSeekToFraction,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color(0x55FFFFFF)
                            )
                        )
                        Text("-${fmtMs(remaining)}", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GlassPillCtrl("Servers (${allSources.size})") {
                            activeTab = CinemaInspectorTab.SERVERS
                            inspectorOpen = true
                        }
                        GlassPillCtrl("Upscale${if (isUpscaleActive) " • ON" else ""}") {
                            activeTab = CinemaInspectorTab.UPSCALE
                            inspectorOpen = true
                        }
                        GlassPillCtrl("Shaders") { onOpenColorShadersDrawer() }
                        GlassPillCtrl("Up Next") { onOpenEpisodesOnly() }
                        if (debugTelemetry) {
                            GlassPillCtrl(
                                "${activeVideoLabel.ifBlank { session.selectedSource.qualityLabel }} • " +
                                    "GL:${if (isUpscaleActive) upscaleSettings.maxResolution.displayName else "Off"} • " +
                                    "A:${subPrefs.audioDelayMs}ms S:${subPrefs.subtitleDelayMs}ms"
                            ) {}
                        }
                    }
                }
            }
        }

        if (isLocked) {
            GlassCircleCtrl(
                onClick = onToggleLock,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(20.dp)
            ) { Icon(Icons.Outlined.Lock, "Unlock", tint = Color.White, modifier = Modifier.size(20.dp)) }
        }

        // Scrim tap closes the right-side Inspector cleanly
        if (inspectorOpen && !isLocked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x44000000))
                    .clickable { inspectorOpen = false }
            )
        }

        // Right-side frosted glass Inspector Panel (wider, zero clipping)
        AnimatedVisibility(
            visible = inspectorOpen && !isLocked,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(364.dp)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(PLAYER_GLASS_BG)
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(24.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when (activeTab) {
                            CinemaInspectorTab.SERVERS -> "Servers & Quality"
                            CinemaInspectorTab.UPSCALE -> "4K Upscale & Shaders"
                            CinemaInspectorTab.AUDIO -> "Audio Tracks"
                            CinemaInspectorTab.SUBTITLES -> "Subtitle Settings"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    GlassCircleCtrl(onClick = { inspectorOpen = false }) {
                        Icon(Icons.Outlined.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }

                // Equal-weight 4-tab bar — ZERO horizontal overflow or clipping
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0E0F13))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CinemaInspectorTab.entries.forEach { tab ->
                        val active = tab == activeTab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (active) PLAYER_ACCENT else Color.Transparent)
                                .clickable { activeTab = tab }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tab.shortLabel,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (activeTab) {
                        CinemaInspectorTab.SERVERS -> {
                            // Real Stream Quality Variants from ExoPlayer
                            item {
                                Text(
                                    text = "VİDEO KALİTESİ",
                                    color = Color(0xFF9EA6B3),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val autoSelected = activeVideoLabel.equals("Auto", ignoreCase = true) || videoTracks.isEmpty()
                                    SelectableChip(label = "Auto", selected = autoSelected, accent = PLAYER_SAGE_GREEN) {
                                        onResetVideoAuto()
                                    }
                                    videoTracks.forEach { qLabel ->
                                        SelectableChip(
                                            label = qLabel,
                                            selected = qLabel == activeVideoLabel,
                                            accent = PLAYER_SAGE_GREEN
                                        ) {
                                            onSelectVideoQuality(qLabel)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                HorizontalDivider(color = Color(0x22FFFFFF))
                            }

                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PLAYER_ACCENT)
                                        .clickable {
                                            KestrelGlobalInterceptors.cloudflareResetDelegate?.invoke()
                                            DisguisedHlsMediaInterceptor.clearHostCache()
                                            onRetryCloudflare()
                                            inspectorOpen = false
                                        }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "Cloudflare'i Aş ve Sunucuyu Tekrar Dene",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            item {
                                Text(
                                    text = "YAYIN SUNUCULARI (${allSources.size})",
                                    color = Color(0xFF9EA6B3),
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }

                            items(allSources, key = { it.id }) { src ->
                                val active = src.id == session.selectedSource.id
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (active) Color(0xFF2B3530) else PLAYER_SURFACE_CHIP)
                                        .border(
                                            width = if (active) 1.dp else 0.dp,
                                            color = if (active) PLAYER_SAGE_GREEN.copy(alpha = 0.7f) else Color.Transparent,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            onSelectSource(src)
                                            inspectorOpen = false
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = src.extractorName.ifBlank { src.providerName },
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 12.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${src.providerName} • ${src.qualityLabel} • ${src.format.name}",
                                            color = Color(0xFFB7C0C9),
                                            fontSize = 10.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (active) {
                                        Icon(Icons.Outlined.Check, null, tint = PLAYER_SAGE_GREEN, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }

                        CinemaInspectorTab.UPSCALE -> {
                            // Real live Anime4K GPU shader modes connected to UpscaleGlRenderer
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isUpscaleActive) Color(0xFF1F3329) else PLAYER_SURFACE_CHIP)
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = if (isUpscaleActive) "GPU Upscaler Active" else "GPU Upscaler Off",
                                            color = if (isUpscaleActive) PLAYER_SAGE_GREEN else Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            text = if (isUpscaleActive) {
                                                "${upscaleSettings.anime4kMode.displayName} • ${upscaleSettings.maxResolution.displayName} • ${upscaleSettings.anime4kIntensityPercent}%"
                                            } else {
                                                "Tap a mode below to mount OpenGL ES Anime4K shader"
                                            },
                                            color = Color(0xFFB8C2CE),
                                            fontSize = 10.5.sp
                                        )
                                    }
                                    Switch(
                                        checked = isUpscaleActive,
                                        onCheckedChange = { enable ->
                                            if (enable) {
                                                onUpdateUpscaleSettings(
                                                    upscaleSettings.copy(
                                                        upscaleEnabled = true,
                                                        anime4kInstalled = true,
                                                        anime4kMode = if (upscaleSettings.anime4kMode == Anime4KShaderMode.OFF) {
                                                            Anime4KShaderMode.MODE_A
                                                        } else {
                                                            upscaleSettings.anime4kMode
                                                        },
                                                        qualityProfile = UpscaleQualityProfile.ULTRA_4K,
                                                        maxResolution = MaxUpscaleResolution.UHD_4K
                                                    )
                                                )
                                            } else {
                                                onUpdateUpscaleSettings(
                                                    upscaleSettings.copy(
                                                        upscaleEnabled = false,
                                                        anime4kMode = Anime4KShaderMode.OFF
                                                    )
                                                )
                                            }
                                        },
                                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = PLAYER_SAGE_GREEN)
                                    )
                                }
                            }

                            item {
                                Text("ANIME4K SHADER PRESET", color = Color(0xFF9EA6B3), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Anime4KShaderMode.entries.forEach { mode ->
                                        val selected = upscaleSettings.anime4kMode == mode &&
                                            (mode == Anime4KShaderMode.OFF || isUpscaleActive)
                                        SelectableChip(
                                            label = mode.displayName,
                                            selected = selected,
                                            accent = if (mode == Anime4KShaderMode.OFF) Color(0xFF555B66) else PLAYER_ACCENT
                                        ) {
                                            onUpdateUpscaleSettings(
                                                upscaleSettings.copy(
                                                    upscaleEnabled = mode != Anime4KShaderMode.OFF,
                                                    anime4kInstalled = true,
                                                    anime4kMode = mode
                                                )
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                Text("KALİTE SEVİYESİ", color = Color(0xFF9EA6B3), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf(
                                        Triple("Fast", Anime4KPerfTier.MID_RANGE, MaxUpscaleResolution.FHD_1080P to UpscaleQualityProfile.FAST),
                                        Triple("Balanced", Anime4KPerfTier.MID_RANGE, MaxUpscaleResolution.QHD_1440P to UpscaleQualityProfile.BALANCED),
                                        Triple("4K Ultra", Anime4KPerfTier.HIGH_END, MaxUpscaleResolution.UHD_4K to UpscaleQualityProfile.ULTRA_4K)
                                    ).forEach { (label, tier, pair) ->
                                        val (res, profile) = pair
                                        val active = upscaleSettings.qualityProfile == profile && upscaleSettings.maxResolution == res
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(if (active) PLAYER_SAGE_GREEN else PLAYER_SURFACE_CHIP)
                                                .clickable {
                                                    onUpdateUpscaleSettings(
                                                        upscaleSettings.copy(
                                                            upscaleEnabled = true,
                                                            anime4kMode = if (upscaleSettings.anime4kMode == Anime4KShaderMode.OFF) {
                                                                Anime4KShaderMode.MODE_A
                                                            } else {
                                                                upscaleSettings.anime4kMode
                                                            },
                                                            anime4kPerfTier = tier,
                                                            maxResolution = res,
                                                            qualityProfile = profile
                                                        )
                                                    )
                                                }
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (active) Color(0xFF0E1812) else Color.White,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }

                            item {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Çizgileri Keskinleştir", color = Color(0xFFDDE3EC), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${upscaleSettings.anime4kIntensityPercent}%", color = PLAYER_SAGE_GREEN, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                Slider(
                                    value = upscaleSettings.anime4kIntensityPercent.toFloat(),
                                    onValueChange = { pct ->
                                        onUpdateUpscaleSettings(
                                            upscaleSettings.copy(
                                                upscaleEnabled = true,
                                                anime4kMode = if (upscaleSettings.anime4kMode == Anime4KShaderMode.OFF) {
                                                    Anime4KShaderMode.MODE_A
                                                } else {
                                                    upscaleSettings.anime4kMode
                                                },
                                                anime4kIntensityPercent = pct.toInt().coerceIn(10, 100)
                                            )
                                        )
                                    },
                                    valueRange = 10f..100f,
                                    colors = SliderDefaults.colors(thumbColor = PLAYER_SAGE_GREEN, activeTrackColor = PLAYER_SAGE_GREEN)
                                )
                                InspectorSwitchRow("Force 4K Supersampling", upscaleSettings.maxResolution == MaxUpscaleResolution.UHD_4K && upscaleSettings.upscaleEnabled) { on ->
                                    onUpdateUpscaleSettings(
                                        upscaleSettings.copy(
                                            upscaleEnabled = on,
                                            anime4kMode = if (on && upscaleSettings.anime4kMode == Anime4KShaderMode.OFF) {
                                                Anime4KShaderMode.MODE_AA
                                            } else if (!on) {
                                                Anime4KShaderMode.OFF
                                            } else {
                                                upscaleSettings.anime4kMode
                                            },
                                            maxResolution = if (on) MaxUpscaleResolution.UHD_4K else MaxUpscaleResolution.FHD_1080P,
                                            qualityProfile = if (on) UpscaleQualityProfile.ULTRA_4K else UpscaleQualityProfile.BALANCED,
                                            anime4kPerfTier = if (on) Anime4KPerfTier.HIGH_END else Anime4KPerfTier.MID_RANGE
                                        )
                                    )
                                }
                                InspectorSwitchRow("Gradient Debanding", upscaleSettings.debandingEnabled) {
                                    onUpdateUpscaleSettings(upscaleSettings.copy(debandingEnabled = it))
                                }
                                InspectorSwitchRow("Split Before / After", compareBeforeAfter) {
                                    onToggleCompare(it)
                                }
                                InspectorSwitchRow("Debug Telemetry", debugTelemetry) {
                                    debugTelemetry = it
                                }
                                HorizontalDivider(color = Color(0x24FFFFFF), modifier = Modifier.padding(vertical = 4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    if (onToggleInternalEngine != null) {
                                        ActionMiniButton(
                                            icon = Icons.Outlined.Memory,
                                            label = if (isBackupEngineActive) "Switch to Exo+" else "Switch to FFmpeg+",
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            onToggleInternalEngine()
                                            inspectorOpen = false
                                        }
                                    }
                                    ActionMiniButton(
                                        icon = Icons.Outlined.Tune,
                                        label = "Full Shader Lab",
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        inspectorOpen = false
                                        onOpenColorShadersDrawer()
                                    }
                                }
                                if (!internalEngineLabel.isNullOrBlank()) {
                                    Text(
                                        text = "Etkin çözücü: $internalEngineLabel",
                                        color = Color(0xFF9EA6B3),
                                        fontSize = 10.5.sp,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }

                        CinemaInspectorTab.AUDIO -> {
                            item {
                                Text("GÖMÜLÜ SES PARÇALARI", color = Color(0xFF9EA6B3), fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                            if (audioTracks.isEmpty()) {
                                item {
                                    Text(
                                        text = "Bu yayın yalnızca bir ses parçası ($activeAudioLabel) bildirdi.",
                                        color = Color(0xFFB7C0C9),
                                        fontSize = 12.sp
                                    )
                                }
                            } else {
                                items(audioTracks) { track ->
                                    val selected = track == activeAudioLabel
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (selected) Color(0xFF2B3530) else PLAYER_SURFACE_CHIP)
                                            .clickable { onSelectAudioTrack(track) }
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = track,
                                            color = if (selected) PLAYER_SAGE_GREEN else Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (selected) {
                                            Icon(Icons.Outlined.Check, null, tint = PLAYER_SAGE_GREEN, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                            if (onToggleInternalEngine != null) {
                                item {
                                    ActionMiniButton(
                                        icon = Icons.Outlined.Memory,
                                        label = if (isBackupEngineActive) "No sound? Switch to Exo+" else "No sound? Try FFmpeg+ Audio",
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        onToggleInternalEngine()
                                    }
                                }
                            }
                            item {
                                HorizontalDivider(color = Color(0x24FFFFFF), modifier = Modifier.padding(vertical = 4.dp))
                                DelayControlBlock(
                                    label = "Live Audio Delay",
                                    valueMs = subPrefs.audioDelayMs,
                                    range = -2000f..2000f,
                                    accent = PLAYER_ACCENT
                                ) { SubtitlePrefsStore.update(subPrefs.copy(audioDelayMs = it)) }
                            }
                        }

                        CinemaInspectorTab.SUBTITLES -> {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Color(0xFF0E0F13))
                                        .padding(3.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf("Source", "Embedded", "Online").forEachIndexed { idx, label ->
                                        val active = idx == subSourceTab
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(if (active) PLAYER_ACCENT else Color.Transparent)
                                                .clickable { subSourceTab = idx }
                                                .padding(vertical = 8.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(label, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        }
                                    }
                                }
                            }

                            if (subSourceTab == 2) {
                                item { onlineSubtitleContent() }
                            } else {
                                item {
                                    val offSelected = activeSubtitleLabel.equals("Off", true) ||
                                        activeSubtitleLabel.equals("Off / None", true) ||
                                        activeSubtitleLabel.isBlank()
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (offSelected) Color(0xFF2B3530) else PLAYER_SURFACE_CHIP)
                                            .clickable { onSelectSubtitleTrack("") }
                                            .padding(horizontal = 12.dp, vertical = 9.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Kapalı / Yok", color = if (offSelected) PLAYER_SAGE_GREEN else Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                        if (offSelected) Icon(Icons.Outlined.Check, null, tint = PLAYER_SAGE_GREEN, modifier = Modifier.size(18.dp))
                                    }
                                }
                                if (subtitleTracks.isEmpty()) {
                                    item {
                                        Text(
                                            text = "No embedded subtitle tracks in this stream. Switch to the Online tab above to search OpenSubtitles / Wyzie / Auto-Translate.",
                                            color = Color(0xFFB7C0C9),
                                            fontSize = 11.5.sp
                                        )
                                    }
                                } else {
                                    items(subtitleTracks) { track ->
                                        val selected = track == activeSubtitleLabel
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (selected) Color(0xFF2B3530) else PLAYER_SURFACE_CHIP)
                                                .clickable { onSelectSubtitleTrack(track) }
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = track,
                                                color = if (selected) PLAYER_SAGE_GREEN else Color.White,
                                                fontSize = 12.5.sp,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (selected) Icon(Icons.Outlined.Check, null, tint = PLAYER_SAGE_GREEN, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }

                            item {
                                HorizontalDivider(color = Color(0x24FFFFFF), modifier = Modifier.padding(vertical = 4.dp))
                                Text("Görsel Efekt", color = Color(0xFFBDC0CA), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(6.dp))
                                // FlowRow fixes "Accent Neon" clipping completely!
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        SubtitleVisualEffect.OUTLINE to "Crisp Outline",
                                        SubtitleVisualEffect.DROP_SHADOW to "Drop Shadow",
                                        SubtitleVisualEffect.NEON_GLOW to "Accent Neon"
                                    ).forEach { (fx, label) ->
                                        val active = subPrefs.effect == fx
                                        SelectableChip(label = label, selected = active, accent = PLAYER_ACCENT) {
                                            SubtitlePrefsStore.update(subPrefs.copy(effect = fx))
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text("Yazı Boyutu (${subPrefs.fontSizeSp}sp)", color = Color(0xFFD8DCE6), fontSize = 12.sp)
                                Slider(
                                    value = subPrefs.fontSizeSp.toFloat(),
                                    onValueChange = { SubtitlePrefsStore.update(subPrefs.copy(fontSizeSp = it.toInt())) },
                                    valueRange = 14f..36f,
                                    colors = SliderDefaults.colors(thumbColor = PLAYER_ACCENT, activeTrackColor = PLAYER_ACCENT)
                                )
                                Text("Arka Plan Opaklığı (%${(subPrefs.backgroundOpacity * 100).toInt()})", color = Color(0xFFD8DCE6), fontSize = 12.sp)
                                Slider(
                                    value = subPrefs.backgroundOpacity,
                                    onValueChange = { SubtitlePrefsStore.update(subPrefs.copy(backgroundOpacity = it)) },
                                    valueRange = 0f..0.9f,
                                    colors = SliderDefaults.colors(thumbColor = PLAYER_ACCENT, activeTrackColor = PLAYER_ACCENT)
                                )
                                InspectorSwitchRow("Bilingual Dual Subtitles", subPrefs.bilingualEnabled) {
                                    SubtitlePrefsStore.update(subPrefs.copy(bilingualEnabled = it))
                                }
                                DelayControlBlock(
                                    label = "Subtitle Delay",
                                    valueMs = subPrefs.subtitleDelayMs,
                                    range = -5000f..5000f,
                                    accent = PLAYER_ACCENT
                                ) { SubtitlePrefsStore.update(subPrefs.copy(subtitleDelayMs = it)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Player Style B: Classic Stream + Real Two-Column Audio/Subtitle Drawer & Quality/Server Picker
 */
@Composable
fun ClassicStreamPlayerHud(
    visible: Boolean,
    isLocked: Boolean,
    session: PlaybackSession,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    aspectLabel: String,
    activeAudioLabel: String,
    activeSubtitleLabel: String,
    audioTracks: List<String> = emptyList(),
    subtitleTracks: List<String> = emptyList(),
    videoTracks: List<String> = emptyList(),
    activeVideoLabel: String = "Auto",
    onBack: () -> Unit,
    onToggleLock: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekByMs: (Long) -> Unit,
    onSeekToFraction: (Float) -> Unit,
    onCycleAspectRatio: () -> Unit,
    onOpenSpeedSheet: () -> Unit,
    onOpenSourcesOnly: () -> Unit,
    onOpenColorShadersDrawer: () -> Unit = {},
    onSelectSource: (StreamSource) -> Unit = {},
    onSelectAudioTrack: (String) -> Unit = {},
    onSelectSubtitleTrack: (String) -> Unit = {},
    onSelectVideoQuality: (String) -> Unit = {},
    onResetVideoAuto: () -> Unit = {},
    onOpenOnlineSubtitles: () -> Unit = {},
    onEnterPip: () -> Unit,
    onOverlayOpenChanged: (Boolean) -> Unit = {}
) {
    var dualDrawerOpen by remember { mutableStateOf(false) }
    var qualityPopoverOpen by remember { mutableStateOf(false) }
    var showDelayPanel by remember { mutableStateOf(false) }
    var lastSelectedSub by remember { mutableStateOf(activeSubtitleLabel) }
    val subPrefs by SubtitlePrefsStore.state.collectAsStateWithLifecycle()

    val isSubtitleEnabled = activeSubtitleLabel.isNotBlank() &&
        !activeSubtitleLabel.equals("Off", ignoreCase = true) &&
        !activeSubtitleLabel.equals("Off / None", ignoreCase = true)

    val frac = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val allSources = remember(session.selectedSource.id, session.links.streams) {
        (listOf(session.selectedSource) + session.links.streams).distinctBy { it.id }
    }

    LaunchedEffect(activeSubtitleLabel) {
        if (isSubtitleEnabled) lastSelectedSub = activeSubtitleLabel
    }
    LaunchedEffect(dualDrawerOpen, qualityPopoverOpen, isLocked) {
        onOverlayOpenChanged((dualDrawerOpen || qualityPopoverOpen) && !isLocked)
    }
    DisposableEffect(Unit) {
        onDispose { onOverlayOpenChanged(false) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = visible && !isLocked && !dualDrawerOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(Color(0x88000000), Color.Transparent, Color(0xAA000000))))
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White)
                    }
                    Text(
                        text = session.details.title,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    TopTextIcon("TV", Icons.Outlined.Cast, onEnterPip)
                    TopTextIcon("Upscale", Icons.Outlined.Tune, onOpenColorShadersDrawer)
                    TopTextIcon("Servers", Icons.Outlined.Dns, onOpenSourcesOnly)
                    TopTextIcon("Audio/Sub", Icons.Outlined.Settings) {
                        qualityPopoverOpen = false
                        dualDrawerOpen = true
                    }
                }

                // Left Tap to Lock
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clickable { onToggleLock() }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Outlined.LockOpen, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    Text("Kilitlemek için dokun", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }

                // Center (10) || (10)
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(38.dp)
                ) {
                    IconButton(onClick = { onSeekByMs(-10_000L) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Replay10, "Back 10s", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                    IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(64.dp)) {
                        Icon(
                            if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                            "Play/Pause",
                            tint = Color.White,
                            modifier = Modifier.size(50.dp)
                        )
                    }
                    IconButton(onClick = { onSeekByMs(10_000L) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Forward10, "Forward 10s", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                }

                // Bottom seekbar + controls
                Column(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(fmtMs(positionMs), color = Color.White, fontSize = 12.sp)
                        Slider(
                            value = frac,
                            onValueChange = onSeekToFraction,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = Color.White,
                                inactiveTrackColor = Color(0x55FFFFFF)
                            )
                        )
                        Text(fmtMs(durationMs), color = Color.White, fontSize = 12.sp)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = onTogglePlayPause) {
                            Icon(if (isPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, "Play/Pause", tint = Color.White)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(aspectLabel, color = Color.White, fontSize = 13.sp, modifier = Modifier.clickable { onCycleAspectRatio() })
                            Text("Ses ve Altyazı", color = Color.White, fontSize = 13.sp, modifier = Modifier.clickable {
                                qualityPopoverOpen = false
                                dualDrawerOpen = true
                            })
                            Text(
                                text = "${String.format(Locale.US, "%.1f", playbackSpeed)}x",
                                color = Color.White,
                                fontSize = 13.sp,
                                modifier = Modifier.clickable { onOpenSpeedSheet() }
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x6622262D))
                                    .clickable { qualityPopoverOpen = !qualityPopoverOpen }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Outlined.HighQuality, null, tint = PLAYER_SAGE_GREEN, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (activeVideoLabel.equals("Auto", true)) session.selectedSource.qualityLabel else activeVideoLabel,
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isLocked) {
            GlassCircleCtrl(
                onClick = onToggleLock,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(20.dp)
            ) {
                Icon(Icons.Outlined.Lock, "Unlock", tint = Color.White)
            }
        }

        // Inline Real Quality + Server Popover (bottom-right above Quality pill)
        AnimatedVisibility(
            visible = qualityPopoverOpen && !dualDrawerOpen && !isLocked,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 74.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(260.dp)
                    .heightIn(max = 320.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xEE101216))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(18.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Kalite ve Sunucular", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                    Icon(
                        Icons.Outlined.Close,
                        "Close",
                        tint = Color.White,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { qualityPopoverOpen = false }
                    )
                }
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        Text("ÇÖZÜNÜRLÜK", color = Color(0xFF9CA3AF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    item {
                        PopoverOptionRow("Auto", activeVideoLabel.equals("Auto", true) || videoTracks.isEmpty()) {
                            onResetVideoAuto()
                            qualityPopoverOpen = false
                        }
                    }
                    items(videoTracks) { q ->
                        PopoverOptionRow(q, q == activeVideoLabel) {
                            onSelectVideoQuality(q)
                            qualityPopoverOpen = false
                        }
                    }
                    item {
                        HorizontalDivider(color = Color(0x22FFFFFF), modifier = Modifier.padding(vertical = 2.dp))
                        Text("SUNUCULAR (${allSources.size})", color = Color(0xFF9CA3AF), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    items(allSources, key = { it.id }) { src ->
                        val active = src.id == session.selectedSource.id
                        PopoverOptionRow("${src.extractorName.ifBlank { src.providerName }} (${src.qualityLabel})", active) {
                            onSelectSource(src)
                            qualityPopoverOpen = false
                        }
                    }
                }
            }
        }

        // Scrim tap closes two-column drawer
        if (dualDrawerOpen && !isLocked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x44000000))
                    .clickable { dualDrawerOpen = false }
            )
        }

        // Right-side REAL TWO-COLUMN Audio & Bilingual Subtitle Drawer
        AnimatedVisibility(
            visible = dualDrawerOpen && !isLocked,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(460.dp)
                    .background(Color(0xF00B0D10))
                    .border(1.dp, Color(0x26FFFFFF))
                    .padding(16.dp)
            ) {
                // Left column: REAL scrollable ExoPlayer Audio Tracks
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Ses (${audioTracks.size.coerceAtLeast(1)})", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (audioTracks.isEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1A2820))
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(activeAudioLabel.ifBlank { "Original" }, color = PLAYER_SAGE_GREEN, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Icon(Icons.Outlined.Check, null, tint = PLAYER_SAGE_GREEN, modifier = Modifier.size(16.dp))
                                }
                            }
                        } else {
                            items(audioTracks) { track ->
                                val active = track == activeAudioLabel
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (active) Color(0xFF1A2820) else Color.Transparent)
                                        .clickable { onSelectAudioTrack(track) }
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = track,
                                        color = if (active) PLAYER_SAGE_GREEN else Color.White,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (active) Icon(Icons.Outlined.Check, null, tint = PLAYER_SAGE_GREEN, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1C2026))
                            .clickable {
                                dualDrawerOpen = false
                                onOpenSourcesOnly()
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Dns, null, tint = PLAYER_SAGE_GREEN, modifier = Modifier.size(15.dp))
                        Text("Sunucu Değiştir", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(Color(0x33FFFFFF)))

                // Right column: REAL Subtitle tracks + Bilingual + Online + Style + Delay
                Column(
                    modifier = Modifier
                        .weight(1.35f)
                        .fillMaxHeight()
                        .padding(start = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Altyazı", color = Color.White, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                        Switch(
                            checked = isSubtitleEnabled,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    val target = lastSelectedSub.takeIf {
                                        it.isNotBlank() && !it.equals("Off", true) && !it.equals("Off / None", true)
                                    } ?: subtitleTracks.firstOrNull().orEmpty()
                                    if (target.isNotBlank()) onSelectSubtitleTrack(target) else {
                                        dualDrawerOpen = false
                                        onOpenOnlineSubtitles()
                                    }
                                } else {
                                    onSelectSubtitleTrack("")
                                }
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Çift Dil", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = subPrefs.bilingualEnabled,
                            onCheckedChange = { SubtitlePrefsStore.update(subPrefs.copy(bilingualEnabled = it)) }
                        )
                    }

                    if (showDelayPanel) {
                        DelayControlBlock("Audio Delay", subPrefs.audioDelayMs, -2000f..2000f, PLAYER_SAGE_GREEN) {
                            SubtitlePrefsStore.update(subPrefs.copy(audioDelayMs = it))
                        }
                        DelayControlBlock("Subtitle Delay", subPrefs.subtitleDelayMs, -5000f..5000f, PLAYER_SAGE_GREEN) {
                            SubtitlePrefsStore.update(subPrefs.copy(subtitleDelayMs = it))
                        }
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            item {
                                val offActive = !isSubtitleEnabled
                                PopoverOptionRow("Off / None", offActive) { onSelectSubtitleTrack("") }
                            }
                            items(subtitleTracks) { track ->
                                PopoverOptionRow(track, track == activeSubtitleLabel) {
                                    onSelectSubtitleTrack(track)
                                }
                            }
                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF1A222E))
                                        .clickable {
                                            dualDrawerOpen = false
                                            onOpenOnlineSubtitles()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Outlined.CloudDownload, null, tint = PLAYER_SAGE_GREEN, modifier = Modifier.size(16.dp))
                                    Text("İnternette Ara / Çevir", color = PLAYER_SAGE_GREEN, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.clickable {
                                val nextFx = when (subPrefs.effect) {
                                    SubtitleVisualEffect.OUTLINE -> SubtitleVisualEffect.DROP_SHADOW
                                    SubtitleVisualEffect.DROP_SHADOW -> SubtitleVisualEffect.NEON_GLOW
                                    else -> SubtitleVisualEffect.OUTLINE
                                }
                                SubtitlePrefsStore.update(subPrefs.copy(effect = nextFx))
                            },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Outlined.Tune, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Text("Stil", color = Color.White, fontSize = 12.5.sp)
                        }
                        Text(
                            text = "Gecikme",
                            color = if (showDelayPanel) PLAYER_SAGE_GREEN else Color.White,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable { showDelayPanel = !showDelayPanel }
                        )
                        IconButton(onClick = { dualDrawerOpen = false }) {
                            Icon(Icons.Outlined.Close, "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Live Bilingual Dual-Subtitle Overlay
 */
@Composable
fun BilingualSubtitleOverlay(
    primaryLine: String,
    secondaryLine: String?,
    modifier: Modifier = Modifier
) {
    val subPrefs by SubtitlePrefsStore.state.collectAsStateWithLifecycle()
    if (primaryLine.isBlank() && secondaryLine.isNullOrBlank()) return
    val shadow = when (subPrefs.effect) {
        SubtitleVisualEffect.OUTLINE -> Shadow(Color.Black, blurRadius = 5f)
        SubtitleVisualEffect.DROP_SHADOW -> Shadow(Color.Black.copy(alpha = 0.95f), blurRadius = 11f)
        SubtitleVisualEffect.NEON_GLOW -> Shadow(PLAYER_ACCENT, blurRadius = 14f)
        else -> null
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = subPrefs.verticalOffsetDp.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(subPrefs.backgroundColorHex).copy(alpha = subPrefs.backgroundOpacity.coerceIn(0f, 0.9f)))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (subPrefs.bilingualEnabled && !secondaryLine.isNullOrBlank()) {
            Text(
                text = secondaryLine,
                style = TextStyle(color = Color(subPrefs.textColorHex), fontSize = subPrefs.fontSizeSp.sp, fontWeight = FontWeight.SemiBold, shadow = shadow),
                textAlign = TextAlign.Center
            )
        }
        if (primaryLine.isNotBlank()) {
            Text(
                text = primaryLine,
                style = TextStyle(color = Color.White, fontSize = (subPrefs.fontSizeSp - 2).coerceAtLeast(13).sp, fontWeight = FontWeight.Medium, shadow = shadow),
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun SelectableChip(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) accent else PLAYER_SURFACE_CHIP)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected && accent == PLAYER_SAGE_GREEN) Color(0xFF0E1812) else Color.White,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
private fun PopoverOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFF1D3025) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = if (selected) PLAYER_SAGE_GREEN else Color.White,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (selected) {
            Icon(Icons.Outlined.Check, null, tint = PLAYER_SAGE_GREEN, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun ActionMiniButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(PLAYER_SURFACE_CHIP)
            .border(1.dp, Color(0x28FFFFFF), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = PLAYER_SAGE_GREEN, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DelayControlBlock(
    label: String,
    valueMs: Long,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onChange: (Long) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color(0xFFDDE3EC), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text("${if (valueMs >= 0) "+" else ""}${valueMs}ms", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = valueMs.toFloat(),
            onValueChange = { onChange(it.toLong()) },
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(-100L to "-100", 0L to "Reset", 100L to "+100").forEach { (delta, text) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF282B31))
                        .clickable {
                            onChange(
                                if (delta == 0L) 0L else (valueMs + delta).coerceIn(range.start.toLong(), range.endInclusive.toLong())
                            )
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) { Text(text, color = Color.White, fontSize = 10.5.sp) }
            }
        }
    }
}

@Composable
private fun InspectorSwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun GlassCircleCtrl(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color(0x7A212327))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun GlassPillCtrl(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x7A212327))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) { Text(text, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}

@Composable
private fun TopTextIcon(label: String, icon: ImageVector, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .padding(horizontal = 7.dp)
            .clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, label, tint = Color.White, modifier = Modifier.size(19.dp))
        Text(label, color = Color.White, fontSize = 10.sp, maxLines = 1)
    }
}

private fun fmtMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%02d:%02d", m, s)
}
