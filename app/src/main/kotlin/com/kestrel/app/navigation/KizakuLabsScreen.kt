// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.app.navigation

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.SportsMma
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kestrel.core.debrid.DebridManager
import com.kestrel.core.debrid.DebridProvider
import com.kestrel.core.designsystem.KestrelTheme
import com.kestrel.core.designsystem.SourceAppIcon
import com.kestrel.core.designsystem.SourceAppIcons
import com.kestrel.core.designsystem.kestrelSettingsGlass
import com.kestrel.core.designsystem.tvFocusable
import com.kestrel.core.preferences.KizakuExtrasStore
import com.kestrel.core.transfer.QrExtensionTransferServer
import com.kestrel.data.integrations.DiscordNowPlaying
import com.kestrel.data.integrations.KizakuIntegrationsClient
import com.kestrel.data.telegram.TelegramBotMovieSearch
import com.kestrel.data.telegram.TelegramMovieResult
import com.kestrel.feature.home.WweWrestlingStudioRoute
import com.kestrel.pluginhost.mirutime.MiruTimeLanguageIndex
import com.kestrel.pluginhost.mirutime.MiruTimePlugin
import com.kestrel.pluginhost.mirutime.MiruTimeYamlRepoParser
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

private fun openLink(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

@Composable
fun KizakuLabsScreen(onBack: () -> Unit, onPlayReady: () -> Unit) {
    val colors = KestrelTheme.colors
    var tab by remember { mutableIntStateOf(0) }
    val client = remember { OkHttpClient() }
    val tabs = listOf("WWE Hub", "Telegram", "Debrid", "Transfer", "MiruTime", "Accounts")

    BackHandler(onBack = onBack)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Kizaku-matched top header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .tvFocusable(shape = CircleShape)
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Geri", tint = colors.textPrimary)
            }
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.accent.copy(alpha = 0.16f))
                    .border(1.dp, colors.accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Cloud, contentDescription = null, tint = colors.accent, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("DreamTV Cloud", color = colors.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.Black)
                Text("Debrid, Telegram Hub, QR Transfer, MiruTime & Accounts", color = colors.textSecondary, fontSize = 11.sp)
            }
        }

        // Styled pill tab bar with TV D-pad focus
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEachIndexed { i, name ->
                val selected = tab == i
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) colors.accent else colors.surface)
                        .border(1.dp, if (selected) colors.accent else colors.borderSubtle, RoundedCornerShape(12.dp))
                        .clickable { tab = i }
                        .tvFocusable(shape = RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SourceAppIcons.forName(name)?.let {
                        SourceAppIcon(resId = it, size = 16.dp)
                    } ?: Icon(
                        imageVector = when (i) {
                            0 -> Icons.Outlined.SportsMma
                            1 -> Icons.Outlined.Send
                            2 -> Icons.Outlined.Cloud
                            3 -> Icons.Outlined.QrCode2
                            4 -> Icons.Outlined.Extension
                            else -> Icons.Outlined.Verified
                        },
                        contentDescription = null,
                        tint = if (selected) colors.onAccent else colors.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = name,
                        color = if (selected) colors.onAccent else colors.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                0 -> WweWrestlingStudioRoute(onBack = onBack, onPlayReady = onPlayReady)
                1 -> TelegramTab(client)
                2 -> DebridTab(client)
                3 -> TransferTab()
                4 -> MiruTimeTab(client)
                else -> AccountsTab(client)
            }
        }
    }
}

@Composable
private fun GlassCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val liquid = KestrelTheme.liquidGlass
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .kestrelSettingsGlass(tokens = liquid, cornerRadius = 20.dp, elevated = true)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        content()
    }
}

@Composable
private fun StyledField(value: String, label: String, secret: Boolean = false, onChange: (String) -> Unit) {
    val colors = KestrelTheme.colors
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colors.accent,
            unfocusedBorderColor = colors.borderSubtle,
            focusedTextColor = colors.textPrimary,
            unfocusedTextColor = colors.textPrimary
        )
    )
}

