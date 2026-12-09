package com.aqnetwork.appblocker.scanner

import android.graphics.drawable.Drawable

/**
 * Metadata for an application discovered on the device via PackageManager.
 */
data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean,
    val isProtectedAllowed: Boolean,
    val isNightFocusPreset: Boolean,
    val category: String,
    val icon: Drawable? = null
)
