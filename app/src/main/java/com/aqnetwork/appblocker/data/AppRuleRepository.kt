package com.aqnetwork.appblocker.data

import android.content.Context
import android.content.SharedPreferences
import com.aqnetwork.appblocker.model.AppRule
import com.aqnetwork.appblocker.model.BlockDecision
import com.aqnetwork.appblocker.model.BlockMode
import com.aqnetwork.appblocker.model.RuleActionResult
import com.aqnetwork.appblocker.model.RuleEngine
import com.aqnetwork.appblocker.model.ScheduleManager
import com.aqnetwork.appblocker.model.UrgeSurfingTracker
import com.aqnetwork.appblocker.scanner.InstalledAppsScanner
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

/**
 * Persistent SharedPreferences repository wrapping [RuleEngine] and v2.1 productivity state.
 * Uses concrete Array<AppRule> deserialization + synchronous commit() + redundant backup JSON.
 */
object AppRuleRepository {

    private const val PREFS_NAME = "aqn_app_blocker_v2_prefs"
    private const val KEY_RULES_JSON = "app_rules_json"
    private const val KEY_RULES_BACKUP_JSON = "app_rules_backup_json"
    private const val KEY_INITIAL_SEEDED = "initial_presets_seeded_v1"
    private const val KEY_PROTECTION_ENABLED = "protection_enabled"
    private const val KEY_SETTINGS_GUARD_ENABLED = "settings_guard_enabled"
    private const val KEY_SHIELD_PERMANENTLY_LOCKED = "shield_permanently_locked"
    private const val KEY_BLOCK_SHORTS_REELS = "block_shorts_reels"
    private const val KEY_FOCUS_LAUNCHER_ENABLED = "focus_launcher_enabled"
    private const val KEY_METRICS_DATE = "metrics_date"
    private const val KEY_URGES_RESISTED = "urges_resisted_today"
    private const val KEY_SHORTS_BLOCKED = "shorts_blocked_today"
    private const val KEY_GLOBAL_GOAL_GATE_ENABLED = "global_goal_gate_enabled"
    private const val KEY_GOAL_AUTO_OPEN = "goal_gate_auto_open"
    private const val KEY_USER_GOAL_STATEMENT = "user_goal_statement"
    private const val DEFAULT_GOAL_STATEMENT = "Grow my career, skills, and daily focus"

    private val gson = Gson()
    private val engine = RuleEngine()
    private val urgeTracker = UrgeSurfingTracker()

    private var prefs: SharedPreferences? = null

    private val _allRulesFlow = MutableStateFlow<List<AppRule>>(emptyList())
    val allRulesFlow: StateFlow<List<AppRule>> = _allRulesFlow.asStateFlow()

    private val _visibleRulesFlow = MutableStateFlow<List<AppRule>>(emptyList())
    val visibleRulesFlow: StateFlow<List<AppRule>> = _visibleRulesFlow.asStateFlow()

    private val _protectionEnabledFlow = MutableStateFlow(true)
    val protectionEnabledFlow: StateFlow<Boolean> = _protectionEnabledFlow.asStateFlow()

    private val _settingsGuardEnabledFlow = MutableStateFlow(true)
    val settingsGuardEnabledFlow: StateFlow<Boolean> = _settingsGuardEnabledFlow.asStateFlow()

    private val _shieldPermanentlyLockedFlow = MutableStateFlow(false)
    val shieldPermanentlyLockedFlow: StateFlow<Boolean> = _shieldPermanentlyLockedFlow.asStateFlow()

    private val _blockShortsAndReelsFlow = MutableStateFlow(true)
    val blockShortsAndReelsFlow: StateFlow<Boolean> = _blockShortsAndReelsFlow.asStateFlow()

    private val _focusLauncherEnabledFlow = MutableStateFlow(false)
    val focusLauncherEnabledFlow: StateFlow<Boolean> = _focusLauncherEnabledFlow.asStateFlow()

