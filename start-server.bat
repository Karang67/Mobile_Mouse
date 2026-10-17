@echo off
title Mobile Touchpad - Desktop Companion Server
cd /d "%~dp0desktop"

echo ======================================================
echo    Starting Desktop Companion Server...
echo ======================================================

if not exist "node_modules" (
    echo Installing dependencies...
    npm install
)

npm start
pause
