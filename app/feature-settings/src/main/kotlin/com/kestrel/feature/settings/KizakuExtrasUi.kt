// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SportsKabaddi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kestrel.core.debrid.DebridManager
import com.kestrel.core.debrid.DebridProvider
import com.kestrel.core.designsystem.KestrelTheme
import com.kestrel.core.designsystem.WithoutPlatformOverscroll
import com.kestrel.core.designsystem.kestrelNavClearance
import com.kestrel.core.designsystem.kestrelSettingsGlass
import com.kestrel.core.designsystem.rememberKestrelFling
import com.kestrel.core.designsystem.tvFocusable
import com.kestrel.core.preferences.KizakuExtrasStore
import com.kestrel.core.transfer.QrExtensionTransferServer
import com.kestrel.core.transfer.TransferredExtensionPayload
import com.kestrel.data.integrations.DiscordNowPlaying
import com.kestrel.data.integrations.KizakuIntegrationsClient
import com.kestrel.data.repository.DefaultMangaRepositories
import com.kestrel.domain.repository.ExtensionRepository
import com.kestrel.domain.repository.MangaRepository
import com.kestrel.pluginhost.compat.ProviderCompatGuard
import com.kestrel.pluginhost.compat.SourceHealthState
import com.kestrel.pluginhost.mirutime.MiruTimeLanguageIndex
import com.kestrel.pluginhost.mirutime.MiruTimePlugin
import com.kestrel.pluginhost.mirutime.MiruTimeYamlRepoParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltViewModel
class KizakuExtrasHubViewModel @Inject constructor(
    val okHttpClient: OkHttpClient,
    private val extensionRepository: ExtensionRepository,
    private val mangaRepository: MangaRepository
) : ViewModel() {

    fun importTransferredUrls(
        payload: TransferredExtensionPayload,
        onDone: (String) -> Unit
    ) {
        viewModelScope.launch {
            var added = 0
            val eco = payload.ecosystem.lowercase()
            val preferManga = eco in setOf("mirutime", "aniyomi", "mihon", "lnreader", "novelsourcery")
            for (url in payload.repoUrls) {
                val res = if (preferManga || url.endsWith(".yaml", true) || url.endsWith(".yml", true)) {
                    mangaRepository.addRepository(url)
                } else {
                    extensionRepository.addRepository(url)
                }
                if (res.isSuccess) {
                    added++
                } else if (!preferManga) {
                    if (mangaRepository.addRepository(url).isSuccess) added++
                }
            }
            onDone("Imported $added of ${payload.repoUrls.size} repository URL(s) from ${payload.sentFromDevice}")
        }
    }

    fun installMiruTimeRepo(url: String, onDone: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val result = mangaRepository.addRepository(url)
            onDone(result.map { "${it.name} added" }.recoverCatching { throw it })
        }
    }
}

@Composable
fun KizakuExtrasStudioPage(
    isTv: Boolean,
    onBack: () -> Unit,
    onOpenWrestling: () -> Unit = {},
    viewModel: KizakuExtrasHubViewModel = hiltViewModel()
) = RepoThemeScopeHost { headerTextColor, headerSubtextColor ->
    val navClearance = kestrelNavClearance()
    var showQrTransfer by remember { mutableStateOf(false) }
    var showMiruBrowser by remember { mutableStateOf(false) }
    var showHealthGuard by remember { mutableStateOf(false) }

    WithoutPlatformOverscroll {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            flingBehavior = rememberKestrelFling(),
            contentPadding = PaddingValues(
                start = if (isTv) 32.dp else 16.dp,
                end = if (isTv) 32.dp else 16.dp,
                bottom = navClearance + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "extras_header") {
                KestrelSubPageHeader(
                    title = "DreamTV Studio & Cloud",
                    subtitle = "Debrid, Telegram Hub, Jellyfin 12, Discord RPC, QR Transfer & MiruTime",
                    headerTextColor = headerTextColor,
                    headerSubtextColor = headerSubtextColor,
                    onBack = onBack
                )
            }

            item(key = "extras_launchers") {
                KizakuToolLauncherRow(
                    onOpenWrestling = onOpenWrestling,
                    onOpenQrTransfer = { showQrTransfer = true },
                    onOpenMiruTime = { showMiruBrowser = true },
                    onOpenProviderHealth = { showHealthGuard = true }
                )
            }

            item(key = "extras_cards") {
                KizakuExtrasAccountCards(okHttpClient = viewModel.okHttpClient)
            }
        }
    }

    if (showQrTransfer) {
        QrExtensionTransferDialog(
            onImportPayload = { payload, cb -> viewModel.importTransferredUrls(payload, cb) },
            onDismiss = { showQrTransfer = false }
        )
    }
    if (showMiruBrowser) {
        MiruTimeRepoBrowserDialog(
            okHttpClient = viewModel.okHttpClient,
            onInstallRepo = { url, cb -> viewModel.installMiruTimeRepo(url, cb) },
            onDismiss = { showMiruBrowser = false }
        )
    }
    if (showHealthGuard) {
        ProviderHealthGuardDialog(
            okHttpClient = viewModel.okHttpClient,
            onDismiss = { showHealthGuard = false }
        )
    }
}

