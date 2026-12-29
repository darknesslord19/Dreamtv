// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.core.network

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.util.Locale

data class LiveProviderRule(
    val id: String,
    val matchHostOrProvider: String,
    val replaceHostWith: String = "",
    val forceReferer: String = "",
    val forceOrigin: String = "",
    val forceUserAgent: String = "",
    val stripRefererAndOrigin: Boolean = false,
    val forceMime: String = "", // "hls", "dash", "mp4", "mkv", or ""
    val blockServer: Boolean = false,
    val note: String = ""
)

data class LivePatcherState(
    val remoteUrl: String = "",
    val versionLabel: String = "built-in-v2",
    val lastUpdatedEpochMs: Long = 0L,
    val rules: List<LiveProviderRule> = emptyList(),
    val lastStatus: String = "Clean upstream header preservation active."
)

/**
 * Live JSON Provider Hotfix Engine:
 * - Preserves plugin-supplied Referer, Origin, and solved Cloudflare User-Agent by default
 *   so HiAnime, HDMovie2, AnimeDekho, and all other CloudStream `.cs3` plugins match upstream
 *   CloudStream behavior instead of being overwritten by stale hardcoded rules.
 * - Keeps only universal viewer->direct rewrites (Pixeldrain preserving original TLD, Dropbox, //)
 *   and cryptographically-signed CDN header stripping (R2, S3 X-Amz-Signature, Pixeldrain API).
 * - Custom rules added by the user or fetched from a remote hotfix JSON still apply live.
 */
object KizakuLiveProviderPatcher {
    private const val PREFS_NAME = "kizaku_live_provider_patcher"
    private const val KEY_JSON = "rules_json"
    private const val KEY_URL = "remote_url"
    private const val KEY_VERSION = "rules_version"
    private const val KEY_UPDATED = "updated_ms"

    private val PIXELDRAIN_VIEW_REGEX = Regex(
        """^https?://(?:www\.)?pixeldrain\.([a-z0-9.-]+)/(?:u|l)/([A-Za-z0-9_-]+)""",
        RegexOption.IGNORE_CASE
    )
    private val DROPBOX_REGEX = Regex(
        """^https?://(?:www\.)?dropbox\.com/(.+)""",
        RegexOption.IGNORE_CASE
    )

    @Volatile
    private var prefs: SharedPreferences? = null

