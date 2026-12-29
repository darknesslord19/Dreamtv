// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.settings

import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kestrel.core.designsystem.KestrelTheme
import com.kestrel.core.designsystem.KizakuMintPalette

/**
 * Propagates the live light/dark polarity to every nested Settings card, row,
 * divider, banner, and top bar button so light text can NEVER render on pale cards.
 * Nullable default falls back directly to `KestrelTheme.colors.isLightTheme` when
 * rendered outside an explicit `CompositionLocalProvider(LocalKizakuSettingsIsLight)`.
 */
internal val LocalKizakuSettingsIsLight = compositionLocalOf<Boolean?> { null }

@Composable
internal fun rememberSettingsIsLight(): Boolean =
    LocalKizakuSettingsIsLight.current ?: KestrelTheme.colors.isLightTheme

internal data class ModernSettingsSearchItem<T>(
    val key: String,
    val title: String,
    val section: String,
    val keywords: String,
    val destination: T
)

internal object ModernSettingsRecentStore {
    private const val PREF = "kizaku_modern_settings_recent"
    private const val KEY = "recent_keys"

    fun load(context: Context): List<String> =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getString(KEY, "")
            ?.split(",")
            ?.filter { it.isNotBlank() }
            .orEmpty()

    fun record(context: Context, key: String) {
        val next = (listOf(key) + load(context).filterNot { it == key }).take(8)
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, next.joinToString(","))
            .apply()
    }
}

@Composable
internal fun ModernSettingsTopBar(
    title: String,
    onBack: () -> Unit,
    onSearch: (() -> Unit)? = null,
    isLight: Boolean = rememberSettingsIsLight()
) {
    val bg = if (isLight) KizakuMintPalette.LightCard else KizakuMintPalette.DarkCard
    val ink = if (isLight) KizakuMintPalette.InkPrimary else KizakuMintPalette.DarkInkPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(bg)
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri", tint = ink)
        }
        Text(
            text = title,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            color = ink,
            modifier = Modifier.weight(1f)
        )
        if (onSearch != null) {
            IconButton(
                onClick = onSearch,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(bg)
            ) {
                Icon(Icons.Outlined.Search, "Ayarlarda ara", tint = ink)
            }
        }
    }
}

@Composable
internal fun ModernThemeBannerCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onToggleDarkMode: () -> Unit,
    isLight: Boolean = rememberSettingsIsLight(),
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "theme_hero_scale"
    )
    val ink = if (isLight) KizakuMintPalette.InkPrimary else KizakuMintPalette.DarkInkPrimary
    val subInk = if (isLight) KizakuMintPalette.InkSecondary else KizakuMintPalette.DarkInkSecondary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(112.dp)
            .scale(scale)
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.horizontalGradient(
                    if (isLight) {
                        listOf(Color(0xFFE7F0EA), Color(0xFFD5E4DA), Color(0xFF9EB5A7))
                    } else {
                        listOf(Color(0xFF1A2620), Color(0xFF22332A), Color(0xFF334B3E))
                    }
                )
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val hill1 = Path().apply {
                moveTo(w * 0.50f, h)
                cubicTo(w * 0.62f, h * 0.45f, w * 0.72f, h * 0.75f, w * 0.82f, h * 0.42f)
                cubicTo(w * 0.90f, h * 0.16f, w * 0.96f, h * 0.30f, w, h * 0.25f)
                lineTo(w, h)
                close()
            }
            drawPath(hill1, color = Color(0xFF3E5146).copy(alpha = if (isLight) 0.25f else 0.45f))
            val hill2 = Path().apply {
                moveTo(w * 0.60f, h)
                cubicTo(w * 0.72f, h * 0.60f, w * 0.80f, h * 0.82f, w * 0.92f, h * 0.55f)
                lineTo(w, h * 0.48f)
                lineTo(w, h)
                close()
            }
            drawPath(hill2, color = Color(0xFF3E5146).copy(alpha = if (isLight) 0.42f else 0.65f))
            listOf(
                Offset(w * 0.68f, h * 0.26f),
                Offset(w * 0.75f, h * 0.18f),
                Offset(w * 0.84f, h * 0.22f)
            ).forEach {
                drawCircle(Color.White.copy(alpha = 0.85f), radius = 2.5.dp.toPx(), center = it)
            }
        }
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ink)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, fontSize = 12.5.sp, color = subInk, maxLines = 2)
            }
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(KizakuMintPalette.ForestAccent)
                    .border(3.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                    .clickable(onClick = onToggleDarkMode),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isLight) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                    contentDescription = "Toggle dark mode",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
