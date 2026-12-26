package com.aqnetwork.appblocker.ui.screens

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.aqnetwork.appblocker.data.AppRuleRepository
import com.aqnetwork.appblocker.model.AppRule
import com.aqnetwork.appblocker.model.BlockMode
import com.aqnetwork.appblocker.model.BlockReason
import com.aqnetwork.appblocker.model.ScheduleManager
import com.aqnetwork.appblocker.scanner.InstalledAppInfo
import com.aqnetwork.appblocker.scanner.InstalledAppsScanner
import com.aqnetwork.appblocker.ui.components.ResearchSessionDialog
import com.aqnetwork.appblocker.ui.components.RuleModeDialog
import com.aqnetwork.appblocker.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppsScreen(
    visibleRules: List<AppRule>,
    allRules: List<AppRule>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) } // 0 = Active Rules, 1 = All Installed Apps
    var searchQuery by remember { mutableStateOf("") }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var isLoadingApps by remember { mutableStateOf(false) }

    var dialogTargetPkg by remember { mutableStateOf<String?>(null) }
    var dialogTargetName by remember { mutableStateOf("") }
    var dialogTargetCategory by remember { mutableStateOf(AppRule.CATEGORY_CUSTOM) }
    var researchDialogRule by remember { mutableStateOf<AppRule?>(null) }

    // Stealth packages are strictly hidden from BOTH Active Rules and All Apps lists
    val stealthPackages = remember(allRules) {
        allRules.filter { it.isPermanentStealth() }
            .map { it.packageName.lowercase() }
            .toSet()
    }

    val visibleRuleMap = remember(visibleRules) {
        visibleRules.associateBy { it.packageName.lowercase() }
    }

    fun reloadInstalledApps() {
        scope.launch {
            isLoadingApps = true
            val scanned = withContext(Dispatchers.IO) {
                InstalledAppsScanner.scanLaunchableApps(
                    context = context,
                    includeProtectedProductivity = true,
                    loadIcons = true
                )
            }
            installedApps = scanned
            isLoadingApps = false
        }
    }

    LaunchedEffect(Unit) {
        reloadInstalledApps()
    }

    // Rule Configuration Modal (3 Blocking Modes)
    if (dialogTargetPkg != null) {
        val pkg = dialogTargetPkg!!
        val existing = visibleRuleMap[pkg.lowercase()]
        RuleModeDialog(
            appName = dialogTargetName,
            packageName = pkg,
            existingRule = existing,
            onDismiss = { dialogTargetPkg = null },
            onSave = { mode, start, end, nightFocus, timedResearch, hiddenOnLauncher, urgePause, maxSess, sessDur, cooldownMins ->
                val res = AppRuleRepository.addOrUpdateRule(
                    packageName = pkg,
                    appName = dialogTargetName,
                    mode = mode,
                    scheduleStart = start,
                    scheduleEnd = end,
                    enabled = if (mode == BlockMode.MANUAL) (existing?.enabled ?: true) else true,
                    nightFocusEnabled = nightFocus,
                    allowTimedResearch = timedResearch,
                    hiddenOnLauncher = hiddenOnLauncher,
                    urgePauseEnabled = urgePause,
                    maxSessionsPerDay = maxSess,
                    sessionDurationMinutes = sessDur,
                    cooldownMinutes = cooldownMins,
                    category = dialogTargetCategory
                )
                val feedback = if (res.success && mode == BlockMode.PERMANENT) {
                    "Permanent Stealth lock activated and hidden."
                } else {
                    res.message
                }
                Toast.makeText(context, feedback, Toast.LENGTH_LONG).show()
                dialogTargetPkg = null
            },
            onRemove = if (existing != null) {
                {
                    val res = AppRuleRepository.removeRule(pkg)
                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                    dialogTargetPkg = null
                }
            } else null
        )
    }

    // Timed Research Modal
    if (researchDialogRule != null) {
        val target = visibleRuleMap[researchDialogRule!!.packageName.lowercase()] ?: researchDialogRule!!
        ResearchSessionDialog(
            rule = target,
            isNightFocusLocked = ScheduleManager.isNightFocusActive(),
            onDismiss = { researchDialogRule = null },
            onStartMinutes = { mins ->
                val res = AppRuleRepository.startResearchSession(target.packageName, mins)
                Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                researchDialogRule = null
            },
            onEndSession = {
                val res = AppRuleRepository.toggleRule(target.packageName)
                Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                researchDialogRule = null
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgMain)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header + Rescan
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Applications",
                style = MaterialTheme.typography.titleLarge
            )
            IconButton(
                onClick = {
                    AppRuleRepository.resyncInstalledPresets(context)
                    reloadInstalledApps()
                    Toast.makeText(context, "Scanned installed apps", Toast.LENGTH_SHORT).show()
                }
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Rescan Apps",
                    tint = PrimaryEmerald
                )
            }
        }

        // Filter Tabs: Configured Rules vs All Installed Apps
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterTabButton(
                modifier = Modifier.weight(1f),
                text = "Blocked Rules (${visibleRules.size})",
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 }
            )
            FilterTabButton(
                modifier = Modifier.weight(1f),
                text = "All Phone Apps",
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 }
            )
        }

        // Search Input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search app name or package...", color = FgSub, fontSize = 13.sp) },
            leadingIcon = {
                Icon(Icons.Filled.Search, contentDescription = null, tint = FgSub)
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = BgCard,
                unfocusedContainerColor = BgCard,
                focusedTextColor = FgText,
                unfocusedTextColor = FgText,
                focusedBorderColor = PrimaryEmerald,
                unfocusedBorderColor = Border
            )
        )

        val queryLower = searchQuery.trim().lowercase()

        if (selectedTab == 0) {
            val filteredRules = remember(visibleRules, queryLower) {
                if (queryLower.isEmpty()) visibleRules
                else visibleRules.filter {
                    it.appName.lowercase().contains(queryLower) ||
                        it.packageName.lowercase().contains(queryLower)
                }
            }

            if (filteredRules.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = if (queryLower.isEmpty()) {
                            "No visible rules yet.\nSwitch to 'All Phone Apps' to select apps."
                        } else "No matching rules found.",
                        color = FgSub,
                        fontSize = 13.sp
                    )
                }
            } else {
                val iconLookup = remember(installedApps) {
                    installedApps.associate { it.packageName.lowercase() to it.icon }
                }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredRules, key = { it.id }) { rule ->
                        val iconDrawable = iconLookup[rule.packageName.lowercase()]
                        RuleRowItem(
                            rule = rule,
                            iconDrawable = iconDrawable,
                            onEditModeClick = {
                                dialogTargetPkg = rule.packageName
                                dialogTargetName = rule.appName
                                dialogTargetCategory = rule.category
                            },
                            onToggleOrResearchClick = {
                                val decision = ScheduleManager.evaluateRuleBlockState(rule)
                                val isResActive = rule.researchSessionActive &&
                                    rule.researchSessionExpiresAt > System.currentTimeMillis()
                                if ((rule.allowTimedResearch || rule.maxSessionsPerDay > 0) &&
                                    rule.mode == BlockMode.MANUAL &&
                                    (decision.isBlocked || isResActive)
                                ) {
                                    researchDialogRule = rule
                                } else {
                                    val res = AppRuleRepository.toggleRule(rule.packageName)
                                    Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }
            }
        } else {
            if (isLoadingApps) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryEmerald)
                }
            } else {
                val filteredApps = remember(installedApps, stealthPackages, queryLower) {
                    installedApps.filter { app ->
                        !stealthPackages.contains(app.packageName.lowercase()) &&
                            (queryLower.isEmpty() ||
                                app.appName.lowercase().contains(queryLower) ||
                                app.packageName.lowercase().contains(queryLower))
                    }
                }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        val existing = visibleRuleMap[app.packageName.lowercase()]
                        InstalledAppRowItem(
                            app = app,
                            existingRule = existing,
                            onClick = {
                                if (app.isProtectedAllowed) {
                                    Toast.makeText(
                                        context,
                                        "${app.appName} is on the 24/7 Safe Allowlist and stays always unlocked.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    dialogTargetPkg = app.packageName
                                    dialogTargetName = app.appName
                                    dialogTargetCategory = app.category
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterTabButton(
    modifier: Modifier = Modifier,
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(38.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (selected) PrimaryEmerald else BgCard,
            contentColor = if (selected) Color.White else FgSub
        ),
        shape = RoundedCornerShape(10.dp),
        contentPadding = PaddingValues(horizontal = 8.dp)
    ) {
        Text(text = text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AppIconBox(
    packageName: String,
    iconDrawable: android.graphics.drawable.Drawable?
) {
    val bmp = remember(packageName, iconDrawable) {
        try {
            iconDrawable?.toBitmap(width = 96, height = 96)?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = packageName,
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(8.dp))
        )
    } else {
        Surface(
            color = BgMain,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.size(40.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = FgSub,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun RuleRowItem(
    rule: AppRule,
    iconDrawable: android.graphics.drawable.Drawable?,
    onEditModeClick: () -> Unit,
    onToggleOrResearchClick: () -> Unit
) {
    val decision = ScheduleManager.evaluateRuleBlockState(rule)
    val isNightLocked = rule.nightFocusEnabled && ScheduleManager.isNightFocusActive()
    val isResearchActive = rule.researchSessionActive && rule.researchSessionExpiresAt > System.currentTimeMillis()

    val btnText: String
    val btnColor: Color
    when {
        isResearchActive -> {
            btnText = "ACTIVE"
            btnColor = SkyResearch
        }
        isNightLocked -> {
            btnText = "LOCKED"
            btnColor = Color(0xFF4338CA)
        }
        rule.mode == BlockMode.TIME_BASED -> {
            btnText = if (decision.isBlocked) "LOCKED" else "FREE"
            btnColor = if (decision.isBlocked) IndigoFocus else PrimaryEmerald
        }
        decision.reason == BlockReason.DAILY_QUOTA_EXHAUSTED -> {
            btnText = "QUOTA"
            btnColor = DangerRed
        }
        decision.reason == BlockReason.COOLDOWN_ACTIVE -> {
            btnText = "WAIT"
            btnColor = WarningAmber
        }
        rule.maxSessionsPerDay > 0 && decision.isBlocked -> {
            btnText = "SESSION"
            btnColor = IndigoFocus
        }
        rule.allowTimedResearch && decision.isBlocked -> {
            btnText = "UNLOCK"
            btnColor = IndigoFocus
        }
        decision.isBlocked -> {
            btnText = "ON"
            btnColor = PrimaryEmerald
        }
        else -> {
            btnText = "OFF"
            btnColor = DangerRed
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEditModeClick() },
        colors = CardDefaults.cardColors(containerColor = BgCard),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconBox(rule.packageName, iconDrawable)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = rule.appName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = FgText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = decision.statusText,
                    fontSize = 11.5.sp,
                    color = if (decision.isBlocked) IndigoFocus else PrimaryEmerald,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Tap card to change mode or schedule",
                    fontSize = 10.sp,
                    color = FgSub
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onToggleOrResearchClick,
                colors = ButtonDefaults.buttonColors(containerColor = btnColor),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text(btnText, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun InstalledAppRowItem(
    app: InstalledAppInfo,
    existingRule: AppRule?,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = BgCard),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIconBox(app.packageName, app.icon)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.appName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = FgText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = app.packageName,
                    fontSize = 11.sp,
                    color = FgSub,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            when {
                app.isProtectedAllowed -> {
                    Surface(
                        color = PrimaryEmerald.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "24/7 Safe",
                            color = PrimaryEmerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                existingRule != null -> {
                    val modeText = when (existingRule.mode) {
                        BlockMode.TIME_BASED -> "Scheduled"
                        BlockMode.MANUAL -> if (existingRule.enabled) "Blocked" else "Manual"
                        BlockMode.PERMANENT -> "Stealth"
                    }
                    Surface(
                        color = IndigoFocus.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = modeText,
                            color = Color(0xFFA5B4FC),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                else -> {
                    Surface(
                        color = BgMain,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "+ Block",
                            color = FgSub,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
