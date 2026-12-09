# AQN App Blocker — Mobile Version 2 (Android Native App)

**AQN App Blocker (v2)** (`com.aqnetwork.appblocker`) is a dedicated, ultra-lightweight (**~3–5 MB Release APK**) Android application written in **Native Kotlin & Jetpack Compose**. Unlike Version 1 (`com.aqnetwork.protector`, which runs a local DNS/VPN shield for websites), Version 2 works at the **Android Accessibility & Window Layer** to instantly close and block restricted mobile apps in ~0.1 seconds — with zero VPN conflicts so both v1 and v2 can run side-by-side on the same phone!

---

## Key Features

1. **Instant App Blocking (~0.1s Interception):**
   - Uses `AqnAppBlockerService` (`AccessibilityService`) to detect foreground app launches immediately (`TYPE_WINDOW_STATE_CHANGED`), return to Home (`GLOBAL_ACTION_HOME`), and display a full-screen dark **BlockedAppActivity** overlay.
   - Includes a **5-second watchdog timer** inside the active service so expired daytime timers or the 8:00 PM Night Focus lock close an already-open app immediately without waiting for an app switch.

2. **Three Flexible Blocking Modes Per App:**
   - **Permanent (Stealth & Irreversible):** Locks the selected app forever and completely hides it from Dashboard cards, Active Rules, and All Phone Apps lists ("zero visual trace").
   - **Time-Based Schedule:** Enforce custom blocking hours in 24-hour `HH:mm` format — supports both overnight windows (`20:00` → `08:00` or `20:00` → `12:00`) and daytime hours (`09:00` → `17:00`).
   - **Manual Toggle:** Switch `ON` or `OFF` anytime; optionally links with Night Focus or Daytime Timed Research.

3. **Night Focus Lock (`8:00 PM – 8:00 AM`) + Daytime Timed Research:**
   - Automatically detects installed social media, video, and browser apps on first launch and enrolls them in the **8:00 PM – 8:00 AM** strict Night Focus lock.
   - During **8:00 AM – 8:00 PM**, browser/YouTube presets allow **15 / 30 / 45 / 60-minute Timed Research Sessions** (strictly capped at 8:00 PM).

4. **24/7 Safe Allowlist (Always Open):**
   - **YouTube Studio** (`com.google.android.apps.youtube.creator`)
   - **AI Chatbots:** ChatGPT (`com.openai.chatgpt`), Claude (`com.anthropic.claude`), Google Gemini (`com.google.android.apps.bard`), Perplexity (`ai.perplexity.app.android`), DeepSeek (`com.deepseek.chat`), Grok (`ai.x.grok`), Microsoft Copilot (`com.microsoft.copilot`)
   - **Essential Calling / SMS / Core System Apps** and **AQN Protector v1** (`com.aqnetwork.protector`)

5. **Multi-Layer Anti-Tamper Protection:**
   - **Settings Guard:** Normal Settings (Wi-Fi, Bluetooth, Display) stay accessible, while Force Stop, Uninstall, Clear Data, Accessibility Off, Device Admin Deactivate, and Date/Time clock tampering are automatically blocked while focus locks are active.
   - **Device Admin Guard:** Prevents direct app uninstallation.
   - **Boot Auto-Sync:** Automatically restores state across reboots via `BootReceiver`.

---

## How to Build the APK

### Option 1: 1-Click GitHub Actions Cloud Build (Recommended — No Android Studio Needed)
A complete CI workflow is configured at `.github/workflows/build_apk.yml`.
1. Push the `mobile-v2/` directory to a GitHub repository (`main` or `master` branch).
2. Open the **Actions** tab on GitHub (or run manually via **Run workflow**).
3. GitHub Actions automatically runs all **JUnit4 unit tests** (`testDebugUnitTest`), builds the R8-minified **Release APK** (`assembleRelease`) and **Debug APK** (`assembleDebug`), and uploads both under **Artifacts**:
   - `AQN-App-Blocker-v2-Release-APK` *(Recommended for phone installation, ~3–5 MB)*
   - `AQN-App-Blocker-v2-Debug-APK`

### Option 2: Local Build (Android Studio or `Build-Local-APK.bat`)
1. Open `E:\Tools\AQN_Protector\mobile-v2` in **Android Studio** (JDK 17 + Android SDK 34).
2. Or double-click `Build-Local-APK.bat` once JDK 17 & Android SDK are configured.

---

## Phone Installation & Permission Setup (Important!)

1. Transfer and install the `.apk` on your Android device (Android 8.0 / API 26+).
2. **Android 13 / 14 / 15 Sideload Note ("Restricted Setting"):**
   If Android blocks enabling Accessibility on a sideloaded APK:
   - Open **Phone Settings → Apps → AQN App Blocker**.
   - Tap the **3 dots (⋮)** in the top-right corner.
   - Tap **"Allow restricted settings"** and confirm with your PIN/Fingerprint.
3. Open **AQN App Blocker → Settings** tab and complete the **4-Step Setup Checklist**:
   - **1. Accessibility Shield:** Enable *AQN App Blocker Shield* in Accessibility Settings.
   - **2. Device Admin Guard:** Activate Device Admin for anti-uninstall protection.
   - **3. Display Over Other Apps:** Allow overlay display so the block screen appears smoothly.
   - **4. Unrestricted Battery Usage:** Exempt AQN App Blocker from battery killers (especially important on Xiaomi/MIUI, Samsung, Vivo, Oppo, and Tecno devices).
