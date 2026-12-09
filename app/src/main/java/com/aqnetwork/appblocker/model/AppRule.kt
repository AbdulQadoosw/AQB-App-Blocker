package com.aqnetwork.appblocker.model

/**
 * Represents a per-app blocking rule stored in AppRuleRepository.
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
    val createdAt: String = ""
) {
    fun isPermanentStealth(): Boolean {
        return mode == BlockMode.PERMANENT || hidden || locked
    }

    fun isTimeBased(): Boolean {
        return mode == BlockMode.TIME_BASED
    }

    companion object {
        const val CATEGORY_SOCIAL = "SOCIAL"
        const val CATEGORY_BROWSER = "BROWSER"
        const val CATEGORY_VIDEO = "VIDEO"
        const val CATEGORY_CUSTOM = "CUSTOM"
    }
}
