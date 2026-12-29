// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.music.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.kestrel.feature.music.model.MusicCoverShape
import com.kestrel.feature.music.model.MusicNavTab
import com.kestrel.feature.music.model.MusicTrack

fun coverShapeFor(shape: MusicCoverShape): Shape = when (shape) {
    MusicCoverShape.SHAPES -> RoundedCornerShape(18.dp)
    MusicCoverShape.ROUNDED -> RoundedCornerShape(12.dp)
    MusicCoverShape.CIRCLE -> CircleShape
}

private fun iconFor(tab: MusicNavTab, selected: Boolean): ImageVector = when (tab) {
    MusicNavTab.HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    MusicNavTab.LIBRARY -> if (selected) Icons.Rounded.LibraryMusic else Icons.Outlined.LibraryMusic
    MusicNavTab.RADIO -> if (selected) Icons.Rounded.Radio else Icons.Outlined.Radio
    MusicNavTab.EXTENSIONS -> if (selected) Icons.Rounded.Extension else Icons.Outlined.Extension
    MusicNavTab.SEARCH -> if (selected) Icons.Rounded.Search else Icons.Outlined.Search
}

@Composable
fun MusicFloatingDockAndMiniPlayer(
    selectedTab: MusicNavTab,
    showRadioTab: Boolean,
    coverShape: MusicCoverShape,
    currentTrack: MusicTrack?,
    isPlaying: Boolean,
    progressFraction: Float,
    glassClarity: Float,
    onSelectTab: (MusicNavTab) -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextTrack: () -> Unit,
    onExpandPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMusicMintTokens.current
    val visibleTabs = remember(showRadioTab) {
        if (showRadioTab) MusicNavTab.entries else MusicNavTab.entries.filterNot { it == MusicNavTab.RADIO }
    }
    val selectedIndex = visibleTabs.indexOf(selectedTab).coerceAtLeast(0)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedVisibility(
            visible = currentTrack != null,
            enter = slideInVertically(MusicMotion.pageTween(tokens.reducedMotion)) { it / 2 } + fadeIn(MusicMotion.pageTween(tokens.reducedMotion)),
            exit = slideOutVertically(MusicMotion.pageTween(tokens.reducedMotion)) { it / 2 } + fadeOut(MusicMotion.pageTween(tokens.reducedMotion))
        ) {
            if (currentTrack != null) {
                var focused by remember { mutableStateOf(false) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(10.dp, RoundedCornerShape(22.dp), ambientColor = tokens.accent.copy(alpha = 0.14f))
                        .clip(RoundedCornerShape(22.dp))
                        .background(tokens.surfaceCard.copy(alpha = glassClarity.coerceIn(0.75f, 0.98f)))
                        .border(
                            width = if (focused) 2.dp else 1.dp,
                            color = if (focused) tokens.accent else tokens.divider,
                            shape = RoundedCornerShape(22.dp)
                        )
                        .onFocusChanged { focused = it.isFocused }
                        .focusable()
                        .clickable(onClick = onExpandPlayer)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AsyncImage(
                            model = currentTrack.thumbnailUrl,
                            contentDescription = currentTrack.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(coverShapeFor(coverShape))
                                .background(tokens.surfaceElevated)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentTrack.title,
                                color = tokens.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = currentTrack.artist.ifBlank { "Unknown Artist" },
                                color = tokens.textSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onTogglePlayPause, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = tokens.textPrimary
                            )
                        }
                        IconButton(onClick = onNextTrack, modifier = Modifier.size(38.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next track",
                                tint = tokens.textPrimary
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { progressFraction.coerceIn(0f, 1f) },
                        color = tokens.accent,
                        trackColor = tokens.divider,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                    )
                }
            }
        }

        // Floating pill bottom navigation with sliding animated selection capsule.
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(12.dp, RoundedCornerShape(32.dp), ambientColor = tokens.accent.copy(alpha = 0.16f))
                .clip(RoundedCornerShape(32.dp))
                .background(tokens.surfaceCard.copy(alpha = glassClarity.coerceIn(0.76f, 0.98f)))
                .border(1.dp, tokens.divider, RoundedCornerShape(32.dp))
                .padding(horizontal = 6.dp, vertical = 6.dp)
        ) {
            val itemWidth = maxWidth / visibleTabs.size
            val pillOffset by animateDpAsState(
                targetValue = itemWidth * selectedIndex,
                animationSpec = MusicMotion.pillSpring(tokens.reducedMotion),
                label = "music_nav_pill_offset"
            )
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(itemWidth)
                    .height(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(tokens.accentSoft)
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                visibleTabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    var focused by remember { mutableStateOf(false) }
                    val tint by animateColorAsState(
                        targetValue = if (isSelected) tokens.accent else tokens.textSecondary,
                        animationSpec = MusicMotion.pageTween(tokens.reducedMotion, 180),
                        label = "music_nav_tint"
                    )
                    Row(
                        modifier = Modifier
                            .width(itemWidth)
                            .height(52.dp)
                            .clip(RoundedCornerShape(26.dp))
                            .border(
                                width = if (focused) 2.dp else 0.dp,
                                color = if (focused) tokens.accent else tokens.accent.copy(alpha = 0f),
                                shape = RoundedCornerShape(26.dp)
                            )
                            .onFocusChanged { focused = it.isFocused }
                            .focusable()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelectTab(tab) }
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = iconFor(tab, isSelected),
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(21.dp)
                        )
                        if (isSelected) {
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = tab.label,
                                color = tint,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
