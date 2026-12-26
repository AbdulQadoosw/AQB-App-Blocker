package com.aqnetwork.appblocker.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.aqnetwork.appblocker.data.AppRuleRepository
import com.aqnetwork.appblocker.service.ServiceStatusHelper
import com.aqnetwork.appblocker.ui.screens.AppsScreen
import com.aqnetwork.appblocker.ui.screens.DashboardScreen
import com.aqnetwork.appblocker.ui.screens.SettingsScreen
import com.aqnetwork.appblocker.ui.theme.*

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* optional alert notifications */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppRuleRepository.initialize(applicationContext)
        requestNotificationPermissionIfNeeded()

        setContent {
            AqnAppBlockerTheme {
                AqnMainScaffold()
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
private fun AqnMainScaffold() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val visibleRules by AppRuleRepository.visibleRulesFlow.collectAsState()
    val allRules by AppRuleRepository.allRulesFlow.collectAsState()
    val protectionEnabled by AppRuleRepository.protectionEnabledFlow.collectAsState()
    val settingsGuardEnabled by AppRuleRepository.settingsGuardEnabledFlow.collectAsState()
    val shieldPermanentlyLocked by AppRuleRepository.shieldPermanentlyLockedFlow.collectAsState()
    val blockShortsAndReelsEnabled by AppRuleRepository.blockShortsAndReelsFlow.collectAsState()
    val focusLauncherEnabled by AppRuleRepository.focusLauncherEnabledFlow.collectAsState()
    val urgesResistedToday by AppRuleRepository.urgesResistedTodayFlow.collectAsState()
    val shortsBlockedToday by AppRuleRepository.shortsBlockedTodayFlow.collectAsState()
    val globalGoalGateEnabled by AppRuleRepository.globalGoalGateEnabledFlow.collectAsState()
    val goalGateAutoOpen by AppRuleRepository.goalGateAutoOpenFlow.collectAsState()
    val userGoalStatement by AppRuleRepository.userGoalStatementFlow.collectAsState()

    var currentTab by remember { mutableStateOf("overview") }

    var isAccessibilityReady by remember {
        mutableStateOf(ServiceStatusHelper.isAccessibilityServiceEnabled(context))
    }
    var isDeviceAdminReady by remember {
        mutableStateOf(ServiceStatusHelper.isDeviceAdminEnabled(context))
    }
    var isOverlayReady by remember {
        mutableStateOf(ServiceStatusHelper.isOverlayPermissionGranted(context))
    }
    var isBatteryReady by remember {
        mutableStateOf(ServiceStatusHelper.isBatteryOptimizationIgnored(context))
    }
    var isDefaultHomeReady by remember {
        mutableStateOf(ServiceStatusHelper.isDefaultHomeLauncher(context))
    }

    fun refreshPermissionStates() {
        isAccessibilityReady = ServiceStatusHelper.isAccessibilityServiceEnabled(context)
        isDeviceAdminReady = ServiceStatusHelper.isDeviceAdminEnabled(context)
        isOverlayReady = ServiceStatusHelper.isOverlayPermissionGranted(context)
        isBatteryReady = ServiceStatusHelper.isBatteryOptimizationIgnored(context)
        isDefaultHomeReady = ServiceStatusHelper.isDefaultHomeLauncher(context)
        AppRuleRepository.checkAndSyncTimeLimits()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissionStates()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionsReadyCount = listOf(
        isAccessibilityReady,
        isDeviceAdminReady,
        isOverlayReady,
        isBatteryReady
    ).count { it }

    Scaffold(
        containerColor = BgMain,
        bottomBar = {
            NavigationBar(containerColor = BgNav) {
                NavigationBarItem(
                    selected = currentTab == "overview",
                    onClick = { currentTab = "overview" },
                    icon = { Icon(Icons.Filled.Shield, contentDescription = "Overview") },
                    label = { Text("Overview") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = PrimaryEmerald,
                        selectedTextColor = PrimaryEmerald,
                        unselectedIconColor = FgSub,
                        unselectedTextColor = FgSub,
                        indicatorColor = BgCard
                    )
                )
                NavigationBarItem(
                    selected = currentTab == "apps",
                    onClick = { currentTab = "apps" },
                    icon = { Icon(Icons.Filled.Apps, contentDescription = "Apps") },
                    label = { Text("Apps") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = PrimaryEmerald,
                        selectedTextColor = PrimaryEmerald,
                        unselectedIconColor = FgSub,
                        unselectedTextColor = FgSub,
                        indicatorColor = BgCard
                    )
                )
                NavigationBarItem(
                    selected = currentTab == "settings",
                    onClick = { currentTab = "settings" },
                    icon = { Icon(Icons.Filled.Security, contentDescription = "Settings") },
                    label = { Text("Settings") },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = PrimaryEmerald,
                        selectedTextColor = PrimaryEmerald,
                        unselectedIconColor = FgSub,
                        unselectedTextColor = FgSub,
                        indicatorColor = BgCard
                    )
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            when (currentTab) {
                "overview" -> DashboardScreen(
                    visibleRules = visibleRules,
                    allRules = allRules,
                    protectionEnabled = protectionEnabled,
                    shieldPermanentlyLocked = shieldPermanentlyLocked,
                    urgesResistedToday = urgesResistedToday,
                    shortsBlockedToday = shortsBlockedToday,
                    focusLauncherEnabled = focusLauncherEnabled,
                    blockShortsAndReelsEnabled = blockShortsAndReelsEnabled,
                    globalGoalGateEnabled = globalGoalGateEnabled,
                    isAccessibilityReady = isAccessibilityReady,
                    permissionsReadyCount = permissionsReadyCount,
                    onOpenAccessibilitySettings = {
                        context.startActivity(ServiceStatusHelper.createAccessibilitySettingsIntent())
                    },
                    onNavigateApps = { currentTab = "apps" },
                    onNavigateSettings = { currentTab = "settings" }
                )
                "apps" -> AppsScreen(
                    visibleRules = visibleRules,
                    allRules = allRules
                )
                "settings" -> SettingsScreen(
                    allRules = allRules,
                    protectionEnabled = protectionEnabled,
                    settingsGuardEnabled = settingsGuardEnabled,
                    shieldPermanentlyLocked = shieldPermanentlyLocked,
                    blockShortsAndReelsEnabled = blockShortsAndReelsEnabled,
                    focusLauncherEnabled = focusLauncherEnabled,
                    isDefaultHomeLauncher = isDefaultHomeReady,
                    globalGoalGateEnabled = globalGoalGateEnabled,
                    goalGateAutoOpen = goalGateAutoOpen,
                    userGoalStatement = userGoalStatement,
                    isAccessibilityEnabled = isAccessibilityReady,
                    isDeviceAdminEnabled = isDeviceAdminReady,
                    isOverlayEnabled = isOverlayReady,
                    isBatteryIgnored = isBatteryReady
                )
            }
        }
    }
}
