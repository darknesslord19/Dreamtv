// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.music.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.kestrel.feature.music.model.MusicSettingsState
import com.kestrel.feature.music.model.MusicThemeMode

@Immutable
data class MusicMintTokens(
    val background: Color,
    val surface: Color,
    val surfaceCard: Color,
    val surfaceElevated: Color,
    val pillBackground: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val warmPink: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color,
    val isDark: Boolean,
    val reducedMotion: Boolean
)

val LocalMusicMintTokens = staticCompositionLocalOf {
    lightMintTokens(softer = false, reducedMotion = false)
}

fun lightMintTokens(softer: Boolean, reducedMotion: Boolean): MusicMintTokens = MusicMintTokens(
    background = if (softer) Color(0xFFEBF0EC) else Color(0xFFF3F7F4),
    surface = if (softer) Color(0xFFE2E9E4) else Color(0xFFEAF1EC),
    surfaceCard = if (softer) Color(0xFFE6EDE8) else Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFDFECE4),
    pillBackground = Color(0xFFE6EFE9),
    accent = Color(0xFF3E5146),
    accentSoft = Color(0xFFD2E2D8),
    onAccent = Color(0xFFFFFFFF),
    warmPink = Color(0xFFE8C8C4),
    textPrimary = Color(0xFF16201A),
    textSecondary = Color(0xFF4F5E55),
    textMuted = Color(0xFF7B8A80),
    divider = Color(0xFFD5E0D9),
    isDark = false,
    reducedMotion = reducedMotion
)

fun darkMintTokens(amoled: Boolean, reducedMotion: Boolean): MusicMintTokens = MusicMintTokens(
    background = if (amoled) Color(0xFF000000) else Color(0xFF0F1612),
    surface = if (amoled) Color(0xFF0A0D0B) else Color(0xFF16201B),
    surfaceCard = if (amoled) Color(0xFF121614) else Color(0xFF1E2B24),
    surfaceElevated = if (amoled) Color(0xFF1A1F1C) else Color(0xFF26362E),
    pillBackground = if (amoled) Color(0xFF181C19) else Color(0xFF23322A),
    accent = Color(0xFF9AC6AA),
    accentSoft = Color(0xFF2A3E33),
    onAccent = Color(0xFF0F1C15),
    warmPink = Color(0xFFC99D98),
    textPrimary = Color(0xFFEEF4F0),
    textSecondary = Color(0xFFAABAB0),
    textMuted = Color(0xFF73857A),
    divider = Color(0xFF2A3A31),
    isDark = true,
    reducedMotion = reducedMotion
)

@Composable
fun rememberMusicMintTokens(settings: MusicSettingsState): MusicMintTokens {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (settings.themeMode) {
        MusicThemeMode.SYSTEM -> systemDark
        MusicThemeMode.DARK -> true
        MusicThemeMode.LIGHT -> false
    }
    return if (useDark) {
        darkMintTokens(amoled = settings.amoledDark, reducedMotion = settings.reducedMotion)
    } else {
        lightMintTokens(softer = settings.softerBackground, reducedMotion = settings.reducedMotion)
    }
}

object MusicMotion {
    val StandardEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    fun <T> pillSpring(reduced: Boolean) = if (reduced) {
        tween<T>(durationMillis = 0)
    } else {
        spring<T>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
    }
    fun <T> pageTween(reduced: Boolean, ms: Int = 260) = tween<T>(
        durationMillis = if (reduced) 0 else ms,
        easing = FastOutSlowInEasing
    )
}
