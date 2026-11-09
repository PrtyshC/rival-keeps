@echo off
cd /d "%~dp0"
java -cp target\rival-keeps-1.0-all.jar com.rivalkeeps.client.ClientMain --host localhost --port 5555
