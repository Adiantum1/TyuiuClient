@echo off
call gradlew.bat assembleRelease
if %ERRORLEVEL% EQU 0 (
    echo.
    echo APK ready: app\build\outputs\apk\release\app-release.apk
)
pause
