package com.aqnetwork.appblocker.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import com.aqnetwork.appblocker.data.AppRuleRepository
import com.aqnetwork.appblocker.model.BlockReason
import com.aqnetwork.appblocker.model.SafeAppsAllowlist
import com.aqnetwork.appblocker.model.SettingsTamperGuard
import java.util.Calendar

/**
 * Core AccessibilityService providing:
 * 1. Instant (~50-100ms) detection and blocking of restricted apps on foreground switch.
 * 2. Live rootInActiveWindow cross-check so stale foreground state NEVER closes allowed
 *    apps or AQN App Blocker itself back to Home.
 * 3. Periodic 5s watchdog re-evaluation so expired Daytime Research sessions or 8:00 PM
 *    Night Focus transitions kick in immediately even if the user never leaves a blocked app.
 * 4. Active Anti-Tamper inspection of Android Settings / PackageInstaller without false triggers.
 */
class AqnAppBlockerService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())

    @Volatile
    private var lastForegroundPackage: String = ""

    @Volatile
    private var lastBlockedPackage: String = ""

    @Volatile
    private var lastBlockTimestampMs: Long = 0L

    @Volatile
    private var lastContentInspectMs: Long = 0L

    private val launcherPackages = HashSet<String>()
    private val imePackages = HashSet<String>()

    private val watchdogRunnable = object : Runnable {
        override fun run() {
            try {
                AppRuleRepository.initialize(applicationContext)
                AppRuleRepository.checkAndSyncTimeLimits()

                // Prefer the LIVE root window package over cached lastForegroundPackage
                // so entering AQN App Blocker, Home, or any allowed app never keeps a stale target!
                val livePkg = getLiveRootPackageName()
                val fgPkg = livePkg ?: lastForegroundPackage

                if (fgPkg.isNotEmpty() && !isExemptFromAppBlock(fgPkg)) {
                    evaluateAndEnforceAppBlock(fgPkg)
                }
            } catch (_: Exception) {}
            handler.postDelayed(this, WATCHDOG_INTERVAL_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        AppRuleRepository.initialize(applicationContext)
        refreshExemptedSystemHelpers()

        serviceInfo = (serviceInfo ?: AccessibilityServiceInfo()).apply {
            eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
            feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC
            notificationTimeout = 50L
            flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
                AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS or
                AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        }

        handler.removeCallbacks(watchdogRunnable)
        handler.postDelayed(watchdogRunnable, WATCHDOG_INTERVAL_MS)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()?.trim()?.lowercase() ?: return
        if (pkg.isEmpty()) return

        if (launcherPackages.isEmpty()) {
            refreshExemptedSystemHelpers()
        }

        val eventType = event.eventType

        // Always ignore keyboard IMEs and transient SystemUI overlays without touching anything,
        // EXCEPT never allow stale blocked package to persist if we are returning to Home or Self!
        if (SafeAppsAllowlist.isSelfPackage(pkg)) {
            if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                lastForegroundPackage = ""
            }
            return
        }
        if (imePackages.contains(pkg)) return
        if (pkg == "com.android.systemui" || pkg == "android") return

        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (launcherPackages.contains(pkg)) {
                lastForegroundPackage = ""
                return
            }

            // Cross-check active root window so background popups/WebViews inside an allowed app
            // or inside AQN App Blocker do NOT hijack foreground tracking or kill the active app!
            val liveRootPkg = getLiveRootPackageName()
            if (liveRootPkg != null && (SafeAppsAllowlist.isSelfPackage(liveRootPkg) || launcherPackages.contains(liveRootPkg))) {
                lastForegroundPackage = ""
                return
            }

            lastForegroundPackage = liveRootPkg ?: pkg

            // 1. Check Anti-Tamper Settings Guard if entering Settings or PackageInstaller
            if (SettingsTamperGuard.isSettingsOrInstallerPackage(lastForegroundPackage)) {
                inspectActiveWindowForTamper(lastForegroundPackage)
                return
            }

            // 2. Instant App Block Check
            evaluateAndEnforceAppBlock(lastForegroundPackage)
        } else if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (SettingsTamperGuard.isSettingsOrInstallerPackage(pkg) &&
                AppRuleRepository.isProtectionEnabled() &&
                AppRuleRepository.isSettingsGuardEnabled()
            ) {
                val nowMs = System.currentTimeMillis()
                if (nowMs - lastContentInspectMs >= CONTENT_INSPECT_THROTTLE_MS) {
                    lastContentInspectMs = nowMs
                    inspectActiveWindowForTamper(pkg)
                }
            }
        }
    }

    override fun onInterrupt() {
        handler.removeCallbacks(watchdogRunnable)
    }

    override fun onDestroy() {
        handler.removeCallbacks(watchdogRunnable)
        super.onDestroy()
    }

    private fun isExemptFromAppBlock(pkg: String): Boolean {
        return SafeAppsAllowlist.isSelfPackage(pkg) ||
            SafeAppsAllowlist.isProtectedPackage(pkg) ||
            pkg == "com.android.systemui" ||
            pkg == "android" ||
            launcherPackages.contains(pkg) ||
            imePackages.contains(pkg)
    }

    private fun getLiveRootPackageName(): String? {
        val root = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        } ?: return null
        return try {
            root.packageName?.toString()?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        } catch (_: Exception) {
            null
        } finally {
            try {
                @Suppress("DEPRECATION")
                root.recycle()
            } catch (_: Exception) {}
        }
    }

    private fun evaluateAndEnforceAppBlock(packageName: String) {
        if (isExemptFromAppBlock(packageName)) return

        val now = Calendar.getInstance()
        val decision = AppRuleRepository.evaluatePackageNow(packageName, now)
        if (!decision.isBlocked) return

        // Master Protection pause only pauses MANUAL rules; Permanent Stealth, Time-Based schedules,
        // and 8 PM - 8 AM Night Focus remain strictly immutable!
        val isStrictImmutableReason = decision.reason == BlockReason.PERMANENT_STEALTH ||
            decision.reason == BlockReason.CUSTOM_SCHEDULE ||
            decision.reason == BlockReason.NIGHT_FOCUS_LOCK
        if (!AppRuleRepository.isProtectionEnabled() && !isStrictImmutableReason) {
            return
        }

        val nowMs = System.currentTimeMillis()
        if (packageName == lastBlockedPackage && (nowMs - lastBlockTimestampMs) < BLOCK_DEBOUNCE_MS) {
            return
        }
        lastBlockedPackage = packageName
        lastBlockTimestampMs = nowMs
        lastForegroundPackage = ""

        // Immediately send user back to Home screen (~0.1s response)
        performGlobalAction(GLOBAL_ACTION_HOME)

        val rule = AppRuleRepository.getRuleByPackage(packageName)
        val appName = rule?.appName ?: packageName
        val reasonTitle = when (decision.reason) {
            BlockReason.PERMANENT_STEALTH -> "Permanent Stealth Block"
            BlockReason.CUSTOM_SCHEDULE -> "Scheduled Focus Active"
            BlockReason.NIGHT_FOCUS_LOCK -> "Night Focus Lock (8 PM – 8 AM)"
            else -> "App Blocked by AQN Shield"
        }

        // Launch overlay slightly after Home transition so OS animation doesn't cover it
        handler.postDelayed({
            BlockScreenRouter.showBlockedScreen(
                context = this@AqnAppBlockerService,
                packageName = packageName,
                appName = appName,
                reasonTitle = reasonTitle,
                reasonDetail = decision.statusText,
                isTamperBlock = false
            )
        }, OVERLAY_LAUNCH_DELAY_MS)
    }

    private fun inspectActiveWindowForTamper(foregroundPkg: String) {
        val root = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        } ?: return

        val collectedTexts = ArrayList<String>(40)
        try {
            collectNodeTexts(root, collectedTexts, depth = 0)
        } finally {
            try {
                @Suppress("DEPRECATION")
                root.recycle()
            } catch (_: Exception) {}
        }

        if (collectedTexts.isEmpty()) return

        val decision = SettingsTamperGuard.inspectWindowTexts(
            foregroundPackage = foregroundPkg,
            windowTexts = collectedTexts,
            rules = AppRuleRepository.getAllRulesSnapshot(),
            protectionEnabled = AppRuleRepository.isProtectionEnabled(),
            settingsGuardEnabled = AppRuleRepository.isSettingsGuardEnabled()
        )

        if (!decision.shouldBlock) return

        val nowMs = System.currentTimeMillis()
        if (foregroundPkg == lastBlockedPackage && (nowMs - lastBlockTimestampMs) < BLOCK_DEBOUNCE_MS) {
            return
        }
        lastBlockedPackage = foregroundPkg
        lastBlockTimestampMs = nowMs
        lastForegroundPackage = ""

        performGlobalAction(GLOBAL_ACTION_HOME)

        handler.postDelayed({
            BlockScreenRouter.showBlockedScreen(
                context = this@AqnAppBlockerService,
                packageName = foregroundPkg,
                appName = "System Settings",
                reasonTitle = decision.reasonTitle,
                reasonDetail = decision.reasonDetail,
                isTamperBlock = true
            )
        }, OVERLAY_LAUNCH_DELAY_MS)
    }

    private fun collectNodeTexts(
        node: AccessibilityNodeInfo,
        out: MutableList<String>,
        depth: Int
    ) {
        if (depth > MAX_TREE_DEPTH || out.size >= MAX_COLLECTED_NODES) return

        node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }

        val count = node.childCount
        for (i in 0 until count) {
            if (out.size >= MAX_COLLECTED_NODES) break
            val child = node.getChild(i) ?: continue
            try {
                collectNodeTexts(child, out, depth + 1)
            } finally {
                try {
                    @Suppress("DEPRECATION")
                    child.recycle()
                } catch (_: Exception) {}
            }
        }
    }

    private fun refreshExemptedSystemHelpers() {
        launcherPackages.clear()
        imePackages.clear()

        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val resolvedHomes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(homeIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(homeIntent, 0)
            }
            for (ri in resolvedHomes) {
                ri.activityInfo?.packageName?.lowercase()?.let { launcherPackages.add(it) }
            }
        } catch (_: Exception) {}

        // Common Android / OEM Launcher fallbacks if PackageManager resolved conditionally
        launcherPackages.addAll(
            listOf(
                "com.android.launcher",
                "com.android.launcher3",
                "com.google.android.apps.nexuslauncher",
                "com.sec.android.app.launcher",
                "com.miui.home",
                "com.mi.android.globallauncher",
                "com.oppo.launcher",
                "com.bbk.launcher2",
                "com.transsion.hilauncher",
                "com.transsion.xoslauncher"
            )
        )

        try {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.forEach { imi ->
                imi.packageName?.lowercase()?.let { imePackages.add(it) }
            }
        } catch (_: Exception) {}
    }

    companion object {
        private const val WATCHDOG_INTERVAL_MS = 5_000L
        private const val BLOCK_DEBOUNCE_MS = 1_000L
        private const val OVERLAY_LAUNCH_DELAY_MS = 120L
        private const val CONTENT_INSPECT_THROTTLE_MS = 200L
        private const val MAX_TREE_DEPTH = 7
        private const val MAX_COLLECTED_NODES = 90
    }
}
