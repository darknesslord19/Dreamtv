// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.kestrel.domain.model.AppAppearanceSettings
import com.kestrel.domain.model.AppThemeMode

/**
 * Syncs Android status bar icon polarity to match the live Settings light/dark surface.
 */
@Composable
internal fun KizakuSettingsStatusBarPolarity(isLight: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, isLight) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prev = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = isLight
        onDispose {
            if (controller != null && prev != null) {
                controller.isAppearanceLightStatusBars = prev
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
internal fun KizakuSettingsDashboardEntry(
    appearance: AppAppearanceSettings,
    onToggleThemeMode: (AppThemeMode) -> Unit,
    onOpenSearch: () -> Unit,
    onBack: () -> Unit,
    onNavigate: (AuraSettingsRoute) -> Unit
) {
    val studio = LocalKizakuStudioLauncher.current
    val nextMode = if (appearance.themeMode == AppThemeMode.BLACK || appearance.themeMode == AppThemeMode.PURPLE) {
        AppThemeMode.WHITE
    } else {
        AppThemeMode.BLACK
    }

    KizakuNativeSettingsDashboard(
        appearance = appearance,
        onToggleThemeDarkLight = { onToggleThemeMode(nextMode) },
        onOpenTheme = { onNavigate(AuraSettingsRoute.THEME) },
        onOpenAppearance = { onNavigate(AuraSettingsRoute.APPEARANCE) },
        onOpenHomeLayout = { onNavigate(AuraSettingsRoute.HOME_LAYOUT) },
        onOpenPlaybackAndPlayer = { onNavigate(AuraSettingsRoute.PLAYBACK) },
        onOpenMusicEqualizer = { onNavigate(AuraSettingsRoute.MUSIC_EQUALIZER) },
        onOpenAiCurator = { onNavigate(AuraSettingsRoute.AI_CURATOR) },
        onOpenIntegrations = { onNavigate(AuraSettingsRoute.INTEGRATIONS_AUTH) },
        onOpenDebridAndCloud = studio.openStudio,
        onOpenWweHub = studio.openWrestling,
        onOpenLiveHotfix = {},
        onOpenExtensionsAndRepos = { onNavigate(AuraSettingsRoute.EXTENSIONS_HUB) },
        onOpenContentAndCatalog = { onNavigate(AuraSettingsRoute.CONTENT_CATALOG) },
        onOpenDownloads = { onNavigate(AuraSettingsRoute.DOWNLOADS) },
        onOpenNetShield = { onNavigate(AuraSettingsRoute.NET_SHIELD) },
        onOpenCommunity = { onNavigate(AuraSettingsRoute.KIZAKU_COMMUNITY) },
        onOpenUpdatesAndCommits = { onNavigate(AuraSettingsRoute.UPDATES) },
        onOpenSystem = { onNavigate(AuraSettingsRoute.SYSTEM) },
        onOpenBackupAndRestore = { onNavigate(AuraSettingsRoute.BACKUP) },
        onOpenLicense = { onNavigate(AuraSettingsRoute.LICENSE) },
        onOpenAbout = { onNavigate(AuraSettingsRoute.ABOUT) },
        onOpenSearch = onOpenSearch,
        onBack = onBack
    )
}

@Composable
internal fun KizakuAppearanceGridEntry(
    appearance: AppAppearanceSettings,
    onToggleThemeMode: (AppThemeMode) -> Unit,
    onOpenSearch: () -> Unit,
    onBack: () -> Unit,
    onNavigate: (AuraSettingsRoute) -> Unit
) {
    val nextMode = if (appearance.themeMode == AppThemeMode.BLACK || appearance.themeMode == AppThemeMode.PURPLE) {
        AppThemeMode.WHITE
    } else {
        AppThemeMode.BLACK
    }

    KizakuNativeAppearanceGrid(
        appearance = appearance,
        onToggleDarkMode = { onToggleThemeMode(nextMode) },
        onOpenThemeColors = { onNavigate(AuraSettingsRoute.THEME) },
        onOpenAppUiStyle = { onNavigate(AuraSettingsRoute.APP_UI_STYLE) },
        onOpenNavBar = { onNavigate(AuraSettingsRoute.NAV_BAR) },
        onOpenCustomLogo = { onNavigate(AuraSettingsRoute.APP_LOGO) },
        onOpenLayoutMode = { onNavigate(AuraSettingsRoute.LAYOUT) },
        onOpenGlassMotion = { onNavigate(AuraSettingsRoute.FROSTED_BLUR) },
        onOpenChromaSky = { onNavigate(AuraSettingsRoute.CHROMA_SKY) },
        onOpenDockForge = { onNavigate(AuraSettingsRoute.DOCK_FORGE) },
        onOpenPosterFrameTuner = { onNavigate(AuraSettingsRoute.POSTER_FRAME_TUNER) },
        onOpenDetailStageDesigner = { onNavigate(AuraSettingsRoute.DETAIL_STAGE_DESIGNER) },
        onOpenPlayerLook = { onNavigate(AuraSettingsRoute.PLAYER_LOOK) },
        onOpenSubtitles = { onNavigate(AuraSettingsRoute.SUBTITLES) },
        onOpenLanguage = { onNavigate(AuraSettingsRoute.LANGUAGE) },
        onOpenSearch = onOpenSearch,
        onBack = onBack
    )
}
