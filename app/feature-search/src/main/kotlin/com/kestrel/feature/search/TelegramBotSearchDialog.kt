// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.kestrel.core.debrid.DebridManager
import com.kestrel.core.designsystem.KestrelTheme
import com.kestrel.core.designsystem.tvFocusable
import com.kestrel.core.network.KestrelHeaderSanitizer
import com.kestrel.core.preferences.KizakuExtrasStore
import com.kestrel.data.telegram.TelegramBotMovieSearch
import com.kestrel.data.telegram.TelegramChannelSnapshot
import com.kestrel.data.telegram.TelegramMovieResult
import com.kestrel.domain.model.MediaDetails
import com.kestrel.domain.model.MediaType
import com.kestrel.domain.model.ResolvedLinks
import com.kestrel.domain.model.StreamFormat
import com.kestrel.domain.model.StreamSource
import com.kestrel.domain.playback.PlaybackSession
import com.kestrel.domain.playback.PlaybackSessionManager
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

@Composable
fun TelegramBotSearchDialog(
    initialQuery: String,
    okHttpClient: OkHttpClient,
    playbackSessionManager: PlaybackSessionManager,
    onPlayReady: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = KestrelTheme.colors
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val extrasState by KizakuExtrasStore.state.collectAsState()

    val saved = remember(context) { KizakuExtrasStore.get(context) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Public Channel, 1 = Bot API Search

    // Public Channel state
    var channelInput by remember { mutableStateOf("") }
    var channelSnapshot by remember { mutableStateOf<TelegramChannelSnapshot?>(null) }
    var channelItems by remember { mutableStateOf<List<TelegramMovieResult>>(emptyList()) }
    var selectedQualityFilter by remember { mutableStateOf("All") }
    var isLoadingChannel by remember { mutableStateOf(false) }

    // Bot API Search state
    var botToken by remember(saved.telegramBotToken) { mutableStateOf(saved.telegramBotToken) }
    var chatId by remember(saved.telegramChatId) { mutableStateOf(saved.telegramChatId) }
    var apiBaseUrl by remember(saved.telegramApiBaseUrl) { mutableStateOf(saved.telegramApiBaseUrl) }
    var streamProxyUrl by remember(saved.telegramStreamProxyUrl) { mutableStateOf(saved.telegramStreamProxyUrl) }
    var query by remember(initialQuery) { mutableStateOf(initialQuery) }
    var showConfig by remember { mutableStateOf(saved.telegramBotToken.isBlank() || saved.telegramChatId.isBlank()) }
    var isVerifyingBot by remember { mutableStateOf(false) }
    var botVerifyLabel by remember { mutableStateOf<String?>(null) }
    var isSearching by remember { mutableStateOf(false) }
    var botResults by remember { mutableStateOf<List<TelegramMovieResult>>(emptyList()) }

    var isResolvingPlay by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val tgClient = remember(okHttpClient) { TelegramBotMovieSearch(okHttpClient) }

    fun loadPublicChannel(appendOlder: Boolean = false) {
        val beforeId = if (appendOlder) channelSnapshot?.nextBeforeId else null
        scope.launch {
            isLoadingChannel = true
            statusMessage = null
            tgClient.fetchPublicChannelFeed(channelInput, beforeId)
                .onSuccess { snap ->
                    channelSnapshot = snap
                    channelItems = if (appendOlder) {
                        (channelItems + snap.items).distinctBy { "${it.messageId}|${it.streamOrMagnetUrl}" }
                    } else {
                        snap.items
                    }
                    statusMessage = when {
                        snap.isPrivateOrUnavailable -> snap.message
                        snap.items.isEmpty() && !appendOlder -> "No public posts or playable media found in @${snap.handle}."
                        else -> null
                    }
                }
                .onFailure { err ->
                    statusMessage = err.message ?: "Failed to load Telegram channel."
                }
            isLoadingChannel = false
        }
    }

    fun verifyToken() {
        scope.launch {
            isVerifyingBot = true
            botVerifyLabel = null
            val info = tgClient.validateBotToken(botToken, apiBaseUrl)
            botVerifyLabel = if (info.valid) {
                KizakuExtrasStore.saveTelegramBot(context, botToken, chatId, apiBaseUrl, streamProxyUrl)
                "Verified @${info.username.ifBlank { info.firstName }}"
            } else {
                KestrelHeaderSanitizer.redactSecrets(info.error ?: "Invalid Bot API token")
            }
            isVerifyingBot = false
        }
    }

    fun runBotSearch() {
        KizakuExtrasStore.saveTelegramBot(context, botToken, chatId, apiBaseUrl, streamProxyUrl)
        scope.launch {
            isSearching = true
            statusMessage = null
            tgClient.fetchBotInboxUpdates(
                botToken = botToken,
                chatIdFilter = chatId,
                query = query,
                customApiBaseUrl = apiBaseUrl
            )
                .onSuccess { list ->
                    botResults = list
                    statusMessage = if (list.isEmpty()) {
                        "No matching videos in your bot's recent updates (getUpdates). Forward or post videos to the bot/channel first — Telegram Bot API cannot search old channel history."
                    } else null
                }
                .onFailure { err ->
                    statusMessage = KestrelHeaderSanitizer.redactSecrets(err.message ?: "Telegram bot search failed.")
                }
            isSearching = false
        }
    }

    fun playResult(item: TelegramMovieResult) {
        scope.launch {
            isResolvingPlay = true
            statusMessage = null
            var playUrl = item.streamOrMagnetUrl.trim()

            if (playUrl.isBlank() && item.fileId.isNotBlank()) {
                val fileRes = tgClient.resolveBotFileDownloadUrl(
                    botToken = botToken,
                    fileId = item.fileId,
                    knownFileSizeBytes = item.fileSizeBytes,
                    customApiBaseUrl = apiBaseUrl,
                    streamProxyUrl = streamProxyUrl
                )
                val resolvedUrl = fileRes.getOrNull()
                if (resolvedUrl.isNullOrBlank()) {
                    statusMessage = KestrelHeaderSanitizer.redactSecrets(
                        fileRes.exceptionOrNull()?.message ?: "Could not resolve Telegram video file."
                    )
                    isResolvingPlay = false
                    return@launch
                }
                playUrl = resolvedUrl
            }

            if (playUrl.startsWith("magnet:", ignoreCase = true)) {
                val activeDebrid = extrasState.activeDebridProviderWithKey()
                if (activeDebrid == null) {
                    statusMessage = "Configure Real-Debrid/Premiumize to stream Telegram magnet links, or copy the magnet URL."
                    isResolvingPlay = false
                    return@launch
                }
                val resolved = DebridManager(okHttpClient).resolveMagnet(activeDebrid.first, activeDebrid.second, playUrl)
                val direct = resolved.getOrNull()?.directUrl
                if (direct.isNullOrBlank() || !direct.startsWith("http", ignoreCase = true)) {
                    statusMessage = resolved.exceptionOrNull()?.message ?: "Could not resolve Telegram magnet via ${activeDebrid.first.displayName}."
                    isResolvingPlay = false
                    return@launch
                }
                playUrl = direct
            }

            val lower = playUrl.lowercase()
            val isDirectTelegramPostPage = lower.contains("://t.me/") && !lower.contains("cdn") &&
                !lower.endsWith(".mp4") && !lower.endsWith(".mkv") && !lower.endsWith(".m3u8")
            if (isDirectTelegramPostPage || !playUrl.startsWith("http", ignoreCase = true)) {
                statusMessage = "This Telegram post does not expose a direct playable video stream in public web preview. Copy the link to open in Telegram."
                isResolvingPlay = false
                return@launch
            }

            val pathOnly = lower.substringBefore('?').substringBefore('#')
            val format = when {
                pathOnly.endsWith(".m3u8") || pathOnly.endsWith(".m3u") -> StreamFormat.HLS
                pathOnly.endsWith(".mpd") -> StreamFormat.DASH
                pathOnly.endsWith(".mp4") || pathOnly.endsWith(".m4v") -> StreamFormat.MP4
                else -> StreamFormat.OTHER
            }
            val safeReferenceUrl = item.streamOrMagnetUrl.ifBlank {
                if (item.fileId.isNotBlank()) "telegram://file/${item.fileId}" else KestrelHeaderSanitizer.redactUrl(playUrl)
            }
            val source = StreamSource(
                id = "tg_${item.messageId}_${playUrl.hashCode()}",
                providerId = "telegram_media",
                providerName = "Telegram",
                extractorName = "${item.sourceBot} · ${item.quality} (${item.sizeLabel})",
                url = playUrl,
                qualityLabel = item.quality,
                format = format,
                isTorrent = false
            )
            val details = MediaDetails(
                id = "tg_${item.messageId}",
                providerId = "telegram_media",
                providerName = "Telegram",
                title = item.title,
                url = safeReferenceUrl,
                posterUrl = item.thumbnailUrl.takeIf { it.isNotBlank() },
                type = MediaType.MOVIE,
                playDataUrl = safeReferenceUrl
            )
            playbackSessionManager.startSession(
                PlaybackSession(
                    details = details,
                    selectedEpisode = null,
                    selectedSource = source,
                    links = ResolvedLinks(streams = listOf(source)),
                    isManuallySelected = true
                )
            )
            isResolvingPlay = false
            onDismiss()
            onPlayReady()
        }
    }

    val filteredChannelItems = remember(channelItems, selectedQualityFilter) {
        when (selectedQualityFilter) {
            "4K" -> channelItems.filter { it.quality.contains("4K", true) || it.quality.contains("2160", true) }
            "1080p" -> channelItems.filter { it.quality.contains("1080", true) }
            "720p" -> channelItems.filter { it.quality.contains("720", true) }
            "Video" -> channelItems.filter { it.isVideo }
            else -> channelItems
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 720.dp)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(colors.surfaceLow)
                .border(1.dp, colors.borderSubtle, RoundedCornerShape(22.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF2AABEE).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Send, null, tint = Color(0xFF2AABEE), modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.size(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Telegram Hub", color = colors.textPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Herkese açık kanallara göz at veya Bot API anahtarıyla ara", color = colors.textSecondary, fontSize = 11.sp)
                }
                IconButton(onClick = onDismiss, modifier = Modifier.tvFocusable(shape = CircleShape)) {
                    Icon(Icons.Outlined.Close, "Close", tint = colors.textSecondary)
                }
            }

            // Tab switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surface)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    0 to ("Public Channel" to Icons.Outlined.Public),
                    1 to ("Bot Search" to Icons.Outlined.SmartToy)
                ).forEach { (idx, pair) ->
                    val selected = activeTab == idx
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) colors.accent else Color.Transparent)
                            .clickable { activeTab = idx; statusMessage = null }
                            .tvFocusable(shape = RoundedCornerShape(9.dp))
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            pair.second,
                            null,
                            tint = if (selected) colors.onAccent else colors.textSecondary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            pair.first,
                            color = if (selected) colors.onAccent else colors.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (activeTab == 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = channelInput,
                        onValueChange = { channelInput = it },
                        label = { Text("Kanal adresi veya @kullanıcıadı") },
                        placeholder = { Text("https://t.me/channelname") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Outlined.Link, null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.borderSubtle,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        )
                    )
                    Button(
                        onClick = { loadPublicChannel(appendOlder = false) },
                        enabled = !isLoadingChannel && channelInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        modifier = Modifier.tvFocusable(shape = RoundedCornerShape(10.dp))
                    ) {
                        if (isLoadingChannel) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.onAccent)
                        else Text("Göz at", fontWeight = FontWeight.Bold)
                    }
                }

                channelSnapshot?.takeIf { !it.isPrivateOrUnavailable }?.let { snap ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (snap.avatarUrl.isNotBlank()) {
                            AsyncImage(
                                model = snap.avatarUrl,
                                contentDescription = snap.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(40.dp).clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier.size(40.dp).clip(CircleShape).background(Color(0xFF2AABEE).copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(snap.title.take(1).uppercase(), color = Color(0xFF2AABEE), fontWeight = FontWeight.Bold)
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(snap.title, color = colors.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf("@${snap.handle}", snap.subscribersLabel).filter { it.isNotBlank() }.joinToString(" · "),
                                color = colors.textSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Text("${filteredChannelItems.size} gönderi", color = colors.accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("All", "Video", "4K", "1080p", "720p").forEach { chip ->
                            val selected = selectedQualityFilter == chip
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (selected) colors.accent else colors.surface)
                                    .border(1.dp, if (selected) colors.accent else colors.borderSubtle, RoundedCornerShape(8.dp))
                                    .clickable { selectedQualityFilter = chip }
                                    .tvFocusable(shape = RoundedCornerShape(8.dp))
                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    chip,
                                    color = if (selected) colors.onAccent else colors.textPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("Film / Anime / Dizi") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.borderSubtle,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        )
                    )
                    Button(
                        onClick = ::runBotSearch,
                        enabled = !isSearching && query.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accent, contentColor = colors.onAccent),
                        modifier = Modifier.tvFocusable(shape = RoundedCornerShape(10.dp))
                    ) {
                        if (isSearching) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.onAccent)
                        else Icon(Icons.Outlined.Search, "Search")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { showConfig = !showConfig }, modifier = Modifier.tvFocusable(shape = RoundedCornerShape(8.dp))) {
                        Text(if (showConfig) "Hide Bot Config" else "Configure Bot Token & Chat ID", color = colors.accent, fontSize = 12.sp)
                    }
                    botVerifyLabel?.let {
                        Text(it, color = if (it.startsWith("Verified")) Color(0xFF4ADE80) else Color(0xFFF87171), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (showConfig) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = botToken,
                            onValueChange = { botToken = it },
                            label = { Text("Bot API Anahtarı (@BotFather'dan)") },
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
                            OutlinedTextField(
                                value = chatId,
                                onValueChange = { chatId = it },
                                label = { Text("Bot Sohbet Kimliği veya @kanal") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = colors.accent,
                                    unfocusedBorderColor = colors.borderSubtle,
                                    focusedTextColor = colors.textPrimary,
                                    unfocusedTextColor = colors.textPrimary
                                )
                            )
                            OutlinedButton(
                                onClick = ::verifyToken,
                                enabled = !isVerifyingBot && botToken.isNotBlank(),
                                modifier = Modifier.tvFocusable(shape = RoundedCornerShape(10.dp))
                            ) {
                                if (isVerifyingBot) CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                                else {
                                    Icon(Icons.Outlined.Verified, null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Doğrula", fontSize = 12.sp)
                                }
                            }
                        }
                        OutlinedTextField(
                            value = apiBaseUrl,
                            onValueChange = { apiBaseUrl = it },
                            label = { Text("Local Bot API Server URL (optional, >20 MB)") },
                            placeholder = { Text("https://api.telegram.org") },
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
                            value = streamProxyUrl,
                            onValueChange = { streamProxyUrl = it },
                            label = { Text("HTTP Range Stream Proxy URL (optional, for --local)") },
                            placeholder = { Text("http://127.0.0.1:8082/stream") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = colors.accent,
                                unfocusedBorderColor = colors.borderSubtle,
                                focusedTextColor = colors.textPrimary,
                                unfocusedTextColor = colors.textPrimary
                            )
                        )
                    }
                }
            }

            if (isResolvingPlay) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = colors.accent)
                    Text("Oynatılabilir yayın hazırlanıyor...", color = colors.accent, fontSize = 12.sp)
                }
            }

            statusMessage?.let {
                Text(it, color = colors.textSecondary, fontSize = 12.sp)
            }

            val visibleList = if (activeTab == 0) filteredChannelItems else botResults
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 4.dp)
            ) {
                items(visibleList, key = { "${it.messageId}_${it.streamOrMagnetUrl}_${it.fileId}" }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surface)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (item.thumbnailUrl.isNotBlank()) {
                            AsyncImage(
                                model = item.thumbnailUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 76.dp, height = 52.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                item.title,
                                color = colors.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(item.quality, color = colors.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                if (item.sizeLabel.isNotBlank()) {
                                    Text(item.sizeLabel, color = colors.textSecondary, fontSize = 10.sp)
                                }
                                if (item.streamOrMagnetUrl.isBlank() &&
                                    item.fileSizeBytes > TelegramBotMovieSearch.BOT_API_MAX_FILE_BYTES &&
                                    apiBaseUrl.isBlank()
                                ) {
                                    Text("Requires local Bot API (>20 MB)", color = Color(0xFFF59E0B), fontSize = 10.sp)
                                }
                                if (item.durationLabel.isNotBlank()) {
                                    Text(item.durationLabel, color = colors.textSecondary, fontSize = 10.sp)
                                }
                                if (item.viewsLabel.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Icon(Icons.Outlined.Visibility, null, tint = colors.textSecondary, modifier = Modifier.size(11.dp))
                                        Text(item.viewsLabel, color = colors.textSecondary, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                        val copyVal = item.streamOrMagnetUrl
                        if (copyVal.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(copyVal))
                                    statusMessage = "Copied link to clipboard."
                                },
                                modifier = Modifier.tvFocusable(shape = CircleShape)
                            ) {
                                Icon(Icons.Outlined.ContentCopy, "Copy", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (item.isVideo || item.fileId.isNotBlank() || copyVal.startsWith("magnet:", true)) {
                            IconButton(
                                onClick = { playResult(item) },
                                modifier = Modifier.tvFocusable(shape = CircleShape)
                            ) {
                                Icon(Icons.Outlined.PlayArrow, "Play", tint = colors.accent, modifier = Modifier.size(22.dp))
                            }
                        }
                    }
                }
                if (activeTab == 0 && channelSnapshot?.nextBeforeId != null) {
                    item(key = "load_more") {
                        OutlinedButton(
                            onClick = { loadPublicChannel(appendOlder = true) },
                            enabled = !isLoadingChannel,
                            modifier = Modifier.fillMaxWidth().tvFocusable(shape = RoundedCornerShape(10.dp))
                        ) {
                            Text(if (isLoadingChannel) "Loading..." else "Load Older Posts", color = colors.textPrimary)
                        }
                    }
                }
            }
        }
    }
}

