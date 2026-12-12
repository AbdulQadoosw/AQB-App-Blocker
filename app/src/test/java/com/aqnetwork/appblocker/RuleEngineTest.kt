package com.aqnetwork.appblocker

import com.aqnetwork.appblocker.model.BlockMode
import com.aqnetwork.appblocker.model.BlockReason
import com.aqnetwork.appblocker.model.RuleEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class RuleEngineTest {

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

    @Test
    fun permanentStealthMode_hidesFromUiAndRejectsAllModifications() {
        val engine = RuleEngine()
        val res = engine.addOrUpdateRule(
            packageName = "com.example.stealthapp",
            appName = "Stealth App",
            mode = BlockMode.PERMANENT,
            now = calAt(13, 0)
        )
        assertTrue(res.success)
        assertNotNull(res.updatedRule)
        assertTrue(res.updatedRule!!.hidden)
        assertTrue(res.updatedRule!!.locked)

        // Hidden from visible UI list
        assertEquals(0, engine.getVisibleRulesForUi().size)
        // Still tracked in backend and blocked 24/7
        assertEquals(1, engine.getAllRules().size)
        assertTrue(engine.evaluatePackageNow("com.example.stealthapp", calAt(14, 0)).isBlocked)

        // Rejects toggle, overwrite, and delete
        assertFalse(engine.toggleRule("com.example.stealthapp").success)
        assertFalse(engine.addOrUpdateRule("com.example.stealthapp", "Renamed", BlockMode.MANUAL).success)
        assertFalse(engine.removeRule("com.example.stealthapp").success)
    }

    @Test
    fun safeAllowlist_blocksCannotTargetProtectedApps() {
        val engine = RuleEngine()
        val ytStudioRes = engine.addOrUpdateRule(
            packageName = "com.google.android.apps.youtube.creator",
            appName = "YT Studio",
            mode = BlockMode.PERMANENT
        )
        assertFalse(ytStudioRes.success)

        val chatGptRes = engine.addOrUpdateRule(
            packageName = "com.openai.chatgpt",
            appName = "ChatGPT",
            mode = BlockMode.MANUAL
        )
        assertFalse(chatGptRes.success)
        assertFalse(engine.evaluatePackageNow("com.openai.chatgpt").isBlocked)
    }

    @Test
    fun timeBasedSchedule_rejectsManualToggleAndAutoTransitions() {
        val engine = RuleEngine()
        val res = engine.addOrUpdateRule(
            packageName = "com.example.game",
            appName = "Game",
            mode = BlockMode.TIME_BASED,
            scheduleStart = "20:00",
            scheduleEnd = "12:00",
            now = calAt(10, 0)
        )
        assertTrue(res.success)
        assertTrue(engine.evaluatePackageNow("com.example.game", calAt(21, 0)).isBlocked)
        assertFalse(engine.evaluatePackageNow("com.example.game", calAt(14, 0)).isBlocked)

        // Cannot manually toggle during active schedule window
        assertFalse(engine.toggleRule("com.example.game", calAt(21, 0)).success)
    }

    @Test
    fun manualRuleAndPresetSeeding_respectsDaytimeResearchAndNightFocus() {
        val engine = RuleEngine()
        val seeded = engine.seedInstalledNightFocusPresets(
            setOf("com.android.chrome", "com.instagram.android", "com.openai.chatgpt"),
            now = calAt(10, 0)
        )
        // ChatGPT excluded because it's on SafeAllowlist; Chrome + Instagram seeded
        assertEquals(2, seeded)

        // By default seeded presets allow daytime use (10 AM), while strictly locking during Night Focus (9 PM)
        assertFalse(engine.evaluatePackageNow("com.android.chrome", calAt(10, 0)).isBlocked)
        val nightDecision = engine.evaluatePackageNow("com.android.chrome", calAt(21, 0))
        assertTrue(nightDecision.isBlocked)
        assertEquals(BlockReason.NIGHT_FOCUS_LOCK, nightDecision.reason)

        // Toggle Chrome ON during daytime -> blocked
        assertTrue(engine.toggleRule("com.android.chrome", calAt(10, 0)).success)
        assertTrue(engine.evaluatePackageNow("com.android.chrome", calAt(10, 0)).isBlocked)

        // Cannot start research at 9:00 PM
        assertFalse(engine.startResearchSession("com.android.chrome", 15, calAt(21, 0)).success)

        // Start 15m research at 10:00 AM -> unblocked
        val startRes = engine.startResearchSession("com.android.chrome", 15, calAt(10, 0))
        assertTrue(startRes.success)
        val duringDecision = engine.evaluatePackageNow("com.android.chrome", calAt(10, 5))
        assertFalse(duringDecision.isBlocked)
        assertEquals(BlockReason.RESEARCH_SESSION_ACTIVE, duringDecision.reason)

        // Expire after 15m -> automatically re-blocked
        assertTrue(engine.expireTimeLimits(calAt(10, 16)))
        assertTrue(engine.evaluatePackageNow("com.android.chrome", calAt(10, 16)).isBlocked)
    }
}
