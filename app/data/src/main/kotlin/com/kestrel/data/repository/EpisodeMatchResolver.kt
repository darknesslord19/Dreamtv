// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.data.repository

import com.kestrel.domain.model.Episode
import com.kestrel.domain.model.MediaSummary
import java.util.Locale

/**
 * Prevents sequel/arc mismatches such as "Bleach: Thousand-Year Blood War — The Calamity"
 * falling back to original "Bleach (2004)" episodes 1–7 when providers omit season numbers
 * or return the base franchise first in search results.
 */
object EpisodeMatchResolver {

    private val NOISE_TOKENS = setOf(
        "the", "of", "and", "a", "an", "in", "on", "to", "for", "part", "cour",
        "season", "tv", "anime", "sub", "subbed", "dub", "dubbed", "eng", "english",
        "hindi", "dual", "multi", "audio", "hd", "fhd", "4k", "1080p", "720p", "uncut"
    )

    private val SEQUEL_ARC_MARKERS = listOf(
        "calamity", "conflict", "separation", "blood war", "tybw", "sennen", "kessen",
        "shippuden", "brotherhood", "z", "gt", "super", "kai", "final season", "re:"
    )

    fun pickBestSeriesMatch(
        candidates: List<MediaSummary>,
        targetTitle: String,
        targetYear: Int?,
        targetSeason: Int?
    ): MediaSummary? {
        if (candidates.isEmpty()) return null

        val targetNorm = normalize(targetTitle)
        val targetTokens = meaningfulTokens(targetTitle)
        val targetArcMarkers = SEQUEL_ARC_MARKERS.filter { it in targetNorm }

        val scored = candidates.mapNotNull { cand ->
            val candNorm = normalize(cand.title)
            val candTokens = meaningfulTokens(cand.title)
            if (candTokens.isEmpty()) return@mapNotNull null

            val overlap = targetTokens.intersect(candTokens).size
            if (overlap == 0) return@mapNotNull null

            var score = overlap * 25.0
            val precision = overlap.toDouble() / candTokens.size
            val recall = overlap.toDouble() / targetTokens.size
            score += (precision * 30.0) + (recall * 35.0)

            // Exact normalized match wins decisively.
            if (candNorm == targetNorm) score += 80.0

            // CRITICAL FIX: Reject/heavily penalize base franchise (e.g. "Bleach") when
            // searching for a named arc/sequel (e.g. "Bleach: The Calamity").
            if (targetArcMarkers.isNotEmpty()) {
                val matchedMarkers = targetArcMarkers.count { it in candNorm }
                if (matchedMarkers == 0) {
                    score -= 120.0
                } else {
                    score += matchedMarkers * 45.0
                }
            } else {
                // Conversely, don't return a sequel when searching for the base title.
                val extraMarkers = SEQUEL_ARC_MARKERS.count { it in candNorm && it !in targetNorm }
                score -= extraMarkers * 60.0
            }

            // Year mismatch penalty prevents 2004 Bleach matching 2026 Bleach: The Calamity.
            if (targetYear != null && cand.year != null) {
                val diff = kotlin.math.abs(targetYear - cand.year!!)
                score += when {
                    diff == 0 -> 40.0
                    diff == 1 -> 15.0
                    diff >= 3 -> -90.0
                    else -> -25.0
                }
            }

            // Season number bonus if candidate title explicitly mentions it.
            if (targetSeason != null && targetSeason > 1) {
                if (Regex("\\b(season\\s*$targetSeason|s0?$targetSeason|part\\s*$targetSeason)\\b").containsMatchIn(candNorm)) {
                    score += 35.0
                }
            }

            cand to score
        }

        val best = scored.maxByOrNull { it.second } ?: return null
        return if (best.second >= 20.0) best.first else null
    }

    fun pickExactEpisode(
        episodes: List<Episode>,
        targetSeason: Int?,
        targetEpisode: Int?,
        expectedSeriesTitle: String,
        matchedSeriesTitle: String,
        allowAbsoluteFallback: Boolean = false
    ): Episode? {
        if (episodes.isEmpty()) return null
        if (targetEpisode == null) return episodes.firstOrNull()

        val wantSeason = targetSeason ?: 1

        // 1. Strict season + episode match
        episodes.firstOrNull { ep ->
            ep.season == wantSeason && ep.episodeNumber == targetEpisode
        }?.let { return it }

        // 2. Single-season / dedicated arc entry (e.g. provider lists "Bleach: The Calamity" separately)
        val distinctSeasons = episodes.mapNotNull { it.season }.distinct()
        val matchedIsSameArc = hasSameArcTokens(expectedSeriesTitle, matchedSeriesTitle)
        if ((distinctSeasons.isEmpty() || (distinctSeasons.size == 1 && distinctSeasons.first() == 1)) && matchedIsSameArc) {
            episodes.firstOrNull { ep -> ep.episodeNumber == targetEpisode }?.let { return it }
        }

        // 3. Episode name tag match (e.g., "TYBW E05" / "Part 4 - Episode 5")
        episodes.firstOrNull { ep ->
            val n = ep.name.lowercase(Locale.US)
            Regex("\\b(?:ep?|episode)\\s*0?$targetEpisode\\b").containsMatchIn(n) &&
                (wantSeason == 1 || "s$wantSeason" in n || "season $wantSeason" in n)
        }?.let { return it }

        // 4. NEVER fall back to original Season 1 ep 1..7 when target is Season > 1 or a different arc!
        if (!allowAbsoluteFallback && (wantSeason > 1 || !matchedIsSameArc)) {
            return null
        }

        return episodes.firstOrNull { ep -> ep.episodeNumber == targetEpisode }
    }

    private fun hasSameArcTokens(expected: String, matched: String): Boolean {
        val eNorm = normalize(expected)
        val mNorm = normalize(matched)
        val eMarkers = SEQUEL_ARC_MARKERS.filter { it in eNorm }
        if (eMarkers.isEmpty()) return true
        return eMarkers.any { it in mNorm }
    }

    private fun meaningfulTokens(raw: String): Set<String> =
        normalize(raw)
            .split(' ')
            .filter { it.length >= 2 && it !in NOISE_TOKENS }
            .toSet()

    private fun normalize(raw: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9:]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
