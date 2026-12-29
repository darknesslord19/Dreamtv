// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.pluginhost.cloudstream

import com.kestrel.core.diag.KestrelCrashAndLogcatManager
import com.kestrel.core.network.KestrelHeaderSanitizer
import com.kestrel.core.network.VideoInterceptorRegistry
import com.kestrel.core.perf.BackgroundThreadPriority
import com.kestrel.domain.model.CatalogRow
import com.kestrel.domain.model.MediaDetails
import com.kestrel.domain.model.MediaSummary
import com.kestrel.domain.model.MediaType
import com.kestrel.domain.model.RepoType
import com.kestrel.domain.model.ResolvedLinks
import com.kestrel.domain.model.StreamSource
import com.kestrel.domain.model.SubtitleTrack
import com.kestrel.domain.provider.SourceProvider
import com.kestrel.pluginhost.PluginSandbox
import com.kestrel.pluginhost.compat.ProviderCompatGuard
import com.kestrel.pluginhost.compat.SmartTubeAudioResolver
import com.lagradost.cloudstream3.MainAPI
import com.lagradost.cloudstream3.MainPageData
import com.lagradost.cloudstream3.MainPageRequest
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.extractorApis
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Interceptor
import java.net.UnknownHostException
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLHandshakeException

/**
 * Adapts a single CloudStream [MainAPI] instance to Kizaku's [SourceProvider],
 * isolating every call inside [PluginSandbox] + [ProviderCompatGuard].
 *
 * - Catches `NotImplementedError` safely on `search(query, page)`, `search(query)`,
 *   `load(url)`, and `loadLinks(...)` so partial/stub plugins never crash.
 * - Uses [SmartTubeAudioResolver.isVideoOnly] and deduplicates strictly by `url|extractorName`
 *   so adaptive video-only streams (SmartTube/YouTube/DASH) are NEVER emitted silently before
 *   their companion audio track is paired.
 * - Sanitizes all stream/subtitle headers via [KestrelHeaderSanitizer].
 */
