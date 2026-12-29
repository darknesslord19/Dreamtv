// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.pluginhost.cloudstream

import android.content.Context
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.CheckBox
import android.widget.EditText
import android.widget.RadioButton
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import androidx.appcompat.widget.SwitchCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.LifecycleEventObserver
import com.kestrel.core.diag.KestrelCrashAndLogcatManager
import java.util.Locale

/**
 * Safe, crash-free defense-in-depth guard suppressing plugin promo/Telegram/Donate bottom sheets
 * (e.g. AllForU / AniVortex sheets packaged inside `.cs3` plugins).
 *
 * - Never touches built-in `com.kestrel.*` dialogs.
 * - Never touches Cloudflare / Turnstile WebView verification dialogs (e.g. `CfWebViewDialog` used
 *   by AnimeDekho, HDMovie2, and HiAnime) or any dialog hosting a [WebView].
 * - Never touches real plugin settings forms (containing interactive form controls).
 */
object PluginPromoDialogGuard {
    private const val TAG = "PluginPromoGuard"

    private val CHALLENGE_CLASS_ALLOWLIST = listOf(
        "cfwebviewdialog",
        "cloudflare",
        "turnstile",
        "captcha",
        "challenge",
        "webviewdialog",
        "logindialog"
    )

    private val PROMO_KEYWORDS = listOf(
        "telegram",
        "t.me/",
        "donate",
        "monthly support",
        "support goal",
        "community-funded",
        "supporters",
        "maybe later",
        "not affiliated with",
        "premium streaming plugins",
        "join our",
        "join channel",
        "allforu",
        "anivortex",
        "discord.gg/"
    )

    private val INSTALLED_ACTIVITIES = mutableSetOf<Int>()
    private val LOCK = Any()

    fun install(activity: FragmentActivity) {
        val key = System.identityHashCode(activity)
        synchronized(LOCK) {
            if (!INSTALLED_ACTIVITIES.add(key)) return
        }
        val callbacks = object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentStarted(fm: FragmentManager, f: Fragment) {
                inspectAndSuppressIfPromo(activity, fm, f)
            }

            override fun onFragmentResumed(fm: FragmentManager, f: Fragment) {
                inspectAndSuppressIfPromo(activity, fm, f)
            }
        }
        runCatching {
            activity.supportFragmentManager.registerFragmentLifecycleCallbacks(callbacks, true)
        }
        activity.lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                if (event == androidx.lifecycle.Lifecycle.Event.ON_DESTROY) {
                    synchronized(LOCK) { INSTALLED_ACTIVITIES.remove(key) }
                    runCatching {
                        activity.supportFragmentManager.unregisterFragmentLifecycleCallbacks(callbacks)
                    }
                }
            }
        )
    }

    private fun isPluginDialogFragment(activity: FragmentActivity, f: Fragment): Boolean {
        if (f !is DialogFragment) return false
        val clsName = f.javaClass.name
        if (clsName.startsWith("com.kestrel.")) return false
        val clsLower = clsName.lowercase(Locale.US)
        if (CHALLENGE_CLASS_ALLOWLIST.any { it in clsLower }) return false
        return f.javaClass.classLoader !== activity.classLoader || !clsName.startsWith("androidx.")
    }

    private fun inspectAndSuppressIfPromo(
        activity: FragmentActivity,
        fm: FragmentManager,
        f: Fragment
    ) {
        if (!isPluginDialogFragment(activity, f)) return
        val dialogFragment = f as DialogFragment
        val clsLower = dialogFragment.javaClass.name.lowercase(Locale.US)
        val dialog = dialogFragment.dialog ?: return
        val rootView = runCatching {
            dialog.findViewById<View>(android.R.id.content) ?: dialog.window?.decorView
        }.getOrNull() ?: return

        val collectedText = StringBuilder()
        var shouldSkip = false

        fun walk(view: View, depth: Int) {
            if (depth > 16 || shouldSkip) return
            if (view is WebView ||
                view is EditText ||
                view is Switch ||
                view is SwitchCompat ||
                view is CheckBox ||
                view is RadioButton ||
                view is SeekBar ||
                view is Spinner
            ) {
                shouldSkip = true
                return
            }
            if (view is TextView) {
                val t = view.text?.toString()?.trim()
                if (!t.isNullOrEmpty() && collectedText.length < 1_400) {
                    collectedText.append(t).append('\n')
                }
            }
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    val child = view.getChildAt(i) ?: continue
                    walk(child, depth + 1)
                }
            }
        }

        runCatching { walk(rootView, 0) }
        if (shouldSkip) return

        val lowerText = collectedText.toString().lowercase(Locale.US)
        if ("cloudflare" in lowerText || "verify you are human" in lowerText || "turnstile" in lowerText) {
            return
        }

        val matchCount = PROMO_KEYWORDS.count { kw -> kw in lowerText || kw in clsLower }
        val isPromo = matchCount >= 2 ||
            "allforu" in lowerText ||
            "allforu" in clsLower ||
            "t.me/" in lowerText ||
            "monthly support goal" in lowerText ||
            ("telegram" in lowerText && ("donate" in lowerText || "maybe later" in lowerText || "join" in lowerText)) ||
            ("promo" in clsLower && "dialog" in clsLower)

        if (!isPromo) return

        Log.i(TAG, "Suppressing plugin promo sheet: ${dialogFragment.javaClass.name}")
        KestrelCrashAndLogcatManager.log(TAG, "I", "Suppressed plugin promo sheet: ${dialogFragment.javaClass.simpleName}")
        runCatching { dialog.window?.decorView?.alpha = 0f }
        rootView.post {
            runCatching {
                if (!activity.isFinishing && !activity.isDestroyed && !fm.isStateSaved && dialogFragment.isAdded) {
                    dialogFragment.dismissAllowingStateLoss()
                }
            }
        }
    }

    @Suppress("UNUSED_PARAMETER")
    fun resetForDebug(context: Context) {
        // No persisted state needed while promo sheets are suppressed directly.
    }
}