@Composable
fun KizakuToolLauncherRow(
    onOpenWrestling: () -> Unit,
    onOpenQrTransfer: () -> Unit,
    onOpenMiruTime: () -> Unit,
    onOpenProviderHealth: () -> Unit
) {
    val colors = KestrelTheme.colors
    val liquid = KestrelTheme.liquidGlass
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .kestrelSettingsGlass(tokens = liquid, cornerRadius = 20.dp, elevated = true)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "DreamTV Tools & Studios",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            color = colors.textPrimary
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item("tool_cloud") {
                KestrelGlassPillButton(
                    label = "DreamTV Cloud · WWE",
                    icon = Icons.Outlined.Extension,
                    filled = true,
                    onClick = onOpenWrestling
                )
            }
            item("tool_qr") {
                KestrelGlassPillButton(
                    label = "QR Phone-to-TV Transfer",
                    icon = Icons.Outlined.QrCode2,
                    onClick = onOpenQrTransfer
                )
            }
            item("tool_miru") {
                KestrelGlassPillButton(
                    label = "MiruTime v2 Lua Browser",
                    icon = Icons.Outlined.Extension,
                    onClick = onOpenMiruTime
                )
            }
            item("tool_health") {
                KestrelGlassPillButton(
                    label = "Provider Health Guard",
                    icon = Icons.Outlined.HealthAndSafety,
                    onClick = onOpenProviderHealth
                )
            }
        }
    }
}

