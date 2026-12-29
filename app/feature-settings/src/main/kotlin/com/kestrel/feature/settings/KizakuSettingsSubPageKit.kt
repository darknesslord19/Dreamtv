// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kestrel.core.designsystem.KestrelTheme
import com.kestrel.core.designsystem.KizakuIllustrationKind
import com.kestrel.core.designsystem.KizakuMintIllustration
import com.kestrel.core.designsystem.KizakuMintPalette

@Immutable
internal data class KizakuMintSurfaceColors(
    val isLight: Boolean,
    val canvas: Color,
    val card: Color,
    val cardStrong: Color,
    val accent: Color,
    val onAccent: Color,
    val badgeBg: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val divider: Color,
    val heroStart: Color,
    val heroMid: Color,
    val heroEnd: Color
)

@Composable
internal fun rememberKizakuMintSurfaceColors(
    isLight: Boolean = KestrelTheme.colors.isLightTheme
): KizakuMintSurfaceColors = remember(isLight) {
    if (isLight) {
        KizakuMintSurfaceColors(
            isLight = true,
            canvas = KizakuMintPalette.LightCanvas,
            card = KizakuMintPalette.LightCard,
            cardStrong = KizakuMintPalette.LightCardStrong,
            accent = KizakuMintPalette.ForestAccent,
            onAccent = Color.White,
            badgeBg = KizakuMintPalette.SageHighlight,
            inkPrimary = KizakuMintPalette.InkPrimary,
            inkSecondary = KizakuMintPalette.InkSecondary,
            inkMuted = KizakuMintPalette.InkMuted,
            divider = KizakuMintPalette.BorderLight,
            heroStart = Color(0xFFE7F0EA),
            heroMid = Color(0xFFD5E4DA),
            heroEnd = Color(0xFFB5CCBC)
        )
    } else {
        KizakuMintSurfaceColors(
            isLight = false,
            canvas = KizakuMintPalette.DarkCanvas,
            card = KizakuMintPalette.DarkCard,
            cardStrong = KizakuMintPalette.DarkCardStrong,
            accent = KizakuMintPalette.DarkAccent,
            onAccent = KizakuMintPalette.InkPrimary,
            badgeBg = Color(0xFF283A30),
            inkPrimary = KizakuMintPalette.DarkInkPrimary,
            inkSecondary = KizakuMintPalette.DarkInkSecondary,
            inkMuted = Color(0xFF7D9085),
            divider = Color(0xFF26332C),
            heroStart = Color(0xFF17221C),
            heroMid = Color(0xFF1E2D25),
            heroEnd = Color(0xFF2B4135)
        )
    }
}

@Composable
internal fun KizakuMintSectionHeader(
    text: String,
    palette: KizakuMintSurfaceColors = rememberKizakuMintSurfaceColors(),
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
        color = palette.inkSecondary,
        modifier = modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp)
    )
}

