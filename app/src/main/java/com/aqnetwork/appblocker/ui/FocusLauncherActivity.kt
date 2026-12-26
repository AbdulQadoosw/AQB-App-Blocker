package com.aqnetwork.appblocker.ui

import android.content.Intent
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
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
import com.aqnetwork.appblocker.model.ScheduleManager
import com.aqnetwork.appblocker.model.UrgeSurfingTracker
import com.aqnetwork.appblocker.scanner.InstalledAppInfo
import com.aqnetwork.appblocker.scanner.InstalledAppsScanner
import com.aqnetwork.appblocker.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Option B: Minimalist Focus Home Launcher.
 * Displays ONLY allowed/productive apps while completely hiding Permanent Stealth apps,
 * hidden-on-launcher apps, and currently blocked distractions without requiring Root/ADB.
 */
class FocusLauncherActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppRuleRepository.initialize(applicationContext)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    // Home launchers do not exit on Back press
                }
            }
        )

        setContent {
            AqnAppBlockerTheme {
                FocusHomeScreen(
                    onOpenManager = {
                        startActivity(Intent(this, MainActivity::class.java))
                    }
                )
            }
        }
    }
}

@Composable
private fun FocusHomeScreen(
    onOpenManager: () -> Unit
) {
    val context = LocalContext.current
    val allRules by AppRuleRepository.allRulesFlow.collectAsState()
    val urgesResisted by AppRuleRepository.urgesResistedTodayFlow.collectAsState()
    val shortsBlocked by AppRuleRepository.shortsBlockedTodayFlow.collectAsState()

    var clockText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }
    var focusStatus by remember { mutableStateOf(ScheduleManager.getNightFocusStatus()) }
    var searchQuery by remember { mutableStateOf("") }
    var installedApps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }

    LaunchedEffect(Unit) {
        val all = withContext(Dispatchers.IO) {
            InstalledAppsScanner.scanLaunchableApps(
                context = context,
                includeProtectedProductivity = true,
                loadIcons = true
            )
        }
        installedApps = all
    }

    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("hh:mm a", Locale.US)
        val dateFmt = SimpleDateFormat("EEEE, MMM d", Locale.US)
        while (true) {
            val now = Date()
            clockText = timeFmt.format(now)
            dateText = dateFmt.format(now)
            AppRuleRepository.checkAndSyncTimeLimits()
            focusStatus = ScheduleManager.getNightFocusStatus()
            delay(5000L)
        }
    }

    val ruleMap = remember(allRules) {
        allRules.associateBy { it.packageName.lowercase() }
    }
    val query = searchQuery.trim().lowercase()

    // Strictly hide: Permanent Stealth apps, Hidden-on-Launcher apps, AND currently blocked apps!
    val visibleLauncherApps = remember(installedApps, ruleMap, query, focusStatus) {
        installedApps.filter { app ->
            val pkg = app.packageName.lowercase()
            val rule = ruleMap[pkg]
            val hidden = rule?.isHiddenFromLauncher() == true
            val blocked = AppRuleRepository.evaluatePackageNow(pkg).isBlocked
            !hidden && !blocked && (query.isEmpty() || app.appName.lowercase().contains(query))
        }
    }

    val savedMinutes = UrgeSurfingTracker.estimateMinutesSaved(urgesResisted, shortsBlocked)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgMain)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Minimalist Clock Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = clockText.ifEmpty { "--:--" },
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = FgText
                )
                Text(
                    text = dateText,
                    fontSize = 13.sp,
                    color = FgSub
                )
            }
            Surface(
                onClick = onOpenManager,
                color = BgCard,
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = null, tint = PrimaryEmerald, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("AQN Shield", color = FgText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Focus & Scientific Scoreboard Strip
        Surface(
            color = if (focusStatus.isLocked) Color(0xFF1E1B4B) else BgCard,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = focusStatus.title,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (focusStatus.isLocked) Color(0xFFC7D2FE) else PrimaryEmerald
                    )
                    Text(
                        text = "Resisted: $urgesResisted • Shorts Blocked: $shortsBlocked • Saved ~${savedMinutes}m",
                        fontSize = 11.sp,
                        color = FgSub
                    )
                }
                Text(
                    text = focusStatus.remainingText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }

        // Search Visible Apps
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search allowed apps...", color = FgSub, fontSize = 13.sp) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = FgSub) },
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

        // Minimalist Allowed Apps List
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(visibleLauncherApps, key = { it.packageName }) { app ->
                val bmp = remember(app.packageName, app.icon) {
                    try {
                        app.icon?.toBitmap(width = 72, height = 72)?.asImageBitmap()
                    } catch (_: Exception) {
                        null
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BgCard.copy(alpha = 0.7f))
                        .clickable {
                            val launch = context.packageManager.getLaunchIntentForPackage(app.packageName)
                            if (launch != null) {
                                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(launch)
                            } else {
                                Toast.makeText(context, "Unable to launch ${app.appName}", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = app.appName,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(6.dp))
                        )
                    } else {
                        Icon(Icons.Filled.Shield, contentDescription = null, tint = PrimaryEmerald, modifier = Modifier.size(28.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = app.appName,
                        color = FgText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (app.isProtectedAllowed) {
                        Text(
                            text = "24/7 Safe",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryEmerald
                        )
                    }
                }
            }
        }

        // Bottom Essential Dock (Phone & Camera)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    try {
                        context.startActivity(Intent(Intent.ACTION_DIAL).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {}
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = BgCard),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Filled.Call, contentDescription = "Phone", tint = PrimaryEmerald, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Phone", color = FgText, fontSize = 13.sp)
            }
            Button(
                onClick = {
                    try {
                        context.startActivity(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {}
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = BgCard),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Filled.CameraAlt, contentDescription = "Camera", tint = PrimaryEmerald, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Camera", color = FgText, fontSize = 13.sp)
            }
        }
    }
}
