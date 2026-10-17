@echo off
title Build Mobile Touchpad Android APK
cd /d "%~dp0android"

echo ======================================================
echo    Building Android Application (Java)...
echo ======================================================

if exist "gradlew.bat" (
    call gradlew.bat assembleDebug
) else (
    "%USERPROFILE%\.gradle\wrapper\dists\gradle-8.2-bin\bbg7u40eoinfdyxsxr3z4i7ta\gradle-8.2\bin\gradle.bat" assembleDebug
)

echo.
echo Build finished! Debug APK located in:
echo android\app\build\outputs\apk\debug\app-debug.apk
pause
