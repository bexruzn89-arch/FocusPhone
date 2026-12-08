package com.minimal.focusphone

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

/**
 * Instant, low-overhead AccessibilityService that intercepts blocked apps and
 * system launcher transitions while Focus Mode is active, without blocking Recents.
 */
class FocusAccessibilityService : AccessibilityService() {

    private var cachedLaunchers: Set<String> = emptySet()
    private var lastLauncherCheckMs: Long = 0L
    private var lastRedirectPkg: String? = null
    private var lastRedirectTimeMs: Long = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        refreshLauncherCache()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (!Prefs.isFocusMode(this)) return

        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.systemui") {
            if (pkg == packageName) {
                lastRedirectPkg = null
            }
            return
        }

        val cls = event.className?.toString()?.lowercase() ?: ""
        if (Prefs.isRecentsClass(cls)) {
            return
        }

        val now = System.currentTimeMillis()
        if (pkg == lastRedirectPkg && now - lastRedirectTimeMs < 300L) return

        val blocked = Prefs.getBlockedApps(this)
        if (blocked.contains(pkg)) {
            lastRedirectPkg = pkg
            lastRedirectTimeMs = now
            val blockIntent = Intent(this, BlockedActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
                putExtra("blocked_pkg", pkg)
            }
            startActivity(blockIntent)
            return
        }

        if (now - lastLauncherCheckMs > 30_000L || cachedLaunchers.isEmpty()) {
            refreshLauncherCache()
        }

        if (cachedLaunchers.contains(pkg)) {
            lastRedirectPkg = pkg
            lastRedirectTimeMs = now
            val focusIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            }
            startActivity(focusIntent)
        }
    }

    private fun refreshLauncherCache() {
        cachedLaunchers = Prefs.getOtherLauncherPackages(this)
        lastLauncherCheckMs = System.currentTimeMillis()
    }

    override fun onInterrupt() {
        // No-op
    }
}
