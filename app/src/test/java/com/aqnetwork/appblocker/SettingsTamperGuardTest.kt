package com.aqnetwork.appblocker

import com.aqnetwork.appblocker.model.AppRule
import com.aqnetwork.appblocker.model.BlockMode
import com.aqnetwork.appblocker.model.SettingsTamperGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class SettingsTamperGuardTest {

    private fun calAt(hour: Int, minute: Int = 0): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 8)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    private val permanentRule = AppRule(
        id = "perm_1",
        packageName = "com.instagram.android",
        appName = "Instagram",
        mode = BlockMode.PERMANENT,
        hidden = true,
        locked = true,
        enabled = true
    )

    @Test
    fun normalSettingsAndAccessibilityOverviewList_areAllowedWithoutFalsePositives() {
        val wifiDecision = SettingsTamperGuard.inspectWindowTexts(
            foregroundPackage = "com.android.settings",
            windowTexts = listOf("Network & internet", "Wi-Fi", "Connected to Office_5G", "Bluetooth", "Date & time"),
            rules = listOf(permanentRule),
            protectionEnabled = true,
            settingsGuardEnabled = true,
            now = calAt(14, 0)
        )
        assertFalse(wifiDecision.shouldBlock)
        assertEquals(SettingsTamperGuard.TamperType.NONE, wifiDecision.tamperType)

        // Opening Settings -> Accessibility main list showing "Accessibility" & "AQN App Blocker Shield" should NOT lock out Settings!
        val accessibilityMenuDecision = SettingsTamperGuard.inspectWindowTexts(
            foregroundPackage = "com.android.settings",
            windowTexts = listOf("Accessibility", "Downloaded apps", "AQN App Blocker Shield", "On", "TalkBack", "Off"),
            rules = listOf(permanentRule),
            protectionEnabled = true,
            settingsGuardEnabled = true,
            now = calAt(21, 0)
        )
        assertFalse(accessibilityMenuDecision.shouldBlock)
    }

    @Test
    fun forceStopAndAccessibilityDetailToggleForSelf_areBlockedDuringActiveLock() {
        val forceStopDecision = SettingsTamperGuard.inspectWindowTexts(
            foregroundPackage = "com.android.settings",
            windowTexts = listOf("App info", "AQN App Blocker", "Open", "Uninstall", "Force stop"),
            rules = listOf(permanentRule),
            protectionEnabled = true,
            settingsGuardEnabled = true,
            now = calAt(14, 0)
        )
        assertTrue(forceStopDecision.shouldBlock)
        assertEquals(SettingsTamperGuard.TamperType.SELF_APP_OR_SERVICE_TAMPER, forceStopDecision.tamperType)

        val accessibilityDetailDecision = SettingsTamperGuard.inspectWindowTexts(
            foregroundPackage = "com.android.settings",
            windowTexts = listOf("Accessibility", "AQN App Blocker Shield", "Use AQN App Blocker Shield", "On"),
            rules = emptyList(),
            protectionEnabled = true,
            settingsGuardEnabled = true,
            now = calAt(21, 0) // Night Focus active
        )
        assertTrue(accessibilityDetailDecision.shouldBlock)
        assertEquals(SettingsTamperGuard.TamperType.SELF_APP_OR_SERVICE_TAMPER, accessibilityDetailDecision.tamperType)
    }

    @Test
    fun deviceAdminAndUninstallPrompts_areBlockedDuringActiveLock() {
        val adminDecision = SettingsTamperGuard.inspectWindowTexts(
            foregroundPackage = "com.android.settings",
            windowTexts = listOf("Device admin app", "AQN App Blocker Guard", "Deactivate this device admin app"),
            rules = listOf(permanentRule),
            protectionEnabled = true,
            settingsGuardEnabled = true,
            now = calAt(14, 0)
        )
        assertTrue(adminDecision.shouldBlock)
        assertEquals(SettingsTamperGuard.TamperType.DEVICE_ADMIN_TAMPER, adminDecision.tamperType)

        val uninstallDecision = SettingsTamperGuard.inspectWindowTexts(
            foregroundPackage = "com.google.android.packageinstaller",
            windowTexts = listOf("AQN App Blocker", "Do you want to uninstall this app?", "Cancel", "OK"),
            rules = listOf(permanentRule),
            protectionEnabled = true,
            settingsGuardEnabled = true,
            now = calAt(14, 0)
        )
        assertTrue(uninstallDecision.shouldBlock)
        assertEquals(SettingsTamperGuard.TamperType.UNINSTALL_ATTEMPT, uninstallDecision.tamperType)
    }

    @Test
    fun clockTamperingDetailPage_isBlockedDuringNightFocusOrScheduledWindow() {
        val dateTamper = SettingsTamperGuard.inspectWindowTexts(
            foregroundPackage = "com.android.settings",
            windowTexts = listOf("Date & time", "Set time automatically", "Set time zone automatically"),
            rules = emptyList(),
            protectionEnabled = true,
            settingsGuardEnabled = true,
            now = calAt(22, 0)
        )
        assertTrue(dateTamper.shouldBlock)
        assertEquals(SettingsTamperGuard.TamperType.DATE_TIME_CLOCK_TAMPER, dateTamper.tamperType)
    }

    @Test
    fun whenNoLocksActiveInDaytime_settingsManagementIsAllowed() {
        val manualOff = AppRule(
            id = "m1",
            packageName = "com.instagram.android",
            appName = "Instagram",
            mode = BlockMode.MANUAL,
            enabled = false
        )
        val decision = SettingsTamperGuard.inspectWindowTexts(
            foregroundPackage = "com.android.settings",
            windowTexts = listOf("App info", "AQN App Blocker", "Force stop", "Uninstall"),
            rules = listOf(manualOff),
            protectionEnabled = true,
            settingsGuardEnabled = true,
            now = calAt(14, 0)
        )
        assertFalse(decision.shouldBlock)
    }

    @Test
    fun permanentShieldLock_enforcesAntiTamperEvenWithNoRulesAndDaytime() {
        assertTrue(
            SettingsTamperGuard.shouldEnforceTamperLock(
                rules = emptyList(),
                protectionEnabled = true,
                settingsGuardEnabled = false,
                isShieldPermanentlyLocked = true,
                now = calAt(14, 0)
            )
        )

        val forceStopDuringPermanentLock = SettingsTamperGuard.inspectWindowTexts(
            foregroundPackage = "com.android.settings",
            windowTexts = listOf("App info", "AQN App Blocker", "Force stop", "Uninstall"),
            rules = emptyList(),
            protectionEnabled = true,
            settingsGuardEnabled = true,
            isShieldPermanentlyLocked = true,
            now = calAt(14, 0)
        )
        assertTrue(forceStopDuringPermanentLock.shouldBlock)
        assertEquals(
            SettingsTamperGuard.TamperType.SELF_APP_OR_SERVICE_TAMPER,
            forceStopDuringPermanentLock.tamperType
        )
    }
}
