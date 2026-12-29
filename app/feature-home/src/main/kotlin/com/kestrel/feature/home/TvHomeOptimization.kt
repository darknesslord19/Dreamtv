// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kestrel.domain.model.CatalogRow
import com.kestrel.domain.model.MediaSummary

/**
 * Unbounded TV pagination configuration replacing the old 15-title / page ceiling.
 */
object TvRowPaginationConfig {
    const val MAX_DISCOVER_PAGES = 100
    const val MAX_ITEMS_PER_TV_ROW = 500
    const val PREFETCH_THRESHOLD_ITEMS = 6
}

@Immutable
data class TvRowPaginationState(
    val currentPage: Int = 1,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true
)

/**
 * Lag-free Android TV horizontal row with:
 * - Zero `animateDpAsState` layout thrashing (GPU-only `graphicsLayer` focus scaling)
 * - Automatic per-row infinite pagination past 15, 30, 100+ titles
 * - Stable Compose keys + contentType for recycler reuse on low-RAM `armeabi-v7a` TVs
 */
@Composable
fun FastTvCatalogRow(
    row: CatalogRow,
    pagination: TvRowPaginationState,
    isLandscape: Boolean,
    posterScale: Float = 1f,
    onFocused: (MediaSummary) -> Unit,
    onOpenMedia: (MediaSummary) -> Unit,
    onLoadNextPage: (rowId: String, nextPage: Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val safeItems = remember(row.items) {
        row.items.distinctBy { "${it.providerId}:${it.id}:${it.url}" }
    }

    // Trigger next-page fetch BEFORE reaching the 15th item (or end of current chunk).
    val shouldPrefetch by remember(safeItems.size, pagination.hasMore, pagination.isLoadingMore) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            pagination.hasMore &&
                !pagination.isLoadingMore &&
                safeItems.isNotEmpty() &&
                lastVisible >= (safeItems.size - TvRowPaginationConfig.PREFETCH_THRESHOLD_ITEMS).coerceAtLeast(0)
        }
    }

    LaunchedEffect(shouldPrefetch, safeItems.size, pagination.currentPage) {
        if (shouldPrefetch && safeItems.size < TvRowPaginationConfig.MAX_ITEMS_PER_TV_ROW) {
            onLoadNextPage(row.id, pagination.currentPage + 1)
        }
    }

    val scale = posterScale.coerceIn(0.8f, 1.3f)
    val cardW = (if (isLandscape) 236.dp else 148.dp) * scale
    val cardH = (if (isLandscape) 134.dp else 214.dp) * scale

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = row.title,
                color = Color(0xFFF3F5F8),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "(${safeItems.size})",
                color = Color(0xFFB5BDC7),
                fontSize = 12.sp
            )
        }

        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            itemsIndexed(
                items = safeItems,
                key = { idx, item -> "${row.id}_${item.id}_$idx" },
                contentType = { _, _ -> if (isLandscape) "tv_land" else "tv_port" }
            ) { _, item ->
                FastTvMediaCard(
                    item = item,
                    widthDp = cardW.value,
                    heightDp = cardH.value,
                    onFocused = { onFocused(item) },
                    onClick = { onOpenMedia(item) }
                )
            }

            if (pagination.isLoadingMore) {
                item(key = "${row.id}_loading_more", contentType = "tv_loader") {
                    Box(
                        modifier = Modifier
                            .width(88.dp)
                            .height(cardH),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = Color(0xFFDDE2E8),
                            strokeWidth = 2.5.dp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FastTvMediaCard(
    item: MediaSummary,
    widthDp: Float,
    heightDp: Float,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    // Pure GPU scale transform — zero measure/layout recomputation during D-pad scrolling!
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.06f else 1.0f,
        animationSpec = tween(durationMillis = 120),
        label = "tvCardScale"
    )

    Column(
        modifier = Modifier
            .width(widthDp.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .focusable()
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .width(widthDp.dp)
                .height(heightDp.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF3E444D))
                .border(
                    width = if (focused) 2.5.dp else 1.dp,
                    color = if (focused) Color(0xFFF3F6FA) else Color(0x33C8CFD8),
                    shape = RoundedCornerShape(10.dp)
                )
        ) {
            AsyncImage(
                model = item.posterUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Text(
            text = item.title,
            color = if (focused) Color(0xFFFFFFFF) else Color(0xFFE0E5EB),
            fontSize = 12.sp,
            fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
