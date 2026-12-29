// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kestrel.core.designsystem.KizakuIllustrationKind
import com.kestrel.core.designsystem.WithoutPlatformOverscroll
import com.kestrel.core.designsystem.kestrelNavClearance
import com.kestrel.core.preferences.MusicEqualizerPrefsStore
import com.kestrel.core.preferences.StudioEqualizerPrefs
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class MusicEqualizerState(
    val enabled: Boolean = true,
    val mode: String = "simple", // "simple" | "advanced"
    val mids: Int = 2,
    val treble: Int = 8,
    val bass: Int = 2,
    val bandsDb: List<Float> = listOf(11.4f, 10.4f, 10.7f, 11.3f, 11.5f, 11.5f, 9.2f, 8.8f, 9.6f, 10.1f),
    val activePreset: String = "Signature",
    val autoEqProfile: String? = null,
    val progenitorReverbEnabled: Boolean = false,
    val reverbMix: Float = 0.25f,
    val spatial8dEnabled: Boolean = false,
    val spatial8dSpeed: Float = 0.45f,
    val spatial8dDepth: Float = 0.72f,
    val stereoWidenerEnabled: Boolean = false,
    val stereoWidenerAmount: Float = 0.4f
)

private val BAND_LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

private val ECHO_PRESETS = mapOf(
    "Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
    "Signature" to listOf(3.2f, 2.6f, 1.5f, 0.5f, 0.8f, 1.8f, 2.4f, 3.0f, 3.5f, 3.8f),
    "Acoustic" to listOf(2.5f, 2.0f, 1.5f, 1.0f, 1.8f, 2.2f, 2.5f, 2.0f, 1.8f, 1.2f),
    "Bass Boost" to listOf(7.8f, 6.4f, 4.8f, 2.2f, 0.6f, 0f, 0f, 0.5f, 0.8f, 1.0f),
    "Pure Clarity" to listOf(-1f, -0.5f, 0f, 1.2f, 2.4f, 3.8f, 4.8f, 5.2f, 4.4f, 3.6f),
    "Soft Bass" to listOf(4.2f, 3.4f, 2.1f, 0.8f, 0f, 0.4f, 0.8f, 1.0f, 0.9f, 0.5f),
    "Electronic" to listOf(5.8f, 4.4f, 2.0f, 0f, -1.2f, 1.4f, 2.8f, 4.6f, 5.4f, 4.8f),
    "Rock" to listOf(4.6f, 3.4f, 1.8f, 0.4f, -0.8f, 1.0f, 2.6f, 3.8f, 4.2f, 3.5f),
    "Pop" to listOf(1.2f, 2.4f, 3.2f, 2.0f, 0.8f, 1.4f, 2.6f, 3.2f, 2.2f, 1.4f),
    "Jazz" to listOf(2.6f, 1.8f, 0.8f, 1.4f, 2.2f, 2.0f, 1.4f, 2.2f, 2.8f, 2.4f),
    "Voice" to listOf(-2.5f, -1.2f, 0.6f, 3.2f, 4.8f, 5.2f, 4.0f, 2.2f, 0.5f, -0.8f)
)

private val DOLBY_PRESETS = mapOf(
    "Dolby Open" to listOf(2.8f, 2.0f, 1.4f, 1.8f, 2.5f, 3.2f, 4.0f, 4.8f, 5.4f, 5.0f),
    "Dolby Rich" to listOf(6.2f, 5.0f, 3.4f, 2.0f, 1.4f, 2.4f, 3.2f, 3.6f, 2.8f, 2.2f),
    "Dolby Focused" to listOf(0.8f, 1.2f, 1.8f, 3.4f, 4.2f, 4.6f, 3.6f, 2.2f, 1.4f, 0.8f)
)

private val DIRAC_PRESETS = mapOf(
    "Dirac Music" to listOf(3.0f, 2.4f, 1.2f, 0.6f, 1.2f, 2.0f, 2.6f, 3.0f, 3.2f, 2.8f),
    "Dirac Movie" to listOf(6.8f, 5.2f, 3.0f, 1.8f, 2.4f, 3.2f, 3.0f, 2.4f, 2.0f, 1.5f),
    "Dirac Game" to listOf(5.0f, 3.8f, 1.8f, 1.0f, 2.2f, 3.8f, 5.0f, 5.4f, 4.2f, 3.0f)
)

