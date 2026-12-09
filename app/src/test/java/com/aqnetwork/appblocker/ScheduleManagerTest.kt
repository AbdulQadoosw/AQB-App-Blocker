package com.aqnetwork.appblocker

import com.aqnetwork.appblocker.model.AppRule
import com.aqnetwork.appblocker.model.BlockMode
import com.aqnetwork.appblocker.model.BlockReason
import com.aqnetwork.appblocker.model.ScheduleManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class ScheduleManagerTest {

    private fun calAt(hour: Int, minute: Int = 0, second: Int = 0): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 8)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, second)
            set(Calendar.MILLISECOND, 0)
        }
    }

    @Test
    fun nightFocus_blocks8PmTo8AmStrictly() {
        assertFalse(ScheduleManager.isNightFocusActive(calAt(19, 59)))
        assertTrue(ScheduleManager.isNightFocusActive(calAt(20, 0)))
        assertTrue(ScheduleManager.isNightFocusActive(calAt(23, 59)))
        assertTrue(ScheduleManager.isNightFocusActive(calAt(2, 30)))
        assertTrue(ScheduleManager.isNightFocusActive(calAt(7, 59)))
        assertFalse(ScheduleManager.isNightFocusActive(calAt(8, 0)))
        assertFalse(ScheduleManager.isNightFocusActive(calAt(13, 0)))
    }

    @Test
    fun customSchedule_handlesOvernightAndSameDayWindows() {
        // Overnight: 20:00 -> 12:00
        assertTrue(ScheduleManager.isTimeRangeActive("20:00", "12:00", calAt(21, 0)))
        assertTrue(ScheduleManager.isTimeRangeActive("20:00", "12:00", calAt(3, 0)))
        assertTrue(ScheduleManager.isTimeRangeActive("20:00", "12:00", calAt(10, 30)))
        assertFalse(ScheduleManager.isTimeRangeActive("20:00", "12:00", calAt(14, 0)))
        assertFalse(ScheduleManager.isTimeRangeActive("20:00", "12:00", calAt(19, 30)))

        // Daytime: 09:00 -> 17:00
        assertTrue(ScheduleManager.isTimeRangeActive("09:00", "17:00", calAt(11, 0)))
        assertTrue(ScheduleManager.isTimeRangeActive("09:00", "17:00", calAt(16, 59)))
        assertFalse(ScheduleManager.isTimeRangeActive("09:00", "17:00", calAt(17, 0)))
        assertFalse(ScheduleManager.isTimeRangeActive("09:00", "17:00", calAt(8, 59)))
    }

    @Test
    fun timeFormatValidation_rejectsInvalidStrings() {
        assertTrue(ScheduleManager.isValidTimeFormat("20:00"))
        assertTrue(ScheduleManager.isValidTimeFormat("8:05"))
        assertFalse(ScheduleManager.isValidTimeFormat("24:00"))
        assertFalse(ScheduleManager.isValidTimeFormat("12:60"))
        assertFalse(ScheduleManager.isValidTimeFormat("abc"))
        assertFalse(ScheduleManager.isValidTimeFormat(""))
    }

    @Test
    fun researchSessionExpiration_neverExceeds8Pm() {
        val sevenThirtyPm = calAt(19, 30)
        val expMillis = ScheduleManager.computeResearchExpirationMillis(60, sevenThirtyPm)
        val expCal = Calendar.getInstance().apply { timeInMillis = expMillis }

        assertEquals(20, expCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, expCal.get(Calendar.MINUTE))
    }

    @Test
    fun evaluateRuleBlockState_respectsAllModesAndAllowlist() {
        val permRule = AppRule(
            id = "1",
            packageName = "com.example.distraction",
            appName = "Distraction",
            mode = BlockMode.PERMANENT,
            hidden = true,
            locked = true,
            enabled = true
        )
        val permDecision = ScheduleManager.evaluateRuleBlockState(permRule, calAt(13, 0))
        assertTrue(permDecision.isBlocked)
        assertEquals(BlockReason.PERMANENT_STEALTH, permDecision.reason)

        // Manual rule with enabled=false stays unblocked indefinitely
        val manualOffRule = AppRule(
            id = "2",
            packageName = "com.example.tool",
            appName = "Tool",
            mode = BlockMode.MANUAL,
            enabled = false,
            nightFocusEnabled = false
        )
        assertFalse(ScheduleManager.evaluateRuleBlockState(manualOffRule, calAt(22, 0)).isBlocked)

        // Daytime research session active at 10 AM unblocks, but Night Focus at 9 PM locks it
        val daytime10Am = calAt(10, 0)
        val chromeResearch = AppRule(
            id = "3",
            packageName = "com.android.chrome",
            appName = "Chrome",
            mode = BlockMode.MANUAL,
            enabled = false,
            nightFocusEnabled = true,
            allowTimedResearch = true,
            researchSessionActive = true,
            researchSessionExpiresAt = daytime10Am.timeInMillis + 15 * 60_000L
        )
        val dayDecision = ScheduleManager.evaluateRuleBlockState(chromeResearch, daytime10Am)
        assertFalse(dayDecision.isBlocked)
        assertEquals(BlockReason.RESEARCH_SESSION_ACTIVE, dayDecision.reason)

        val nightDecision = ScheduleManager.evaluateRuleBlockState(chromeResearch, calAt(21, 0))
        assertTrue(nightDecision.isBlocked)
        assertEquals(BlockReason.NIGHT_FOCUS_LOCK, nightDecision.reason)
    }
}
