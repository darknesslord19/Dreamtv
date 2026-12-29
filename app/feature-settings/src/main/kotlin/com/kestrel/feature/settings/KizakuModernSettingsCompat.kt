// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.settings

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kestrel.core.designsystem.KestrelTheme
import com.kestrel.core.designsystem.KizakuMintPalette

/**
 * Theme-aware backward-compatible aliases for SettingsScreen.kt and AnisuSettingsHubScreen.kt.
 * Uses a single `rememberSettingsIsLight()` source of truth (reading `LocalKizakuSettingsIsLight` first, then `KestrelTheme.colors.isLightTheme`) so card background and ink
 * contrast can never diverge in System Dark, Black/AMOLED, Purple, or Light Mint themes.
 */
internal object ModernSettingsPalette {
    val Background: Color
        @Composable get() = if (rememberSettingsIsLight()) {
            KizakuMintPalette.LightCanvas
        } else {
            KizakuMintPalette.DarkCanvas
        }
    val CardSurface: Color
        @Composable get() = if (rememberSettingsIsLight()) {
            KizakuMintPalette.LightCard
        } else {
            KizakuMintPalette.DarkCard
        }
    val SearchSurface: Color
        @Composable get() = if (rememberSettingsIsLight()) {
            KizakuMintPalette.LightCardStrong
        } else {
            KizakuMintPalette.DarkCardStrong
        }
    val Divider: Color
        @Composable get() = if (rememberSettingsIsLight()) {
            KizakuMintPalette.BorderLight
        } else {
            Color(0xFF26332C)
        }
    val InkPrimary: Color
        @Composable get() = if (rememberSettingsIsLight()) {
            KizakuMintPalette.InkPrimary
        } else {
            KizakuMintPalette.DarkInkPrimary
        }
    val InkSecondary: Color
        @Composable get() = if (rememberSettingsIsLight()) {
            KizakuMintPalette.InkSecondary
        } else {
            KizakuMintPalette.DarkInkSecondary
        }
    val Chevron: Color
        @Composable get() = if (rememberSettingsIsLight()) {
            KizakuMintPalette.InkMuted
        } else {
            Color(0xFF7D9085)
        }

    val Orange = Color(0xFFF59E0B)
    val Coral = Color(0xFFF97316)
    val Green = Color(0xFF22C55E)
    val Blue = Color(0xFF3B82F6)
    val Yellow = Color(0xFFEAB308)
    val Purple = Color(0xFFA855F7)
    val Teal = Color(0xFF14B8A6)
    val Pink = Color(0xFFEC4899)
    val Cyan = Color(0xFF06B6D4)
}

internal object ModernRecentSettingsStore {
    fun load(context: Context): List<String> = ModernSettingsRecentStore.load(context)
    fun record(context: Context, key: String) = ModernSettingsRecentStore.record(context, key)
}

@Composable
internal fun ModernSettingsLargeTitle(
    title: String,
    modifier: Modifier = Modifier
) {
    val palette = rememberKizakuMintSurfaceColors(isLight = rememberSettingsIsLight())
    Text(
        text = title,
        color = palette.inkPrimary,
        fontSize = 33.sp,
        lineHeight = 38.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.6).sp,
        modifier = modifier.padding(horizontal = 4.dp)
    )
}

@Composable
internal fun ModernSettingsTopBar(
    onBack: () -> Unit,
    onSearch: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val isLight = rememberSettingsIsLight()
    Box(modifier = modifier) {
        ModernSettingsTopBar(
            title = "",
            onBack = onBack,
            onSearch = onSearch,
            isLight = isLight
        )
    }
}

@Composable
internal fun ModernThemeBannerCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isLight = rememberSettingsIsLight()
    ModernThemeBannerCard(
        title = "Tema",
        subtitle = "Renkler, koyu mod ve görünüm",
        onClick = onClick,
        onToggleDarkMode = onClick,
        isLight = isLight,
        modifier = modifier
    )
}

@Composable
internal fun ModernSettingsRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String? = null,
    showDivider: Boolean = false,
    isLight: Boolean = rememberSettingsIsLight(),
    onClick: () -> Unit
) {
    val palette = rememberKizakuMintSurfaceColors(isLight = isLight)
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconTint.copy(alpha = if (isLight) 0.14f else 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    color = palette.inkPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = palette.inkSecondary,
                        fontSize = 12.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = palette.inkMuted,
                modifier = Modifier.size(20.dp)
            )
        }
        if (showDivider) {
            HorizontalDivider(
                color = palette.divider,
                thickness = 1.dp,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
        }
    }
}

@Composable
internal fun <T> ModernSettingsSearchScreen(
    items: List<ModernSettingsSearchItem<T>>,
    recentKeys: List<String>,
    onBack: () -> Unit,
    onSelect: (ModernSettingsSearchItem<T>) -> Unit,
    modifier: Modifier = Modifier
) {
    val isLight = rememberSettingsIsLight()
    val palette = rememberKizakuMintSurfaceColors(isLight = isLight)
    var query by remember { mutableStateOf("") }
    val orderedItems = remember(query, items, recentKeys) {
        if (query.isBlank()) {
            val byKey = items.associateBy { it.key }
            val recents = recentKeys.mapNotNull { byKey[it] }
            (recents + items).distinctBy { it.key }
        } else {
            items
        }
    }
    Box(modifier = modifier.background(palette.canvas)) {
        ModernSettingsSearchScreen(
            query = query,
            items = orderedItems,
            onQueryChange = { query = it },
            onSelect = onSelect,
            onBack = onBack,
            isLight = isLight
        )
    }
}
