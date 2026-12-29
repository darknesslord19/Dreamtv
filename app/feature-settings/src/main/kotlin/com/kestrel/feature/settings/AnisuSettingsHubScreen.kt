// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.settings

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import com.kestrel.core.designsystem.KizakuIllustrationKind
import com.kestrel.core.designsystem.KestrelTheme
import com.kestrel.core.diag.KestrelCrashAndLogcatManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.rounded.Widgets
import com.kestrel.domain.model.PluginMetadata
import com.kestrel.domain.model.ProviderSettingsUiTarget
import com.kestrel.domain.model.RepoType
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SettingsApplications
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import com.kestrel.core.designsystem.KestrelDeleteConfirmDialog
import com.kestrel.core.designsystem.KestrelImageLoading
import com.kestrel.core.designsystem.AnisuFrostedCard
import com.kestrel.core.designsystem.AnisuFrostedTopBar
import com.kestrel.pluginhost.kizaku.KizakuReposContent
import com.kestrel.core.designsystem.AtelierBackdropLayer
import com.kestrel.core.designsystem.AuraToggleSwitch
import com.kestrel.core.designsystem.WithoutPlatformOverscroll
import com.kestrel.core.designsystem.accentBrush
import com.kestrel.core.designsystem.onPrimaryColor
import com.kestrel.core.designsystem.primaryColor
import com.kestrel.core.designsystem.rememberKestrelFling
import com.kestrel.core.download.HighSpeedDownloadManager
import com.kestrel.core.preferences.KestrelAtelierStore
import com.kestrel.core.preferences.KestrelPlayerPipRuntime
import com.kestrel.core.preferences.InternalPlayerEngine
import com.kestrel.core.preferences.InternalPlayerEngineStore
import com.kestrel.core.preferences.KestrelStudioConfigStore
import com.kestrel.core.preferences.KestrelSystemDeckStore
import com.kestrel.core.preferences.SubtitlePrefsStore
import com.kestrel.domain.model.AnisuColorSwatch
import com.kestrel.domain.model.AnisuNavBarSettings
import com.kestrel.domain.model.AnisuSubtitleAppearance
import com.kestrel.domain.model.AnisuUiRedesignSettings
import com.kestrel.domain.model.CatalogRow
import com.kestrel.feature.settings.atelier.CanvasDockWorkbenchPage
import com.kestrel.feature.settings.atelier.ChromaBackdropAtelierPage
import com.kestrel.feature.settings.atelier.CinemaDeckAtelierPage
import com.kestrel.feature.settings.atelier.GuildHallAtelierPage
import com.kestrel.feature.settings.atelier.PosterShowcaseTunerPage
import com.kestrel.feature.settings.atelier.RelayGatewayAtelierPage
import com.kestrel.feature.settings.atelier.SnapshotArchiveAtelierPage
import com.kestrel.feature.settings.atelier.TitleStageStudioPage
import com.kestrel.feature.settings.atelier.TransferVaultAtelierPage
import com.kestrel.domain.model.AppDeviceMode
import com.kestrel.domain.model.AppThemeMode
import com.kestrel.domain.model.AppUpdatesOverview
import com.kestrel.domain.model.BackgroundAnimationStyle
import com.kestrel.domain.model.DefaultPlaybackQuality
import com.kestrel.domain.model.DetailPageStyle
import com.kestrel.domain.model.ExtensionRepoDesignStyle
import com.kestrel.domain.model.FrostedBlurSettings
import com.kestrel.domain.model.NavBarShapePreset
import com.kestrel.domain.model.NavBarStyleMode
import com.kestrel.domain.model.PhoneHeaderStyle
import com.kestrel.domain.model.PlaybackStartMode
import com.kestrel.domain.model.PlayerIconSlot
import com.kestrel.domain.model.PlayerOrientationMode
import com.kestrel.domain.model.PlayerSeekBarStyle
import com.kestrel.domain.model.PreferredAudioLanguage
import com.kestrel.domain.model.TitleLanguagePreference
import com.kestrel.domain.model.TvAppFont
import com.kestrel.domain.model.TvAppLanguage
import com.kestrel.domain.model.TvDecoderPriority
import com.kestrel.domain.model.UiLayoutMode
import com.kestrel.domain.model.UserProfile
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

enum class AuraSettingsRoute {
    ROOT,
    INTEGRATIONS_AUTH,
    AI_CURATOR,
    APPEARANCE,
    APP_UI_STYLE,
    THEME,
    NAV_BAR,
    FROSTED_BLUR,
    LAYOUT,
    UI_EDITOR_STUDIO,
    APP_LOGO,
    CHROMA_SKY,
    DOCK_FORGE,
    POSTER_FRAME_TUNER,
    DETAIL_STAGE_DESIGNER,
    SUBTITLES,
    PLAYER_LOOK,
    LANGUAGE,
    HOME_LAYOUT,
    PLAYBACK,
    CINEMA_CONSOLE,
    READING_STUDIO,
    PLAYER_CUSTOMIZER,
    PLAYBACK_HUD_STUDIO,
    ICON_CREATOR,
    SERVER_SEARCH,
    WATCH_PARTY,
    EXTENSIONS_HUB,
    REPO_INSTALLS,
    REPO_DETAIL,
    PLUGIN_DOWNLOAD,
    BROWSE_REPOSITORY,
    STREMIO_ADDONS,
    MANGA_NOVEL_HUB,
    MANGA_NOVEL_DOWNLOAD,
    UNIVERSAL_SCRAPER,
    HOME_SERVERS,
    KESTREL_PLUG,
    KIZAKU_REPOS,
    DOWNLOADS,
    NET_SHIELD,
    KIZAKU_COMMUNITY,
    UPDATES,
    SYSTEM,
    BACKUP,
    LICENSE,
    CONTENT_CATALOG,
    MUSIC_EQUALIZER,
    ABOUT
}

/**
 * Unified Aura Glass Settings Hub hosting EVERY Kestrel setting, extension manager, player customizer,
 * gallery custom app logo picker, emoji background effect, and live GitHub commits/changelog/downloads
 * dashboard — completely inside Aura Glass with proper BackHandler navigation (never falls back to
 * the legacy Settings screen or legacy bottom navigation bar).
 */