@Composable
internal fun KizakuIllustratedHeroBanner(
    title: String,
    subtitle: String,
    kind: KizakuIllustrationKind,
    palette: KizakuMintSurfaceColors = rememberKizakuMintSurfaceColors(),
    badgeText: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && onClick != null) 0.985f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "mint_hero_scale"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(116.dp)
            .scale(scale)
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(palette.heroStart, palette.heroMid, palette.heroEnd)
                )
            )
            .border(1.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(26.dp))
            .then(
                if (onClick != null) {
                    Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                } else {
                    Modifier
                }
            )
    ) {
        KizakuMintIllustration(
            kind = kind,
            isLight = palette.isLight,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp)
                .width(136.dp)
                .height(92.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = if (trailing == null) 108.dp else 4.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (!badgeText.isNullOrBlank()) {
                    Text(
                        text = badgeText,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.accent,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.badgeBg.copy(alpha = 0.9f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    color = palette.inkSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailing != null) {
                trailing()
            }
        }
    }
}

@Composable
internal fun KizakuIllustratedActionTile(
    title: String,
    subtitle: String,
    kind: KizakuIllustrationKind,
    palette: KizakuMintSurfaceColors = rememberKizakuMintSurfaceColors(),
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "mint_action_tile_scale"
    )
    Box(
        modifier = modifier
            .height(142.dp)
            .scale(scale)
            .clip(RoundedCornerShape(24.dp))
            .background(palette.card)
            .border(1.dp, palette.divider.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(14.dp)
    ) {
        KizakuMintIllustration(
            kind = kind,
            isLight = palette.isLight,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .width(102.dp)
                .height(72.dp)
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = palette.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                lineHeight = 14.sp,
                color = palette.inkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun KizakuMintGroupCard(
    palette: KizakuMintSurfaceColors = rememberKizakuMintSurfaceColors(),
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(palette.card)
            .border(1.dp, palette.divider.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
            .padding(vertical = 4.dp),
        content = content
    )
}

@Composable
internal fun KizakuMintDivider(
    palette: KizakuMintSurfaceColors = rememberKizakuMintSurfaceColors()
) {
    HorizontalDivider(
        color = palette.divider,
        thickness = 1.dp,
        modifier = Modifier.padding(horizontal = 16.dp)
    )
}

@Composable
internal fun KizakuMintSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: KizakuMintSurfaceColors = rememberKizakuMintSurfaceColors(),
    illustrationKind: KizakuIllustrationKind? = null,
    icon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (illustrationKind != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.cardStrong),
                contentAlignment = Alignment.Center
            ) {
                KizakuMintIllustration(
                    kind = illustrationKind,
                    isLight = palette.isLight,
                    animated = checked,
                    modifier = Modifier.size(40.dp)
                )
            }
        } else if (icon != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.cardStrong),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.inkPrimary
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                lineHeight = 15.5.sp,
                color = palette.inkSecondary
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = palette.onAccent,
                checkedTrackColor = palette.accent,
                uncheckedThumbColor = palette.inkSecondary,
                uncheckedTrackColor = palette.cardStrong,
                uncheckedBorderColor = palette.divider
            )
        )
    }
}

@Composable
internal fun KizakuMintNavRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    palette: KizakuMintSurfaceColors = rememberKizakuMintSurfaceColors(),
    illustrationKind: KizakuIllustrationKind? = null,
    icon: ImageVector? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (illustrationKind != null) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.cardStrong),
                contentAlignment = Alignment.Center
            ) {
                KizakuMintIllustration(
                    kind = illustrationKind,
                    isLight = palette.isLight,
                    animated = false,
                    modifier = Modifier.size(40.dp)
                )
            }
        } else if (icon != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.cardStrong),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                lineHeight = 15.5.sp,
                color = palette.inkSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = palette.inkMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
internal fun KizakuMintSliderRow(
    title: String,
    subtitle: String? = null,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    palette: KizakuMintSurfaceColors = rememberKizakuMintSurfaceColors(),
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = palette.inkPrimary)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, fontSize = 11.5.sp, color = palette.inkSecondary)
                }
            }
            Text(
                text = valueLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.accent,
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.badgeBg)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = palette.accent,
                activeTrackColor = palette.accent,
                inactiveTrackColor = palette.cardStrong
            )
        )
    }
}

@Composable
internal fun KizakuMintChoicePill(
    label: String,
    selected: Boolean,
    palette: KizakuMintSurfaceColors = rememberKizakuMintSurfaceColors(),
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) palette.accent else palette.cardStrong)
            .border(
                width = 1.dp,
                color = if (selected) palette.accent else palette.divider,
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) palette.onAccent else palette.inkPrimary,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun KizakuMintCardHeaderWithArt(
    title: String,
    subtitle: String,
    kind: KizakuIllustrationKind,
    palette: KizakuMintSurfaceColors = rememberKizakuMintSurfaceColors(),
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.cardStrong),
            contentAlignment = Alignment.Center
        ) {
            KizakuMintIllustration(
                kind = kind,
                isLight = palette.isLight,
                modifier = Modifier.size(46.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = palette.inkPrimary)
            Text(subtitle, fontSize = 12.sp, lineHeight = 15.5.sp, color = palette.inkSecondary)
        }
        if (trailing != null) {
            Spacer(Modifier.width(4.dp))
            trailing()
        }
    }
}