    private val _state = MutableStateFlow(LivePatcherState(rules = builtInRules()))
    val state: StateFlow<LivePatcherState> = _state.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        val savedJson = sp.getString(KEY_JSON, null)
        val savedUrl = sp.getString(KEY_URL, "").orEmpty()
        val savedVersion = sp.getString(KEY_VERSION, "built-in-v2").orEmpty()
        val savedUpdated = sp.getLong(KEY_UPDATED, 0L)
        val staleBuiltInIds = setOf(
            "builtin_vidstream_hls",
            "builtin_sruby_hls",
            "builtin_hubcloud_strip",
            "builtin_hianime_hls",
            "builtin_hdmovie2_ua"
        )
        val loaded = if (!savedJson.isNullOrBlank()) {
            runCatching {
                parseRulesArray(JSONArray(savedJson)).filterNot { it.id in staleBuiltInIds }
            }.getOrNull().orEmpty()
        } else {
            emptyList()
        }
        val merged = mergeRules(builtInRules(), loaded)
        _state.value = LivePatcherState(
            remoteUrl = savedUrl,
            versionLabel = if (savedVersion == "built-in-v1") "built-in-v2" else savedVersion,
            lastUpdatedEpochMs = savedUpdated,
            rules = merged,
            lastStatus = if (loaded.isNotEmpty()) {
                "Loaded ${merged.size} live rules ($savedVersion)"
            } else {
                "${merged.size} clean signed-CDN rules active (plugin headers preserved)"
            }
        )
    }

    /**
     * Intentionally minimal: never overwrite working plugin Referer/Origin/User-Agent/MIME
     * for MegaCloud, HiAnime, HDMovie2, Vidstream, SRuby, or HubCloud redirect/embed URLs.
     */
    fun builtInRules(): List<LiveProviderRule> = listOf(
        LiveProviderRule(
            id = "builtin_pixeldrain_api",
            matchHostOrProvider = "pixeldrain.",
            stripRefererAndOrigin = true,
            note = "Direct Pixeldrain /api/file/<id>?download without hotlink Referer/Origin"
        ),
        LiveProviderRule(
            id = "builtin_r2_signed",
            matchHostOrProvider = "r2.cloudflarestorage.com",
            stripRefererAndOrigin = true,
            note = "Cloudflare R2 signed URLs reject extra Referer/Origin headers with HTTP 403"
        ),
        LiveProviderRule(
            id = "builtin_amz_signed",
            matchHostOrProvider = "x-amz-signature=",
            stripRefererAndOrigin = true,
            note = "S3/MinIO pre-signed URLs reject extra Referer/Origin headers with HTTP 403"
        )
    )

    fun saveRemoteUrl(url: String) {
        val clean = url.trim()
        prefs?.edit()?.putString(KEY_URL, clean)?.apply()
        _state.value = _state.value.copy(remoteUrl = clean)
    }

    fun applyBuiltInReset() {
        prefs?.edit()?.remove(KEY_JSON)?.putString(KEY_VERSION, "built-in-v2")?.apply()
        val list = builtInRules()
        _state.value = _state.value.copy(
            versionLabel = "built-in-v2",
            lastUpdatedEpochMs = System.currentTimeMillis(),
            rules = list,
            lastStatus = "Reset to ${list.size} clean signed-CDN rules."
        )
    }

    fun addOrUpdateCustomRule(rule: LiveProviderRule) {
        val current = _state.value.rules.filterNot { it.id == rule.id } + rule
        persistRules(current, _state.value.versionLabel, "Saved rule for '${rule.matchHostOrProvider}'")
    }

    fun removeRule(ruleId: String) {
        val current = _state.value.rules.filterNot { it.id == ruleId }
        persistRules(current, _state.value.versionLabel, "Removed rule '$ruleId'")
    }

    suspend fun refreshFromRemoteUrl(
        okHttpClient: OkHttpClient,
        urlOverride: String? = null
    ): Result<LivePatcherState> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = (urlOverride ?: _state.value.remoteUrl).trim()
            if (!targetUrl.startsWith("https://", ignoreCase = true)) {
                throw IOException("Enter a valid https:// hotfix JSON URL first.")
            }
            val req = Request.Builder()
                .url(targetUrl)
                .header("Accept", "application/json")
                .header("Cache-Control", "no-cache")
                .header("User-Agent", KestrelHeaderSanitizer.CHROME_DESKTOP_UA)
                .build()
            val body = okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Hotfix server returned HTTP ${resp.code}")
                }
                resp.body?.string().orEmpty()
            }
            val root = JSONObject(body)
            val version = root.optString("version").ifBlank { "remote-${System.currentTimeMillis() / 1000}" }
            val parsed = parseRulesArray(root.optJSONArray("rules") ?: JSONArray())
            val merged = mergeRules(builtInRules(), parsed)
            saveRemoteUrl(targetUrl)
            persistRules(merged, version, "Updated live: ${merged.size} rules ($version)")
            _state.value
        }.onFailure { err ->
            _state.value = _state.value.copy(
                lastStatus = "Hotfix sync failed: ${err.message ?: "unknown error"}"
            )
        }
    }

    /**
     * Rewrites known viewer URLs (Pixeldrain /u/<id> or /l/<id> -> /api/file/<id>?download
     * keeping the original TLD such as .dev or .com, Dropbox dl=1, protocol-relative //) and
     * applies matching custom/signed-CDN rules strictly without clobbering working plugin headers.
     */
    fun applyToStream(
        rawUrl: String,
        providerName: String,
        extractorName: String,
        rawHeaders: Map<String, String>,
        rawReferer: String?
    ): PatchedStreamResult {
        var url = rawUrl.trim()
        if (url.startsWith("//")) url = "https:$url"

        PIXELDRAIN_VIEW_REGEX.find(url)?.let { m ->
            val tld = m.groupValues[1]
            val id = m.groupValues[2]
            url = "https://pixeldrain.$tld/api/file/$id?download"
        }
        if (DROPBOX_REGEX.containsMatchIn(url) && "dl=0" in url) {
            url = url.replace("dl=0", "dl=1")
        }

        val headers = KestrelHeaderSanitizer.sanitizeMap(rawHeaders)
        var referer = rawReferer?.let { KestrelHeaderSanitizer.sanitizeValue(it) }?.ifBlank { null }
        var forceMime: String? = null
        var blocked = false
        var stripRefOrigin = false

        val hostLower = runCatching { URI(url).host.orEmpty().lowercase(Locale.US) }.getOrDefault("")
        val urlLower = url.lowercase(Locale.US)
        val isBuiltInUrlOnly = { id: String -> id.startsWith("builtin_") }
        val fullHaystack = "$hostLower ${providerName.lowercase(Locale.US)} ${extractorName.lowercase(Locale.US)} $urlLower"

        for (rule in _state.value.rules) {
            val needle = rule.matchHostOrProvider.trim().lowercase(Locale.US)
            if (needle.isEmpty()) continue
            val matched = if (isBuiltInUrlOnly(rule.id)) {
                urlLower.contains(needle)
            } else {
                fullHaystack.contains(needle)
            }
            if (!matched) continue

            if (rule.blockServer) blocked = true
            if (rule.replaceHostWith.isNotBlank() && hostLower.isNotBlank()) {
                url = runCatching {
                    val uri = URI(url)
                    URI(
                        uri.scheme ?: "https",
                        uri.userInfo,
                        rule.replaceHostWith.trim(),
                        uri.port,
                        uri.path,
                        uri.query,
                        uri.fragment
                    ).toString()
                }.getOrDefault(url)
            }
            if (rule.forceUserAgent.isNotBlank()) {
                headers.keys.removeAll { it.equals("User-Agent", ignoreCase = true) }
                headers["User-Agent"] = rule.forceUserAgent.trim()
            }
            if (rule.forceReferer.isNotBlank()) {
                referer = rule.forceReferer.trim()
                headers.keys.removeAll { it.equals("Referer", ignoreCase = true) }
                headers["Referer"] = rule.forceReferer.trim()
            }
            if (rule.forceOrigin.isNotBlank()) {
                headers.keys.removeAll { it.equals("Origin", ignoreCase = true) }
                headers["Origin"] = rule.forceOrigin.trim()
            }
            if (rule.stripRefererAndOrigin) {
                stripRefOrigin = true
                referer = null
                headers.keys.removeAll { it.equals("Referer", ignoreCase = true) || it.equals("Origin", ignoreCase = true) }
            }
            if (rule.forceMime.isNotBlank()) {
                forceMime = rule.forceMime.trim().lowercase(Locale.US)
            }
        }

        if (!stripRefOrigin && !referer.isNullOrBlank() && headers.keys.none { it.equals("Referer", ignoreCase = true) }) {
            headers["Referer"] = referer
        }

        return PatchedStreamResult(
            url = url,
            headers = headers,
            referer = referer,
            forceMime = forceMime,
            blocked = blocked
        )
    }

    private fun mergeRules(builtIn: List<LiveProviderRule>, remote: List<LiveProviderRule>): List<LiveProviderRule> {
        val map = linkedMapOf<String, LiveProviderRule>()
        builtIn.forEach { map[it.id] = it }
        remote.forEach { map[it.id] = it }
        return map.values.toList()
    }

    private fun persistRules(rules: List<LiveProviderRule>, version: String, status: String) {
        val arr = JSONArray()
        rules.forEach { r ->
            arr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("match", r.matchHostOrProvider)
                    put("replaceHostWith", r.replaceHostWith)
                    put("forceReferer", r.forceReferer)
                    put("forceOrigin", r.forceOrigin)
                    put("forceUserAgent", r.forceUserAgent)
                    put("stripRefererAndOrigin", r.stripRefererAndOrigin)
                    put("forceMime", r.forceMime)
                    put("blockServer", r.blockServer)
                    put("note", r.note)
                }
            )
        }
        val now = System.currentTimeMillis()
        prefs?.edit()
            ?.putString(KEY_JSON, arr.toString())
            ?.putString(KEY_VERSION, version)
            ?.putLong(KEY_UPDATED, now)
            ?.apply()
        _state.value = _state.value.copy(
            versionLabel = version,
            lastUpdatedEpochMs = now,
            rules = rules,
            lastStatus = status
        )
    }

    private fun parseRulesArray(arr: JSONArray): List<LiveProviderRule> = buildList {
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val match = o.optString("match").ifBlank { o.optString("matchHostOrProvider") }.trim()
            if (match.isEmpty()) continue
            add(
                LiveProviderRule(
                    id = o.optString("id").ifBlank { "rule_$i" },
                    matchHostOrProvider = match,
                    replaceHostWith = o.optString("replaceHostWith").trim(),
                    forceReferer = o.optString("forceReferer").trim(),
                    forceOrigin = o.optString("forceOrigin").trim(),
                    forceUserAgent = o.optString("forceUserAgent").trim(),
                    stripRefererAndOrigin = o.optBoolean("stripRefererAndOrigin", false),
                    forceMime = o.optString("forceMime").trim(),
                    blockServer = o.optBoolean("blockServer", false),
                    note = o.optString("note").trim()
                )
            )
        }
    }

    const val SAMPLE_HOTFIX_JSON = """{
  "version": "2026.12.29-2",
  "rules": [
    {
      "id": "custom_mirror_example",
      "match": "example-cdn.invalid",
      "replaceHostWith": "",
      "forceReferer": "https://example.invalid/",
      "forceOrigin": "https://example.invalid",
      "forceMime": "hls",
      "note": "Optional manual override"
    }
  ]
}"""
}

data class PatchedStreamResult(
    val url: String,
    val headers: LinkedHashMap<String, String>,
    val referer: String?,
    val forceMime: String?,
    val blocked: Boolean
)
