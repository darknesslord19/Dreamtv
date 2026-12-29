// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.music.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.WbAuto
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.kestrel.core.designsystem.KizakuIllustrationKind
import com.kestrel.core.designsystem.KizakuMintIllustration
import com.kestrel.feature.music.model.HeadphoneAutoPlayMode
import com.kestrel.feature.music.model.MusicAppThemeStyle
import com.kestrel.feature.music.model.MusicCoverFadeDuration
import com.kestrel.feature.music.model.MusicCoverPresentation
import com.kestrel.feature.music.model.MusicCoverShape
import com.kestrel.feature.music.model.MusicDownloadCountMode
import com.kestrel.feature.music.model.MusicListeningStatsSummary
import com.kestrel.feature.music.model.MusicSettingsState
import com.kestrel.feature.music.model.MusicThemeMode
import com.kestrel.feature.music.player.EqualizerPreset
import com.kestrel.feature.music.player.EqualizerState

enum class MusicSettingsPage {
    HUB,
    SEARCH,
    EQUALIZER,
    STATS,
    APPEARANCE,
    LAYOUT,
    PLAYER,
    PLAYBACK,
    LYRICS,
    PODCASTS_BOOKS,
    DEVICES,
    DOWNLOADS_FILES,
    EXTENSIONS,
    GENERAL,
    STORAGE,
    BACKUP,
    ABOUT
}

/**
 * Applies Android immersive status bar hide/show immediately when `settings.hideStatusBar` changes.
 */
