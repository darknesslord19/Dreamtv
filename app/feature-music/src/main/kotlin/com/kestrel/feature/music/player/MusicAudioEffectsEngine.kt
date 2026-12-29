// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.music.player

import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

enum class EqualizerPreset(val label: String, val gainsDb: List<Float>) {
    FLAT("Flat", listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
    BASS_BOOST("Bass boost", listOf(5.5f, 4.5f, 3f, 1.5f, 0f, 0f, 0f, 0f, 0.5f, 1f)),
    TREBLE_BOOST("Treble boost", listOf(0f, 0f, 0f, 0f, 0.5f, 1.5f, 3f, 4.5f, 5f, 5.5f)),
    VOCAL("Vocal", listOf(-1f, -0.5f, 0f, 2f, 3.5f, 3.5f, 2f, 0.5f, 0f, -0.5f)),
    ROCK("Rock", listOf(4f, 3f, 1.5f, 0f, -1f, -0.5f, 1.5f, 3f, 3.5f, 4f)),
    POP("Pop", listOf(-1f, 1.5f, 3f, 3.5f, 2f, 0f, -0.5f, -0.5f, 1.5f, 2f)),
    JAZZ("Jazz", listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 2f, 3f)),
    CLASSICAL("Classical", listOf(3.5f, 2.5f, 1.5f, 0f, 0f, 0f, -1f, -1f, 1.5f, 2.5f)),
    ELECTRONIC("Electronic", listOf(4.5f, 3.5f, 1f, 0f, -1.5f, 1f, 2f, 3f, 4f, 4.5f)),
    ACOUSTIC("Acoustic", listOf(3f, 2f, 1f, 0.5f, 1.5f, 1.5f, 2.5f, 2f, 1.5f, 1f))
}

data class EqualizerState(
    val enabled: Boolean = false,
    val bypassingForCompare: Boolean = false,
    val modeBands: Int = 10,
    val parametricRequested: Boolean = false,
    val activePresetName: String = "Flat",
    val frequenciesHz: List<Int> = listOf(31, 63, 125, 250, 500, 1000, 2000, 4000, 8000, 16000),
    val bandGainsDb: List<Float> = List(10) { 0f },
    val preampDb: Float = 0f,
    val bassDb: Float = 0f,
    val trebleDb: Float = 0f,
    val balance: Float = 0f,
    val automaticHeadroom: Boolean = true,
    val peakLimiterEnabled: Boolean = true,
    val compressorEnabled: Boolean = false,
    val compressorThresholdDb: Float = -18f,
    val compressorRatio: Float = 3.0f,
    val perOutputOnlySpeaker: Boolean = false,
    val outputDeviceLabel: String = "Phone speaker",
    // Honest runtime capabilities from Android AudioFX
    val hardwareAttached: Boolean = false,
    val hardwareBandCount: Int = 0,
    val dynamicsSupported: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P,
    val parametricSupported: Boolean = false
)

/**
 * Real Android AudioFX processor attached to ExoPlayer's `audioSessionId`.
 * Uses `DynamicsProcessing` (API 28+) for real 10-band EQ, limiter, headroom, and
 * compressor where supported, falling back to `Equalizer` + `BassBoost` + `LoudnessEnhancer`.
 * Reports unsupported hardware controls honestly instead of faking sliders.
 */
@Singleton
class MusicAudioEffectsEngine @Inject constructor() {
    private val _state = MutableStateFlow(EqualizerState())
    val state: StateFlow<EqualizerState> = _state.asStateFlow()

    private var eq: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null
    private var dynamics: DynamicsProcessing? = null
    private var attachedSessionId: Int = 0