private val AUTO_EQ_HEADPHONES = listOf(
    "Sony WH-1000XM5" to listOf(-3.2f, -2.1f, -0.5f, 1.4f, 2.2f, 3.0f, 2.4f, 3.6f, 2.8f, 1.8f),
    "Apple AirPods Pro 2" to listOf(1.2f, 0.8f, 0.4f, -0.4f, 0.8f, 1.8f, 2.2f, 1.4f, 1.8f, 2.4f),
    "Samsung Galaxy Buds2 Pro" to listOf(-1.2f, -0.6f, 0.4f, 1.6f, 1.2f, -0.8f, -1.6f, 1.2f, 2.0f, 1.2f),
    "Sennheiser HD 600" to listOf(4.2f, 2.8f, 1.2f, 0.2f, -0.4f, -0.2f, 0.4f, 1.2f, 1.8f, 2.4f),
    "Moondrop Blessing 3" to listOf(2.4f, 1.8f, 0.8f, 0f, -0.4f, 0.4f, 0.8f, -0.6f, 1.2f, 1.8f)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MusicEqualizerSettingsPage(
    state: MusicEqualizerState,
    onStateChange: (MusicEqualizerState) -> Unit,
    onBack: () -> Unit
) {
    val palette = rememberKizakuMintSurfaceColors()
    val navClearance = kestrelNavClearance()
    var showAutoEqModal by remember { mutableStateOf(false) }

    BackHandler { onBack() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvas)
            .statusBarsPadding()
    ) {
        WithoutPlatformOverscroll {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = navClearance + 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    ModernSettingsTopBar(
                        title = "Müzik Ekolayzeri",
                        onBack = onBack,
                        isLight = palette.isLight
                    )
                }

                // Sage/Mint Illustrated Hero Card + Master EQ Switch
                item {
                    KizakuIllustratedHeroBanner(
                        title = "Studio Audio DSP",
                        subtitle = if (state.enabled) {
                            "${state.activePreset} • 10-Band EQ & 8D Spatial active"
                        } else {
                            "Bypassed — toggle on for EQ & spatial effects"
                        },
                        kind = KizakuIllustrationKind.EQUALIZER_BARS,
                        palette = palette,
                        badgeText = if (state.enabled) "ACTIVE" else "BYPASS",
                        trailing = {
                            Switch(
                                checked = state.enabled,
                                onCheckedChange = { onStateChange(state.copy(enabled = it)) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = palette.onAccent,
                                    checkedTrackColor = palette.accent,
                                    uncheckedThumbColor = palette.inkSecondary,
                                    uncheckedTrackColor = palette.cardStrong,
                                    uncheckedBorderColor = palette.divider
                                )
                            )
                        }
                    )
                }

                // 2-Column Illustrated Quick Actions
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        KizakuIllustratedActionTile(
                            title = "AutoEq Profiles",
                            subtitle = state.autoEqProfile ?: "Match headphone curve",
                            kind = KizakuIllustrationKind.PLAYER_ART,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = { showAutoEqModal = true }
                        )
                        KizakuIllustratedActionTile(
                            title = "Signal Path",
                            subtitle = "32-bit float • 10-Band",
                            kind = KizakuIllustrationKind.PLAYBACK_WAVEFORM,
                            palette = palette,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                val nextMode = if (state.mode == "simple") "advanced" else "simple"
                                onStateChange(state.copy(mode = nextMode))
                            }
                        )
                    }
                }

                // Simple / Advanced Segmented Control
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.card)
                            .border(1.dp, palette.divider, RoundedCornerShape(18.dp))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("simple" to "Simple Dial", "advanced" to "10-Band Faders").forEach { (id, label) ->
                            val selected = state.mode == id
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) palette.accent else Color.Transparent)
                                    .clickable { onStateChange(state.copy(mode = id)) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    label,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) palette.onAccent else palette.inkPrimary
                                )
                            }
                        }
                    }
                }

                // Interactive EQ Controls
                if (state.mode == "simple") {
                    item {
                        PolarThreeAxisDialCard(
                            mids = state.mids,
                            treble = state.treble,
                            bass = state.bass,
                            palette = palette,
                            onUpdate = { m, t, b ->
                                val newBands = listOf(
                                    b.toFloat(), b * 0.9f, b * 0.65f,
                                    m * 0.6f, m.toFloat(), m * 0.85f, m * 0.55f,
                                    t * 0.7f, t * 0.9f, t.toFloat()
                                ).map { it.coerceIn(-12f, 12f) }
                                onStateChange(
                                    state.copy(
                                        mids = m,
                                        treble = t,
                                        bass = b,
                                        bandsDb = newBands,
                                        activePreset = "Custom"
                                    )
                                )
                            }
                        )
                    }
                } else {
                    item {
                        KizakuMintGroupCard(palette = palette) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    itemsIndexed(state.bandsDb) { idx, gainDb ->
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            modifier = Modifier.width(46.dp)
                                        ) {
                                            Text(
                                                String.format("%.1f", gainDb),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = palette.accent
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            VerticalBandFader(
                                                value = gainDb,
                                                palette = palette,
                                                onValueChange = { updatedDb ->
                                                    val updated = state.bandsDb.toMutableList()
                                                    updated[idx] = updatedDb
                                                    onStateChange(state.copy(bandsDb = updated, activePreset = "Custom"))
                                                }
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                BAND_LABELS.getOrElse(idx) { "" },
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = palette.inkSecondary
                                            )
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(palette.cardStrong)
                                        .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                                        .clickable {
                                            onStateChange(
                                                state.copy(
                                                    mids = 0,
                                                    treble = 0,
                                                    bass = 0,
                                                    bandsDb = List(10) { 0f },
                                                    activePreset = "Flat",
                                                    autoEqProfile = null
                                                )
                                            )
                                        }
                                        .padding(horizontal = 18.dp, vertical = 9.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Outlined.RestartAlt, null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                        Text("Reset Flat", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.inkPrimary)
                                    }
                                }
                            }
                        }
                    }
                }

                // Echo Signature Presets
                item { KizakuMintSectionHeader("Echo Signature Presets", palette) }
                item {
                    KizakuMintGroupCard(palette = palette) {
                        FlowRow(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ECHO_PRESETS.forEach { (presetName, curve) ->
                                KizakuMintChoicePill(
                                    label = presetName,
                                    selected = state.activePreset == presetName,
                                    palette = palette,
                                    onClick = { onStateChange(state.copy(activePreset = presetName, bandsDb = curve)) }
                                )
                            }
                        }
                    }
                }

                // Dolby Atmos & Dirac Audio Presets
                item { KizakuMintSectionHeader("Dolby Atmos & Dirac Audio", palette) }
                item {
                    KizakuMintGroupCard(palette = palette) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Dolby Atmos", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.inkSecondary)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DOLBY_PRESETS.forEach { (presetName, curve) ->
                                    KizakuMintChoicePill(
                                        label = presetName,
                                        selected = state.activePreset == presetName,
                                        palette = palette,
                                        onClick = { onStateChange(state.copy(activePreset = presetName, bandsDb = curve)) }
                                    )
                                }
                            }
                            KizakuMintDivider(palette)
                            Text("Dirac Audio", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.inkSecondary)
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                DIRAC_PRESETS.forEach { (presetName, curve) ->
                                    KizakuMintChoicePill(
                                        label = presetName,
                                        selected = state.activePreset == presetName,
                                        palette = palette,
                                        onClick = { onStateChange(state.copy(activePreset = presetName, bandsDb = curve)) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Signal Path Summary Card
                item { KizakuMintSectionHeader("DSP Routing & Spatial Effects", palette) }
                item {
                    KizakuMintGroupCard(palette = palette) {
                        KizakuMintCardHeaderWithArt(
                            title = "Audio Signal Path",
                            subtitle = "Media3 32-bit float -> 10-Band EQ -> 8D Spatial Pan -> Stereo Widener -> DAC",
                            kind = KizakuIllustrationKind.DEVICES_WIREFRAME,
                            palette = palette
                        )
                        KizakuMintDivider(palette)

                        // Progenitor Studio Reverb
                        KizakuMintSwitchRow(
                            title = "Progenitor Studio Reverb",
                            subtitle = "Realistic studio spatial acoustics & depth",
                            checked = state.progenitorReverbEnabled,
                            illustrationKind = KizakuIllustrationKind.GLASS_MOTION,
                            palette = palette,
                            onCheckedChange = { onStateChange(state.copy(progenitorReverbEnabled = it)) }
                        )
                        if (state.progenitorReverbEnabled) {
                            Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                                KizakuMintSliderRow(
                                    title = "Reverb Mix",
                                    valueLabel = "${(state.reverbMix * 100).roundToInt()}%",
                                    value = state.reverbMix,
                                    palette = palette,
                                    onValueChange = { onStateChange(state.copy(reverbMix = it)) }
                                )
                            }
                        }
                        KizakuMintDivider(palette)

                        // Spatial 8D Orbit
                        KizakuMintSwitchRow(
                            title = "Spatial 8D Orbit",
                            subtitle = "Continuous 360-degree binaural audio orbital pan",
                            checked = state.spatial8dEnabled,
                            illustrationKind = KizakuIllustrationKind.CHROMA_WAVE,
                            palette = palette,
                            onCheckedChange = { onStateChange(state.copy(spatial8dEnabled = it)) }
                        )
                        if (state.spatial8dEnabled) {
                            Column(
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                KizakuMintSliderRow(
                                    title = "Orbit Speed",
                                    valueLabel = "${(state.spatial8dSpeed * 100).roundToInt()}%",
                                    value = state.spatial8dSpeed,
                                    palette = palette,
                                    onValueChange = { onStateChange(state.copy(spatial8dSpeed = it)) }
                                )
                                KizakuMintSliderRow(
                                    title = "Orbit Depth",
                                    valueLabel = "${(state.spatial8dDepth * 100).roundToInt()}%",
                                    value = state.spatial8dDepth,
                                    palette = palette,
                                    onValueChange = { onStateChange(state.copy(spatial8dDepth = it)) }
                                )
                            }
                        }
                        KizakuMintDivider(palette)

                        // Stereo Widener
                        KizakuMintSwitchRow(
                            title = "Stereo Widener",
                            subtitle = "Expand soundstage perception for headphones",
                            checked = state.stereoWidenerEnabled,
                            illustrationKind = KizakuIllustrationKind.LYRICS_LINES,
                            palette = palette,
                            onCheckedChange = { onStateChange(state.copy(stereoWidenerEnabled = it)) }
                        )
                        if (state.stereoWidenerEnabled) {
                            Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
                                KizakuMintSliderRow(
                                    title = "Width Amount",
                                    valueLabel = "${(state.stereoWidenerAmount * 100).roundToInt()}%",
                                    value = state.stereoWidenerAmount,
                                    palette = palette,
                                    onValueChange = { onStateChange(state.copy(stereoWidenerAmount = it)) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAutoEqModal) {
        Dialog(onDismissRequest = { showAutoEqModal = false }) {
            KizakuMintGroupCard(palette = palette) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "AutoEq Headphone Profiles",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.inkPrimary
                    )
                    Text(
                        "Apply a target frequency curve tuned for your headphones.",
                        fontSize = 12.sp,
                        color = palette.inkSecondary
                    )
                    AUTO_EQ_HEADPHONES.forEach { (hpName, curve) ->
                        val selected = state.autoEqProfile == hpName
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) palette.accent else palette.cardStrong)
                                .border(
                                    1.dp,
                                    if (selected) palette.accent else palette.divider,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    onStateChange(
                                        state.copy(
                                            autoEqProfile = hpName,
                                            bandsDb = curve,
                                            activePreset = "AutoEq"
                                        )
                                    )
                                    showAutoEqModal = false
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Text(
                                hpName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (selected) palette.onAccent else palette.inkPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PolarThreeAxisDialCard(
    mids: Int,
    treble: Int,
    bass: Int,
    palette: KizakuMintSurfaceColors,
    onUpdate: (Int, Int, Int) -> Unit
) {
    KizakuMintGroupCard(palette = palette) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Drag toward Mids, Treble, or Bass",
                fontSize = 12.sp,
                color = palette.inkSecondary
            )
            Box(
                modifier = Modifier
                    .size(236.dp)
                    .pointerInput(mids, treble, bass) {
                        detectDragGestures { change, _ ->
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val dx = change.position.x - cx
                            val dy = change.position.y - cy
                            val maxR = size.width * 0.42f
                            val distRatio = (sqrt(dx * dx + dy * dy) / maxR).coerceIn(0f, 1f)
                            val value = ((distRatio * 24f) - 12f).roundToInt().coerceIn(-12, 12)
                            when {
                                dy < -15f && abs(dx) < maxR * 0.55f -> onUpdate(value, treble, bass)
                                dx < 0f && dy > -15f -> onUpdate(mids, value, bass)
                                else -> onUpdate(mids, treble, value)
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension * 0.40f
                    drawCircle(color = palette.divider, radius = radius, center = center, style = Stroke(2.5f))
                    drawCircle(color = palette.accent.copy(alpha = 0.25f), radius = radius * 0.55f, center = center, style = Stroke(1.8f))

                    val angles = listOf(-PI / 2.0, 5.0 * PI / 6.0, PI / 6.0)
                    val values = listOf(mids, treble, bass)
                    val points = angles.mapIndexed { i, ang ->
                        val frac = ((values[i] + 12f) / 24f).coerceIn(0.15f, 1f)
                        Offset(
                            x = center.x + (cos(ang) * radius * frac).toFloat(),
                            y = center.y + (sin(ang) * radius * frac).toFloat()
                        )
                    }
                    val poly = Path().apply {
                        moveTo(points[0].x, points[0].y)
                        lineTo(points[1].x, points[1].y)
                        lineTo(points[2].x, points[2].y)
                        close()
                    }
                    drawPath(poly, color = palette.accent.copy(alpha = 0.20f))
                    drawPath(poly, color = palette.accent, style = Stroke(3.5f))
                    points.forEach { pt ->
                        drawCircle(color = palette.accent, radius = 14f, center = pt)
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                KizakuMintChoicePill("Mids ${if (mids >= 0) "+$mids" else mids}", selected = false, palette = palette) {}
                KizakuMintChoicePill("Treble ${if (treble >= 0) "+$treble" else treble}", selected = false, palette = palette) {}
                KizakuMintChoicePill("Bass ${if (bass >= 0) "+$bass" else bass}", selected = false, palette = palette) {}
            }
        }
    }
}

@Composable
private fun VerticalBandFader(
    value: Float,
    palette: KizakuMintSurfaceColors,
    onValueChange: (Float) -> Unit
) {
    val fraction = ((value + 12f) / 24f).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .width(34.dp)
            .height(170.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.cardStrong)
            .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    val nextFrac = (1f - (change.position.y / size.height)).coerceIn(0f, 1f)
                    onValueChange(((nextFrac * 24f) - 12f).coerceIn(-12f, 12f))
                }
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height((170f * fraction).dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.accent)
        )
    }
}

@Composable
fun StudioEqualizerHostPage(
    onBack: () -> Unit
) {
    val prefs by MusicEqualizerPrefsStore.state.collectAsStateWithLifecycle()
    val uiState = remember(prefs) {
        MusicEqualizerState(
            enabled = prefs.enabled,
            mode = prefs.mode,
            mids = prefs.mids,
            treble = prefs.treble,
            bass = prefs.bass,
            bandsDb = prefs.bandsDb,
            activePreset = prefs.activePreset,
            autoEqProfile = prefs.autoEqProfile,
            progenitorReverbEnabled = prefs.progenitorReverbEnabled,
            reverbMix = prefs.reverbMix,
            spatial8dEnabled = prefs.spatial8dEnabled,
            spatial8dSpeed = prefs.spatial8dSpeed,
            spatial8dDepth = prefs.spatial8dDepth,
            stereoWidenerEnabled = prefs.stereoWidenerEnabled,
            stereoWidenerAmount = prefs.stereoWidenerAmount
        )
    }
    MusicEqualizerSettingsPage(
        state = uiState,
        onStateChange = { updated ->
            MusicEqualizerPrefsStore.update(
                StudioEqualizerPrefs(
                    enabled = updated.enabled,
                    mode = updated.mode,
                    mids = updated.mids,
                    treble = updated.treble,
                    bass = updated.bass,
                    bandsDb = updated.bandsDb,
                    activePreset = updated.activePreset,
                    autoEqProfile = updated.autoEqProfile,
                    progenitorReverbEnabled = updated.progenitorReverbEnabled,
                    reverbMix = updated.reverbMix,
                    spatial8dEnabled = updated.spatial8dEnabled,
                    spatial8dSpeed = updated.spatial8dSpeed,
                    spatial8dDepth = updated.spatial8dDepth,
                    stereoWidenerEnabled = updated.stereoWidenerEnabled,
                    stereoWidenerAmount = updated.stereoWidenerAmount
                )
            )
        },
        onBack = onBack
    )
}
