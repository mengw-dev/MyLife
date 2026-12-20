@echo off
setlocal
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0deploy\windows\MyLife.ps1" -Action Choose
if errorlevel 1 (
  pause
  exit /b 1
)
exit /b 0