@Composable
fun MusicStatusBarController(hideStatusBar: Boolean, isLightSurface: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, hideStatusBar, isLightSurface) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.isAppearanceLightStatusBars = isLightSurface
        if (controller != null) {
            if (hideStatusBar) {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.statusBars())
            } else {
                controller.show(WindowInsetsCompat.Type.statusBars())
            }
        }
        onDispose {
            if (hideStatusBar) {
                controller?.show(WindowInsetsCompat.Type.statusBars())
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun MusicSettingsHubScreen(
    settings: MusicSettingsState,
    eqState: EqualizerState,
    stats7d: MusicListeningStatsSummary,
    stats30d: MusicListeningStatsSummary,
    stats365d: MusicListeningStatsSummary,
    appVersionName: String,
    cacheBytes: Long,
    coverCacheBytes: Long,
    installedExtensionsCount: Int,
    onUpdateSettings: ((MusicSettingsState) -> MusicSettingsState) -> Unit,
    onUpdateEq: ((EqualizerState) -> EqualizerState) -> Unit,
    onEqPreset: (EqualizerPreset) -> Unit,
    onEqBandGain: (Int, Float) -> Unit,
    onEqBypass: (Boolean) -> Unit,
    onClearListeningHistory: () -> Unit,
    onClearAllCache: () -> Unit,
    onClearCoverCache: () -> Unit,
    onOpenExtensionsTab: () -> Unit,
    onClose: () -> Unit,
    initialPage: MusicSettingsPage = MusicSettingsPage.HUB
) {
    val tokens = rememberMusicMintTokens(settings)
    var page by rememberSaveable { mutableStateOf(initialPage) }

    MusicStatusBarController(hideStatusBar = settings.hideStatusBar, isLightSurface = !tokens.isDark)

    LaunchedEffect(page) {
        if (page == MusicSettingsPage.EXTENSIONS) {
            onOpenExtensionsTab()
            page = MusicSettingsPage.HUB
        }
    }

    CompositionLocalProvider(LocalMusicMintTokens provides tokens) {
        AnimatedContent(
            targetState = page,
            transitionSpec = { fadeIn(MusicMotion.pageTween(tokens.reducedMotion)) togetherWith fadeOut(MusicMotion.pageTween(tokens.reducedMotion)) },
            label = "music_settings_page"
        ) { active ->
            when (active) {
                MusicSettingsPage.SEARCH -> MornyeMusicSettingsSearchPage(
                    settings = settings,
                    onUpdateSettings = onUpdateSettings,
                    onClearAllCache = onClearAllCache,
                    onNavigate = { dest -> if (dest == MusicSettingsPage.EXTENSIONS) onOpenExtensionsTab() else page = dest },
                    onBack = { page = MusicSettingsPage.HUB }
                )

                MusicSettingsPage.EQUALIZER -> MusicEqualizerScreen(
                    state = eqState,
                    onBack = { page = MusicSettingsPage.HUB },
                    onToggleEnabled = { en -> onUpdateEq { it.copy(enabled = en) } },
                    onSelectPreset = onEqPreset,
                    onSelectBandMode = { count, param -> onUpdateEq { it.copy(modeBands = count, parametricRequested = param) } },
                    onBandGainChange = onEqBandGain,
                    onBypassCompare = onEqBypass,
                    onUpdateState = onUpdateEq
                )

                MusicSettingsPage.HUB -> MusicSettingsHubContent(
                    settings = settings,
                    appVersionName = appVersionName,
                    cacheBytes = cacheBytes,
                    installedExtensionsCount = installedExtensionsCount,
                    onUpdateSettings = onUpdateSettings,
                    onSearch = { page = MusicSettingsPage.SEARCH },
                    onNavigate = { dest -> if (dest == MusicSettingsPage.EXTENSIONS) onOpenExtensionsTab() else page = dest },
                    onClose = onClose
                )

                MusicSettingsPage.STATS -> MusicStatsSubPage(stats7d, stats30d, stats365d, onClearListeningHistory) { page = MusicSettingsPage.HUB }
                MusicSettingsPage.APPEARANCE -> MusicAppearanceSubPage(settings, onUpdateSettings) { page = MusicSettingsPage.HUB }
                MusicSettingsPage.LAYOUT -> MusicLayoutSubPage(settings, onUpdateSettings) { page = MusicSettingsPage.HUB }
                MusicSettingsPage.PLAYER -> MusicPlayerSubPage(settings, onUpdateSettings) { page = MusicSettingsPage.HUB }
                MusicSettingsPage.PLAYBACK -> MusicPlaybackSubPage(settings, onUpdateSettings) { page = MusicSettingsPage.HUB }
                MusicSettingsPage.LYRICS -> MusicLyricsSubPage(settings, onUpdateSettings) { page = MusicSettingsPage.HUB }
                MusicSettingsPage.PODCASTS_BOOKS -> MusicPodcastsSubPage(settings, onUpdateSettings) { page = MusicSettingsPage.HUB }
                MusicSettingsPage.DEVICES -> MusicDevicesSubPage { page = MusicSettingsPage.HUB }
                MusicSettingsPage.DOWNLOADS_FILES -> MusicFilesSubPage { page = MusicSettingsPage.HUB }
                MusicSettingsPage.GENERAL -> MusicGeneralSubPage(settings, onUpdateSettings) { page = MusicSettingsPage.HUB }
                MusicSettingsPage.STORAGE -> MusicStorageSubPage(cacheBytes, coverCacheBytes, onClearAllCache, onClearCoverCache) { page = MusicSettingsPage.HUB }
                MusicSettingsPage.BACKUP -> MusicBackupSubPage(settings, onUpdateSettings) { page = MusicSettingsPage.HUB }
                MusicSettingsPage.ABOUT -> MusicAboutSubPage(appVersionName) { page = MusicSettingsPage.HUB }
                MusicSettingsPage.EXTENSIONS -> Unit
            }
        }
    }
}

@Composable
private fun MusicSettingsHubContent(
    settings: MusicSettingsState,
    appVersionName: String,
    cacheBytes: Long,
    installedExtensionsCount: Int,
    onUpdateSettings: ((MusicSettingsState) -> MusicSettingsState) -> Unit,
    onSearch: () -> Unit,
    onNavigate: (MusicSettingsPage) -> Unit,
    onClose: () -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    val isLight = !tokens.isDark
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.size(44.dp).clip(CircleShape).background(tokens.surface)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = tokens.textPrimary)
                }
                IconButton(onClick = onSearch, modifier = Modifier.size(44.dp).clip(CircleShape).background(tokens.surface)) {
                    Icon(Icons.Outlined.Search, "Search music settings", tint = tokens.textPrimary)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Ayarlar", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
        }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(tokens.surfaceCard)
                    .clickable { onNavigate(MusicSettingsPage.GENERAL) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(modifier = Modifier.size(48.dp).clip(CircleShape).background(tokens.accentSoft), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.Person, null, tint = tokens.accent, modifier = Modifier.size(24.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        settings.profileName.ifBlank { "Set up your profile" },
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = tokens.textPrimary
                    )
                    Text("Adı ve dinleme tercihlerini düzenle", fontSize = 12.5.sp, color = tokens.textSecondary)
                }
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = tokens.textMuted)
            }
        }
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(tokens.accentSoft)
                    .clickable { onNavigate(MusicSettingsPage.APPEARANCE) }
                    .padding(18.dp)
            ) {
                KizakuMintIllustration(
                    kind = KizakuIllustrationKind.APPEARANCE_PHONE,
                    isLight = isLight,
                    modifier = Modifier.align(Alignment.BottomEnd).width(150.dp).height(126.dp)
                )
                Column(modifier = Modifier.align(Alignment.BottomStart).padding(end = 152.dp)) {
                    Text("Görünüm", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                    Text("${settings.appStyle.label} • ${settings.themeMode.label}", fontSize = 12.5.sp, color = tokens.textSecondary)
                }
                IconButton(
                    onClick = {
                        val next = if (tokens.isDark) MusicThemeMode.LIGHT else MusicThemeMode.DARK
                        onUpdateSettings { it.copy(themeMode = next) }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(tokens.accent)
                ) {
                    Icon(
                        if (tokens.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        "Toggle dark mode",
                        tint = tokens.onAccent
                    )
                }
            }
        }
        item {
            TwoColRow(
                left = { MusicIllustratedTile("Layout", if (settings.libraryGridView) "Grid" else "List", KizakuIllustrationKind.LAYOUT_GRID, isLight, Modifier.weight(1f)) { onNavigate(MusicSettingsPage.LAYOUT) } },
                right = { MusicIllustratedTile("Player", settings.coverPresentation.label, KizakuIllustrationKind.PLAYER_ART, isLight, Modifier.weight(1f)) { onNavigate(MusicSettingsPage.PLAYER) } }
            )
        }
        item {
            MusicIllustratedWideTile(
                title = "Oynatma",
                subtitle = if (settings.gaplessPlayback) "No gaps" else "Standard",
                kind = KizakuIllustrationKind.PLAYBACK_WAVEFORM,
                isLight = isLight
            ) { onNavigate(MusicSettingsPage.PLAYBACK) }
        }
        item {
            TwoColRow(
                left = { MusicIllustratedTile("Sound", "Equalizer", KizakuIllustrationKind.EQUALIZER_BARS, isLight, Modifier.weight(1f)) { onNavigate(MusicSettingsPage.EQUALIZER) } },
                right = { MusicIllustratedTile("Lyrics", "${settings.lyricsTextSizePercent}%", KizakuIllustrationKind.LYRICS_LINES, isLight, Modifier.weight(1f)) { onNavigate(MusicSettingsPage.LYRICS) } }
            )
        }
        item {
            TwoColRow(
                left = { MusicIllustratedTile("Devices", "DLNA / Share", KizakuIllustrationKind.DEVICES_WIREFRAME, isLight, Modifier.weight(1f)) { onNavigate(MusicSettingsPage.DEVICES) } },
                right = { MusicIllustratedTile("Podcasts & books", if (settings.radioTabEnabled) "Radio on" else "Radio off", KizakuIllustrationKind.PODCASTS_STACK, isLight, Modifier.weight(1f)) { onNavigate(MusicSettingsPage.PODCASTS_BOOKS) } }
            )
        }
        item {
            MusicIllustratedWideTile(
                title = "İndirilenler",
                subtitle = "Çevrimdışı parçalar • ${settings.downloadCountMode.label}",
                kind = KizakuIllustrationKind.DOWNLOADS_STACK,
                isLight = isLight
            ) { onNavigate(MusicSettingsPage.DOWNLOADS_FILES) }
        }
        item {
            TwoColRow(
                left = { MusicIllustratedTile("Files", "Track - Artist...", KizakuIllustrationKind.FILES_PILL, isLight, Modifier.weight(1f)) { onNavigate(MusicSettingsPage.DOWNLOADS_FILES) } },
                right = { MusicIllustratedTile("Extensions", "$installedExtensionsCount tracked", KizakuIllustrationKind.EXTENSIONS_BADGES, isLight, Modifier.weight(1f)) { onNavigate(MusicSettingsPage.EXTENSIONS) } }
            )
        }
        item {
            MusicIllustratedWideTile(
                title = "Genel",
                subtitle = "Kapaklar, bildirimler ve araçlar",
                kind = KizakuIllustrationKind.GENERAL_NAV_PILL,
                isLight = isLight,
                highlighted = true
            ) { onNavigate(MusicSettingsPage.GENERAL) }
        }
        item {
            TwoColRow(
                left = { MusicIllustratedTile("Storage", formatBytes(cacheBytes), KizakuIllustrationKind.STORAGE_SEAL, isLight, Modifier.weight(1f)) { onNavigate(MusicSettingsPage.STORAGE) } },
                right = { MusicIllustratedTile("Backup", if (settings.backupAutomatic) "Auto on" else "Manual", KizakuIllustrationKind.BACKUP_SEAL, isLight, Modifier.weight(1f)) { onNavigate(MusicSettingsPage.BACKUP) } }
            )
        }
        item {
            TwoColRow(
                left = { MusicIllustratedTile("Accounts", "Connected", KizakuIllustrationKind.ACCOUNTS_BADGES, isLight, Modifier.weight(1f)) { onNavigate(MusicSettingsPage.STATS) } },
                right = { MusicIllustratedTile("About", "Version $appVersionName", KizakuIllustrationKind.ABOUT_SEAL, isLight, Modifier.weight(1f)) { onNavigate(MusicSettingsPage.ABOUT) } }
            )
        }
    }
}

