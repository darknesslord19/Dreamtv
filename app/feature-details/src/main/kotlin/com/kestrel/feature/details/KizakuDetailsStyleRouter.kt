// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.details

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kestrel.core.preferences.AppUiStylePrefsStore
import com.kestrel.core.preferences.KizakuDetailPageStyle
import com.kestrel.domain.model.AnisuUiRedesignSettings
import com.kestrel.domain.model.Episode
import com.kestrel.domain.model.LibraryEntry
import com.kestrel.domain.model.MediaCommentItem
import com.kestrel.domain.model.MediaDetails
import com.kestrel.domain.model.MediaSummary
import com.kestrel.domain.model.TmdbExtendedMediaDetails
import com.kestrel.domain.model.TrailerInfo
import com.kestrel.domain.model.WatchlistBucket

/**
 * Drop-in Details UI Style router backed by Settings -> Appearance -> App UI Style.
 * Routes seamlessly between:
 *  - [KizakuDetailPageStyle.CRYSTAL_GLASS_CARDS] (New Detail UI 1)
 *  - [KizakuDetailPageStyle.CINEMA_3D_LOGO] (New Detail UI 2)
 *  - [KizakuDetailPageStyle.MODERN_HUB] (Existing AnisuStreamingDetailsScreen)
 */
@Composable
fun KizakuDetailsStyleRouter(
    details: MediaDetails,
    extended: TmdbExtendedMediaDetails,
    isFavorite: Boolean,
    savedBucket: WatchlistBucket?,
    isNotified: Boolean,
    comments: List<MediaCommentItem>,
    settings: AnisuUiRedesignSettings,
    onBack: () -> Unit,
    onPlayEpisode: (Episode?) -> Unit,
    onDownload: (Episode?) -> Unit,
    onToggleFavorite: () -> Unit,
    onSelectListBucket: (WatchlistBucket) -> Unit,
    onToggleNotify: () -> Unit,
    onShare: () -> Unit,
    onOpenWeb: () -> Unit,
    onOpenTrailer: (TrailerInfo) -> Unit,
    onSubmitUserRating: (Int) -> Unit,
    onPostComment: (String) -> Unit,
    onOpenRelated: (String, String) -> Unit,
    onOpenRecommendation: (MediaSummary) -> Unit,
    onOpenCastPerson: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    dynamicBackgroundEnabled: Boolean = true,
    lastEpisodeId: String? = null,
    libraryEntry: LibraryEntry? = null
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AppUiStylePrefsStore.initialize(context)
    }

    val uiStyle by AppUiStylePrefsStore.state.collectAsStateWithLifecycle()

    when (uiStyle.detailPageStyle) {
        KizakuDetailPageStyle.CRYSTAL_GLASS_CARDS -> {
            KizakuFitScale {
                KizakuCrystalGlassDetailsScreen(
                    details = details,
                    extended = extended,
                    isFavorite = isFavorite,
                    savedBucket = savedBucket,
                    isNotified = isNotified,
                    comments = comments,
                    verticalEpisodeList = uiStyle.verticalEpisodeList,
                    onBack = onBack,
                    onPlayEpisode = onPlayEpisode,
                    onDownload = onDownload,
                    onToggleFavorite = onToggleFavorite,
                    onSelectListBucket = onSelectListBucket,
                    onToggleNotify = onToggleNotify,
                    onShare = onShare,
                    onOpenTrailer = onOpenTrailer,
                    onPostComment = onPostComment,
                    onOpenRecommendation = onOpenRecommendation,
                    modifier = modifier,
                    lastEpisodeId = lastEpisodeId,
                    libraryEntry = libraryEntry,
                    onOpenCastPerson = onOpenCastPerson
                )
            }
        }

        KizakuDetailPageStyle.CINEMA_3D_LOGO -> {
            KizakuFitScale {
                KizakuCinema3dDetailsScreen(
                    details = details,
                    extended = extended,
                    isFavorite = isFavorite,
                    savedBucket = savedBucket,
                    isNotified = isNotified,
                    comments = comments,
                    verticalEpisodeList = uiStyle.verticalEpisodeList,
                    onBack = onBack,
                    onPlayEpisode = onPlayEpisode,
                    onDownload = onDownload,
                    onToggleFavorite = onToggleFavorite,
                    onSelectListBucket = onSelectListBucket,
                    onToggleNotify = onToggleNotify,
                    onShare = onShare,
                    onOpenTrailer = onOpenTrailer,
                    onPostComment = onPostComment,
                    onOpenRecommendation = onOpenRecommendation,
                    modifier = modifier,
                    lastEpisodeId = lastEpisodeId,
                    libraryEntry = libraryEntry,
                    onOpenCastPerson = onOpenCastPerson
                )
            }
        }

        KizakuDetailPageStyle.MODERN_HUB -> {
            AnisuStreamingDetailsScreen(
                details = details,
                extended = extended,
                isFavorite = isFavorite,
                savedBucket = savedBucket,
                isNotified = isNotified,
                comments = comments,
                settings = settings,
                onBack = onBack,
                onPlayEpisode = onPlayEpisode,
                onDownload = { onDownload(details.episodes.firstOrNull()) },
                onToggleFavorite = onToggleFavorite,
                onSelectListBucket = onSelectListBucket,
                onToggleNotify = onToggleNotify,
                onShare = onShare,
                onOpenWeb = onOpenWeb,
                onOpenTrailer = onOpenTrailer,
                onSubmitUserRating = onSubmitUserRating,
                onPostComment = onPostComment,
                onOpenRelated = onOpenRelated,
                onOpenRecommendation = onOpenRecommendation,
                onOpenCastPerson = onOpenCastPerson,
                modifier = modifier,
                dynamicBackgroundEnabled = dynamicBackgroundEnabled,
                libraryEntry = libraryEntry
            )
        }
    }
}

/**
 * Lays the page out on at least a 400dp wide canvas, so it always fits the phone even with a
 * large Display size, font size or app UI scale. Wider screens are left untouched.
 */
@Composable
private fun KizakuFitScale(content: @Composable () -> Unit) {
    BoxWithConstraints {
        val density = LocalDensity.current
        val factor = (maxWidth.value / 400f).coerceIn(0.75f, 1f)
        CompositionLocalProvider(
            LocalDensity provides Density(density.density * factor, density.fontScale.coerceAtMost(1f)),
            content = content
        )
    }
}

internal fun matchDetailsEpisodeIndexByLabel(episodes: List<Episode>, rawLabel: String?): Int {
    val label = rawLabel?.trim().orEmpty()
    if (label.isEmpty() || episodes.isEmpty()) return -1
    val seMatch = Regex("""S(\d+)\s*E(\d+)""", RegexOption.IGNORE_CASE).find(label)
    if (seMatch != null) {
        val s = seMatch.groupValues[1].toIntOrNull()
        val e = seMatch.groupValues[2].toIntOrNull()
        val exact = episodes.indexOfFirst { (it.season ?: 1) == s && it.episodeNumber == e }
        if (exact >= 0) return exact
    }
    val epMatch = Regex("""(?:Episode|Ep\.?|E)\s*(\d+)""", RegexOption.IGNORE_CASE).find(label)
    if (epMatch != null) {
        val e = epMatch.groupValues[1].toIntOrNull()
        val byEp = episodes.indexOfFirst { it.episodeNumber == e }
        if (byEp >= 0) return byEp
    }
    return -1
}

internal fun formatDetailsResumeClock(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1_000L)
    val h = totalSec / 3_600L
    val m = (totalSec % 3_600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(java.util.Locale.US, "%d:%02d", m, s)
    }
}
