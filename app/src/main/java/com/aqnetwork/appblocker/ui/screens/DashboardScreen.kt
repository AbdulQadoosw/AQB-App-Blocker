package com.aqnetwork.appblocker.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aqnetwork.appblocker.data.AppRuleRepository
import com.aqnetwork.appblocker.model.AppRule
import com.aqnetwork.appblocker.model.BlockMode
import com.aqnetwork.appblocker.model.BlockReason
import com.aqnetwork.appblocker.model.ScheduleManager
import com.aqnetwork.appblocker.model.UrgeSurfingTracker
import com.aqnetwork.appblocker.ui.components.ResearchSessionDialog
import com.aqnetwork.appblocker.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun DashboardScreen(
    visibleRules: List<AppRule>,
    allRules: List<AppRule>,
    protectionEnabled: Boolean,
    shieldPermanentlyLocked: Boolean,
    urgesResistedToday: Int,
    shortsBlockedToday: Int,
    focusLauncherEnabled: Boolean,
    blockShortsAndReelsEnabled: Boolean,
    globalGoalGateEnabled: Boolean,
    isAccessibilityReady: Boolean,
    permissionsReadyCount: Int,
    onOpenAccessibilitySettings: () -> Unit,
    onNavigateApps: () -> Unit,
    onNavigateSettings: () -> Unit
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    var focusStatus by remember { mutableStateOf(ScheduleManager.getNightFocusStatus()) }
    var activeResearchRule by remember { mutableStateOf<AppRule?>(null) }
    var showPermanentLockConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            AppRuleRepository.checkAndSyncTimeLimits()
            focusStatus = ScheduleManager.getNightFocusStatus()
            delay(5000)
        }
    }

    if (activeResearchRule != null) {
        val currentTarget = visibleRules.find { it.packageName == activeResearchRule!!.packageName }
            ?: activeResearchRule!!
        ResearchSessionDialog(
            rule = currentTarget,
            isNightFocusLocked = focusStatus.isLocked,
            onDismiss = { activeResearchRule = null },
            onStartMinutes = { mins ->
                val res = AppRuleRepository.startResearchSession(currentTarget.packageName, mins)
                Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                activeResearchRule = null
            },
            onEndSession = {
                val res = AppRuleRepository.toggleRule(currentTarget.packageName)
                Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                activeResearchRule = null
            }
        )
    }

    if (showPermanentLockConfirm) {
        AlertDialog(
            onDismissRequest = { showPermanentLockConfirm = false },
            containerColor = BgCard,
            title = {
                Text(
                    text = "Lock Shield Permanently?",
                    fontWeight = FontWeight.Bold,
                    color = FgText
                )
            },
            text = {
                Text(
                    text = "Warning: This is irreversible.\n\nOnce locked, Master Shield and Settings & Clock Anti-Tamper can NEVER be turned off again. You will not be able to pause protection when willpower drops.",
                    fontSize = 13.sp,
                    color = FgSub
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        AppRuleRepository.lockShieldPermanently()
                        showPermanentLockConfirm = false
                        Toast.makeText(
                            context,
                            "Permanent Shield Lock Armed! Protection & Anti-Tamper are locked forever.",
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text("Lock Shield Permanently", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermanentLockConfirm = false }) {
                    Text("Cancel", color = FgSub)
                }
            }
        )
    }

    val activeBlockedCount = visibleRules.count {
        ScheduleManager.evaluateRuleBlockState(it).isBlocked
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgMain)
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = "AQN App Blocker",
                    tint = if (isAccessibilityReady && protectionEnabled) PrimaryEmerald else WarningAmber,
                    modifier = Modifier.size(30.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "AQN App Blocker",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Version 2.0 • Instant App Shield",
                        fontSize = 12.sp,
                        color = FgSub
                    )
                }
            }
            TextButton(onClick = onNavigateSettings) {
                Text(
                    text = "Setup ($permissionsReadyCount/4)",
                    color = if (permissionsReadyCount >= 3) PrimaryEmerald else WarningAmber,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }
        }

        // Shield Health Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = BgCard),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !isAccessibilityReady -> "Accessibility Permission Needed"
                                protectionEnabled -> "App Blocker Shield Active"
                                else -> "Protection Paused"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = when {
                                !isAccessibilityReady -> WarningAmber
                                protectionEnabled -> PrimaryEmerald
                                else -> FgSub
                            }
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isAccessibilityReady) {
                                "0.1s foreground interception & anti-tamper guard armed."
                            } else {
                                "Enable AQN App Blocker Shield in Accessibility Settings so blocked apps cannot open."
                            },
                            fontSize = 12.sp,
                            color = FgSub
                        )
                    }

                    if (!isAccessibilityReady) {
                        Button(
                            onClick = onOpenAccessibilitySettings,
                            colors = ButtonDefaults.buttonColors(containerColor = WarningAmber),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Enable", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    } else {
                        Switch(
                            checked = protectionEnabled || shieldPermanentlyLocked,
                            onCheckedChange = { wantEnable ->
                                if (shieldPermanentlyLocked && !wantEnable) {
                                    Toast.makeText(
                                        context,
                                        "Permanent Shield Lock is armed forever and cannot be disabled.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@Switch
                                }
                                val hasStrictImmutable = allRules.any {
                                    it.isPermanentStealth() ||
                                        (it.isTimeBased() && ScheduleManager.isTimeRangeActive(it.scheduleStart, it.scheduleEnd))
                                }
                                if (!wantEnable && (focusStatus.isLocked || hasStrictImmutable)) {
                                    Toast.makeText(
                                        context,
                                        "Active Night Focus, Permanent Stealth, or Scheduled locks cannot be paused.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    AppRuleRepository.setProtectionEnabled(wantEnable)
                                }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = PrimaryEmerald)
                        )
                    }
                }
                if (isAccessibilityReady) {
                    Spacer(modifier = Modifier.height(10.dp))
                    if (shieldPermanentlyLocked) {
                        Surface(
                            color = PrimaryEmerald.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = PrimaryEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "PERMANENT SHIELD LOCK ARMED — Master Shield & Anti-Tamper cannot be switched off.",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrimaryEmerald
                                )
                            }
                        }
                    } else if (protectionEnabled) {
                        OutlinedButton(
                            onClick = { showPermanentLockConfirm = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = WarningAmber)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Arm Permanent Shield Lock (Irreversible)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Night Focus Schedule Banner
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = if (focusStatus.isLocked) Color(0xFF1E1B4B) else BgCard
            ),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (focusStatus.isLocked) Icons.Filled.Lock else Icons.Filled.Shield,
                            contentDescription = null,
                            tint = if (focusStatus.isLocked) Color(0xFFA5B4FC) else PrimaryEmerald,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = focusStatus.title,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = if (focusStatus.isLocked) Color(0xFFE0E7FF) else FgText
                        )
                    }
                    Surface(
                        color = if (focusStatus.isLocked) IndigoFocus else BgMain,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = focusStatus.remainingText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = focusStatus.subtext,
                    fontSize = 12.sp,
                    color = if (focusStatus.isLocked) Color(0xFFC7D2FE) else FgSub
                )
            }
        }

        // Quick Metrics Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricCard(
                modifier = Modifier.weight(1f),
                value = "$activeBlockedCount",
                label = "Blocked Now",
                accent = PrimaryEmerald
            )
            MetricCard(
                modifier = Modifier.weight(1f),
                value = "${visibleRules.size}",
                label = "Configured Apps",
                accent = IndigoFocus
            )
            MetricCard(
                modifier = Modifier.weight(1f),
                value = "$permissionsReadyCount/4",
                label = "Guards Ready",
                accent = if (permissionsReadyCount >= 3) PrimaryEmerald else WarningAmber
            )
        }

        // Today's Scientific Impact Card
        val minutesSaved = UrgeSurfingTracker.estimateMinutesSaved(urgesResistedToday, shortsBlockedToday)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = BgCard),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Today's Scientific Focus Impact",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = FgText
                    )
                    TextButton(
                        onClick = onNavigateSettings,
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(26.dp)
                    ) {
                        Text("Configure", fontSize = 11.sp, color = PrimaryEmerald, fontWeight = FontWeight.Bold)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = BgMain,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("$urgesResistedToday", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = PrimaryEmerald)
                            Text("Urges Resisted", fontSize = 10.5.sp, color = FgSub)
                        }
                    }
                    Surface(
                        color = BgMain,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("$shortsBlockedToday", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = IndigoFocus)
                            Text("Shorts Blocked", fontSize = 10.5.sp, color = FgSub)
                        }
                    }
                    Surface(
                        color = BgMain,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("~${minutesSaved}m", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = SkyResearch)
                            Text("Time Reclaimed", fontSize = 10.5.sp, color = FgSub)
                        }
                    }
                }
                Text(
                    text = "Goal Gate: ${if (globalGoalGateEnabled) "10s All Apps" else "Per-App"} • Shorts: ${if (blockShortsAndReelsEnabled) "ON" else "OFF"} • Focus Home: ${if (focusLauncherEnabled) "ON" else "OFF"}",
                    fontSize = 11.sp,
                    color = FgSub
                )
            }
        }

        // Quick App Controls Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Quick App Controls",
                style = MaterialTheme.typography.titleMedium
            )
            TextButton(onClick = onNavigateApps) {
                Text("All Apps", color = PrimaryEmerald, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = PrimaryEmerald,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        if (visibleRules.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = BgCard),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = FgSub,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "No visible rules configured yet.",
                        fontWeight = FontWeight.SemiBold,
                        color = FgText,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Open the Apps tab to pick installed apps and set Permanent, Scheduled, or Manual blocks.",
                        fontSize = 12.sp,
                        color = FgSub
                    )
                }
            }
        } else {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(visibleRules, key = { it.id }) { rule ->
                    val decision = ScheduleManager.evaluateRuleBlockState(rule)
                    QuickRuleCard(
                        rule = rule,
                        decision = decision,
                        onActionClick = {
                            val isResActive = rule.researchSessionActive &&
                                rule.researchSessionExpiresAt > System.currentTimeMillis()
                            if ((rule.allowTimedResearch || rule.maxSessionsPerDay > 0) &&
                                rule.mode == BlockMode.MANUAL &&
                                (decision.isBlocked || isResActive)
                            ) {
                                activeResearchRule = rule
                            } else {
                                val res = AppRuleRepository.toggleRule(rule.packageName)
                                Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }

        // Bottom 24/7 Safe Whitelist Reminder
        Surface(
            color = PrimaryEmerald.copy(alpha = 0.1f),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "24/7 Safe Allowlist: Gmail, YouTube Studio, ChatGPT, Claude, Gemini, Perplexity, Phone & SMS are permanently protected from blocking.",
                fontSize = 11.5.sp,
                color = PrimaryEmerald,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@Composable
private fun MetricCard(
    modifier: Modifier = Modifier,
    value: String,
    label: String,
    accent: Color
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = BgCard),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                fontSize = 11.sp,
                color = FgSub
            )
        }
    }
}

@Composable
private fun QuickRuleCard(
    rule: AppRule,
    decision: com.aqnetwork.appblocker.model.BlockDecision,
    onActionClick: () -> Unit
) {
    val isNightLocked = rule.nightFocusEnabled && ScheduleManager.isNightFocusActive()
    val isResearchActive = rule.researchSessionActive && rule.researchSessionExpiresAt > System.currentTimeMillis()

    val btnLabel: String
    val btnColor: Color
    when {
        isResearchActive -> {
            btnLabel = "RESEARCH"
            btnColor = SkyResearch
        }
        isNightLocked -> {
            btnLabel = "LOCKED"
            btnColor = Color(0xFF4338CA)
        }
        rule.mode == BlockMode.TIME_BASED -> {
            btnLabel = if (decision.isBlocked) "LOCKED" else "ALLOWED"
            btnColor = if (decision.isBlocked) IndigoFocus else PrimaryEmerald
        }
        decision.reason == BlockReason.DAILY_QUOTA_EXHAUSTED -> {
            btnLabel = "QUOTA"
            btnColor = DangerRed
        }
        decision.reason == BlockReason.COOLDOWN_ACTIVE -> {
            btnLabel = "WAIT"
            btnColor = WarningAmber
        }
        rule.maxSessionsPerDay > 0 && decision.isBlocked -> {
            btnLabel = "SESSION"
            btnColor = IndigoFocus
        }
        rule.allowTimedResearch && decision.isBlocked -> {
            btnLabel = "RESEARCH"
            btnColor = IndigoFocus
        }
        decision.isBlocked -> {
            btnLabel = "ON"
            btnColor = PrimaryEmerald
        }
        else -> {
            btnLabel = "OFF"
            btnColor = DangerRed
        }
    }

    Card(
        modifier = Modifier.width(156.dp),
        colors = CardDefaults.cardColors(containerColor = BgCard),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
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
                fontSize = 11.sp,
                color = FgSub,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Button(
                onClick = onActionClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                contentPadding = PaddingValues(0.dp),
                colors = ButtonDefaults.buttonColors(containerColor = btnColor),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = btnLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}