@Composable
fun AnisuSettingsHubScreen(
    settings: AnisuUiRedesignSettings,
    currentUiLayoutMode: UiLayoutMode,
    connectedAccountSummary: String?,
    appVersionName: String,
    onUpdateSettings: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit,
    onSelectUiLayoutMode: (UiLayoutMode) -> Unit,
    onOpenIntegrations: () -> Unit,
    onOpenExtensions: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onClearDetailsCache: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialRoute: AuraSettingsRoute = AuraSettingsRoute.ROOT,
    updatesOverview: AppUpdatesOverview? = null,
    isLoadingUpdatesOverview: Boolean = false,
    onRefreshUpdatesOverview: () -> Unit = {},
    activeProfile: UserProfile = UserProfile(id = "guest", name = "Misafir", subtitle = "Yerel hesap"),
    onOpenSearchForPick: (String) -> Unit = {},
    settingsViewModel: SettingsViewModel? = null,
    mangaViewModel: MangaSourceViewModel? = null,
    catalogRows: List<CatalogRow> = emptyList(),
    activeProviderName: String? = null,
    downloadManager: HighSpeedDownloadManager? = null,
    animeCount: Int = 0,
    mangaCount: Int = 0,
    novelCount: Int = 0
) {
    var page by remember(initialRoute) { mutableStateOf(initialRoute) }
    var searchOpen by remember { mutableStateOf(false) }
    var studioTargetSlot by remember { mutableStateOf(PlayerIconSlot.PLAY) }
    val ctx = LocalContext.current
    var recentSettingKeys by remember { mutableStateOf(ModernRecentSettingsStore.load(ctx)) }

    val modernSearchCatalog = remember {
        listOf(
            ModernSettingsSearchItem("theme", "Tema ve renkler", "Görünüm", "theme dark light accent color swatch amoled", AuraSettingsRoute.THEME),
            ModernSettingsSearchItem("appearance", "Görünüm", "Ayarlar", "appearance style theme nav bar blur logo", AuraSettingsRoute.APPEARANCE),
            ModernSettingsSearchItem("app_ui_style", "Uygulama Arayüz Stili", "Görünüm", "details landscape portrait player style", AuraSettingsRoute.APP_UI_STYLE),
            ModernSettingsSearchItem("nav_bar", "Gezinme çubuğu", "Görünüm", "dock nav bar opacity blur auto hide", AuraSettingsRoute.NAV_BAR),
            ModernSettingsSearchItem("frosted_blur", "Buzlu bulanıklık", "Görünüm", "glass intensity sheen rim", AuraSettingsRoute.FROSTED_BLUR),
            ModernSettingsSearchItem("layout", "Yerleşim ve mod", "Görünüm", "layout device mode hero height ui studio", AuraSettingsRoute.LAYOUT),
            ModernSettingsSearchItem("app_logo", "Özel uygulama logosu", "Görünüm", "icon logo launcher gallery", AuraSettingsRoute.APP_LOGO),
            ModernSettingsSearchItem("chroma_sky", "Renk ve Gökyüzü Stüdyosu", "Görünüm", "backdrop sky dusk oled ambience", AuraSettingsRoute.CHROMA_SKY),
            ModernSettingsSearchItem("dock_forge", "Dock ve Arayüz Atölyesi", "Görünüm", "tabs iptv music extensions dock", AuraSettingsRoute.DOCK_FORGE),
            ModernSettingsSearchItem("poster_tuner", "Afiş Çerçevesi Ayarı", "Görünüm", "poster card scale aspect ratio ratings", AuraSettingsRoute.POSTER_FRAME_TUNER),
            ModernSettingsSearchItem("detail_stage", "Ayrıntı Sahnesi Tasarımcısı", "Görünüm", "details screen section order tabs", AuraSettingsRoute.DETAIL_STAGE_DESIGNER),
            ModernSettingsSearchItem("subtitles", "Altyazılar", "Görünüm", "captions text size color background", AuraSettingsRoute.SUBTITLES),
            ModernSettingsSearchItem("player_look", "Oynatıcı Görünümü", "Görünüm", "seekbar skip duration orientation", AuraSettingsRoute.PLAYER_LOOK),
            ModernSettingsSearchItem("language", "Language", "Görünüm", "locale title language english", AuraSettingsRoute.LANGUAGE),
            ModernSettingsSearchItem("home_layout", "Ana sayfa yerleşimi", "Ayarlar", "home rows order streaming bars", AuraSettingsRoute.HOME_LAYOUT),
            ModernSettingsSearchItem("playback", "Oynatma ve Oynatıcı", "Ayarlar", "sources quality audio gestures speed", AuraSettingsRoute.PLAYBACK),
            ModernSettingsSearchItem("server_search", "Sunucu Arama ve Zaman Aşımı", "Oynatma ve Oynatıcı", "multi server search all providers timeout", AuraSettingsRoute.SERVER_SEARCH),
            ModernSettingsSearchItem("cinema_console", "Sinema Konsolu", "Oynatma ve Oynatıcı", "gestures captions decoder hw sw", AuraSettingsRoute.CINEMA_CONSOLE),
            ModernSettingsSearchItem("reading_studio", "Okuma Stüdyosu", "Oynatma ve Oynatıcı", "manga novel flow touch grid tts", AuraSettingsRoute.READING_STUDIO),
            ModernSettingsSearchItem("player_customizer", "Simge Laboratuvarı ve Oynatıcı", "Oynatma ve Oynatıcı", "overlay buttons vector icons hud scale", AuraSettingsRoute.PLAYER_CUSTOMIZER),
            ModernSettingsSearchItem("hud_studio", "Oynatıcı Arayüz Stüdyosu", "Oynatma ve Oynatıcı", "hud presets json skins smart skip", AuraSettingsRoute.PLAYBACK_HUD_STUDIO),
            ModernSettingsSearchItem("watch_party", "Birlikte İzle", "Oynatma ve Oynatıcı", "friends sync room code chat", AuraSettingsRoute.WATCH_PARTY),
            ModernSettingsSearchItem("music_eq", "Müzik Ekolayzeri ve 8D Ses", "Ayarlar", "eq 10 band dolby dirac reverb", AuraSettingsRoute.MUSIC_EQUALIZER),
            ModernSettingsSearchItem("integrations", "Integrations & accounts", "Ayarlar", "anilist mal tmdb trakt simkl omdb login", AuraSettingsRoute.INTEGRATIONS_AUTH),
            ModernSettingsSearchItem("ai_curator", "Yapay Zekâ Küratörü", "Ayarlar", "smart picks discovery assistant gemini openai", AuraSettingsRoute.AI_CURATOR),
            ModernSettingsSearchItem("extensions", "Eklentiler ve Depolar", "Ayarlar", "repos stream plugins cloudstream nuvio stremio", AuraSettingsRoute.EXTENSIONS_HUB),
            ModernSettingsSearchItem("repo_installs", "Stream Repositories", "Eklentiler ve Depolar", "add repo install plugins cloudstream nuvio vega", AuraSettingsRoute.REPO_INSTALLS),
            ModernSettingsSearchItem("browse_repo", "Browse Repositories", "Eklentiler ve Depolar", "discover github find repo", AuraSettingsRoute.BROWSE_REPOSITORY),
            ModernSettingsSearchItem("stremio_addons", "Stremio Eklentileri", "Eklentiler ve Depolar", "stremio manifest addon", AuraSettingsRoute.STREMIO_ADDONS),
            ModernSettingsSearchItem("manga_novel_hub", "Manga ve Roman Depoları", "Eklentiler ve Depolar", "aniyomi mihon yuzono keiyoushi komikku suwatte aidoku legado", AuraSettingsRoute.MANGA_NOVEL_HUB),
            ModernSettingsSearchItem("scraper", "Evrensel Tarayıcı", "Eklentiler ve Depolar", "website custom source adblock", AuraSettingsRoute.UNIVERSAL_SCRAPER),
            ModernSettingsSearchItem("home_servers", "Ev Sunucuları", "Eklentiler ve Depolar", "jellyfin emby plex komga kavita webdav", AuraSettingsRoute.HOME_SERVERS),
            ModernSettingsSearchItem("kestrel_plug", "KestrelPlug Görsel Paketleri", "Eklentiler ve Depolar", "liquid glass packs", AuraSettingsRoute.KESTREL_PLUG),
            ModernSettingsSearchItem("content_catalog", "İçerik ve Katalog", "Ayarlar", "episode metadata unified library adult blocker", AuraSettingsRoute.CONTENT_CATALOG),
            ModernSettingsSearchItem("downloads", "İndirme", "Ayarlar", "parallel queues hls wifi guard", AuraSettingsRoute.DOWNLOADS),
            ModernSettingsSearchItem("net_shield", "Ağ Kalkanı", "Ayarlar", "doh dns proxy socks5 http user agent", AuraSettingsRoute.NET_SHIELD),
            ModernSettingsSearchItem("community", "Kizaku Community", "Ayarlar", "badges shop circle picks", AuraSettingsRoute.KIZAKU_COMMUNITY),
            ModernSettingsSearchItem("updates", "Güncellemeler ve Değişiklikler", "Ayarlar", "github commits changelog download", AuraSettingsRoute.UPDATES),
            ModernSettingsSearchItem("system", "Sistem", "Ayarlar", "logs diagnostics", AuraSettingsRoute.SYSTEM),
            ModernSettingsSearchItem("backup", "Yedekle ve Geri Yükle", "Ayarlar", "export import gist sync history", AuraSettingsRoute.BACKUP),
            ModernSettingsSearchItem("license", "Lisans ve atıf", "Ayarlar", "open source credits", AuraSettingsRoute.LICENSE),
            ModernSettingsSearchItem("about", "Hakkında", "Ayarlar", "version links info", AuraSettingsRoute.ABOUT)
        )
    }

    val openSearch: () -> Unit = { searchOpen = true }
    val navigateWithHistory: (AuraSettingsRoute) -> Unit = { dest ->
        val match = modernSearchCatalog.firstOrNull { it.destination == dest }
        if (match != null) {
            ModernRecentSettingsStore.record(ctx, match.key)
            recentSettingKeys = ModernRecentSettingsStore.load(ctx)
        }
        page = dest
    }

    val isLight = KestrelTheme.colors.isLightTheme
    val accent = if (isLight && settings.colorSwatch == AnisuColorSwatch.WHITE) {
        Color(0xFF0F172A)
    } else {
        settings.colorSwatch.primaryColor()
    }
    val onAccent = if (isLight && settings.colorSwatch == AnisuColorSwatch.WHITE) {
        Color.White
    } else {
        settings.colorSwatch.onPrimaryColor()
    }

    fun navigateUp() {
        page = when (page) {
            AuraSettingsRoute.ROOT -> {
                onBack()
                AuraSettingsRoute.ROOT
            }
            // Appearance children -> APPEARANCE
            AuraSettingsRoute.APP_UI_STYLE,
            AuraSettingsRoute.THEME,
            AuraSettingsRoute.NAV_BAR,
            AuraSettingsRoute.FROSTED_BLUR,
            AuraSettingsRoute.LAYOUT,
            AuraSettingsRoute.APP_LOGO,
            AuraSettingsRoute.CHROMA_SKY,
            AuraSettingsRoute.DOCK_FORGE,
            AuraSettingsRoute.POSTER_FRAME_TUNER,
            AuraSettingsRoute.DETAIL_STAGE_DESIGNER,
            AuraSettingsRoute.SUBTITLES,
            AuraSettingsRoute.PLAYER_LOOK,
            AuraSettingsRoute.LANGUAGE -> AuraSettingsRoute.APPEARANCE
            AuraSettingsRoute.UI_EDITOR_STUDIO -> AuraSettingsRoute.LAYOUT

            // Playback children -> PLAYBACK
            AuraSettingsRoute.CINEMA_CONSOLE,
            AuraSettingsRoute.READING_STUDIO,
            AuraSettingsRoute.PLAYER_CUSTOMIZER,
            AuraSettingsRoute.PLAYBACK_HUD_STUDIO,
            AuraSettingsRoute.SERVER_SEARCH,
            AuraSettingsRoute.WATCH_PARTY -> AuraSettingsRoute.PLAYBACK
            AuraSettingsRoute.ICON_CREATOR -> AuraSettingsRoute.PLAYER_CUSTOMIZER

            // Extensions children -> EXTENSIONS_HUB
            AuraSettingsRoute.REPO_INSTALLS,
            AuraSettingsRoute.BROWSE_REPOSITORY,
            AuraSettingsRoute.STREMIO_ADDONS,
            AuraSettingsRoute.MANGA_NOVEL_HUB,
            AuraSettingsRoute.UNIVERSAL_SCRAPER,
            AuraSettingsRoute.HOME_SERVERS,
            AuraSettingsRoute.KESTREL_PLUG,
            AuraSettingsRoute.KIZAKU_REPOS -> AuraSettingsRoute.EXTENSIONS_HUB
            AuraSettingsRoute.REPO_DETAIL,
            AuraSettingsRoute.PLUGIN_DOWNLOAD -> AuraSettingsRoute.REPO_INSTALLS
            AuraSettingsRoute.MANGA_NOVEL_DOWNLOAD -> AuraSettingsRoute.MANGA_NOVEL_HUB

            // Direct Root children -> ROOT
            else -> AuraSettingsRoute.ROOT
        }
    }

    // System hardware / gesture back ALWAYS stays inside Settings hierarchy!
    BackHandler(enabled = true) {
        if (searchOpen) {
            searchOpen = false
        } else {
            navigateUp()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ModernSettingsPalette.Background)
    ) {
        if (searchOpen) {
            ModernSettingsSearchScreen(
                items = modernSearchCatalog,
                recentKeys = recentSettingKeys,
                onBack = { searchOpen = false },
                onSelect = { item ->
                    ModernRecentSettingsStore.record(ctx, item.key)
                    recentSettingKeys = ModernRecentSettingsStore.load(ctx)
                    searchOpen = false
                    page = item.destination
                }
            )
        } else {
            if (page != AuraSettingsRoute.ROOT && page != AuraSettingsRoute.APPEARANCE) {
                AtelierBackdropLayer(settings = settings)
            }

        KizakuSettingsStatusBarPolarity(isLight = isLight)
        CompositionLocalProvider(
            LocalAuraDesignSettings provides settings,
            LocalKizakuSettingsIsLight provides isLight,
            com.kestrel.core.designsystem.LocalKestrelAuraSettings provides settings
        ) {
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    (fadeIn() + slideInHorizontally { it / 12 }) togetherWith
                        (fadeOut() + slideOutHorizontally { -it / 14 })
                },
                label = "aura_settings_page"
            ) { activePage ->
            when (activePage) {
                AuraSettingsRoute.ROOT -> WithSettingsVm(settingsViewModel) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    KizakuSettingsDashboardEntry(
                        appearance = settingsState.appAppearance,
                        onToggleThemeMode = vm::setAppThemeMode,
                        onOpenSearch = openSearch,
                        onBack = onBack,
                        onNavigate = navigateWithHistory
                    )
                }

                AuraSettingsRoute.CHROMA_SKY -> ChromaBackdropAtelierPage(
                    settings = settings,
                    onBack = ::navigateUp
                )

                AuraSettingsRoute.DOCK_FORGE -> CanvasDockWorkbenchPage(
                    settings = settings,
                    onOpenPosterShowcase = { page = AuraSettingsRoute.POSTER_FRAME_TUNER },
                    onOpenTitleStage = { page = AuraSettingsRoute.DETAIL_STAGE_DESIGNER },
                    onBack = ::navigateUp
                )

                AuraSettingsRoute.POSTER_FRAME_TUNER -> PosterShowcaseTunerPage(
                    settings = settings,
                    catalogRows = catalogRows,
                    activeProviderName = activeProviderName ?: "Etkin Kaynak",
                    onBack = ::navigateUp
                )

                AuraSettingsRoute.DETAIL_STAGE_DESIGNER -> TitleStageStudioPage(
                    settings = settings,
                    providerMedia = catalogRows.flatMap { it.items },
                    activeProviderName = activeProviderName ?: "Etkin Kaynak",
                    onBack = ::navigateUp
                )

                AuraSettingsRoute.PLAYBACK_HUD_STUDIO -> CinemaDeckAtelierPage(
                    settings = settings,
                    onBack = ::navigateUp
                )

                AuraSettingsRoute.DOWNLOADS -> TransferVaultAtelierPage(
                    settings = settings,
                    downloadManager = downloadManager,
                    onBack = ::navigateUp
                )

                AuraSettingsRoute.NET_SHIELD -> RelayGatewayAtelierPage(
                    settings = settings,
                    onBack = ::navigateUp
                )

                AuraSettingsRoute.KIZAKU_COMMUNITY -> GuildHallAtelierPage(
                    settings = settings,
                    catalogRows = catalogRows,
                    profileDisplayName = activeProfile.name,
                    profileAvatarUrl = activeProfile.avatarUrl,
                    onBack = ::navigateUp
                )

                AuraSettingsRoute.INTEGRATIONS_AUTH -> KestrelNextSettingsHost(
                    folder = KestrelNextSettingsFolder.INTEGRATIONS_AUTH,
                    isTv = false,
                    onBack = ::navigateUp,
                    onOpenSearchForPick = onOpenSearchForPick
                )

                AuraSettingsRoute.AI_CURATOR -> KestrelNextSettingsHost(
                    folder = KestrelNextSettingsFolder.AI_CURATOR,
                    isTv = false,
                    onBack = ::navigateUp,
                    onOpenSearchForPick = onOpenSearchForPick
                )

                AuraSettingsRoute.CONTENT_CATALOG -> ContentCatalogHostPage(
                    onBack = ::navigateUp
                )

                AuraSettingsRoute.MUSIC_EQUALIZER -> StudioEqualizerHostPage(
                    onBack = ::navigateUp
                )

                AuraSettingsRoute.APP_UI_STYLE -> AppUiStyleFolderPage(
                    onBack = ::navigateUp
                )

                AuraSettingsRoute.APPEARANCE -> WithSettingsVm(settingsViewModel) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    KizakuAppearanceGridEntry(
                        appearance = settingsState.appAppearance,
                        onToggleThemeMode = vm::setAppThemeMode,
                        onOpenSearch = openSearch,
                        onBack = ::navigateUp,
                        onNavigate = navigateWithHistory
                    )
                }

                AuraSettingsRoute.THEME -> WithSettingsVm(settingsViewModel) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    ThemeSettingsContent(
                        settings = settings,
                        appAppearance = settingsState.appAppearance,
                        accent = accent,
                        onAccent = onAccent,
                        onBack = ::navigateUp,
                        onUpdate = onUpdateSettings,
                        onSelectAppThemeMode = vm::setAppThemeMode,
                        onSelectAppFont = vm::setTvAppFont,
                        onToggleAmoledBlack = vm::setAmoledBlack,
                        onSetUiScale = vm::setAppUiScale,
                        onSelectExtensionRepoDesign = vm::setExtensionRepoDesign
                    )
                }

                AuraSettingsRoute.NAV_BAR -> WithSettingsVm(settingsViewModel) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    NavBarSettingsContent(
                        settings = settings,
                        customize = settingsState.appCustomize,
                        accent = accent,
                        onAccent = onAccent,
                        onBack = ::navigateUp,
                        onUpdate = onUpdateSettings,
                        onSelectNavBarStyle = vm::setNavBarStyle,
                        onToggleNavBarGlow = vm::setNavBarGlassGlow,
                        onSetBottomMarginDp = vm::setNavBottomMarginDp,
                        onSetNavBarScale = vm::setNavBarScale
                    )
                }

                AuraSettingsRoute.FROSTED_BLUR -> FrostedBlurSettingsContent(
                    settings = settings,
                    accent = accent,
                    onBack = ::navigateUp,
                    onUpdate = onUpdateSettings
                )

                AuraSettingsRoute.LAYOUT -> WithSettingsVm(settingsViewModel) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    LayoutSettingsContent(
                        settings = settings,
                        customize = settingsState.appCustomize,
                        currentUiLayoutMode = currentUiLayoutMode,
                        accent = accent,
                        onAccent = onAccent,
                        onBack = ::navigateUp,
                        onSelectUiLayoutMode = onSelectUiLayoutMode,
                        onUpdate = onUpdateSettings,
                        onSelectDetailStyle = vm::setDetailPageStyle,
                        onSelectDeviceMode = vm::setAppDeviceMode,
                        onSetHeroHeight = vm::setHeroHeightDp,
                        onToggleDynamicBg = vm::setDynamicBackground,
                        onToggleVerticalEpisodes = vm::setVerticalEpisodeList,
                        onSelectPhoneHeaderStyle = vm::setPhoneHeaderStyle,
                        onToggleShowPosterTitles = vm::setShowPosterTitles,
                        onToggleHikariPosterGlow = vm::setHikariPosterGlow,
                        onOpenUiEditorStudio = { page = AuraSettingsRoute.UI_EDITOR_STUDIO }
                    )
                }

                AuraSettingsRoute.UI_EDITOR_STUDIO -> WithSettingsVm(settingsViewModel) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    AppUiEditorStudioPage(
                        initialStudio = settingsState.appCustomize.studio,
                        onBack = ::navigateUp,
                        onApplyStudio = { studio ->
                            vm.saveAppUiStudioSettings(studio)
                            navigateUp()
                        },
                        onResetStudio = vm::resetAppUiStudioSettings
                    )
                }

                AuraSettingsRoute.APP_LOGO -> CustomAppLogoSettingsContent(
                    settings = settings,
                    accent = accent,
                    onAccent = onAccent,
                    onBack = ::navigateUp,
                    onUpdate = onUpdateSettings
                )

                AuraSettingsRoute.SUBTITLES -> WithSettingsVm(settingsViewModel) { vm ->
                    val playerCustomization by vm.playerCustomization.collectAsStateWithLifecycle()
                    SubtitlesSettingsContent(
                        settings = settings,
                        subtitlesOnByDefault = playerCustomization.subtitlesOnByDefault,
                        accent = accent,
                        onBack = ::navigateUp,
                        onUpdate = onUpdateSettings,
                        onToggleSubtitlesByDefault = vm::setSubtitlesOnByDefault
                    )
                }

                AuraSettingsRoute.PLAYER_LOOK -> PlayerAppearanceContent(
                    settings = settings,
                    accent = accent,
                    onAccent = onAccent,
                    onBack = ::navigateUp,
                    onUpdate = onUpdateSettings,
                    onOpenPlayerCustomizer = { page = AuraSettingsRoute.PLAYER_CUSTOMIZER }
                )

                AuraSettingsRoute.LANGUAGE -> WithSettingsVm(settingsViewModel) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    LanguageSettingsContent(
                        settings = settings,
                        appLanguage = settingsState.appAppearance.tvAppLanguage,
                        accent = accent,
                        onAccent = onAccent,
                        onBack = ::navigateUp,
                        onUpdate = onUpdateSettings,
                        onSelectAppLanguage = vm::setTvAppLanguage
                    )
                }

                AuraSettingsRoute.HOME_LAYOUT -> WithSettingsVm(settingsViewModel) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    HomeLayoutSettingsContent(
                        settings = settings,
                        customize = settingsState.appCustomize,
                        accent = accent,
                        onAccent = onAccent,
                        onBack = ::navigateUp,
                        onUpdate = onUpdateSettings,
                        onToggleStreamingServices = vm::setShowStreamingServices,
                        onToggleProviderButton = vm::setShowProviderButton,
                        onSelectPhoneHeaderStyle = vm::setPhoneHeaderStyle,
                        onToggleShowPosterTitles = vm::setShowPosterTitles,
                        onToggleHikariPosterGlow = vm::setHikariPosterGlow
                    )
                }

                AuraSettingsRoute.PLAYBACK -> WithSettingsVm(settingsViewModel) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    val playerCustomization by vm.playerCustomization.collectAsStateWithLifecycle()
                    PlaybackSettingsContent(
                        settings = settings,
                        settingsState = settingsState,
                        playerCustomization = playerCustomization,
                        accent = accent,
                        onAccent = onAccent,
                        onBack = ::navigateUp,
                        onUpdate = onUpdateSettings,
                        settingsViewModel = vm,
                        onOpenCinemaConsole = { page = AuraSettingsRoute.CINEMA_CONSOLE },
                        onOpenReadingStudio = { page = AuraSettingsRoute.READING_STUDIO },
                        onOpenPlayerCustomizer = { page = AuraSettingsRoute.PLAYER_CUSTOMIZER },
                        onOpenPlaybackHudStudio = { page = AuraSettingsRoute.PLAYBACK_HUD_STUDIO },
                        onOpenServerSearch = { page = AuraSettingsRoute.SERVER_SEARCH },
                        onOpenWatchParty = { page = AuraSettingsRoute.WATCH_PARTY }
                    )
                }

                AuraSettingsRoute.CINEMA_CONSOLE -> KestrelCinemaConsolePage(
                    onBack = ::navigateUp,
                    blurSettings = settings.frostedBlur,
                    accent = accent,
                    onAccent = onAccent
                )

                AuraSettingsRoute.READING_STUDIO -> KestrelReadingStudioPage(
                    onBack = ::navigateUp,
                    blurSettings = settings.frostedBlur,
                    accent = accent,
                    onAccent = onAccent
                )

                AuraSettingsRoute.PLAYER_CUSTOMIZER -> WithSettingsVm(settingsViewModel) { vm ->
                    val playerCustomization by vm.playerCustomization.collectAsStateWithLifecycle()
                    PlayerCustomizationPage(
                        initialSettings = playerCustomization,
                        onBack = ::navigateUp,
                        onApplyChanges = { updated ->
                            vm.savePlayerCustomization(updated)
                            navigateUp()
                        },
                        onResetToDefault = vm::resetPlayerCustomizationToDefault,
                        onOpenIconCreator = { slot, draft ->
                            vm.savePlayerCustomization(draft)
                            studioTargetSlot = slot
                            page = AuraSettingsRoute.ICON_CREATOR
                        },
                        blurSettings = settings.frostedBlur,
                        accent = accent,
                        onAccent = onAccent
                    )
                }

                AuraSettingsRoute.ICON_CREATOR -> WithSettingsVm(settingsViewModel) { vm ->
                    val playerCustomization by vm.playerCustomization.collectAsStateWithLifecycle()
                    IconCreatorStudioPage(
                        initialSlot = studioTargetSlot,
                        currentCustomization = playerCustomization,
                        onBack = ::navigateUp,
                        onSaveIconToSlot = { slot, icon ->
                            vm.saveCustomIconToSlot(slot, icon)
                            navigateUp()
                        },
                        onResetSlotIcon = vm::resetCustomIconSlot,
                        onResetAllIcons = vm::resetAllCustomIcons
                    )
                }

                AuraSettingsRoute.SERVER_SEARCH -> WithSettingsVm(settingsViewModel) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    ServerSearchSettingsContent(
                        settings = settings,
                        settingsState = settingsState,
                        accent = accent,
                        onAccent = onAccent,
                        onBack = ::navigateUp,
                        settingsViewModel = vm
                    )
                }

                AuraSettingsRoute.WATCH_PARTY -> WithSettingsVm(settingsViewModel) { vm ->
                    val watchPartyState by vm.watchPartyState.collectAsStateWithLifecycle()
                    val watchPartyRelayUrl by vm.watchPartyRelayUrl.collectAsStateWithLifecycle()
                    WatchPartySettingsPage(
                        partyState = watchPartyState,
                        savedRelayUrl = watchPartyRelayUrl,
                        onBack = ::navigateUp,
                        onJoinParty = { code -> vm.joinWatchPartyFromSettings(code, activeProfile) },
                        onCreateParty = { roomName, isPublic ->
                            vm.createWatchPartyFromSettings(
                                profile = activeProfile,
                                roomName = roomName,
                                isPublic = isPublic
                            )
                        },
                        onLeaveParty = vm::leaveWatchPartyFromSettings,
                        onRefreshPublicRooms = vm::refreshPublicWatchParties,
                        onSendChat = vm::sendWatchPartyChatFromSettings,
                        onSaveRelayUrl = vm::saveWatchPartyRelayUrl
                    )
                }

                AuraSettingsRoute.EXTENSIONS_HUB -> WithSettingsVm(settingsViewModel) { vm ->
                    WithMangaVm(mangaViewModel) { mvm ->
                        val settingsState by vm.uiState.collectAsStateWithLifecycle()
                        val mangaState by mvm.uiState.collectAsStateWithLifecycle()
                        ExtensionsHubContent(
                            settings = settings,
                            extensionRepoDesign = settingsState.appAppearance.extensionRepoDesign,
                            pluginRepoCount = settingsState.pluginRepos.size,
                            stremioAddonCount = settingsState.stremioAddons.size,
                            mangaRepoCount = mangaState.repos.size,
                            accent = accent,
                            onAccent = onAccent,
                            onBack = ::navigateUp,
                            onNavigate = { page = it }
                        )
                    }
                }

                AuraSettingsRoute.REPO_INSTALLS -> WithSettingsVm(settingsViewModel, showProviderDialogs = true) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    RepoInstallsPage(
                        state = settingsState,
                        onBack = ::navigateUp,
                        onOpenPluginDownload = { page = AuraSettingsRoute.PLUGIN_DOWNLOAD },
                        onOpenRepoDetail = { repoId ->
                            vm.selectRepoDetail(repoId)
                            page = AuraSettingsRoute.REPO_DETAIL
                        },
                        onRepoInputChanged = vm::onPluginRepoInputChanged,
                        onAddRepo = vm::addPluginRepository,
                        onRefreshAll = vm::refreshAllPluginRepositories,
                        onUpdateAll = vm::updateAllInstalledPlugins,
                        onUninstallAll = vm::uninstallAllInstalledPlugins,
                        onRefreshRepo = vm::refreshRepository,
                        onInstallAllInRepo = vm::installAllInRepo,
                        onDeleteRepo = vm::removeRepository,
                        onInstallOrUpdatePlugin = vm::installOrUpdatePlugin,
                        onUninstallPlugin = vm::uninstallPlugin,
                        onTogglePluginEnabled = vm::togglePluginEnabled,
                        onOpenPluginSettings = vm::openPluginSettings,
                        onDismissBanner = vm::dismissBanner
                    )
                }

                AuraSettingsRoute.REPO_DETAIL -> WithSettingsVm(settingsViewModel, showProviderDialogs = true) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    val selectedRepo = settingsState.pluginRepos.firstOrNull {
                        it.id == settingsState.actions.selectedRepoDetailId
                    }
                    if (selectedRepo == null) {
                        LaunchedEffect(Unit) { navigateUp() }
                        Box(Modifier.fillMaxSize())
                    } else {
                        RepoDetailPage(
                            state = settingsState,
                            repo = selectedRepo,
                            onBack = ::navigateUp,
                            onRefreshRepo = { vm.refreshRepository(selectedRepo.id) },
                            onInstallAll = { vm.installAllInRepo(selectedRepo.id) },
                            onInstallOrUpdatePlugin = vm::installOrUpdatePlugin,
                            onUninstallPlugin = vm::uninstallPlugin,
                            onOpenPluginSettings = vm::openPluginSettings,
                            onDismissBanner = vm::dismissBanner,
                            onTestPlugin = vm::testPlugin
                        )
                    }
                }

                AuraSettingsRoute.PLUGIN_DOWNLOAD -> WithSettingsVm(settingsViewModel, showProviderDialogs = true) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    PluginDownloadPage(
                        state = settingsState,
                        onBack = ::navigateUp,
                        onSearchChanged = vm::onPluginSearchChanged,
                        onSelectCategory = vm::setPluginDownloadCategory,
                        onSelectLanguage = vm::setPluginDownloadLanguage,
                        onSelectRepoFilter = vm::selectPluginRepoFilter,
                        onInstallOrUpdatePlugin = vm::installOrUpdatePlugin,
                        onUninstallPlugin = vm::uninstallPlugin,
                        onOpenPluginSettings = vm::openPluginSettings,
                        onDismissBanner = vm::dismissBanner,
                        onTestPlugin = vm::testPlugin
                    )
                }

                AuraSettingsRoute.BROWSE_REPOSITORY -> KestrelNextSettingsHost(
                    folder = KestrelNextSettingsFolder.BROWSE_REPOSITORY,
                    isTv = false,
                    onBack = ::navigateUp,
                    onOpenSearchForPick = onOpenSearchForPick
                )

                AuraSettingsRoute.STREMIO_ADDONS -> WithSettingsVm(settingsViewModel, showProviderDialogs = true) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    AuraStremioAddonsPage(
                        settings = settings,
                        state = settingsState,
                        accent = accent,
                        onAccent = onAccent,
                        onBack = ::navigateUp,
                        onInputChanged = vm::onAddonInputChanged,
                        onInstallAddon = vm::installAddonUrl,
                        onRefreshAddon = vm::refreshRepository,
                        onOpenSettings = vm::openPluginSettings,
                        onToggleEnabled = vm::togglePluginEnabled,
                        onDeleteAddon = vm::removeRepository,
                        onDismissBanner = vm::dismissBanner
                    )
                }

                AuraSettingsRoute.MANGA_NOVEL_HUB -> WithMangaVm(mangaViewModel) { mvm ->
                    val mangaState by mvm.uiState.collectAsStateWithLifecycle()
                    NovelsAndMangaInstallsPage(
                        state = mangaState,
                        scope = SourceCatalogScope.ALL,
                        onBack = ::navigateUp,
                        onOpenPluginDownload = { repoId ->
                            mvm.selectMangaRepo(repoId.orEmpty())
                            page = AuraSettingsRoute.MANGA_NOVEL_DOWNLOAD
                        },
                        onRepoInputChanged = mvm::onMangaRepoInputChanged,
                        onAddRepo = mvm::addMangaRepository,
                        onRefreshAll = mvm::refreshAllMangaRepositories,
                        onUpdateAll = mvm::updateAllMangaExtensions,
                        onUninstallAll = mvm::uninstallAllMangaExtensions,
                        onRefreshRepo = mvm::refreshMangaRepository,
                        onInstallAllInRepo = mvm::installAllMangaExtensions,
                        onDeleteRepo = mvm::removeMangaRepository,
                        onRestoreDefaults = mvm::restoreDefaultMangaRepositories,
                        onInstallExtension = mvm::installMangaExtension,
                        onUninstallExtension = mvm::uninstallMangaExtension,
                        onDismissBanner = mvm::dismissBanner
                    )
                }

                AuraSettingsRoute.MANGA_NOVEL_DOWNLOAD -> WithMangaVm(mangaViewModel) { mvm ->
                    val mangaState by mvm.uiState.collectAsStateWithLifecycle()
                    NovelsAndMangaDownloadPage(
                        state = mangaState,
                        initialRepoId = mangaState.selectedRepoId,
                        scope = SourceCatalogScope.ALL,
                        onBack = ::navigateUp,
                        onSearchChanged = mvm::onMangaExtensionSearchChanged,
                        onInstall = mvm::installMangaExtension,
                        onUninstall = mvm::uninstallMangaExtension,
                        onTest = mvm::testMangaExtension,
                        onInstallAll = mvm::installAllMangaExtensions,
                        onDismissBanner = mvm::dismissBanner
                    )
                }

                AuraSettingsRoute.UNIVERSAL_SCRAPER -> UniversalScraperPage(
                    onBack = ::navigateUp
                )

                AuraSettingsRoute.HOME_SERVERS -> KestrelNextSettingsHost(
                    folder = KestrelNextSettingsFolder.HOME_SERVERS,
                    isTv = false,
                    onBack = ::navigateUp,
                    onOpenSearchForPick = onOpenSearchForPick
                )

                AuraSettingsRoute.KIZAKU_REPOS -> Box(modifier = Modifier.fillMaxSize()) {
                    KizakuReposContent(
                        modifier = Modifier.fillMaxSize(),
                        blurSettings = settings.frostedBlur,
                        accent = accent,
                        onAccent = onAccent,
                        contentPadding = PaddingValues(
                            top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp,
                            start = 16.dp,
                            end = 16.dp,
                            bottom = 112.dp
                        )
                    )
                    AnisuFrostedTopBar(
                        title = "DreamTV (.zaku) Depoları",
                        onBack = ::navigateUp,
                        blurSettings = settings.frostedBlur
                    )
                }

                AuraSettingsRoute.KESTREL_PLUG -> WithSettingsVm(settingsViewModel) { vm ->
                    val settingsState by vm.uiState.collectAsStateWithLifecycle()
                    KestrelPlugPage(
                        plugState = settingsState.kestrelPlug,
                        downloadingPackIds = settingsState.actions.downloadingPlugIds,
                        onBack = ::navigateUp,
                        onOpenStreamSources = { page = AuraSettingsRoute.REPO_INSTALLS },
                        onRefreshCatalog = vm::refreshPlugCatalog,
                        onDownloadPack = vm::downloadPlugPack,
                        onApplyPack = vm::applyPlugPack,
                        onDisableGlass = vm::disableLiquidGlass,
                        onUninstallPack = vm::uninstallPlugPack,
                        onFrostIntensityChange = vm::setLiquidGlassFrostIntensity,
                        onResetAllPacks = vm::resetAllPlugPacks
                    )
                }

                AuraSettingsRoute.UPDATES -> UpdatesSettingsContent(
                    settings = settings,
                    appVersionName = appVersionName,
                    overview = updatesOverview,
                    isLoadingOverview = isLoadingUpdatesOverview,
                    accent = accent,
                    onAccent = onAccent,
                    onBack = ::navigateUp,
                    onCheckNow = onCheckForUpdates,
                    onRefreshOverview = onRefreshUpdatesOverview,
                    onUpdate = onUpdateSettings
                )

                AuraSettingsRoute.SYSTEM -> SystemDiagnosticsContent(
                    settings = settings,
                    accent = accent,
                    onBack = ::navigateUp,
                    onUpdate = onUpdateSettings
                )

                AuraSettingsRoute.BACKUP -> SnapshotArchiveAtelierPage(
                    settings = settings,
                    animeCount = animeCount,
                    mangaCount = mangaCount,
                    novelCount = novelCount,
                    onBack = ::navigateUp,
                    onClearCache = onClearDetailsCache
                )

                AuraSettingsRoute.LICENSE, AuraSettingsRoute.ABOUT -> SimpleInfoPage(
                    title = if (activePage == AuraSettingsRoute.ABOUT) "Hakkında" else "Lisans ve atıf",
                    body = if (activePage == AuraSettingsRoute.ABOUT) {
                        "DreamTV $appVersionName — Aura Glass arayüzü\nTMDB, AniList, Trakt, Manga, Roman ve modüler kaynak destekli açık kaynak yayın merkezi."
                    } else {
                        "Bilgiler TMDB ve AniList API'lerinden alınır. Aura Glass yarı saydam tasarım mimarisiyle yapılmıştır."
                    },
                    settings = settings,
                    onBack = ::navigateUp
                )
            }
            }
        }
        }
    }
}