/**
 * Mornye "Changed most often" Settings Search Screen matching Screenshot_20261229_070245.
 */
@Composable
private fun MornyeMusicSettingsSearchPage(
    settings: MusicSettingsState,
    onUpdateSettings: ((MusicSettingsState) -> MusicSettingsState) -> Unit,
    onClearAllCache: () -> Unit,
    onNavigate: (MusicSettingsPage) -> Unit,
    onBack: () -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    var query by rememberSaveable { mutableStateOf("") }
    val allEntries = remember {
        listOf(
            Triple("Appearance", "Theme, dark mode, AMOLED, motion", MusicSettingsPage.APPEARANCE),
            Triple("Layout", "UI scale, hide status bar, grid/list", MusicSettingsPage.LAYOUT),
            Triple("Player", "Full screen, cover fade, animated art", MusicSettingsPage.PLAYER),
            Triple("Playback", "Gapless, AutoMix, haptics, mute pause", MusicSettingsPage.PLAYBACK),
            Triple("Equalizer", "5–31 bands, parametric, preamp & presets", MusicSettingsPage.EQUALIZER),
            Triple("Lyrics", "Text size, keep screen on, timing offset", MusicSettingsPage.LYRICS),
            Triple("Podcasts & books", "Radio tab, new episode checks", MusicSettingsPage.PODCASTS_BOOKS),
            Triple("Devices", "DLNA / Share / casting", MusicSettingsPage.DEVICES),
            Triple("Downloads & Files", "Offline songs & naming", MusicSettingsPage.DOWNLOADS_FILES),
            Triple("Extensions", "Mornye registry & music providers", MusicSettingsPage.EXTENSIONS),
            Triple("General", "Cover shapes, notifications, widgets", MusicSettingsPage.GENERAL),
            Triple("Storage", "Inspect & clear caches", MusicSettingsPage.STORAGE),
            Triple("Backup", "Auto backup, history & extensions", MusicSettingsPage.BACKUP),
            Triple("Statistics", "7d / 30d / 365d listening charts", MusicSettingsPage.STATS),
            Triple("About", "Version & open-source licenses", MusicSettingsPage.ABOUT)
        )
    }
    val matches = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) emptyList() else allEntries.filter {
            it.first.lowercase().contains(q) || it.second.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(tokens.background).statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(tokens.surface)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = tokens.textPrimary)
                }
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Outlined.Search, null, tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Ayarlarda ara", color = tokens.textMuted, fontSize = 15.sp)
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(color = tokens.textPrimary, fontSize = 15.sp),
                        cursorBrush = SolidColor(tokens.accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                IconButton(onClick = { if (query.isEmpty()) onBack() else query = "" }, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Rounded.Close, "Clear", tint = tokens.textSecondary)
                }
            }
        }
        if (query.isNotBlank()) {
            items(matches) { (title, sub, dest) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(tokens.surfaceCard)
                        .clickable { onNavigate(dest) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                        Text(sub, fontSize = 12.sp, color = tokens.textSecondary)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = tokens.textMuted)
                }
            }
        } else {
            item {
                Text("En sık değiştirilenler", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
            }
            item {
                Text("Görünüm • Tema  ›", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.accent, modifier = Modifier.clickable { onNavigate(MusicSettingsPage.APPEARANCE) })
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(tokens.surface).padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        Triple(MusicThemeMode.SYSTEM, "System", Icons.Rounded.WbAuto),
                        Triple(MusicThemeMode.LIGHT, "Light", Icons.Outlined.LightMode),
                        Triple(MusicThemeMode.DARK, "Dark", Icons.Outlined.DarkMode)
                    ).forEach { (mode, label, ic) ->
                        val active = settings.themeMode == mode
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(if (active) tokens.accent else Color.Transparent)
                                .clickable { onUpdateSettings { it.copy(themeMode = mode) } }
                                .padding(vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(ic, null, tint = if (active) tokens.onAccent else tokens.textSecondary, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (active) tokens.onAccent else tokens.textPrimary)
                        }
                    }
                }
            }
            item {
                Text("Ses  ›", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.accent, modifier = Modifier.clickable { onNavigate(MusicSettingsPage.EQUALIZER) })
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(tokens.surfaceCard)
                        .clickable { onNavigate(MusicSettingsPage.EQUALIZER) }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.GraphicEq, null, tint = tokens.accent)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Ekolayzer", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                            Text("Beta", fontSize = 11.sp, color = tokens.accent, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(tokens.accentSoft).padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                        Text("5–31 bands or parametric filters, preamp and dynamics", fontSize = 12.sp, color = tokens.textSecondary)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = tokens.textMuted)
                }
            }
            item {
                Text("İndirmeler  ›", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.accent)
                Spacer(Modifier.height(6.dp))
                Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(tokens.surfaceCard).padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Tune, null, tint = tokens.accent)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("İndirme geçmişini kaydet", fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
                            Text("Tamamlanan indirmeleri Kitaplıkta tut", fontSize = 12.sp, color = tokens.textSecondary)
                        }
                        Switch(
                            checked = settings.saveDownloadHistory,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(saveDownloadHistory = v) } }
                        )
                    }
                }
            }
            item {
                Text("Şarkı sözü • Okuma  ›", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.accent, modifier = Modifier.clickable { onNavigate(MusicSettingsPage.LYRICS) })
                Spacer(Modifier.height(6.dp))
                Box(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(tokens.surfaceCard).padding(16.dp)) {
                    MornyeDottedSlider(
                        label = "Lyrics text size",
                        value = settings.lyricsTextSizePercent.toFloat(),
                        range = 75f..160f,
                        valueText = "${settings.lyricsTextSizePercent}%",
                        onChange = { v -> onUpdateSettings { it.copy(lyricsTextSizePercent = v.toInt()) } }
                    )
                }
            }
            item {
                Text("Depolama  ›", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.accent, modifier = Modifier.clickable { onNavigate(MusicSettingsPage.STORAGE) })
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(tokens.surfaceCard)
                        .clickable(onClick = onClearAllCache)
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.DeleteOutline, null, tint = tokens.accent)
                    Spacer(Modifier.width(12.dp))
                    Text("Tüm önbelleği temizle", fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, modifier = Modifier.weight(1f))
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = tokens.textMuted)
                }
            }
        }
    }
}

