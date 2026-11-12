@echo off
cd /d "%~dp0"
rem The game needs Java 21. Change this one line if Java 21 is installed somewhere else.
set "JAVA_HOME=C:\Program Files\Eclipse Adoptium\jdk-21.0.8.9-hotspot"
if not exist "%JAVA_HOME%\bin\java.exe" (echo Java 21 not found at "%JAVA_HOME%". Edit JAVA_HOME in this file. & exit /b 1)
set "PATH=%JAVA_HOME%\bin;%PATH%"
java -cp target\rival-keeps-1.0-all.jar com.rivalkeeps.bot.BotMain --host localhost --port 5555 --matches 20 --seconds 60 %*
