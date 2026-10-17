@echo off
title Install and Launch Touchpad Remote on Phone
set ADB="%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"

if not exist %ADB% (
    echo ADB not found at %ADB%
    pause
    exit /b 1
)

echo =========================================================
echo    Installing Touchpad Remote onto your Phone...
echo =========================================================
echo.
echo Checking device status:
%ADB% devices
echo.
echo Installing TouchpadRemote.apk...
%ADB% install -r -d "%~dp0TouchpadRemote.apk"
if %ERRORLEVEL% NEQ 0 (
    echo.
    echo Installation failed! 
    echo Please make sure your phone screen is unlocked and you tapped "Allow" on the USB Debugging popup.
    pause
    exit /b 1
)

echo.
echo Launching application on your phone...
%ADB% shell am start -n "com.touchpad.controller/.MainActivity"
echo.
echo =========================================================
echo    Touchpad Remote successfully launched on your phone!
echo =========================================================
pause
