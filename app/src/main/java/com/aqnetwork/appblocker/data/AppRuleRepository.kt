package com.aqnetwork.appblocker.data

import android.content.Context
import android.content.SharedPreferences
import com.aqnetwork.appblocker.model.AppRule
import com.aqnetwork.appblocker.model.BlockDecision
import com.aqnetwork.appblocker.model.BlockMode
import com.aqnetwork.appblocker.model.RuleActionResult
import com.aqnetwork.appblocker.model.RuleEngine
import com.aqnetwork.appblocker.scanner.InstalledAppsScanner
import com.google.gson.Gson
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

/**
 * Persistent SharedPreferences repository wrapping [RuleEngine].
 *
 * Uses concrete Array<AppRule> deserialization (immune to R8 generic TypeToken erasure),
 * synchronous commit(), and redundant backup storage so rules NEVER vanish across
 * screen locks, Doze, offline transitions, or device reboots.
 */
object AppRuleRepository {

    private const val PREFS_NAME = "aqn_app_blocker_v2_prefs"
    private const val KEY_RULES_JSON = "app_rules_json"
    private const val KEY_RULES_BACKUP_JSON = "app_rules_backup_json"
    private const val KEY_INITIAL_SEEDED = "initial_presets_seeded_v1"
    private const val KEY_PROTECTION_ENABLED = "protection_enabled"
    private const val KEY_SETTINGS_GUARD_ENABLED = "settings_guard_enabled"

    private val gson = Gson()
    private val engine = RuleEngine()

    private var prefs: SharedPreferences? = null

    private val _allRulesFlow = MutableStateFlow<List<AppRule>>(emptyList())
    val allRulesFlow: StateFlow<List<AppRule>> = _allRulesFlow.asStateFlow()

    private val _visibleRulesFlow = MutableStateFlow<List<AppRule>>(emptyList())
    val visibleRulesFlow: StateFlow<List<AppRule>> = _visibleRulesFlow.asStateFlow()

    private val _protectionEnabledFlow = MutableStateFlow(true)
    val protectionEnabledFlow: StateFlow<Boolean> = _protectionEnabledFlow.asStateFlow()

    private val _settingsGuardEnabledFlow = MutableStateFlow(true)
    val settingsGuardEnabledFlow: StateFlow<Boolean> = _settingsGuardEnabledFlow.asStateFlow()

    @Synchronized
    fun initialize(context: Context) {
        if (prefs != null) return
        val appCtx = context.applicationContext
        val sp = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp

        _protectionEnabledFlow.value = sp.getBoolean(KEY_PROTECTION_ENABLED, true)
        _settingsGuardEnabledFlow.value = sp.getBoolean(KEY_SETTINGS_GUARD_ENABLED, true)

        val primaryJson = sp.getString(KEY_RULES_JSON, null)
        val backupJson = sp.getString(KEY_RULES_BACKUP_JSON, null)
        val loadedRules = parseRulesJsonSafe(primaryJson)
            ?: parseRulesJsonSafe(backupJson)

        if (loadedRules != null) {
            engine.replaceAll(loadedRules)
            // Repair primary if it came from backup
            if (parseRulesJsonSafe(primaryJson) == null && loadedRules.isNotEmpty()) {
                persistCurrentState()
            } else {
                publishFlows()
            }
        }

        // First launch (or recovery if never successfully seeded yet)
        if (!sp.getBoolean(KEY_INITIAL_SEEDED, false)) {
            val installedPkgs = InstalledAppsScanner.getInstalledPackageSet(appCtx)
            engine.seedInstalledNightFocusPresets(installedPkgs)
            sp.edit().putBoolean(KEY_INITIAL_SEEDED, true).commit()
            persistCurrentState()
        } else if (loadedRules == null) {
            // Do NOT overwrite stored JSON if both failed to parse; only publish current memory
            publishFlows()
        }
    }

    private fun parseRulesJsonSafe(json: String?): List<AppRule>? {
        if (json.isNullOrBlank()) return null
        return try {
            // Concrete Array<AppRule> class avoids Java generic TypeToken erasure under R8
            val arr = gson.fromJson(json, Array<AppRule>::class.java) ?: return null
            arr.filter { !it.packageName.isNullOrBlank() }
        } catch (_: Exception) {
            null
        }
    }

    fun isProtectionEnabled(): Boolean = _protectionEnabledFlow.value

    fun isSettingsGuardEnabled(): Boolean = _settingsGuardEnabledFlow.value

    fun setProtectionEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_PROTECTION_ENABLED, enabled)?.commit()
        _protectionEnabledFlow.value = enabled
    }

    fun setSettingsGuardEnabled(enabled: Boolean) {
        prefs?.edit()?.putBoolean(KEY_SETTINGS_GUARD_ENABLED, enabled)?.commit()
        _settingsGuardEnabledFlow.value = enabled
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
