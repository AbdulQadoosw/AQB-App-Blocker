package com.aqnetwork.appblocker.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aqnetwork.appblocker.data.AppRuleRepository
import com.aqnetwork.appblocker.model.UrgeSurfingTracker
import com.aqnetwork.appblocker.service.BlockScreenRouter
import com.aqnetwork.appblocker.ui.theme.*
import kotlinx.coroutines.delay

/**
 * Science-backed 7-second "Urge-Surfing" Breathing Pause screen.
 * Interrupts unconscious System-1 autopilot opening of distracting apps.
 */
class UrgePauseActivity : ComponentActivity() {

    private val targetPkgState = mutableStateOf("")
    private val appNameState = mutableStateOf("Application")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractExtras(intent)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    resistAndGoHome()
                }
            }
        )

        setContent {
            val autoOpen by AppRuleRepository.goalGateAutoOpenFlow.collectAsState()
            val goalText by AppRuleRepository.userGoalStatementFlow.collectAsState()
            AqnAppBlockerTheme {
                UrgePauseScreen(
                    targetPkg = targetPkgState.value,
                    appName = appNameState.value,
                    goalText = goalText,
                    autoOpenAfterCountdown = autoOpen,
                    onStayFocused = { resistAndGoHome() },
                    onContinueToApp = { allowAndLaunchTarget() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractExtras(intent)
    }

    private fun extractExtras(intent: Intent?) {
        targetPkgState.value = intent?.getStringExtra(BlockScreenRouter.EXTRA_BLOCKED_PACKAGE) ?: ""
        appNameState.value = intent?.getStringExtra(BlockScreenRouter.EXTRA_APP_NAME) ?: "Application"
    }

    private fun resistAndGoHome() {
        AppRuleRepository.recordUrgeResisted()
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    private fun allowAndLaunchTarget() {
        val pkg = targetPkgState.value
        if (pkg.isNotBlank()) {
            AppRuleRepository.grantUrgePass(pkg)
            val launchIntent = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent != null) {
                startActivity(launchIntent)
            }
        }
        finish()
    }
}

@Composable
private fun UrgePauseScreen(
    targetPkg: String,
    appName: String,
    goalText: String,
    autoOpenAfterCountdown: Boolean,
    onStayFocused: () -> Unit,
    onContinueToApp: () -> Unit
) {
    var secondsLeft by remember(targetPkg, appName) {
        mutableIntStateOf(UrgeSurfingTracker.DEFAULT_PAUSE_SECONDS)
    }
    var hasNavigated by remember(targetPkg, appName) { mutableStateOf(false) }

    LaunchedEffect(targetPkg, appName, autoOpenAfterCountdown) {
        secondsLeft = UrgeSurfingTracker.DEFAULT_PAUSE_SECONDS
        while (secondsLeft > 0) {
            delay(1000L)
            secondsLeft--
        }
        if (autoOpenAfterCountdown && !hasNavigated) {
            hasNavigated = true
            onContinueToApp()
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "breath")
    val breathScale by infiniteTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3500),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathScale"
    )

    val phaseText = if (secondsLeft > 0) {
        if (breathScale > 1.0f) "Inhale slowly... ($secondsLeft s)" else "Exhale slowly... ($secondsLeft s)"
    } else {
        "Pause Complete"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B1120))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                color = IndigoFocus.copy(alpha = 0.18f),
                shape = CircleShape,
                modifier = Modifier
                    .size(110.dp)
                    .scale(breathScale)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.SelfImprovement,
                        contentDescription = null,
                        tint = PrimaryEmerald,
                        modifier = Modifier.size(52.dp)
                    )
                }
            }

            Text(
                text = phaseText,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = SkyResearch
            )

            Text(
                text = "Goal Growth Check\n$appName",
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = FgText,
                textAlign = TextAlign.Center
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = BgCard),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Kya $appName kholne se aapke Goal mein Growth hogi?",
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = FgText,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Will opening $appName grow you toward your goal right now?",
                        fontSize = 12.5.sp,
                        color = FgSub,
                        textAlign = TextAlign.Center
                    )
                    Surface(
                        color = PrimaryEmerald.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "My Goal: $goalText",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryEmerald,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Button(
                onClick = {
                    if (!hasNavigated) {
                        hasNavigated = true
                        onStayFocused()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryEmerald),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "No — Close & Stay Focused (+1 Win)",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp
                )
            }

            OutlinedButton(
                onClick = {
                    if (!hasNavigated) {
                        hasNavigated = true
                        onContinueToApp()
                    }
                },
                enabled = !autoOpenAfterCountdown && secondsLeft == 0,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                val btnLabel = when {
                    autoOpenAfterCountdown && secondsLeft > 0 ->
                        "Auto-opening $appName in ${secondsLeft}s..."
                    autoOpenAfterCountdown ->
                        "Opening $appName..."
                    secondsLeft > 0 ->
                        "Wait ${secondsLeft}s..."
                    else ->
                        "Yes, Helps Goal — Open $appName"
                }
                Text(
                    text = btnLabel,
                    color = if (secondsLeft > 0 || autoOpenAfterCountdown) FgSub else FgText,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp
                )
            }
        }
    }
}
