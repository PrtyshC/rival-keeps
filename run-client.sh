#!/bin/sh
# Starts one player's window. HOST is the server to join: localhost, or the address a friend gives you.
# Needs Java 21 (set JAVA_HOME, or have java 21 on PATH).
HOST="${HOST:-localhost}"
cd "$(dirname "$0")" || exit 1
JAR=target/rival-keeps-1.0-all.jar
[ -f rival-keeps-1.0-all.jar ] && JAR=rival-keeps-1.0-all.jar
[ -f "$JAR" ] || { echo "Game jar not found. Run mvn clean package first, or unzip the release folder." >&2; exit 1; }
JAVACMD="${JAVA_HOME:+$JAVA_HOME/bin/}java"
exec "$JAVACMD" -cp "$JAR" com.rivalkeeps.client.ClientMain --host "$HOST" --port 5555
