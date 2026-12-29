// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Result of routing a TV remote D-pad event while the player HUD is hidden.
 * Left / Right ALWAYS seek silently and NEVER flip `controlsVisible = true`.
 * Only Up / Down / Center / Enter open the full TV Player Selection Bar & HUD.
 */
enum class TvPlayerKeyAction {
    CONSUME_SILENT,
    OPEN_HUD,
    SEEK_BACK,
    SEEK_FORWARD,
    TOGGLE_PLAY_PAUSE,
    BACK,
    PASS_THROUGH
}

object TvSeekKeyRouter {

    fun route(
        event: KeyEvent,
        controlsVisible: Boolean,
        hasModalOpen: Boolean
    ): TvPlayerKeyAction {
        if (controlsVisible || hasModalOpen) {
            return if (event.key == Key.Back && event.type == KeyEventType.KeyUp) {
                TvPlayerKeyAction.BACK
            } else {
                TvPlayerKeyAction.PASS_THROUGH
            }
        }

        // Consume BOTH KeyDown AND KeyUp for Left/Right/Rewind/FastForward so
        // Android TV focus traversal NEVER pops up the media controls overlay!
        return when (event.key) {
            Key.DirectionLeft, Key.MediaRewind ->
                if (event.type == KeyEventType.KeyDown) TvPlayerKeyAction.SEEK_BACK
                else TvPlayerKeyAction.CONSUME_SILENT

            Key.DirectionRight, Key.MediaFastForward ->
                if (event.type == KeyEventType.KeyDown) TvPlayerKeyAction.SEEK_FORWARD
                else TvPlayerKeyAction.CONSUME_SILENT

            // Standard Android TV convention: press UP to reveal media controls & selection bar.
            Key.DirectionUp ->
                if (event.type == KeyEventType.KeyUp) TvPlayerKeyAction.OPEN_HUD
                else TvPlayerKeyAction.CONSUME_SILENT

            Key.DirectionCenter, Key.Enter, Key.DirectionDown ->
                if (event.type == KeyEventType.KeyUp) TvPlayerKeyAction.OPEN_HUD
                else TvPlayerKeyAction.CONSUME_SILENT

            Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause ->
                if (event.type == KeyEventType.KeyUp) TvPlayerKeyAction.TOGGLE_PLAY_PAUSE
                else TvPlayerKeyAction.CONSUME_SILENT

            Key.Back ->
                if (event.type == KeyEventType.KeyUp) TvPlayerKeyAction.BACK
                else TvPlayerKeyAction.CONSUME_SILENT

            else -> TvPlayerKeyAction.PASS_THROUGH
        }
    }
}

/**
 * Lightweight floating seek badge styled in Bangla "Chayy Colour" (ছাই কালার / Ash Gray).
 * Shown ONLY while seeking with Left/Right so the full media controls stay hidden.
 */
@Composable
fun TvSilentSeekToast(
    visible: Boolean,
    isForward: Boolean,
    deltaSeconds: Long,
    targetFormatted: String,
    durationFormatted: String?,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(ChayyPalette.SurfaceStrong)
                .border(1.dp, ChayyPalette.BorderBright, RoundedCornerShape(14.dp))
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isForward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                    contentDescription = null,
                    tint = Color(0xFFF3F5F7),
                    modifier = Modifier.size(20.dp)
                )
                val sign = if (isForward) "+" else "-"
                val suffix = if (!durationFormatted.isNullOrBlank()) " / $durationFormatted" else ""
                Text(
                    text = "${sign}${deltaSeconds}s  •  $targetFormatted$suffix",
                    color = Color(0xFFF5F7FA),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
