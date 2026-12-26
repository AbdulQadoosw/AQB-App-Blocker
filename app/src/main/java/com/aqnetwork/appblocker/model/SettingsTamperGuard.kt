package com.aqnetwork.appblocker.model

import java.util.Calendar

/**
 * Pure Kotlin anti-tamper detector evaluated whenever the foreground window belongs to
 * Android Settings, PackageInstaller, or OEM Security Centers.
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

    private val APP_TAMPER_ACTION_PHRASES = listOf(
        "force stop",
        "uninstall",
        "clear data",
        "clear storage",
        "use aqn app blocker",
        "use aqn app blocker shield",
        "turn off aqn app blocker",
        "stop using aqn",
        "app info"
    )

    private val UNINSTALL_DIALOG_KEYWORDS = listOf(
        "do you want to uninstall",
        "uninstall this app",
        "delete app data",
        "remove app"
    )

    private val DEVICE_ADMIN_KEYWORDS = listOf(
        "deactivate this device admin",
        "deactivate",
        "remove active admin"
    )

    private val DATE_TIME_DETAIL_KEYWORDS = listOf(
        "set time automatically",
        "set time zone automatically",
        "use network-provided time",
        "automatic date & time"
    )

    fun isSettingsOrInstallerPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return MONITORED_SETTINGS_PACKAGES.contains(packageName.trim().lowercase())
    }

    /**
     * Returns true when Permanent Shield Lock is armed OR strict/active locks are enforced.
     */
    fun shouldEnforceTamperLock(
        rules: List<AppRule>,
        protectionEnabled: Boolean,
        settingsGuardEnabled: Boolean,
        isShieldPermanentlyLocked: Boolean = false,
        now: Calendar = Calendar.getInstance()
    ): Boolean {
        if (isShieldPermanentlyLocked) return true
        if (!settingsGuardEnabled) return false
        if (ScheduleManager.isNightFocusActive(now)) return true

        return rules.any { rule ->
            val decision = ScheduleManager.evaluateRuleBlockState(rule, now)
            if (!decision.isBlocked) return@any false
            if (decision.reason == BlockReason.PERMANENT_STEALTH ||
                decision.reason == BlockReason.CUSTOM_SCHEDULE ||
                decision.reason == BlockReason.NIGHT_FOCUS_LOCK ||
                decision.reason == BlockReason.DAILY_QUOTA_EXHAUSTED ||
                decision.reason == BlockReason.COOLDOWN_ACTIVE
            ) {
                true
            } else {
                protectionEnabled
            }
        }
    }

    fun inspectWindowTexts(
        foregroundPackage: String?,
        windowTexts: List<String>,
        rules: List<AppRule>,
        protectionEnabled: Boolean,
        settingsGuardEnabled: Boolean,
        isShieldPermanentlyLocked: Boolean = false,
        now: Calendar = Calendar.getInstance()
    ): TamperDecision {
        if (!isSettingsOrInstallerPackage(foregroundPackage)) {
            return TamperDecision(false, TamperType.NONE)
        }
        if (!shouldEnforceTamperLock(
                rules = rules,
                protectionEnabled = protectionEnabled,
                settingsGuardEnabled = settingsGuardEnabled,
                isShieldPermanentlyLocked = isShieldPermanentlyLocked,
                now = now
            )
        ) {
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
                    reasonDetail = "Device Admin protection cannot be deactivated while shield lock is active."
                )
            }
            if (UNINSTALL_DIALOG_KEYWORDS.any { combined.contains(it) }) {
                return TamperDecision(
                    shouldBlock = true,
                    tamperType = TamperType.UNINSTALL_ATTEMPT,
                    reasonTitle = "Uninstall Blocked",
                    reasonDetail = "AQN App Blocker cannot be uninstalled while protection is locked."
                )
            }
            if (APP_TAMPER_ACTION_PHRASES.any { combined.contains(it) }) {
                return TamperDecision(
                    shouldBlock = true,
                    tamperType = TamperType.SELF_APP_OR_SERVICE_TAMPER,
                    reasonTitle = "Permanent Shield Protection",
                    reasonDetail = "Force Stop, Uninstall, and Accessibility Disable are locked."
                )
            }
        }

        val hasActiveTimeConstraint = ScheduleManager.isNightFocusActive(now) ||
            rules.any { it.isTimeBased() && ScheduleManager.isTimeRangeActive(it.scheduleStart, it.scheduleEnd, now) }

        if (hasActiveTimeConstraint && DATE_TIME_DETAIL_KEYWORDS.any { combined.contains(it) }) {
            return TamperDecision(
                shouldBlock = true,
                tamperType = TamperType.DATE_TIME_CLOCK_TAMPER,
                reasonTitle = "Clock Protection Active",
                reasonDetail = "Date & Time settings are locked during scheduled focus to prevent bypass."
            )
        }

        return TamperDecision(false, TamperType.NONE)
    }
}