@Composable
private fun TelegramTab(client: OkHttpClient) {
    val context = LocalContext.current
    val colors = KestrelTheme.colors
    val scope = rememberCoroutineScope()
    val tg = remember(client) { TelegramBotMovieSearch(client) }
    val saved = remember(context) { KizakuExtrasStore.get(context) }

    var channelUrl by remember { mutableStateOf("") }
    var token by remember(saved.telegramBotToken) { mutableStateOf(saved.telegramBotToken) }
    var chat by remember(saved.telegramChatId) { mutableStateOf(saved.telegramChatId) }
    var query by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<TelegramMovieResult>>(emptyList()) }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard {
            Text("Public Telegram Channel", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Paste any public t.me/<channel> link or @handle to load posts without a bot token.", color = colors.textSecondary, fontSize = 11.5.sp)
            StyledField(channelUrl, "Channel URL or @username") { channelUrl = it }
            Button(
                enabled = !busy && channelUrl.isNotBlank(),
                onClick = {
                    busy = true
                    status = "Loading channel..."
                    scope.launch {
                        tg.fetchPublicChannelFeed(channelUrl)
                            .onSuccess { snap ->
                                results = snap.items
                                status = if (snap.isPrivateOrUnavailable) snap.message ?: "Channel unavailable"
                                else "${snap.title} · ${snap.subscribersLabel} · ${snap.items.size} posts"
                            }
                            .onFailure { status = it.message ?: "Failed to load channel" }
                        busy = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                modifier = Modifier.tvFocusable(shape = RoundedCornerShape(10.dp))
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = colors.onAccent)
                else Text("Kanala Göz At", fontWeight = FontWeight.Bold)
            }
        }

        GlassCard {
            Text("Telegram Bot API Search", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            StyledField(token, "Bot token (@BotFather)", secret = true) { token = it }
            StyledField(chat, "Chat ID or @channel") { chat = it }
            StyledField(query, "Search title") { query = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    enabled = !busy && token.isNotBlank(),
                    onClick = {
                        busy = true
                        status = "Verifying token..."
                        scope.launch {
                            val info = tg.validateBotToken(token)
                            if (info.valid) {
                                KizakuExtrasStore.saveTelegramBot(context, token, chat)
                                status = "Verified @${info.username.ifBlank { info.firstName }}"
                            } else {
                                status = info.error ?: "Invalid Bot API token"
                            }
                            busy = false
                        }
                    },
                    modifier = Modifier.tvFocusable(shape = RoundedCornerShape(10.dp))
                ) { Text("Anahtarı Doğrula", color = colors.textPrimary) }
                Button(
                    enabled = !busy && token.isNotBlank() && query.isNotBlank(),
                    onClick = {
                        busy = true
                        status = "Searching..."
                        scope.launch {
                            KizakuExtrasStore.saveTelegramBot(context, token, chat)
                            tg.searchViaBot(token, chat, query)
                                .onSuccess { list ->
                                    results = list
                                    status = "${list.size} results"
                                }
                                .onFailure { status = it.message ?: "Search failed" }
                            busy = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                    modifier = Modifier.tvFocusable(shape = RoundedCornerShape(10.dp))
                ) { Text("Ara", fontWeight = FontWeight.Bold) }
            }
        }

        if (status.isNotBlank()) {
            Text(status, color = colors.textSecondary, fontSize = 12.sp)
        }

        results.forEach { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(14.dp))
                    .clickable { if (item.streamOrMagnetUrl.isNotBlank()) openLink(context, item.streamOrMagnetUrl) }
                    .tvFocusable(shape = RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, color = colors.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${item.quality} · ${item.sizeLabel} ${item.viewsLabel}".trim(), color = colors.textSecondary, fontSize = 11.sp)
                }
                Icon(Icons.Outlined.PlayArrow, null, tint = colors.accent)
            }
        }
    }
}

