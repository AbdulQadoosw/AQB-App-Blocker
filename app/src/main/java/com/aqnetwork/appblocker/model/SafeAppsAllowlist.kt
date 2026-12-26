package com.aqnetwork.appblocker.model

/**
 * Central allowlist & preset registry ensuring essential productivity, AI, creator,
 * and telephony tools are NEVER locked out, while providing curated presets for Night Focus.
 */
object SafeAppsAllowlist {

    data class NightFocusPreset(
        val packageName: String,
        val defaultName: String,
        val category: String,
        val allowTimedResearch: Boolean = false
    )

    /** Essential system / telecom / security packages that can never be blocked. */
    val CORE_PROTECTED_PACKAGES: Set<String> = setOf(
        "com.aqnetwork.appblocker",
        "com.aqnetwork.appblocker.debug",
        "com.aqnetwork.protector",
        "com.aqnetwork.protector.debug",
        "android",
        "com.android.systemui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.contacts",
        "com.google.android.contacts",
        "com.samsung.android.app.contacts",
        "com.android.mms",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.google.android.gms",
        "com.android.vending",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller"
    )

    /** Productivity, creator, email, and AI Chatbot apps protected 24/7. */
    val PRODUCTIVITY_SAFE_PACKAGES: Set<String> = setOf(
        // Email (Gmail)
        "com.google.android.gm",
        // YouTube Creator Studio
        "com.google.android.apps.youtube.creator",
        // AI Chatbots & Assistants
        "com.openai.chatgpt",
        "com.anthropic.claude",
        "com.google.android.apps.bard",
        "ai.perplexity.app.android",
        "com.deepseek.chat",
        "ai.x.grok",
        "com.microsoft.copilot",
        // Dev & Auth Tools
        "com.github.android",
        "com.google.android.apps.authenticator2"
    )

    /** Standard social media, video, and browser packages covered by 8 PM - 8 AM Night Focus. */
    val NIGHT_FOCUS_PRESETS: List<NightFocusPreset> = listOf(
        // Browsers (with optional daytime Timed Research support)
        NightFocusPreset("com.android.chrome", "Google Chrome", AppRule.CATEGORY_BROWSER, allowTimedResearch = true),
        NightFocusPreset("com.sec.android.app.sbrowser", "Samsung Internet", AppRule.CATEGORY_BROWSER, allowTimedResearch = true),
        NightFocusPreset("org.mozilla.firefox", "Firefox", AppRule.CATEGORY_BROWSER, allowTimedResearch = true),
        NightFocusPreset("com.brave.browser", "Brave Browser", AppRule.CATEGORY_BROWSER, allowTimedResearch = true),
        NightFocusPreset("com.opera.browser", "Opera Browser", AppRule.CATEGORY_BROWSER, allowTimedResearch = true),
        NightFocusPreset("com.opera.mini.native", "Opera Mini", AppRule.CATEGORY_BROWSER, allowTimedResearch = true),
        NightFocusPreset("com.microsoft.emmx", "Microsoft Edge", AppRule.CATEGORY_BROWSER, allowTimedResearch = true),
        NightFocusPreset("com.duckduckgo.mobile.android", "DuckDuckGo", AppRule.CATEGORY_BROWSER, allowTimedResearch = true),

        // Video & Streaming (YouTube with daytime Timed Research)
        NightFocusPreset("com.google.android.youtube", "YouTube", AppRule.CATEGORY_VIDEO, allowTimedResearch = true),
        NightFocusPreset("com.netflix.mediaclient", "Netflix", AppRule.CATEGORY_VIDEO),
        NightFocusPreset("com.amazon.avod.thirdpartyclient", "Prime Video", AppRule.CATEGORY_VIDEO),
        NightFocusPreset("com.crunchyroll.crunchyroid", "Crunchyroll", AppRule.CATEGORY_VIDEO),
        NightFocusPreset("tv.twitch.android.app", "Twitch", AppRule.CATEGORY_VIDEO),

        // Social Media
        NightFocusPreset("com.instagram.android", "Instagram", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.facebook.katana", "Facebook", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.facebook.lite", "Facebook Lite", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.facebook.orca", "Messenger", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.zhiliaoapp.musically", "TikTok", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.ss.android.ugc.trill", "TikTok", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.twitter.android", "X (Twitter)", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.instagram.barcelona", "Threads", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.snapchat.android", "Snapchat", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.reddit.frontpage", "Reddit", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.pinterest", "Pinterest", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.discord", "Discord", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.tumblr", "Tumblr", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("org.telegram.messenger", "Telegram", AppRule.CATEGORY_SOCIAL),
        NightFocusPreset("com.quora.android", "Quora", AppRule.CATEGORY_SOCIAL)
    )

    private val presetMap: Map<String, NightFocusPreset> =
        NIGHT_FOCUS_PRESETS.associateBy { it.packageName.lowercase() }

    fun isProtectedPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return true
        val norm = packageName.trim().lowercase()
        return CORE_PROTECTED_PACKAGES.contains(norm) || PRODUCTIVITY_SAFE_PACKAGES.contains(norm)
    }

    fun isProductivitySafeApp(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return PRODUCTIVITY_SAFE_PACKAGES.contains(packageName.trim().lowercase())
    }

    fun findNightFocusPreset(packageName: String?): NightFocusPreset? {
        if (packageName.isNullOrBlank()) return null
        return presetMap[packageName.trim().lowercase()]
    }

    fun isSelfPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val norm = packageName.trim().lowercase()
        return norm == "com.aqnetwork.appblocker" || norm == "com.aqnetwork.appblocker.debug"
    }
}
