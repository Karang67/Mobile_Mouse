@echo off
title Mobile Touchpad Controller - Desktop Server
cd /d "%~dp0desktop"
echo.
echo  Starting Mobile Touchpad Controller Server...
echo  Keep this window open while using the app.
echo.
node src/server.js
pause