@Composable
private fun WithSettingsVm(
    provided: SettingsViewModel?,
    showProviderDialogs: Boolean = false,
    content: @Composable (SettingsViewModel) -> Unit
) {
    val vm = provided ?: hiltViewModel<SettingsViewModel>()
    Box(modifier = Modifier.fillMaxSize()) {
        content(vm)
        if (showProviderDialogs) {
            val state by vm.uiState.collectAsStateWithLifecycle()
            when (val target = state.actions.activeSettingsTarget) {
                is ProviderSettingsUiTarget.NuvioConfig -> {
                    NuvioSettingsDialog(
                        target = target,
                        isSaving = state.actions.isSavingSettings,
                        errorMessage = state.actions.settingsError,
                        onDismiss = vm::dismissSettingsDialog,
                        onSave = { values, headers ->
                            vm.saveNuvioSettings(target.pluginId, values, headers)
                        }
                    )
                }
                is ProviderSettingsUiTarget.StremioConfig -> {
                    StremioSettingsDialog(
                        target = target,
                        isSaving = state.actions.isSavingSettings,
                        errorMessage = state.actions.settingsError,
                        onDismiss = vm::dismissSettingsDialog,
                        onSave = { manifestUrl, configValues, headers ->
                            vm.saveStremioSettings(target.pluginId, manifestUrl, configValues, headers)
                        }
                    )
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun WithMangaVm(
    provided: MangaSourceViewModel?,
    content: @Composable (MangaSourceViewModel) -> Unit
) {
    val vm = provided ?: hiltViewModel<MangaSourceViewModel>()
    content(vm)
}
@Composable
private fun SettingsRootContent(
    settings: AnisuUiRedesignSettings,
    connectedAccountSummary: String?,
    repoCount: Int,
    mangaRepoCount: Int,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onNavigate: (AuraSettingsRoute) -> Unit
) {
    WithoutPlatformOverscroll {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(ModernSettingsPalette.Background)
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            flingBehavior = rememberKestrelFling(1.2f)
        ) {
            item(key = "modern_topbar") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModernSettingsTopBar(onBack = onBack, onSearch = onSearch)
                    ModernSettingsLargeTitle("Ayarlar")
                }
            }

            item(key = "modern_theme_banner") {
                ModernThemeBannerCard(onClick = { onNavigate(AuraSettingsRoute.THEME) })
            }

            // Primary customization & playback group
            item(key = "modern_group_core") {
                ModernSettingsGroupCard {
                    ModernSettingsRow(
                        icon = Icons.Outlined.Tune,
                        iconTint = ModernSettingsPalette.Green,
                        title = "Görünüm",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.APPEARANCE) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.ViewAgenda,
                        iconTint = ModernSettingsPalette.Blue,
                        title = "Ana sayfa yerleşimi",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.HOME_LAYOUT) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.PlayCircleOutline,
                        iconTint = ModernSettingsPalette.Yellow,
                        title = "Oynatma ve oynatıcı",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.PLAYBACK) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.GraphicEq,
                        iconTint = ModernSettingsPalette.Purple,
                        title = "Müzik ekolayzeri",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.MUSIC_EQUALIZER) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.Person,
                        iconTint = ModernSettingsPalette.Blue,
                        title = connectedAccountSummary ?: "Integrations & accounts",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.INTEGRATIONS_AUTH) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.AutoAwesome,
                        iconTint = ModernSettingsPalette.Coral,
                        title = "Yapay Zekâ Küratörü",
                        showDivider = false,
                        onClick = { onNavigate(AuraSettingsRoute.AI_CURATOR) }
                    )
                }
            }

            item(key = "modern_group_kizaku_studio") {
                val studio = LocalKizakuStudioLauncher.current
                ModernSettingsGroupCard {
                    ModernSettingsRow(
                        icon = Icons.Outlined.Download,
                        iconTint = ModernSettingsPalette.Blue,
                        title = "Debrid & DreamTV Cloud",
                        showDivider = false,
                        onClick = studio.openStudio
                    )
                }
            }

            // Sources, downloads & network group
            item(key = "modern_group_sources") {
                ModernSettingsGroupCard {
                    ModernSettingsRow(
                        icon = Icons.Outlined.Extension,
                        iconTint = ModernSettingsPalette.Coral,
                        title = "Eklentiler ve depolar",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.EXTENSIONS_HUB) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.Language,
                        iconTint = ModernSettingsPalette.Purple,
                        title = "İçerik ve katalog",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.CONTENT_CATALOG) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.Download,
                        iconTint = ModernSettingsPalette.Green,
                        title = "İndirme",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.DOWNLOADS) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.Dns,
                        iconTint = ModernSettingsPalette.Blue,
                        title = "Ağ Kalkanı",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.NET_SHIELD) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.Group,
                        iconTint = ModernSettingsPalette.Orange,
                        title = "Topluluk",
                        showDivider = false,
                        onClick = { onNavigate(AuraSettingsRoute.KIZAKU_COMMUNITY) }
                    )
                }
            }

            // System, updates & info group
            item(key = "modern_group_app") {
                ModernSettingsGroupCard {
                    ModernSettingsRow(
                        icon = Icons.Outlined.SystemUpdate,
                        iconTint = ModernSettingsPalette.Green,
                        title = "Güncellemeler ve değişiklikler",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.UPDATES) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.SettingsApplications,
                        iconTint = ModernSettingsPalette.Teal,
                        title = "Sistem",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.SYSTEM) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.Backup,
                        iconTint = ModernSettingsPalette.Blue,
                        title = "Yedekle ve geri yükle",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.BACKUP) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.Info,
                        iconTint = ModernSettingsPalette.Pink,
                        title = "Lisans ve atıf",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.LICENSE) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.Info,
                        iconTint = ModernSettingsPalette.Yellow,
                        title = "Hakkında",
                        showDivider = false,
                        onClick = { onNavigate(AuraSettingsRoute.ABOUT) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtensionsHubContent(
    settings: AnisuUiRedesignSettings,
    extensionRepoDesign: ExtensionRepoDesignStyle,
    pluginRepoCount: Int,
    stremioAddonCount: Int,
    mangaRepoCount: Int,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onNavigate: (AuraSettingsRoute) -> Unit
) {
    val themeColors = KestrelTheme.colors
    var searchQuery by remember { mutableStateOf("") }

    if (extensionRepoDesign == ExtensionRepoDesignStyle.COMPACT_HUB) {
        val compactEngines = listOf(
            Triple(Icons.Outlined.Extension, "Yayın Depoları", "$pluginRepoCount depo") to AuraSettingsRoute.REPO_INSTALLS,
            Triple(Icons.Outlined.Explore, "Gözatma Merkezi", "Keşfet") to AuraSettingsRoute.BROWSE_REPOSITORY,
            Triple(Icons.Outlined.Extension, "Kizaku (.zaku)", "Depolar") to AuraSettingsRoute.KIZAKU_REPOS,
            Triple(Icons.Rounded.Widgets, "Stremio", "$stremioAddonCount eklenti") to AuraSettingsRoute.STREMIO_ADDONS,
            Triple(Icons.Outlined.MenuBook, "Manga ve Roman", "$mangaRepoCount depo") to AuraSettingsRoute.MANGA_NOVEL_HUB,
            Triple(Icons.Outlined.AutoStories, "Web Tarayıcı", "Özel siteler") to AuraSettingsRoute.UNIVERSAL_SCRAPER,
            Triple(Icons.Outlined.Dns, "Ev Sunucuları", "Jellyfin / Plex") to AuraSettingsRoute.HOME_SERVERS,
            Triple(Icons.Outlined.ColorLens, "Görsel Paketler", "KestrelPlug") to AuraSettingsRoute.KESTREL_PLUG
        ).filter { (meta, _) ->
            searchQuery.isBlank() ||
                meta.second.contains(searchQuery, ignoreCase = true) ||
                meta.third.contains(searchQuery, ignoreCase = true)
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Eklenti ve kaynak ara…", color = themeColors.textSecondary, fontSize = 14.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = themeColors.textPrimary,
                        unfocusedTextColor = themeColors.textPrimary,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = themeColors.borderSubtle,
                        focusedContainerColor = themeColors.surfaceLow,
                        unfocusedContainerColor = themeColors.surfaceLow
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                AnisuFrostedCard(
                    blurSettings = settings.frostedBlur,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                        .clickable { onNavigate(AuraSettingsRoute.REPO_INSTALLS) }
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Extension, null, tint = onAccent, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Tüm kaynaklar ve yönetim", color = themeColors.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = "$pluginRepoCount yayın deposu · $stremioAddonCount eklenti · $mangaRepoCount manga deposu",
                                color = themeColors.textSecondary,
                                fontSize = 12.sp
                            )
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = accent)
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    listOf(
                        Triple(Icons.Outlined.Explore, "Depolar", "$pluginRepoCount") to AuraSettingsRoute.REPO_INSTALLS,
                        Triple(Icons.Outlined.Extension, "Gözat", "Hub") to AuraSettingsRoute.BROWSE_REPOSITORY,
                        Triple(Icons.Outlined.AutoStories, "Tara", "Site") to AuraSettingsRoute.UNIVERSAL_SCRAPER
                    ).forEach { (meta, route) ->
                        AnisuFrostedCard(
                            blurSettings = settings.frostedBlur,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onNavigate(route) }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(accent.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(meta.first, null, tint = accent, modifier = Modifier.size(16.dp))
                                    }
                                    Text(meta.third, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(meta.second, color = themeColors.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionLabel("MOTORLAR VE KAYNAKLAR")
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    compactEngines.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { (meta, route) ->
                                AnisuFrostedCard(
                                    blurSettings = settings.frostedBlur,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onNavigate(route) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(accent.copy(alpha = 0.14f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(meta.first, null, tint = accent, modifier = Modifier.size(18.dp))
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = meta.second,
                                                color = themeColors.textPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = meta.third,
                                                color = themeColors.textSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }

        AnisuFrostedTopBar(title = "Eklentiler", onBack = onBack, blurSettings = settings.frostedBlur)
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SettingsSectionLabel("DEPOLAR VE EKLENTİLER")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingsNavRow(
                        icon = Icons.Outlined.Extension,
                        title = "Yayın Depoları ve Eklentiler",
                        subtitle = "$pluginRepoCount depo · Yayın eklentilerini kur, güncelle ve yönet",
                        accent = accent,
                        onClick = { onNavigate(AuraSettingsRoute.REPO_INSTALLS) }
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsNavRow(
                        icon = Icons.Outlined.Explore,
                        title = "Depolara Gözat",
                        subtitle = "CS3, Nuvio, Stremio, Sora, AnymeX ve topluluk depolarını otomatik bul",
                        accent = accent,
                        onClick = { onNavigate(AuraSettingsRoute.BROWSE_REPOSITORY) }
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsNavRow(
                        icon = Icons.Outlined.Extension,
                        title = "DreamTV (.zaku) Depoları",
                        subtitle = "DreamTV depo bağlantısı ekle ve .zaku kaynaklarını kur",
                        accent = accent,
                        onClick = { onNavigate(AuraSettingsRoute.KIZAKU_REPOS) }
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsNavRow(
                        icon = Icons.Rounded.Widgets,
                        title = "Stremio Eklentileri",
                        subtitle = if (stremioAddonCount > 0) {
                            "$stremioAddonCount kurulu · Manifest adresi ekle ve Stremio eklentilerini ayarla"
                        } else {
                            "Install via https://.../manifest.json or stremio:// URLs"
                        },
                        accent = accent,
                        onClick = { onNavigate(AuraSettingsRoute.STREMIO_ADDONS) }
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsNavRow(
                        icon = Icons.Outlined.MenuBook,
                        title = "Manga ve Roman Depoları",
                        subtitle = "$mangaRepoCount depo · Komikku, Mihon, Suwatte, Aidoku ve Legado",
                        accent = accent,
                        onClick = { onNavigate(AuraSettingsRoute.MANGA_NOVEL_HUB) }
                    )
                }
            }
        }

        item {
            SettingsSectionLabel("GELİŞMİŞ KAYNAKLAR VE SUNUCULAR")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingsNavRow(
                        icon = Icons.Outlined.AutoStories,
                        title = "Evrensel Tarayıcı",
                        subtitle = "Herhangi bir site adresini özel yayın kaynağı olarak ekle",
                        accent = accent,
                        onClick = { onNavigate(AuraSettingsRoute.UNIVERSAL_SCRAPER) }
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsNavRow(
                        icon = Icons.Outlined.Dns,
                        title = "Ev Sunucuları",
                        subtitle = "Jellyfin, Emby, Plex, Komga/Kavita & WebDAV",
                        accent = accent,
                        onClick = { onNavigate(AuraSettingsRoute.HOME_SERVERS) }
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsNavRow(
                        icon = Icons.Outlined.ColorLens,
                        title = "KestrelPlug Görsel Paketleri",
                        subtitle = "Liquid Glass ve görsel stil paketlerini indir ve yönet",
                        accent = accent,
                        onClick = { onNavigate(AuraSettingsRoute.KESTREL_PLUG) }
                    )
                }
            }
        }
    }

    AnisuFrostedTopBar(title = "Eklentiler ve Kaynaklar", onBack = onBack, blurSettings = settings.frostedBlur)
}

@Composable
private fun AppearanceMenuContent(
    settings: AnisuUiRedesignSettings,
    accent: Color,
    onBack: () -> Unit,
    onSearch: () -> Unit,
    onNavigate: (AuraSettingsRoute) -> Unit,
    onResetAll: () -> Unit
) {
    WithoutPlatformOverscroll {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(ModernSettingsPalette.Background)
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 108.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "app_topbar") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ModernSettingsTopBar(onBack = onBack, onSearch = onSearch)
                    ModernSettingsLargeTitle("Görünüm")
                }
            }

            item(key = "app_group_main") {
                ModernSettingsGroupCard {
                    ModernSettingsRow(
                        icon = Icons.Outlined.ColorLens,
                        iconTint = ModernSettingsPalette.Orange,
                        title = "Tema ve renkler",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.THEME) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.Folder,
                        iconTint = ModernSettingsPalette.Green,
                        title = "Uygulama Arayüz Stili",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.APP_UI_STYLE) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.Tune,
                        iconTint = ModernSettingsPalette.Purple,
                        title = "Gezinme çubuğu",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.NAV_BAR) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.PhotoLibrary,
                        iconTint = ModernSettingsPalette.Yellow,
                        title = "Özel uygulama logosu",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.APP_LOGO) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.BlurOn,
                        iconTint = ModernSettingsPalette.Blue,
                        title = "Cam ve hareket",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.FROSTED_BLUR) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.ViewCarousel,
                        iconTint = ModernSettingsPalette.Teal,
                        title = "Yerleşim ve mod",
                        showDivider = false,
                        onClick = { onNavigate(AuraSettingsRoute.LAYOUT) }
                    )
                }
            }

            item(key = "app_group_studios") {
                ModernSettingsGroupCard {
                    ModernSettingsRow(
                        icon = Icons.Outlined.Explore,
                        iconTint = ModernSettingsPalette.Purple,
                        title = "Renk ve Gökyüzü Stüdyosu",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.CHROMA_SKY) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.Tune,
                        iconTint = ModernSettingsPalette.Cyan,
                        title = "Dock ve Arayüz Atölyesi",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.DOCK_FORGE) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.ViewCarousel,
                        iconTint = ModernSettingsPalette.Orange,
                        title = "Afiş Çerçevesi Ayarı",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.POSTER_FRAME_TUNER) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.DashboardCustomize,
                        iconTint = ModernSettingsPalette.Pink,
                        title = "Ayrıntı Sahnesi Tasarımcısı",
                        showDivider = false,
                        onClick = { onNavigate(AuraSettingsRoute.DETAIL_STAGE_DESIGNER) }
                    )
                }
            }

            item(key = "app_group_media") {
                ModernSettingsGroupCard {
                    ModernSettingsRow(
                        icon = Icons.Outlined.Subtitles,
                        iconTint = ModernSettingsPalette.Yellow,
                        title = "Altyazılar",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.SUBTITLES) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.SmartDisplay,
                        iconTint = ModernSettingsPalette.Green,
                        title = "Oynatıcı Görünümü",
                        showDivider = true,
                        onClick = { onNavigate(AuraSettingsRoute.PLAYER_LOOK) }
                    )
                    ModernSettingsRow(
                        icon = Icons.Outlined.Language,
                        iconTint = ModernSettingsPalette.Blue,
                        title = "Dil",
                        showDivider = false,
                        onClick = { onNavigate(AuraSettingsRoute.LANGUAGE) }
                    )
                }
            }

            item(key = "app_group_reset") {
                ModernSettingsGroupCard {
                    ModernSettingsRow(
                        icon = Icons.Outlined.RestartAlt,
                        iconTint = Color(0xFFF43F5E),
                        title = "Tüm görünümü sıfırla",
                        showDivider = false,
                        onClick = onResetAll
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeSettingsContent(
    settings: AnisuUiRedesignSettings,
    appAppearance: com.kestrel.domain.model.AppAppearanceSettings,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit,
    onSelectAppThemeMode: (AppThemeMode) -> Unit,
    onSelectAppFont: (TvAppFont) -> Unit,
    onToggleAmoledBlack: (Boolean) -> Unit,
    onSetUiScale: (Float) -> Unit,
    onSelectExtensionRepoDesign: (ExtensionRepoDesignStyle) -> Unit
) {
    val presetEmojis = listOf("❄️", "🌸", "✨", "🔥", "💫", "🦋", "🍁", "⭐", "💜", "🌙", "🫧", "💎")
    var customEmojiText by remember(settings.customEffectEmoji) { mutableStateOf(settings.customEffectEmoji) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            SettingsSectionLabel("VURGU RENKLERİ")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Düz", color = KestrelTheme.colors.textSecondary, fontSize = 12.5.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AnisuColorSwatch.entries.filter { !it.isMultiColour }.forEach { swatch ->
                            SwatchCircle(
                                swatch = swatch,
                                selected = settings.colorSwatch == swatch,
                                onClick = { onUpdate { it.copy(colorSwatch = swatch) } }
                            )
                        }
                    }

                    Text("Multi-colour", color = KestrelTheme.colors.textSecondary, fontSize = 12.5.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AnisuColorSwatch.entries.filter { it.isMultiColour }.forEach { swatch ->
                            SwatchCircle(
                                swatch = swatch,
                                selected = settings.colorSwatch == swatch,
                                onClick = { onUpdate { it.copy(colorSwatch = swatch) } }
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingsSectionLabel("EKRAN EFEKTLERİ (BUZ VE ÖZEL EMOJİ)")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    SettingsToggleRow(
                        title = "AMOLED siyah",
                        subtitle = "Koyu gri yerine tam siyah arka plan",
                        checked = settings.amoledBlack || appAppearance.amoledBlack,
                        accent = accent,
                        onCheckedChange = { v ->
                            onUpdate { it.copy(amoledBlack = v) }
                            onToggleAmoledBlack(v)
                        },
                        innerPadding = false
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    Text("Yüzen ekran efekti", color = KestrelTheme.colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        BackgroundAnimationStyle.entries.forEach { style ->
                            val selected = settings.backgroundAnimation == style
                            AuraChoicePill(
                                label = style.displayName,
                                selected = selected,
                                accent = accent,
                                onAccent = onAccent,
                                onClick = { onUpdate { it.copy(backgroundAnimation = style) } }
                            )
                        }
                    }

                    if (settings.backgroundAnimation == BackgroundAnimationStyle.EMOJI_EFFECT) {
                        HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                        Text(
                            text = "Yüzen emojiyi seç",
                            color = KestrelTheme.colors.textPrimary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            presetEmojis.forEach { emoji ->
                                val selected = settings.customEffectEmoji == emoji
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) accent.copy(alpha = 0.25f) else KestrelTheme.colors.surfaceLow)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) accent else KestrelTheme.colors.borderSubtle,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            customEmojiText = emoji
                                            onUpdate { it.copy(customEffectEmoji = emoji) }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(emoji, fontSize = 20.sp)
                                }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customEmojiText,
                                onValueChange = { raw ->
                                    val trimmed = raw.take(4)
                                    customEmojiText = trimmed
                                    if (trimmed.isNotBlank()) {
                                        onUpdate { it.copy(customEffectEmoji = trimmed.trim()) }
                                    }
                                },
                                label = { Text("Özel emoji", color = KestrelTheme.colors.textSecondary) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = KestrelTheme.colors.textPrimary,
                                    unfocusedTextColor = KestrelTheme.colors.textPrimary,
                                    focusedBorderColor = accent,
                                    unfocusedBorderColor = KestrelTheme.colors.borderStrong
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accent)
                                    .clickable {
                                        val clean = customEmojiText.trim().ifBlank { "❄️" }
                                        onUpdate { it.copy(customEffectEmoji = clean) }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 15.dp)
                            ) {
                                Text("Uygula", color = onAccent, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            SettingsSectionLabel("DİNAMİK AFİŞ ARKA PLANI")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                SettingsToggleRow(
                    title = "Dinamik Afiş Arka Planı",
                    subtitle = "Ana sayfa ve ayrıntı arka planını afiş rengine göre ayarla",
                    checked = settings.dynamicPosterBackground,
                    accent = accent,
                    onCheckedChange = { enabled ->
                        onUpdate { it.copy(dynamicPosterBackground = enabled) }
                    }
                )
            }
        }

        item {
            SettingsSectionLabel("TEMA VE ARKA PLAN")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Temel tema modu", color = KestrelTheme.colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            AuraChoicePill(
                                label = mode.displayName,
                                selected = appAppearance.themeMode == mode,
                                accent = accent,
                                onAccent = onAccent,
                                onClick = { onSelectAppThemeMode(mode) }
                            )
                        }
                    }
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    val uiScale = appAppearance.appUiScale.coerceIn(0.85f, 1.20f)
                    LabeledSliderRow(
                        title = "Arayüz Ölçeği",
                        subtitle = "Yazı, kart, boşluk ve gezinme boyutunu ölçeklendir",
                        valueLabel = "${(uiScale * 100f).roundToInt()}%",
                        value = uiScale,
                        valueRange = 0.85f..1.20f,
                        accent = accent,
                        onValueChange = { raw ->
                            val stepped = ((raw * 20f).roundToInt() / 20f).coerceIn(0.85f, 1.20f)
                            onSetUiScale(stepped)
                        }
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Compact 90%" to 0.90f, "Default 100%" to 1.00f, "Large 110%" to 1.10f, "XL 120%" to 1.20f).forEach { (label, s) ->
                            AuraChoicePill(
                                label = label,
                                selected = abs(uiScale - s) < 0.03f,
                                accent = accent,
                                onAccent = onAccent,
                                onClick = { onSetUiScale(s) }
                            )
                        }
                    }
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    Text("Eklenti Deposu Sayfa Tasarımı", color = KestrelTheme.colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ExtensionRepoDesignStyle.entries.forEach { repoStyle ->
                            AuraChoicePill(
                                label = repoStyle.displayName,
                                selected = appAppearance.extensionRepoDesign == repoStyle,
                                accent = accent,
                                onAccent = onAccent,
                                onClick = { onSelectExtensionRepoDesign(repoStyle) }
                            )
                        }
                    }
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    Text("Uygulama yazı tipi", color = KestrelTheme.colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvAppFont.entries.forEach { font ->
                            AuraChoicePill(
                                label = font.displayName,
                                selected = appAppearance.tvAppFont == font,
                                accent = accent,
                                onAccent = onAccent,
                                onClick = { onSelectAppFont(font) }
                            )
                        }
                    }
                }
            }
        }
    }

    AnisuFrostedTopBar(title = "Tema ve Efektler", onBack = onBack, blurSettings = settings.frostedBlur)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NavBarSettingsContent(
    settings: AnisuUiRedesignSettings,
    customize: com.kestrel.domain.model.AppCustomizeSettings,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit,
    onSelectNavBarStyle: (NavBarStyleMode) -> Unit,
    onToggleNavBarGlow: (Boolean) -> Unit,
    onSetBottomMarginDp: (Int) -> Unit,
    onSetNavBarScale: (Float) -> Unit
) {
    val nav = settings.navBar
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item {
            SettingsSectionLabel("CAM ÇUBUK ŞEKLİ")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        NavBarShapePreset.entries.forEach { preset ->
                            AuraChoicePill(
                                label = preset.displayName,
                                selected = nav.preset == preset,
                                accent = accent,
                                onAccent = onAccent,
                                onClick = {
                                    onUpdate {
                                        it.copy(
                                            navBar = it.navBar.copy(
                                                preset = preset,
                                                roundnessPercent = preset.roundnessPercent
                                            )
                                        )
                                    }
                                }
                            )
                        }
                    }

                    LabeledSliderRow(
                        title = "Yuvarlaklık",
                        subtitle = null,
                        valueLabel = "${nav.roundnessPercent}%",
                        value = nav.roundnessPercent.toFloat(),
                        valueRange = 0f..100f,
                        accent = accent,
                        onValueChange = { v -> onUpdate { it.copy(navBar = it.navBar.copy(roundnessPercent = v.roundToInt())) } }
                    )

                    LabeledSliderRow(
                        title = "Cam Opaklığı",
                        subtitle = null,
                        valueLabel = "${nav.opacityPercent}%",
                        value = nav.opacityPercent.toFloat(),
                        valueRange = 20f..95f,
                        accent = accent,
                        onValueChange = { v -> onUpdate { it.copy(navBar = it.navBar.copy(opacityPercent = v.roundToInt())) } }
                    )

                    val activeScale = customize.navBarScale.coerceIn(0.75f, 1.35f)
                    LabeledSliderRow(
                        title = "Gezinme Çubuğu Boyutu",
                        subtitle = "Alt menünün yüksekliğini ve simge boyutunu artır veya azalt",
                        valueLabel = "${(activeScale * 100f).roundToInt()}%",
                        value = activeScale,
                        valueRange = 0.75f..1.35f,
                        accent = accent,
                        onValueChange = { v ->
                            val clamped = ((v * 20f).roundToInt() / 20f).coerceIn(0.75f, 1.35f)
                            onUpdate { it.copy(navBar = it.navBar.copy(barScale = clamped)) }
                            onSetNavBarScale(clamped)
                        }
                    )

                    val activeMargin = customize.navBottomMarginDp.coerceIn(0, 32)
                    LabeledSliderRow(
                        title = "Alt Kenar Mesafesi",
                        subtitle = "Yüzen menüyü alt kenara yaklaştır (0 dp = bitişik)",
                        valueLabel = "$activeMargin dp",
                        value = activeMargin.toFloat(),
                        valueRange = 0f..32f,
                        accent = accent,
                        onValueChange = { v ->
                            val dp = v.roundToInt().coerceIn(0, 32)
                            onUpdate { it.copy(navBar = it.navBar.copy(bottomMarginDp = dp)) }
                            onSetBottomMarginDp(dp)
                        }
                    )

                    SettingsToggleRow(
                        title = "Hikari alt gösterge çizgisi",
                        subtitle = "Alt menüye Hikari'nin beyaz gösterge çizgisini ekle",
                        checked = nav.hikariIndicatorStyle || customize.navBarStyle == NavBarStyleMode.HIKARI,
                        accent = accent,
                        onCheckedChange = { v ->
                            onUpdate { it.copy(navBar = it.navBar.copy(hikariIndicatorStyle = v)) }
                            onSelectNavBarStyle(if (v) NavBarStyleMode.HIKARI else NavBarStyleMode.ADAPTIVE)
                        },
                        innerPadding = false
                    )

                    SettingsToggleRow(
                        title = "Büyük Kutu kayma efekti",
                        subtitle = "Sekmeler arasında esneyerek kayan cam kutu (kapalı = küçük hap)",
                        checked = nav.bigBoxSlidingIndicator,
                        accent = accent,
                        onCheckedChange = { v ->
                            onUpdate { it.copy(navBar = it.navBar.copy(bigBoxSlidingIndicator = v)) }
                        },
                        innerPadding = false
                    )

                    SettingsToggleRow(
                        title = "Buzlu cam parıltısı",
                        subtitle = "Yüzen çubuğun arkasında yarı saydam cam yansıması",
                        checked = nav.blurEnabled,
                        accent = accent,
                        onCheckedChange = { v -> onUpdate { it.copy(navBar = it.navBar.copy(blurEnabled = v)) } },
                        innerPadding = false
                    )
                    SettingsToggleRow(
                        title = "Aşağı kaydırınca gizle",
                        subtitle = "Akışta kaydırırken alt menüyü gizle",
                        checked = nav.hideOnScrollDown,
                        accent = accent,
                        onCheckedChange = { v -> onUpdate { it.copy(navBar = it.navBar.copy(hideOnScrollDown = v)) } },
                        innerPadding = false
                    )
                    SettingsToggleRow(
                        title = "Işıklı cam kenar parlaması",
                        subtitle = "Gezinme hapında hafif renk vurgusu",
                        checked = customize.navBarGlassGlow,
                        accent = accent,
                        onCheckedChange = onToggleNavBarGlow,
                        innerPadding = false
                    )
                }
            }
        }

        item {
            SettingsSectionLabel("GEZİNME ÇUBUĞU STİLİ")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                FlowRow(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NavBarStyleMode.entries.forEach { mode ->
                        AuraChoicePill(
                            label = mode.displayName,
                            selected = customize.navBarStyle == mode,
                            accent = accent,
                            onAccent = onAccent,
                            onClick = { onSelectNavBarStyle(mode) }
                        )
                    }
                }
            }
        }
    }

    AnisuFrostedTopBar(title = "Gezinme çubuğu", onBack = onBack, blurSettings = settings.frostedBlur)
}

