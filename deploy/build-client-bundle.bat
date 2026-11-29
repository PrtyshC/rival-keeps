@echo off
setlocal
rem Builds a Windows folder that testers unzip and run. It includes its own Java 21, so testers install nothing.
rem Usage: deploy\build-client-bundle.bat your-name.duckdns.org
rem Run "mvn clean package" first. The output is build\client-bundle\RivalKeeps-Windows.zip.
set "SERVER=%~1"
if "%SERVER%"=="" (echo Usage: deploy\build-client-bundle.bat server-address & exit /b 1)
cd /d "%~dp0.."

rem Finds a JDK with jpackage: JAVA_HOME first, then a Temurin 21 install. JAVA_HOME is often Java 8 for Maven.
set "JDK=%JAVA_HOME%"
if not exist "%JDK%\bin\jpackage.exe" for /d %%D in ("%ProgramFiles%\Eclipse Adoptium\jdk-21*") do set "JDK=%%~D"
if not exist "%JDK%\bin\jpackage.exe" (echo jpackage not found. Set JAVA_HOME to a JDK 21. & exit /b 1)

set "JAR=target\rival-keeps-1.0-all.jar"
if not exist "%JAR%" (echo %JAR% not found. Run "mvn clean package" first. & exit /b 1)

set "OUT=build\client-bundle"
if exist "%OUT%" rmdir /s /q "%OUT%"
mkdir "%OUT%\input"
copy /y "%JAR%" "%OUT%\input\" >nul

rem The server address is a launcher argument, so the game connects to it with no file to edit.
"%JDK%\bin\jpackage.exe" --type app-image --name RivalKeeps --app-version 1.0 ^
  --input "%OUT%\input" --main-jar rival-keeps-1.0-all.jar --main-class com.rivalkeeps.client.ClientMain ^
  --dest "%OUT%\app" --arguments "--host" --arguments "%SERVER%" --arguments "--port" --arguments "5555"
if errorlevel 1 (echo jpackage failed. & exit /b 1)

rem The game loads its art, sounds and fonts from ./assets, so they sit beside RivalKeeps.exe.
set "APP=%OUT%\app\RivalKeeps"
xcopy /e /i /q "assets\fonts" "%APP%\assets\fonts" >nul
xcopy /e /i /q "assets\sounds" "%APP%\assets\sounds" >nul
xcopy /e /i /q "assets\music" "%APP%\assets\music" >nul
xcopy /e /i /q "assets\third_party\tiny_swords" "%APP%\assets\third_party\tiny_swords" >nul
copy /y "assets\CREDITS.md" "%APP%\assets\" >nul
copy /y "deploy\PLAYERS.txt" "%APP%\" >nul

powershell -NoProfile -Command "Compress-Archive -Path '%APP%' -DestinationPath '%OUT%\RivalKeeps-Windows.zip' -Force"
if errorlevel 1 (echo Could not make the zip. & exit /b 1)
echo.
echo Done: %OUT%\RivalKeeps-Windows.zip (connects to %SERVER%:5555)
