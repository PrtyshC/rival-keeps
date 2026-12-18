# Rival Keeps

A real-time, two-player castle siege game written in Java.

**Live site and downloads:** https://rivalkeeps.duckdns.org

**Presentation:** [docs/RivalKeeps-presentation.pdf](docs/RivalKeeps-presentation.pdf) (PDF of the 16-slide deck from the website)

Two rival lords each hold a castle at opposite ends of a battlefield. Gold comes from skill: you earn it by typing arrow-key sequences fast and without mistakes. You spend it on troops to attack, towers to defend, upgrades to grow stronger, and powers to swing a fight. The first lord to destroy the other's castle wins. A ruinously expensive meteor can end the match in one blow.

## Quick start (players)

1. Install **Java 21** (Temurin 21 from https://adoptium.net is the easiest).
2. Download the game from the download section of the Rival Keeps website and unzip it.
3. Double-click `run-client.bat` (Windows) or run `./run-client.sh` (Linux and macOS).
4. Register an account. Either click **Random match** to wait for another player, or pick a level under **Play vs AI** (Easy, Medium, Hard or Very hard) and play the computer straight away.

To play someone over the internet, the host runs the server and gives you its address. Open `run-client.bat`, change `HOST=localhost` to that address, and save. (On Linux or macOS, run `HOST=that-address ./run-client.sh`.)

## Requirements (building from source)

- **JDK 21** (Temurin 21 recommended). Java 8 will not work.
- **Maven 3.9 or newer**
- The `.bat` launchers are for Windows, and `.sh` launchers for Linux and macOS. The Java code runs anywhere.

Check your setup:

```
java -version      (must say 21)
mvn -version
```

## Build

```
mvn clean package
```

This runs the tests (about 2 minutes) and makes `target/rival-keeps-1.0-all.jar`, which holds the game and the SQLite driver. The jar opens the player window when you double-click it.

## Run

| Script | What it starts |
|---|---|
| `run-server.bat` / `run-server.sh` | The game server on port 5555. It creates `data/rivalkeeps.db` on first run |
| `run-client.bat` / `run-client.sh` | One player's window. Run it once per player |
| `run-bots.bat` | The stress test: 40 headless bots playing 20 matches at once |

The launchers look for Java 21 in `JAVA_HOME` first, then in a standard Temurin install, then on `PATH`.

To play two players on one PC: start the server, start two clients, and register two accounts. Then add each other as friends or challenge by user name.

To play alone: pick a level under **Play vs AI** and click the button. The computer is Lord Varek. Easy is for learning the game, Very hard is the original AI.

## Controls

| Input | Action |
|---|---|
| Arrow keys | The minigame. Type the sequence shown to earn gold |
| Mouse | Shop tabs and buttons. Click a tower, then a glowing slot, to build. Click your own building to sell it |
| 1 to 8 | Buy a troop |
| W, A, S, D | Same as the arrow keys |
| M | Meteor (asks first) |
| Click a glowing item on your half | Claim a chest, relic or crate |
| Esc | Menu: sound and music volume, surrender |
| Enter | "Yes" in a confirmation box |

## Tutorial

The lobby's Play tab starts with **Tutorial: learn to play**, a short basic lesson (about ten steps: the goal, arrows and gold, troops and towers), and next to it **Advanced tutorial**, the full lesson that also covers upgrades, powers, the Meteor, drops, selling and overtime. Both are guided lessons that run entirely inside the client, one step at a time, and then hand over to a real, gentle match against the computer. It is unrated, never touches the server or the database, and can be skipped at any time. Its numbers are the `tutorial_*` rows in `seed.sql`.

## How a match works

- Each completed sequence pays gold. A streak makes sequences longer and pays up to 3 times as much.
- One wrong key, or running out of time, breaks the streak.
- Each completed sequence also rolls for a bonus: extra gold, a free militia, a lightning bolt, or a clickable item.
- From 6:00 on, all gold is doubled (overtime), so matches end.
- A match pauses for up to 60 seconds if a player's connection drops, and continues when they return.
- A player who does nothing for 90 seconds forfeits.

All game numbers (costs, health, damage, timings) live in `src/main/resources/db/seed.sql`, not in code.

## Architecture

```
   +-------------------+         TCP, text lines          +-------------------------------+
   |  Client (Swing)   | <------------------------------> |            Server             |
   |  Player A         |                                  |                               |
   +-------------------+                                  |  Acceptor thread              |
                                                          |  ClientConnection x N         |
   +-------------------+                                  |   (reader + writer threads)   |
   |  Client (Swing)   | <------------------------------> |  SessionRegistry (who is on)  |
   |  Player B         |                                  |  ChallengeService, Friends    |
   +-------------------+                                  |  MatchmakingQueue (random)    |
                                                          |  MatchManager                 |
   +-------------------+                                  |   Match x M (tick every 50ms) |
   |  BotMain          | <------------------------------> |  DbWriter (1 thread)          |
   |  (fake players)   |                                  |  ReadPool (3 connections)     |
   +-------------------+                                  +---------------+---------------+
                                                                          | JDBC
                                                                   +------+------+
                                                                   | SQLite file |
                                                                   +-------------+
```

**The server is in charge.** Clients only send what the player wants to do. The server checks every request, runs the simulation, and sends back what happened. A client cannot invent gold, a streak, or a win.

More detail, including the thread table and what happens in one tick, is in [docs/architecture.md](docs/architecture.md).

## Advanced Java concepts used

| Concept | Where |
|---|---|
| **Concurrency** | A tick thread pool runs every match. One `ReentrantLock` per match. Player state changes by compare-and-set (`AtomicReference`). Lock-free request queues. A single database writer thread. A fixed pool of read connections |
| **Networking** | Plain `ServerSocket` and `Socket`, a text line protocol, a reader and a writer thread per client, heartbeats, and reconnect by token |
| **JDBC** | SQLite with prepared statements only. The match result, its events and both rating changes are saved in one transaction, with optimistic locking and retry |
| **Swing GUI** | Custom painting at 60 fps on the Event Dispatch Thread, sprite animation, snapshot interpolation, and a particle pool |
| Also | Records, sealed interfaces, enums, generics, lambdas, streams, `CompletableFuture`, `java.util.logging`, JUnit 5 |

## Project layout

```
pom.xml                 Maven build (Java 21, SQLite JDBC, JUnit 5, Surefire, Shade)
run-*.bat, run-*.sh     Launchers (Windows and Linux/macOS)
docs/architecture.md    Threads, locks, and one tick in detail
deploy/                 Putting the server online and building the Windows player download (see deploy/DEPLOY.md)
assets/                 Art, fonts, sounds and music (see assets/README.md)
data/                   The SQLite database, created at runtime (git-ignored)
logs/                   One log file per run (git-ignored)
src/main/resources/db/  schema.sql and seed.sql (every game number)
src/main/java/com/rivalkeeps/
  shared/               The protocol and game data types, used by client, server and bots
  server/               Connections, lobby, friends, matchmaking, matches, reconnects
  server/sim/           The rules engine: pure logic, no threads, no I/O
  server/db/            Database access
  server/ai/            The AI lord
  client/               The Swing app: screens/, render/, audio/, net/, ui/
  bot/                  Headless test players
src/test/java/          JUnit tests (273)
```

## Libraries

| Library | Use |
|---|---|
| `org.xerial:sqlite-jdbc` | SQLite database driver |
| JUnit 5 (`junit-jupiter`) | Unit tests |
| Maven Surefire | Runs the tests |
| Maven Shade | Builds the single runnable jar |

Logging uses `java.util.logging`. Sound uses `javax.sound.sampled`. No game engine, no Spring, no other library.

Python (`numpy`, `scipy`, `soundfile`) was used once, outside the game, to convert sound files to WAV. See `assets/tools/build_audio.py`.

## Art, sound and font credits

Art: **Tiny Swords** by Pixel Frog. Music: **RandomMind** and **cynicmusic** (CC0, OpenGameArt). Sound effects: **Kenney** and **artisticdude** (CC0). Font: **Pixelify Sans** (OFL).

The full list, with links and licenses, is in [assets/CREDITS.md](assets/CREDITS.md).

## Tests

```
mvn test
```

The tests cover the rules engine tick by tick, the protocol, the database transaction (including a forced failure that must roll back), concurrency (two challenges racing for one player), full matches over real sockets, pause and reconnect, a hostile client, and a bot stress run.

## Known limits

- **Passwords travel over plain TCP.** They are Base64-encoded so they cannot break the protocol, but that is not encryption. Passwords are stored hashed (PBKDF2, salted). Do not reuse a real password.
- Login tokens live in the server's memory. Restarting the server logs everyone out and ends running matches.
- The Tiny Swords art is included for play. Its license allows free use and modification, but not redistribution. Ask Pixel Frog before reusing the art anywhere else.
- The Griffin Rider, Battering Ram and Sapper have no sprite of their own in the pack. They reuse other units (an archer with wings, a pawn with a log, a pawn with a pickaxe).
- Balance numbers are first values and have not been tuned with many human playtests.
- One battlefield size (1280 x 720). The window cannot be resized.
