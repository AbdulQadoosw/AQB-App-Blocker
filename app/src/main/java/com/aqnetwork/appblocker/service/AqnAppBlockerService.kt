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
 * 1. Instant (~50-100ms) detection and blocking of restricted apps on window switch.
 * 2. Periodic 5s watchdog re-evaluation so expired Daytime Research sessions or 8:00 PM
 *    Night Focus transitions kick in immediately even if the user never leaves the app.
 * 3. Active Anti-Tamper inspection of Android Settings / PackageInstaller to prevent
 *    Force Stop, Uninstall, Accessibility disable, Device Admin removal, and Date/Time cheating.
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
                AppRuleRepository.checkAndSyncTimeLimits()
                val fgPkg = lastForegroundPackage
                if (fgPkg.isNotEmpty() && AppRuleRepository.isProtectionEnabled()) {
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

        // Ensure service flags allow retrieving interactive window text for anti-tamper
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

        // Never block self, Android SystemUI, active keyboard IMEs, or the device Home Launcher
        if (SafeAppsAllowlist.isSelfPackage(pkg)) return
        if (pkg == "com.android.systemui") return
        if (imePackages.contains(pkg)) return

        val eventType = event.eventType
        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (launcherPackages.contains(pkg)) {
                lastForegroundPackage = ""
                return
            }
            lastForegroundPackage = pkg

            if (!AppRuleRepository.isProtectionEnabled()) return

            // 1. Check Anti-Tamper Settings Guard if entering Settings or PackageInstaller
            if (SettingsTamperGuard.isSettingsOrInstallerPackage(pkg)) {
                inspectActiveWindowForTamper(pkg)
                return
            }

            // 2. Instant App Block Check
            evaluateAndEnforceAppBlock(pkg)
        } else if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            // Only inspect window content when actively inside Settings / PackageInstaller, throttled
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
        // Keep watchdog cleanup tidy if Android interrupts accessibility binding
    }

    override fun onDestroy() {
        handler.removeCallbacks(watchdogRunnable)
        super.onDestroy()
    }

    private fun evaluateAndEnforceAppBlock(packageName: String) {
        val now = Calendar.getInstance()
        val decision = AppRuleRepository.evaluatePackageNow(packageName, now)
        if (!decision.isBlocked) return

        val nowMs = System.currentTimeMillis()
        if (packageName == lastBlockedPackage && (nowMs - lastBlockTimestampMs) < BLOCK_DEBOUNCE_MS) {
            return
        }
        lastBlockedPackage = packageName
        lastBlockTimestampMs = nowMs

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

        BlockScreenRouter.showBlockedScreen(
            context = this,
            packageName = packageName,
            appName = appName,
            reasonTitle = reasonTitle,
            reasonDetail = decision.statusText,
            isTamperBlock = false
        )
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

        performGlobalAction(GLOBAL_ACTION_HOME)

        BlockScreenRouter.showBlockedScreen(
            context = this,
            packageName = foregroundPkg,
            appName = "System Settings",
            reasonTitle = decision.reasonTitle,
            reasonDetail = decision.reasonDetail,
            isTamperBlock = true
        )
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

        try {
            val imm = getSystemService(INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.enabledInputMethodList?.forEach { imi ->
                imi.packageName?.lowercase()?.let { imePackages.add(it) }
            }
        } catch (_: Exception) {}
    }

    companion object {
        private const val WATCHDOG_INTERVAL_MS = 5_000L
        private const val BLOCK_DEBOUNCE_MS = 450L
        private const val CONTENT_INSPECT_THROTTLE_MS = 200L
        private const val MAX_TREE_DEPTH = 7
        private const val MAX_COLLECTED_NODES = 90
    }
}
