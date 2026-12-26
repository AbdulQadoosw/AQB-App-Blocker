package com.aqnetwork.appblocker.model

/**
 * Represents a per-app blocking rule stored in AppRuleRepository.
 * Note: Nullable-safe defaults ensure backward compatibility when migrating v2.0 JSON via Gson.
 */
data class AppRule(
    val id: String,
    val packageName: String,
    var appName: String,
    val mode: BlockMode = BlockMode.MANUAL,
    val scheduleStart: String = "",
    val scheduleEnd: String = "",
    val hidden: Boolean = false,
    val locked: Boolean = false,
    var enabled: Boolean = true,
    val nightFocusEnabled: Boolean = false,
    val allowTimedResearch: Boolean = false,
    var researchSessionActive: Boolean = false,
    var researchSessionExpiresAt: Long = 0L,
    val category: String = CATEGORY_CUSTOM,
    val createdAt: String = "",
    // v2.1 Scientific Productivity & Focus Launcher extensions
    val hiddenOnLauncher: Boolean = false,
    val urgePauseEnabled: Boolean = false,
    val maxSessionsPerDay: Int = 0,          // 0 = unlimited, >0 = strict daily session cap (e.g. 2)
    val sessionDurationMinutes: Int = 15,    // default session length when quota enabled (e.g. 15m)
    val cooldownMinutes: Int = 0,            // mandatory cooldown between sessions (e.g. 180m = 3h)
    var sessionsUsedToday: Int = 0,
    var lastSessionDate: String = "",
    var cooldownUntilMillis: Long = 0L
) {
    fun isPermanentStealth(): Boolean {
        return mode == BlockMode.PERMANENT || hidden || locked
    }

    fun isTimeBased(): Boolean {
        return mode == BlockMode.TIME_BASED
    }

    fun isHiddenFromLauncher(): Boolean {
        return isPermanentStealth() || hiddenOnLauncher
    }

    companion object {
        const val CATEGORY_SOCIAL = "SOCIAL"
        const val CATEGORY_BROWSER = "BROWSER"
        const val CATEGORY_VIDEO = "VIDEO"
        const val CATEGORY_CUSTOM = "CUSTOM"
    }
}
