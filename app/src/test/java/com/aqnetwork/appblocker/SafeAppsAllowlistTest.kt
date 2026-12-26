package com.aqnetwork.appblocker

import com.aqnetwork.appblocker.model.SafeAppsAllowlist
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeAppsAllowlistTest {

    @Test
    fun productivityAndSystemApps_areStrictlyProtected() {
        // Self & v1 companion
        assertTrue(SafeAppsAllowlist.isProtectedPackage("com.aqnetwork.appblocker"))
        assertTrue(SafeAppsAllowlist.isProtectedPackage("com.aqnetwork.protector"))

        // YouTube Studio & Gmail
        assertTrue(SafeAppsAllowlist.isProtectedPackage("com.google.android.apps.youtube.creator"))
        assertTrue(SafeAppsAllowlist.isProtectedPackage("com.google.android.gm"))

        // AI Chatbots
        assertTrue(SafeAppsAllowlist.isProtectedPackage("com.openai.chatgpt"))
        assertTrue(SafeAppsAllowlist.isProtectedPackage("com.anthropic.claude"))
        assertTrue(SafeAppsAllowlist.isProtectedPackage("com.google.android.apps.bard"))
        assertTrue(SafeAppsAllowlist.isProtectedPackage("ai.perplexity.app.android"))
        assertTrue(SafeAppsAllowlist.isProtectedPackage("com.deepseek.chat"))
        assertTrue(SafeAppsAllowlist.isProtectedPackage("ai.x.grok"))
        assertTrue(SafeAppsAllowlist.isProtectedPackage("com.microsoft.copilot"))

        // Essential Calling / SMS
        assertTrue(SafeAppsAllowlist.isProtectedPackage("com.google.android.dialer"))
        assertTrue(SafeAppsAllowlist.isProtectedPackage("com.google.android.apps.messaging"))
    }

    @Test
    fun socialAndBrowserApps_areAllowedToBeBlocked() {
        assertFalse(SafeAppsAllowlist.isProtectedPackage("com.whatsapp"))
        assertFalse(SafeAppsAllowlist.isProtectedPackage("com.google.android.youtube"))
        assertFalse(SafeAppsAllowlist.isProtectedPackage("com.instagram.android"))
        assertFalse(SafeAppsAllowlist.isProtectedPackage("com.android.chrome"))
        assertFalse(SafeAppsAllowlist.isProtectedPackage("com.zhiliaoapp.musically"))
    }

    @Test
    fun nightFocusPresets_identifiesResearchCapableApps() {
        val ytPreset = SafeAppsAllowlist.findNightFocusPreset("com.google.android.youtube")
        assertNotNull(ytPreset)
        assertTrue(ytPreset!!.allowTimedResearch)

        val chromePreset = SafeAppsAllowlist.findNightFocusPreset("com.android.chrome")
        assertNotNull(chromePreset)
        assertTrue(chromePreset!!.allowTimedResearch)

        val igPreset = SafeAppsAllowlist.findNightFocusPreset("com.instagram.android")
        assertNotNull(igPreset)
        assertFalse(igPreset!!.allowTimedResearch)

        assertNull(SafeAppsAllowlist.findNightFocusPreset("com.openai.chatgpt"))
    }
}