@Composable
private fun MornyeDottedSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    val frac = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
            Text(valueText, fontSize = 12.sp, color = tokens.accent, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(tokens.accentSoft).padding(horizontal = 10.dp, vertical = 3.dp))
        }
        Box(modifier = Modifier.fillMaxWidth().height(34.dp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxWidth().height(26.dp)) {
                val trackH = 12.dp.toPx()
                val cy = size.height / 2f
                drawRoundRect(
                    color = tokens.surface,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = androidx.compose.ui.geometry.Size(size.width, trackH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH / 2f, trackH / 2f)
                )
                drawRoundRect(
                    color = tokens.accent,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = androidx.compose.ui.geometry.Size(size.width * frac, trackH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH / 2f, trackH / 2f)
                )
                val dots = 10
                for (i in 1 until dots) {
                    val dx = size.width * i / dots
                    drawCircle(
                        color = if (i / dots.toFloat() <= frac) tokens.onAccent.copy(0.8f) else tokens.textMuted.copy(0.6f),
                        radius = 2.dp.toPx(),
                        center = Offset(dx, cy)
                    )
                }
            }
            Slider(
                value = value.coerceIn(range.start, range.endInclusive),
                onValueChange = onChange,
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = tokens.accent,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent
                )
            )
        }
    }
}

