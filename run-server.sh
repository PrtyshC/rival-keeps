#!/bin/sh
# Starts the game server on port 5555. Needs Java 21 (set JAVA_HOME, or have java 21 on PATH).
cd "$(dirname "$0")" || exit 1
JAR=target/rival-keeps-1.0-all.jar
[ -f rival-keeps-1.0-all.jar ] && JAR=rival-keeps-1.0-all.jar
[ -f "$JAR" ] || { echo "Game jar not found. Run mvn clean package first, or unzip the release folder." >&2; exit 1; }
JAVACMD="${JAVA_HOME:+$JAVA_HOME/bin/}java"
exec "$JAVACMD" -cp "$JAR" com.rivalkeeps.server.ServerMain --port 5555 --db data/rivalkeeps.db