    private val _urgesResistedTodayFlow = MutableStateFlow(0)
    val urgesResistedTodayFlow: StateFlow<Int> = _urgesResistedTodayFlow.asStateFlow()

    private val _shortsBlockedTodayFlow = MutableStateFlow(0)
    val shortsBlockedTodayFlow: StateFlow<Int> = _shortsBlockedTodayFlow.asStateFlow()

    private val _globalGoalGateEnabledFlow = MutableStateFlow(true)
    val globalGoalGateEnabledFlow: StateFlow<Boolean> = _globalGoalGateEnabledFlow.asStateFlow()

    private val _goalGateAutoOpenFlow = MutableStateFlow(true)
    val goalGateAutoOpenFlow: StateFlow<Boolean> = _goalGateAutoOpenFlow.asStateFlow()

    private val _userGoalStatementFlow = MutableStateFlow(DEFAULT_GOAL_STATEMENT)
    val userGoalStatementFlow: StateFlow<String> = _userGoalStatementFlow.asStateFlow()

    @Synchronized
    fun initialize(context: Context) {
        if (prefs != null) return
        val appCtx = context.applicationContext
        val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp

        val permLocked = sp.getBoolean(KEY_SHIELD_PERMANENTLY_LOCKED, false)
        _shieldPermanentlyLockedFlow.value = permLocked
        _protectionEnabledFlow.value = if (permLocked) true else sp.getBoolean(KEY_PROTECTION_ENABLED, true)
        _settingsGuardEnabledFlow.value = if (permLocked) true else sp.getBoolean(KEY_SETTINGS_GUARD_ENABLED, true)
        _blockShortsAndReelsFlow.value = sp.getBoolean(KEY_BLOCK_SHORTS_REELS, true)
        _focusLauncherEnabledFlow.value = sp.getBoolean(KEY_FOCUS_LAUNCHER_ENABLED, false)
        _globalGoalGateEnabledFlow.value = sp.getBoolean(KEY_GLOBAL_GOAL_GATE_ENABLED, true)
        _goalGateAutoOpenFlow.value = sp.getBoolean(KEY_GOAL_AUTO_OPEN, true)
        _userGoalStatementFlow.value = sp.getString(KEY_USER_GOAL_STATEMENT, DEFAULT_GOAL_STATEMENT)
            ?.takeIf { it.isNotBlank() } ?: DEFAULT_GOAL_STATEMENT

        syncMetricsDateIfNeeded(sp)

        val primaryJson = sp.getString(KEY_RULES_JSON, null)
        val backupJson = sp.getString(KEY_RULES_BACKUP_JSON, null)
        val loadedRules = parseRulesJsonSafe(primaryJson)
            ?: parseRulesJsonSafe(backupJson)

        if (loadedRules != null) {
            engine.replaceAll(loadedRules)
            if (parseRulesJsonSafe(primaryJson) == null && loadedRules.isNotEmpty()) {
                persistCurrentState()
            } else {
                publishFlows()
            }
        }

        if (!sp.getBoolean(KEY_INITIAL_SEEDED, false)) {
            val installedPkgs = InstalledAppsScanner.getInstalledPackageSet(appCtx)
            engine.seedInstalledNightFocusPresets(installedPkgs)
            sp.edit().putBoolean(KEY_INITIAL_SEEDED, true).commit()
            persistCurrentState()
        } else if (loadedRules == null) {
            publishFlows()
        }
    }

    private fun syncMetricsDateIfNeeded(sp: SharedPreferences) {
        val today = ScheduleManager.todayDateString()
        val storedDate = sp.getString(KEY_METRICS_DATE, "")
        if (storedDate != today) {
            sp.edit()
                .putString(KEY_METRICS_DATE, today)
                .putInt(KEY_URGES_RESISTED, 0)
                .putInt(KEY_SHORTS_BLOCKED, 0)
                .commit()
            _urgesResistedTodayFlow.value = 0
            _shortsBlockedTodayFlow.value = 0
        } else {
            _urgesResistedTodayFlow.value = sp.getInt(KEY_URGES_RESISTED, 0)
            _shortsBlockedTodayFlow.value = sp.getInt(KEY_SHORTS_BLOCKED, 0)
        }
    }