@Composable
fun KizakuExtrasAccountCards(
    okHttpClient: OkHttpClient
) {
    val context = LocalContext.current
    val colors = KestrelTheme.colors
    val liquid = KestrelTheme.liquidGlass
    val scope = rememberCoroutineScope()
    val saved = remember(context) { KizakuExtrasStore.get(context) }
    val extras by KizakuExtrasStore.state.collectAsState()

    val debridManager = remember(okHttpClient) { DebridManager(okHttpClient) }
    val integrationsClient = remember(okHttpClient) { KizakuIntegrationsClient(okHttpClient) }

    var selectedDebrid by remember(saved.activeDebridProvider) { mutableStateOf(saved.activeDebridProvider) }
    var debridKey by remember(selectedDebrid, saved.debridKeys) {
        mutableStateOf(extras.debridKeys[selectedDebrid].orEmpty())
    }
    var debridStatus by remember { mutableStateOf<String?>(null) }
    var isVerifyingDebrid by remember { mutableStateOf(false) }

    var tgToken by remember(saved.telegramBotToken) { mutableStateOf(saved.telegramBotToken) }
    var tgChatId by remember(saved.telegramChatId) { mutableStateOf(saved.telegramChatId) }
    var tgStatus by remember { mutableStateOf<String?>(null) }

    var jfUrl by remember(saved.jellyfin12Url) { mutableStateOf(saved.jellyfin12Url) }
    var jfUser by remember(saved.jellyfin12Username) { mutableStateOf(saved.jellyfin12Username) }
    var jfPass by remember { mutableStateOf("") }
    var jfStatus by remember { mutableStateOf<String?>(null) }
    var isBusyJf by remember { mutableStateOf(false) }



    var dcRelay by remember(saved.discordRelayUrl) { mutableStateOf(saved.discordRelayUrl) }
    var dcToken by remember(saved.discordBearerToken) { mutableStateOf(saved.discordBearerToken) }
    var dcEnabled by remember(saved.discordEnabled) { mutableStateOf(saved.discordEnabled) }
    var dcStatus by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1. Debrid Cloud Streaming
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .kestrelSettingsGlass(tokens = liquid, cornerRadius = 20.dp, elevated = true)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.CloudDone, contentDescription = null, tint = colors.accent)
                Column(modifier = Modifier.weight(1f)) {
                    Text("Debrid Cloud Streaming", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text(
                        text = if (extras.debridAccountLabel.isNotBlank()) {
                            "Active: ${extras.activeDebridProvider.displayName} (${extras.debridAccountLabel})"
                        } else {
                            "Real-Debrid · AllDebrid · Premiumize · TorBox instant cached magnet playback"
                        },
                        fontSize = 11.5.sp,
                        color = colors.textSecondary
                    )
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DebridProvider.entries, key = { it.name }) { provider ->
                    val active = selectedDebrid == provider
                    KestrelGlassPillButton(
                        label = provider.displayName,
                        icon = Icons.Outlined.Bolt,
                        filled = active,
                        onClick = {
                            selectedDebrid = provider
                            debridKey = extras.debridKeys[provider].orEmpty()
                            KizakuExtrasStore.setActiveDebridProvider(context, provider)
                        }
                    )
                }
            }
            OutlinedTextField(
                value = debridKey,
                onValueChange = { debridKey = it },
                label = { Text("${selectedDebrid.displayName} API Anahtarı") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        scope.launch {
                            isVerifyingDebrid = true
                            debridManager.verifyAccount(selectedDebrid, debridKey)
                                .onSuccess { res ->
                                    val label = "${res.username} · ${res.statusMessage}".trim(' ', '·')
                                    KizakuExtrasStore.saveDebridKey(context, selectedDebrid, debridKey, label)
                                    debridStatus = "Verified ${selectedDebrid.displayName}: $label" +
                                        if (res.expirationIso.isNotBlank()) " (expires ${res.expirationIso.take(10)})" else ""
                                }
                                .onFailure { err ->
                                    debridStatus = "Not saved — ${err.message ?: "verification failed. Check API key."}"
                                }
                            isVerifyingDebrid = false
                        }
                    },
                    enabled = !isVerifyingDebrid,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) {
                    if (isVerifyingDebrid) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.onAccent)
                    else Text("Doğrula ve Kaydet", fontWeight = FontWeight.Bold)
                }
                debridStatus?.let {
                    Text(it, color = colors.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
                }
            }
        }

        // 2. Telegram Bot Movie Search
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .kestrelSettingsGlass(tokens = liquid, cornerRadius = 20.dp, elevated = true)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null, tint = colors.accent)
                Column {
                    Text("Telegram Bot ile Film Ara", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text("Used by the Telegram button inside Search (Phone & TV)", fontSize = 11.5.sp, color = colors.textSecondary)
                }
            }
            OutlinedTextField(
                value = tgToken,
                onValueChange = { tgToken = it },
                label = { Text("Bot Anahtarı") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
            OutlinedTextField(
                value = tgChatId,
                onValueChange = { tgChatId = it },
                label = { Text("Sohbet Kimliği") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        KizakuExtrasStore.saveTelegramBot(context, tgToken, tgChatId)
                        tgStatus = "Telegram Bot credentials saved"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) {
                    Text("Bot Ayarını Kaydet", fontWeight = FontWeight.Bold)
                }
                tgStatus?.let { Text(it, color = colors.textSecondary, fontSize = 12.sp) }
            }
        }

        // 3. Jellyfin 12 Direct Sign-In
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .kestrelSettingsGlass(tokens = liquid, cornerRadius = 20.dp, elevated = true)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Outlined.Dns, contentDescription = null, tint = colors.accent)
                Column {
                    Text("Jellyfin 12 Direct Auth", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text(
                        text = if (extras.jellyfin12Token.isNotBlank()) {
                            "Signed in: ${extras.jellyfin12Username} (v${extras.jellyfin12Version})"
                        } else {
                            "Authenticate directly to a Jellyfin 12 server"
                        },
                        fontSize = 11.5.sp,
                        color = colors.textSecondary
                    )
                }
            }
            OutlinedTextField(
                value = jfUrl,
                onValueChange = { jfUrl = it },
                label = { Text("Server URL (http://192.168.1.x:8096)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = jfUser,
                    onValueChange = { jfUser = it },
                    label = { Text("Kullanıcı adı") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.borderSubtle,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    )
                )
                OutlinedTextField(
                    value = jfPass,
                    onValueChange = { jfPass = it },
                    label = { Text("Parola") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.accent,
                        unfocusedBorderColor = colors.borderSubtle,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary
                    )
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        scope.launch {
                            isBusyJf = true
                            integrationsClient.signInJellyfin12(jfUrl, jfUser, jfPass)
                                .onSuccess { sess ->
                                    KizakuExtrasStore.saveJellyfin12Session(
                                        context, sess.serverUrl, jfUser, sess.userId, sess.accessToken, sess.serverVersion
                                    )
                                    jfStatus = "Connected to Jellyfin ${sess.serverVersion}"
                                }
                                .onFailure { err ->
                                    jfStatus = err.message ?: "Jellyfin login failed"
                                }
                            isBusyJf = false
                        }
                    },
                    enabled = !isBusyJf,
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) {
                    if (isBusyJf) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.onAccent)
                    else Text("Connect Jellyfin 12", fontWeight = FontWeight.Bold)
                }
                jfStatus?.let { Text(it, color = colors.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f)) }
            }
        }

        // 4. Discord Now Playing (MangaBaka moved to Settings > Integrations)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .kestrelSettingsGlass(tokens = liquid, cornerRadius = 20.dp, elevated = true)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Discord \"Now Playing\" Relay", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text("Broadcast watching status to a Discord RPC webhook relay", fontSize = 11.5.sp, color = colors.textSecondary)
                }
                Switch(checked = dcEnabled, onCheckedChange = { dcEnabled = it })
            }
            OutlinedTextField(
                value = dcRelay,
                onValueChange = { dcRelay = it },
                label = { Text("Relay Endpoint URL") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
            OutlinedTextField(
                value = dcToken,
                onValueChange = { dcToken = it },
                label = { Text("Bearer Token (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.accent,
                    unfocusedBorderColor = colors.borderSubtle,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary
                )
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        KizakuExtrasStore.saveDiscordRelay(context, dcRelay, dcToken, dcEnabled)
                        dcStatus = "Saved Discord Relay"
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) {
                    Text("Kaydet", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            KizakuExtrasStore.saveDiscordRelay(context, dcRelay, dcToken, dcEnabled)
                            integrationsClient.publishDiscordWebhookPresence(
                                relayEndpointUrl = dcRelay,
                                bearerToken = dcToken.ifBlank { null },
                                state = DiscordNowPlaying(
                                    title = "DreamTV TV Test",
                                    subtitle = "Ayarlardan bağlandı",
                                    mediaType = "movie",
                                    positionMs = 60_000L,
                                    durationMs = 1_800_000L
                                )
                            ).onSuccess { dcStatus = "Test presence sent!" }
                                .onFailure { dcStatus = it.message ?: "Relay failed" }
                        }
                    }
                ) {
                    Text("RPC'yi Dene", color = colors.textPrimary)
                }
                dcStatus?.let { Text(it, color = colors.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
fun QrExtensionTransferDialog(
    onImportPayload: (TransferredExtensionPayload, (String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = KestrelTheme.colors
    val clipboard = LocalClipboardManager.current
    val server = remember { QrExtensionTransferServer() }
    val payloads by server.receivedPayloads.collectAsState()
    var status by remember { mutableStateOf<String?>(null) }

    DisposableEffect(server) {
        server.start {}
        onDispose { server.stop() }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .widthIn(max = 560.dp)
                .heightIn(max = 600.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surfaceLow)
                .border(1.dp, colors.borderStrong, RoundedCornerShape(22.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.QrCode2, contentDescription = null, tint = colors.accent, modifier = Modifier.size(28.dp))
                    Column {
                        Text("Telefondan TV'ye Eklenti Aktarımı", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Text("Bu adresi telefon tarayıcında aç (aynı Wi-Fi)", fontSize = 11.5.sp, color = colors.textSecondary)
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Kapat", tint = colors.textSecondary)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = server.pairingUrl,
                    color = colors.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(server.pairingUrl))
                        status = "Pairing URL copied"
                    }
                ) {
                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy URL", tint = colors.textSecondary)
                }
            }

            status?.let { Text(it, color = colors.textSecondary, fontSize = 12.sp) }

            if (payloads.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Telefondan depo adresleri bekleniyor...",
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(payloads, key = { "${it.receivedAtMs}_${it.repoUrls.size}" }) { payload ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surface)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${payload.repoUrls.size} repo(s) · ${payload.ecosystem}",
                                    color = colors.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = payload.repoUrls.joinToString("\n"),
                                    color = colors.textSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Button(
                                onClick = {
                                    onImportPayload(payload) { msg -> status = msg }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                            ) {
                                Text("İçe Aktar", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MiruTimeRepoBrowserDialog(
    okHttpClient: OkHttpClient,
    onInstallRepo: (String, (Result<String>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = KestrelTheme.colors
    val scope = rememberCoroutineScope()
    val parser = remember(okHttpClient) { MiruTimeYamlRepoParser(okHttpClient) }

    var isLoading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var languages by remember { mutableStateOf<List<MiruTimeLanguageIndex>>(emptyList()) }
    var selectedLang by remember { mutableStateOf<MiruTimeLanguageIndex?>(null) }
    var plugins by remember { mutableStateOf<List<MiruTimePlugin>>(emptyList()) }

    LaunchedEffect(Unit) {
        isLoading = true
        parser.fetchRootManifest(DefaultMangaRepositories.MIRUTIME_MIRRORS)
            .onSuccess { manifest ->
                languages = manifest.languages
                val first = manifest.languages.firstOrNull { it.code.equals("en", true) }
                    ?: manifest.languages.firstOrNull()
                selectedLang = first
                if (first != null) {
                    plugins = parser.fetchLanguagePlugins(first).getOrDefault(emptyList())
                }
                isLoading = false
            }
            .onFailure { err ->
                error = err.message ?: "Failed to load MiruTime index"
                isLoading = false
            }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 640.dp)
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surfaceLow)
                .border(1.dp, colors.borderStrong, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("MiruTime v2 Lua Repository", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                    Text("Official HnDK0/external-sources v2 YAML index", fontSize = 11.5.sp, color = colors.textSecondary)
                }
                Button(
                    onClick = {
                        onInstallRepo(DefaultMangaRepositories.MIRUTIME_OFFICIAL_V2_URL) { res ->
                            status = res.getOrElse { it.message ?: "Install failed" }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent)
                ) {
                    Text("Depoyu Kur", fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Kapat", tint = colors.textSecondary)
                }
            }

            status?.let { Text(it, color = colors.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            error?.let { Text(it, color = Color(0xFFFCA5A5), fontSize = 12.sp) }

            if (languages.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(languages, key = { it.code }) { lang ->
                        val active = lang.code == selectedLang?.code
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) colors.accent else colors.surface)
                                .tvFocusable(
                                    shape = CircleShape,
                                    focusedScale = 1.04f,
                                    focusedBorderColor = Color.White,
                                    unfocusedBorderColor = colors.borderSubtle,
                                    onClick = {
                                        selectedLang = lang
                                        scope.launch {
                                            isLoading = true
                                            plugins = parser.fetchLanguagePlugins(lang).getOrDefault(emptyList())
                                            isLoading = false
                                        }
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "${lang.name} (${lang.code})",
                                color = if (active) colors.onAccent else colors.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            if (isLoading) {
                Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.accent)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(plugins, key = { it.id }) { p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surface)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.name, color = colors.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "${p.contentType} · v${p.version} · ${p.language}",
                                    color = colors.textSecondary,
                                    fontSize = 11.5.sp
                                )
                            }
                            Text(p.id, color = colors.textMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProviderHealthGuardDialog(
    okHttpClient: OkHttpClient? = null,
    onDismiss: () -> Unit
) {
    val colors = KestrelTheme.colors
    val scope = rememberCoroutineScope()
    val entries by ProviderCompatGuard.healthFlow.collectAsState()
    val isProbing by ProviderCompatGuard.isProbing.collectAsState()
    var filterState by remember { mutableStateOf("ALL") }
    val summary = remember(entries) { ProviderCompatGuard.summarize(entries) }
    val filteredEntries = remember(entries, filterState) {
        when (filterState) {
            "HEALTHY" -> entries.filter { it.state == SourceHealthState.HEALTHY }
            "SLOW" -> entries.filter { it.state == SourceHealthState.SLOW }
            "DEGRADED" -> entries.filter { it.state == SourceHealthState.DEGRADED }
            "OFFLINE" -> entries.filter { it.state == SourceHealthState.OFFLINE || it.state == SourceHealthState.UNSUPPORTED }
            else -> entries
        }
    }

    LaunchedEffect(okHttpClient) {
        if (okHttpClient != null && entries.isEmpty()) {
            ProviderCompatGuard.probeEndpoints(okHttpClient)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 660.dp)
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surfaceLow)
                .border(1.dp, colors.borderStrong, RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.HealthAndSafety, contentDescription = null, tint = colors.accent)
                    Column {
                        Text("Provider Health Guard", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                        Text("Live reachability, latency, HTTP status & cooldowns", fontSize = 11.5.sp, color = colors.textSecondary)
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (okHttpClient != null) {
                        TextButton(
                            enabled = !isProbing,
                            onClick = { scope.launch { ProviderCompatGuard.probeEndpoints(okHttpClient) } }
                        ) {
                            if (isProbing) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = colors.accent)
                            } else {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.accent)
                            }
                            Spacer(Modifier.size(4.dp))
                            Text(if (isProbing) "Checking..." else "Probe All", color = colors.accent)
                        }
                    }
                    TextButton(onClick = { ProviderCompatGuard.resetCooldowns() }) {
                        Text("Sıfırla", color = colors.textSecondary)
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Kapat", tint = colors.textSecondary)
                    }
                }
            }

            // Live summary counters
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    Triple("Online", summary.healthy, Color(0xFF4ADE80)) to "HEALTHY",
                    Triple("Slow", summary.slow, Color(0xFFFBBF24)) to "SLOW",
                    Triple("Degraded", summary.degraded, Color(0xFFFB923C)) to "DEGRADED",
                    Triple("Offline", summary.offline + summary.unsupported, Color(0xFFF87171)) to "OFFLINE"
                ).forEach { (meta, key) ->
                    val selected = filterState == key
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) meta.third.copy(alpha = 0.18f) else colors.surface)
                            .border(1.dp, if (selected) meta.third else colors.borderSubtle, RoundedCornerShape(12.dp))
                            .clickable { filterState = if (selected) "ALL" else key }
                            .padding(vertical = 8.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(meta.second.toString(), color = meta.third, fontSize = 16.sp, fontWeight = FontWeight.Black)
                        Text(meta.first, color = colors.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (filteredEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surface)
                        .padding(18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isProbing) "Running live reachability probes..." else "No providers match this health filter yet. Tap Probe All to run live checks.",
                        color = colors.textSecondary,
                        fontSize = 13.sp
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredEntries, key = { it.providerId }) { e ->
                        val stateColor = when (e.state) {
                            SourceHealthState.HEALTHY -> Color(0xFF4ADE80)
                            SourceHealthState.SLOW -> Color(0xFFFBBF24)
                            SourceHealthState.DEGRADED -> Color(0xFFFB923C)
                            SourceHealthState.TIMEOUT -> Color(0xFFFB923C)
                            SourceHealthState.AUTH_FAILED -> Color(0xFFF87171)
                            SourceHealthState.INVALID_RESPONSE -> Color(0xFFE879F9)
                            SourceHealthState.OFFLINE, SourceHealthState.UNSUPPORTED -> Color(0xFFF87171)
                        }
                        val httpLabel = e.lastHttpCode?.let { " · HTTP $it" }.orEmpty()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surface)
                                .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(e.providerName, color = colors.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "${e.ecosystem} · ${e.language} · ${e.lastLatencyMs}ms$httpLabel · ok:${e.successCount} err:${e.failureCount}",
                                    color = colors.textSecondary,
                                    fontSize = 11.sp
                                )
                                e.lastError?.let {
                                    Text(it, color = stateColor, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            Text(
                                text = e.state.name,
                                color = stateColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

