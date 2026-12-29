// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.feature.settings

import androidx.compose.runtime.staticCompositionLocalOf

/** Navigation actions for the WWE and Debrid pages, provided by the app shell to every settings screen. */
data class KizakuStudioLauncher(
    val openStudio: () -> Unit = {},
    val openWrestling: () -> Unit = {}
)

val LocalKizakuStudioLauncher = staticCompositionLocalOf { KizakuStudioLauncher() }
