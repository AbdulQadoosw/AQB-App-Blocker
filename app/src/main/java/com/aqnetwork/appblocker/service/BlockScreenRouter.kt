package com.aqnetwork.appblocker.service

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast

/**
 * Decouples the Accessibility blocker service from Step 3's BlockedAppActivity UI
 * using explicit Action discovery via PackageManager, with Toast fallback if no UI
 * screen activity is registered yet.
 */
object BlockScreenRouter {

    const val ACTION_SHOW_BLOCKED_SCREEN = "com.aqnetwork.appblocker.ACTION_SHOW_BLOCKED_SCREEN"
    const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
    const val EXTRA_APP_NAME = "extra_app_name"
    const val EXTRA_REASON_TITLE = "extra_reason_title"
    const val EXTRA_REASON_DETAIL = "extra_reason_detail"
    const val EXTRA_IS_TAMPER_BLOCK = "extra_is_tamper_block"

    private val mainHandler = Handler(Looper.getMainLooper())

    fun showBlockedScreen(
        context: Context,
        packageName: String,
        appName: String,
        reasonTitle: String,
        reasonDetail: String,
        isTamperBlock: Boolean = false
    ) {
        val intent = Intent(ACTION_SHOW_BLOCKED_SCREEN).apply {
            setPackage(context.packageName)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(EXTRA_BLOCKED_PACKAGE, packageName)
            putExtra(EXTRA_APP_NAME, appName)
            putExtra(EXTRA_REASON_TITLE, reasonTitle)
            putExtra(EXTRA_REASON_DETAIL, reasonDetail)
            putExtra(EXTRA_IS_TAMPER_BLOCK, isTamperBlock)
        }

        val resolved = context.packageManager.resolveActivity(intent, 0)
        if (resolved != null) {
            try {
                context.startActivity(intent)
                return
            } catch (_: Exception) {}
        }

        // Clean user-facing fallback if BlockedAppActivity isn't attached yet
        mainHandler.post {
            Toast.makeText(
                context.applicationContext,
                "$appName Blocked — $reasonTitle",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
