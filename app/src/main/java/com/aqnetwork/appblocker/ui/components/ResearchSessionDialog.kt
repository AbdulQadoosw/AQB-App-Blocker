package com.aqnetwork.appblocker.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aqnetwork.appblocker.model.AppRule
import com.aqnetwork.appblocker.model.ScheduleManager
import com.aqnetwork.appblocker.ui.theme.*

@Composable
fun ResearchSessionDialog(
    rule: AppRule,
    isNightFocusLocked: Boolean,
    onDismiss: () -> Unit,
    onStartMinutes: (Int) -> Unit,
    onEndSession: () -> Unit
) {
    val nowMs = System.currentTimeMillis()
    val isActive = rule.researchSessionActive && rule.researchSessionExpiresAt > nowMs
    val usedToday = ScheduleManager.getEffectiveSessionsUsedToday(rule)
    val hasQuota = rule.maxSessionsPerDay > 0
    val quotaExhausted = hasQuota && usedToday >= rule.maxSessionsPerDay
    val cooldownActive = hasQuota && !isActive && rule.cooldownUntilMillis > nowMs

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgCard,
        title = {
            Text(
                text = if (hasQuota) "${rule.appName} Session Quota" else "${rule.appName} Research Session",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = FgText
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    isNightFocusLocked -> {
                        Text(
                            text = "Night Focus Active (8:00 PM – 8:00 AM)\n\n${rule.appName} is strictly locked during Night Focus to protect sleep. Timed sessions unlock at 8:00 AM.\n\n(AI Chatbots & YT Studio remain open 24/7.)",
                            fontSize = 13.sp,
                            color = WarningAmber
                        )
                    }
                    isActive -> {
                        val rem = ScheduleManager.formatRemainingDuration(rule.researchSessionExpiresAt, nowMs)
                        val quotaInfo = if (hasQuota) " (Session $usedToday/${rule.maxSessionsPerDay})" else ""
                        Text(
                            text = "Active session$quotaInfo: $rem. ${rule.appName} will lock automatically when time completes.",
                            fontSize = 13.sp,
                            color = SkyResearch
                        )
                        Button(
                            onClick = onEndSession,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = DangerRed),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Lock Now", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    quotaExhausted -> {
                        Text(
                            text = "Daily Quota Exhausted ($usedToday/${rule.maxSessionsPerDay} sessions used today).\n\nResets automatically tomorrow at midnight.",
                            fontSize = 13.sp,
                            color = DangerRed
                        )
                    }
                    cooldownActive -> {
                        val cdRem = ScheduleManager.formatRemainingDuration(rule.cooldownUntilMillis, nowMs)
                        Text(
                            text = "Mandatory Cooldown Active ($cdRem).\n\nDaily Sessions Used: $usedToday/${rule.maxSessionsPerDay}. Wait for cooldown to finish before starting the next session.",
                            fontSize = 13.sp,
                            color = WarningAmber
                        )
                    }
                    hasQuota -> {
                        Text(
                            text = "Quota: $usedToday/${rule.maxSessionsPerDay} sessions used today.\nEach session unlocks ${rule.appName} for ${rule.sessionDurationMinutes} min, followed by a ${rule.cooldownMinutes}-minute cooldown.",
                            fontSize = 13.sp,
                            color = FgSub
                        )
                        Button(
                            onClick = { onStartMinutes(rule.sessionDurationMinutes) },
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoFocus),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Start ${rule.sessionDurationMinutes}m Session (${usedToday + 1}/${rule.maxSessionsPerDay})",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    else -> {
                        Text(
                            text = "Choose how long to temporarily allow ${rule.appName} for focused research. It automatically locks when time expires (or at 8:00 PM).",
                            fontSize = 13.sp,
                            color = FgSub
                        )
                        val presets = listOf(15, 30, 45, 60)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            presets.forEach { mins ->
                                Button(
                                    onClick = { onStartMinutes(mins) },
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = IndigoFocus),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("${mins}m", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = FgSub)
            }
        }
    )
}
