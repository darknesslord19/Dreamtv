// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.player

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kestrel.core.preferences.AppUiStylePrefsStore
import com.kestrel.core.preferences.KizakuLandscapePlayerStyle
import com.kestrel.core.preferences.KizakuPortraitPlayerStyle
import com.kestrel.domain.model.Episode
import com.kestrel.domain.model.PlayerCustomizationSettings
import com.kestrel.domain.model.StreamSource
import com.kestrel.domain.playback.PlaybackSession
import com.kestrel.feature.player.upscale.ColorAndShadersSheet
import com.kestrel.feature.player.upscale.VideoUpscaleSettings
import kotlinx.coroutines.delay

@Composable
fun KestrelAdaptivePlayerHost(
    activity: Activity?,
    session: PlaybackSession,
    playerCust: PlayerCustomizationSettings,
    initialLandscape: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    isMuted: Boolean,
    controlsVisible: Boolean,
    isControlsLocked: Boolean,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    aspectLabel: String,
    activeAudioLabel: String,
    activeSubtitleLabel: String,
    previousEpisode: Episode?,
    nextEpisode: Episode?,
    autoPlayNext: Boolean,
    activeSkipSegment: SkipSegment?,
    upscaleSettings: VideoUpscaleSettings = VideoUpscaleSettings.DEFAULT,
    onUpdateUpscaleSettings: (VideoUpscaleSettings) -> Unit = {},
    compareBeforeAfter: Boolean = false,
    onToggleCompare: (Boolean) -> Unit = {},
    compareSplitFraction: Float = 0.5f,
    onUpdateCompareSplit: (Float) -> Unit = {},
    videoSurface: @Composable () -> Unit,
    onToggleControls: () -> Unit,
    onToggleLock: () -> Unit,
    onBack: () -> Unit,
    quickHopMs: Long = 10_000L,
    onTogglePlayPause: () -> Unit,
    onToggleMute: () -> Unit,
    onSeekByMs: (Long) -> Unit,
    onSeekToFraction: (Float) -> Unit,
    onSkipSegment: (SkipSegment) -> Unit,
    onSelectEpisode: (Episode) -> Unit,
    onSelectSource: (StreamSource) -> Unit = {},
    onSelectAudioTrack: (String) -> Unit = {},
    onSelectSubtitleTrack: (String) -> Unit = {},
    onSelectVideoQuality: (String) -> Unit = {},
    onResetVideoAuto: () -> Unit = {},
    onOpenEpisodesSheet: () -> Unit,
    onOpenSourcesSheet: () -> Unit,
    onOpenAudioSubtitlesSheet: () -> Unit,
    hindiDubActive: Boolean = false,
    onOpenAiDubSheet: () -> Unit = {},
    onOpenSpeedSheet: () -> Unit,
    onCycleAspectRatio: () -> Unit,
    onToggleAutoPlayNext: (Boolean) -> Unit,
    onEnterPip: () -> Unit,
    onInteract: () -> Unit,
    onlineSubtitleContent: @Composable () -> Unit = {},
    audioTracks: List<String> = emptyList(),
    subtitleTracks: List<String> = emptyList(),
    videoTracks: List<String> = emptyList(),
    activeVideoLabel: String = "Auto",
    internalEngineLabel: String? = null,
    isBackupEngineActive: Boolean = false,
    onToggleInternalEngine: (() -> Unit)? = null,
    onOrientationChanged: (Boolean) -> Unit = {},
    onOverlayOpenChanged: (Boolean) -> Unit = {},
    onHudSpinnerActiveChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AppUiStylePrefsStore.initialize(context)
    }

    val uiStyle by AppUiStylePrefsStore.state.collectAsStateWithLifecycle()
    var isLandscapeMode by remember(initialLandscape) { mutableStateOf(initialLandscape) }
    var activeDrawer by remember { mutableStateOf(KizakuPlayerDrawerKind.NONE) }
    var showColorShadersDrawer by remember { mutableStateOf(false) }
    var childOverlayOpen by remember { mutableStateOf(false) }
    var landscapeBoxSize by remember { mutableStateOf(IntSize.Zero) }

    var doubleTapSide by remember { mutableIntStateOf(0) }
    var doubleTapAccumulatedSec by remember { mutableIntStateOf(0) }
    var doubleTapNonce by remember { mutableIntStateOf(0) }
    var lastDoubleTapAtMs by remember { mutableLongStateOf(0L) }

    LaunchedEffect(doubleTapNonce) {
        if (doubleTapNonce > 0) {
            delay(850L)
            doubleTapSide = 0
            doubleTapAccumulatedSec = 0
        }
    }

    LaunchedEffect(isLandscapeMode) {
        onOrientationChanged(isLandscapeMode)
    }
    LaunchedEffect(activeDrawer, showColorShadersDrawer, childOverlayOpen) {
        onOverlayOpenChanged(
            activeDrawer != KizakuPlayerDrawerKind.NONE || showColorShadersDrawer || childOverlayOpen
        )
    }
    val hudHandlesSpinner = (isLandscapeMode && (uiStyle.landscapePlayerStyle == KizakuLandscapePlayerStyle.CAPSULE_DOCK_PRO ||
        uiStyle.landscapePlayerStyle == KizakuLandscapePlayerStyle.THEATER_CLEAN_BAR)) ||
        (!isLandscapeMode && uiStyle.portraitPlayerStyle == KizakuPortraitPlayerStyle.CLASSIC_PORTRAIT)
    LaunchedEffect(hudHandlesSpinner) {
        onHudSpinnerActiveChanged(hudHandlesSpinner)
    }

    DisposableEffect(activity, isLandscapeMode) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isLandscapeMode) {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = isLandscapeMode,
            transitionSpec = {
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.97f))
                    .togetherWith(fadeOut(tween(170, easing = FastOutSlowInEasing)) + scaleOut(targetScale = 0.98f))
            },
            label = "kestrelPlayerOrientationMode",
            modifier = Modifier.fillMaxSize()
        ) { landscape ->
            if (landscape) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF14171C))
                        .onSizeChanged { landscapeBoxSize = it }
                        .pointerInput(isControlsLocked, activeDrawer, showColorShadersDrawer, childOverlayOpen, quickHopMs) {
                            detectTapGestures(
                                onTap = {
                                    if (activeDrawer != KizakuPlayerDrawerKind.NONE) {
                                        activeDrawer = KizakuPlayerDrawerKind.NONE
                                    } else if (!showColorShadersDrawer && !childOverlayOpen) {
                                        onToggleControls()
                                    }
                                },
                                onDoubleTap = { offset ->
                                    if (isControlsLocked || activeDrawer != KizakuPlayerDrawerKind.NONE || showColorShadersDrawer || childOverlayOpen) {
                                        return@detectTapGestures
                                    }
                                    val widthPx = landscapeBoxSize.width.toFloat().coerceAtLeast(1f)
                                    val xFrac = offset.x / widthPx
                                    val stepMs = quickHopMs.coerceIn(3_000L, 60_000L)
                                    val stepSec = (stepMs / 1_000L).toInt()
                                    val nowMs = System.currentTimeMillis()
                                    when {
                                        xFrac < 0.40f -> {
                                            val chain = doubleTapSide == -1 && (nowMs - lastDoubleTapAtMs) < 900L
                                            doubleTapSide = -1
                                            doubleTapAccumulatedSec = if (chain) doubleTapAccumulatedSec + stepSec else stepSec
                                            lastDoubleTapAtMs = nowMs
                                            doubleTapNonce++
                                            onSeekByMs(-stepMs)
                                            onInteract()
                                        }
                                        xFrac > 0.60f -> {
                                            val chain = doubleTapSide == 1 && (nowMs - lastDoubleTapAtMs) < 900L
                                            doubleTapSide = 1
                                            doubleTapAccumulatedSec = if (chain) doubleTapAccumulatedSec + stepSec else stepSec
                                            lastDoubleTapAtMs = nowMs
                                            doubleTapNonce++
                                            onSeekByMs(stepMs)
                                            onInteract()
                                        }
                                        else -> {
                                            onTogglePlayPause()
                                            onInteract()
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    videoSurface()

                    AnimatedVisibility(
                        visible = doubleTapSide != 0 && doubleTapAccumulatedSec > 0,
                        enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.86f),
                        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.92f),
                        modifier = Modifier
                            .align(if (doubleTapSide < 0) Alignment.CenterStart else Alignment.CenterEnd)
                            .padding(horizontal = 42.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(24.dp))
                                .background(Color(0xBB0D1017))
                                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                                .padding(horizontal = 22.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (doubleTapSide < 0) Icons.Outlined.FastRewind else Icons.Outlined.FastForward,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                            Text(
                                text = if (doubleTapSide < 0) "−${doubleTapAccumulatedSec}s" else "+${doubleTapAccumulatedSec}s",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    when (uiStyle.landscapePlayerStyle) {
                        KizakuLandscapePlayerStyle.CINEMA_GLASS_PRO -> {
                            CinemaGlassPlayerHud(
                                visible = controlsVisible && activeDrawer == KizakuPlayerDrawerKind.NONE && !showColorShadersDrawer,
                                isLocked = isControlsLocked,
                                session = session,
                                isPlaying = isPlaying,
                                positionMs = positionMs,
                                durationMs = durationMs,
                                playbackSpeed = playbackSpeed,
                                activeAudioLabel = activeAudioLabel,
                                activeSubtitleLabel = activeSubtitleLabel,
                                audioTracks = audioTracks,
                                subtitleTracks = subtitleTracks,
                                videoTracks = videoTracks,
                                activeVideoLabel = activeVideoLabel,
                                upscaleSettings = upscaleSettings,
                                compareBeforeAfter = compareBeforeAfter,
                                internalEngineLabel = internalEngineLabel,
                                isBackupEngineActive = isBackupEngineActive,
                                onUpdateUpscaleSettings = onUpdateUpscaleSettings,
                                onToggleCompare = onToggleCompare,
                                onToggleInternalEngine = onToggleInternalEngine,
                                onBack = onBack,
                                onToggleLock = onToggleLock,
                                onTogglePlayPause = onTogglePlayPause,
                                onSeekByMs = onSeekByMs,
                                onSeekToFraction = onSeekToFraction,
                                onSelectSource = onSelectSource,
                                onSelectAudioTrack = onSelectAudioTrack,
                                onSelectSubtitleTrack = onSelectSubtitleTrack,
                                onSelectVideoQuality = onSelectVideoQuality,
                                onResetVideoAuto = onResetVideoAuto,
                                onOpenSpeedSheet = onOpenSpeedSheet,
                                onOpenEpisodesOnly = { activeDrawer = KizakuPlayerDrawerKind.EPISODES_POSTER },
                                onOpenColorShadersDrawer = { showColorShadersDrawer = true },
                                onRetryCloudflare = { onSelectSource(session.selectedSource) },
                                onOverlayOpenChanged = { childOverlayOpen = it },
                                onlineSubtitleContent = onlineSubtitleContent
                            )
                        }
                        KizakuLandscapePlayerStyle.CLASSIC_STREAM_DUAL -> {
                            ClassicStreamPlayerHud(
                                visible = controlsVisible && activeDrawer == KizakuPlayerDrawerKind.NONE && !showColorShadersDrawer,
                                isLocked = isControlsLocked,
                                session = session,
                                isPlaying = isPlaying,
                                positionMs = positionMs,
                                durationMs = durationMs,
                                playbackSpeed = playbackSpeed,
                                aspectLabel = aspectLabel,
                                activeAudioLabel = activeAudioLabel,
                                activeSubtitleLabel = activeSubtitleLabel,
                                audioTracks = audioTracks,
                                subtitleTracks = subtitleTracks,
                                videoTracks = videoTracks,
                                activeVideoLabel = activeVideoLabel,
                                onBack = onBack,
                                onToggleLock = onToggleLock,
                                onTogglePlayPause = onTogglePlayPause,
                                onSeekByMs = onSeekByMs,
                                onSeekToFraction = onSeekToFraction,
                                onCycleAspectRatio = onCycleAspectRatio,
                                onOpenSpeedSheet = onOpenSpeedSheet,
                                onOpenSourcesOnly = { activeDrawer = KizakuPlayerDrawerKind.SOURCES_SERVERS },
                                onOpenColorShadersDrawer = { showColorShadersDrawer = true },
                                onSelectSource = onSelectSource,
                                onSelectAudioTrack = onSelectAudioTrack,
                                onSelectSubtitleTrack = onSelectSubtitleTrack,
                                onSelectVideoQuality = onSelectVideoQuality,
                                onResetVideoAuto = onResetVideoAuto,
                                onOpenOnlineSubtitles = { activeDrawer = KizakuPlayerDrawerKind.SUBTITLES_ONLY },
                                onEnterPip = onEnterPip,
                                onOverlayOpenChanged = { childOverlayOpen = it }
                            )
                        }
                        KizakuLandscapePlayerStyle.KIZAKU_CINEMA -> {
                            KestrelCinemaPlayerHud(
                                session = session,
                                playerCust = playerCust,
                                isPlaying = isPlaying,
                                visible = controlsVisible && activeDrawer == KizakuPlayerDrawerKind.NONE && !showColorShadersDrawer,
                                isLocked = isControlsLocked,
                                positionMs = positionMs,
                                durationMs = durationMs,
                                playbackSpeed = playbackSpeed,
                                aspectLabel = aspectLabel,
                                activeAudioLabel = activeAudioLabel,
                                activeSubtitleLabel = activeSubtitleLabel,
                                hasPreviousEpisode = previousEpisode != null,
                                hasNextEpisode = nextEpisode != null,
                                activeSkipSegment = activeSkipSegment,
                                onToggleLock = onToggleLock,
                                onBack = onBack,
                                onSwitchToPortrait = { isLandscapeMode = false },
                                onTogglePlayPause = onTogglePlayPause,
                                onSeekByMs = onSeekByMs,
                                onSeekToFraction = onSeekToFraction,
                                onSkipSegment = onSkipSegment,
                                onPreviousEpisode = { previousEpisode?.let(onSelectEpisode) },
                                onNextEpisode = { nextEpisode?.let(onSelectEpisode) },
                                onOpenEpisodesSheet = { activeDrawer = KizakuPlayerDrawerKind.EPISODES_POSTER },
                                onOpenSourcesSheet = { activeDrawer = KizakuPlayerDrawerKind.SOURCES_SERVERS },
                                onOpenAudioSubtitlesSheet = { activeDrawer = KizakuPlayerDrawerKind.SUBTITLES_ONLY },
                                onOpenColorShadersSheet = { showColorShadersDrawer = true },
                                hindiDubActive = hindiDubActive,
                                onOpenAiDubSheet = onOpenAiDubSheet,
                                onOpenSpeedSheet = onOpenSpeedSheet,
                                onCycleAspectRatio = onCycleAspectRatio,
                                onEnterPip = onEnterPip,
                                onInteract = onInteract
                            )
                        }
                        KizakuLandscapePlayerStyle.CAPSULE_DOCK_PRO,
                        KizakuLandscapePlayerStyle.THEATER_CLEAN_BAR -> {
                            KizakuUnifiedPlayerHud(
                                visible = controlsVisible && activeDrawer == KizakuPlayerDrawerKind.NONE && !showColorShadersDrawer,
                                isLocked = isControlsLocked,
                                hudStyle = uiStyle.landscapePlayerStyle,
                                session = session,
                                isPlaying = isPlaying,
                                isBuffering = isBuffering,
                                positionMs = positionMs,
                                durationMs = durationMs,
                                playbackSpeed = playbackSpeed,
                                aspectLabel = aspectLabel,
                                activeAudioLabel = activeAudioLabel,
                                activeSubtitleLabel = activeSubtitleLabel,
                                hasPreviousEpisode = previousEpisode != null,
                                hasNextEpisode = nextEpisode != null,
                                activeSkipSegment = activeSkipSegment,
                                onBack = onBack,
                                onSwitchToPortrait = { isLandscapeMode = false },
                                onToggleLock = onToggleLock,
                                onTogglePlayPause = onTogglePlayPause,
                                onSeekByMs = onSeekByMs,
                                onSeekToFraction = onSeekToFraction,
                                onSkipSegment = onSkipSegment,
                                onPreviousEpisode = { previousEpisode?.let(onSelectEpisode) },
                                onNextEpisode = { nextEpisode?.let(onSelectEpisode) },
                                onSelectEpisode = onSelectEpisode,
                                onSelectSource = onSelectSource,
                                onOpenColorShadersDrawer = { showColorShadersDrawer = true },
                                onOpenAudioOnly = {
                                    if (uiStyle.separateAudioAndSubtitleMenus) {
                                        activeDrawer = KizakuPlayerDrawerKind.AUDIO_ONLY
                                    } else {
                                        onOpenAudioSubtitlesSheet()
                                    }
                                },
                                onOpenSubtitlesOnly = {
                                    if (uiStyle.separateAudioAndSubtitleMenus) {
                                        activeDrawer = KizakuPlayerDrawerKind.SUBTITLES_ONLY
                                    } else {
                                        onOpenAudioSubtitlesSheet()
                                    }
                                },
                                onOpenEpisodesOnly = { activeDrawer = KizakuPlayerDrawerKind.EPISODES_POSTER },
                                onOpenSourcesOnly = { activeDrawer = KizakuPlayerDrawerKind.SOURCES_SERVERS },
                                onOpenSpeedSheet = onOpenSpeedSheet,
                                onCycleAspectRatio = onCycleAspectRatio,
                                onEnterPip = onEnterPip
                            )
                        }
                    }
                }
            } else {
                when (uiStyle.portraitPlayerStyle) {
                    KizakuPortraitPlayerStyle.STREAMHUB_PORTRAIT -> {
                        KizakuStreamHubPortraitPlayer(
                            session = session,
                            isPlaying = isPlaying,
                            isMuted = isMuted,
                            positionMs = positionMs,
                            durationMs = durationMs,
                            activeAudioLabel = activeAudioLabel,
                            activeSubtitleLabel = activeSubtitleLabel,
                            videoSurface = videoSurface,
                            onBack = onBack,
                            onEnterLandscape = { isLandscapeMode = true },
                            onTogglePlayPause = onTogglePlayPause,
                            onToggleMute = onToggleMute,
                            onSeekToFraction = onSeekToFraction,
                            onOpenAudioOnly = { activeDrawer = KizakuPlayerDrawerKind.AUDIO_ONLY },
                            onOpenSubtitlesOnly = { activeDrawer = KizakuPlayerDrawerKind.SUBTITLES_ONLY },
                            onOpenColorShaders = { showColorShadersDrawer = true },
                            onSelectSource = onSelectSource,
                            onSelectEpisode = onSelectEpisode
                        )
                    }
                    KizakuPortraitPlayerStyle.CLASSIC_PORTRAIT -> {
                        KestrelPortraitPlayerUi(
                            session = session,
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            isMuted = isMuted,
                            controlsVisible = controlsVisible,
                            positionMs = positionMs,
                            durationMs = durationMs,
                            playbackSpeed = playbackSpeed,
                            aspectLabel = aspectLabel,
                            activeAudioLabel = activeAudioLabel,
                            activeSubtitleLabel = activeSubtitleLabel,
                            nextEpisode = nextEpisode,
                            autoPlayNext = autoPlayNext,
                            videoSurface = videoSurface,
                            onToggleControls = onToggleControls,
                            onBack = onBack,
                            onEnterLandscape = { isLandscapeMode = true },
                            onTogglePlayPause = onTogglePlayPause,
                            onToggleMute = onToggleMute,
                            onSeekByMs = onSeekByMs,
                            onSeekToFraction = onSeekToFraction,
                            onOpenSourcesSheet = onOpenSourcesSheet,
                            onOpenAudioSubtitlesSheet = onOpenAudioSubtitlesSheet,
                            onOpenSpeedSheet = onOpenSpeedSheet,
                            onCycleAspectRatio = onCycleAspectRatio,
                            onToggleAutoPlayNext = onToggleAutoPlayNext,
                            onSelectEpisode = onSelectEpisode
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.align(Alignment.CenterEnd)) {
            when (activeDrawer) {
                KizakuPlayerDrawerKind.AUDIO_ONLY -> {
                    KizakuSeparateAudioSheet(
                        audioTracks = audioTracks,
                        selectedAudio = activeAudioLabel,
                        onSelectAudio = {
                            onSelectAudioTrack(it)
                            activeDrawer = KizakuPlayerDrawerKind.NONE
                        },
                        onClose = { activeDrawer = KizakuPlayerDrawerKind.NONE },
                        internalEngineLabel = internalEngineLabel,
                        isBackupEngineActive = isBackupEngineActive,
                        onToggleInternalEngine = onToggleInternalEngine
                    )
                }
                KizakuPlayerDrawerKind.SUBTITLES_ONLY -> {
                    KizakuSeparateSubtitlesSheet(
                        sourceSubtitles = subtitleTracks,
                        selectedSubtitle = activeSubtitleLabel,
                        onSelectSubtitle = {
                            onSelectSubtitleTrack(it)
                            activeDrawer = KizakuPlayerDrawerKind.NONE
                        },
                        onClose = { activeDrawer = KizakuPlayerDrawerKind.NONE },
                        onlineContent = onlineSubtitleContent
                    )
                }
                KizakuPlayerDrawerKind.EPISODES_POSTER -> {
                    KizakuPosteredEpisodesSheet(
                        session = session,
                        onSelectEpisode = {
                            onSelectEpisode(it)
                            activeDrawer = KizakuPlayerDrawerKind.NONE
                        },
                        onClose = { activeDrawer = KizakuPlayerDrawerKind.NONE }
                    )
                }
                KizakuPlayerDrawerKind.SOURCES_SERVERS -> {
                    KizakuSourcesFilterSheet(
                        sources = (listOf(session.selectedSource) + session.links.streams).distinctBy { it.id },
                        activeSourceId = session.selectedSource.id,
                        onSelectSource = {
                            onSelectSource(it)
                            activeDrawer = KizakuPlayerDrawerKind.NONE
                        },
                        onClose = { activeDrawer = KizakuPlayerDrawerKind.NONE }
                    )
                }
                KizakuPlayerDrawerKind.NONE -> Unit
            }
        }

        if (showColorShadersDrawer) {
            ColorAndShadersSheet(
                settings = upscaleSettings,
                previewArtworkUrl = session.details.backdropUrl ?: session.details.posterUrl,
                compareActive = compareBeforeAfter,
                compareSplitFraction = compareSplitFraction,
                onUpdateSettings = onUpdateUpscaleSettings,
                onToggleCompare = onToggleCompare,
                onUpdateCompareSplit = onUpdateCompareSplit,
                onReset = { onUpdateUpscaleSettings(VideoUpscaleSettings.DEFAULT) },
                onDismiss = { showColorShadersDrawer = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
