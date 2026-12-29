// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Speaker
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kestrel.feature.music.player.EqualizerPreset
import com.kestrel.feature.music.player.EqualizerState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicEqualizerScreen(
    state: EqualizerState,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqualizerPreset) -> Unit,
    onSelectBandMode: (Int, Boolean) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    onBypassCompare: (Boolean) -> Unit,
    onUpdateState: ((EqualizerState) -> EqualizerState) -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    var showPresetsSheet by remember { mutableStateOf(false) }
    var showPerOutputSheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.clip(CircleShape).background(tokens.surface)) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = tokens.textPrimary)
                }
                Switch(checked = state.enabled, onCheckedChange = onToggleEnabled)
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ekolayzer", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                Text("Beta", fontSize = 11.sp, color = tokens.accent, modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(tokens.accentSoft).padding(horizontal = 8.dp, vertical = 2.dp))
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutputChip(
                    icon = Icons.Outlined.Speaker,
                    title = state.outputDeviceLabel,
                    subtitle = if (state.perOutputOnlySpeaker) "Custom profile" else "On every output",
                    onClick = { showPerOutputSheet = true },
                    modifier = Modifier.weight(1f)
                )
                OutputChip(
                    icon = Icons.Outlined.Headphones,
                    title = "AutoEq",
                    subtitle = "Kulaklık için",
                    onClick = { showPresetsSheet = true },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Real-time curve visualizer + hold-to-compare
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(tokens.surfaceCard)
                    .border(1.dp, tokens.divider, RoundedCornerShape(24.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                EqFrequencyCurveCanvas(
                    gainsDb = if (state.enabled && !state.bypassingForCompare) state.bandGainsDb else List(state.bandGainsDb.size) { 0f },
                    accent = tokens.accent,
                    fill = tokens.accentSoft
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (state.bypassingForCompare) tokens.accent else tokens.surface)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        onBypassCompare(true)
                                        tryAwaitRelease()
                                        onBypassCompare(false)
                                    }
                                )
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.CompareArrows, null, tint = if (state.bypassingForCompare) tokens.onAccent else tokens.textPrimary, modifier = Modifier.size(16.dp))
                        Text("Karşılaştırmak için basılı tut", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = if (state.bypassingForCompare) tokens.onAccent else tokens.textPrimary)
                    }
                    Text(
                        "Input ${if (state.preampDb >= 0f) "+" else ""}${"%.1f".format(state.preampDb)} dB",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary,
                        modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(tokens.surface).padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("Deep", "Bass", "Warmth", "Voices", "Clarity", "Air").forEach { label ->
                        Text(label, fontSize = 10.5.sp, color = tokens.textMuted)
                    }
                }
            }
        }

        // Band mode selector: 5 / 10 / 15 / 31 / Parametric
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 15, 31).forEach { count ->
                    val active = !state.parametricRequested && state.modeBands == count
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (active) tokens.accent else tokens.surface)
                            .clickable { onSelectBandMode(count, false) }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$count", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (active) tokens.onAccent else tokens.textPrimary)
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1.7f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (state.parametricRequested) tokens.accent else tokens.surface)
                        .clickable { onSelectBandMode(10, true) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Parametric", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (state.parametricRequested) tokens.onAccent else tokens.textPrimary)
                }
            }
            if (state.parametricRequested && !state.parametricSupported) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(tokens.surface).padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Info, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
                    Text("Android's built-in AudioFX engine does not expose true parametric filters. Use 5–10 band graphic EQ with DynamicsProcessing instead.", fontSize = 11.5.sp, color = tokens.textSecondary)
                }
            }
        }

        // Preset strip
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(EqualizerPreset.entries) { preset ->
                    val active = state.activePresetName == preset.label
                    Column(
                        modifier = Modifier
                            .width(96.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (active) tokens.accentSoft else tokens.surfaceCard)
                            .border(1.dp, if (active) tokens.accent else tokens.divider, RoundedCornerShape(18.dp))
                            .clickable { onSelectPreset(preset) }
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(preset.label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1)
                        Spacer(Modifier.height(6.dp))
                        EqFrequencyCurveCanvas(gainsDb = preset.gainsDb, accent = tokens.accent, fill = tokens.accent.copy(alpha = 0.25f), heightDp = 30)
                    }
                }
            }
        }

        // Tone & stereo
        item {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(tokens.surfaceCard).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Tone & stereo", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                LabeledSlider("Preamp", state.preampDb, -12f..12f, "${"%.1f".format(state.preampDb)} dB") { v -> onUpdateState { it.copy(preampDb = v) } }
                LabeledSlider("Bass", state.bassDb, -12f..12f, "${"%.1f".format(state.bassDb)} dB") { v -> onUpdateState { it.copy(bassDb = v) } }
                LabeledSlider("Treble", state.trebleDb, -12f..12f, "${"%.1f".format(state.trebleDb)} dB") { v -> onUpdateState { it.copy(trebleDb = v) } }
                LabeledSlider("Balance", state.balance, -1f..1f, when {
                    state.balance < -0.05f -> "${(-state.balance * 100).toInt()}% left"
                    state.balance > 0.05f -> "${(state.balance * 100).toInt()}% right"
                    else -> "Center"
                }) { v -> onUpdateState { it.copy(balance = v) } }
            }
        }

        // Band sliders
        item {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(tokens.surfaceCard).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    if (state.hardwareAttached) "Graphic EQ Bands (${state.hardwareBandCount} HW bands)" else "Attach audio track to apply EQ",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary
                )
                state.bandGainsDb.forEachIndexed { idx, gain ->
                    val freq = state.frequenciesHz.getOrElse(idx) { 1000 }
                    val label = if (freq >= 1000) "${freq / 1000}k" else "$freq"
                    LabeledSlider(label, gain, -12f..12f, "${if (gain >= 0f) "+" else ""}${"%.1f".format(gain)} dB") {
                        onBandGainChange(idx, it)
                    }
                }
            }
        }

        // Dynamics
        item {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(tokens.surfaceCard).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Dynamics", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                if (!state.dynamicsSupported) {
                    Text("Requires Android 9+ DynamicsProcessing API.", fontSize = 12.sp, color = tokens.textMuted)
                }
                EqToggleRow("Automatic headroom", "Reduce input gain for boosted bands", state.automaticHeadroom, state.dynamicsSupported) { v -> onUpdateState { it.copy(automaticHeadroom = v) } }
                EqToggleRow("Peak limiter", "Keep peaks below -0.5 dBFS", state.peakLimiterEnabled, state.dynamicsSupported) { v -> onUpdateState { it.copy(peakLimiterEnabled = v) } }
                EqToggleRow("Compressor", "Reduce difference between quiet & loud parts", state.compressorEnabled, state.dynamicsSupported) { v -> onUpdateState { it.copy(compressorEnabled = v) } }
                if (state.compressorEnabled && state.dynamicsSupported) {
                    LabeledSlider("Threshold", state.compressorThresholdDb, -40f..0f, "${"%.1f".format(state.compressorThresholdDb)} dB") { v -> onUpdateState { it.copy(compressorThresholdDb = v) } }
                    LabeledSlider("Ratio", state.compressorRatio, 1f..12f, "${"%.1f".format(state.compressorRatio)}:1") { v -> onUpdateState { it.copy(compressorRatio = v) } }
                }
            }
        }
    }

    if (showPresetsSheet) {
        ModalBottomSheet(onDismissRequest = { showPresetsSheet = false }, containerColor = tokens.surfaceCard) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                Text("Hazır ayarlar", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                Spacer(Modifier.height(12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.height(340.dp)
                ) {
                    items(EqualizerPreset.entries) { preset ->
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (state.activePresetName == preset.label) tokens.accentSoft else tokens.surface)
                                .clickable {
                                    onSelectPreset(preset)
                                    showPresetsSheet = false
                                }
                                .padding(10.dp)
                        ) {
                            Text(preset.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1)
                            Spacer(Modifier.height(8.dp))
                            EqFrequencyCurveCanvas(preset.gainsDb, tokens.accent, tokens.accent.copy(alpha = 0.25f), heightDp = 36)
                        }
                    }
                }
            }
        }
    }

    if (showPerOutputSheet) {
        ModalBottomSheet(onDismissRequest = { showPerOutputSheet = false }, containerColor = tokens.surfaceCard) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Çıkışa göre ekolayzer", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = tokens.textPrimary)
                EqToggleRow("Only for ${state.outputDeviceLabel}", "Give this output its own EQ curve", state.perOutputOnlySpeaker, true) { v -> onUpdateState { it.copy(perOutputOnlySpeaker = v) } }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun OutputChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMusicMintTokens.current
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(tokens.surfaceCard)
            .border(1.dp, tokens.divider, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, tint = tokens.accent, modifier = Modifier.size(18.dp))
        Column {
            Text(title, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary, maxLines = 1)
            Text(subtitle, fontSize = 11.sp, color = tokens.textMuted, maxLines = 1)
        }
    }
}