@Composable
private fun FrostedBlurSettingsContent(
    settings: AnisuUiRedesignSettings,
    accent: Color,
    onBack: () -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit
) {
    val blur = settings.frostedBlur
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SettingsSectionLabel("BUZLU CAM AYARLARI")
            AnisuFrostedCard(blurSettings = blur, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    LabeledSliderRow(
                        title = "Arka plan bulanıklık yarıçapı",
                        subtitle = "Buzlu cam panellerde bulanıklık gücü",
                        valueLabel = "${blur.backdropBlurRadiusDp} dp",
                        value = blur.backdropBlurRadiusDp.toFloat(),
                        valueRange = 8f..64f,
                        accent = accent,
                        onValueChange = { v -> onUpdate { it.copy(frostedBlur = it.frostedBlur.copy(backdropBlurRadiusDp = v.roundToInt())) } }
                    )
                    LabeledSliderRow(
                        title = "Kart opaklığı",
                        subtitle = "Ayar ve içerik kartlarının opaklığı",
                        valueLabel = "${blur.cardFrostedOpacityPercent}%",
                        value = blur.cardFrostedOpacityPercent.toFloat(),
                        valueRange = 40f..100f,
                        accent = accent,
                        onValueChange = { v -> onUpdate { it.copy(frostedBlur = it.frostedBlur.copy(cardFrostedOpacityPercent = v.roundToInt())) } }
                    )
                    LabeledSliderRow(
                        title = "Üst çubuk ve panel opaklığı",
                        subtitle = "Buzlu başlık ve katmanların opaklığı",
                        valueLabel = "${blur.menuSheetOpacityPercent}%",
                        value = blur.menuSheetOpacityPercent.toFloat(),
                        valueRange = 40f..100f,
                        accent = accent,
                        onValueChange = { v -> onUpdate { it.copy(frostedBlur = it.frostedBlur.copy(menuSheetOpacityPercent = v.roundToInt())) } }
                    )
                    LabeledSliderRow(
                        title = "Üst parlama",
                        subtitle = "Üst kenarlarda hafif ışık yansıması",
                        valueLabel = "${blur.topSpecularSheenPercent}%",
                        value = blur.topSpecularSheenPercent.toFloat(),
                        valueRange = 0f..30f,
                        accent = accent,
                        onValueChange = { v -> onUpdate { it.copy(frostedBlur = it.frostedBlur.copy(topSpecularSheenPercent = v.roundToInt())) } }
                    )
                    LabeledSliderRow(
                        title = "Kenar çizgisi opaklığı",
                        subtitle = "Buzlu cam çerçevelerin netliği",
                        valueLabel = "${blur.borderRimOpacityPercent}%",
                        value = blur.borderRimOpacityPercent.toFloat(),
                        valueRange = 4f..40f,
                        accent = accent,
                        onValueChange = { v -> onUpdate { it.copy(frostedBlur = it.frostedBlur.copy(borderRimOpacityPercent = v.roundToInt())) } }
                    )
                }
            }
        }
    }

    AnisuFrostedTopBar(title = "Buzlu bulanıklık", onBack = onBack, blurSettings = settings.frostedBlur)
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LayoutSettingsContent(
    settings: AnisuUiRedesignSettings,
    customize: com.kestrel.domain.model.AppCustomizeSettings,
    currentUiLayoutMode: UiLayoutMode,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onSelectUiLayoutMode: (UiLayoutMode) -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit,
    onSelectDetailStyle: (DetailPageStyle) -> Unit,
    onSelectDeviceMode: (AppDeviceMode) -> Unit,
    onSetHeroHeight: (Int) -> Unit,
    onToggleDynamicBg: (Boolean) -> Unit,
    onToggleVerticalEpisodes: (Boolean) -> Unit,
    onSelectPhoneHeaderStyle: (PhoneHeaderStyle) -> Unit,
    onToggleShowPosterTitles: (Boolean) -> Unit,
    onToggleHikariPosterGlow: (Boolean) -> Unit,
    onOpenUiEditorStudio: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SettingsSectionLabel("ARAYÜZ STİLİ")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        UiLayoutMode.entries.forEach { mode ->
                            AuraChoicePill(
                                label = if (mode == UiLayoutMode.ANISU_GLASS) "Aura Glass (Varsayılan)" else mode.displayName,
                                selected = currentUiLayoutMode == mode,
                                accent = accent,
                                onAccent = onAccent,
                                onClick = { onSelectUiLayoutMode(mode) }
                            )
                        }
                    }
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    Text("Cihaz yerleşim modu", color = KestrelTheme.colors.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppDeviceMode.entries.forEach { dm ->
                            AuraChoicePill(
                                label = dm.displayName,
                                selected = customize.appDeviceMode == dm,
                                accent = accent,
                                onAccent = onAccent,
                                onClick = { onSelectDeviceMode(dm) }
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingsSectionLabel("AYRINTI VE AFİŞ AYARLARI")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingsToggleRow(
                        title = "Açık renkli ayrıntı teması",
                        subtitle = "İsteğe bağlı beyaz-sarı görünüm (kapalı = vurgu renginle koyu AMOLED)",
                        checked = settings.whiteYellowDetailsTheme,
                        accent = accent,
                        onCheckedChange = { v -> onUpdate { it.copy(whiteYellowDetailsTheme = v) } }
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsToggleRow(
                        title = "Dinamik Afiş Arka Planı",
                        subtitle = "Ana sayfa ve ayrıntı arka planını afiş rengine göre ayarla",
                        checked = settings.dynamicPosterBackground,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onUpdate { it.copy(dynamicPosterBackground = enabled) }
                            onToggleDynamicBg(enabled)
                        }
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsToggleRow(
                        title = "Dikey bölüm listesi",
                        subtitle = "Bölümleri yatay kaydırma yerine dikey listede göster",
                        checked = customize.verticalEpisodeList,
                        accent = accent,
                        onCheckedChange = onToggleVerticalEpisodes
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val posterLabel = when {
                            settings.posterSizeScale <= 0.85f -> "Küçük (%${(settings.posterSizeScale * 100f).roundToInt()})"
                            settings.posterSizeScale >= 1.22f -> "Büyük (%${(settings.posterSizeScale * 100f).roundToInt()})"
                            else -> "${(settings.posterSizeScale * 100f).roundToInt()}%"
                        }
                        LabeledSliderRow(
                            title = "Afiş Boyutu",
                            subtitle = "Ana sayfa ve kategorilerdeki afiş kartlarının boyutu",
                            valueLabel = posterLabel,
                            value = settings.posterSizeScale,
                            valueRange = 0.75f..1.40f,
                            accent = accent,
                            onValueChange = { v ->
                                onUpdate { it.copy(posterSizeScale = v.coerceIn(0.75f, 1.40f)) }
                            }
                        )
                        LabeledSliderRow(
                            title = "Üst Afiş Boyutu",
                            subtitle = "Ana sayfa büyük afişinin yüksekliğini değiştir",
                            valueLabel = "${(settings.heroHeaderScale * 100f).roundToInt()}%",
                            value = settings.heroHeaderScale,
                            valueRange = 0.75f..1.35f,
                            accent = accent,
                            onValueChange = { v ->
                                val clamped = v.coerceIn(0.75f, 1.35f)
                                onUpdate { it.copy(heroHeaderScale = clamped) }
                                onSetHeroHeight((565f * clamped).roundToInt().coerceIn(420, 680))
                            }
                        )
                        Text("Telefon ana sayfa başlık tasarımı", color = KestrelTheme.colors.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PhoneHeaderStyle.entries.forEach { hStyle ->
                                AuraChoicePill(
                                    label = hStyle.displayName,
                                    selected = customize.phoneHeaderStyle == hStyle,
                                    accent = accent,
                                    onAccent = onAccent,
                                    onClick = {
                                        onSelectPhoneHeaderStyle(hStyle)
                                        onUpdate { it.copy(phoneHeaderStyle = hStyle) }
                                    }
                                )
                            }
                        }
                        Text("Ayrıntı yerleşim stili", color = KestrelTheme.colors.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            DetailPageStyle.entries.forEach { style ->
                                AuraChoicePill(
                                    label = style.displayName,
                                    selected = customize.detailPageStyle == style,
                                    accent = accent,
                                    onAccent = onAccent,
                                    onClick = { onSelectDetailStyle(style) }
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsToggleRow(
                        title = "Afiş adlarını göster",
                        subtitle = "Ana sayfa, Arama ve Kitaplık afişlerinde adları göster",
                        checked = customize.showPosterTitles && settings.showPosterTitles,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onToggleShowPosterTitles(enabled)
                            onUpdate { it.copy(showPosterTitles = enabled) }
                        }
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsToggleRow(
                        title = "Hikari vurgulu afişler",
                        subtitle = "Görseli koruyan yumuşak tek renk afiş parlaması",
                        checked = customize.hikariPosterGlow || settings.hikariPosterGlow,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onToggleHikariPosterGlow(enabled)
                            onUpdate { it.copy(hikariPosterGlow = enabled) }
                        }
                    )
                }
            }
        }

        item {
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                SettingsNavRow(
                    icon = Icons.Outlined.DashboardCustomize,
                    title = "Arayüz Düzenleme Stüdyosu",
                    subtitle = "Canlı boyutlanan başlık, özel yazı tipi ve eğik afişler",
                    accent = accent,
                    onClick = onOpenUiEditorStudio
                )
            }
        }
    }

    AnisuFrostedTopBar(title = "Yerleşim ve Arayüz Stili", onBack = onBack, blurSettings = settings.frostedBlur)
}

/**
 * Custom App Logo screen (Extra #3):
 * Removes all old preset app icons and provides a Gallery photo picker that crops/saves
 * the custom app logo, pins a real custom-logo launcher icon via ShortcutManagerCompat,
 * and restarts the app cleanly.
 */
@Composable
private fun CustomAppLogoSettingsContent(
    settings: AnisuUiRedesignSettings,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isApplying by remember { mutableStateOf(false) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        isApplying = true
        scope.launch {
            val savedResult = withContext(Dispatchers.IO) {
                saveAndCropCustomLogo(context, uri)
            }
            if (savedResult != null) {
                val (filePath, bitmap) = savedResult
                onUpdate { it.copy(customAppLogoPath = filePath) }
                pinCustomLauncherShortcut(context, bitmap)
                Toast.makeText(
                    context,
                    "Özel logo uygulandı! DreamTV yeniden başlatılıyor…",
                    Toast.LENGTH_LONG
                ).show()
                Handler(Looper.getMainLooper()).postDelayed({
                    restartApplication(context)
                }, 900L)
            } else {
                isApplying = false
                Toast.makeText(context, "Seçilen resim yüklenemedi", Toast.LENGTH_SHORT).show()
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SettingsSectionLabel("ÖZEL UYGULAMA LOGOSU")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(96.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(KestrelTheme.colors.surfaceHigh)
                            .border(1.5.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(24.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        val logoPath = settings.customAppLogoPath
                        if (!logoPath.isNullOrBlank() && File(logoPath).exists()) {
                            AsyncImage(
                                model = File(logoPath),
                                contentDescription = "Özel Uygulama Logosu",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = "K",
                                color = accent,
                                fontSize = 42.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }

                    Text(
                        text = if (settings.customAppLogoPath != null) "Özel Logo Etkin" else "Varsayılan DreamTV Logosu",
                        color = KestrelTheme.colors.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Galerinden bir fotoğraf seç. DreamTV uygulama logosunu günceller, simgeyi ana ekrana ekler ve uygulamayı yeniden başlatır.",
                        color = KestrelTheme.colors.textSecondary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(accent)
                                .clickable(enabled = !isApplying) {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isApplying) {
                                CircularProgressIndicator(
                                    color = onAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(22.dp)
                                )
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, null, tint = onAccent, modifier = Modifier.size(20.dp))
                                    Text(
                                        text = "Özel Logo Ekle",
                                        color = onAccent,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (!settings.customAppLogoPath.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .size(50.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color(0xFFF43F5E).copy(alpha = 0.16f))
                                    .border(1.dp, Color(0xFFF43F5E).copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .clickable {
                                        runCatching { File(settings.customAppLogoPath).delete() }
                                        onUpdate { it.copy(customAppLogoPath = null) }
                                        Toast.makeText(context, "Varsayılan DreamTV logosu geri yüklendi", Toast.LENGTH_SHORT).show()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, "Özel logoyu kaldır", tint = Color(0xFFF43F5E))
                            }
                        }
                    }
                }
            }
        }
    }

    AnisuFrostedTopBar(title = "Özel Uygulama Logosu", onBack = onBack, blurSettings = settings.frostedBlur)
}

private fun saveAndCropCustomLogo(context: Context, uri: Uri): Pair<String, Bitmap>? = runCatching {
    val input = context.contentResolver.openInputStream(uri) ?: return null
    val raw = input.use { BitmapFactory.decodeStream(it) } ?: return null
    val side = min(raw.width, raw.height)
    val xOff = (raw.width - side) / 2
    val yOff = (raw.height - side) / 2
    val square = Bitmap.createBitmap(raw, xOff, yOff, side, side)
    val scaled = Bitmap.createScaledBitmap(square, 256, 256, true)
    if (square !== raw) square.recycle()
    if (scaled !== raw) raw.recycle()
    val outFile = File(context.filesDir, "custom_app_logo.png")
    FileOutputStream(outFile).use { fos ->
        scaled.compress(Bitmap.CompressFormat.PNG, 100, fos)
    }
    outFile.absolutePath to scaled
}.getOrNull()

private fun pinCustomLauncherShortcut(context: Context, bitmap: Bitmap) {
    runCatching {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        } ?: return
        val shortcut = ShortcutInfoCompat.Builder(context, "kizaku_custom_logo_${System.currentTimeMillis()}")
            .setShortLabel("DreamTV")
            .setLongLabel("DreamTV")
            .setIcon(IconCompat.createWithAdaptiveBitmap(bitmap))
            .setIntent(launchIntent)
            .build()
        ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }
}

private fun restartApplication(context: Context) {
    runCatching {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(launchIntent)
        Runtime.getRuntime().exit(0)
    }
}

@Composable
private fun SubtitlesSettingsContent(
    settings: AnisuUiRedesignSettings,
    subtitlesOnByDefault: Boolean,
    accent: Color,
    onBack: () -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit,
    onToggleSubtitlesByDefault: (Boolean) -> Unit
) {
    val sub = settings.subtitles
    val textSwatches = listOf(
        0xFFFFFFFFL,
        0xFFFEF08AL,
        0xFFFDE047L,
        0xFF7DD3FCL,
        0xFF38BDF8L,
        0xFF4ADE80L,
        0xFFFB923CL,
        0xFFF97316L,
        0xFFF9A8D4L,
        0xFFC084FCL
    )
    val bgSwatches = listOf(
        0xFF000000L,
        0xFF0F172AL,
        0xFF1E293BL,
        0xFF312E81L,
        0xFF4C1D95L,
        0xFF14532DL,
        0xFFFFFFFFL
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                SettingsToggleRow(
                    title = "Altyazıları varsayılan olarak aç",
                    subtitle = "Oynatma başlayınca uygun altyazıyı otomatik seç",
                    checked = subtitlesOnByDefault,
                    accent = accent,
                    onCheckedChange = onToggleSubtitlesByDefault
                )
            }
        }
        item {
            SettingsSectionLabel("ALTYAZI STİLİ")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0E1117))
                            .padding(vertical = 22.dp, horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(if (sub.roundedBackground) 10.dp else 0.dp))
                                .background(Color(sub.backgroundColorHex).copy(alpha = sub.backgroundOpacityPercent / 100f))
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "Örnek altyazı satırı",
                                color = Color(sub.textColorHex),
                                fontSize = sub.textSizeSp.coerceIn(12, 28).sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text("Yazı rengi", color = KestrelTheme.colors.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        textSwatches.forEach { hex ->
                            ColorDot(hex = hex, selected = sub.textColorHex == hex) {
                                SubtitlePrefsStore.update(SubtitlePrefsStore.current.copy(textColorHex = hex))
                                onUpdate { it.copy(subtitles = it.subtitles.copy(textColorHex = hex)) }
                            }
                        }
                    }

                    Text("Arka plan rengi", color = KestrelTheme.colors.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        bgSwatches.forEach { hex ->
                            ColorDot(hex = hex, selected = sub.backgroundColorHex == hex) {
                                SubtitlePrefsStore.update(SubtitlePrefsStore.current.copy(backgroundColorHex = hex))
                                onUpdate { it.copy(subtitles = it.subtitles.copy(backgroundColorHex = hex)) }
                            }
                        }
                    }

                    LabeledSliderRow(
                        title = "Yazı boyutu",
                        subtitle = null,
                        valueLabel = "${sub.textSizeSp} sp",
                        value = sub.textSizeSp.toFloat(),
                        valueRange = 12f..28f,
                        accent = accent,
                        onValueChange = { v ->
                            val sizeSp = v.roundToInt()
                            SubtitlePrefsStore.update(SubtitlePrefsStore.current.copy(fontSizeSp = sizeSp))
                            onUpdate { it.copy(subtitles = it.subtitles.copy(textSizeSp = sizeSp)) }
                        }
                    )
                    LabeledSliderRow(
                        title = "Arka plan opaklığı",
                        subtitle = null,
                        valueLabel = "${sub.backgroundOpacityPercent}%",
                        value = sub.backgroundOpacityPercent.toFloat(),
                        valueRange = 0f..100f,
                        accent = accent,
                        onValueChange = { v ->
                            val pct = v.roundToInt()
                            SubtitlePrefsStore.update(SubtitlePrefsStore.current.copy(backgroundOpacity = if (pct <= 1) 0f else pct / 100f))
                            onUpdate { it.copy(subtitles = it.subtitles.copy(backgroundOpacityPercent = if (pct <= 1) 0 else pct)) }
                        }
                    )
                    LabeledSliderRow(
                        title = "Dikey konum",
                        subtitle = "Alt kenardan uzaklık",
                        valueLabel = "${sub.verticalPositionPercent}%",
                        value = sub.verticalPositionPercent.toFloat(),
                        valueRange = 0f..45f,
                        accent = accent,
                        onValueChange = { v ->
                            val pct = v.roundToInt().coerceIn(0, 45)
                            SubtitlePrefsStore.update(
                                SubtitlePrefsStore.current.copy(
                                    verticalOffsetPercent = pct,
                                    verticalOffsetDp = pct * 2
                                )
                            )
                            onUpdate { it.copy(subtitles = it.subtitles.copy(verticalPositionPercent = pct)) }
                        }
                    )
                    SettingsToggleRow(
                        title = "Yuvarlak altyazı arka planı",
                        subtitle = "Altyazıların arkasında yumuşak köşe kullan",
                        checked = sub.roundedBackground,
                        accent = accent,
                        onCheckedChange = { v -> onUpdate { it.copy(subtitles = it.subtitles.copy(roundedBackground = v)) } },
                        innerPadding = false
                    )
                }
            }
        }
    }

    AnisuFrostedTopBar(title = "Altyazılar", onBack = onBack, blurSettings = settings.frostedBlur)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerAppearanceContent(
    settings: AnisuUiRedesignSettings,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit,
    onOpenPlayerCustomizer: () -> Unit
) {
    val pa = settings.playerAppearance
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SettingsSectionLabel("OYNATICI KONTROL GÖRÜNÜMÜ")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("İlerleme çubuğu stili", color = KestrelTheme.colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlayerSeekBarStyle.entries.forEach { style ->
                            AuraChoicePill(
                                label = style.displayName,
                                selected = pa.seekBarStyle == style,
                                accent = accent,
                                onAccent = onAccent,
                                onClick = { onUpdate { it.copy(playerAppearance = it.playerAppearance.copy(seekBarStyle = style)) } }
                            )
                        }
                    }

                    LabeledSliderRow(
                        title = "Çift dokunma atlama süresi",
                        subtitle = null,
                        valueLabel = "${pa.skipDurationSeconds}s",
                        value = pa.skipDurationSeconds.toFloat(),
                        valueRange = 5f..30f,
                        accent = accent,
                        onValueChange = { v -> onUpdate { it.copy(playerAppearance = it.playerAppearance.copy(skipDurationSeconds = v.roundToInt())) } }
                    )

                    SettingsToggleRow(
                        title = "Sonraki ve önceki düğmelerini gizle",
                        subtitle = "Oynatıcı arayüzünü sade tut",
                        checked = pa.hideNextAndPrevious,
                        accent = accent,
                        onCheckedChange = { v -> onUpdate { it.copy(playerAppearance = it.playerAppearance.copy(hideNextAndPrevious = v)) } },
                        innerPadding = false
                    )
                }
            }
        }
        item {
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                SettingsNavRow(
                    icon = Icons.Outlined.DashboardCustomize,
                    title = "Oynatıcı Özelleştirici ve Simge Stüdyosu",
                    subtitle = "Düğmeleri sürükle; simge, renk ve yerleşimi değiştir",
                    accent = accent,
                    onClick = onOpenPlayerCustomizer
                )
            }
        }
    }

    AnisuFrostedTopBar(title = "Oynatıcı Görünümü", onBack = onBack, blurSettings = settings.frostedBlur)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageSettingsContent(
    settings: AnisuUiRedesignSettings,
    appLanguage: TvAppLanguage,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit,
    onSelectAppLanguage: (TvAppLanguage) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SettingsSectionLabel("İÇERİK ADI DİLİ")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                FlowRow(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TitleLanguagePreference.entries.forEach { pref ->
                        AuraChoicePill(
                            label = pref.displayName,
                            selected = settings.titleLanguage == pref,
                            accent = accent,
                            onAccent = onAccent,
                            onClick = { onUpdate { it.copy(titleLanguage = pref) } }
                        )
                    }
                }
            }
        }
        item {
            SettingsSectionLabel("UYGULAMA DİLİ")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                FlowRow(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TvAppLanguage.entries.forEach { lang ->
                        AuraChoicePill(
                            label = lang.displayName,
                            selected = appLanguage == lang,
                            accent = accent,
                            onAccent = onAccent,
                            onClick = { onSelectAppLanguage(lang) }
                        )
                    }
                }
            }
        }
    }

    AnisuFrostedTopBar(title = "Dil", onBack = onBack, blurSettings = settings.frostedBlur)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeLayoutSettingsContent(
    settings: AnisuUiRedesignSettings,
    customize: com.kestrel.domain.model.AppCustomizeSettings,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit,
    onToggleStreamingServices: (Boolean) -> Unit,
    onToggleProviderButton: (Boolean) -> Unit,
    onSelectPhoneHeaderStyle: (PhoneHeaderStyle) -> Unit,
    onToggleShowPosterTitles: (Boolean) -> Unit,
    onToggleHikariPosterGlow: (Boolean) -> Unit
) {
    var customCatalogText by remember { mutableStateOf("") }
    var customCatalogSource by remember { mutableStateOf("tmdb") }
    var customCatalogKind by remember { mutableStateOf("movie") }
    var rowCategoryFilter by remember { mutableStateOf("all") }
    val effectiveRows = remember(settings.homeRows) {
        com.kestrel.domain.model.mergeMissingDefaultHomeRows(settings.homeRows)
    }
    val visibleFilteredRows = remember(effectiveRows, rowCategoryFilter) {
        effectiveRows.mapIndexed { originalIdx, row -> originalIdx to row }.filter { (_, row) ->
            when (rowCategoryFilter) {
                "movie" -> row.mediaKind.equals("movie", ignoreCase = true)
                "series" -> row.mediaKind.equals("series", ignoreCase = true)
                "anime" -> row.mediaKind.equals("anime", ignoreCase = true)
                else -> true
            }
        }
    }
    val hasNewDefaultRows = effectiveRows.size > settings.homeRows.size

    LaunchedEffect(Unit) {
        if (hasNewDefaultRows) {
            onUpdate { it.copy(homeRows = effectiveRows) }
            com.kestrel.domain.model.BuiltInCatalogBridge.updateRows(effectiveRows)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SettingsSectionLabel("ANA SAYFA KONTROLLERİ VE AFİŞLER")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Telefon başlık stili", color = KestrelTheme.colors.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            PhoneHeaderStyle.entries.forEach { hStyle ->
                                AuraChoicePill(
                                    label = hStyle.displayName,
                                    selected = customize.phoneHeaderStyle == hStyle,
                                    accent = accent,
                                    onAccent = onAccent,
                                    onClick = {
                                        onSelectPhoneHeaderStyle(hStyle)
                                        onUpdate { it.copy(phoneHeaderStyle = hStyle) }
                                    }
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsToggleRow(
                        title = "Afiş adlarını göster",
                        subtitle = "Desteklenen satırlarda afiş kartlarında adları göster",
                        checked = customize.showPosterTitles && settings.showPosterTitles,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onToggleShowPosterTitles(enabled)
                            onUpdate { it.copy(showPosterTitles = enabled) }
                        }
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsToggleRow(
                        title = "Hikari vurgulu afişler",
                        subtitle = "Görseli değiştirmeden afiş çevresinde yumuşak parlama",
                        checked = customize.hikariPosterGlow || settings.hikariPosterGlow,
                        accent = accent,
                        onCheckedChange = { enabled ->
                            onToggleHikariPosterGlow(enabled)
                            onUpdate { it.copy(hikariPosterGlow = enabled) }
                        }
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsToggleRow(
                        title = "Kaynak değiştiriciyi göster",
                        subtitle = "Bildirim zilinin yanında hızlı kaynak seçici",
                        checked = customize.showProviderButton,
                        accent = accent,
                        onCheckedChange = onToggleProviderButton
                    )
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsToggleRow(
                        title = "Yayın platformu filtrelerini göster",
                        subtitle = "Netflix, Apple TV+, Prime ve Anime satırlarını ekle",
                        checked = customize.showStreamingServices,
                        accent = accent,
                        onCheckedChange = onToggleStreamingServices
                    )
                }
            }
        }

        item {
            SettingsSectionLabel("ÖZEL TÜR KATALOĞU EKLE (YERLEŞİK)")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Yerleşik ana sayfada göstermek için herhangi bir tür veya konu yaz (ör. \"Korean movies\", \"Cyberpunk anime\")",
                        color = KestrelTheme.colors.textSecondary,
                        fontSize = 12.5.sp
                    )
                    OutlinedTextField(
                        value = customCatalogText,
                        onValueChange = { customCatalogText = it },
                        singleLine = true,
                        placeholder = { Text("ör. Korean movies", color = KestrelTheme.colors.textMuted) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accent,
                            unfocusedBorderColor = KestrelTheme.colors.borderSubtle,
                            focusedTextColor = KestrelTheme.colors.textPrimary,
                            unfocusedTextColor = KestrelTheme.colors.textPrimary,
                            cursorColor = accent
                        )
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("tmdb" to "TMDB", "anilist" to "AniList", "auto" to "İkisi de").forEach { (key, label) ->
                            AuraChoicePill(
                                label = label,
                                selected = customCatalogSource == key,
                                accent = accent,
                                onAccent = onAccent,
                                onClick = { customCatalogSource = key }
                            )
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("movie" to "Filmler", "series" to "Series", "anime" to "Anime", "all" to "All").forEach { (key, label) ->
                            AuraChoicePill(
                                label = label,
                                selected = customCatalogKind == key,
                                accent = accent,
                                onAccent = onAccent,
                                onClick = { customCatalogKind = key }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                val cleaned = customCatalogText.trim()
                                if (cleaned.isNotEmpty()) {
                                    val slug = cleaned.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')
                                    val newRow = com.kestrel.domain.model.HomeRowConfig(
                                        id = "custom_${slug}_${System.currentTimeMillis() % 10000}",
                                        title = cleaned,
                                        enabled = true,
                                        query = cleaned,
                                        source = customCatalogSource,
                                        mediaKind = customCatalogKind,
                                        isCustom = true
                                    )
                                    val next = listOf(newRow) + com.kestrel.domain.model.mergeMissingDefaultHomeRows(settings.homeRows)
                                    onUpdate { it.copy(homeRows = next) }
                                    com.kestrel.domain.model.BuiltInCatalogBridge.updateRows(next)
                                    customCatalogText = ""
                                }
                            },
                            enabled = customCatalogText.trim().length >= 2,
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent)
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ana Sayfaya Ekle", fontWeight = FontWeight.SemiBold)
                        }
                        if (hasNewDefaultRows) {
                            TextButton(
                                onClick = {
                                    onUpdate { it.copy(homeRows = effectiveRows) }
                                    com.kestrel.domain.model.BuiltInCatalogBridge.updateRows(effectiveRows)
                                }
                            ) {
                                Text("44+ Tür Yükle", color = accent, fontSize = 12.5.sp)
                            }
                        }
                    }
                }
            }
        }

        item {
            SettingsSectionLabel("KATALOG SATIRLARI SIRASI VE GÖRÜNÜRLÜĞÜ (${effectiveRows.count { it.enabled }} / ${effectiveRows.size} AÇIK)")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                listOf(
                    "all" to "All",
                    "movie" to "Filmler",
                    "series" to "Series",
                    "anime" to "Anime"
                ).forEach { (key, label) ->
                    AuraChoicePill(
                        label = label,
                        selected = rowCategoryFilter == key,
                        accent = accent,
                        onAccent = onAccent,
                        onClick = { rowCategoryFilter = key }
                    )
                }
            }
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column {
                    visibleFilteredRows.forEachIndexed { visIdx, (idx, row) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (visIdx > 0) {
                                        val prevOriginalIdx = visibleFilteredRows[visIdx - 1].first
                                        val list = effectiveRows.toMutableList()
                                        val item = list.removeAt(idx)
                                        list.add(prevOriginalIdx, item)
                                        onUpdate { it.copy(homeRows = list) }
                                        com.kestrel.domain.model.BuiltInCatalogBridge.updateRows(list)
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowUp, "Yukarı taşı", tint = KestrelTheme.colors.textPrimary.copy(alpha = if (visIdx > 0) 0.8f else 0.25f))
                            }
                            IconButton(
                                onClick = {
                                    if (visIdx < visibleFilteredRows.lastIndex) {
                                        val nextOriginalIdx = visibleFilteredRows[visIdx + 1].first
                                        val list = effectiveRows.toMutableList()
                                        val item = list.removeAt(idx)
                                        list.add(nextOriginalIdx, item)
                                        onUpdate { it.copy(homeRows = list) }
                                        com.kestrel.domain.model.BuiltInCatalogBridge.updateRows(list)
                                    }
                                },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.KeyboardArrowDown, "Aşağı taşı", tint = KestrelTheme.colors.textPrimary.copy(alpha = if (visIdx < visibleFilteredRows.lastIndex) 0.8f else 0.25f))
                            }
                            Spacer(Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.title,
                                    color = KestrelTheme.colors.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                val badge = buildString {
                                    if (row.isCustom) append("Özel • ")
                                    append(
                                        when (row.source.lowercase()) {
                                            "anilist" -> "AniList"
                                            "tmdb" -> "TMDB"
                                            else -> "Built-in"
                                        }
                                    )
                                }
                                Text(
                                    text = badge,
                                    color = KestrelTheme.colors.textMuted,
                                    fontSize = 11.sp
                                )
                            }
                            if (row.isCustom) {
                                IconButton(
                                    onClick = {
                                        val next = effectiveRows.filterNot { it.id == row.id }
                                        onUpdate { it.copy(homeRows = next) }
                                        com.kestrel.domain.model.BuiltInCatalogBridge.updateRows(next)
                                    },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, "Özel satırı sil", tint = Color(0xFFF43F5E), modifier = Modifier.size(18.dp))
                                }
                            }
                            AuraToggleSwitch(
                                checked = row.enabled,
                                accent = accent,
                                onCheckedChange = { checked ->
                                    val next = effectiveRows.mapIndexed { i, r ->
                                        if (i == idx) r.copy(enabled = checked) else r
                                    }
                                    onUpdate { it.copy(homeRows = next) }
                                    com.kestrel.domain.model.BuiltInCatalogBridge.updateRows(next)
                                }
                            )
                        }
                        if (visIdx < visibleFilteredRows.lastIndex) {
                            HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                        }
                    }
                }
            }
        }
    }

    AnisuFrostedTopBar(title = "Ana sayfa yerleşimi", onBack = onBack, blurSettings = settings.frostedBlur)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaybackSettingsContent(
    settings: AnisuUiRedesignSettings,
    settingsState: SettingsUiState,
    playerCustomization: com.kestrel.domain.model.PlayerCustomizationSettings,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit,
    settingsViewModel: SettingsViewModel,
    onOpenCinemaConsole: () -> Unit,
    onOpenReadingStudio: () -> Unit,
    onOpenPlayerCustomizer: () -> Unit,
    onOpenPlaybackHudStudio: () -> Unit,
    onOpenServerSearch: () -> Unit,
    onOpenWatchParty: () -> Unit
) {
    val palette = rememberKizakuMintSurfaceColors()
    val pb = settings.playback
    val custom = settingsState.appCustomize
    val srv = settingsState.settings
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModernSettingsTopBar(
                title = "Oynatma ve Oynatıcı",
                onBack = onBack,
                isLight = palette.isLight
            )
        }

        item {
            KizakuIllustratedHeroBanner(
                title = "Sinema ve Oynatıcı Motoru",
                subtitle = "${playerCustomization.defaultPlaybackQuality.displayName} • ${settingsState.defaultPlaybackSpeed}x • Auto-fallback active",
                kind = KizakuIllustrationKind.PLAYBACK_WAVEFORM,
                palette = palette,
                badgeText = if (pb.fasterStart) "FAST START" else "STANDARD"
            )
        }

        // 2-Column Illustrated Studio Grid
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KizakuIllustratedActionTile(
                    title = "Sinema Konsolu",
                    subtitle = "Hareketler, SuperScale efektleri ve çözücü",
                    kind = KizakuIllustrationKind.PLAYER_ART,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenCinemaConsole
                )
                KizakuIllustratedActionTile(
                    title = "HUD Studio",
                    subtitle = "Player styles & swipe gauges",
                    kind = KizakuIllustrationKind.DOCK_FORGE,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenPlaybackHudStudio
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KizakuIllustratedActionTile(
                    title = "Sunucu Arama",
                    subtitle = if (srv.searchAllInstalled) "All active repos" else "Origin priority",
                    kind = KizakuIllustrationKind.EXTENSIONS_BADGES,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenServerSearch
                )
                KizakuIllustratedActionTile(
                    title = "Okuma Stüdyosu",
                    subtitle = "Manga, Novel flow & TTS",
                    kind = KizakuIllustrationKind.LYRICS_LINES,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenReadingStudio
                )
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KizakuIllustratedActionTile(
                    title = "Icon Lab",
                    subtitle = "Overlay buttons & HUD scale",
                    kind = KizakuIllustrationKind.LAYOUT_GRID,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenPlayerCustomizer
                )
                KizakuIllustratedActionTile(
                    title = "Birlikte İzle",
                    subtitle = "Synced playback & live chat",
                    kind = KizakuIllustrationKind.ACCOUNTS_BADGES,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenWatchParty
                )
            }
        }

        item { KizakuMintSectionHeader("Starting Playback", palette) }
        item {
            KizakuMintGroupCard(palette = palette) {
                KizakuMintSwitchRow(
                    title = "Otomatik kaynak",
                    subtitle = "Kaynak listesini atla, kalite önceliğini kullan",
                    checked = pb.autoSource,
                    illustrationKind = KizakuIllustrationKind.CHROMA_WAVE,
                    palette = palette,
                    onCheckedChange = { v ->
                        onUpdate { it.copy(playback = it.playback.copy(autoSource = v)) }
                    }
                )
                KizakuMintDivider(palette)
                KizakuMintSwitchRow(
                    title = "Hızlı başlangıç",
                    subtitle = "En iyi kaynakları paralel çöz, en hızlısını oynat",
                    checked = pb.fasterStart,
                    palette = palette,
                    onCheckedChange = { v ->
                        onUpdate { it.copy(playback = it.playback.copy(fasterStart = v)) }
                    }
                )
                KizakuMintDivider(palette)
                KizakuMintSwitchRow(
                    title = "Sunucu listesini hep göster",
                    subtitle = "Oynatmadan önce tüm bağlantıları göster",
                    checked = srv.alwaysShowServerList,
                    palette = palette,
                    onCheckedChange = { v ->
                        settingsViewModel.setAlwaysShowServerList(v)
                    }
                )
                KizakuMintDivider(palette)
                KizakuMintSwitchRow(
                    title = "Nerede oynatılacağını sor",
                    subtitle = "Dahili mi harici oynatıcı mı diye sor",
                    checked = srv.askWhereToPlay,
                    palette = palette,
                    onCheckedChange = { v ->
                        settingsViewModel.setAskWhereToPlay(v)
                    }
                )
            }
        }

        item { KizakuMintSectionHeader("Quality, Speed & Audio", palette) }
        item {
            KizakuMintGroupCard(palette = palette) {
                KizakuMintCardHeaderWithArt(
                    title = "Oynatma Tercihleri",
                    subtitle = "Varsayılan çözünürlük, hız, yön ve ses dili",
                    kind = KizakuIllustrationKind.EQUALIZER_BARS,
                    palette = palette
                )
                KizakuMintDivider(palette)
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Varsayılan kalite", color = palette.inkPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        DefaultPlaybackQuality.entries.forEach { q ->
                            KizakuMintChoicePill(
                                label = q.displayName,
                                selected = playerCustomization.defaultPlaybackQuality == q,
                                palette = palette,
                                onClick = {
                                    settingsViewModel.setDefaultPlaybackQuality(q)
                                    onUpdate { it.copy(playback = it.playback.copy(preferredQuality = q.displayName)) }
                                }
                            )
                        }
                    }

                    Text("Varsayılan oynatma hızı", color = palette.inkPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                            KizakuMintChoicePill(
                                label = "${spd}x",
                                selected = settingsState.defaultPlaybackSpeed == spd,
                                palette = palette,
                                onClick = { settingsViewModel.setDefaultPlaybackSpeed(spd) }
                            )
                        }
                    }

                    Text("Oynatıcı ekran yönü", color = palette.inkPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlayerOrientationMode.entries.forEach { orient ->
                            KizakuMintChoicePill(
                                label = orient.displayName,
                                selected = settingsState.playerOrientationMode == orient,
                                palette = palette,
                                onClick = { settingsViewModel.setPlayerOrientationMode(orient) }
                            )
                        }
                    }

                    Text("Tercih edilen ses dili", color = palette.inkPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PreferredAudioLanguage.entries.take(8).forEach { lang ->
                            KizakuMintChoicePill(
                                label = lang.displayName,
                                selected = playerCustomization.defaultAudioLanguage == lang,
                                palette = palette,
                                onClick = {
                                    settingsViewModel.setDefaultAudioLanguage(lang)
                                    onUpdate { it.copy(playback = it.playback.copy(preferredLanguage = lang.displayName)) }
                                }
                            )
                        }
                    }
                }
            }
        }

        item { KizakuMintSectionHeader("Controls, Automation & Decoder", palette) }
        item {
            KizakuMintGroupCard(palette = palette) {
                KizakuMintCardHeaderWithArt(
                    title = "Çözücü ve Hareketler",
                    subtitle = "Choose ExoPlayer, FFmpeg+, hardware tunneling & touch controls",
                    kind = KizakuIllustrationKind.DEVICES_WIREFRAME,
                    palette = palette
                )
                KizakuMintDivider(palette)
                KizakuMintSwitchRow("Ses yükseltici", "Sesi %100'ün üzerine çıkarmaya izin ver", playerCustomization.volumeBoosterEnabled, { v ->
                    settingsViewModel.setVolumeBoosterEnabled(v)
                }, palette)
                KizakuMintDivider(palette)
                KizakuMintSwitchRow("Altyazılar varsayılan açık", "Altyazıları otomatik aç", playerCustomization.subtitlesOnByDefault, { v ->
                    settingsViewModel.setSubtitlesOnByDefault(v)
                }, palette)
                KizakuMintDivider(palette)
                KizakuMintSwitchRow("Sonraki bölümü otomatik oynat", "Jenerikte sonraki bölümü otomatik başlat", custom.tvAutoPlayNextEpisode, { v ->
                    settingsViewModel.setTvAutoPlayNextEpisode(v)
                }, palette)
                KizakuMintDivider(palette)
                KizakuMintSwitchRow("Girişi atla düğmesi", "Giriş sırasında hızlı atlama düğmesi göster", custom.tvSkipIntroButton, { v ->
                    settingsViewModel.setTvSkipIntroButton(v)
                }, palette)
                KizakuMintDivider(palette)
                KizakuMintSwitchRow("Girişi otomatik atla", "Açılış jeneriğini otomatik geç", custom.tvAutoSkipIntro, { v ->
                    settingsViewModel.setTvAutoSkipIntro(v)
                }, palette)
                KizakuMintDivider(palette)
                KizakuMintSwitchRow("Kaydırma hareketleri", "Sol yarı parlaklık, sağ yarı ses", pb.swipeControls, { v ->
                    onUpdate { it.copy(playback = it.playback.copy(swipeControls = v)) }
                }, palette)
                KizakuMintDivider(palette)
                KizakuMintSwitchRow("Kaydırarak sar", "Sarmak için videoda yatay sürükle", pb.swipeToSeek, { v ->
                    onUpdate { it.copy(playback = it.playback.copy(swipeToSeek = v)) }
                }, palette)
                KizakuMintDivider(palette)
                val pinchStore = remember(context) { InternalPlayerEngineStore.get(context) }
                val pinchZoomOn by pinchStore.pinchToZoomEnabled.collectAsStateWithLifecycle()
                KizakuMintSwitchRow("Pinch to zoom", "Use two fingers to zoom & pan (1.0x–3.0x)", pinchZoomOn, { v ->
                    pinchStore.setPinchToZoomEnabled(v)
                }, palette)
                KizakuMintDivider(palette)
                KizakuMintSwitchRow("Picture-in-Picture", "İzlemeye yüzen pencerede devam et", pb.pictureInPictureEnabled, { v ->
                    KestrelPlayerPipRuntime.isPipEnabledByUser = v
                    onUpdate { it.copy(playback = it.playback.copy(pictureInPictureEnabled = v)) }
                }, palette)
                KizakuMintDivider(palette)
                KizakuMintSwitchRow("Tünelli oynatma", "Hardware-assisted low-latency A/V sync", custom.tvTunnelledPlayback, { v ->
                    settingsViewModel.setTvTunnelledPlayback(v)
                }, palette)
                KizakuMintDivider(palette)

                val engineStore = remember(context) { InternalPlayerEngineStore.get(context) }
                val activeInternalEngine by engineStore.engine.collectAsStateWithLifecycle()
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Dahili oynatıcı motoru", color = palette.inkPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(activeInternalEngine.description, color = palette.inkSecondary, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        InternalPlayerEngine.entries.forEach { eng ->
                            KizakuMintChoicePill(
                                label = eng.displayName,
                                selected = activeInternalEngine == eng,
                                palette = palette,
                                onClick = { engineStore.setEngine(eng) }
                            )
                        }
                    }
                }
                KizakuMintDivider(palette)

                val cinemaStore = remember(context) { KestrelStudioConfigStore.get(context) }
                val cinemaCfg by cinemaStore.cinemaConfig.collectAsStateWithLifecycle()
                val installedPlayers = remember(context) {
                    com.kestrel.core.preferences.KestrelExternalApps.queryInstalledVideoPlayers(context)
                }
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tercih edilen oynatıcı", color = palette.inkPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (cinemaCfg.handoffExternalApp) {
                            "External player active: ${cinemaCfg.preferredExternalPlayerLabel.ifBlank { "Ask every time" }}"
                        } else {
                            "Plays in KizaKu's built-in player"
                        },
                        color = palette.inkSecondary,
                        fontSize = 12.sp
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        KizakuMintChoicePill(
                            label = "Built-in",
                            selected = !cinemaCfg.handoffExternalApp,
                            palette = palette,
                            onClick = {
                                cinemaStore.updateCinema {
                                    it.copy(
                                        handoffExternalApp = false,
                                        preferredExternalPlayerPackage = "",
                                        preferredExternalPlayerLabel = ""
                                    )
                                }
                            }
                        )
                        KizakuMintChoicePill(
                            label = "External (Ask)",
                            selected = cinemaCfg.handoffExternalApp && cinemaCfg.preferredExternalPlayerPackage.isBlank(),
                            palette = palette,
                            onClick = {
                                cinemaStore.updateCinema {
                                    it.copy(
                                        handoffExternalApp = true,
                                        preferredExternalPlayerPackage = "",
                                        preferredExternalPlayerLabel = ""
                                    )
                                }
                            }
                        )
                        installedPlayers.forEach { app ->
                            KizakuMintChoicePill(
                                label = app.label,
                                selected = cinemaCfg.handoffExternalApp && cinemaCfg.preferredExternalPlayerPackage == app.packageName,
                                palette = palette,
                                onClick = {
                                    cinemaStore.updateCinema {
                                        it.copy(
                                            handoffExternalApp = true,
                                            preferredExternalPlayerPackage = app.packageName,
                                            preferredExternalPlayerLabel = app.label
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
                KizakuMintDivider(palette)

                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Çözücü önceliği", color = palette.inkPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TvDecoderPriority.entries.forEach { dec ->
                            KizakuMintChoicePill(
                                label = dec.displayName,
                                selected = custom.tvDecoderPriority == dec,
                                palette = palette,
                                onClick = { settingsViewModel.setTvDecoderPriority(dec) }
                            )
                        }
                    }
                }
            }
        }

        item { KizakuMintSectionHeader("Downloads & Privacy", palette) }
        item {
            KizakuMintGroupCard(palette = palette) {
                KizakuMintCardHeaderWithArt(
                    title = "Çevrimdışı ve Gizlilik",
                    subtitle = "Wi-Fi koruması, kuyruk sınırı ve gizli mod",
                    kind = KizakuIllustrationKind.DOWNLOADS_STACK,
                    palette = palette
                )
                KizakuMintDivider(palette)
                KizakuMintSwitchRow("Yalnızca Wi-Fi ile indir", "Never consume mobile data for downloads", pb.downloadsWifiOnly, { v ->
                    KestrelStudioConfigStore.get(context).setDownloadsWifiOnly(v)
                    KestrelAtelierStore.updateDownloadExtras { it.copy(wifiOnly = v) }
                    onUpdate { it.copy(playback = it.playback.copy(downloadsWifiOnly = v)) }
                }, palette)
                KizakuMintDivider(palette)
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Eşzamanlı indirme", color = palette.inkPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1, 2, 3, 4, 6).forEach { cap ->
                            KizakuMintChoicePill(
                                label = "$cap",
                                selected = pb.concurrentDownloads == cap,
                                palette = palette,
                                onClick = {
                                    KestrelSystemDeckStore.updateTransferVault { it.copy(parallelQueueCap = cap) }
                                    onUpdate { it.copy(playback = it.playback.copy(concurrentDownloads = cap)) }
                                }
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("İndirme kalitesi", color = palette.inkPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Same as streaming", "1080p", "720p", "480p", "360p").forEach { dq ->
                            KizakuMintChoicePill(
                                label = dq,
                                selected = pb.downloadQuality.equals(dq, ignoreCase = true),
                                palette = palette,
                                onClick = {
                                    onUpdate { it.copy(playback = it.playback.copy(downloadQuality = dq)) }
                                }
                            )
                        }
                    }
                }
                KizakuMintDivider(palette)
                KizakuMintSwitchRow("Gizli mod", "İzleme geçmişini kaydetme ve eşitleme", pb.incognitoMode, { v ->
                    onUpdate { it.copy(playback = it.playback.copy(incognitoMode = v)) }
                }, palette)
            }
        }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServerSearchSettingsContent(
    settings: AnisuUiRedesignSettings,
    settingsState: SettingsUiState,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    settingsViewModel: SettingsViewModel
) {
    val palette = rememberKizakuMintSurfaceColors()
    val srv = settingsState.settings
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ModernSettingsTopBar(
                title = "Sunucu Arama",
                onBack = onBack,
                isLight = palette.isLight
            )
        }
        item {
            KizakuIllustratedHeroBanner(
                title = "Çoklu Sunucu Arama",
                subtitle = if (srv.searchAllInstalled) {
                    "Searching every enabled extension across all ecosystems"
                } else {
                    "Prioritizing origin provider & selected families"
                },
                kind = KizakuIllustrationKind.NET_SHIELD,
                palette = palette,
                badgeText = "${srv.globalSearchTimeoutSec}s LIMIT"
            )
        }
        item { KizakuMintSectionHeader("Provider Families", palette) }
        item {
            KizakuMintGroupCard(palette = palette) {
                KizakuMintSwitchRow(
                    title = "Tüm kurulu eklentilerde ara",
                    subtitle = if (srv.searchAllInstalled) {
                        "Querying every active provider across all ecosystems"
                    } else {
                        "Off — only searching the current provider unless families below are enabled"
                    },
                    checked = srv.searchAllInstalled,
                    illustrationKind = KizakuIllustrationKind.EXTENSIONS_BADGES,
                    palette = palette,
                    onCheckedChange = settingsViewModel::setSearchAllInstalled
                )
                KizakuMintDivider(palette)
                KizakuMintSwitchRow(
                    title = "Tüm CloudStream kaynaklarında ara",
                    subtitle = "Etkin tüm CloudStream kaynaklarını dahil et",
                    checked = srv.searchAllInstalled || srv.searchEveryCloudStream,
                    palette = palette,
                    onCheckedChange = { if (!srv.searchAllInstalled) settingsViewModel.setSearchEvery(RepoType.CLOUDSTREAM, it) }
                )
                KizakuMintDivider(palette)
                KizakuMintSwitchRow(
                    title = "Tüm Nuvio kaynaklarında ara",
                    subtitle = "Etkin tüm Nuvio kaynaklarını dahil et",
                    checked = srv.searchAllInstalled || srv.searchEveryNuvio,
                    palette = palette,
                    onCheckedChange = { if (!srv.searchAllInstalled) settingsViewModel.setSearchEvery(RepoType.NUVIO, it) }
                )
                KizakuMintDivider(palette)
                KizakuMintSwitchRow(
                    title = "Tüm Stremio eklentilerinde ara",
                    subtitle = "Etkin tüm Stremio eklentilerini dahil et",
                    checked = srv.searchAllInstalled || srv.searchEveryStremio,
                    palette = palette,
                    onCheckedChange = { if (!srv.searchAllInstalled) settingsViewModel.setSearchEvery(RepoType.STREMIO, it) }
                )
                KizakuMintDivider(palette)
                KizakuMintSwitchRow(
                    title = "Tüm Vega / Zangetsu / SkyStream / Hikari kaynaklarında ara",
                    subtitle = "Aramaya diğer JS betik sistemlerini dahil et",
                    checked = srv.searchAllInstalled || srv.searchEveryVega || srv.searchEveryZangetsu || srv.searchEverySkyStream || srv.searchEveryHikari,
                    palette = palette,
                    onCheckedChange = { enabled ->
                        if (!srv.searchAllInstalled) {
                            settingsViewModel.setSearchEvery(RepoType.VEGA, enabled)
                            settingsViewModel.setSearchEvery(RepoType.ZANGETSU, enabled)
                            settingsViewModel.setSearchEvery(RepoType.SKYSTREAM, enabled)
                            settingsViewModel.setSearchEvery(RepoType.HIKARI, enabled)
                        }
                    }
                )
                KizakuMintDivider(palette)
                KizakuMintSwitchRow(
                    title = "Tüm kaynaklar için aynı zaman aşımı",
                    subtitle = "Tüm eklentilere tek süre sınırı uygula",
                    checked = srv.sameSearchTimeForAll,
                    palette = palette,
                    onCheckedChange = settingsViewModel::setSameSearchTimeForAll
                )
                KizakuMintDivider(palette)
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    KizakuMintSliderRow(
                        title = "Genel arama zaman aşımı",
                        subtitle = "Yayın ararken kaynak başına bekleme sınırı",
                        valueLabel = "${srv.globalSearchTimeoutSec}s",
                        value = srv.globalSearchTimeoutSec.toFloat(),
                        valueRange = 5f..45f,
                        palette = palette,
                        onValueChange = { v -> settingsViewModel.setGlobalSearchTimeoutSec(v.roundToInt()) }
                    )
                    Text("Başlatma modu", color = palette.inkPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlaybackStartMode.entries.forEach { mode ->
                            KizakuMintChoicePill(
                                label = mode.displayName,
                                selected = srv.playbackStartMode == mode,
                                palette = palette,
                                onClick = { settingsViewModel.setPlaybackStartMode(mode) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Live GitHub Updates Dashboard (Extra #4):
 * - Displays Total Download count, Stars, Current vs Latest version & Check Update CTA
 * - Displays Structured Release Changelog (Added / Fixed / Changed) + per-release downloads
 * - Displays Full Recent GitHub Commit History from darknesslord19/Dreamtv
 */
@Composable
private fun UpdatesSettingsContent(
    settings: AnisuUiRedesignSettings,
    appVersionName: String,
    overview: AppUpdatesOverview?,
    isLoadingOverview: Boolean,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onCheckNow: () -> Unit,
    onRefreshOverview: () -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit
) {
    val sys = settings.systemAndBackup
    val numFmt = remember { NumberFormat.getIntegerInstance(Locale.US) }

    LaunchedEffect(Unit) {
        if (overview == null && !isLoadingOverview) {
            onRefreshOverview()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Live Release & Download Stats Card
        item {
            SettingsSectionLabel("SÜRÜM VE İNDİRME İSTATİSTİKLERİ")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("DreamTV $appVersionName", color = KestrelTheme.colors.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = overview?.latestVersion?.takeIf { it.isNotBlank() }?.let { "GitHub'daki son sürüm: $it" }
                                    ?: "darknesslord19/Dreamtv",
                                color = KestrelTheme.colors.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                        IconButton(onClick = onRefreshOverview) {
                            Icon(Icons.Outlined.Refresh, "GitHub istatistiklerini yenile", tint = accent)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatBadgeBox(
                            icon = Icons.Outlined.Download,
                            value = if (overview != null) numFmt.format(overview.totalDownloads) else "—",
                            label = "İndirme",
                            accent = accent,
                            modifier = Modifier.weight(1f)
                        )
                        StatBadgeBox(
                            icon = Icons.Outlined.History,
                            value = if (overview != null) "${overview.commits.size}" else "—",
                            label = "İşlemeler",
                            accent = accent,
                            modifier = Modifier.weight(1f)
                        )
                        StatBadgeBox(
                            icon = Icons.Outlined.Star,
                            value = if (overview != null) numFmt.format(overview.repoStars) else "—",
                            label = "Yıldız",
                            accent = accent,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accent)
                            .clickable(onClick = onCheckNow),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("APK güncellemesini denetle", color = onAccent, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 2. Update Preferences
        item {
            SettingsSectionLabel("GÜNCELLEME KANALI")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column {
                    SettingsToggleRow("Otomatik denetim", "Açılışta GitHub sürümlerini denetle", sys.automaticUpdateCheck, accent) { v ->
                        onUpdate { it.copy(systemAndBackup = it.systemAndBackup.copy(automaticUpdateCheck = v)) }
                    }
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsToggleRow("Gecelik sürümler", "Ön sürüm ve beta derlemelerini dahil et", sys.nightlyUpdates, accent) { v ->
                        onUpdate { it.copy(systemAndBackup = it.systemAndBackup.copy(nightlyUpdates = v)) }
                    }
                    HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                    SettingsToggleRow("Güncelleme bildirimleri", "Yeni DreamTV APK'sı yayınlanınca haber ver", sys.updateNotificationsEnabled, accent) { v ->
                        onUpdate { it.copy(systemAndBackup = it.systemAndBackup.copy(updateNotificationsEnabled = v)) }
                    }
                }
            }
        }

        // 3. Loading indicator
        if (isLoadingOverview && overview == null) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = accent, strokeWidth = 2.5.dp)
                }
            }
        }

        // 4. Structured Changelog (Added / Fixed / Changed + per-release downloads)
        if (overview != null && overview.releases.isNotEmpty()) {
            item { SettingsSectionLabel("DEĞİŞİKLİK GÜNLÜĞÜ") }
            items(overview.releases.take(6), key = { it.tagName }) { rel ->
                AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(rel.title, color = KestrelTheme.colors.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
                                Text("${rel.tagName} · ${rel.publishedAt}", color = KestrelTheme.colors.textSecondary, fontSize = 12.sp)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.16f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "${numFmt.format(rel.downloadCount)} dl",
                                    color = accent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (rel.addedNotes.isNotEmpty()) {
                            ChangelogGroup(label = "EKLENDİ", badgeColor = Color(0xFF22C55E), lines = rel.addedNotes)
                        }
                        if (rel.fixedNotes.isNotEmpty()) {
                            ChangelogGroup(label = "DÜZELTİLDİ", badgeColor = Color(0xFF38BDF8), lines = rel.fixedNotes)
                        }
                        if (rel.changedNotes.isNotEmpty()) {
                            ChangelogGroup(label = "DEĞİŞTİ", badgeColor = Color(0xFFF59E0B), lines = rel.changedNotes)
                        }
                        if (rel.addedNotes.isEmpty() && rel.fixedNotes.isEmpty() && rel.changedNotes.isEmpty() && rel.rawBody.isNotBlank()) {
                            Text(
                                text = rel.rawBody.take(360),
                                color = KestrelTheme.colors.textPrimary.copy(alpha = 0.85f),
                                fontSize = 13.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            }
        }

        // 5. Recent GitHub Commits
        if (overview != null && overview.commits.isNotEmpty()) {
            item { SettingsSectionLabel("SON İŞLEMELER (darknesslord19/Dreamtv)") }
            item {
                AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        overview.commits.forEachIndexed { idx, commit ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(accent.copy(alpha = 0.16f))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = commit.sha,
                                        color = accent,
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = commit.message,
                                        color = KestrelTheme.colors.textPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = "${commit.author} · ${commit.dateLabel}",
                                        color = KestrelTheme.colors.textSecondary,
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                            if (idx < overview.commits.lastIndex) {
                                HorizontalDivider(color = KestrelTheme.colors.borderSubtle)
                            }
                        }
                    }
                }
            }
        }
    }

    AnisuFrostedTopBar(title = "Güncellemeler ve Değişiklikler", onBack = onBack, blurSettings = settings.frostedBlur)
}

@Composable
private fun StatBadgeBox(
    icon: ImageVector,
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(KestrelTheme.colors.surfaceLow)
            .border(1.dp, KestrelTheme.colors.borderSubtle, RoundedCornerShape(14.dp))
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
        Text(value, color = KestrelTheme.colors.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, color = KestrelTheme.colors.textSecondary, fontSize = 11.5.sp)
    }
}

@Composable
private fun ChangelogGroup(label: String, badgeColor: Color, lines: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(badgeColor.copy(alpha = 0.16f))
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(label, color = badgeColor, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
        }
        lines.forEach { note ->
            Text(
                text = "• $note",
                color = KestrelTheme.colors.textPrimary.copy(alpha = 0.84f),
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun SystemDiagnosticsContent(
    settings: AnisuUiRedesignSettings,
    accent: Color,
    onBack: () -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sys = settings.systemAndBackup
    var logPreview by remember { mutableStateOf("Loading logs & crash report...") }
    var hasCrash by remember { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }
    var refreshNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(refreshNonce) {
        KestrelCrashAndLogcatManager.markCrashSeen(context)
        val (crashExists, preview) = withContext(Dispatchers.IO) {
            KestrelCrashAndLogcatManager.readLatestCrash(context).isNotBlank() to
                KestrelCrashAndLogcatManager.readPreviewText(context)
        }
        hasCrash = crashExists
        logPreview = preview
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SettingsSectionLabel("TANILAMA VE GÜNLÜKLER")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsToggleRow(
                        title = "Yerel günlük tut",
                        subtitle = "Bu cihazdaki çökme, eklenti ve oynatıcı hatalarını kaydet",
                        checked = sys.keepLocalLogs,
                        accent = accent,
                        onCheckedChange = { v ->
                            KestrelCrashAndLogcatManager.setKeepLocalLogs(context, v)
                            onUpdate { it.copy(systemAndBackup = it.systemAndBackup.copy(keepLocalLogs = v)) }
                        },
                        innerPadding = false
                    )
                    if (hasCrash) {
                        Text(
                            text = "Önceki oturumdan bir çökme raporu var — aşağıdan paylaş veya kaydet.",
                            color = Color(0xFFFFB74D),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent)
                                .clickable(enabled = !isExporting) {
                                    isExporting = true
                                    scope.launch {
                                        runCatching {
                                            val file = withContext(Dispatchers.IO) {
                                                KestrelCrashAndLogcatManager.exportFullLogcatBundle(context)
                                            }
                                            KestrelCrashAndLogcatManager.shareLogFile(context, file)
                                        }.onFailure { err ->
                                            Toast.makeText(context, "Export failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                        }
                                        isExporting = false
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isExporting) "Exporting..." else "Share Logcat File",
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(KestrelTheme.colors.surfaceLow)
                                .border(1.dp, KestrelTheme.colors.borderSubtle, RoundedCornerShape(14.dp))
                                .clickable(enabled = !isExporting) {
                                    isExporting = true
                                    scope.launch {
                                        runCatching {
                                            val savedPath = withContext(Dispatchers.IO) {
                                                val file = KestrelCrashAndLogcatManager.exportFullLogcatBundle(context)
                                                KestrelCrashAndLogcatManager.saveLogToDownloads(context, file)
                                            }
                                            Toast.makeText(context, "Saved to $savedPath", Toast.LENGTH_LONG).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, "Save failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                        }
                                        isExporting = false
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "İndirilenlere Kaydet",
                                color = KestrelTheme.colors.textPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(KestrelTheme.colors.surfaceLow)
                                .clickable {
                                    val ok = KestrelCrashAndLogcatManager.copyLatestCrashToClipboard(context)
                                    Toast.makeText(
                                        context,
                                        if (ok) "Crash/log text copied" else "No logs to copy",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Günlüğü Kopyala", color = KestrelTheme.colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(KestrelTheme.colors.surfaceLow)
                                .clickable { refreshNonce++ },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Yenile", color = KestrelTheme.colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFF43F5E).copy(alpha = 0.14f))
                                .clickable {
                                    KestrelCrashAndLogcatManager.clearAllLogs(context)
                                    refreshNonce++
                                    Toast.makeText(context, "Cleared local logs", Toast.LENGTH_SHORT).show()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Temizle", color = Color(0xFFF43F5E), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
        item {
            SettingsSectionLabel("LIVE LOGCAT & CRASH PREVIEW")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                val hScroll = rememberScrollState()
                Text(
                    text = logPreview,
                    color = KestrelTheme.colors.textPrimary.copy(alpha = 0.88f),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScroll)
                        .padding(14.dp)
                )
            }
        }
    }

    AnisuFrostedTopBar(title = "Sistem", onBack = onBack, blurSettings = settings.frostedBlur)
}

@Composable
private fun BackupSettingsContent(
    settings: AnisuUiRedesignSettings,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onCreateBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onClearCache: () -> Unit,
    onUpdate: ((AnisuUiRedesignSettings) -> AnisuUiRedesignSettings) -> Unit
) {
    val sys = settings.systemAndBackup
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SettingsSectionLabel("VERİ VE ÖNBELLEK")
            AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsToggleRow(
                        title = "Otomatik yedek",
                        subtitle = "Son yedek: ${sys.lastBackupLabel}",
                        checked = sys.autoBackupEnabled,
                        accent = accent,
                        onCheckedChange = { v -> onUpdate { it.copy(systemAndBackup = it.systemAndBackup.copy(autoBackupEnabled = v)) } },
                        innerPadding = false
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent)
                                .clickable(onClick = onCreateBackup),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Yedek oluştur", color = onAccent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(KestrelTheme.colors.surfaceLow)
                                .clickable(onClick = onRestoreBackup),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("Geri yükle", color = KestrelTheme.colors.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFFF43F5E).copy(alpha = 0.16f))
                            .clickable(onClick = onClearCache),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Resim ve ayrıntı önbelleğini temizle", color = Color(0xFFF43F5E), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                }
            }
        }
    }

    AnisuFrostedTopBar(title = "Yedekle", onBack = onBack, blurSettings = settings.frostedBlur)
}

@Composable
private fun SimpleInfoPage(
    title: String,
    body: String,
    settings: AnisuUiRedesignSettings,
    onBack: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().padding(top = 100.dp, start = 16.dp, end = 16.dp)) {
        AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
            Text(body, color = KestrelTheme.colors.textPrimary.copy(alpha = 0.85f), fontSize = 14.5.sp, lineHeight = 22.sp, modifier = Modifier.padding(18.dp))
        }
    }
    AnisuFrostedTopBar(title = title, onBack = onBack, blurSettings = settings.frostedBlur)
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        color = KestrelTheme.colors.textSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.9.sp,
        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = KestrelTheme.colors.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = KestrelTheme.colors.textSecondary, fontSize = 12.5.sp, lineHeight = 16.sp)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = KestrelTheme.colors.textMuted)
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    innerPadding: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(if (innerPadding) 16.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = KestrelTheme.colors.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = KestrelTheme.colors.textSecondary, fontSize = 12.5.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.width(12.dp))
        AuraToggleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            accent = accent
        )
    }
}

@Composable
private fun AuraChoicePill(
    label: String,
    selected: Boolean,
    accent: Color,
    onAccent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent else KestrelTheme.colors.surface.copy(alpha = if (KestrelTheme.colors.isLightTheme) 0.9f else 0.45f))
            .border(
                width = 1.dp,
                color = if (selected) accent else KestrelTheme.colors.borderSubtle,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            color = if (selected) onAccent else KestrelTheme.colors.textPrimary.copy(alpha = 0.88f),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun ColorDot(hex: Long, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(Color(hex))
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) KestrelTheme.colors.textPrimary else KestrelTheme.colors.borderSubtle,
                shape = CircleShape
            )
            .clickable(onClick = onClick)
    )
}

@Composable
private fun LabeledSliderRow(
    title: String,
    subtitle: String?,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = KestrelTheme.colors.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                if (subtitle != null) {
                    Text(subtitle, color = KestrelTheme.colors.textSecondary, fontSize = 12.sp)
                }
            }
            Text(valueLabel, color = KestrelTheme.colors.textPrimary.copy(alpha = 0.85f), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(thumbColor = if (KestrelTheme.colors.isLightTheme) accent else Color.White, activeTrackColor = accent)
        )
    }
}

@Composable
private fun SwatchCircle(
    swatch: AnisuColorSwatch,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(swatch.accentBrush())
            .border(
                width = if (selected) 2.5.dp else 1.dp,
                color = if (selected) KestrelTheme.colors.textPrimary else KestrelTheme.colors.borderSubtle,
                shape = CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Icon(Icons.Rounded.Check, null, tint = swatch.onPrimaryColor(), modifier = Modifier.size(18.dp))
        }
    }
}

private val PlayerOrientationMode.displayName: String
    get() = when (this) {
        PlayerOrientationMode.LANDSCAPE -> "Yatay"
        PlayerOrientationMode.AUTO -> "Otomatik döndür"
    }

private val PlaybackStartMode.displayName: String
    get() = when (this) {
        PlaybackStartMode.FIRST_FOUND -> "İlk bulunan"
        PlaybackStartMode.WAIT_FOR_MORE -> "Daha fazlasını bekle"
    }


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuraStremioAddonsPage(
    settings: AnisuUiRedesignSettings,
    state: SettingsUiState,
    accent: Color,
    onAccent: Color,
    onBack: () -> Unit,
    onInputChanged: (String) -> Unit,
    onInstallAddon: () -> Unit,
    onRefreshAddon: (String) -> Unit,
    onOpenSettings: (PluginMetadata) -> Unit,
    onToggleEnabled: (String, Boolean) -> Unit,
    onDeleteAddon: (String) -> Unit,
    onDismissBanner: () -> Unit
) {
    val addons = state.stremioAddons
    val activeCount = addons.count { it.isEnabled }
    val typeCount = addons.flatMap { it.tvTypes }.distinct().size
    val addonInput = state.actions.addonInput
    var selectedAddonForInfo by remember { mutableStateOf<PluginMetadata?>(null) }
    var pendingDeleteAddon by remember { mutableStateOf<PluginMetadata?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 76.dp, start = 16.dp, end = 16.dp, bottom = 112.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!state.actions.bannerMessage.isNullOrBlank()) {
                item(key = "aura_addons_banner") {
                    AnisuFrostedCard(
                        blurSettings = settings.frostedBlur,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                if (state.actions.bannerIsError) Color(0xFFFB7185) else accent.copy(alpha = 0.5f),
                                RoundedCornerShape(22.dp)
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = state.actions.bannerMessage,
                                color = if (state.actions.bannerIsError) Color(0xFFE11D48) else KestrelTheme.colors.textPrimary,
                                fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissBanner,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Kapat",
                                    tint = KestrelTheme.colors.textSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            item(key = "aura_addons_overview") {
                SettingsSectionLabel("OVERVIEW")
                AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AddonOverviewStatColumn(addons.size.toString(), "Eklentiler", Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(32.dp)
                                .background(KestrelTheme.colors.borderSubtle)
                        )
                        AddonOverviewStatColumn(activeCount.toString(), "Active", Modifier.weight(1f))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(32.dp)
                                .background(KestrelTheme.colors.borderSubtle)
                        )
                        AddonOverviewStatColumn(typeCount.toString(), "Türler", Modifier.weight(1f))
                    }
                }
            }

            item(key = "aura_add_addon") {
                SettingsSectionLabel("STREMIO EKLENTİSİ EKLE")
                AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = addonInput,
                            onValueChange = onInputChanged,
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = "https://.../manifest.json or stremio://",
                                    color = KestrelTheme.colors.textMuted,
                                    fontSize = 13.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                if (addonInput.isNotBlank() && !state.actions.isAddingAddon) onInstallAddon()
                            }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = KestrelTheme.colors.textPrimary,
                                unfocusedTextColor = KestrelTheme.colors.textPrimary,
                                focusedBorderColor = accent,
                                unfocusedBorderColor = KestrelTheme.colors.borderSubtle,
                                focusedContainerColor = KestrelTheme.colors.surfaceLow,
                                unfocusedContainerColor = KestrelTheme.colors.surfaceLow,
                                cursorColor = accent
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        val canInstall = addonInput.isNotBlank() && !state.actions.isAddingAddon
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (canInstall) accent else KestrelTheme.colors.surfaceLow)
                                .clickable(enabled = canInstall, onClick = onInstallAddon),
                            contentAlignment = Alignment.Center
                        ) {
                            if (state.actions.isAddingAddon) {
                                CircularProgressIndicator(
                                    color = onAccent,
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = "Eklentiyi Kur",
                                    color = if (canInstall) onAccent else KestrelTheme.colors.textMuted,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            item(key = "aura_installed_addons_label") {
                SettingsSectionLabel("KURULU EKLENTİLER")
            }

            if (addons.isEmpty()) {
                item(key = "aura_addons_empty") {
                    AnisuFrostedCard(blurSettings = settings.frostedBlur, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Kurulu Stremio eklentisi yok. Yukarıya manifest adresi yapıştır veya Depolara Gözat'tan kur.",
                            color = KestrelTheme.colors.textSecondary,
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(addons, key = { it.id }) { addon ->
                    val isRefreshing = addon.repoId in state.actions.refreshingRepoIds
                    val isSettingsLoading = addon.id in state.actions.loadingSettingsPluginIds
                    AnisuFrostedCard(
                        blurSettings = settings.frostedBlur,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { selectedAddonForInfo = addon }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val addonIconUrl = remember(addon.iconUrl) {
                                    KestrelImageLoading.normalizeImageUrl(addon.iconUrl)
                                }
                                val addonIconFallback: @Composable () -> Unit = {
                                    Icon(
                                        imageVector = Icons.Outlined.Extension,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (addonIconUrl != null) {
                                        SubcomposeAsyncImage(
                                            model = addonIconUrl,
                                            contentDescription = addon.displayName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize(),
                                            loading = { addonIconFallback() },
                                            error = { addonIconFallback() },
                                            success = { SubcomposeAsyncImageContent() }
                                        )
                                    } else {
                                        addonIconFallback()
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = addon.displayName,
                                        color = KestrelTheme.colors.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Sürüm ${formatStremioAddonVersion(addon.version)}",
                                        color = KestrelTheme.colors.textSecondary,
                                        fontSize = 12.5.sp
                                    )
                                }
                                AuraToggleSwitch(
                                    checked = addon.isEnabled,
                                    accent = accent,
                                    onCheckedChange = { enabled -> onToggleEnabled(addon.id, enabled) }
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onRefreshAddon(addon.repoId) },
                                    enabled = !isRefreshing
                                ) {
                                    if (isRefreshing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = accent
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.Refresh,
                                            contentDescription = "Eklentiyi yenile",
                                            tint = accent
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onOpenSettings(addon) },
                                    enabled = !isSettingsLoading
                                ) {
                                    if (isSettingsLoading) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = KestrelTheme.colors.textPrimary
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.Settings,
                                            contentDescription = "Eklenti ayarları",
                                            tint = KestrelTheme.colors.textPrimary
                                        )
                                    }
                                }
                                IconButton(onClick = { pendingDeleteAddon = addon }) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Eklentiyi kaldır",
                                        tint = Color(0xFFFB7185)
                                    )
                                }
                            }

                            HorizontalDivider(color = KestrelTheme.colors.borderSubtle)

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                AddonMetaChip(if (addon.isEnabled) "Active" else "Disabled")
                                AddonMetaChip("v${formatStremioAddonVersion(addon.version)}")
                                if (addon.id in state.configurablePluginIds || addon.repoType == RepoType.STREMIO) {
                                    AddonMetaChip("Ayarlanabilir")
                                }
                                addon.tvTypes.take(3).forEach { tag ->
                                    AddonMetaChip(tag)
                                }
                            }

                            if (addon.description.isNotBlank()) {
                                Text(
                                    text = addon.description,
                                    color = KestrelTheme.colors.textSecondary,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        AnisuFrostedTopBar(
            title = "Stremio Eklentileri",
            onBack = onBack,
            blurSettings = settings.frostedBlur
        )

        val liveInfoAddon = selectedAddonForInfo?.let { target ->
            addons.firstOrNull { it.id == target.id } ?: target
        }
        if (liveInfoAddon != null) {
            AuraPluginInfoOverlay(
                info = liveInfoAddon.toAuraPluginInfo(
                    repoName = state.repoNameById[liveInfoAddon.repoId] ?: "Stremio Kataloğu"
                ),
                isBusy = liveInfoAddon.repoId in state.actions.refreshingRepoIds,
                isInstalled = true,
                isConfigurable = liveInfoAddon.id in state.configurablePluginIds || liveInfoAddon.repoType == RepoType.STREMIO,
                onDismiss = { selectedAddonForInfo = null },
                onPrimaryAction = {
                    selectedAddonForInfo = null
                    pendingDeleteAddon = liveInfoAddon
                },
                onConfigure = {
                    selectedAddonForInfo = null
                    onOpenSettings(liveInfoAddon)
                },
                onTest = {
                    onRefreshAddon(liveInfoAddon.repoId)
                }
            )
        }

        pendingDeleteAddon?.let { target ->
            KestrelDeleteConfirmDialog(
                title = "Eklenti silinsin mi?",
                message = "${target.displayName} silinsin mi?",
                onConfirm = {
                    pendingDeleteAddon = null
                    onDeleteAddon(target.repoId)
                },
                onDismiss = { pendingDeleteAddon = null }
            )
        }
    }
}

private fun formatStremioAddonVersion(raw: Int): String = when {
    raw >= 10000 -> "${raw / 10000}.${(raw / 100) % 100}.${raw % 100}"
    raw >= 100 -> "${raw / 100}.${raw % 100}.0"
    raw > 0 -> "0.0.$raw"
    else -> "0.x"
}

@Composable
private fun AddonOverviewStatColumn(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = value,
            color = KestrelTheme.colors.textPrimary,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            color = KestrelTheme.colors.textSecondary,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun AddonMetaChip(label: String) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(KestrelTheme.colors.surfaceLow)
            .border(0.75.dp, KestrelTheme.colors.borderSubtle, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = KestrelTheme.colors.textPrimary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

