@echo off
cd /d "%~dp0"
rem Server to join. Use localhost to play on this PC, or the address your friend gives you.
set "HOST=localhost"
set "PORT=5555"
rem Finds Java 21: JAVA_HOME first, then a Temurin 21 install, then whatever "java" is on PATH.
set "JAVA=java"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA=%JAVA_HOME%\bin\java.exe"
if "%JAVA%"=="java" for /d %%D in ("%ProgramFiles%\Eclipse Adoptium\jdk-21*") do set "JAVA=%%~D\bin\java.exe"
"%JAVA%" -cp rival-keeps-1.0-all.jar com.rivalkeeps.client.ClientMain --host %HOST% --port %PORT%
if errorlevel 1 pause
