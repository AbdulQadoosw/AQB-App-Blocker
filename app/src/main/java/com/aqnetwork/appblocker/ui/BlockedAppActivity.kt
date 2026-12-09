package com.aqnetwork.appblocker.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aqnetwork.appblocker.service.BlockScreenRouter
import com.aqnetwork.appblocker.ui.theme.*

/**
 * Full-screen Dark Enterprise Block Screen launched instantaneously when a blocked app
 * or tampered Settings screen is intercepted.
 */
class BlockedAppActivity : ComponentActivity() {

    private val appNameState = mutableStateOf("Application")
    private val pkgNameState = mutableStateOf("")
    private val reasonTitleState = mutableStateOf("This App is Blocked")
    private val reasonDetailState = mutableStateOf("")
    private val isTamperState = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        extractIntentExtras(intent)

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    navigateToHomeAndFinish()
                }
            }
        )

        setContent {
            AqnAppBlockerTheme {
                BlockedOverlayContent(
                    appName = appNameState.value,
                    packageName = pkgNameState.value,
                    reasonTitle = reasonTitleState.value,
                    reasonDetail = reasonDetailState.value,
                    isTamper = isTamperState.value,
                    onReturnHome = { navigateToHomeAndFinish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIntentExtras(intent)
    }

    private fun extractIntentExtras(intent: Intent?) {
        appNameState.value = intent?.getStringExtra(BlockScreenRouter.EXTRA_APP_NAME) ?: "Application"
        pkgNameState.value = intent?.getStringExtra(BlockScreenRouter.EXTRA_BLOCKED_PACKAGE) ?: ""
        reasonTitleState.value = intent?.getStringExtra(BlockScreenRouter.EXTRA_REASON_TITLE) ?: "App Blocked"
        reasonDetailState.value = intent?.getStringExtra(BlockScreenRouter.EXTRA_REASON_DETAIL) ?: ""
        isTamperState.value = intent?.getBooleanExtra(BlockScreenRouter.EXTRA_IS_TAMPER_BLOCK, false) ?: false
    }

    private fun navigateToHomeAndFinish() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }
}

@Composable
private fun BlockedOverlayContent(
    appName: String,
    packageName: String,
    reasonTitle: String,
    reasonDetail: String,
    isTamper: Boolean,
    onReturnHome: () -> Unit
) {
    val accent = if (isTamper) DangerRed else IndigoFocus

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
                color = accent.copy(alpha = 0.18f),
                shape = CircleShape,
                modifier = Modifier.size(84.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isTamper) Icons.Filled.Lock else Icons.Filled.Shield,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }

            Text(
                text = if (isTamper) "Protection Guard Active" else "This app is blocked",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = FgText,
                textAlign = TextAlign.Center
            )

            Text(
                text = "$appName ($packageName)",
                fontSize = 13.sp,
                color = FgSub,
                textAlign = TextAlign.Center
            )

            Card(
                colors = CardDefaults.cardColors(containerColor = BgCard),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = reasonTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                        textAlign = TextAlign.Center
                    )
                    if (reasonDetail.isNotBlank()) {
                        Text(
                            text = reasonDetail,
                            fontSize = 13.sp,
                            color = FgText,
                            textAlign = TextAlign.Center
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Allowed 24/7: YouTube Studio, ChatGPT, Claude, Gemini, Perplexity & Calling.",
                        fontSize = 11.5.sp,
                        color = PrimaryEmerald,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = onReturnHome,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "Return to Home Screen",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
    }
}
