@echo off
cd /d "%~dp0"
echo ============================================================
echo   AQN App Blocker v2 - Unit Test & Local APK Builder
echo ============================================================
echo.

where java >nul 2>&1
if %errorlevel% NEQ 0 (
    echo [ERROR] JDK 17 not found in PATH.
    echo Use GitHub Actions (.github\workflows\build_apk.yml) for 1-click cloud APK builds,
    echo OR install Android Studio / JDK 17 + Android SDK first.
    pause
    exit /b 1
)

echo [1/3] Running JUnit4 Unit Tests...
call gradlew.bat testDebugUnitTest --stacktrace
if %errorlevel% NEQ 0 (
    echo [ERROR] Unit tests failed!
    pause
    exit /b 1
)

echo.
echo [2/3] Building Minified Release APK...
call gradlew.bat assembleRelease --stacktrace
if %errorlevel% NEQ 0 (
    echo [ERROR] Release build failed!
    pause
    exit /b 1
)

echo.
echo [3/3] Building Debug APK...
call gradlew.bat assembleDebug --stacktrace
if %errorlevel% NEQ 0 (
    echo [ERROR] Debug build failed!
    pause
    exit /b 1
)

echo.
echo ============================================================
echo   Build Completed Successfully!
echo   Release APK: app\build\outputs\apk\release\app-release.apk
echo   Debug APK:   app\build\outputs\apk\debug\app-debug.apk
echo ============================================================
pause
