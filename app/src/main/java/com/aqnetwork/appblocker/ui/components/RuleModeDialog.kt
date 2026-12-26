package com.aqnetwork.appblocker.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aqnetwork.appblocker.model.AppRule
import com.aqnetwork.appblocker.model.BlockMode
import com.aqnetwork.appblocker.model.ScheduleManager
import com.aqnetwork.appblocker.ui.theme.*

@Composable
fun RuleModeDialog(
    appName: String,
    packageName: String,
    existingRule: AppRule?,
    onDismiss: () -> Unit,
    onSave: (
        mode: BlockMode,
        schedStart: String,
        schedEnd: String,
        nightFocusEnabled: Boolean,
        allowTimedResearch: Boolean,
        hiddenOnLauncher: Boolean,
        urgePauseEnabled: Boolean,
        maxSessionsPerDay: Int,
        sessionDurationMinutes: Int,
        cooldownMinutes: Int
    ) -> Unit,
    onRemove: (() -> Unit)? = null
) {
    var selectedMode by remember { mutableStateOf(existingRule?.mode ?: BlockMode.TIME_BASED) }
    var schedStart by remember {
        mutableStateOf(existingRule?.scheduleStart?.ifBlank { "20:00" } ?: "20:00")
    }
    var schedEnd by remember {
        mutableStateOf(existingRule?.scheduleEnd?.ifBlank { "08:00" } ?: "08:00")
    }
    var nightFocusEnabled by remember {
        mutableStateOf(existingRule?.nightFocusEnabled ?: false)
    }
    var allowTimedResearch by remember {
        mutableStateOf(existingRule?.allowTimedResearch ?: false)
    }
    var hiddenOnLauncher by remember {
        mutableStateOf(existingRule?.hiddenOnLauncher ?: false)
    }
    var urgePauseEnabled by remember {
        mutableStateOf(existingRule?.urgePauseEnabled ?: false)
    }
    var quotaEnabled by remember {
        mutableStateOf((existingRule?.maxSessionsPerDay ?: 0) > 0)
    }
    var maxSessionsText by remember {
        mutableStateOf((existingRule?.maxSessionsPerDay?.takeIf { it > 0 } ?: 2).toString())
    }
    var sessionMinsText by remember {
        mutableStateOf((existingRule?.sessionDurationMinutes?.takeIf { it > 0 } ?: 15).toString())
    }
    var cooldownMinsText by remember {
        mutableStateOf((existingRule?.cooldownMinutes?.takeIf { it > 0 } ?: 180).toString())
    }
    var confirmPermanent by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = BgCard,
        title = {
            Column {
                Text(
                    text = appName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = FgText
                )
                Text(
                    text = packageName,
                    fontSize = 11.sp,
                    color = FgSub
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Select Blocking Mode",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = FgSub
                )

                // Mode 1: Permanent (Stealth)
                ModeOptionRow(
                    selected = selectedMode == BlockMode.PERMANENT,
                    title = "Permanent (Stealth & Irreversible)",
                    subtitle = "Locks forever and hides completely from all lists & Focus Launcher.",
                    accentColor = DangerRed,
                    onClick = {
                        selectedMode = BlockMode.PERMANENT
                        validationError = null
                    }
                )

                if (selectedMode == BlockMode.PERMANENT) {
                    Surface(
                        color = DangerRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = confirmPermanent,
                                onCheckedChange = {
                                    confirmPermanent = it
                                    validationError = null
                                },
                                colors = CheckboxDefaults.colors(checkedColor = DangerRed)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "I understand this cannot be viewed, edited, or unblocked ever again.",
                                fontSize = 12.sp,
                                color = Color(0xFFFCA5A5)
                            )
                        }
                    }
                }

                // Mode 2: Time-Based Schedule
                ModeOptionRow(
                    selected = selectedMode == BlockMode.TIME_BASED,
                    title = "Time-Based Schedule",
                    subtitle = "Automatically locks & unlocks at exact HH:mm hours.",
                    accentColor = IndigoFocus,
                    onClick = {
                        selectedMode = BlockMode.TIME_BASED
                        validationError = null
                    }
                )

                if (selectedMode == BlockMode.TIME_BASED) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = schedStart,
                            onValueChange = {
                                schedStart = it
                                validationError = null
                            },
                            label = { Text("Start (HH:mm)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = FgText,
                                unfocusedTextColor = FgText,
                                focusedBorderColor = IndigoFocus,
                                unfocusedBorderColor = Border
                            )
                        )
                        OutlinedTextField(
                            value = schedEnd,
                            onValueChange = {
                                schedEnd = it
                                validationError = null
                            },
                            label = { Text("End (HH:mm)", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = FgText,
                                unfocusedTextColor = FgText,
                                focusedBorderColor = IndigoFocus,
                                unfocusedBorderColor = Border
                            )
                        )
                    }
                    Text(
                        text = "Supports overnight windows (e.g. 20:00 to 08:00) & daytime hours.",
                        fontSize = 11.sp,
                        color = FgSub
                    )
                }

                // Mode 3: Manual Toggle & Quotas
                ModeOptionRow(
                    selected = selectedMode == BlockMode.MANUAL,
                    title = "Manual (Control & Session Quota)",
                    subtitle = "Switchable ON/OFF or strict Max Sessions + Cooldown.",
                    accentColor = PrimaryEmerald,
                    onClick = {
                        selectedMode = BlockMode.MANUAL
                        validationError = null
                    }
                )

                if (selectedMode == BlockMode.MANUAL) {
                    Column(
                        modifier = Modifier.padding(start = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Lock during Night Focus (8 PM – 8 AM)",
                                fontSize = 12.sp,
                                color = FgText,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = nightFocusEnabled,
                                onCheckedChange = { nightFocusEnabled = it }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Daily Session Quota & Cooldown",
                                fontSize = 12.sp,
                                color = FgText,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = quotaEnabled,
                                onCheckedChange = {
                                    quotaEnabled = it
                                    if (it) allowTimedResearch = true
                                }
                            )
                        }

                        if (quotaEnabled) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = maxSessionsText,
                                    onValueChange = { maxSessionsText = it; validationError = null },
                                    label = { Text("Max/Day", fontSize = 10.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = FgText,
                                        unfocusedTextColor = FgText,
                                        focusedBorderColor = IndigoFocus,
                                        unfocusedBorderColor = Border
                                    )
                                )
                                OutlinedTextField(
                                    value = sessionMinsText,
                                    onValueChange = { sessionMinsText = it; validationError = null },
                                    label = { Text("Mins", fontSize = 10.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = FgText,
                                        unfocusedTextColor = FgText,
                                        focusedBorderColor = IndigoFocus,
                                        unfocusedBorderColor = Border
                                    )
                                )
                                OutlinedTextField(
                                    value = cooldownMinsText,
                                    onValueChange = { cooldownMinsText = it; validationError = null },
                                    label = { Text("Cooldown(m)", fontSize = 10.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1.2f),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = FgText,
                                        unfocusedTextColor = FgText,
                                        focusedBorderColor = IndigoFocus,
                                        unfocusedBorderColor = Border
                                    )
                                )
                            }
                            Text(
                                text = "e.g. 2 sessions × 15 min, then 180 min (3h) cooldown.",
                                fontSize = 10.5.sp,
                                color = FgSub
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Allow Daytime Research Timer (15–60m)",
                                    fontSize = 12.sp,
                                    color = FgText,
                                    modifier = Modifier.weight(1f)
                                )
                                Switch(
                                    checked = allowTimedResearch,
                                    onCheckedChange = { allowTimedResearch = it }
                                )
                            }
                        }
                    }
                }

                // Focus Launcher Hide & 7s Urge Pause options (available for Schedule & Manual modes)
                if (selectedMode != BlockMode.PERMANENT) {
                    HorizontalDivider(color = Border)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Hide App in Focus Home Launcher",
                            fontSize = 12.sp,
                            color = FgText,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = hiddenOnLauncher,
                            onCheckedChange = { hiddenOnLauncher = it }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "7s Mindful Breathing Pause (Urge-Surfing)",
                            fontSize = 12.sp,
                            color = FgText,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = urgePauseEnabled,
                            onCheckedChange = { urgePauseEnabled = it }
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = DangerRed
                    )
                }

                if (existingRule != null && !existingRule.isPermanentStealth() && onRemove != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = onRemove,
                        colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFF87171))
                    ) {
                        Text("Remove Block Rule", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedMode == BlockMode.PERMANENT && !confirmPermanent) {
                        validationError = "Please confirm the Permanent Stealth warning checkbox."
                        return@Button
                    }
                    if (selectedMode == BlockMode.TIME_BASED &&
                        (!ScheduleManager.isValidTimeFormat(schedStart) || !ScheduleManager.isValidTimeFormat(schedEnd))
                    ) {
                        validationError = "Enter valid 24-hour times (HH:mm), e.g. 20:00 and 08:00."
                        return@Button
                    }
                    var maxS = 0
                    var durM = 15
                    var cdM = 0
                    if (selectedMode == BlockMode.MANUAL && quotaEnabled) {
                        maxS = maxSessionsText.trim().toIntOrNull() ?: 0
                        durM = sessionMinsText.trim().toIntOrNull() ?: 0
                        cdM = cooldownMinsText.trim().toIntOrNull() ?: -1
                        if (maxS <= 0 || durM <= 0 || cdM < 0) {
                            validationError = "Enter valid numbers for Max/Day (>0), Mins (>0), and Cooldown (>=0)."
                            return@Button
                        }
                    }
                    onSave(
                        selectedMode,
                        schedStart.trim(),
                        schedEnd.trim(),
                        nightFocusEnabled,
                        allowTimedResearch || (maxS > 0),
                        selectedMode == BlockMode.PERMANENT || hiddenOnLauncher,
                        selectedMode != BlockMode.PERMANENT && urgePauseEnabled,
                        maxS,
                        durM,
                        cdM
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (selectedMode == BlockMode.PERMANENT) DangerRed else PrimaryEmerald
                )
            ) {
                Text(
                    text = if (selectedMode == BlockMode.PERMANENT) "Lock Forever" else "Save Rule",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = FgSub)
            }
        }
    )
}

@Composable
private fun ModeOptionRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (selected) accentColor.copy(alpha = 0.16f) else BgMain,
        shape = RoundedCornerShape(10.dp),
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = if (selected) accentColor else Border
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                colors = RadioButtonDefaults.colors(selectedColor = accentColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) FgText else FgSub
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = FgSub
                )
            }
        }
    }
}
