package com.aqnetwork.appblocker.model

import java.util.concurrent.ConcurrentHashMap

/**
 * Pure Kotlin tracker for 5-10s "Urge-Surfing" temporary passes and scientific impact counters
 * (urges resisted, Shorts/Reels blocked, and estimated focus minutes saved).
 */
class UrgeSurfingTracker(
    private val passValidityMs: Long = DEFAULT_PASS_VALIDITY_MS
) {
    private val activePasses = ConcurrentHashMap<String, Long>()

    fun hasValidPass(packageName: String?, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (packageName.isNullOrBlank()) return false
        val pkg = packageName.trim().lowercase()
        val exp = activePasses[pkg] ?: return false
        if (nowMs < exp) return true
        activePasses.remove(pkg)
        return false
    }

    fun grantTemporaryPass(packageName: String, nowMs: Long = System.currentTimeMillis()) {
        if (packageName.isBlank()) return
        activePasses[packageName.trim().lowercase()] = nowMs + passValidityMs
    }

    fun revokePass(packageName: String) {
        if (packageName.isBlank()) return
        activePasses.remove(packageName.trim().lowercase())
    }

    fun clearAllPasses() {
        activePasses.clear()
    }

    companion object {
        const val DEFAULT_PASS_VALIDITY_MS = 300_000L // 5 minutes grace after Goal-Growth Gate check
        const val DEFAULT_PAUSE_SECONDS = 10

        fun estimateMinutesSaved(urgesResisted: Int, shortsBlocked: Int): Int {
            return (urgesResisted.coerceAtLeast(0) * 10) + (shortsBlocked.coerceAtLeast(0) * 5)
        }
    }
}
