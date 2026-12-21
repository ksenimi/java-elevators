@echo off
setlocal
cd /d "%~dp0"
set "JAVA=java"
if exist "%ProgramFiles%\Java\jre-1.8\lib\ext\jfxrt.jar" set "JAVA=%ProgramFiles%\Java\jre-1.8\bin\java.exe"
"%JAVA%" -Dfile.encoding=UTF-8 -jar bin\Lifts.jar %*
if errorlevel 1 (
  echo Please use Java 8 with JavaFX, or see README.md for JDK 17.
  pause
)
