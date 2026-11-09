# Rival Keeps

A real-time two-player castle siege game in Java. Two feudal lords each hold a castle at opposite ends of a battlefield. You earn gold by typing arrow-key sequences quickly and without mistakes, then spend it on troops, towers, upgrades, and powers. The first lord to destroy the other's castle wins.

Built as a solo project for NYU CS6103 (Java). The full build plan is in [spec](spec).

**Status:** Phase 0 (setup and skeleton). The project builds, runs its one test, and opens an empty window. Game logic, networking, and the database come in later phases.

## Requirements

- **JDK 21** (Temurin 21 recommended). Java 8 will not work.
- **Maven 3.9 or newer**
- Windows is the primary target. The batch files are Windows-only.

Check your setup:

```
java -version      (must say 21)
mvn -version
```

## Build

```
mvn clean package
```

This runs the tests and produces `target\rival-keeps-1.0-all.jar`, which contains the game and the SQLite driver.

## Run

| Script | What it starts |
|---|---|
| `run-server.bat` | The game server on port 5555 (stub in Phase 0; prints `started`) |
| `run-client.bat` | The Swing client, an empty 1280×720 window (Phase 0) |
| `run-bots.bat` | Headless test bots (stub in Phase 0; prints `started`) |

The batch files call `java -cp target\rival-keeps-1.0-all.jar ...`, so `java` must resolve to JDK 21 on your PATH.

## Project layout

```
pom.xml                 Maven build (Java 21, SQLite JDBC, JUnit 5, Surefire, Shade)
src/main/java/com/rivalkeeps/
  client/               Swing client (ClientMain)
  server/               Game server (ServerMain)
  bot/                  Headless test bots (BotMain)
  shared/               Protocol and game data shared by client and server (empty for now)
src/test/java/          JUnit tests
assets/                 Art, sound, and font files (added in later phases)
data/                   SQLite database, created at runtime (git-ignored)
```

## Libraries

| Library | Use |
|---|---|
| `org.xerial:sqlite-jdbc` | SQLite database driver |
| JUnit 5 (`junit-jupiter`) | Unit tests |
| Maven Surefire | Runs the tests |
| Maven Shade | Builds the single runnable jar |

Logging uses `java.util.logging` from the standard library. No other libraries are used.

## Art and credits

Art, sound, and fonts are not in the repository yet. `assets/CREDITS.md` will list each pack, its link, and its license when they are added.

## Known limits

- Passwords will travel over plain TCP. This is a known limit of the course project and will be stated in the presentation.
