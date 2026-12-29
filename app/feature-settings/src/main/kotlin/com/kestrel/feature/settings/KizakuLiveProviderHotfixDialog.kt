// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kestrel.core.designsystem.KizakuMintPalette
import com.kestrel.core.network.KizakuLiveProviderPatcher
import com.kestrel.core.network.LiveProviderRule
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

@Composable
internal fun KizakuLiveProviderHotfixDialog(
    isLight: Boolean,
    onDismiss: () -> Unit
) {
    val state by KizakuLiveProviderPatcher.state.collectAsState()
    val scope = rememberCoroutineScope()
    val httpClient = remember { OkHttpClient() }

    var remoteUrl by remember(state.remoteUrl) { mutableStateOf(state.remoteUrl) }
    var matchText by remember { mutableStateOf("") }
    var newHost by remember { mutableStateOf("") }
    var referer by remember { mutableStateOf("") }
    var forceMime by remember { mutableStateOf("hls") }
    var busy by remember { mutableStateOf(false) }

    val surfaceBg = if (isLight) KizakuMintPalette.LightCanvas else KizakuMintPalette.DarkCanvas
    val cardBg = if (isLight) KizakuMintPalette.LightCard else KizakuMintPalette.DarkCard
    val ink = if (isLight) KizakuMintPalette.InkPrimary else KizakuMintPalette.DarkInkPrimary
    val subInk = if (isLight) KizakuMintPalette.InkSecondary else KizakuMintPalette.DarkInkSecondary
    val accent = if (isLight) KizakuMintPalette.ForestAccent else KizakuMintPalette.DarkAccent
    val onAccent = if (isLight) Color.White else Color(0xFF102017)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(28.dp)),
            color = surfaceBg
        ) {
            LazyColumn(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text("Live Provider Hotfix", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = ink)
                    Text(
                        "Update mirrors, Referer/Origin headers & MIME overrides live — no APK reinstall needed.",
                        fontSize = 12.sp,
                        color = subInk
                    )
                    Text(
                        "Status: ${state.lastStatus} (${state.rules.size} active rules)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(cardBg)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Remote Hotfix JSON URL", fontWeight = FontWeight.Bold, color = ink, fontSize = 13.5.sp)
                        OutlinedTextField(
                            value = remoteUrl,
                            onValueChange = { remoteUrl = it },
                            placeholder = { Text("https://raw.githubusercontent.com/.../hotfix.json") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                enabled = !busy,
                                onClick = {
                                    scope.launch {
                                        busy = true
                                        KizakuLiveProviderPatcher.refreshFromRemoteUrl(httpClient, remoteUrl)
                                        busy = false
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent),
                                shape = RoundedCornerShape(18.dp)
                            ) { Text(if (busy) "Syncing..." else "Apply Live Rules") }
                            OutlinedButton(
                                onClick = { KizakuLiveProviderPatcher.applyBuiltInReset() },
                                shape = RoundedCornerShape(18.dp)
                            ) { Text("Reset Built-in", color = ink) }
                        }
                    }
                }
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(cardBg)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Quick Local Rule", fontWeight = FontWeight.Bold, color = ink, fontSize = 13.5.sp)
                        OutlinedTextField(
                            value = matchText,
                            onValueChange = { matchText = it },
                            label = { Text("Host or provider (e.g. hdmovie2)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newHost,
                            onValueChange = { newHost = it },
                            label = { Text("Replace host with (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = referer,
                            onValueChange = { referer = it },
                            label = { Text("Force Referer URL (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = forceMime,
                            onValueChange = { forceMime = it },
                            label = { Text("Force MIME (hls / dash / mp4 / blank)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                if (matchText.isNotBlank()) {
                                    KizakuLiveProviderPatcher.addOrUpdateCustomRule(
                                        LiveProviderRule(
                                            id = "custom_${matchText.trim().lowercase()}",
                                            matchHostOrProvider = matchText.trim(),
                                            replaceHostWith = newHost.trim(),
                                            forceReferer = referer.trim(),
                                            forceMime = forceMime.trim().lowercase(),
                                            note = "User override"
                                        )
                                    )
                                    matchText = ""
                                    newHost = ""
                                    referer = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent),
                            shape = RoundedCornerShape(18.dp)
                        ) { Text("Save Rule") }
                    }
                }
                items(state.rules, key = { it.id }) { rule ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(cardBg)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(rule.matchHostOrProvider, fontWeight = FontWeight.Bold, color = ink, fontSize = 13.sp)
                            Text(
                                rule.note.ifBlank { "MIME=${rule.forceMime.ifBlank { "auto" }} • stripRef=${rule.stripRefererAndOrigin}" },
                                color = subInk,
                                fontSize = 11.sp
                            )
                        }
                        if (!rule.id.startsWith("builtin_")) {
                            OutlinedButton(onClick = { KizakuLiveProviderPatcher.removeRule(rule.id) }) {
                                Text("Kaldır", fontSize = 11.sp, color = ink)
                            }
                        }
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Button(
                            onClick = onDismiss,
                            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = onAccent),
                            shape = RoundedCornerShape(18.dp)
                        ) { Text("Tamam") }
                    }
                }
            }
        }
    }
}
