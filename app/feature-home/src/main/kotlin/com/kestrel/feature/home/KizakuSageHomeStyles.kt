// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.kestrel.core.designsystem.KestrelFadeImage
import java.util.Locale
import com.kestrel.core.designsystem.rememberKestrelFadeRequest
import com.kestrel.core.designsystem.KestrelTheme
import com.kestrel.core.designsystem.KizakuMintPalette
import com.kestrel.core.designsystem.kestrelNavClearance
import com.kestrel.core.preferences.KizakuHomeStyle
import com.kestrel.domain.model.CatalogRow
import com.kestrel.domain.model.LibraryEntry
import com.kestrel.domain.model.MediaSummary
import com.kestrel.domain.model.MediaType

@Composable
private fun rememberSageTokens(): SageHomeColors {
    val isLight = KestrelTheme.colors.isLightTheme
    return if (isLight) {
        SageHomeColors(
            canvas = KizakuMintPalette.LightCanvas,
            card = KizakuMintPalette.LightCard,
            cardStrong = KizakuMintPalette.LightCardStrong,
            ink = KizakuMintPalette.InkPrimary,
            subInk = KizakuMintPalette.InkSecondary,
            accent = KizakuMintPalette.ForestAccent,
            accentSoft = KizakuMintPalette.SageHighlight,
            onAccent = Color.White,
            border = KizakuMintPalette.BorderLight,
            heroStart = Color(0xFFE7F0EA),
            heroEnd = Color(0xFFCEE0D4)
        )
    } else {
        SageHomeColors(
            canvas = KizakuMintPalette.DarkCanvas,
            card = KizakuMintPalette.DarkCard,
            cardStrong = KizakuMintPalette.DarkCardStrong,
            ink = KizakuMintPalette.DarkInkPrimary,
            subInk = KizakuMintPalette.DarkInkSecondary,
            accent = KizakuMintPalette.DarkAccent,
            accentSoft = Color(0xFF233229),
            onAccent = Color(0xFF0E1A13),
            border = Color(0xFF2D3E34),
            heroStart = Color(0xFF1A2820),
            heroEnd = Color(0xFF263A2E)
        )
    }
}

private data class SageHomeColors(
    val canvas: Color,
    val card: Color,
    val cardStrong: Color,
    val ink: Color,
    val subInk: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val border: Color,
    val heroStart: Color,
    val heroEnd: Color
)

@Composable
fun KizakuSageHomeScreen(
    style: KizakuHomeStyle,
    providerLabel: String,
    heroItems: List<MediaSummary>,
    catalogRows: List<CatalogRow>,
    continueWatching: List<LibraryEntry>,
    watchlistCount: Int,
    activeFilter: HomeFeedFilter,
    onSelectFilter: (HomeFeedFilter) -> Unit,
    onOpenProviderPicker: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenMedia: (MediaSummary) -> Unit,
    onPlayMedia: (MediaSummary) -> Unit,
    onToggleWatchlist: (MediaSummary) -> Unit,
    onOpenAiCurator: () -> Unit,
    onOpenWatchlist: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = rememberSageTokens()
    val navClearance = kestrelNavClearance()
    val allItems = catalogRows.flatMap { it.items }.distinctBy { it.id }
    val heroSlice = (if (heroItems.isNotEmpty()) heroItems else allItems).take(6)
    val topPicks = (allItems.drop(1).ifEmpty { heroSlice }).take(10)
    val recentRow = catalogRows.getOrNull(1)?.items.orEmpty().distinctBy { it.id }.ifEmpty { topPicks }

    when (style) {
        KizakuHomeStyle.EDITORIAL_SAGE -> EditorialSageHome(
            c, navClearance.value, providerLabel, heroSlice, topPicks, continueWatching, watchlistCount,
            activeFilter, onSelectFilter, onOpenSearch, onOpenNotifications, onOpenMenu,
            onOpenMedia, onPlayMedia, onToggleWatchlist, onOpenAiCurator, onOpenWatchlist, modifier
        )
        KizakuHomeStyle.CINEMA_BANNER -> CinemaBannerHome(
            c, navClearance.value, providerLabel, heroSlice, topPicks, recentRow,
            activeFilter, onSelectFilter, onOpenProviderPicker, onOpenSearch, onOpenNotifications,
            onOpenMenu, onOpenMedia, onPlayMedia, onToggleWatchlist, modifier
        )
        KizakuHomeStyle.COMPACT_SPLIT, KizakuHomeStyle.CLASSIC_KIZAKU -> CompactSplitHome(
            c, navClearance.value, providerLabel, heroSlice, topPicks, continueWatching,
            activeFilter, onSelectFilter, onOpenSearch, onOpenNotifications, onOpenMenu,
            onOpenMedia, onPlayMedia, onToggleWatchlist, onOpenAiCurator, modifier
        )
    }
}

