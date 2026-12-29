// SPDX-License-Identifier: GPL-3.0-or-later
package com.lagradost.cloudstream3.ui.player

import androidx.fragment.app.Fragment

/**
 * Compatibility stub for CloudStream `.cs3` plugins (e.g. StreamBoost's `PlayerHook`)
 * that register `FragmentLifecycleCallbacks` and check `fragment is GeneratorPlayer`.
 * KizaKu renders playback in Compose, so this class prevents `NoClassDefFoundError`
 * while letting type checks safely evaluate to `false`.
 */
open class GeneratorPlayer : Fragment()
