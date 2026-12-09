package com.aqnetwork.appblocker.scanner

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import com.aqnetwork.appblocker.model.AppRule
import com.aqnetwork.appblocker.model.SafeAppsAllowlist

/**
 * Scans user-launchable applications installed on the Android device.
 * Uses ACTION_MAIN + CATEGORY_LAUNCHER so both user-installed apps and
 * pre-installed apps (Chrome, YouTube, Samsung Internet) are discovered accurately.
 */
object InstalledAppsScanner {

    fun scanLaunchableApps(
        context: Context,
        includeProtectedProductivity: Boolean = true,
        loadIcons: Boolean = true
    ): List<InstalledAppInfo> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveList: List<ResolveInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(launcherIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val seenPackages = HashSet<String>()
        val results = ArrayList<InstalledAppInfo>(resolveList.size)

        for (ri in resolveList) {
            val activityInfo = ri.activityInfo ?: continue
            val pkg = activityInfo.packageName?.trim()?.lowercase() ?: continue
            if (!seenPackages.add(pkg)) continue

            // Always hide self and core telephony/system packages from blocking lists
            if (SafeAppsAllowlist.isSelfPackage(pkg)) continue
            if (SafeAppsAllowlist.CORE_PROTECTED_PACKAGES.contains(pkg)) continue

            val isProductivitySafe = SafeAppsAllowlist.isProductivitySafeApp(pkg)
            if (!includeProtectedProductivity && isProductivitySafe) continue

            val appInfo = activityInfo.applicationInfo
            val isSys = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val label = try {
                ri.loadLabel(pm).toString().trim().ifEmpty { pkg }
            } catch (_: Exception) {
                pkg
            }

            val icon = if (loadIcons) {
                try {
                    ri.loadIcon(pm)
                } catch (_: Exception) {
                    null
                }
            } else null

            val preset = SafeAppsAllowlist.findNightFocusPreset(pkg)
            results.add(
                InstalledAppInfo(
                    packageName = pkg,
                    appName = label,
                    isSystemApp = isSys,
                    isProtectedAllowed = isProductivitySafe,
                    isNightFocusPreset = preset != null,
                    category = preset?.category ?: AppRule.CATEGORY_CUSTOM,
                    icon = icon
                )
            )
        }

        return results.sortedWith(
            compareByDescending<InstalledAppInfo> { it.isNightFocusPreset }
                .thenBy { it.appName.lowercase() }
        )
    }

    fun getInstalledPackageSet(context: Context): Set<String> {
        return scanLaunchableApps(
            context = context,
            includeProtectedProductivity = false,
            loadIcons = false
        ).map { it.packageName }.toSet()
    }
}