/**
 * Style 1: Editorial Sage (matches Screenshot_20261229_095946 1:1)
 */
@Composable
private fun EditorialSageHome(
    c: SageHomeColors,
    navBottomDp: Float,
    providerLabel: String,
    heroItems: List<MediaSummary>,
    topPicks: List<MediaSummary>,
    continueWatching: List<LibraryEntry>,
    watchlistCount: Int,
    activeFilter: HomeFeedFilter,
    onSelectFilter: (HomeFeedFilter) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenMedia: (MediaSummary) -> Unit,
    onPlayMedia: (MediaSummary) -> Unit,
    onToggleWatchlist: (MediaSummary) -> Unit,
    onOpenAiCurator: () -> Unit,
    onOpenWatchlist: () -> Unit,
    modifier: Modifier
) {
    val pagerState = rememberPagerState(pageCount = { heroItems.size.coerceAtLeast(1) })
    LazyColumn(
        modifier = modifier.fillMaxSize().background(c.canvas).statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = (navBottomDp + 96f).dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(providerLabel, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Outlined.AutoAwesome, null, tint = c.accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.weight(1f))
                SageCircleIcon(Icons.Outlined.Search, c, onOpenSearch)
                Spacer(Modifier.width(8.dp))
                SageCircleIcon(Icons.Outlined.Notifications, c, onOpenNotifications)
                Spacer(Modifier.width(8.dp))
                SageCircleIcon(Icons.Outlined.Menu, c, onOpenMenu)
            }
        }
        item { SageFilterRow(c, activeFilter, onSelectFilter) }
        if (heroItems.isNotEmpty()) {
            item {
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
                    val item = heroItems[page]
                    SageEditorialHeroCard(c, item, onPlayMedia, onToggleWatchlist, onOpenMedia)
                }
                Spacer(Modifier.height(8.dp))
                SagePagerDots(c, pagerState.currentPage, heroItems.size)
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .weight(1.45f)
                        .height(108.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Brush.linearGradient(listOf(c.card, c.accentSoft)))
                        .clickable { onOpenAiCurator() }
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Yapay Zekâ Küratörü", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        Text("Personal Smart Mix", fontSize = 11.5.sp, color = c.subInk)
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(c.accent)
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) { Text("▶ Tune In", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.onAccent) }
                    }
                    Icon(Icons.Rounded.Album, null, tint = c.accent, modifier = Modifier.size(54.dp))
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(108.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(c.card)
                        .clickable { onOpenWatchlist() }
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Icon(Icons.Outlined.GridView, null, tint = c.accent, modifier = Modifier.size(22.dp))
                    Column {
                        Text("İzleme Listesi", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.ink)
                        Text("$watchlistCount kayıtlı", fontSize = 11.5.sp, color = c.subInk)
                    }
                }
            }
        }
        if (topPicks.isNotEmpty()) {
            item { SageSectionHeader("Top Picks for You", c) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(topPicks, key = { it.id }) { m ->
                        SagePosterCard(c, m, widthDp = 112f, onClick = { onOpenMedia(m) })
                    }
                }
            }
        }
        if (continueWatching.isNotEmpty()) {
            item { SageSectionHeader("Continue Watching", c) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(continueWatching.distinctBy { it.mediaId }.take(8), key = { it.mediaId }) { entry ->
                        SageContinueCard(c, entry) {
                            onPlayMedia(
                                MediaSummary(
                                    id = entry.mediaId,
                                    providerId = entry.providerId,
                                    providerName = entry.providerName,
                                    title = entry.title,
                                    url = entry.url,
                                    posterUrl = entry.posterUrl,
                                    type = entry.type
                                )
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Style 2: Cinema Banner (matches Screenshot_20261229_095240 1:1)
 */
@Composable
private fun CinemaBannerHome(
    c: SageHomeColors,
    navBottomDp: Float,
    providerLabel: String,
    heroItems: List<MediaSummary>,
    topRated: List<MediaSummary>,
    recentlyAdded: List<MediaSummary>,
    activeFilter: HomeFeedFilter,
    onSelectFilter: (HomeFeedFilter) -> Unit,
    onOpenProviderPicker: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenMedia: (MediaSummary) -> Unit,
    onPlayMedia: (MediaSummary) -> Unit,
    onToggleWatchlist: (MediaSummary) -> Unit,
    modifier: Modifier
) {
    val pagerState = rememberPagerState(pageCount = { heroItems.size.coerceAtLeast(1) })
    LazyColumn(
        modifier = modifier.fillMaxSize().background(c.canvas).statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = (navBottomDp + 96f).dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                SageCircleIcon(Icons.Outlined.Menu, c, onOpenMenu)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(22.dp))
                        .background(c.accentSoft)
                        .clickable { onOpenProviderPicker() }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(providerLabel, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Outlined.KeyboardArrowDown, null, tint = c.ink, modifier = Modifier.size(18.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SageCircleIcon(Icons.Outlined.Notifications, c, onOpenNotifications)
                    SageCircleIcon(Icons.Outlined.Search, c, onOpenSearch)
                }
            }
        }
        if (heroItems.isNotEmpty()) {
            item {
                HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { page ->
                    val item = heroItems[page]
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(290.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(c.heroEnd)
                            .clickable { onOpenMedia(item) }
                    ) {
                        SageImage(
                            url = item.backdropUrl ?: item.posterUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0x6617221B), Color(0xE8142119))
                                    )
                                )
                        )
                        Column(
                            modifier = Modifier.align(Alignment.BottomStart).padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFDDE9E0))
                                    .padding(horizontal = 10.dp, vertical = 3.dp)
                            ) { Text("ÖNE ÇIKAN", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A2820)) }
                            Text(item.title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${item.type.name.lowercase().replaceFirstChar { it.uppercase() }} • ${item.year?.toString() ?: "HD"}",
                                fontSize = 12.sp,
                                color = Color(0xFFDCE7DF)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SageActionBtn("Play", Icons.Outlined.PlayArrow, filled = true, c = c) { onPlayMedia(item) }
                                SageActionBtn("Watchlist", Icons.Outlined.Add, filled = false, c = c) { onToggleWatchlist(item) }
                                SageActionBtn("Info", Icons.Outlined.Info, filled = false, c = c) { onOpenMedia(item) }
                            }
                            Spacer(Modifier.height(2.dp))
                            SagePagerDots(c.copy(accent = Color.White, border = Color.White.copy(alpha = 0.4f)), pagerState.currentPage, heroItems.size)
                        }
                    }
                }
            }
        }
        item { SageFilterRow(c, activeFilter, onSelectFilter) }
        if (topRated.isNotEmpty()) {
            item { SageSectionHeader("Top Rated", c) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(topRated, key = { it.id }) { m ->
                        SagePosterCard(c, m, widthDp = 114f, onClick = { onOpenMedia(m) })
                    }
                }
            }
        }
        if (recentlyAdded.isNotEmpty()) {
            item { SageSectionHeader("Recently Added", c) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(recentlyAdded.take(8), key = { "rec_${it.id}" }) { m ->
                        Box(
                            modifier = Modifier
                                .width(152.dp)
                                .height(94.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(c.card)
                                .clickable { onOpenMedia(m) }
                        ) {
                            SageImage(
                                url = m.backdropUrl ?: m.posterUrl,
                                contentDescription = m.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xBB111814)))))
                            Text(
                                m.title,
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Style 3: Compact Split (matches Screenshot_20261229_095618 1:1)
 */
@Composable
private fun CompactSplitHome(
    c: SageHomeColors,
    navBottomDp: Float,
    providerLabel: String,
    heroItems: List<MediaSummary>,
    topPicks: List<MediaSummary>,
    continueWatching: List<LibraryEntry>,
    activeFilter: HomeFeedFilter,
    onSelectFilter: (HomeFeedFilter) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenMedia: (MediaSummary) -> Unit,
    onPlayMedia: (MediaSummary) -> Unit,
    onToggleWatchlist: (MediaSummary) -> Unit,
    onOpenAiCurator: () -> Unit,
    modifier: Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().background(c.canvas).statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = (navBottomDp + 96f).dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SageCircleIcon(Icons.Outlined.Menu, c, onOpenMenu)
                Text(providerLabel, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(Icons.Outlined.AutoAwesome, null, tint = c.accent, modifier = Modifier.size(16.dp))
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(23.dp))
                        .background(c.card)
                        .clickable { onOpenSearch() }
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Search, null, tint = c.subInk, modifier = Modifier.size(19.dp))
                    Text("Anime, film, stüdyo ara...", fontSize = 13.5.sp, color = c.subInk)
                }
                SageCircleIcon(Icons.Outlined.Notifications, c, onOpenNotifications)
            }
        }
        heroItems.firstOrNull()?.let { hero ->
            item { SageEditorialHeroCard(c, hero, onPlayMedia, onToggleWatchlist, onOpenMedia) }
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(c.card, c.accentSoft)))
                    .clickable { onOpenAiCurator() }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Yapay Zekâ Küratörü", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.ink)
                    Text("Personal Smart Mix • Based on watch history", fontSize = 11.5.sp, color = c.subInk)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(c.accentSoft)
                            .border(1.dp, c.border, RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) { Text("▶ Tune In", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = c.ink) }
                }
                Icon(Icons.Rounded.Album, null, tint = c.accent, modifier = Modifier.size(56.dp))
            }
        }
        if (topPicks.size >= 3) {
            item { SageSectionHeader("Top Picks for You", c) }
            item {
                // Asymmetric split grid: 1 tall poster LEFT + 2 stacked cards RIGHT!
                Row(modifier = Modifier.fillMaxWidth().height(198.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val left = topPicks[0]
                    Box(
                        modifier = Modifier
                            .weight(0.92f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(20.dp))
                            .background(c.card)
                            .clickable { onOpenMedia(left) }
                    ) {
                        SageImage(left.posterUrl, left.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC131E17)))))
                        Column(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
                            Text(left.title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            left.rating?.takeIf { it > 0.0 }?.let { r -> Text("★ ${formatSageRating(r)}", color = Color(0xFFDCE9DF), fontSize = 11.sp, maxLines = 1, softWrap = false) }
                        }
                    }
                    Column(modifier = Modifier.weight(1.25f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(topPicks[1], topPicks[2]).forEach { m ->
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(c.card)
                                    .clickable { onOpenMedia(m) }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SageImage(
                                    url = m.posterUrl ?: m.backdropUrl,
                                    contentDescription = m.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.width(62.dp).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(m.title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(m.year?.toString() ?: m.type.name, fontSize = 11.sp, color = c.subInk)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (continueWatching.isNotEmpty()) {
            item { SageSectionHeader("Continue Watching", c) }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(continueWatching.distinctBy { it.mediaId }.take(8), key = { it.mediaId }) { entry ->
                        SageContinueCard(c, entry) {
                            onPlayMedia(
                                MediaSummary(
                                    id = entry.mediaId,
                                    providerId = entry.providerId,
                                    providerName = entry.providerName,
                                    title = entry.title,
                                    url = entry.url,
                                    posterUrl = entry.posterUrl,
                                    type = entry.type
                                )
                            )
                        }
                    }
                }
            }
        }
        item { SageFilterRow(c, activeFilter, onSelectFilter) }
    }
}

@Composable
private fun SageEditorialHeroCard(
    c: SageHomeColors,
    item: MediaSummary,
    onPlay: (MediaSummary) -> Unit,
    onWatchlist: (MediaSummary) -> Unit,
    onInfo: (MediaSummary) -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(178.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.horizontalGradient(listOf(c.heroStart, c.heroEnd)))
            .clickable { onInfo(item) }
    ) {
        SageImage(
            url = item.backdropUrl ?: item.posterUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxWidth(0.56f).fillMaxHeight()
        )
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.horizontalGradient(listOf(c.heroStart, c.heroStart.copy(alpha = 0.88f), Color.Transparent))
            )
        )
        Column(
            modifier = Modifier.align(Alignment.CenterStart).fillMaxWidth(0.72f).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.accentSoft).padding(horizontal = 8.dp, vertical = 3.dp)
                ) { Text("✦ FEATURED", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = c.ink) }
                item.rating?.takeIf { it > 0.0 }?.let { r ->
                    Row(
                        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(c.card.copy(alpha = 0.9f)).padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Star, null, tint = c.accent, modifier = Modifier.size(11.dp))
                        Text(" ${formatSageRating(r)}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = c.ink, maxLines = 1, softWrap = false)
                    }
                }
            }
            Text(item.title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${item.type.name.lowercase().replaceFirstChar { it.uppercase() }}${item.year?.let { " • $it" } ?: ""}",
                fontSize = 11.5.sp,
                color = c.subInk
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                SageActionBtn("Watch Now", Icons.Outlined.PlayArrow, filled = true, c = c) { onPlay(item) }
                SageActionBtn("Watchlist", Icons.Outlined.Add, filled = false, c = c) { onWatchlist(item) }
            }
        }
    }
}

