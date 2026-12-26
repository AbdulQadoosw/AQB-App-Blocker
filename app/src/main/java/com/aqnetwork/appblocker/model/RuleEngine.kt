package com.aqnetwork.appblocker.model

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Pure Kotlin state machine governing AppRule validation, Permanent Stealth immutability,
 * Time-Based schedules, Manual toggles, Daytime Timed Research, Session Quotas/Cooldowns,
 * and O(1) lookup caching.
 */
class RuleEngine(initialRules: List<AppRule> = emptyList()) {

    private val lock = Any()
    private val rules: MutableList<AppRule> = initialRules.map { normalizeRule(it) }.toMutableList()
    private var ruleLookup: Map<String, AppRule> = emptyMap()
    private val createdFormat = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    }

    init {
        rebuildCacheLocked()
    }

    /** Protects against null strings or zero defaults when migrating older JSON payloads via Gson. */
    private fun normalizeRule(r: AppRule): AppRule {
        return r.copy(
            scheduleStart = r.scheduleStart ?: "",
            scheduleEnd = r.scheduleEnd ?: "",
            category = r.category ?: AppRule.CATEGORY_CUSTOM,
            createdAt = r.createdAt ?: "",
            lastSessionDate = r.lastSessionDate ?: "",
            sessionDurationMinutes = if (r.sessionDurationMinutes > 0) r.sessionDurationMinutes else 15
        )
    }

    private fun rebuildCacheLocked() {
        ruleLookup = rules.associateBy { it.packageName.trim().lowercase() }
    }

    fun getAllRules(): List<AppRule> = synchronized(lock) { rules.toList() }

    /**
     * Returns only non-stealth rules for dashboard and management UI lists.
     * Permanent Stealth rules remain 100% invisible ("zero visual trace").
     */
    fun getVisibleRulesForUi(): List<AppRule> = synchronized(lock) {
        rules.filter { !it.isPermanentStealth() }
    }

    fun findByPackage(packageName: String): AppRule? = synchronized(lock) {
        ruleLookup[packageName.trim().lowercase()]
    }

    /**
     * Fast O(1) package evaluation invoked by AccessibilityService on foreground app launch.
     */
    fun evaluatePackageNow(
        packageName: String?,
        now: Calendar = Calendar.getInstance()
    ): BlockDecision {
        if (packageName.isNullOrBlank()) {
            return BlockDecision(false, BlockReason.NONE, "No package")
        }
        if (SafeAppsAllowlist.isProtectedPackage(packageName)) {
            return BlockDecision(false, BlockReason.PROTECTED_ALLOWLIST, "Protected 24/7")
        }
        val rule = synchronized(lock) { ruleLookup[packageName.trim().lowercase()] }
            ?: return BlockDecision(false, BlockReason.NONE, "Unlisted")

        return ScheduleManager.evaluateRuleBlockState(rule, now)
    }

    fun addOrUpdateRule(
        packageName: String,
        appName: String,
        mode: BlockMode,
        scheduleStart: String = "",
        scheduleEnd: String = "",
        enabled: Boolean = true,
        nightFocusEnabled: Boolean = false,
        allowTimedResearch: Boolean = false,
        hiddenOnLauncher: Boolean = false,
        urgePauseEnabled: Boolean = false,
        maxSessionsPerDay: Int = 0,
        sessionDurationMinutes: Int = 15,
        cooldownMinutes: Int = 0,
        category: String = AppRule.CATEGORY_CUSTOM,
        now: Calendar = Calendar.getInstance()
    ): RuleActionResult = synchronized(lock) {
        val cleanPkg = packageName.trim().lowercase()
        if (cleanPkg.isBlank() || !cleanPkg.contains(".")) {
            return RuleActionResult(false, "Invalid Android package name.")
        }
        if (SafeAppsAllowlist.isProtectedPackage(cleanPkg)) {
            return RuleActionResult(false, "'$appName' is on the 24/7 Safe Allowlist and cannot be blocked.")
        }

        val cleanName = appName.trim().ifEmpty { cleanPkg }
        val isPerm = mode == BlockMode.PERMANENT
        val isTimed = mode == BlockMode.TIME_BASED
        val safeMaxSessions = if (isPerm || isTimed) 0 else maxSessionsPerDay.coerceIn(0, 20)
        val safeSessionDur = sessionDurationMinutes.coerceIn(1, 120)
        val safeCooldownMins = if (isPerm || isTimed || safeMaxSessions == 0) 0 else cooldownMinutes.coerceIn(0, 720)
        val safeTimedResearch = !isPerm && !isTimed && (allowTimedResearch || safeMaxSessions > 0)

        var normStart = ""
        var normEnd = ""
        if (isTimed) {
            if (!ScheduleManager.isValidTimeFormat(scheduleStart) || !ScheduleManager.isValidTimeFormat(scheduleEnd)) {
                return RuleActionResult(false, "Please enter valid start and end times in 24-hour HH:mm format (e.g. 20:00 and 08:00).")
            }
            normStart = ScheduleManager.normalizeTime(scheduleStart)
            normEnd = ScheduleManager.normalizeTime(scheduleEnd)
        }

        val existingIdx = rules.indexOfFirst { it.packageName.equals(cleanPkg, ignoreCase = true) }
        if (existingIdx != -1) {
            val existing = rules[existingIdx]
            if (existing.isPermanentStealth()) {
                return RuleActionResult(
                    false,
                    "This app is in Permanent Stealth Mode and cannot be viewed, modified, or unblocked."
                )
            }
            val effectiveEnabled = when {
                isPerm -> true
                isTimed -> ScheduleManager.isTimeRangeActive(normStart, normEnd, now)
                safeMaxSessions > 0 -> true
                else -> enabled
            }
            val updated = existing.copy(
                appName = cleanName,
                mode = mode,
                scheduleStart = normStart,
                scheduleEnd = normEnd,
                hidden = isPerm,
                locked = isPerm,
                enabled = effectiveEnabled,
                nightFocusEnabled = if (isPerm || isTimed) false else nightFocusEnabled,
                allowTimedResearch = safeTimedResearch,
                hiddenOnLauncher = isPerm || hiddenOnLauncher,
                urgePauseEnabled = if (isPerm) false else urgePauseEnabled,
                maxSessionsPerDay = safeMaxSessions,
                sessionDurationMinutes = safeSessionDur,
                cooldownMinutes = safeCooldownMins,
                researchSessionActive = false,
                researchSessionExpiresAt = 0L,
                category = category
            )
            rules[existingIdx] = updated
            rebuildCacheLocked()
            return RuleActionResult(true, "Rule updated successfully.", updated)
        }

        val initialEnabled = when {
            isPerm -> true
            isTimed -> ScheduleManager.isTimeRangeActive(normStart, normEnd, now)
            safeMaxSessions > 0 -> true
            else -> enabled
        }

        val created = AppRule(
            id = UUID.randomUUID().toString(),
            packageName = cleanPkg,
            appName = cleanName,
            mode = mode,
            scheduleStart = normStart,
            scheduleEnd = normEnd,
            hidden = isPerm,
            locked = isPerm,
            enabled = initialEnabled,
            nightFocusEnabled = if (isPerm || isTimed) false else nightFocusEnabled,
            allowTimedResearch = safeTimedResearch,
            hiddenOnLauncher = isPerm || hiddenOnLauncher,
            urgePauseEnabled = if (isPerm) false else urgePauseEnabled,
            maxSessionsPerDay = safeMaxSessions,
            sessionDurationMinutes = safeSessionDur,
            cooldownMinutes = safeCooldownMins,
            category = category,
            createdAt = createdFormat.get()?.format(Date(now.timeInMillis)) ?: ""
        )
        rules.add(created)
        rebuildCacheLocked()
        return RuleActionResult(true, "App rule added successfully.", created)
    }

    fun toggleRule(
        packageName: String,
        now: Calendar = Calendar.getInstance()
    ): RuleActionResult = synchronized(lock) {
        val idx = rules.indexOfFirst { it.packageName.equals(packageName.trim(), ignoreCase = true) }
        if (idx == -1) return RuleActionResult(false, "App rule not found.")

        val target = rules[idx]
        if (target.isPermanentStealth()) {
            return RuleActionResult(false, "Permanent Stealth rules are strictly irreversible and cannot be unlocked.")
        }
        if (target.isTimeBased()) {
            val active = ScheduleManager.isTimeRangeActive(target.scheduleStart, target.scheduleEnd, now)
            return if (active) {
                RuleActionResult(false, "Scheduled Lock active (${target.scheduleStart} - ${target.scheduleEnd}). Unlocks automatically at ${target.scheduleEnd}.")
            } else {
                RuleActionResult(false, "Automated schedule (${target.scheduleStart} - ${target.scheduleEnd}). Locks automatically at ${target.scheduleStart}.")
            }
        }
        if (target.nightFocusEnabled && ScheduleManager.isNightFocusActive(now)) {
            return RuleActionResult(false, "Night Focus Active (8:00 PM - 8:00 AM). Locked until 8:00 AM.")
        }

        // If a Timed Research / Quota session is active, toggling locks immediately & triggers cooldown
        if (target.researchSessionActive && target.researchSessionExpiresAt > now.timeInMillis) {
            val cooldownEnd = if (target.cooldownMinutes > 0) {
                now.timeInMillis + (target.cooldownMinutes * 60_000L)
            } else 0L
            val relocked = target.copy(
                enabled = true,
                researchSessionActive = false,
                researchSessionExpiresAt = 0L,
                cooldownUntilMillis = cooldownEnd
            )
            rules[idx] = relocked
            rebuildCacheLocked()
            val cdNote = if (cooldownEnd > 0L) " Cooldown started." else ""
            return RuleActionResult(true, "${target.appName} session ended. App locked.$cdNote", relocked)
        }

        // If daily quota mode is active, user cannot bypass quota with a bare manual toggle
        if (target.maxSessionsPerDay > 0) {
            return RuleActionResult(false, "Use 'Start Session' for quota-limited apps (${target.maxSessionsPerDay}/day max).")
        }

        val toggled = target.copy(
            enabled = !target.enabled,
            researchSessionActive = false,
            researchSessionExpiresAt = 0L
        )
        rules[idx] = toggled
        rebuildCacheLocked()
        val msg = if (toggled.enabled) "${toggled.appName} Blocked (ON)" else "${toggled.appName} Allowed (OFF)"
        return RuleActionResult(true, msg, toggled)
    }

    fun startResearchSession(
        packageName: String,
        durationMinutes: Int,
        now: Calendar = Calendar.getInstance()
    ): RuleActionResult = synchronized(lock) {
        if (ScheduleManager.isNightFocusActive(now)) {
            return RuleActionResult(false, "Night Focus Active (8:00 PM - 8:00 AM). Timed research unlocks at 8:00 AM.")
        }
        val idx = rules.indexOfFirst { it.packageName.equals(packageName.trim(), ignoreCase = true) }
        if (idx == -1) return RuleActionResult(false, "App rule not found.")

        val target = rules[idx]
        if (target.isPermanentStealth() || target.isTimeBased()) {
            return RuleActionResult(false, "Timed research is only available on daytime manual research rules.")
        }

        val today = ScheduleManager.todayDateString(now)
        val usedToday = ScheduleManager.getEffectiveSessionsUsedToday(target, now)
        if (target.maxSessionsPerDay > 0) {
            if (usedToday >= target.maxSessionsPerDay) {
                return RuleActionResult(
                    false,
                    "Daily limit reached ($usedToday/${target.maxSessionsPerDay} sessions used today). Resets tomorrow."
                )
            }
            if (target.cooldownUntilMillis > now.timeInMillis) {
                val rem = ScheduleManager.formatRemainingDuration(target.cooldownUntilMillis, now.timeInMillis)
                return RuleActionResult(
                    false,
                    "Mandatory cooldown active ($rem). Please wait before starting another session."
                )
            }
        }

        val effectiveMinutes = if (target.maxSessionsPerDay > 0 && target.sessionDurationMinutes > 0) {
            durationMinutes.coerceAtMost(target.sessionDurationMinutes)
        } else {
            durationMinutes
        }
        val expiresAt = ScheduleManager.computeResearchExpirationMillis(effectiveMinutes, now)
        val updated = target.copy(
            enabled = false,
            researchSessionActive = true,
            researchSessionExpiresAt = expiresAt,
            sessionsUsedToday = if (target.maxSessionsPerDay > 0) usedToday + 1 else target.sessionsUsedToday,
            lastSessionDate = if (target.maxSessionsPerDay > 0) today else target.lastSessionDate,
            cooldownUntilMillis = 0L
        )
        rules[idx] = updated
        rebuildCacheLocked()
        val expStr = ScheduleManager.formatTimestamp(expiresAt)
        val quotaMsg = if (updated.maxSessionsPerDay > 0) {
            " (${updated.sessionsUsedToday}/${updated.maxSessionsPerDay} today)"
        } else ""
        return RuleActionResult(
            true,
            "${target.appName} unlocked for $effectiveMinutes min until $expStr$quotaMsg.",
            updated
        )
    }

    fun expireTimeLimits(now: Calendar = Calendar.getInstance()): Boolean = synchronized(lock) {
        var changed = false
        val nightActive = ScheduleManager.isNightFocusActive(now)

        for (i in rules.indices) {
            val r = rules[i]
            if (r.researchSessionActive && r.researchSessionExpiresAt > 0L) {
                if (now.timeInMillis >= r.researchSessionExpiresAt || nightActive) {
                    val cooldownEnd = if (r.cooldownMinutes > 0) {
                        now.timeInMillis + (r.cooldownMinutes * 60_000L)
                    } else 0L
                    rules[i] = r.copy(
                        enabled = true,
                        researchSessionActive = false,
                        researchSessionExpiresAt = 0L,
                        cooldownUntilMillis = cooldownEnd
                    )
                    changed = true
                }
            }
            if (r.isTimeBased()) {
                val schedActive = ScheduleManager.isTimeRangeActive(r.scheduleStart, r.scheduleEnd, now)
                if (r.enabled != schedActive) {
                    rules[i] = r.copy(enabled = schedActive)
                    changed = true
                }
            }
        }
        if (changed) rebuildCacheLocked()
        return changed
    }

    fun removeRule(packageName: String): RuleActionResult = synchronized(lock) {
        val idx = rules.indexOfFirst { it.packageName.equals(packageName.trim(), ignoreCase = true) }
        if (idx == -1) return RuleActionResult(false, "App rule not found.")

        val target = rules[idx]
        if (target.isPermanentStealth()) {
            return RuleActionResult(false, "Permanent Stealth rules are irreversible and cannot be deleted.")
        }
        rules.removeAt(idx)
        rebuildCacheLocked()
        return RuleActionResult(true, "${target.appName} removed from block rules.")
    }

    fun seedInstalledNightFocusPresets(
        installedPackageNames: Set<String>,
        now: Calendar = Calendar.getInstance()
    ): Int = synchronized(lock) {
        val existingSet = rules.map { it.packageName.lowercase() }.toHashSet()
        var added = 0
        for (preset in SafeAppsAllowlist.NIGHT_FOCUS_PRESETS) {
            val pkg = preset.packageName.lowercase()
            if (installedPackageNames.contains(pkg) && !existingSet.contains(pkg)) {
                rules.add(
                    AppRule(
                        id = UUID.randomUUID().toString(),
                        packageName = pkg,
                        appName = preset.defaultName,
                        mode = BlockMode.MANUAL,
                        enabled = false,
                        nightFocusEnabled = true,
                        allowTimedResearch = preset.allowTimedResearch,
                        category = preset.category,
                        createdAt = createdFormat.get()?.format(Date(now.timeInMillis)) ?: ""
                    )
                )
                existingSet.add(pkg)
                added++
            }
        }
        if (added > 0) rebuildCacheLocked()
        return added
    }

    fun replaceAll(newRules: List<AppRule>) = synchronized(lock) {
        rules.clear()
        rules.addAll(newRules.map { normalizeRule(it) })
        rebuildCacheLocked()
    }
}
