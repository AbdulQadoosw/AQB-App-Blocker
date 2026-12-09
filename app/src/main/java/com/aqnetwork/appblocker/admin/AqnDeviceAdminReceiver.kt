package com.aqnetwork.appblocker.admin

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import com.aqnetwork.appblocker.data.AppRuleRepository
import com.aqnetwork.appblocker.model.SettingsTamperGuard

/**
 * Device Administrator receiver providing Android-level Anti-Uninstall protection.
 */
class AqnDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
    }

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        AppRuleRepository.initialize(context.applicationContext)
        val lockActive = SettingsTamperGuard.shouldEnforceTamperLock(
            rules = AppRuleRepository.getAllRulesSnapshot(),
            protectionEnabled = AppRuleRepository.isProtectionEnabled(),
            settingsGuardEnabled = AppRuleRepository.isSettingsGuardEnabled()
        )
        return if (lockActive) {
            "AQN App Blocker protection locks are currently ACTIVE. Deactivating Device Admin weakens uninstall protection."
        } else {
            "Deactivating AQN App Blocker Guard will allow the app to be uninstalled."
        }
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
    }

    companion object {
        fun getComponentName(context: Context): ComponentName {
            return ComponentName(context.applicationContext, AqnDeviceAdminReceiver::class.java)
        }

        fun isAdminActive(context: Context): Boolean {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                ?: return false
            return dpm.isAdminActive(getComponentName(context))
        }

        fun createEnableAdminIntent(context: Context): Intent {
            return Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, getComponentName(context))
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Enable Device Admin Guard to prevent accidental or unauthorized uninstallation of AQN App Blocker during active focus rules."
                )
            }
        }
    }
}
