@echo off
setlocal
cd /d "%~dp0"
java -cp "bin\Lifts.jar;bin\checks.jar" lift.Checks
if errorlevel 1 (
  pause
  exit /b 1
)
pause
