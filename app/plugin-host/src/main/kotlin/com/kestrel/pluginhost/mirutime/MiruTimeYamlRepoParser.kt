// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.pluginhost.mirutime

import com.kestrel.core.network.KestrelHeaderSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URI

data class MiruTimeLanguageIndex(
    val code: String,
    val name: String,
    val url: String
)

data class MiruTimeLibrary(
    val id: String,
    val url: String,
    val sha256: String
)

data class MiruTimePlugin(
    val id: String,
    val name: String,
    val version: String,
    val url: String,
    val iconUrl: String?,
    val language: String,
    val contentType: String,
    val requires: List<String>
)

data class MiruTimeRootManifest(
    val languages: List<MiruTimeLanguageIndex>,
    val libraries: List<MiruTimeLibrary>
)

/**
 * Resilient MiruTime v2 YAML repository & Lua plugin downloader:
 * - Resolves relative URLs inside root and per-language YAML manifests against the active mirror.
 * - Falls back automatically across GitHub raw, jsDelivr CDN, and Codeberg mirrors for root
 *   indexes, per-language manifests, AND individual `.lua` plugin downloads.
 * - Rejects HTML error pages (e.g. GitHub 404/rate-limit pages) so broken HTML is never saved
 *   to disk as a `.lua` plugin script.
 */
