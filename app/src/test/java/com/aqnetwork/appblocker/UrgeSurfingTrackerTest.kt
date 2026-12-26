package com.aqnetwork.appblocker

import com.aqnetwork.appblocker.model.UrgeSurfingTracker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrgeSurfingTrackerTest {

    @Test
    fun temporaryPass_validWithinWindowAndExpiresCleanly() {
        assertEquals(10, UrgeSurfingTracker.DEFAULT_PAUSE_SECONDS)
        assertEquals(300_000L, UrgeSurfingTracker.DEFAULT_PASS_VALIDITY_MS)

        val tracker = UrgeSurfingTracker()
        val t0 = 1_000_000L

        assertFalse(tracker.hasValidPass("com.instagram.android", t0))
        tracker.grantTemporaryPass("com.instagram.android", t0)

        assertTrue(tracker.hasValidPass("com.instagram.android", t0 + 1_000L))
        assertTrue(tracker.hasValidPass("COM.INSTAGRAM.ANDROID", t0 + 299_999L))
        assertFalse(tracker.hasValidPass("com.instagram.android", t0 + 300_000L))
    }

    @Test
    fun revokeAndClear_immediatelyEndPassesAndEstimateMinutesSavedWorks() {
        val tracker = UrgeSurfingTracker(passValidityMs = 60_000L)
        val t0 = 5_000_000L

        tracker.grantTemporaryPass("com.google.android.youtube", t0)
        tracker.grantTemporaryPass("com.reddit.frontpage", t0)
        assertTrue(tracker.hasValidPass("com.google.android.youtube", t0 + 500L))

        tracker.revokePass("com.google.android.youtube")
        assertFalse(tracker.hasValidPass("com.google.android.youtube", t0 + 500L))
        assertTrue(tracker.hasValidPass("com.reddit.frontpage", t0 + 500L))

        tracker.clearAllPasses()
        assertFalse(tracker.hasValidPass("com.reddit.frontpage", t0 + 500L))

        assertEquals(0, UrgeSurfingTracker.estimateMinutesSaved(-3, -1))
        assertEquals(35, UrgeSurfingTracker.estimateMinutesSaved(2, 3))
    }
}
