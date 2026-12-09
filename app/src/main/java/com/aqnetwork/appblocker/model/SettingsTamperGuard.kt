package com.aqnetwork.appblocker.model

import java.util.Calendar

/**
 * Pure Kotlin anti-tamper detector evaluated whenever the foreground window belongs to
 * Android Settings, PackageInstaller, or OEM Security Centers.
 *
 * Allows normal Settings usage (Wi-Fi, Bluetooth, Display) while blocking attempts to:
 * 1. Force Stop, Uninstall, Clear Data, or Disable AQN App Blocker
 * 2. Disable AQN App Blocker Shield in Accessibility Settings
 * 3. Deactivate AQN App Blocker Guard in Device Admin Settings
 * 4. Change system Date & Time during active Night Focus or Time-Based schedules
 */
object SettingsTamperGuard {

    enum class TamperType {
        NONE,
        SELF_APP_OR_SERVICE_TAMPER,
        DEVICE_ADMIN_TAMPER,
        UNINSTALL_ATTEMPT,
        DATE_TIME_CLOCK_TAMPER
    }

    data class TamperDecision(
        val shouldBlock: Boolean,
        val tamperType: TamperType,
        val reasonTitle: String = "",
        val reasonDetail: String = ""
    )

    val MONITORED_SETTINGS_PACKAGES: Set<String> = setOf(
        "com.android.settings",
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.miui.securitycenter",
        "com.miui.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.samsung.android.lool",
        "com.coloros.safecenter",
        "com.oplus.safecenter",
        "com.vivo.permissionmanager",
        "com.iqoo.secure",
        "com.huawei.systemmanager"
    )

    private val SELF_IDENTIFIERS = listOf(
        "aqn app blocker",
        "aqn app blocker shield",
        "aqn app blocker guard",
        "com.aqnetwork.appblocker"
    )

    private val APP_TAMPER_ACTIONS = listOf(
        "force stop",
        "uninstall",
        "clear data",
        "clear storage",
        "disable",
        "turn off",
        "use aqn",
        "use service",
        "accessibility",
        "stop",
        "remove"
    )

    private val UNINSTALL_DIALOG_KEYWORDS = listOf(
        "do you want to uninstall",
        "uninstall this app",
        "delete app data",
        "remove app"
    )

    private val DEVICE_ADMIN_KEYWORDS = listOf(
        "deactivate",
        "device admin",
        "device administrator",
        "remove active admin"
    )

    private val DATE_TIME_KEYWORDS = listOf(
        "set time automatically",
        "set time zone automatically",
        "use network-provided time",
        "date & time",
        "date and time"
    )

    fun isSettingsOrInstallerPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return MONITORED_SETTINGS_PACKAGES.contains(packageName.trim().lowercase())
    }

    /**
     * Returns true if at least one strict or active blocking rule requires anti-tamper locking.
     * If no locks are active anywhere (and Night Focus is off), users remain free to configure/manage permissions.
     */
    fun shouldEnforceTamperLock(
        rules: List<AppRule>,
        protectionEnabled: Boolean,
        settingsGuardEnabled: Boolean,
        now: Calendar = Calendar.getInstance()
    ): Boolean {
        if (!protectionEnabled || !settingsGuardEnabled) return false
        if (ScheduleManager.isNightFocusActive(now)) return true

        return rules.any { rule ->
            val decision = ScheduleManager.evaluateRuleBlockState(rule, now)
            decision.isBlocked
        }
    }

    /**
     * Evaluates extracted lowercase text tokens from the active Settings / PackageInstaller window.
     */
    fun inspectWindowTexts(
        foregroundPackage: String?,
        windowTexts: List<String>,
        rules: List<AppRule>,
        protectionEnabled: Boolean,
        settingsGuardEnabled: Boolean,
        now: Calendar = Calendar.getInstance()
    ): TamperDecision {
        if (!isSettingsOrInstallerPackage(foregroundPackage)) {
            return TamperDecision(false, TamperType.NONE)
        }
        if (!shouldEnforceTamperLock(rules, protectionEnabled, settingsGuardEnabled, now)) {
            return TamperDecision(false, TamperType.NONE)
        }

        val combined = windowTexts
            .asSequence()
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .joinToString(" | ")

        if (combined.isEmpty()) {
            return TamperDecision(false, TamperType.NONE)
        }

        val mentionsSelf = SELF_IDENTIFIERS.any { combined.contains(it) }

        if (mentionsSelf) {
            if (DEVICE_ADMIN_KEYWORDS.any { combined.contains(it) }) {
                return TamperDecision(
                    shouldBlock = true,
                    tamperType = TamperType.DEVICE_ADMIN_TAMPER,
                    reasonTitle = "Anti-Tamper Guard Active",
                    reasonDetail = "Device Admin protection cannot be deactivated while focus locks are active."
                )
            }
            if (UNINSTALL_DIALOG_KEYWORDS.any { combined.contains(it) }) {
                return TamperDecision(
                    shouldBlock = true,
                    tamperType = TamperType.UNINSTALL_ATTEMPT,
                    reasonTitle = "Uninstall Blocked",
                    reasonDetail = "AQN App Blocker cannot be uninstalled while protection locks are active."
                )
            }
            if (APP_TAMPER_ACTIONS.any { combined.contains(it) }) {
                return TamperDecision(
                    shouldBlock = true,
                    tamperType = TamperType.SELF_APP_OR_SERVICE_TAMPER,
                    reasonTitle = "Service Protection Active",
                    reasonDetail = "Force Stop, Uninstall, and Accessibility Disable are locked during active focus rules."
                )
            }
        }

        // Prevent cheating Night Focus or Time-Based schedules by changing device Date/Time
        val hasActiveTimeConstraint = ScheduleManager.isNightFocusActive(now) ||
            rules.any { it.isTimeBased() && ScheduleManager.isTimeRangeActive(it.scheduleStart, it.scheduleEnd, now) }

        if (hasActiveTimeConstraint && DATE_TIME_KEYWORDS.any { combined.contains(it) }) {
            return TamperDecision(
                shouldBlock = true,
                tamperType = TamperType.DATE_TIME_CLOCK_TAMPER,
                reasonTitle = "Clock Protection Active",
                reasonDetail = "Date & Time settings are locked during scheduled focus to prevent schedule bypass."
            )
        }

        return TamperDecision(false, TamperType.NONE)
    }
}
