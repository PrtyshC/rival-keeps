# Rival Keeps: architecture

## The rule everything follows

**The server is in charge.** A client sends requests ("buy a knight", "here are the keys I typed"). The server checks each one, runs the game, and tells both clients what happened. The client draws and plays sounds. It decides nothing.

## Server threads

| Thread or pool | How many | Job |
|---|---|---|
| `acceptor` | 1 | Waits on `ServerSocket.accept()` and makes a `ClientConnection` for each client |
| `reader-…` | 1 per client | Reads lines, decodes them, routes them. Logins, friends and stats run here, because they use the database. Match requests are only put in the match's queue |
| `writer-…` | 1 per client | Takes messages from that client's `OutgoingQueue` and writes them. A slow client only slows its own writer |
| `tick-N` | 1 per CPU core | A `ScheduledExecutorService`. Runs every match's `tick()` every 50 ms. The AI lord's decisions run here too |
| `lobby-timers` | 1 | Matchmaking once a second, challenge expiry, dropping silent clients, the stats log line |
| `db-writer` | 1 | Does every database write, one at a time |
| Read pool | 3 connections | Borrowed by reader threads for logins, friends lists, leaderboard and stats |

## What happens in one tick (`Match.tick()`)

```
tick thread
   |
   |  lock the match                               <-- ReentrantLock, one per match
   |    |
   |    |  1. Is a player's connection down?
   |    |        yes -> advance nothing. Tell both "PAUSED" once a second.
   |    |               After 60 s the absent player forfeits.
   |    |  2. Drain the request queue               <-- ConcurrentLinkedQueue, filled by reader threads
   |    |        each request is checked and applied in one step,
   |    |        so a purchase is atomic: gold out, troop in.
   |    |  3. A player silent for 90 s forfeits (AFK).
   |    |  4. Simulation.step(state, 50 ms)
   |    |        timers, income, spawning, towers fire, troops fight or walk,
   |    |        remove the dead, meteor, win check
   |    |  5. Collect the messages the rules queued (sequences, items, visual events)
   |    |  6. Build one snapshot per player (each sees only their own gold)
   |    |
   |  unlock
   |
   |  7. Write the log lines                        <-- outside the lock
   |  8. Hand every message to its player's outgoing queue (never blocks)
   |  9. If the match ended: stop ticking, hand the result to db-writer,
   |     send the players back to the lobby
```

The whole body is inside `try/catch`. A task run by `scheduleAtFixedRate` that throws is silently never run again, which would freeze the match. Instead, an error ends the match with a result both players can see.

## Locks and atomic state

| Thing | How it is protected | Why |
|---|---|---|
| One match's game state | One `ReentrantLock` per match | Matches share nothing, so they never wait on each other |
| A player's state (`LOBBY`, `QUEUED`, `CHALLENGING`, `IN_MATCH`, `DISCONNECTED`) | `AtomicReference` and compare-and-set | Two threads cannot both claim the same player |
| Requests going into a match | `ConcurrentLinkedQueue` | Reader threads never wait for a tick |
| Messages going to a client | `OutgoingQueue` (its own small lock) | The tick thread never waits for a socket |
| Who is online | `ConcurrentHashMap` | Many readers, few writers |
| A session during a drop, a return, or the end of its match | The session's own monitor | Those three cannot interleave for one player |
| The database | One writer thread; WAL mode for readers | SQLite allows one writer at a time |

Two rules make deadlock impossible by design:

1. **A thread holding a match lock takes no other lock and does no I/O.** No database, no socket, no file.
2. **The match loop never calls the database.** Game numbers are loaded once at start-up. Events are buffered in memory and saved once, at the end, by `db-writer`.

## Accepting a challenge (compare-and-set)

```
1. challenger.state.compareAndSet(CHALLENGING, IN_MATCH)
2. target.state.compareAndSet(LOBBY, IN_MATCH)
3. If step 2 fails, undo step 1 and tell both.
```

If two players accept challenges that involve the same person at the same moment, exactly one of the two step-2 calls wins. The other is undone. No player can end up in two matches. `ChallengeServiceTest` races two real threads to check this.

## Saving a match (one transaction)

On the `db-writer` thread:

1. Insert the match row.
2. Batch-insert every buffered event.
3. Read both players' rating and version.
4. Work out the new Elo ratings.
5. Update each player `WHERE id = ? AND version = ?`.
6. If either update changes 0 rows, someone else changed that player first: roll back and retry, up to 3 times.
7. Raise each player's best streak.
8. Commit. On any failure, roll back, so nothing half-saved remains.

`MatchDaoTest` forces a failure in the middle and checks that the database kept nothing.

## Client threads

| Thread | Job |
|---|---|
| Event Dispatch Thread | All drawing and UI. A Swing `Timer` polls the connection and repaints about 60 times a second |
| `net-reader` | Reads server lines. Keeps the newest snapshot in an `AtomicReference`; queues every other message. Reconnects when the socket dies |
| `net-writer` | Sends lines from a `BlockingQueue` |
| `net-heartbeat` | Sends `PING` every 5 s and closes a socket that has gone silent |
| `audio` | Loads and starts sounds, so the EDT never waits on the sound card |

**Network threads never touch Swing.** They only fill the snapshot reference and the message queue. The EDT reads both.

## Smooth movement

Snapshots arrive every 50 ms. The screen redraws every 16 ms. The client keeps the last two snapshots and draws each troop between its old and new position. It always shows the past, never a guess about the future.

## The protocol

- One message per line, UTF-8. Fields are separated by `|`. The first field is the message type.
- User names are limited to letters, digits and `_`, so they are safe in the format.
- Passwords are Base64-encoded, so they cannot contain `|` or a line break.
- A line the server cannot read gets an `ERROR` reply. It never closes the connection or crashes a thread. `ProtocolAbuseTest` sends every message type with broken fields to check this.

## Heartbeat and reconnect

1. The client sends `PING` every 5 s. The server closes a connection that is silent for 15 s.
2. If that player was in a match, the match pauses and the session is kept.
3. `RECONNECT|token` (or a normal log-in) within 60 s puts the player back in their seat. The match resumes.
4. If not, the player forfeits and the result is saved with reason `DISCONNECT`.
