package com.aqnetwork.appblocker.model

/**
 * Pure Kotlin detector for in-app short-form vertical video players:
 * - YouTube Shorts (while keeping normal YouTube videos & search accessible)
 * - Instagram Reels (while keeping Stories, DM, and normal posts accessible)
 * - Facebook Reels
 *
 * Inspects Android Accessibility view resource IDs and selected tab descriptions.
 */
object ShortVideoBlocker {

    enum class DetectedFeed {
        NONE,
        YOUTUBE_SHORTS,
        INSTAGRAM_REELS,
        FACEBOOK_REELS
    }

    val SUPPORTED_PACKAGES: Set<String> = setOf(
        "com.google.android.youtube",
        "com.instagram.android",
        "com.facebook.katana",
        "com.facebook.lite"
    )

    private val YOUTUBE_SHORTS_PLAYER_IDS = listOf(
        "reel_watch_fragment_root",
        "reel_player_page_container",
        "reel_recycler",
        "shorts_player_container",
        "reel_progress_bar",
        "reel_pivot_button",
        "reel_watch_player"
    )

    private val INSTAGRAM_REELS_PLAYER_IDS = listOf(
        "clips_viewer_view_pager",
        "clips_video_container",
        "clips_swipe_refresh_container",
        "clips_media_info_container"
    )

    private val FACEBOOK_REELS_PLAYER_IDS = listOf(
        "fb_shorts_viewer",
        "reels_viewer_container",
        "reels_player"
    )

    fun isSupportedApp(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return SUPPORTED_PACKAGES.contains(packageName.trim().lowercase())
    }

    fun detectShortVideoFeed(
        packageName: String?,
        viewIds: List<String>,
        selectedTabLabels: List<String>
    ): DetectedFeed {
        if (packageName.isNullOrBlank()) return DetectedFeed.NONE
        val pkg = packageName.trim().lowercase()

        return when (pkg) {
            "com.google.android.youtube" -> {
                val hasShortsPlayer = viewIds.any { vid ->
                    val low = vid.lowercase()
                    YOUTUBE_SHORTS_PLAYER_IDS.any { low.contains(it) }
                }
                val hasShortsTabSelected = selectedTabLabels.any { lbl ->
                    lbl.trim().equals("shorts", ignoreCase = true)
                }
                if (hasShortsPlayer || hasShortsTabSelected) DetectedFeed.YOUTUBE_SHORTS else DetectedFeed.NONE
            }

            "com.instagram.android" -> {
                val hasReelsPlayer = viewIds.any { vid ->
                    val low = vid.lowercase()
                    INSTAGRAM_REELS_PLAYER_IDS.any { low.contains(it) }
                }
                val hasReelsTabSelected = selectedTabLabels.any { lbl ->
                    lbl.trim().equals("reels", ignoreCase = true)
                }
                if (hasReelsPlayer || hasReelsTabSelected) DetectedFeed.INSTAGRAM_REELS else DetectedFeed.NONE
            }

            "com.facebook.katana", "com.facebook.lite" -> {
                val hasFbReels = viewIds.any { vid ->
                    val low = vid.lowercase()
                    FACEBOOK_REELS_PLAYER_IDS.any { low.contains(it) }
                }
                if (hasFbReels) DetectedFeed.FACEBOOK_REELS else DetectedFeed.NONE
            }

            else -> DetectedFeed.NONE
        }
    }
}