@Composable
private fun EqFrequencyCurveCanvas(
    gainsDb: List<Float>,
    accent: androidx.compose.ui.graphics.Color,
    fill: androidx.compose.ui.graphics.Color,
    heightDp: Int = 110
) {
    Canvas(modifier = Modifier.fillMaxWidth().height(heightDp.dp)) {
        if (gainsDb.size < 2) return@Canvas
        val w = size.width
        val h = size.height
        val step = w / (gainsDb.size - 1)
        val points = gainsDb.mapIndexed { i, g ->
            val norm = 1f - ((g + 12f) / 24f).coerceIn(0f, 1f)
            Offset(i * step, norm * (h - 12f) + 6f)
        }
        val strokePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 1 until points.size) {
                val prev = points[i - 1]
                val cur = points[i]
                val cx = (prev.x + cur.x) / 2f
                cubicTo(cx, prev.y, cx, cur.y, cur.x, cur.y)
            }
        }
        val fillPath = Path().apply {
            addPath(strokePath)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(fillPath, Brush.verticalGradient(listOf(fill, fill.copy(alpha = 0.05f))))
        drawPath(strokePath, color = accent, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    readout: String,
    onValueChange: (Float) -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = tokens.textPrimary)
            Text(readout, fontSize = 12.sp, color = tokens.textMuted)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = tokens.accent, activeTrackColor = tokens.accent, inactiveTrackColor = tokens.divider)
        )
    }
}

@Composable
private fun EqToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val tokens = LocalMusicMintTokens.current
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = tokens.textPrimary)
            Text(subtitle, fontSize = 11.5.sp, color = tokens.textSecondary)
        }
        Switch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}
