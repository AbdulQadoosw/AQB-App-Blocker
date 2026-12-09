package com.aqnetwork.appblocker.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
    isAccessibilityEnabled: Boolean,
    isDeviceAdminEnabled: Boolean,
    isOverlayEnabled: Boolean,
    isBatteryIgnored: Boolean
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()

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
                    checked = settingsGuardEnabled,
                    onCheckedChange = { wantEnable ->
                        val lockActive = SettingsTamperGuard.shouldEnforceTamperLock(
                            rules = allRules,
                            protectionEnabled = protectionEnabled,
                            settingsGuardEnabled = settingsGuardEnabled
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
                    text = "• YouTube Studio (Creator App)\n• AI Chatbots: ChatGPT, Claude, Gemini, Perplexity, DeepSeek, Grok\n• Essential Phone Dialer, Contacts, SMS & AQN Protector v1",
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