@Composable
private fun MusicIllustratedTile(
    title: String,
    subtitle: String,
    kind: KizakuIllustrationKind,
    isLight: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    Box(
        modifier = modifier
            .height(148.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(tokens.surfaceCard)
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        KizakuMintIllustration(
            kind = kind,
            isLight = isLight,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(84.dp)
        )
        Column(modifier = Modifier.align(Alignment.BottomStart)) {
            Text(title, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontSize = 11.5.sp, color = tokens.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MusicIllustratedWideTile(
    title: String,
    subtitle: String,
    kind: KizakuIllustrationKind,
    isLight: Boolean,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(104.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(if (highlighted) tokens.accentSoft else tokens.surfaceCard)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
            Text(subtitle, fontSize = 12.5.sp, color = tokens.textSecondary)
        }
        KizakuMintIllustration(
            kind = kind,
            isLight = isLight,
            modifier = Modifier.width(138.dp).height(64.dp)
        )
    }
}

// --- Subpages (all wired live to MusicSettingsState) ---

@Composable
private fun MusicAppearanceSubPage(settings: MusicSettingsState, onUpdate: ((MusicSettingsState) -> MusicSettingsState) -> Unit, onBack: () -> Unit) {
    SubPageScaffold("Appearance", onBack) {
        SubCard {
            ChipSelector("App style", MusicAppThemeStyle.entries.map { it.label }, settings.appStyle.ordinal) { idx ->
                onUpdate { it.copy(appStyle = MusicAppThemeStyle.entries[idx]) }
            }
            ChipSelector("Theme", MusicThemeMode.entries.map { it.label }, settings.themeMode.ordinal) { idx ->
                onUpdate { it.copy(themeMode = MusicThemeMode.entries[idx]) }
            }
            SubToggle("Softer background", "Use calm pastel sage canvas", settings.softerBackground) { v -> onUpdate { it.copy(softerBackground = v) } }
            SubToggle("AMOLED dark", "Pure black surfaces in dark mode", settings.amoledDark) { v -> onUpdate { it.copy(amoledDark = v) } }
            SubToggle("Dynamic color", "Adapt accent tints to active cover", settings.dynamicColor) { v -> onUpdate { it.copy(dynamicColor = v) } }
            SubSlider("Glass clarity", settings.glassClarity, 0.2f..1f, "${(settings.glassClarity * 100).toInt()}%") { v -> onUpdate { it.copy(glassClarity = v) } }
            SubSlider("Font size", settings.fontScale, 0.85f..1.25f, "${(settings.fontScale * 100).toInt()}%") { v -> onUpdate { it.copy(fontScale = v) } }
            SubToggle("Less motion", "Disable bouncy transitions & waves", settings.reducedMotion) { v -> onUpdate { it.copy(reducedMotion = v) } }
        }
    }
}

@Composable
private fun MusicLayoutSubPage(settings: MusicSettingsState, onUpdate: ((MusicSettingsState) -> MusicSettingsState) -> Unit, onBack: () -> Unit) {
    SubPageScaffold("Layout", onBack) {
        SubCard {
            SubSlider("UI Scale", settings.uiScale, 0.85f..1.18f, "${(settings.uiScale * 100).toInt()}%") { v -> onUpdate { it.copy(uiScale = v) } }
            SubToggle("Hide status bar", "Swipe down from top to peek", settings.hideStatusBar) { v -> onUpdate { it.copy(hideStatusBar = v) } }
            ChipSelector("Library view", listOf("List", "Grid"), if (settings.libraryGridView) 1 else 0) { idx ->
                onUpdate { it.copy(libraryGridView = idx == 1) }
            }
            SubToggle("Continue listening", "Show recent songs on Music Home", settings.continueListeningEnabled) { v -> onUpdate { it.copy(continueListeningEnabled = v) } }
            SubToggle("Recommended for you", "Show personalized discovery rows", settings.recommendationsEnabled) { v -> onUpdate { it.copy(recommendationsEnabled = v) } }
            SubToggle("Radio tab", "Show Radio inside bottom navigation", settings.radioTabEnabled) { v -> onUpdate { it.copy(radioTabEnabled = v) } }
        }
    }
}

@Composable
private fun MusicPlayerSubPage(settings: MusicSettingsState, onUpdate: ((MusicSettingsState) -> MusicSettingsState) -> Unit, onBack: () -> Unit) {
    SubPageScaffold("Player", onBack) {
        SubCard {
            ChipSelector("Cover layout", MusicCoverPresentation.entries.map { it.label }, settings.coverPresentation.ordinal) { idx ->
                onUpdate { it.copy(coverPresentation = MusicCoverPresentation.entries[idx]) }
            }
            SubToggle("Cover crossfade", "Smooth fade between track artwork", settings.coverFadeEnabled) { v -> onUpdate { it.copy(coverFadeEnabled = v) } }
            ChipSelector("Fade duration", MusicCoverFadeDuration.entries.map { it.label }, settings.coverFadeDuration.ordinal) { idx ->
                onUpdate { it.copy(coverFadeDuration = MusicCoverFadeDuration.entries[idx]) }
            }
            SubToggle("Show whole cover", "Avoid cropping square artwork", settings.wholeCoverDisplay) { v -> onUpdate { it.copy(wholeCoverDisplay = v) } }
            SubToggle("Animated artwork", "Subtle motion on player backdrop", settings.animatedArtwork) { v -> onUpdate { it.copy(animatedArtwork = v) } }
            SubToggle("Lock screen controls", "Display transport controls on lock screen", settings.lockScreenControls) { v -> onUpdate { it.copy(lockScreenControls = v) } }
        }
    }
}

@Composable
private fun MusicPlaybackSubPage(settings: MusicSettingsState, onUpdate: ((MusicSettingsState) -> MusicSettingsState) -> Unit, onBack: () -> Unit) {
    SubPageScaffold("Playback", onBack) {
        SubCard {
            SubToggle("Gapless playback", "No silence between album tracks", settings.gaplessPlayback) { v -> onUpdate { it.copy(gaplessPlayback = v) } }
            SubToggle("AutoMix", "Blend end of tracks into next song", settings.autoMix) { v -> onUpdate { it.copy(autoMix = v) } }
            SubToggle("Autoplay from Library", "Keep playing similar songs", settings.autoplayFromLibrary) { v -> onUpdate { it.copy(autoplayFromLibrary = v) } }
            SubToggle("Music haptics", "Tactile feedback on controls", settings.musicHaptics) { v -> onUpdate { it.copy(musicHaptics = v) } }
            ChipSelector("Headphone autoplay", HeadphoneAutoPlayMode.entries.map { it.label }, settings.headphoneAutoPlay.ordinal) { idx ->
                onUpdate { it.copy(headphoneAutoPlay = HeadphoneAutoPlayMode.entries[idx]) }
            }
            SubToggle("Pause when muted", "Auto-pause when media volume hits 0", settings.pauseWhenMuted) { v -> onUpdate { it.copy(pauseWhenMuted = v) } }
        }
    }
}

@Composable
private fun MusicLyricsSubPage(settings: MusicSettingsState, onUpdate: ((MusicSettingsState) -> MusicSettingsState) -> Unit, onBack: () -> Unit) {
    SubPageScaffold("Lyrics", onBack) {
        SubCard {
            MornyeDottedSlider(
                label = "Lyrics text size",
                value = settings.lyricsTextSizePercent.toFloat(),
                range = 75f..160f,
                valueText = "${settings.lyricsTextSizePercent}%",
                onChange = { v -> onUpdate { it.copy(lyricsTextSizePercent = v.toInt()) } }
            )
            SubToggle("Keep screen on", "Stay awake while reading lyrics", settings.keepScreenOnForLyrics) { v -> onUpdate { it.copy(keepScreenOnForLyrics = v) } }
            SubSlider("Timing offset", settings.lyricsTimingOffsetMs.toFloat(), -2000f..2000f, "${settings.lyricsTimingOffsetMs} ms") { v -> onUpdate { it.copy(lyricsTimingOffsetMs = v.toInt()) } }
            SubToggle("Lyric line in player", "Preview active lyric under track title", settings.lyricLineInPlayer) { v -> onUpdate { it.copy(lyricLineInPlayer = v) } }
            SubToggle("Translation", "Show translated lyrics when available", settings.translationEnabled) { v -> onUpdate { it.copy(translationEnabled = v) } }
        }
    }
}

@Composable
private fun MusicPodcastsSubPage(settings: MusicSettingsState, onUpdate: ((MusicSettingsState) -> MusicSettingsState) -> Unit, onBack: () -> Unit) {
    SubPageScaffold("Podcasts & Radio", onBack) {
        SubCard {
            SubToggle("Enable Radio tab", "Live global streams via Radio Browser", settings.radioTabEnabled) { v -> onUpdate { it.copy(radioTabEnabled = v) } }
            SubToggle("Check new episodes", "Notify when followed shows update", settings.checkNewEpisodes) { v -> onUpdate { it.copy(checkNewEpisodes = v) } }
            SubToggle("Auto-download episodes", "Cache new episodes on Wi-Fi", settings.downloadNewEpisodes) { v -> onUpdate { it.copy(downloadNewEpisodes = v) } }
        }
    }
}

@Composable
private fun MusicDevicesSubPage(onBack: () -> Unit) {
    val tokens = LocalMusicMintTokens.current
    SubPageScaffold("Devices", onBack) {
        SubCard {
            Text("DLNA & Share Targets", fontWeight = FontWeight.Bold, color = tokens.textPrimary)
            Text("Connect to Bluetooth speakers, headphones, or Cast devices via Android's system output picker.", fontSize = 13.sp, color = tokens.textSecondary)
        }
    }
}

@Composable
private fun MusicFilesSubPage(onBack: () -> Unit) {
    val tokens = LocalMusicMintTokens.current
    SubPageScaffold("Downloads & Files", onBack) {
        SubCard {
            Text("Çevrimdışı Müzik Depolama", fontWeight = FontWeight.Bold, color = tokens.textPrimary)
            Text("Downloaded tracks are stored securely inside DreamTV's app media folder with filename pattern Track - Artist.", fontSize = 13.sp, color = tokens.textSecondary)
        }
    }
}

@Composable
private fun MusicGeneralSubPage(settings: MusicSettingsState, onUpdate: ((MusicSettingsState) -> MusicSettingsState) -> Unit, onBack: () -> Unit) {
    SubPageScaffold("General", onBack) {
        SubCard {
            ChipSelector("Cover shape", MusicCoverShape.entries.map { it.label }, settings.coverShape.ordinal) { idx ->
                onUpdate { it.copy(coverShape = MusicCoverShape.entries[idx]) }
            }
            SubToggle("Save download history", "Keep completed downloads in Library", settings.saveDownloadHistory) { v -> onUpdate { it.copy(saveDownloadHistory = v) } }
            SubToggle("Cover progress colors", "Tint mini-player progress bar to artwork", settings.coverProgressColors) { v -> onUpdate { it.copy(coverProgressColors = v) } }
            SubToggle("Covers in notifications", "Display album art in system media shade", settings.coversInNotifications) { v -> onUpdate { it.copy(coversInNotifications = v) } }
            ChipSelector("Download counter", MusicDownloadCountMode.entries.map { it.label }, settings.downloadCountMode.ordinal) { idx ->
                onUpdate { it.copy(downloadCountMode = MusicDownloadCountMode.entries[idx]) }
            }
        }
    }
}

@Composable
private fun MusicStorageSubPage(cacheBytes: Long, coverCacheBytes: Long, onClearAll: () -> Unit, onClearCovers: () -> Unit, onBack: () -> Unit) {
    val tokens = LocalMusicMintTokens.current
    SubPageScaffold("Storage", onBack) {
        SubCard {
            Text("Toplam önbellek: ${formatBytes(cacheBytes)}", fontWeight = FontWeight.Bold, color = tokens.textPrimary)
            Text("Kapak görselleri: ${formatBytes(coverCacheBytes)}", fontSize = 13.sp, color = tokens.textSecondary)
            Button(onClick = onClearCovers, colors = ButtonDefaults.buttonColors(containerColor = tokens.surface)) {
                Text("Kapak önbelleğini temizle", color = tokens.textPrimary)
            }
            Button(onClick = onClearAll, colors = ButtonDefaults.buttonColors(containerColor = tokens.accent)) {
                Icon(Icons.Outlined.DeleteOutline, null, tint = tokens.onAccent)
                Spacer(Modifier.width(6.dp))
                Text("Tüm önbelleği temizle", color = tokens.onAccent)
            }
        }
    }
}

@Composable
private fun MusicBackupSubPage(settings: MusicSettingsState, onUpdate: ((MusicSettingsState) -> MusicSettingsState) -> Unit, onBack: () -> Unit) {
    SubPageScaffold("Backup", onBack) {
        SubCard {
            SubToggle("Include listening history", "Export play counts & recent tracks", settings.backupIncludeHistory) { v -> onUpdate { it.copy(backupIncludeHistory = v) } }
            SubToggle("Include extensions", "Save tracked Mornye & music repo list", settings.backupIncludeExtensions) { v -> onUpdate { it.copy(backupIncludeExtensions = v) } }
            SubToggle("Automatic backup", "Keep latest snapshot updated locally", settings.backupAutomatic) { v -> onUpdate { it.copy(backupAutomatic = v) } }
        }
    }
}

@Composable
private fun MusicStatsSubPage(
    s7: MusicListeningStatsSummary,
    s30: MusicListeningStatsSummary,
    s365: MusicListeningStatsSummary,
    onClearHistory: () -> Unit,
    onBack: () -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    var rangeIdx by rememberSaveable { mutableIntStateOf(0) }
    val active = when (rangeIdx) {
        0 -> s7
        1 -> s30
        else -> s365
    }
    SubPageScaffold("Listening statistics", onBack) {
        ChipSelector("Range", listOf("7 days", "30 days", "365 days"), rangeIdx) { rangeIdx = it }
        SubCard {
            Text("${active.totalSeconds / 60} dakika dinlendi", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
            Text("${active.buckets.size} chart periods • ${active.recentRecords.map { it.trackId }.distinct().size} unique tracks", fontSize = 13.sp, color = tokens.textSecondary)
            Button(onClick = onClearHistory, colors = ButtonDefaults.buttonColors(containerColor = tokens.surface)) {
                Text("Dinleme geçmişini temizle", color = tokens.textPrimary)
            }
        }
    }
}

@Composable
private fun MusicAboutSubPage(appVersionName: String, onBack: () -> Unit) {
    val tokens = LocalMusicMintTokens.current
    SubPageScaffold("About KizaKu Music", onBack) {
        SubCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Info, null, tint = tokens.accent)
                Text("Sürüm $appVersionName", fontWeight = FontWeight.Bold, color = tokens.textPrimary)
            }
            Text("Powered by live JioSaavn, YouTube Music, Radio Browser, LRCLIB synced lyrics, Android AudioFX EQ, and Mornye extension registry sync.", fontSize = 13.sp, color = tokens.textSecondary)
        }
    }
}

@Composable
private fun SubPageScaffold(title: String, onBack: () -> Unit, content: @Composable () -> Unit) {
    val tokens = LocalMusicMintTokens.current
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(tokens.background).statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            IconButton(onClick = onBack, modifier = Modifier.size(44.dp).clip(CircleShape).background(tokens.surface)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = tokens.textPrimary)
            }
            Spacer(Modifier.height(8.dp))
            Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
        }
    }
}

@Composable
private fun SubCard(content: @Composable () -> Unit) {
    val tokens = LocalMusicMintTokens.current
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(tokens.surfaceCard).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) { content() }
}

@Composable
private fun SubToggle(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val tokens = LocalMusicMintTokens.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
            Text(subtitle, fontSize = 12.sp, color = tokens.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SubSlider(title: String, value: Float, range: ClosedFloatingPointRange<Float>, readout: String, onChange: (Float) -> Unit) {
    val tokens = LocalMusicMintTokens.current
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
            Text(readout, fontSize = 12.sp, color = tokens.accent, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(tokens.accentSoft).padding(horizontal = 8.dp, vertical = 2.dp))
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent, inactiveTrackColor = tokens.divider)
        )
    }
}

@Composable
private fun ChipSelector(label: String, options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit) {
    val tokens = LocalMusicMintTokens.current
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEachIndexed { idx, opt ->
                val active = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (active) tokens.accent else tokens.surface)
                        .clickable { onSelect(idx) }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(opt, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (active) tokens.onAccent else tokens.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun TwoColRow(
    left: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
    right: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        left()
        right()
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format("%.1f MB", mb)
}
