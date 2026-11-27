@echo off
cd /d "%~dp0"
where gradle >nul 2>&1 || (echo Install Gradle 8.9 or use Android Studio. & exit /b 1)
call gradle :app:assembleDebug
if errorlevel 1 exit /b 1
echo APK: app\build\outputs\apk\debug\app-debug.apk
