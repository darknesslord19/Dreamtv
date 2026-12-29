// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kestrel.core.designsystem.KestrelTheme
import com.kestrel.core.designsystem.KizakuMintPalette
import com.kestrel.core.designsystem.kestrelNavClearance
import com.kestrel.core.preferences.AppUiStylePrefsStore
import com.kestrel.core.preferences.KizakuDetailPageStyle
import com.kestrel.core.preferences.KizakuDownloadSheetStyle
import com.kestrel.core.preferences.KizakuHomeStyle
import com.kestrel.core.preferences.KizakuLandscapePlayerStyle
import com.kestrel.core.preferences.KizakuPortraitPlayerStyle
import com.kestrel.core.preferences.KizakuSubtitleSwatches
import com.kestrel.core.preferences.SubtitlePrefsStore
import com.kestrel.core.preferences.SubtitleVisualEffect

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppUiStyleFolderPage(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        AppUiStylePrefsStore.initialize(context)
        SubtitlePrefsStore.initialize(context)
    }

    val isLight = KestrelTheme.colors.isLightTheme
    val canvas = if (isLight) KizakuMintPalette.LightCanvas else KizakuMintPalette.DarkCanvas
    val cardBg = if (isLight) KizakuMintPalette.LightCard else KizakuMintPalette.DarkCard
    val softBg = if (isLight) KizakuMintPalette.SageHighlight else Color(0xFF233229)
    val ink = if (isLight) KizakuMintPalette.InkPrimary else KizakuMintPalette.DarkInkPrimary
    val subInk = if (isLight) KizakuMintPalette.InkSecondary else KizakuMintPalette.DarkInkSecondary
    val accent = if (isLight) KizakuMintPalette.ForestAccent else KizakuMintPalette.DarkAccent
    val onAccent = if (isLight) Color.White else Color(0xFF0E1A13)
    val border = if (isLight) KizakuMintPalette.BorderLight else Color(0xFF2E3F35)

    val navClearance = kestrelNavClearance()
    val uiStyle by AppUiStylePrefsStore.state.collectAsStateWithLifecycle()
    val subPrefs by SubtitlePrefsStore.state.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = navClearance + 40.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            ModernSettingsTopBar(title = "Uygulama Arayüz Stili", onBack = onBack, isLight = isLight)
        }

        // 1. 3 NEW Home UI Styles
        item(key = "home_ui_styles") {
            SageSectionCard("HOME UI STYLES (3 NEW)", cardBg, ink, subInk) {
                KizakuHomeStyle.entries.forEach { option ->
                    SageOptionRow(
                        title = option.displayName,
                        subtitle = option.subtitle,
                        selected = uiStyle.homeStyle == option,
                        accent = accent,
                        onAccent = onAccent,
                        softBg = softBg,
                        ink = ink,
                        subInk = subInk,
                        border = border,
                        onClick = { AppUiStylePrefsStore.update(uiStyle.copy(homeStyle = option)) }
                    )
                }
            }
        }

        // 2. Landscape Player UI Styles (2 NEW + Existing)
        item(key = "player_ui_styles") {
            SageSectionCard("VIDEO PLAYER UI STYLES (2 NEW)", cardBg, ink, subInk) {
                Text("Yatay Oynatıcı", color = subInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                KizakuLandscapePlayerStyle.entries.forEach { option ->
                    SageOptionRow(
                        title = option.displayName,
                        subtitle = option.subtitle,
                        selected = uiStyle.landscapePlayerStyle == option,
                        accent = accent,
                        onAccent = onAccent,
                        softBg = softBg,
                        ink = ink,
                        subInk = subInk,
                        border = border,
                        onClick = { AppUiStylePrefsStore.update(uiStyle.copy(landscapePlayerStyle = option)) }
                    )
                }
                HorizontalDivider(color = border)
                Text("Dikey Oynatıcı", color = subInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                KizakuPortraitPlayerStyle.entries.forEach { option ->
                    SageOptionRow(
                        title = option.displayName,
                        subtitle = option.subtitle,
                        selected = uiStyle.portraitPlayerStyle == option,
                        accent = accent,
                        onAccent = onAccent,
                        softBg = softBg,
                        ink = ink,
                        subInk = subInk,
                        border = border,
                        onClick = { AppUiStylePrefsStore.update(uiStyle.copy(portraitPlayerStyle = option)) }
                    )
                }
                SageSwitchRow(
                    title = "Ayrı Ses ve Altyazı Menüleri",
                    subtitle = "Open dedicated Audio, Subtitles, Episodes & Server sheets",
                    checked = uiStyle.separateAudioAndSubtitleMenus,
                    ink = ink,
                    subInk = subInk,
                    onCheckedChange = { AppUiStylePrefsStore.update(uiStyle.copy(separateAudioAndSubtitleMenus = it)) }
                )
            }
        }

        // 3. Detail Page & Download Styles
        item(key = "detail_download_styles") {
            SageSectionCard("DETAIL PAGE & DOWNLOAD SHEET", cardBg, ink, subInk) {
                KizakuDetailPageStyle.entries.forEach { option ->
                    SageOptionRow(
                        title = option.displayName,
                        subtitle = option.subtitle,
                        selected = uiStyle.detailPageStyle == option,
                        accent = accent,
                        onAccent = onAccent,
                        softBg = softBg,
                        ink = ink,
                        subInk = subInk,
                        border = border,
                        onClick = { AppUiStylePrefsStore.update(uiStyle.copy(detailPageStyle = option)) }
                    )
                }
                HorizontalDivider(color = border)
                KizakuDownloadSheetStyle.entries.forEach { option ->
                    SageOptionRow(
                        title = option.displayName,
                        subtitle = option.subtitle,
                        selected = uiStyle.downloadSheetStyle == option,
                        accent = accent,
                        onAccent = onAccent,
                        softBg = softBg,
                        ink = ink,
                        subInk = subInk,
                        border = border,
                        onClick = { AppUiStylePrefsStore.update(uiStyle.copy(downloadSheetStyle = option)) }
                    )
                }
                SageSwitchRow(
                    title = "Dikey Bölüm Listesi",
                    subtitle = "Postered episode rows with runtime & overview",
                    checked = uiStyle.verticalEpisodeList,
                    ink = ink,
                    subInk = subInk,
                    onCheckedChange = { AppUiStylePrefsStore.update(uiStyle.copy(verticalEpisodeList = it)) }
                )
                SageSwitchRow(
                    title = "Anime4K Upscaler Ready",
                    subtitle = "Keep CAS / Anime Edge / Anime4K shaders enabled",
                    checked = uiStyle.anime4kDefaultEnabled,
                    ink = ink,
                    subInk = subInk,
                    onCheckedChange = { AppUiStylePrefsStore.update(uiStyle.copy(anime4kDefaultEnabled = it)) }
                )
            }
        }

        // 4. Bilingual Subtitles + Live Audio/Subtitle Delay Defaults
        item(key = "bilingual_delay_section") {
            SageSectionCard("BILINGUAL SUBTITLES & LIVE DELAY", cardBg, ink, subInk) {
                SageSwitchRow(
                    title = "Çift Dilli Altyazı",
                    subtitle = "Show translated subtitle line above original track",
                    checked = subPrefs.bilingualEnabled,
                    ink = ink,
                    subInk = subInk,
                    onCheckedChange = { SubtitlePrefsStore.update(subPrefs.copy(bilingualEnabled = it)) }
                )
                Text("Default Audio Delay: ${subPrefs.audioDelayMs} ms", color = ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Slider(
                    value = subPrefs.audioDelayMs.toFloat(),
                    onValueChange = { SubtitlePrefsStore.update(subPrefs.copy(audioDelayMs = it.toLong())) },
                    valueRange = -2000f..2000f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = softBg)
                )
                Text("Default Subtitle Delay: ${subPrefs.subtitleDelayMs} ms", color = ink, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                Slider(
                    value = subPrefs.subtitleDelayMs.toFloat(),
                    onValueChange = { SubtitlePrefsStore.update(subPrefs.copy(subtitleDelayMs = it.toLong())) },
                    valueRange = -5000f..5000f,
                    colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = softBg)
                )
            }
        }

        // 5. Subtitle 24-Color Studio & Effects
        item(key = "subtitle_studio") {
            SageSectionCard("SUBTITLE 24+ COLORS & EFFECTS", cardBg, ink, subInk) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF0E1411))
                        .padding(vertical = 14.dp, horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val shadowStyle = when (subPrefs.effect) {
                        SubtitleVisualEffect.OUTLINE -> Shadow(Color.Black, blurRadius = 4f)
                        SubtitleVisualEffect.DROP_SHADOW -> Shadow(Color.Black.copy(alpha = 0.95f), blurRadius = 10f)
                        SubtitleVisualEffect.NEON_GLOW -> Shadow(accent.copy(alpha = 0.95f), blurRadius = 14f)
                        else -> null
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (subPrefs.bilingualEnabled) {
                            Text(
                                "यह एक द्विभाषी उपशीर्षक पूर्वावलोकन है",
                                style = TextStyle(color = Color(subPrefs.textColorHex), fontSize = 13.sp, fontWeight = FontWeight.Bold, shadow = shadowStyle)
                            )
                        }
                        Text(
                            "DreamTV Cinema • Bilingual Preview",
                            style = TextStyle(color = Color(subPrefs.textColorHex), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, shadow = shadowStyle)
                        )
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    KizakuSubtitleSwatches.textSwatches24.forEach { swatch ->
                        val active = subPrefs.textColorHex == swatch.hex
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(swatch.hex))
                                .border(if (active) 2.5.dp else 1.dp, if (active) accent else border, CircleShape)
                                .clickable { SubtitlePrefsStore.update(subPrefs.copy(textColorHex = swatch.hex)) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (active) Icon(Icons.Outlined.Check, swatch.name, tint = Color.Black, modifier = Modifier.size(14.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SubtitleVisualEffect.entries.forEach { fx ->
                        val active = subPrefs.effect == fx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (active) accent else softBg)
                                .clickable { SubtitlePrefsStore.update(subPrefs.copy(effect = fx)) }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) { Text(fx.displayName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (active) onAccent else ink) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SageSectionCard(
    header: String,
    cardBg: Color,
    ink: Color,
    subInk: Color,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(cardBg)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(header, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = subInk, letterSpacing = 0.6.sp)
        content()
    }
}

@Composable
private fun SageOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    accent: Color,
    onAccent: Color,
    softBg: Color,
    ink: Color,
    subInk: Color,
    border: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) softBg else Color.Transparent)
            .border(1.dp, if (selected) accent else border, RoundedCornerShape(18.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontSize = 11.5.sp, color = subInk, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(if (selected) accent else softBg),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Icon(Icons.Outlined.Check, null, tint = onAccent, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun SageSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    ink: Color,
    subInk: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = ink)
            Text(subtitle, fontSize = 11.5.sp, color = subInk)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
