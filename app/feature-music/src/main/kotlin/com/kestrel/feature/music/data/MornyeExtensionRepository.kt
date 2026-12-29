// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.music.data

import android.content.Context
import com.kestrel.feature.music.model.ExtensionCompatibility
import com.kestrel.feature.music.model.InstalledMornyeExtension
import com.kestrel.feature.music.model.MornyeRegistryExtension
import com.kestrel.feature.music.model.MusicExtensionCategoryFilter
import com.kestrel.feature.music.model.MusicRepoSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Default preconfigured Mornye music extension registry repository.
 * - Pre-registers `https://raw.githubusercontent.com/mornyeapp/Mornye-Extension/main/registry.json`
 *   automatically without requiring the user to paste any URL.
 * - Populates the catalogue dynamically from live registry JSON (never hardcoded).
 * - Downloads `.sflx` packages with SHA-256 verification and `minAppVersion` checks.
 * - Inspects ZIP/manifest contents SAFELY without executing arbitrary downloaded code,
 *   reporting exact `requiredRuntimeFeatures` incompatibility honestly.
 */
@Singleton
class MornyeExtensionRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json
) {
    companion object {
        const val DEFAULT_MORNYE_REPO_ID = "mornye_default"
        const val DEFAULT_MORNYE_REPO_NAME = "Mornye Official Registry"
        const val DEFAULT_MORNYE_REGISTRY_URL =
            "https://raw.githubusercontent.com/mornyeapp/Mornye-Extension/main/registry.json"

        private const val PREFS_NAME = "kizaku_mornye_music_repo"
        private const val KEY_INSTALLED = "installed_extensions_json"
        private const val KEY_CUSTOM_REPOS = "custom_repos_json"
        private const val KEY_LAST_SYNC = "last_sync_epoch_ms"
        private const val KEY_CACHED_REGISTRY = "cached_registry_json"
        private const val KIZAKU_RUNTIME_COMPAT_VERSION = "5.6.0"

        // Features currently NOT implemented inside KizaKu's native plugin host.
        private val SUPPORTED_RUNTIME_FEATURES = emptySet<String>()
    }

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val extDir = File(context.filesDir, "music_extensions/mornye").apply { mkdirs() }

    private val _repositories = MutableStateFlow(loadRepositories())
    val repositories: StateFlow<List<MusicRepoSource>> = _repositories.asStateFlow()

    private val _catalogue = MutableStateFlow<List<MornyeRegistryExtension>>(loadCachedRegistry())
    val catalogue: StateFlow<List<MornyeRegistryExtension>> = _catalogue.asStateFlow()

    private val _installed = MutableStateFlow<List<InstalledMornyeExtension>>(loadInstalled())
    val installed: StateFlow<List<InstalledMornyeExtension>> = _installed.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _lastSyncedAtMs = MutableStateFlow(prefs.getLong(KEY_LAST_SYNC, 0L))
    val lastSyncedAtMs: StateFlow<Long> = _lastSyncedAtMs.asStateFlow()

    suspend fun refreshRegistry(repoUrl: String = DEFAULT_MORNYE_REGISTRY_URL): Result<List<MornyeRegistryExtension>> =
        withContext(Dispatchers.IO) {
            _isLoading.value = true
            _lastError.value = null
            try {
                val req = Request.Builder()
                    .url(repoUrl)
                    .header("User-Agent", "KizaKuMusic/1.0")
                    .header("Accept", "application/json")
                    .build()
                val raw = okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IOException("Registry fetch failed (HTTP ${resp.code})")
                    }
                    resp.body?.string().orEmpty()
                }
                val parsed = parseRegistryJson(raw)
                if (parsed.isEmpty()) {
                    throw IOException("Registry returned zero extensions.")
                }
                _catalogue.value = parsed
                val now = System.currentTimeMillis()
                _lastSyncedAtMs.value = now
                prefs.edit()
                    .putString(KEY_CACHED_REGISTRY, raw)
                    .putLong(KEY_LAST_SYNC, now)
                    .apply()
                Result.success(parsed)
            } catch (err: Throwable) {
                val msg = err.message ?: "Unable to fetch Mornye extension registry."
                _lastError.value = msg
                Result.failure(err)
            } finally {
                _isLoading.value = false
            }
        }

    fun filterCatalogue(
        query: String,
        category: MusicExtensionCategoryFilter,
        items: List<MornyeRegistryExtension> = _catalogue.value
    ): List<MornyeRegistryExtension> {
        val q = query.trim().lowercase(Locale.US)
        return items.filter { ext ->
            val tagsLower = ext.tags.map { it.lowercase(Locale.US) }
            val matchesCategory = when (category) {
                MusicExtensionCategoryFilter.ALL -> true
                MusicExtensionCategoryFilter.SONGS ->
                    ext.category.equals("download", true) || "search" in tagsLower || "streaming" in tagsLower
                MusicExtensionCategoryFilter.LYRICS -> "lyrics" in tagsLower || "lyrics" in ext.description.lowercase(Locale.US)
                MusicExtensionCategoryFilter.NEW_MUSIC -> "homefeed" in tagsLower || "playlist" in tagsLower
                MusicExtensionCategoryFilter.COVERS -> "metadata" in tagsLower || "artwork" in ext.description.lowercase(Locale.US)
            }
            val matchesQuery = q.isEmpty() ||
                ext.displayName.lowercase(Locale.US).contains(q) ||
                ext.description.lowercase(Locale.US).contains(q) ||
                tagsLower.any { it.contains(q) }
            matchesCategory && matchesQuery
        }
    }

    suspend fun downloadAndInspect(
        ext: MornyeRegistryExtension
    ): Result<InstalledMornyeExtension> = withContext(Dispatchers.IO) {
        runCatching {
            if (!ext.downloadUrl.startsWith("https://", ignoreCase = true)) {
                throw IOException("Insecure or missing extension download URL.")
            }
            val safeId = ext.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val target = File(extDir, "$safeId-${ext.version}.sflx")
            val temp = File(extDir, "$safeId-${ext.version}.sflx.part")

            val req = Request.Builder()
                .url(ext.downloadUrl)
                .header("User-Agent", "KizaKuMusic/1.0")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Download failed (HTTP ${resp.code})")
                }
                val body = resp.body ?: throw IOException("Empty package body.")
                temp.outputStream().use { out ->
                    body.byteStream().copyTo(out)
                }
            }

            // SHA-256 verification when supplied in registry metadata.
            val shaVerified = if (ext.sha256.isNotBlank()) {
                val actualHash = sha256Hex(temp)
                if (!actualHash.equals(ext.sha256.trim(), ignoreCase = true)) {
                    temp.delete()
                    throw IOException("SHA-256 integrity mismatch for ${ext.displayName}. Package deleted.")
                }
                true
            } else {
                false
            }

            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }

            val inspection = inspectSflxArchive(target, ext.minAppVersion)
            val record = InstalledMornyeExtension(
                id = ext.id,
                displayName = ext.displayName,
                version = ext.version,
                localPath = target.absolutePath,
                sha256Verified = shaVerified,
                enabled = inspection.compatibility == ExtensionCompatibility.COMPATIBLE,
                compatibility = inspection.compatibility,
                missingRuntimeFeatures = inspection.missingFeatures,
                compatibilityNote = inspection.note
            )
            saveInstalled(_installed.value.filterNot { it.id == ext.id } + record)
            record
        }
    }

    fun setExtensionEnabled(id: String, enabled: Boolean): Boolean {
        val current = _installed.value.firstOrNull { it.id == id } ?: return false
        if (enabled && current.compatibility != ExtensionCompatibility.COMPATIBLE) {
            // Never pretend an incompatible .sflx extension can be activated safely.
            return false
        }
        saveInstalled(_installed.value.map { if (it.id == id) it.copy(enabled = enabled) else it })
        return true
    }

    fun uninstall(id: String) {
        val entry = _installed.value.firstOrNull { it.id == id }
        if (entry != null) {
            runCatching { File(entry.localPath).delete() }
        }
        saveInstalled(_installed.value.filterNot { it.id == id })
    }

    fun hasUpdate(ext: MornyeRegistryExtension): Boolean {
        val inst = _installed.value.firstOrNull { it.id == ext.id } ?: return false
        return compareVersions(ext.version, inst.version) > 0
    }

    fun addCustomRepository(name: String, url: String): Result<Unit> = runCatching {
        val cleanUrl = url.trim()
        require(cleanUrl.startsWith("https://", ignoreCase = true)) { "Repository URL must use HTTPS." }
        val newRepo = MusicRepoSource(
            id = "custom_${cleanUrl.hashCode()}",
            name = name.trim().ifBlank { cleanUrl.substringAfterLast('/') },
            url = cleanUrl,
            isBuiltInDefault = false
        )
        val updated = (_repositories.value.filterNot { it.url == cleanUrl } + newRepo)
        _repositories.value = updated
        saveCustomRepositories(updated.filterNot { it.isBuiltInDefault })
    }

    fun removeCustomRepository(repoId: String) {
        val updated = _repositories.value.filter { it.isBuiltInDefault || it.id != repoId }
        _repositories.value = updated
        saveCustomRepositories(updated.filterNot { it.isBuiltInDefault })
    }

    private data class InspectionResult(
        val compatibility: ExtensionCompatibility,
        val missingFeatures: List<String>,
        val note: String
    )

    private fun inspectSflxArchive(file: File, registryMinVersion: String): InspectionResult {
        return runCatching {
            ZipFile(file).use { zip ->
                val manifestEntry = zip.getEntry("manifest.json")
                    ?: return InspectionResult(
                        compatibility = ExtensionCompatibility.INVALID_PACKAGE,
                        missingFeatures = emptyList(),
                        note = "Missing manifest.json inside .sflx archive."
                    )
                val manifestRaw = zip.getInputStream(manifestEntry).bufferedReader().use { it.readText() }
                val manifest = JSONObject(manifestRaw)
                val required = mutableListOf<String>()
                val reqArr = manifest.optJSONArray("requiredRuntimeFeatures") ?: JSONArray()
                for (i in 0 until reqArr.length()) {
                    reqArr.optString(i).takeIf { it.isNotBlank() }?.let(required::add)
                }
                val minVer = manifest.optString("minAppVersion").ifBlank { registryMinVersion }
                val missing = required.filterNot { it in SUPPORTED_RUNTIME_FEATURES }
                when {
                    missing.isNotEmpty() -> InspectionResult(
                        compatibility = ExtensionCompatibility.REQUIRES_MORNYE_RUNTIME,
                        missingFeatures = missing,
                        note = "Package verified (SHA-256 & ZIP OK), but requires Mornye runtime features not yet available in KizaKu: ${missing.joinToString(", ")}. Not executed for safety."
                    )
                    minVer.isNotBlank() && compareVersions(minVer, KIZAKU_RUNTIME_COMPAT_VERSION) > 0 -> InspectionResult(
                        compatibility = ExtensionCompatibility.APP_VERSION_TOO_OLD,
                        missingFeatures = emptyList(),
                        note = "Requires runtime version $minVer or newer."
                    )
                    else -> InspectionResult(
                        compatibility = ExtensionCompatibility.COMPATIBLE,
                        missingFeatures = emptyList(),
                        note = "Verified & compatible metadata/package."
                    )
                }
            }
        }.getOrElse { err ->
            InspectionResult(
                compatibility = ExtensionCompatibility.INVALID_PACKAGE,
                missingFeatures = emptyList(),
                note = "Invalid .sflx ZIP package: ${err.message}"
            )
        }
    }

    private fun parseRegistryJson(raw: String): List<MornyeRegistryExtension> {
        val root = JSONObject(raw)
        val arr = root.optJSONArray("extensions") ?: return emptyList()
        val out = mutableListOf<MornyeRegistryExtension>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").ifBlank { obj.optString("name") }.trim()
            if (id.isEmpty()) continue
            val tags = mutableListOf<String>()
            val tagsArr = obj.optJSONArray("tags")
            if (tagsArr != null) {
                for (t in 0 until tagsArr.length()) {
                    tagsArr.optString(t).takeIf { it.isNotBlank() }?.let(tags::add)
                }
            }
            out += MornyeRegistryExtension(
                id = id,
                name = obj.optString("name", id),
                displayName = obj.optString("display_name").ifBlank { obj.optString("name", id) },
                version = obj.optString("version", "0.0.0"),
                description = obj.optString("description"),
                downloadUrl = obj.optString("download_url"),
                sha256 = obj.optString("sha256"),
                iconUrl = obj.optString("icon_url").takeIf { it.startsWith("http") },
                category = obj.optString("category", "integration"),
                tags = tags,
                updatedAt = obj.optString("updated_at"),
                minAppVersion = obj.optString("min_app_version")
            )
        }
        return out
    }

    private fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun compareVersions(a: String, b: String): Int {
        val pa = a.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val pb = b.split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val len = maxOf(pa.size, pb.size)
        for (i in 0 until len) {
            val diff = pa.getOrElse(i) { 0 } - pb.getOrElse(i) { 0 }
            if (diff != 0) return diff
        }
        return 0
    }

    private fun loadRepositories(): List<MusicRepoSource> {
        val defaultRepo = MusicRepoSource(
            id = DEFAULT_MORNYE_REPO_ID,
            name = DEFAULT_MORNYE_REPO_NAME,
            url = DEFAULT_MORNYE_REGISTRY_URL,
            isBuiltInDefault = true
        )
        val raw = prefs.getString(KEY_CUSTOM_REPOS, null).orEmpty()
        val customs = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { idx ->
                val o = arr.optJSONObject(idx) ?: return@mapNotNull null
                val url = o.optString("url").takeIf { it.startsWith("https://") } ?: return@mapNotNull null
                MusicRepoSource(
                    id = o.optString("id", "custom_$idx"),
                    name = o.optString("name", url),
                    url = url,
                    isBuiltInDefault = false
                )
            }
        }.getOrDefault(emptyList())
        return listOf(defaultRepo) + customs
    }

    private fun saveCustomRepositories(list: List<MusicRepoSource>) {
        val arr = JSONArray()
        list.forEach { repo ->
            arr.put(JSONObject().put("id", repo.id).put("name", repo.name).put("url", repo.url))
        }
        prefs.edit().putString(KEY_CUSTOM_REPOS, arr.toString()).apply()
    }

    private fun loadCachedRegistry(): List<MornyeRegistryExtension> =
        prefs.getString(KEY_CACHED_REGISTRY, null)?.let { raw ->
            runCatching { parseRegistryJson(raw) }.getOrDefault(emptyList())
        }.orEmpty()

    private fun loadInstalled(): List<InstalledMornyeExtension> =
        prefs.getString(KEY_INSTALLED, null)?.let { raw ->
            runCatching { json.decodeFromString<List<InstalledMornyeExtension>>(raw) }.getOrDefault(emptyList())
        }.orEmpty()

    private fun saveInstalled(list: List<InstalledMornyeExtension>) {
        _installed.value = list
        prefs.edit().putString(KEY_INSTALLED, json.encodeToString(list)).apply()
    }
}
