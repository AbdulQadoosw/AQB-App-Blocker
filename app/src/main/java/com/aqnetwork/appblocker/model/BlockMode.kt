package com.aqnetwork.appblocker.model

/**
 * Supported app blocking modes matching AQN Protector PC architecture.
 */
enum class BlockMode {
    /** Locked forever and hidden from all UI lists with zero visual trace. */
    PERMANENT,

    /** Enforced automatically between custom start/end HH:mm hours (supports overnight windows). */
    TIME_BASED,

    /** Standard user-controlled ON/OFF switch with optional Night Focus & Session Quota. */
    MANUAL
}

enum class BlockReason {
    NONE,
    PERMANENT_STEALTH,
    CUSTOM_SCHEDULE,
    NIGHT_FOCUS_LOCK,
    DAILY_QUOTA_EXHAUSTED,
    COOLDOWN_ACTIVE,
    MANUAL_ENABLED,
    RESEARCH_SESSION_ACTIVE,
    PROTECTED_ALLOWLIST
}

data class BlockDecision(
    val isBlocked: Boolean,
    val reason: BlockReason,
    val statusText: String,
    val unlockHint: String = ""
)

data class RuleActionResult(
    val success: Boolean,
    val message: String,
    val updatedRule: AppRule? = null
)