    private fun parseRulesJsonSafe(json: String?): List<AppRule>? {
        if (json.isNullOrBlank()) return null
        return try {
            val arr = gson.fromJson(json, Array<AppRule>::class.java) ?: return null
            arr.filter { !it.packageName.isNullOrBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun isProtectionEnabled(): Boolean = _shieldPermanentlyLockedFlow.value || _protectionEnabledFlow.value

    fun isSettingsGuardEnabled(): Boolean = _shieldPermanentlyLockedFlow.value || _settingsGuardEnabledFlow.value

    fun isShieldPermanentlyLocked(): Boolean = _shieldPermanentlyLockedFlow.value

    fun isBlockShortsAndReelsEnabled(): Boolean = _blockShortsAndReelsFlow.value

    fun isFocusLauncherEnabled(): Boolean = _focusLauncherEnabledFlow.value

    fun isGlobalGoalGateEnabled(): Boolean = _globalGoalGateEnabledFlow.value

    fun isGoalGateAutoOpen(): Boolean = _goalGateAutoOpenFlow.value

    fun getUserGoalStatement(): String = _userGoalStatementFlow.value

    /**
     * Permanently locks Shield Protection & Anti-Tamper Guard ON. Irreversible!
     */
    fun lockShieldPermanently() {
        prefs?.edit()
            ?.putBoolean(KEY_SHIELD_PERMANENTLY_LOCKED, true)
            ?.putBoolean(KEY_PROTECTION_ENABLED, true)
            ?.putBoolean(KEY_SETTINGS_GUARD_ENABLED, true)
            ?.commit()
        _shieldPermanentlyLockedFlow.value = true
        _protectionEnabledFlow.value = true
        _settingsGuardEnabledFlow.value = true
    }

    fun setProtectionEnabled(enabled: Boolean): Boolean {
        if (!enabled && _shieldPermanentlyLockedFlow.value) return false
        prefs?.edit()?.putBoolean(KEY_PROTECTION_ENABLED, enabled)?.commit()
        _protectionEnabledFlow.value = enabled
        return true
    }

    fun setSettingsGuardEnabled(enabled: Boolean): Boolean {
        if (!enabled && _shieldPermanentlyLockedFlow.value) return false
        prefs?.edit()?.putBoolean(KEY_SETTINGS_GUARD_ENABLED, enabled)?.commit()
        _settingsGuardEnabledFlow.value = enabled
        return true
    }

    fun setBlockShortsAndReelsEnabled(enabled: Boolean): Boolean {
        if (!enabled && _shieldPermanentlyLockedFlow.value && ScheduleManager.isNightFocusActive()) {
            return false
        }
        prefs?.edit()?.putBoolean(KEY_BLOCK_SHORTS_REELS, enabled)?.commit()
        _blockShortsAndReelsFlow.value = enabled
        return true
    }

    fun setFocusLauncherEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_FOCUS_LAUNCHER_ENABLED, enabled)?.commit()
        _focusLauncherEnabledFlow.value = enabled
    }

    fun setGlobalGoalGateEnabled(enabled: Boolean): Boolean {
        if (!enabled && _shieldPermanentlyLockedFlow.value && ScheduleManager.isNightFocusActive()) {
            return false
        }
        prefs?.edit()?.putBoolean(KEY_GLOBAL_GOAL_GATE_ENABLED, enabled)?.commit()
        _globalGoalGateEnabledFlow.value = enabled
        return true
    }

    fun setGoalGateAutoOpen(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_GOAL_AUTO_OPEN, enabled)?.commit()
        _goalGateAutoOpenFlow.value = enabled
    }

    fun setUserGoalStatement(goal: String) {
        val cleaned = goal.trim().takeIf { it.isNotEmpty() } ?: DEFAULT_GOAL_STATEMENT
        prefs?.edit()?.putString(KEY_USER_GOAL_STATEMENT, cleaned)?.commit()
        _userGoalStatementFlow.value = cleaned
    }

