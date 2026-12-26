package com.aqnetwork.appblocker

import com.aqnetwork.appblocker.model.ShortVideoBlocker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortVideoBlockerTest {

    @Test
    fun youtubeShorts_detectedByViewIdOrTab_whileNormalVideoAllowed() {
        assertTrue(ShortVideoBlocker.isSupportedApp("com.google.android.youtube"))

        val byPlayerId = ShortVideoBlocker.detectShortVideoFeed(
            packageName = "com.google.android.youtube",
            viewIds = listOf("com.google.android.youtube:id/reel_watch_fragment_root"),
            selectedTabLabels = emptyList()
        )
        assertEquals(ShortVideoBlocker.DetectedFeed.YOUTUBE_SHORTS, byPlayerId)

        val byTab = ShortVideoBlocker.detectShortVideoFeed(
            packageName = "com.google.android.youtube",
            viewIds = listOf("com.google.android.youtube:id/search_edit_text"),
            selectedTabLabels = listOf("Shorts")
        )
        assertEquals(ShortVideoBlocker.DetectedFeed.YOUTUBE_SHORTS, byTab)

        val normalWatch = ShortVideoBlocker.detectShortVideoFeed(
            packageName = "com.google.android.youtube",
            viewIds = listOf(
                "com.google.android.youtube:id/watch_player",
                "com.google.android.youtube:id/video_title"
            ),
            selectedTabLabels = listOf("Home")
        )
        assertEquals(ShortVideoBlocker.DetectedFeed.NONE, normalWatch)
    }

    @Test
    fun instagramAndFacebookReels_detectedAccuratelyWithoutFalsePositives() {
        val igReels = ShortVideoBlocker.detectShortVideoFeed(
            packageName = "com.instagram.android",
            viewIds = listOf("com.instagram.android:id/clips_viewer_view_pager"),
            selectedTabLabels = emptyList()
        )
        assertEquals(ShortVideoBlocker.DetectedFeed.INSTAGRAM_REELS, igReels)

        val igDm = ShortVideoBlocker.detectShortVideoFeed(
            packageName = "com.instagram.android",
            viewIds = listOf("com.instagram.android:id/thread_list"),
            selectedTabLabels = listOf("Home")
        )
        assertEquals(ShortVideoBlocker.DetectedFeed.NONE, igDm)

        val fbReels = ShortVideoBlocker.detectShortVideoFeed(
            packageName = "com.facebook.katana",
            viewIds = listOf("com.facebook.katana:id/fb_shorts_viewer"),
            selectedTabLabels = emptyList()
        )
        assertEquals(ShortVideoBlocker.DetectedFeed.FACEBOOK_REELS, fbReels)

        assertFalse(ShortVideoBlocker.isSupportedApp("com.openai.chatgpt"))
        assertEquals(
            ShortVideoBlocker.DetectedFeed.NONE,
            ShortVideoBlocker.detectShortVideoFeed("com.openai.chatgpt", listOf("reel_watch_player"), listOf("Shorts"))
        )
    }
}