@Composable
private fun SageImage(
    url: String?,
    contentDescription: String?,
    contentScale: ContentScale = ContentScale.Crop,
    modifier: Modifier = Modifier
) {
    val req = rememberKestrelFadeRequest(
        url = url,
        headers = emptyMap(),
        width = 480,
        height = 720
    )
    KestrelFadeImage(
        model = req,
        contentDescription = contentDescription,
        contentScale = contentScale,
        modifier = modifier
    )
}

@Composable
private fun SagePosterCard(c: SageHomeColors, m: MediaSummary, widthDp: Float, onClick: () -> Unit) {
    Column(modifier = Modifier.width(widthDp.dp).clickable { onClick() }, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.7f)
                .clip(RoundedCornerShape(18.dp))
                .background(c.card)
        ) {
            SageImage(m.posterUrl ?: m.backdropUrl, m.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            m.rating?.takeIf { it > 0.0 }?.let { r ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.accentSoft.copy(alpha = 0.92f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) { Text("★ ${formatSageRating(r)}", fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = c.ink, maxLines = 1, softWrap = false) }
            }
        }
        Text(m.title, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(m.year?.toString() ?: m.type.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 10.5.sp, color = c.subInk, maxLines = 1)
    }
}

@Composable
private fun SageContinueCard(c: SageHomeColors, entry: LibraryEntry, onClick: () -> Unit) {
    val progress = if (entry.durationMs > 0L) (entry.lastPositionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0f, 1f) else 0.15f
    Row(
        modifier = Modifier
            .width(214.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(c.card)
            .clickable { onClick() }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SageImage(entry.posterUrl, entry.title, contentScale = ContentScale.Crop, modifier = Modifier.size(50.dp).clip(RoundedCornerShape(12.dp)))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(entry.title, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = c.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LinearProgressIndicator(progress = { progress }, color = c.accent, trackColor = c.accentSoft, modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)))
        }
        Box(modifier = Modifier.size(30.dp).clip(CircleShape).background(c.accentSoft), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.PlayArrow, null, tint = c.accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SageFilterRow(c: SageHomeColors, active: HomeFeedFilter, onSelect: (HomeFeedFilter) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(HomeFeedFilter.entries) { f ->
            val selected = f == active
            val bg by animateColorAsState(if (selected) c.accent else c.accentSoft, spring(stiffness = Spring.StiffnessMedium), label = "pill_bg")
            val fg = if (selected) c.onAccent else c.ink
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(bg)
                    .clickable { onSelect(f) }
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) { Text(f.name.lowercase().replaceFirstChar { it.uppercase() }, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = fg) }
        }
    }
}

@Composable
private fun SageSectionHeader(title: String, c: SageHomeColors) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.ink)
        Box(modifier = Modifier.size(28.dp).clip(CircleShape).background(c.accentSoft), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.ChevronRight, null, tint = c.ink, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun SageCircleIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, c: SageHomeColors, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(40.dp).clip(CircleShape).background(c.accentSoft).clickable { onClick() },
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = c.ink, modifier = Modifier.size(20.dp)) }
}

@Composable
private fun SageActionBtn(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, filled: Boolean, c: SageHomeColors, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (filled) c.accent else c.accentSoft)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, null, tint = if (filled) c.onAccent else c.ink, modifier = Modifier.size(15.dp))
        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = if (filled) c.onAccent else c.ink)
    }
}

@Composable
private fun SagePagerDots(c: SageHomeColors, current: Int, count: Int) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        repeat(count.coerceAtMost(8)) { i ->
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .height(5.dp)
                    .width(if (i == current) 18.dp else 5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (i == current) c.accent else c.border)
            )
        }
    }
}

private fun formatSageRating(rating: Double): String =
    String.format(Locale.US, "%.1f", rating.coerceIn(0.0, 10.0))