    fun hasValidUrgePass(packageName: String?, nowMs: Long = System.currentTimeMillis()): Boolean {
        return urgeTracker.hasValidPass(packageName, nowMs)
    }

    fun grantUrgePass(packageName: String, nowMs: Long = System.currentTimeMillis()) {
        urgeTracker.grantTemporaryPass(packageName, nowMs)
    }

    fun recordUrgeResisted() {
        val sp = prefs ?: return
        syncMetricsDateIfNeeded(sp)
        val next = _urgesResistedTodayFlow.value + 1
        sp.edit().putInt(KEY_URGES_RESISTED, next).commit()
        _urgesResistedTodayFlow.value = next
    }

    fun recordShortVideoBlocked() {
        val sp = prefs ?: return
        syncMetricsDateIfNeeded(sp)
        val next = _shortsBlockedTodayFlow.value + 1
        sp.edit().putInt(KEY_SHORTS_BLOCKED, next).commit()
        _shortsBlockedTodayFlow.value = next
    }

    fun evaluatePackageNow(packageName: String?, now: Calendar = Calendar.getInstance()): BlockDecision {
        return engine.evaluatePackageNow(packageName, now)
    }

    fun getRuleByPackage(packageName: String): AppRule? {
        return engine.findByPackage(packageName)
    }

    fun getAllRulesSnapshot(): List<AppRule> {
        return engine.getAllRules()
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
        category: String = AppRule.CATEGORY_CUSTOM
    ): RuleActionResult {
        val result = engine.addOrUpdateRule(
            packageName = packageName,
            appName = appName,
            mode = mode,
            scheduleStart = scheduleStart,
            scheduleEnd = scheduleEnd,
            enabled = enabled,
            nightFocusEnabled = nightFocusEnabled,
            allowTimedResearch = allowTimedResearch,
            hiddenOnLauncher = hiddenOnLauncher,
            urgePauseEnabled = urgePauseEnabled,
            maxSessionsPerDay = maxSessionsPerDay,
            sessionDurationMinutes = sessionDurationMinutes,
            cooldownMinutes = cooldownMinutes,
            category = category
        )
        if (result.success) persistCurrentState()
        return result
    }

    fun toggleRule(packageName: String): RuleActionResult {
        val result = engine.toggleRule(packageName)
        if (result.success) persistCurrentState()
        return result
    }

    fun startResearchSession(packageName: String, durationMinutes: Int): RuleActionResult {
        val result = engine.startResearchSession(packageName, durationMinutes)
        if (result.success) persistCurrentState()
        return result
    }

    fun removeRule(packageName: String): RuleActionResult {
        val result = engine.removeRule(packageName)
        if (result.success) persistCurrentState()
        return result
    }

    fun checkAndSyncTimeLimits(now: Calendar = Calendar.getInstance()): Boolean {
        prefs?.let { syncMetricsDateIfNeeded(it) }
        val changed = engine.expireTimeLimits(now)
        if (changed) {
            persistCurrentState()
        } else {
            publishFlows()
        }
        return changed
    }

    fun resyncInstalledPresets(context: Context): Int {
        val installedPkgs = InstalledAppsScanner.getInstalledPackageSet(context)
        val count = engine.seedInstalledNightFocusPresets(installedPkgs)
        if (count > 0) persistCurrentState()
        return count
    }

    private fun persistCurrentState() {
        val all = engine.getAllRules()
        val json = gson.toJson(all.toTypedArray())
        prefs?.edit()
            ?.putString(KEY_RULES_JSON, json)
            ?.putString(KEY_RULES_BACKUP_JSON, json)
            ?.commit()
        publishFlows()
    }

    private fun publishFlows() {
        _allRulesFlow.value = engine.getAllRules()
        _visibleRulesFlow.value = engine.getVisibleRulesForUi()
    }
}