    fun attachToSession(audioSessionId: Int, outputLabel: String = "Phone speaker") {
        if (audioSessionId <= 0 || audioSessionId == attachedSessionId) return
        releaseEffects()
        attachedSessionId = audioSessionId

        var attachedBands = 0
        var hasDynamics = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    /* channelCount = */ 2,
                    /* preEqInUse = */ false, 0,
                    /* mbcInUse = */ true, 1,
                    /* postEqInUse = */ true, 10,
                    /* limiterInUse = */ true
                ).build()
                dynamics = DynamicsProcessing(0, audioSessionId, cfg)
                hasDynamics = true
                attachedBands = 10
            }
        }
        runCatching {
            eq = Equalizer(0, audioSessionId).also {
                if (attachedBands == 0) attachedBands = it.numberOfBands.toInt()
            }
        }
        runCatching { bassBoost = BassBoost(0, audioSessionId) }
        runCatching { loudness = LoudnessEnhancer(audioSessionId) }

        _state.update {
            it.copy(
                outputDeviceLabel = outputLabel,
                hardwareAttached = hasDynamics || eq != null,
                hardwareBandCount = attachedBands,
                dynamicsSupported = hasDynamics,
                parametricSupported = false
            )
        }
        applyCurrentState()
    }

    fun updateState(transform: (EqualizerState) -> EqualizerState) {
        _state.update(transform)
        applyCurrentState()
    }

    fun applyPreset(preset: EqualizerPreset) {
        updateState { cur ->
            val resized = resampleGains(preset.gainsDb, cur.bandGainsDb.size)
            cur.copy(activePresetName = preset.label, bandGainsDb = resized)
        }
    }

    fun setBandGain(index: Int, gainDb: Float) {
        updateState { cur ->
            val mutable = cur.bandGainsDb.toMutableList()
            if (index in mutable.indices) {
                mutable[index] = gainDb.coerceIn(-12f, 12f)
            }
            cur.copy(activePresetName = "Custom", bandGainsDb = mutable)
        }
    }

    fun setBypassCompare(bypassing: Boolean) {
        _state.update { it.copy(bypassingForCompare = bypassing) }
        applyCurrentState()
    }

    fun releaseEffects() {
        runCatching { dynamics?.release() }
        runCatching { eq?.release() }
        runCatching { bassBoost?.release() }
        runCatching { loudness?.release() }
        dynamics = null
        eq = null
        bassBoost = null
        loudness = null
        attachedSessionId = 0
        _state.update { it.copy(hardwareAttached = false, hardwareBandCount = 0) }
    }

    private fun applyCurrentState() {
        val s = _state.value
        val active = s.enabled && !s.bypassingForCompare
        val maxPositive = (s.bandGainsDb.maxOrNull() ?: 0f).coerceAtLeast(0f)
        val effectiveInputGainDb = s.preampDb + if (s.automaticHeadroom && maxPositive > 0f) -maxPositive * 0.65f else 0f

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamics?.let { dp ->
                runCatching {
                    dp.enabled = active
                    dp.setInputGainAllChannelsTo(effectiveInputGainDb.coerceIn(-18f, 12f))
                    val postEq = DynamicsProcessing.Eq(true, true, 10)
                    val freqs = listOf(31f, 63f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
                    val tenGains = resampleGains(s.bandGainsDb, 10)
                    for (i in 0 until 10) {
                        val extraBass = if (i <= 1) s.bassDb * 0.6f else 0f
                        val extraTreble = if (i >= 8) s.trebleDb * 0.6f else 0f
                        postEq.setBand(
                            i,
                            DynamicsProcessing.EqBand(true, freqs[i], (tenGains[i] + extraBass + extraTreble).coerceIn(-15f, 15f))
                        )
                    }
                    dp.setPostEqAllChannelsTo(postEq)

                    val limiter = DynamicsProcessing.Limiter(
                        true,
                        s.peakLimiterEnabled,
                        0,
                        1f,
                        60f,
                        10f,
                        -0.5f,
                        0f
                    )
                    dp.setLimiterAllChannelsTo(limiter)

                    val mbc = DynamicsProcessing.Mbc(true, s.compressorEnabled, 1)
                    val band = DynamicsProcessing.MbcBand(
                        s.compressorEnabled,
                        20000f,
                        10f,
                        100f,
                        s.compressorRatio.coerceIn(1f, 12f),
                        s.compressorThresholdDb.coerceIn(-40f, 0f),
                        4f,
                        -80f,
                        1f,
                        0f,
                        0f
                    )
                    mbc.setBand(0, band)
                    dp.setMbcAllChannelsTo(mbc)
                }
            }
        }

        eq?.let { hardwareEq ->
            runCatching {
                hardwareEq.enabled = active && dynamics == null
                if (dynamics == null) {
                    val bands = hardwareEq.numberOfBands.toInt()
                    val range = hardwareEq.bandLevelRange
                    val minMb = range[0].toInt()
                    val maxMb = range[1].toInt()
                    val gains = resampleGains(s.bandGainsDb, bands)
                    for (b in 0 until bands) {
                        val mb = (gains[b] * 100f).roundToInt().coerceIn(minMb, maxMb)
                        hardwareEq.setBandLevel(b.toShort(), mb.toShort())
                    }
                }
            }
        }

        bassBoost?.let { bb ->
            runCatching {
                bb.enabled = active && s.bassDb > 0f && dynamics == null
                if (bb.strengthSupported) {
                    bb.setStrength(((s.bassDb / 12f) * 1000f).roundToInt().coerceIn(0, 1000).toShort())
                }
            }
        }

        loudness?.let { le ->
            runCatching {
                val mb = (effectiveInputGainDb * 100f).roundToInt().coerceIn(0, 1500)
                le.enabled = active && mb > 0 && dynamics == null
                le.setTargetGain(mb)
            }
        }
    }

    private fun resampleGains(source: List<Float>, targetSize: Int): List<Float> {
        if (source.isEmpty() || targetSize <= 0) return List(targetSize.coerceAtLeast(0)) { 0f }
        if (source.size == targetSize) return source
        return List(targetSize) { idx ->
            val pos = idx.toFloat() / (targetSize - 1).coerceAtLeast(1) * (source.size - 1)
            val lo = pos.toInt().coerceIn(0, source.lastIndex)
            val hi = (lo + 1).coerceIn(0, source.lastIndex)
            val t = pos - lo
            source[lo] * (1f - t) + source[hi] * t
        }
    }
}
