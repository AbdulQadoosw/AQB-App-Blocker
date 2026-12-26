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
import android.widget.Toast
import com.aqnetwork.appblocker.data.AppRuleRepository
import com.aqnetwork.appblocker.model.AppRule
import com.aqnetwork.appblocker.model.BlockReason
import com.aqnetwork.appblocker.model.SafeAppsAllowlist
import com.aqnetwork.appblocker.model.SettingsTamperGuard
import com.aqnetwork.appblocker.model.ShortVideoBlocker
import java.util.Calendar

/**
 * Core AccessibilityService providing:
 * 1. Instant (~50-100ms) detection and blocking of restricted apps on foreground switch.
 * 2. Live rootInActiveWindow cross-check so stale foreground state NEVER closes allowed
 *    apps or AQN App Blocker itself back to Home.
 * 3. 5-10s "Urge-Surfing" Breathing Pause interception for configured apps.
 * 4. In-App YouTube Shorts & Instagram/Facebook Reels anti-scroll blocker.
 * 5. Periodic 5s watchdog re-evaluation for quota/session timers and 8 PM Night Focus.
 * 6. Active Anti-Tamper inspection of Android Settings / PackageInstaller.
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

    @Volatile
    private var lastShortVideoBlockMs: Long = 0L

    @Volatile
    private var lastShortInspectMs: Long = 0L

    @Volatile
    private var lastUrgePromptPackage: String = ""

    @Volatile
    private var lastUrgePromptMs: Long = 0L

    private val launcherPackages = HashSet<String>()
    private val imePackages = HashSet<String>()

    private val watchdogRunnable = object : Runnable {
        override fun run() {
            try {
                AppRuleRepository.initialize(applicationContext)
                AppRuleRepository.checkAndSyncTimeLimits()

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

            // 2. App Block / Urge-Surfing Pause / Short-Video Check
            val blocked = evaluateAndEnforceAppBlock(lastForegroundPackage)
            if (!blocked && AppRuleRepository.isProtectionEnabled() &&
                ShortVideoBlocker.isSupportedApp(lastForegroundPackage) &&
                AppRuleRepository.isBlockShortsAndReelsEnabled()
            ) {
                inspectForShortVideoFeed(lastForegroundPackage)
            }
        } else if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            val nowMs = System.currentTimeMillis()
            if (SettingsTamperGuard.isSettingsOrInstallerPackage(pkg) &&
                AppRuleRepository.isSettingsGuardEnabled()
            ) {
                if (nowMs - lastContentInspectMs >= CONTENT_INSPECT_THROTTLE_MS) {
                    lastContentInspectMs = nowMs
                    inspectActiveWindowForTamper(pkg)
                }
            } else if (AppRuleRepository.isProtectionEnabled() &&
                ShortVideoBlocker.isSupportedApp(pkg) &&
                AppRuleRepository.isBlockShortsAndReelsEnabled()
            ) {
                if (nowMs - lastShortInspectMs >= SHORT_VIDEO_INSPECT_THROTTLE_MS) {
                    lastShortInspectMs = nowMs
                    inspectForShortVideoFeed(pkg)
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

    /**
     * Returns true if app was blocked or intercepted by Urge-Surfing Pause.
     */
    private fun evaluateAndEnforceAppBlock(packageName: String): Boolean {
        if (isExemptFromAppBlock(packageName)) return false

        val now = Calendar.getInstance()
        val decision = AppRuleRepository.evaluatePackageNow(packageName, now)

        if (!decision.isBlocked) {
            if (SettingsTamperGuard.isSettingsOrInstallerPackage(packageName)) return false

            val rule = AppRuleRepository.getRuleByPackage(packageName)
            val perAppPause = rule != null && rule.urgePauseEnabled
            val globalGoalGate = AppRuleRepository.isGlobalGoalGateEnabled() && hasLauncherActivity(packageName)

            if ((perAppPause || globalGoalGate) && AppRuleRepository.isProtectionEnabled()) {
                val nowMs = System.currentTimeMillis()
                if (!AppRuleRepository.hasValidUrgePass(packageName, nowMs)) {
                    if (packageName == lastUrgePromptPackage && (nowMs - lastUrgePromptMs) < URGE_PROMPT_DEBOUNCE_MS) {
                        return true
                    }
                    lastUrgePromptPackage = packageName
                    lastUrgePromptMs = nowMs
                    lastForegroundPackage = ""
                    BlockScreenRouter.showUrgePauseScreen(
                        context = this,
                        packageName = packageName,
                        appName = resolveFriendlyAppName(packageName, rule)
                    )
                    return true
                }
            }
            return false
        }

        val isStrictImmutableReason = decision.reason == BlockReason.PERMANENT_STEALTH ||
            decision.reason == BlockReason.CUSTOM_SCHEDULE ||
            decision.reason == BlockReason.NIGHT_FOCUS_LOCK ||
            decision.reason == BlockReason.DAILY_QUOTA_EXHAUSTED ||
            decision.reason == BlockReason.COOLDOWN_ACTIVE
        if (!AppRuleRepository.isProtectionEnabled() && !isStrictImmutableReason) {
            return false
        }

        val nowMs = System.currentTimeMillis()
        if (packageName == lastBlockedPackage && (nowMs - lastBlockTimestampMs) < BLOCK_DEBOUNCE_MS) {
            return true
        }
        lastBlockedPackage = packageName
        lastBlockTimestampMs = nowMs
        lastForegroundPackage = ""

        performGlobalAction(GLOBAL_ACTION_HOME)

        val rule = AppRuleRepository.getRuleByPackage(packageName)
        val appName = rule?.appName ?: packageName
        val reasonTitle = when (decision.reason) {
            BlockReason.PERMANENT_STEALTH -> "Permanent Stealth Block"
            BlockReason.CUSTOM_SCHEDULE -> "Scheduled Focus Active"
            BlockReason.NIGHT_FOCUS_LOCK -> "Night Focus Lock (8 PM – 8 AM)"
            BlockReason.DAILY_QUOTA_EXHAUSTED -> "Daily Session Limit Reached"
            BlockReason.COOLDOWN_ACTIVE -> "Mandatory Cooldown Active"
            else -> "App Blocked by AQN Shield"
        }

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
        return true
    }

    private fun hasLauncherActivity(packageName: String): Boolean {
        return try {
            packageManager.getLaunchIntentForPackage(packageName) != null
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveFriendlyAppName(packageName: String, rule: AppRule?): String {
        if (rule != null && rule.appName.isNotBlank()) return rule.appName
        return try {
            val ai = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(packageName, 0)
            }
            packageManager.getApplicationLabel(ai).toString().takeIf { it.isNotBlank() } ?: packageName
        } catch (_: Exception) {
            packageName
        }
    }

    private fun inspectForShortVideoFeed(foregroundPkg: String) {
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastShortVideoBlockMs < SHORT_VIDEO_DEBOUNCE_MS) return

        val root = try {
            rootInActiveWindow
        } catch (_: Exception) {
            null
        } ?: return

        val viewIds = ArrayList<String>(48)
        val selectedLabels = ArrayList<String>(12)
        try {
            val rootPkg = root.packageName?.toString()?.trim()?.lowercase()
            if (rootPkg != null && rootPkg != foregroundPkg) return
            collectShortVideoSignals(root, viewIds, selectedLabels, depth = 0)
        } finally {
            try {
                @Suppress("DEPRECATION")
                root.recycle()
            } catch (_: Exception) {}
        }

        val detected = ShortVideoBlocker.detectShortVideoFeed(
            packageName = foregroundPkg,
            viewIds = viewIds,
            selectedTabLabels = selectedLabels
        )
        if (detected == ShortVideoBlocker.DetectedFeed.NONE) return

        lastShortVideoBlockMs = nowMs
        performGlobalAction(GLOBAL_ACTION_BACK)
        AppRuleRepository.recordShortVideoBlocked()

        val label = when (detected) {
            ShortVideoBlocker.DetectedFeed.YOUTUBE_SHORTS -> "YouTube Shorts"
            ShortVideoBlocker.DetectedFeed.INSTAGRAM_REELS -> "Instagram Reels"
            ShortVideoBlocker.DetectedFeed.FACEBOOK_REELS -> "Facebook Reels"
            else -> "Short Video"
        }
        handler.post {
            Toast.makeText(
                applicationContext,
                "$label Blocked — Stay Focused",
                Toast.LENGTH_SHORT
            ).show()
        }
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
            settingsGuardEnabled = AppRuleRepository.isSettingsGuardEnabled(),
            isShieldPermanentlyLocked = AppRuleRepository.isShieldPermanentlyLocked()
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

    private fun collectShortVideoSignals(
        node: AccessibilityNodeInfo,
        outViewIds: MutableList<String>,
        outSelectedLabels: MutableList<String>,
        depth: Int
    ) {
        if (depth > MAX_TREE_DEPTH || outViewIds.size >= MAX_COLLECTED_NODES) return

        node.viewIdResourceName?.takeIf { it.isNotBlank() }?.let { outViewIds.add(it) }
        if (node.isSelected) {
            val txt = node.text?.toString()?.takeIf { it.isNotBlank() }
                ?: node.contentDescription?.toString()?.takeIf { it.isNotBlank() }
            if (txt != null) outSelectedLabels.add(txt)
        }

        val count = node.childCount
        for (i in 0 until count) {
            if (outViewIds.size >= MAX_COLLECTED_NODES) break
            val child = node.getChild(i) ?: continue
            try {
                collectShortVideoSignals(child, outViewIds, outSelectedLabels, depth + 1)
            } finally {
                try {
                    @Suppress("DEPRECATION")
                    child.recycle()
                } catch (_: Exception) {}
            }
        }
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
        private const val SHORT_VIDEO_INSPECT_THROTTLE_MS = 350L
        private const val SHORT_VIDEO_DEBOUNCE_MS = 850L
        private const val URGE_PROMPT_DEBOUNCE_MS = 1_500L
        private const val MAX_TREE_DEPTH = 7
        private const val MAX_COLLECTED_NODES = 90
    }
}
