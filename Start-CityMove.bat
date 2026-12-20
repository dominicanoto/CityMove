@echo off
setlocal
title CityMove Launcher
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0Start-CityMove.ps1"
set "RESULT=%ERRORLEVEL%"
echo.
if not "%RESULT%"=="0" echo CityMove could not start completely. Read the message above.
pause
exit /b %RESULT%