class CloudStreamAdapter(
    override val pluginId: String,
    override val providerId: String,
    private val api: MainAPI,
    private val sandbox: PluginSandbox
) : SourceProvider {

    override val name: String
        get() = api.name

    override val language: String
        get() = api.lang

    override val repoType: RepoType = RepoType.CLOUDSTREAM

    override val supportedTypes: Set<MediaType>
        get() = api.supportedTypes.map { CloudStreamMappers.mapTvType(it) }.toSet()

    override val hasCatalog: Boolean
        get() = api.hasMainPage

    override suspend fun getCatalog(page: Int): Result<List<CatalogRow>> =
        sandbox.execute(
            pluginId = pluginId,
            timeoutMs = maxOf(api.getMainPageTimeoutMs ?: 0L, 45_000L),
            maxRetries = 0
        ) {
            if (!api.hasMainPage) return@execute emptyList()
            val allSections = api.mainPage
                .filter { it.name.isNotBlank() || it.data.isNotBlank() }
                .ifEmpty { listOf(MainPageData("", "", false)) }

            val safePage = page.coerceAtLeast(1)
            val batchSections: List<MainPageData>
            val sectionPage: Int
            if (allSections.size > MAX_SECTIONS_PER_HOME_BATCH) {
                val startIndex = (safePage - 1) * MAX_SECTIONS_PER_HOME_BATCH
                if (startIndex >= allSections.size) {
                    batchSections = allSections.take(MAX_SECTIONS_PER_HOME_BATCH)
                    sectionPage = ((startIndex - allSections.size) / MAX_SECTIONS_PER_HOME_BATCH) + 2
                } else {
                    batchSections = allSections.drop(startIndex).take(MAX_SECTIONS_PER_HOME_BATCH)
                    sectionPage = 1
                }
            } else {
                batchSections = allSections
                sectionPage = safePage
            }

            val sectionErrors = Collections.synchronizedList(mutableListOf<Throwable>())
            val completedByIndex = ConcurrentHashMap<Int, List<CatalogRow>>()
            val sectionSemaphore = Semaphore(8)

            withTimeoutOrNull(CATALOG_SOFT_BUDGET_MS) {
                coroutineScope {
                    batchSections.mapIndexed { index, section ->
                        async {
                            sectionSemaphore.withPermit {
                                val req = MainPageRequest(
                                    name = section.name,
                                    data = section.data,
                                    horizontalImages = section.horizontalImages
                                )
                                var firstError: Throwable? = null
                                var response = withTimeoutOrNull(18_000L) {
                                    try {
                                        api.getMainPage(sectionPage, req)
                                    } catch (ce: CancellationException) {
                                        throw ce
                                    } catch (t: Throwable) {
                                        firstError = t
                                        sectionErrors.add(t)
                                        null
                                    }
                                }
                                if (response == null && firstError == null) {
                                    sectionErrors.add(IllegalStateException("Section '${section.name.ifBlank { name }}' timed out"))
                                }
                                val isFatal = firstError is UnknownHostException ||
                                    firstError is SSLHandshakeException ||
                                    firstError is NotImplementedError ||
                                    firstError?.message?.let { msg ->
                                        "HTTP 403" in msg || "HTTP 404" in msg || "HTTP 429" in msg || "Unable to resolve host" in msg
                                    } == true
                                if (response == null && !isFatal) {
                                    delay(200L)
                                    response = withTimeoutOrNull(10_000L) {
                                        try {
                                            api.getMainPage(sectionPage, req)
                                        } catch (ce: CancellationException) {
                                            throw ce
                                        } catch (t: Throwable) {
                                            sectionErrors.add(t)
                                            null
                                        }
                                    }
                                }
                                val mappedRows = response?.items.orEmpty().map { list ->
                                    val row = CloudStreamMappers.mapHomePageList(
                                        list = list,
                                        providerId = providerId,
                                        providerName = name,
                                        hasNext = response?.hasNext == true || allSections.size > MAX_SECTIONS_PER_HOME_BATCH,
                                        baseUrl = api.mainUrl
                                    )
                                    if (row.items.size > MAX_ITEMS_PER_CATALOG_ROW) {
                                        row.copy(items = row.items.take(MAX_ITEMS_PER_CATALOG_ROW))
                                    } else row
                                }.filter { it.items.isNotEmpty() }
                                if (mappedRows.isNotEmpty()) {
                                    completedByIndex[index] = mappedRows
                                }
                            }
                        }
                    }.awaitAll()
                }
            }

            val rows = batchSections.indices.flatMap { completedByIndex[it].orEmpty() }
                .take(MAX_ROWS_PER_PROVIDER_CALL)
            if (rows.isEmpty() && sectionErrors.isNotEmpty()) {
                throw sectionErrors.first()
            }
            rows
        }

    companion object {
        private const val MAX_SECTIONS_PER_HOME_BATCH = 36
        private const val MAX_ITEMS_PER_CATALOG_ROW = 100
        private const val MAX_ROWS_PER_PROVIDER_CALL = 72
        private const val CATALOG_SOFT_BUDGET_MS = 42_000L

        private fun resolveVideoInterceptor(api: MainAPI, link: ExtractorLink): Interceptor? {
            val fromMainApi = runCatching {
                val method = api.javaClass.getMethod("getVideoInterceptor", ExtractorLink::class.java)
                method.invoke(api, link) as? Interceptor
            }.getOrNull()
            if (fromMainApi != null) return fromMainApi

            val match = runCatching {
                extractorApis.firstOrNull { ext ->
                    ext.name.equals(link.source, ignoreCase = true) ||
                        ext.name.equals(link.name, ignoreCase = true)
                }
            }.getOrNull() ?: return null
            return runCatching {
                val method = match.javaClass.getMethod("getVideoInterceptor", ExtractorLink::class.java)
                method.invoke(match, link) as? Interceptor
            }.getOrNull()
        }
    }

    override suspend fun search(query: String, page: Int): Result<List<MediaSummary>> =
        ProviderCompatGuard.executeGuarded(
            providerId = providerId,
            providerName = name,
            ecosystem = "CLOUDSTREAM",
            language = language,
            iconUrl = iconUrl,
            timeoutMs = 35_000L
        ) {
            sandbox.execute(pluginId = pluginId, timeoutMs = 34_000L) {
                BackgroundThreadPriority.runWithElevatedPriority {
                    val paged = try {
                        api.search(query, page)?.items
                    } catch (_: NotImplementedError) {
                        if (page == 1) {
                            try {
                                api.search(query)
                            } catch (_: NotImplementedError) {
                                emptyList()
                            }
                        } else {
                            emptyList()
                        }
                    } catch (_: AbstractMethodError) {
                        if (page == 1) {
                            try {
                                api.search(query)
                            } catch (_: Throwable) {
                                emptyList()
                            }
                        } else {
                            emptyList()
                        }
                    }
                    val mapped = paged.orEmpty().map {
                        CloudStreamMappers.mapSearchResponse(it, providerId, name, api.mainUrl)
                    }
                    KestrelCrashAndLogcatManager.logDiagnostic(
                        component = "CS3Adapter",
                        provider = name,
                        operation = "search",
                        status = if (mapped.isNotEmpty()) "OK" else "EMPTY",
                        details = "page=$page count=${mapped.size}"
                    )
                    mapped
                }
            }.getOrThrow()
        }

    override suspend fun load(url: String): Result<MediaDetails> =
        ProviderCompatGuard.executeGuarded(
            providerId = providerId,
            providerName = name,
            ecosystem = "CLOUDSTREAM",
            language = language,
            iconUrl = iconUrl,
            timeoutMs = 36_000L
        ) {
            sandbox.execute(pluginId = pluginId, timeoutMs = 35_000L) {
                BackgroundThreadPriority.runWithElevatedPriority {
                    val loaded = try {
                        api.load(url)
                    } catch (_: NotImplementedError) {
                        throw UnsupportedOperationException("$name does not implement details lookup")
                    } ?: error("$name returned no details for $url")
                    CloudStreamMappers.mapLoadResponse(loaded, providerId, name, api.mainUrl)
                }
            }.getOrThrow()
        }

    override suspend fun getLinks(data: String): Result<ResolvedLinks> =
        getLinks(data = data, timeoutMs = 42_000L)

    override suspend fun getLinks(data: String, timeoutMs: Long): Result<ResolvedLinks> =
        getLinksStreaming(
            data = data,
            timeoutMs = timeoutMs,
            onStream = {},
            onSubtitle = {}
        )

    override suspend fun getLinksStreaming(
        data: String,
        timeoutMs: Long,
        onStream: (StreamSource) -> Unit,
        onSubtitle: (SubtitleTrack) -> Unit
    ): Result<ResolvedLinks> {
        val collectedStreams = Collections.synchronizedList(mutableListOf<StreamSource>())
        val collectedAudio = Collections.synchronizedList(mutableListOf<StreamSource>())
        val collectedSubtitles = Collections.synchronizedList(mutableListOf<SubtitleTrack>())
        val seenStreamKeys = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
        val seenSubKeys = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
        // Deduplicate strictly by url|extractorName (NEVER include companionAudioUrl, or silent + paired both emit!)
        val emittedStreamKeys = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
        val pendingVideoOnly = Collections.synchronizedList(mutableListOf<StreamSource>())
        val effectiveTimeoutMs = timeoutMs.coerceIn(30_000L, 65_000L)

        fun emitPaired(src: StreamSource) {
            if (SmartTubeAudioResolver.isAudioOnly(src)) return
            val key = "${src.url}|${src.extractorName}"
            if (emittedStreamKeys.add(key)) {
                onStream(src)
            }
        }

        val startMs = System.currentTimeMillis()
        var droppedCount = 0
        var blockedCount = 0
        var loadLinksReturned: Boolean? = null

        val result = ProviderCompatGuard.executeGuarded(
            providerId = providerId,
            providerName = name,
            ecosystem = "CLOUDSTREAM",
            language = language,
            iconUrl = iconUrl,
            timeoutMs = effectiveTimeoutMs + 2_000L
        ) {
            sandbox.execute(
                pluginId = pluginId,
                timeoutMs = effectiveTimeoutMs,
                maxRetries = 0
            ) {
                BackgroundThreadPriority.runWithElevatedPriority {
                    try {
                        loadLinksReturned = api.loadLinks(
                            data = data,
                            isCasting = false,
                            subtitleCallback = { sub ->
                                runCatching {
                                    val mapped = CloudStreamMappers.mapSubtitleFile(sub)
                                    val cleanUrl = mapped.url.trim().let { u ->
                                        if (u.startsWith("//")) "https:$u" else u
                                    }
                                    if (cleanUrl.isNotBlank() && seenSubKeys.add("$cleanUrl|${mapped.language}")) {
                                        val safeHeaders = KestrelHeaderSanitizer.sanitizeMap(mapped.headers)
                                        val normalized = mapped.copy(url = cleanUrl, headers = safeHeaders)
                                        collectedSubtitles.add(normalized)
                                        onSubtitle(normalized)
                                    }
                                }.onFailure { err ->
                                    android.util.Log.w("CloudStreamAdapter", "Dropped malformed subtitle from $name: ${err.message}")
                                    KestrelCrashAndLogcatManager.logDiagnostic(
                                        component = "CS3Adapter",
                                        provider = name,
                                        operation = "subtitleCallback",
                                        status = "DROPPED",
                                        details = err.message.orEmpty(),
                                        error = err
                                    )
                                }
                            },
                            callback = { link ->
                                runCatching {
                                    val mapped = CloudStreamMappers.mapExtractorLink(link, providerId, name)
                                    if (mapped.url.isBlank()) {
                                        droppedCount++
                                        return@runCatching
                                    }
                                    if (com.kestrel.core.network.KizakuLiveProviderPatcher.applyToStream(
                                            mapped.url, name, mapped.extractorName, mapped.headers, mapped.referer
                                        ).blocked
                                    ) {
                                        blockedCount++
                                        KestrelCrashAndLogcatManager.logDiagnostic(
                                            component = "CS3Adapter",
                                            provider = name,
                                            operation = "loadLinks.callback",
                                            status = "BLOCKED_BY_PATCH",
                                            details = "extractor=${mapped.extractorName} url=${KestrelHeaderSanitizer.redactUrl(mapped.url)}"
                                        )
                                        return@runCatching
                                    }
                                    if (!seenStreamKeys.add("${mapped.url}|${mapped.extractorName}")) return@runCatching

                                    resolveVideoInterceptor(api, link)?.let { interceptor ->
                                        VideoInterceptorRegistry.register(mapped.id, mapped.url, interceptor)
                                    }
                                    collectedStreams.add(mapped)

                                    // Real-time SmartTube audio+video pairing:
                                    if (SmartTubeAudioResolver.isAudioOnly(mapped)) {
                                        val safeAudioHeaders = SmartTubeAudioResolver.prepareCompanionAudioHeaders(
                                            mapped.url, mapped.headers, mapped.referer
                                        )
                                        SmartTubeAudioResolver.registerCompanionHeaders(mapped.url, safeAudioHeaders)
                                        collectedAudio.add(mapped)
                                        // Flush any adaptive video streams waiting for audio!
                                        val waiting = synchronized(pendingVideoOnly) {
                                            pendingVideoOnly.toList().also { pendingVideoOnly.clear() }
                                        }
                                        val audioSnapshot = collectedAudio.toList()
                                        waiting.forEach { v ->
                                            val matchedAudio = SmartTubeAudioResolver.pickBestAudioForVideo(v, audioSnapshot)
                                            emitPaired(
                                                v.copy(
                                                    companionAudioUrl = matchedAudio.url,
                                                    audioTags = (v.audioTags + matchedAudio.audioTags + listOfNotNull(
                                                        matchedAudio.qualityLabel.takeIf { it.isNotBlank() }
                                                    )).distinct()
                                                )
                                            )
                                        }
                                        return@runCatching
                                    }

                                    // Shared single source of truth covering modern VP9/AV1/HDR video-only itags (605..701).
                                    if (SmartTubeAudioResolver.isVideoOnly(mapped) && mapped.companionAudioUrl.isNullOrBlank()) {
                                        val audioSnapshot = collectedAudio.toList()
                                        if (audioSnapshot.isNotEmpty()) {
                                            val matchedAudio = SmartTubeAudioResolver.pickBestAudioForVideo(mapped, audioSnapshot)
                                            emitPaired(
                                                mapped.copy(
                                                    companionAudioUrl = matchedAudio.url,
                                                    audioTags = (mapped.audioTags + matchedAudio.audioTags + listOfNotNull(
                                                        matchedAudio.qualityLabel.takeIf { it.isNotBlank() }
                                                    )).distinct()
                                                )
                                            )
                                        } else {
                                            // Hold back until audio arrives so silent video is never selected first!
                                            pendingVideoOnly.add(mapped)
                                        }
                                    } else {
                                        emitPaired(mapped)
                                    }
                                }.onFailure { err ->
                                    droppedCount++
                                    android.util.Log.w("CloudStreamAdapter", "Dropped malformed stream from $name: ${err.message}")
                                    KestrelCrashAndLogcatManager.logDiagnostic(
                                        component = "CS3Adapter",
                                        provider = name,
                                        operation = "loadLinks.callback",
                                        status = "DROPPED",
                                        details = err.message.orEmpty(),
                                        error = err
                                    )
                                }
                            }
                        )
                    } catch (_: NotImplementedError) {
                        throw UnsupportedOperationException("$name does not implement link extraction")
                    }
                    val pairedStreams = SmartTubeAudioResolver.attachCompanionAudio(collectedStreams.toList())
                    pairedStreams.forEach { emitPaired(it) }
                    KestrelCrashAndLogcatManager.logDiagnostic(
                        component = "CS3Adapter",
                        provider = name,
                        operation = "loadLinks",
                        status = if (pairedStreams.isNotEmpty()) "OK" else "NO_SERVERS",
                        details = "returned=$loadLinksReturned raw=${collectedStreams.size} emitted=${pairedStreams.size} audio=${collectedAudio.size} subs=${collectedSubtitles.size} dropped=$droppedCount blocked=$blockedCount ms=${System.currentTimeMillis() - startMs}"
                    )
                    ResolvedLinks(
                        streams = pairedStreams.sortedByDescending { it.qualityScore },
                        subtitles = collectedSubtitles.toList()
                    )
                }
            }.getOrThrow()
        }

        // Preserve any real-time streams already emitted before a late timeout or partial extractor error.
        return if (result.isFailure && collectedStreams.isNotEmpty()) {
            val pairedStreams = SmartTubeAudioResolver.attachCompanionAudio(collectedStreams.toList())
            pairedStreams.forEach { emitPaired(it) }
            KestrelCrashAndLogcatManager.logDiagnostic(
                component = "CS3Adapter",
                provider = name,
                operation = "loadLinks",
                status = "PARTIAL_OK",
                details = "emitted=${pairedStreams.size} audio=${collectedAudio.size} dropped=$droppedCount blocked=$blockedCount ms=${System.currentTimeMillis() - startMs} err=${result.exceptionOrNull()?.message.orEmpty()}",
                error = result.exceptionOrNull()
            )
            Result.success(
                ResolvedLinks(
                    streams = pairedStreams.sortedByDescending { it.qualityScore },
                    subtitles = collectedSubtitles.toList()
                )
            )
        } else {
            if (result.isFailure) {
                KestrelCrashAndLogcatManager.logDiagnostic(
                    component = "CS3Adapter",
                    provider = name,
                    operation = "loadLinks",
                    status = "FAILED",
                    details = "raw=${collectedStreams.size} dropped=$droppedCount blocked=$blockedCount ms=${System.currentTimeMillis() - startMs}",
                    error = result.exceptionOrNull()
                )
            }
            result
        }
    }
}
