package com.aqnetwork.appblocker.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aqnetwork.appblocker.admin.AqnDeviceAdminReceiver
import com.aqnetwork.appblocker.data.AppRuleRepository
import com.aqnetwork.appblocker.model.AppRule
import com.aqnetwork.appblocker.model.SettingsTamperGuard
import com.aqnetwork.appblocker.service.ServiceStatusHelper
import com.aqnetwork.appblocker.ui.theme.*

@Composable
fun SettingsScreen(
    allRules: List<AppRule>,
    protectionEnabled: Boolean,
    settingsGuardEnabled: Boolean,
    shieldPermanentlyLocked: Boolean,
    blockShortsAndReelsEnabled: Boolean,
    focusLauncherEnabled: Boolean,
    isDefaultHomeLauncher: Boolean,
    globalGoalGateEnabled: Boolean,
    goalGateAutoOpen: Boolean,
    userGoalStatement: String,
    isAccessibilityEnabled: Boolean,
    isDeviceAdminEnabled: Boolean,
    isOverlayEnabled: Boolean,
    isBatteryIgnored: Boolean
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    var showPermanentLockConfirm by remember { mutableStateOf(false) }
    var goalInput by remember(userGoalStatement) { mutableStateOf(userGoalStatement) }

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
                    text = "Once locked, Master Shield and Settings & Clock Anti-Tamper can NEVER be turned off again. Make sure Accessibility & Device Admin guards are configured properly before locking.",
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
                            "Permanent Shield Lock armed forever!",
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = DangerRed)
                ) {
                    Text("Lock Permanently", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermanentLockConfirm = false }) {
                    Text("Cancel", color = FgSub)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgMain)
            .verticalScroll(scrollState)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Permissions & Anti-Tamper",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = "Complete these 4 steps so Android never stops AQN App Blocker in the background.",
            fontSize = 12.sp,
            color = FgSub
        )

        // 1. Accessibility Shield
        PermissionCard(
            step = "1",
            title = "Accessibility Shield (Required)",
            description = "Monitors app switches in 0.1s and launches the Block Screen.",
            isGranted = isAccessibilityEnabled,
            actionLabel = if (isAccessibilityEnabled) "Enabled" else "Open Settings",
            onAction = {
                try {
                    context.startActivity(ServiceStatusHelper.createAccessibilitySettingsIntent())
                } catch (_: Exception) {
                    Toast.makeText(context, "Open Settings -> Accessibility -> AQN App Blocker Shield", Toast.LENGTH_LONG).show()
                }
            }
        )

        // 2. Device Admin Anti-Uninstall
        PermissionCard(
            step = "2",
            title = "Device Admin Guard (Anti-Uninstall)",
            description = "Prevents direct app uninstallation during focus locks.",
            isGranted = isDeviceAdminEnabled,
            actionLabel = if (isDeviceAdminEnabled) "Active" else "Activate",
            onAction = {
                if (!isDeviceAdminEnabled) {
                    try {
                        context.startActivity(AqnDeviceAdminReceiver.createEnableAdminIntent(context))
                    } catch (_: Exception) {
                        Toast.makeText(context, "Unable to open Device Admin prompt", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )

        // 3. Display Over Other Apps
        PermissionCard(
            step = "3",
            title = "Display Over Other Apps",
            description = "Allows full-screen Block Overlay to cover restricted apps smoothly.",
            isGranted = isOverlayEnabled,
            actionLabel = if (isOverlayEnabled) "Allowed" else "Allow",
            onAction = {
                try {
                    context.startActivity(ServiceStatusHelper.createOverlaySettingsIntent(context))
                } catch (_: Exception) {}
            }
        )

        // 4. Battery Unrestricted
        PermissionCard(
            step = "4",
            title = "Unrestricted Battery Usage",
            description = "Prevents Xiaomi/Samsung/Vivo/Tecno battery saver from closing the shield.",
            isGranted = isBatteryIgnored,
            actionLabel = if (isBatteryIgnored) "Unrestricted" else "Allow",
            onAction = {
                try {
                    context.startActivity(ServiceStatusHelper.createIgnoreBatteryOptimizationIntent(context))
                } catch (_: Exception) {}
            }
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Settings Guard Anti-Tamper Switch
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = BgCard),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = IndigoFocus,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Settings & Clock Anti-Tamper",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = FgText
                    )
                    Text(
                        text = "Blocks Force Stop, Uninstall, Accessibility Off & Date/Time cheating while locks are active.",
                        fontSize = 11.5.sp,
                        color = FgSub
                    )
                }
                Switch(
                    checked = settingsGuardEnabled || shieldPermanentlyLocked,
                    onCheckedChange = { wantEnable ->
                        if (!wantEnable && shieldPermanentlyLocked) {
                            Toast.makeText(
                                context,
                                "Permanent Shield Lock is armed — Anti-Tamper stays locked forever.",
                                Toast.LENGTH_LONG
                            ).show()
                            return@Switch
                        }
                        val lockActive = SettingsTamperGuard.shouldEnforceTamperLock(
                            rules = allRules,
                            protectionEnabled = protectionEnabled,
                            settingsGuardEnabled = settingsGuardEnabled,
                            isShieldPermanentlyLocked = shieldPermanentlyLocked
                        )
                        if (!wantEnable && lockActive) {
                            Toast.makeText(
                                context,
                                "Cannot turn off Settings Anti-Tamper while active block rules are locked.",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            AppRuleRepository.setSettingsGuardEnabled(wantEnable)
                        }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = PrimaryEmerald)
                )
            }
        }

        // Permanent Shield Lock Card (Irreversible)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = BgCard),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Shield,
                    contentDescription = null,
                    tint = if (shieldPermanentlyLocked) PrimaryEmerald else WarningAmber,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Permanent Shield Lock",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = FgText
                    )
                    Text(
                        text = if (shieldPermanentlyLocked) {
                            "Armed forever: Master Shield & Anti-Tamper can never be switched off."
                        } else {
                            "Irreversibly locks Master Shield & Anti-Tamper ON so you cannot weaken protection."
                        },
                        fontSize = 11.5.sp,
                        color = FgSub
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (shieldPermanentlyLocked) {
                    Surface(
                        color = PrimaryEmerald.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "LOCKED FOREVER",
                            color = PrimaryEmerald,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    Button(
                        onClick = { showPermanentLockConfirm = true },
                        colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Text("Arm Lock", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // YouTube Shorts & Instagram/Facebook Reels Blocker
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = BgCard),
            shape = RoundedCornerShape(14.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.SelfImprovement,
                    contentDescription = null,
                    tint = IndigoFocus,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "YouTube Shorts & Reels Blocker",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = FgText
                    )
                    Text(
                        text = "Automatically exits vertical Shorts & Reels feeds while keeping search and full educational videos open.",
                        fontSize = 11.5.sp,
                        color = FgSub
                    )
                }
                Switch(
                    checked = blockShortsAndReelsEnabled,
                    onCheckedChange = { wantEnable ->
                        val updated = AppRuleRepository.setBlockShortsAndReelsEnabled(wantEnable)
                        if (!updated) {
                            Toast.makeText(
                                context,
                                "Locked during active Night Focus while Permanent Shield Lock is armed.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = PrimaryEmerald)
                )
            }
        }

        // Minimalist Focus Home Launcher Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = BgCard),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Home,
                        contentDescription = null,
                        tint = PrimaryEmerald,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Minimalist Focus Home Launcher",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = FgText
                        )
                        Text(
                            text = "Hides blocked, Stealth & hidden apps cleanly from your Home screen (Out of sight, out of mind — no PC/ADB needed).",
                            fontSize = 11.5.sp,
                            color = FgSub
                        )
                    }
                    Switch(
                        checked = focusLauncherEnabled,
                        onCheckedChange = { wantEnable ->
                            AppRuleRepository.setFocusLauncherEnabled(wantEnable)
                            ServiceStatusHelper.setFocusLauncherComponentEnabled(context, wantEnable)
                            val msg = if (wantEnable) {
                                "Focus Home Launcher enabled. Tap 'Set as Default Home App' below."
                            } else {
                                "Focus Home Launcher disabled."
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = PrimaryEmerald)
                    )
                }
                if (focusLauncherEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isDefaultHomeLauncher) {
                                "Active Default Home App"
                            } else {
                                "Enabled — not yet set as Default Home"
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDefaultHomeLauncher) PrimaryEmerald else WarningAmber,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                try {
                                    context.startActivity(ServiceStatusHelper.createHomeSettingsIntent())
                                } catch (_: Exception) {
                                    Toast.makeText(
                                        context,
                                        "Open Settings -> Apps -> Default Apps -> Home App -> AQN Focus Home",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDefaultHomeLauncher) BgMain else PrimaryEmerald
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(
                                text = if (isDefaultHomeLauncher) "Default Home" else "Set Default Home",
                                color = if (isDefaultHomeLauncher) PrimaryEmerald else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // 10-Second Global Goal-Growth Gate Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = BgCard),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.SelfImprovement,
                        contentDescription = null,
                        tint = PrimaryEmerald,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "10s Goal-Growth Gate (All Apps)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = FgText
                        )
                        Text(
                            text = "Pauses 10 seconds before opening ANY app (except Gmail & AI tools) to ask if it grows your goal.",
                            fontSize = 11.5.sp,
                            color = FgSub
                        )
                    }
                    Switch(
                        checked = globalGoalGateEnabled,
                        onCheckedChange = { wantEnable ->
                            val ok = AppRuleRepository.setGlobalGoalGateEnabled(wantEnable)
                            if (!ok) {
                                Toast.makeText(
                                    context,
                                    "Locked during active Night Focus while Permanent Shield Lock is armed.",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = PrimaryEmerald)
                    )
                }

                if (globalGoalGateEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto-Open After 10s Countdown",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.5.sp,
                                color = FgText
                            )
                            Text(
                                text = "If ON, target app opens automatically after 10s unless cancelled. If OFF, requires tapping Yes.",
                                fontSize = 11.sp,
                                color = FgSub
                            )
                        }
                        Switch(
                            checked = goalGateAutoOpen,
                            onCheckedChange = { AppRuleRepository.setGoalGateAutoOpen(it) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = PrimaryEmerald)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = goalInput,
                            onValueChange = { goalInput = it },
                            label = { Text("My Focus Goal", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = FgText,
                                unfocusedTextColor = FgText,
                                focusedBorderColor = PrimaryEmerald,
                                unfocusedBorderColor = Border
                            )
                        )
                        Button(
                            onClick = {
                                AppRuleRepository.setUserGoalStatement(goalInput)
                                Toast.makeText(context, "Focus Goal saved.", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryEmerald),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("Save", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Text(
                        text = "Exempt 24/7: Gmail, ChatGPT, Claude, Gemini, Perplexity, DeepSeek, Grok, Copilot, YT Studio & Phone Calls.",
                        fontSize = 11.sp,
                        color = PrimaryEmerald
                    )
                }
            }
        }

        // Safe Allowlist Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = BgCard),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "24/7 Safe Allowlist (Always Open)",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = PrimaryEmerald
                )
                Text(
                    text = "• Gmail & YouTube Studio (Creator App)\n• AI Chatbots: ChatGPT, Claude, Gemini, Perplexity, DeepSeek, Grok, Copilot\n• Essential Phone Dialer, Contacts, SMS & AQN Protector v1",
                    fontSize = 12.sp,
                    color = FgSub,
                    lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun PermissionCard(
    step: String,
    title: String,
    description: String,
    isGranted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = BgCard),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isGranted) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = if (isGranted) PrimaryEmerald else WarningAmber,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "$step. $title",
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.5.sp,
                    color = FgText
                )
                Text(
                    text = description,
                    fontSize = 11.5.sp,
                    color = FgSub
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onAction,
                enabled = !isGranted || step == "1",
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isGranted) BgMain else PrimaryEmerald,
                    disabledContainerColor = BgMain
                ),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Text(
                    text = actionLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isGranted) PrimaryEmerald else Color.White
                )
            }
        }
    }
}
