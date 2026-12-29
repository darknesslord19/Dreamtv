// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.preferences

import android.content.Context
import android.content.SharedPreferences
import com.kestrel.core.debrid.DebridProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class KizakuExtrasState(
    val activeDebridProvider: DebridProvider = DebridProvider.REAL_DEBRID,
    val debridKeys: Map<DebridProvider, String> = emptyMap(),
    val debridAccountLabel: String = "",
    val telegramBotToken: String = "",
    val telegramChatId: String = "",
    val telegramApiBaseUrl: String = "",
    val telegramStreamProxyUrl: String = "",
    val jellyfin12Url: String = "",
    val jellyfin12Username: String = "",
    val jellyfin12UserId: String = "",
    val jellyfin12Token: String = "",
    val jellyfin12Version: String = "",
    val mangaBakaBaseUrl: String = "https://api.mangabaka.org/v1",
    val mangaBakaToken: String = "",
    val mangaBakaEnabled: Boolean = false,
    val discordRelayUrl: String = "",
    val discordBearerToken: String = "",
    val discordEnabled: Boolean = false
) {
    fun activeDebridKey(): String? =
        debridKeys[activeDebridProvider]?.trim()?.takeIf { it.isNotEmpty() }
            ?: DebridProvider.entries.firstNotNullOfOrNull { p ->
                debridKeys[p]?.trim()?.takeIf { it.isNotEmpty() }
            }

    fun activeDebridProviderWithKey(): Pair<DebridProvider, String>? {
        val primary = debridKeys[activeDebridProvider]?.trim()?.takeIf { it.isNotEmpty() }
        if (primary != null) return activeDebridProvider to primary
        return DebridProvider.entries.firstNotNullOfOrNull { p ->
            debridKeys[p]?.trim()?.takeIf { it.isNotEmpty() }?.let { p to it }
        }
    }
}

/**
 * Persisted configuration for Debrid Cloud, Telegram Bot Movie Search,
 * Jellyfin 12 Direct Session, MangaBaka Sync, and Discord "Now Playing" Relay.
 */
object KizakuExtrasStore {
    private const val PREFS_NAME = "kizaku_extras_prefs"

    @Volatile
    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(KizakuExtrasState())
    val state: StateFlow<KizakuExtrasState> = _state.asStateFlow()

    fun get(context: Context): KizakuExtrasState {
        ensureInit(context)
        return _state.value
    }

    fun ensureInit(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            _state.value = readFrom(sp)
        }
    }

    fun saveDebridKey(context: Context, provider: DebridProvider, apiKey: String, label: String = "") {
        ensureInit(context)
        prefs?.edit()?.apply {
            putString("debrid_active", provider.name)
            putString("debrid_key_${provider.name}", apiKey.trim())
            if (label.isNotBlank()) putString("debrid_label", label.trim())
            apply()
        }
        reload()
    }

    fun setActiveDebridProvider(context: Context, provider: DebridProvider) {
        ensureInit(context)
        prefs?.edit()?.putString("debrid_active", provider.name)?.apply()
        reload()
    }

    fun saveTelegramBot(
        context: Context,
        botToken: String,
        chatId: String,
        apiBaseUrl: String = "",
        streamProxyUrl: String = ""
    ) {
        ensureInit(context)
        prefs?.edit()
            ?.putString("tg_bot_token", botToken.trim())
            ?.putString("tg_chat_id", chatId.trim())
            ?.apply {
                if (apiBaseUrl.isNotBlank() || prefs?.contains("tg_api_base_url") == true) {
                    putString("tg_api_base_url", apiBaseUrl.trim())
                }
                if (streamProxyUrl.isNotBlank() || prefs?.contains("tg_stream_proxy_url") == true) {
                    putString("tg_stream_proxy_url", streamProxyUrl.trim())
                }
            }
            ?.apply()
        reload()
    }

    fun saveJellyfin12Session(
        context: Context,
        url: String,
        username: String,
        userId: String,
        token: String,
        version: String
    ) {
        ensureInit(context)
        prefs?.edit()
            ?.putString("jf12_url", url.trim())
            ?.putString("jf12_user", username.trim())
            ?.putString("jf12_uid", userId.trim())
            ?.putString("jf12_token", token.trim())
            ?.putString("jf12_ver", version.trim())
            ?.apply()
        reload()
    }

    fun saveMangaBaka(context: Context, baseUrl: String, token: String, enabled: Boolean) {
        ensureInit(context)
        prefs?.edit()
            ?.putString("mb_base_url", baseUrl.trim().ifBlank { "https://api.mangabaka.org/v1" })
            ?.putString("mb_token", token.trim())
            ?.putBoolean("mb_enabled", enabled)
            ?.apply()
        reload()
    }

    fun saveDiscordRelay(context: Context, relayUrl: String, bearerToken: String, enabled: Boolean) {
        ensureInit(context)
        prefs?.edit()
            ?.putString("dc_relay_url", relayUrl.trim())
            ?.putString("dc_bearer", bearerToken.trim())
            ?.putBoolean("dc_enabled", enabled)
            ?.apply()
        reload()
    }

    private fun reload() {
        val sp = prefs ?: return
        _state.value = readFrom(sp)
    }

    private fun readFrom(sp: SharedPreferences): KizakuExtrasState {
        val activeName = sp.getString("debrid_active", DebridProvider.REAL_DEBRID.name).orEmpty()
        val activeProvider = runCatching { DebridProvider.valueOf(activeName) }
            .getOrDefault(DebridProvider.REAL_DEBRID)
        val keys = DebridProvider.entries.associateWith { p ->
            sp.getString("debrid_key_${p.name}", "").orEmpty()
        }
        return KizakuExtrasState(
            activeDebridProvider = activeProvider,
            debridKeys = keys,
            debridAccountLabel = sp.getString("debrid_label", "").orEmpty(),
            telegramBotToken = sp.getString("tg_bot_token", "").orEmpty(),
            telegramChatId = sp.getString("tg_chat_id", "").orEmpty(),
            telegramApiBaseUrl = sp.getString("tg_api_base_url", "").orEmpty(),
            telegramStreamProxyUrl = sp.getString("tg_stream_proxy_url", "").orEmpty(),
            jellyfin12Url = sp.getString("jf12_url", "").orEmpty(),
            jellyfin12Username = sp.getString("jf12_user", "").orEmpty(),
            jellyfin12UserId = sp.getString("jf12_uid", "").orEmpty(),
            jellyfin12Token = sp.getString("jf12_token", "").orEmpty(),
            jellyfin12Version = sp.getString("jf12_ver", "").orEmpty(),
            mangaBakaBaseUrl = sp.getString("mb_base_url", "https://api.mangabaka.org/v1").orEmpty(),
            mangaBakaToken = sp.getString("mb_token", "").orEmpty(),
            mangaBakaEnabled = sp.getBoolean("mb_enabled", false),
            discordRelayUrl = sp.getString("dc_relay_url", "").orEmpty(),
            discordBearerToken = sp.getString("dc_bearer", "").orEmpty(),
            discordEnabled = sp.getBoolean("dc_enabled", false)
        )
    }
}
