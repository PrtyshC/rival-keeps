@echo off
cd /d "%~dp0"
rem Server to join. Use localhost to play on this PC, or the address your friend gives you.
set "HOST=localhost"
set "PORT=5555"
rem Finds Java 21: JAVA_HOME first, then a Temurin 21 install, then whatever "java" is on PATH.
set "JAVA=java"
if defined JAVA_HOME if exist "%JAVA_HOME%\bin\java.exe" set "JAVA=%JAVA_HOME%\bin\java.exe"
if "%JAVA%"=="java" for /d %%D in ("%ProgramFiles%\Eclipse Adoptium\jdk-21*") do set "JAVA=%%~D\bin\java.exe"
rem The jar is in the release folder, or in target\ after "mvn clean package".
set "JAR=target\rival-keeps-1.0-all.jar"
if exist "rival-keeps-1.0-all.jar" set "JAR=rival-keeps-1.0-all.jar"
if not exist "%JAR%" (echo Game jar not found. Run "mvn clean package" first, or unzip the release folder. & pause & exit /b 1)
"%JAVA%" -cp "%JAR%" com.rivalkeeps.client.ClientMain --host %HOST% --port %PORT%
if errorlevel 1 pause