internal fun ModernWaveformBannerCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    isLight: Boolean = rememberSettingsIsLight()
) {
    val bg = if (isLight) KizakuMintPalette.LightCard else KizakuMintPalette.DarkCard
    val ink = if (isLight) KizakuMintPalette.InkPrimary else KizakuMintPalette.DarkInkPrimary
    val subInk = if (isLight) KizakuMintPalette.InkSecondary else KizakuMintPalette.DarkInkSecondary
    val barColor = if (isLight) KizakuMintPalette.ForestAccent else KizakuMintPalette.DarkAccent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(100.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = ink)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 12.5.sp, color = subInk)
        }
        Canvas(modifier = Modifier.width(120.dp).height(58.dp)) {
            val heights = listOf(0.28f, 0.55f, 0.78f, 0.44f, 0.90f, 0.35f, 1.0f, 0.48f, 0.82f, 0.52f, 0.34f)
            val gap = size.width / heights.size
            heights.forEachIndexed { i, frac ->
                val bh = size.height * frac
                drawRoundRect(
                    color = barColor.copy(alpha = if (i == 6) 1f else 0.78f),
                    topLeft = Offset(i * gap + gap * 0.25f, (size.height - bh) / 2f),
                    size = Size(gap * 0.42f, bh),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }
    }
}

@Composable
internal fun ModernPastelTileCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    isLight: Boolean = rememberSettingsIsLight(),
    modifier: Modifier = Modifier
) {
    val bg = if (isLight) KizakuMintPalette.LightCard else KizakuMintPalette.DarkCard
    val badgeBg = if (isLight) KizakuMintPalette.SageHighlight else KizakuMintPalette.DarkCardStrong
    val accent = if (isLight) KizakuMintPalette.ForestAccent else KizakuMintPalette.DarkAccent
    val ink = if (isLight) KizakuMintPalette.InkPrimary else KizakuMintPalette.DarkInkPrimary
    val subInk = if (isLight) KizakuMintPalette.InkSecondary else KizakuMintPalette.DarkInkSecondary
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "tile_scale"
    )
    Column(
        modifier = modifier
            .height(114.dp)
            .scale(scale)
            .clip(RoundedCornerShape(24.dp))
            .background(bg)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopEnd) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
            }
        }
        Column {
            Text(
                text = title,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = subInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun ModernSettingsGroupCard(
    isLight: Boolean = rememberSettingsIsLight(),
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val bg = if (isLight) KizakuMintPalette.LightCard else KizakuMintPalette.DarkCard
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(bg)
            .padding(vertical = 4.dp),
        content = content
    )
}

@Composable
internal fun ModernSettingsRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    isLight: Boolean = rememberSettingsIsLight()
) {
    val ink = if (isLight) KizakuMintPalette.InkPrimary else KizakuMintPalette.DarkInkPrimary
    val subInk = if (isLight) KizakuMintPalette.InkSecondary else KizakuMintPalette.DarkInkSecondary
    val accent = if (isLight) KizakuMintPalette.ForestAccent else KizakuMintPalette.DarkAccent
    val badgeBg = if (isLight) KizakuMintPalette.SageHighlight else KizakuMintPalette.DarkCardStrong
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(badgeBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = ink)
            Text(subtitle, fontSize = 11.5.sp, color = subInk)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = subInk)
    }
}

@Composable
internal fun <T> ModernSettingsSearchScreen(
    query: String,
    items: List<ModernSettingsSearchItem<T>>,
    onQueryChange: (String) -> Unit,
    onSelect: (ModernSettingsSearchItem<T>) -> Unit,
    onBack: () -> Unit,
    isLight: Boolean = rememberSettingsIsLight()
) {
    val canvas = if (isLight) KizakuMintPalette.LightCanvas else KizakuMintPalette.DarkCanvas
    val card = if (isLight) KizakuMintPalette.LightCard else KizakuMintPalette.DarkCard
    val ink = if (isLight) KizakuMintPalette.InkPrimary else KizakuMintPalette.DarkInkPrimary
    val sub = if (isLight) KizakuMintPalette.InkSecondary else KizakuMintPalette.DarkInkSecondary
    val filtered = remember(query, items) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) items else items.filter {
            it.title.lowercase().contains(q) ||
                it.section.lowercase().contains(q) ||
                it.keywords.lowercase().contains(q)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvas)
            .padding(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.clip(CircleShape).background(card)
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Geri", tint = ink)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(card)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Outlined.Search, null, tint = sub, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Ayarlarda ara...", color = sub, fontSize = 14.sp)
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = ink, fontSize = 14.sp),
                        cursorBrush = SolidColor(KizakuMintPalette.ForestAccent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (query.isNotEmpty()) {
                    IconButton(
                        onClick = { onQueryChange("") },
                        modifier = Modifier.size(22.dp)
                    ) {
                        Icon(Icons.Rounded.Close, "Temizle", tint = sub, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.key }) { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(card)
                        .clickable { onSelect(item) }
                        .padding(14.dp)
                ) {
                    Text(item.title, fontWeight = FontWeight.SemiBold, color = ink)
                    Text(item.section, fontSize = 11.5.sp, color = sub)
                }
            }
        }
    }
}
