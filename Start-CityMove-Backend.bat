@echo off
setlocal
title CityMove Backend and HTTPS
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0Start-CityMove-Backend.ps1"
set "RESULT=%ERRORLEVEL%"
echo.
if not "%RESULT%"=="0" echo Backend did not start. Check the message above.
pause
exit /b %RESULT%