@Composable
private fun DebridTab(client: OkHttpClient) {
    val context = LocalContext.current
    val colors = KestrelTheme.colors
    val scope = rememberCoroutineScope()
    val manager = remember(client) { DebridManager(client) }
    val saved = remember(context) { KizakuExtrasStore.get(context) }

    var provider by remember { mutableStateOf(saved.activeDebridProvider) }
    var key by remember(provider) { mutableStateOf(saved.debridKeys[provider].orEmpty()) }
    var magnet by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard {
            Text("Debrid Cloud Resolver", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Verify and save your Real-Debrid, Premiumize, AllDebrid or TorBox API key.", color = colors.textSecondary, fontSize = 11.5.sp)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DebridProvider.entries.forEach { p ->
                    val selected = p == provider
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) colors.accent else colors.surface)
                            .border(1.dp, if (selected) colors.accent else colors.borderSubtle, RoundedCornerShape(10.dp))
                            .clickable {
                                provider = p
                                key = KizakuExtrasStore.get(context).debridKeys[p].orEmpty()
                            }
                            .tvFocusable(shape = RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(p.displayName, color = if (selected) colors.onAccent else colors.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            StyledField(key, "${provider.displayName} API key", secret = true) { key = it }
            Button(
                enabled = !busy && key.isNotBlank(),
                onClick = {
                    busy = true
                    status = "Checking ${provider.displayName}..."
                    scope.launch {
                        manager.verifyAccount(provider, key)
                            .onSuccess { account ->
                                val label = "${account.username} · ${account.statusMessage}".trim(' ', '·')
                                KizakuExtrasStore.saveDebridKey(context, provider, key, label)
                                status = "Verified ${provider.displayName}: $label" +
                                    if (account.expirationIso.isNotBlank()) " (expires ${account.expirationIso.take(10)})" else ""
                            }
                            .onFailure { err ->
                                status = "Not saved — ${err.message ?: "Invalid API key"}"
                            }
                        busy = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                modifier = Modifier.tvFocusable(shape = RoundedCornerShape(10.dp))
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp, color = colors.onAccent)
                else Text("Doğrula ve Kaydet", fontWeight = FontWeight.Bold)
            }
        }

        GlassCard {
            Text("Test Magnet Resolution", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            StyledField(magnet, "Magnet link or infoHash") { magnet = it }
            Button(
                enabled = !busy && key.isNotBlank() && magnet.isNotBlank(),
                onClick = {
                    busy = true
                    status = "Resolving via ${provider.displayName}..."
                    scope.launch {
                        manager.resolveMagnet(provider, key, magnet)
                            .onSuccess {
                                status = "Ready: ${it.filename}"
                                openLink(context, it.directUrl)
                            }
                            .onFailure { status = it.message ?: "Failed to resolve magnet" }
                        busy = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                modifier = Modifier.tvFocusable(shape = RoundedCornerShape(10.dp))
            ) { Text("Resolve & Open", fontWeight = FontWeight.Bold) }
        }

        if (status.isNotBlank()) {
            Text(status, color = colors.textSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TransferTab() {
    val colors = KestrelTheme.colors
    val server = remember { QrExtensionTransferServer() }
    val payloads by server.receivedPayloads.collectAsStateWithLifecycle()
    DisposableEffect(server) {
        server.start { }
        onDispose { server.stop() }
    }
    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard {
            Text("Phone-to-TV Repo Transfer", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Bu adresi aynı Wi-Fi ağına bağlı bir telefonda aç:", color = colors.textSecondary, fontSize = 12.sp)
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(server.pairingUrl, color = colors.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    payloads.forEach { p ->
                        p.repoUrls.forEach { url ->
                            Text(url, color = colors.textPrimary, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiruTimeTab(client: OkHttpClient) {
    val colors = KestrelTheme.colors
    val scope = rememberCoroutineScope()
    val parser = remember(client) { MiruTimeYamlRepoParser(client) }
    var languages by remember { mutableStateOf<List<MiruTimeLanguageIndex>>(emptyList()) }
    var plugins by remember { mutableStateOf<List<MiruTimePlugin>>(emptyList()) }
    var status by remember { mutableStateOf("Loading MiruTime languages...") }

    LaunchedEffect(Unit) {
        val result = parser.fetchRootManifest()
        languages = result.getOrNull()?.languages.orEmpty()
        status = result.exceptionOrNull()?.message ?: "Select a language index"
    }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassCard {
            Text("MiruTime Lua Index", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                languages.forEach { language ->
                    OutlinedButton(
                        onClick = {
                            status = "Loading ${language.name}..."
                            scope.launch {
                                val result = parser.fetchLanguagePlugins(language)
                                plugins = result.getOrDefault(emptyList())
                                status = result.exceptionOrNull()?.message ?: "${plugins.size} Lua sources"
                            }
                        },
                        modifier = Modifier.tvFocusable(shape = RoundedCornerShape(10.dp))
                    ) { Text(language.name, color = colors.textPrimary) }
                }
            }
            Text(status, color = colors.textSecondary, fontSize = 12.sp)
        }

        plugins.forEach { plugin ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surface)
                    .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(plugin.name, color = colors.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("v${plugin.version} · ${plugin.contentType}", color = colors.textSecondary, fontSize = 11.sp)
                }
                Spacer(Modifier.width(8.dp))
                Text("LUA", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AccountsTab(client: OkHttpClient) {
    val colors = KestrelTheme.colors
    val scope = rememberCoroutineScope()
    val integrations = remember(client) { KizakuIntegrationsClient(client) }
    var server by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var relay by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (status.isNotBlank()) {
            Text(status, color = colors.textSecondary, fontSize = 12.sp)
        }
        GlassCard {
            Text("Jellyfin 12 Direct Sign-In", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            StyledField(server, "Jellyfin server URL") { server = it }
            StyledField(user, "Username") { user = it }
            StyledField(password, "Password", secret = true) { password = it }
            Button(
                onClick = {
                    status = "Signing in..."
                    scope.launch {
                        val result = integrations.signInJellyfin12(server, user, password)
                        status = result.exceptionOrNull()?.message ?: "Jellyfin sign-in OK"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                modifier = Modifier.tvFocusable(shape = RoundedCornerShape(10.dp))
            ) { Text("Test Jellyfin Sign-In", fontWeight = FontWeight.Bold) }
        }
        GlassCard {
            Text("Discord Now Playing Relay", color = colors.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            StyledField(relay, "Discord relay URL") { relay = it }
            StyledField(title, "Now watching") { title = it }
            Button(
                onClick = {
                    status = "Sending..."
                    scope.launch {
                        val result = integrations.publishDiscordWebhookPresence(
                            relay,
                            null,
                            DiscordNowPlaying(title = title, subtitle = "", mediaType = "video", positionMs = 0L, durationMs = 0L)
                        )
                        status = result.exceptionOrNull()?.message ?: "Sent"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                modifier = Modifier.tvFocusable(shape = RoundedCornerShape(10.dp))
            ) { Text("Send to Discord", fontWeight = FontWeight.Bold) }
        }
    }
}

