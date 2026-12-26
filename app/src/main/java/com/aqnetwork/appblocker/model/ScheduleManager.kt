package com.aqnetwork.appblocker.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Evaluates Global Night Focus (8:00 PM - 8:00 AM), per-app custom HH:mm schedules,
 * daytime Timed Research sessions, and Session Max Limit + Cooldown quotas.
 */
object ScheduleManager {

    const val NIGHT_LOCK_START_HOUR = 20 // 8:00 PM
    const val NIGHT_LOCK_END_HOUR = 8    // 8:00 AM

    private val TIME_REGEX = Regex("^([01]?[0-9]|2[0-3]):[0-5][0-9]$")
    private val dateTimeFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    }
    private val dayDateFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    data class FocusStatus(
        val isLocked: Boolean,
        val title: String,
        val subtext: String,
        val remainingText: String,
        val nextTransitionMillis: Long
    )

    fun todayDateString(now: Calendar = Calendar.getInstance()): String {
        return dayDateFormat.get()?.format(Date(now.timeInMillis)) ?: ""
    }

    /** Global Night Focus window: 8:00 PM (20:00) through 7:59:59 AM (unlocks at 8:00 AM). */
    fun isNightFocusActive(now: Calendar = Calendar.getInstance()): Boolean {
        val hour = now.get(Calendar.HOUR_OF_DAY)
        return hour >= NIGHT_LOCK_START_HOUR || hour < NIGHT_LOCK_END_HOUR
    }

    fun getNightFocusStatus(now: Calendar = Calendar.getInstance()): FocusStatus {
        val hour = now.get(Calendar.HOUR_OF_DAY)
        val isLocked = isNightFocusActive(now)

        val target = now.clone() as Calendar
        if (hour >= NIGHT_LOCK_START_HOUR) {
            target.add(Calendar.DAY_OF_YEAR, 1)
            target.set(Calendar.HOUR_OF_DAY, NIGHT_LOCK_END_HOUR)
            target.set(Calendar.MINUTE, 0)
            target.set(Calendar.SECOND, 0)
            target.set(Calendar.MILLISECOND, 0)
        } else if (hour < NIGHT_LOCK_END_HOUR) {
            target.set(Calendar.HOUR_OF_DAY, NIGHT_LOCK_END_HOUR)
            target.set(Calendar.MINUTE, 0)
            target.set(Calendar.SECOND, 0)
            target.set(Calendar.MILLISECOND, 0)
        } else {
            target.set(Calendar.HOUR_OF_DAY, NIGHT_LOCK_START_HOUR)
            target.set(Calendar.MINUTE, 0)
            target.set(Calendar.SECOND, 0)
            target.set(Calendar.MILLISECOND, 0)
        }

        val diffMillis = (target.timeInMillis - now.timeInMillis).coerceAtLeast(0L)
        val diffHours = diffMillis / (1000L * 60L * 60L)
        val diffMinutes = (diffMillis / (1000L * 60L)) % 60L
        val remaining = "${diffHours}h ${diffMinutes}m"

        return if (isLocked) {
            FocusStatus(
                isLocked = true,
                title = "Night Focus Active (Unlocks 8:00 AM)",
                subtext = "Social media & browsers locked until 8:00 AM. AI Chatbots & YT Studio allowed 24/7.",
                remainingText = remaining,
                nextTransitionMillis = target.timeInMillis
            )
        } else {
            FocusStatus(
                isLocked = false,
                title = "Daytime Focus Window (Locks 8:00 PM)",
                subtext = "Manual rules & daytime timed research available until 8:00 PM.",
                remainingText = remaining,
                nextTransitionMillis = target.timeInMillis
            )
        }
    }

    fun isValidTimeFormat(timeHHmm: String?): Boolean {
        if (timeHHmm.isNullOrBlank()) return false
        return TIME_REGEX.matches(timeHHmm.trim())
    }

    fun parseMinutesOfDay(timeHHmm: String): Int? {
        if (!isValidTimeFormat(timeHHmm)) return null
        val parts = timeHHmm.trim().split(":")
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    fun normalizeTime(timeHHmm: String): String {
        val mins = parseMinutesOfDay(timeHHmm) ?: return timeHHmm.trim()
        return String.format(Locale.US, "%02d:%02d", mins / 60, mins % 60)
    }

    fun isTimeRangeActive(
        startHHmm: String?,
        endHHmm: String?,
        now: Calendar = Calendar.getInstance()
    ): Boolean {
        if (startHHmm.isNullOrBlank() || endHHmm.isNullOrBlank()) return false
        val startMins = parseMinutesOfDay(startHHmm) ?: return false
        val endMins = parseMinutesOfDay(endHHmm) ?: return false
        val currMins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE)

        return when {
            startMins > endMins -> currMins >= startMins || currMins < endMins
            startMins < endMins -> currMins >= startMins && currMins < endMins
            else -> true
        }
    }

    fun computeResearchExpirationMillis(
        durationMinutes: Int,
        now: Calendar = Calendar.getInstance()
    ): Long {
        val safeMins = durationMinutes.coerceIn(1, 120)
        val target = (now.clone() as Calendar).apply {
            add(Calendar.MINUTE, safeMins)
        }
        val eightPm = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, NIGHT_LOCK_START_HOUR)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return if (now.before(eightPm) && target.after(eightPm)) {
            eightPm.timeInMillis
        } else {
            target.timeInMillis
        }
    }

    fun formatTimestamp(epochMillis: Long): String {
        return dateTimeFormat.get()?.format(Date(epochMillis)) ?: epochMillis.toString()
    }

    fun formatRemainingDuration(expiresAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val diff = expiresAtMillis - nowMillis
        if (diff <= 0L) return "Expired"
        val totalSecs = diff / 1000L
        val hours = totalSecs / 3600L
        val mins = (totalSecs % 3600L) / 60L
        val secs = totalSecs % 60L
        return when {
            hours > 0L -> "${hours}h ${mins}m left"
            mins > 0L -> "${mins}m ${secs}s left"
            else -> "${secs}s left"
        }
    }

    fun getEffectiveSessionsUsedToday(rule: AppRule, now: Calendar = Calendar.getInstance()): Int {
        val today = todayDateString(now)
        return if (rule.lastSessionDate == today) rule.sessionsUsedToday else 0
    }

    /**
     * Authoritative block decision used by both the AccessibilityService and UI cards.
     */
    fun evaluateRuleBlockState(
        rule: AppRule,
        now: Calendar = Calendar.getInstance()
    ): BlockDecision {
        // 1. Absolute Allowlist safety check
        if (SafeAppsAllowlist.isProtectedPackage(rule.packageName)) {
            return BlockDecision(
                isBlocked = false,
                reason = BlockReason.PROTECTED_ALLOWLIST,
                statusText = "Protected 24/7 (Safe Allowlist)"
            )
        }

        // 2. Permanent Stealth Mode overrides everything
        if (rule.isPermanentStealth()) {
            return BlockDecision(
                isBlocked = true,
                reason = BlockReason.PERMANENT_STEALTH,
                statusText = "Permanent Stealth Lock",
                unlockHint = "Irreversible lock active"
            )
        }

        // 3. Time-Based Custom Schedule
        if (rule.isTimeBased()) {
            val active = isTimeRangeActive(rule.scheduleStart, rule.scheduleEnd, now)
            return if (active) {
                BlockDecision(
                    isBlocked = true,
                    reason = BlockReason.CUSTOM_SCHEDULE,
                    statusText = "Locked until ${rule.scheduleEnd} (${rule.scheduleStart}-${rule.scheduleEnd})",
                    unlockHint = "Automatically unlocks at ${rule.scheduleEnd}"
                )
            } else {
                BlockDecision(
                    isBlocked = false,
                    reason = BlockReason.CUSTOM_SCHEDULE,
                    statusText = "Allowed until ${rule.scheduleStart} (${rule.scheduleStart}-${rule.scheduleEnd})",
                    unlockHint = "Automatically locks at ${rule.scheduleStart}"
                )
            }
        }

        // 4. Night Focus Lock (8:00 PM - 8:00 AM) for participating manual apps
        val nightActive = isNightFocusActive(now)
        if (nightActive && rule.nightFocusEnabled) {
            return BlockDecision(
                isBlocked = true,
                reason = BlockReason.NIGHT_FOCUS_LOCK,
                statusText = "Night Focus Locked until 8:00 AM",
                unlockHint = "Automatically opens for timed control at 8:00 AM"
            )
        }

        // 5. Active Daytime Timed Research / Quota Session (8:00 AM - 8:00 PM)
        if (!nightActive && (rule.allowTimedResearch || rule.maxSessionsPerDay > 0) &&
            rule.researchSessionActive && rule.researchSessionExpiresAt > now.timeInMillis
        ) {
            val rem = formatRemainingDuration(rule.researchSessionExpiresAt, now.timeInMillis)
            val quotaNote = if (rule.maxSessionsPerDay > 0) {
                val used = getEffectiveSessionsUsedToday(rule, now)
                " • $used/${rule.maxSessionsPerDay}"
            } else ""
            return BlockDecision(
                isBlocked = false,
                reason = BlockReason.RESEARCH_SESSION_ACTIVE,
                statusText = "Session: $rem$quotaNote",
                unlockHint = "Re-blocks automatically when timer ends"
            )
        }

        // 6. Session Quota / Mandatory Cooldown enforcement
        if (rule.maxSessionsPerDay > 0) {
            val usedToday = getEffectiveSessionsUsedToday(rule, now)
            if (usedToday >= rule.maxSessionsPerDay) {
                return BlockDecision(
                    isBlocked = true,
                    reason = BlockReason.DAILY_QUOTA_EXHAUSTED,
                    statusText = "Daily Quota Used ($usedToday/${rule.maxSessionsPerDay} today)",
                    unlockHint = "Resets automatically tomorrow"
                )
            }
            if (rule.cooldownUntilMillis > now.timeInMillis) {
                val cdRem = formatRemainingDuration(rule.cooldownUntilMillis, now.timeInMillis)
                return BlockDecision(
                    isBlocked = true,
                    reason = BlockReason.COOLDOWN_ACTIVE,
                    statusText = "Cooldown: $cdRem",
                    unlockHint = "Mandatory cooldown active before next session"
                )
            }
        }

        // 7. Standard Manual Toggle state
        return if (rule.enabled) {
            val hint = when {
                rule.maxSessionsPerDay > 0 -> {
                    val used = getEffectiveSessionsUsedToday(rule, now)
                    "Quota Ready ($used/${rule.maxSessionsPerDay} • ${rule.sessionDurationMinutes}m)"
                }
                rule.allowTimedResearch -> "Blocked (Tap UNLOCK to Research)"
                else -> "Manual: Blocked (ON)"
            }
            BlockDecision(
                isBlocked = true,
                reason = BlockReason.MANUAL_ENABLED,
                statusText = hint,
                unlockHint = "Blocked by Manual rule"
            )
        } else {
            val pauseTag = if (rule.urgePauseEnabled) " • Urge Pause" else ""
            BlockDecision(
                isBlocked = false,
                reason = BlockReason.MANUAL_ENABLED,
                statusText = "Manual: Allowed (OFF)$pauseTag"
            )
        }
    }
}