class MiruTimeYamlRepoParser(
    private val okHttpClient: OkHttpClient
) {
    suspend fun fetchRootManifest(
        urls: List<String> = DEFAULT_ROOT_MIRRORS
    ): Result<MiruTimeRootManifest> = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        val expanded = urls.flatMap(::expandMirrors).distinct()
        for (url in expanded) {
            runCatching {
                val yaml = fetchText(url)
                parseRootYaml(yaml, baseUrl = url)
            }.onSuccess { manifest ->
                if (manifest.languages.isNotEmpty()) return@withContext Result.success(manifest)
            }.onFailure { lastError = it }
        }
        Result.failure(lastError ?: IOException("Unable to reach any MiruTime mirror"))
    }

    suspend fun fetchLanguagePlugins(index: MiruTimeLanguageIndex): Result<List<MiruTimePlugin>> =
        withContext(Dispatchers.IO) {
            var lastError: Throwable? = null
            val candidates = expandMirrors(index.url)
            for (url in candidates) {
                runCatching {
                    val yaml = fetchText(url)
                    parseLanguageYaml(yaml, defaultLanguage = index.code, baseUrl = url)
                }.onSuccess { plugins ->
                    if (plugins.isNotEmpty()) return@withContext Result.success(plugins)
                }.onFailure { lastError = it }
            }
            Result.failure(lastError ?: IOException("Unable to load MiruTime language index (${index.code})"))
        }

    /**
     * Downloads a MiruTime `.lua` source script across GitHub/jsDelivr/Codeberg mirrors,
     * rejecting empty responses or HTML error pages.
     */
    suspend fun downloadLuaScript(pluginUrl: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanInput = pluginUrl.trim()
        if (cleanInput.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Empty MiruTime Lua plugin URL"))
        }
        var lastError: Throwable? = null
        val candidates = expandMirrors(cleanInput)
        for (candidate in candidates) {
            runCatching {
                val text = fetchText(candidate)
                val trimmed = text.trimStart()
                if (trimmed.isBlank()) throw IOException("Empty Lua script from $candidate")
                if (trimmed.startsWith("<!DOCTYPE", ignoreCase = true) ||
                    trimmed.startsWith("<html", ignoreCase = true) ||
                    trimmed.startsWith("<?xml", ignoreCase = true)
                ) {
                    throw IOException("Server returned HTML instead of Lua script ($candidate)")
                }
                text
            }.onSuccess { luaCode ->
                return@withContext Result.success(luaCode)
            }.onFailure { lastError = it }
        }
        Result.failure(lastError ?: IOException("Failed to download MiruTime Lua script: $cleanInput"))
    }

    fun parseRootYaml(yaml: String, baseUrl: String? = null): MiruTimeRootManifest {
        val languages = mutableListOf<MiruTimeLanguageIndex>()
        val libraries = mutableListOf<MiruTimeLibrary>()

        var section = ""
        var curLangCode = ""
        var curLangName = ""
        var curLangUrl = ""

        var curLibId = ""
        var curLibUrl = ""
        var curLibSha = ""

        fun flushLang() {
            if (curLangCode.isNotBlank() && curLangUrl.isNotBlank()) {
                languages += MiruTimeLanguageIndex(
                    code = curLangCode,
                    name = curLangName.ifBlank { curLangCode.uppercase() },
                    url = resolveUrl(baseUrl, curLangUrl)
                )
            }
            curLangCode = ""; curLangName = ""; curLangUrl = ""
        }

        fun flushLib() {
            if (curLibId.isNotBlank() && curLibUrl.isNotBlank()) {
                libraries += MiruTimeLibrary(curLibId, resolveUrl(baseUrl, curLibUrl), curLibSha)
            }
            curLibId = ""; curLibUrl = ""; curLibSha = ""
        }

        for (raw in yaml.lines()) {
            val line = raw.trimEnd()
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue

            if (!line.startsWith(" ")) {
                if (section == "languages") flushLang()
                if (section == "libraries") flushLib()
                section = trimmed.substringBefore(':').lowercase()
                continue
            }

            if (section == "languages") {
                val indent = line.indexOfFirst { !it.isWhitespace() }
                if (indent == 2 && trimmed.endsWith(":")) {
                    flushLang()
                    curLangCode = trimmed.removeSuffix(":").trim().trim('"').trim('\'')
                } else if (trimmed.startsWith("name:")) {
                    curLangName = unquote(trimmed.substringAfter(':'))
                } else if (trimmed.startsWith("url:")) {
                    curLangUrl = unquote(trimmed.substringAfter(':'))
                }
            } else if (section == "libraries") {
                if (trimmed.startsWith("- id:")) {
                    flushLib()
                    curLibId = unquote(trimmed.substringAfter(':'))
                } else if (trimmed.startsWith("url:")) {
                    curLibUrl = unquote(trimmed.substringAfter(':'))
                } else if (trimmed.startsWith("sha256:")) {
                    curLibSha = unquote(trimmed.substringAfter(':'))
                }
            }
        }
        if (section == "languages") flushLang()
        if (section == "libraries") flushLib()

        return MiruTimeRootManifest(languages, libraries)
    }

    fun parseLanguageYaml(
        yaml: String,
        defaultLanguage: String,
        baseUrl: String? = null
    ): List<MiruTimePlugin> {
        val plugins = mutableListOf<MiruTimePlugin>()
        var id = ""; var name = ""; var version = "1.0.0"; var url = ""
        var icon: String? = null; var lang = defaultLanguage; var contentType = "novel"
        var requires = emptyList<String>()

        fun flush() {
            if (id.isNotBlank() && url.isNotBlank()) {
                plugins += MiruTimePlugin(
                    id = id,
                    name = name.ifBlank { id },
                    version = version,
                    url = resolveUrl(baseUrl, url),
                    iconUrl = icon?.let { resolveUrl(baseUrl, it) },
                    language = lang,
                    contentType = contentType,
                    requires = requires
                )
            }
            id = ""; name = ""; version = "1.0.0"; url = ""
            icon = null; lang = defaultLanguage; contentType = "novel"; requires = emptyList()
        }

        for (raw in yaml.lines()) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) continue
            when {
                trimmed.startsWith("- id:") -> {
                    flush()
                    id = unquote(trimmed.substringAfter(':'))
                }
                trimmed.startsWith("name:") -> name = unquote(trimmed.substringAfter(':'))
                trimmed.startsWith("version:") -> version = unquote(trimmed.substringAfter(':'))
                trimmed.startsWith("url:") -> url = unquote(trimmed.substringAfter(':'))
                trimmed.startsWith("icon:") -> icon = unquote(trimmed.substringAfter(':')).ifBlank { null }
                trimmed.startsWith("language:") -> lang = unquote(trimmed.substringAfter(':'))
                trimmed.startsWith("content_type:") -> contentType = unquote(trimmed.substringAfter(':'))
                trimmed.startsWith("requires:") -> {
                    val inside = trimmed.substringAfter('[').substringBefore(']')
                    requires = inside.split(',')
                        .map { unquote(it) }
                        .filter { it.isNotBlank() }
                }
            }
        }
        flush()
        return plugins
    }

    private fun resolveUrl(baseUrl: String?, rawTarget: String): String {
        val target = rawTarget.trim()
        if (target.startsWith("http://", ignoreCase = true) ||
            target.startsWith("https://", ignoreCase = true)
        ) {
            return target
        }
        if (target.startsWith("//")) return "https:$target"
        if (baseUrl.isNullOrBlank()) return target
        return runCatching { URI(baseUrl).resolve(target).toString() }.getOrDefault(target)
    }

    private fun expandMirrors(rawUrl: String): List<String> {
        val clean = rawUrl.trim().replace(" ", "%20")
        val out = LinkedHashSet<String>()
        out.add(clean)

        val ghRaw = Regex("^https?://raw\\.githubusercontent\\.com/([^/]+)/([^/]+)/(?:refs/heads/)?([^/]+)/(.*)$")
        ghRaw.matchEntire(clean)?.let { m ->
            val (owner, repo, branch, path) = m.destructured
            out.add("https://cdn.jsdelivr.net/gh/$owner/$repo@$branch/$path")
            out.add("https://codeberg.org/$owner/$repo/raw/branch/$branch/$path")
        }

        val jsd = Regex("^https?://cdn\\.jsdelivr\\.net/gh/([^/]+)/([^/@]+)@([^/]+)/(.*)$")
        jsd.matchEntire(clean)?.let { m ->
            val (owner, repo, branch, path) = m.destructured
            val normalizedBranch = branch.removePrefix("jsdelivr-")
            out.add("https://raw.githubusercontent.com/$owner/$repo/refs/heads/$normalizedBranch/$path")
            out.add("https://raw.githubusercontent.com/$owner/$repo/$normalizedBranch/$path")
            out.add("https://codeberg.org/$owner/$repo/raw/branch/$normalizedBranch/$path")
        }

        val cb = Regex("^https?://codeberg\\.org/([^/]+)/([^/]+)/raw/branch/([^/]+)/(.*)$")
        cb.matchEntire(clean)?.let { m ->
            val (owner, repo, branch, path) = m.destructured
            out.add("https://raw.githubusercontent.com/$owner/$repo/refs/heads/$branch/$path")
            out.add("https://cdn.jsdelivr.net/gh/$owner/$repo@$branch/$path")
        }

        return out.toList()
    }

    private fun fetchText(url: String): String {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", KestrelHeaderSanitizer.CHROME_MOBILE_UA)
            .build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code} fetching $url")
            return resp.body?.string() ?: throw IOException("Empty MiruTime response")
        }
    }

    private fun unquote(raw: String): String =
        raw.trim().removeSurrounding("\"").removeSurrounding("'")

    companion object {
        val DEFAULT_ROOT_MIRRORS: List<String> = listOf(
            "https://raw.githubusercontent.com/HnDK0/external-sources/refs/heads/v2/index.yaml",
            "https://cdn.jsdelivr.net/gh/HnDK0/external-sources@jsdelivr-v2/index.yaml",
            "https://codeberg.org/HnDK0/external-sources/raw/branch/v2/index.yaml"
        )
    }
}
