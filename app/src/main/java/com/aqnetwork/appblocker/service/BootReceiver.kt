package com.aqnetwork.appblocker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.aqnetwork.appblocker.R
import com.aqnetwork.appblocker.data.AppRuleRepository

/**
 * Restores rule repository state after device reboot or app update and checks
 * whether Accessibility Shield remained bound.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            val appCtx = context.applicationContext
            AppRuleRepository.initialize(appCtx)
            AppRuleRepository.checkAndSyncTimeLimits()

            if (AppRuleRepository.isProtectionEnabled() &&
                !ServiceStatusHelper.isAccessibilityServiceEnabled(appCtx)
            ) {
                postAccessibilityReminderNotification(appCtx)
            }
        }
    }

    private fun postAccessibilityReminderNotification(context: Context) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val channelId = "aqn_app_blocker_alerts"
            val channel = NotificationChannel(
                channelId,
                "AQN App Blocker Shield Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            nm.createNotificationChannel(channel)

            val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: ServiceStatusHelper.createAccessibilitySettingsIntent()
            val pendingIntent = PendingIntent.getActivity(
                context,
                1001,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = Notification.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle("AQN App Blocker Needs Accessibility Shield")
                .setContentText("Tap to re-enable Accessibility permission after reboot.")
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            nm.notify(NOTIFICATION_ID_ACCESSIBILITY_ALERT, notification)
        } catch (_: Exception) {}
    }

    companion object {
        private const val NOTIFICATION_ID_ACCESSIBILITY_ALERT = 2002
    }
}
