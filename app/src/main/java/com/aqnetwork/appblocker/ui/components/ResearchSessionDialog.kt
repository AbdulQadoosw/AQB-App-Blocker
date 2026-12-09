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
    val isActive = rule.researchSessionActive && rule.researchSessionExpiresAt > System.currentTimeMillis()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgCard,
        title = {
            Text(
                text = "${rule.appName} Research Session",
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
                            text = "Night Focus Active (8:00 PM – 8:00 AM)\n\n${rule.appName} is strictly locked during Night Focus to protect sleep. Timed research unlocks automatically at 8:00 AM.\n\n(AI Chatbots & YT Studio remain open 24/7.)",
                            fontSize = 13.sp,
                            color = WarningAmber
                        )
                    }
                    isActive -> {
                        val rem = ScheduleManager.formatRemainingDuration(rule.researchSessionExpiresAt)
                        Text(
                            text = "Timed research active ($rem). ${rule.appName} is temporarily allowed and will automatically lock when the timer ends.",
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
