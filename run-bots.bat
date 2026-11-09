@echo off
cd /d "%~dp0"
java -cp target\rival-keeps-1.0-all.jar com.rivalkeeps.bot.BotMain --host localhost --port 5555 --matches 10
