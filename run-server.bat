@echo off
cd /d "%~dp0"
java -cp target\rival-keeps-1.0-all.jar com.rivalkeeps.server.ServerMain --port 5555 --db data\rivalkeeps.db
