# Rival Keeps: site facts

Source of every fact: file:line in this repo, checked on the current `main` tree. Seed rows: `src/main/resources/db/seed.sql`. Schema: `src/main/resources/db/schema.sql`.

## 1. Game data (seed.sql)

### Troops (`troop_defs`, seed.sql:6-13)

| Line | id | name | cost | hp | damage | range | speed | attack_ms | spawn_gap_ms | armored | movement | explodes_once | description |
|---|---|---|---|---|---|---|---|---|---|---|---|---|---|
| seed.sql:6 | MILITIA | Peasant Militia | 50 | 60 | 8 | 25 | 45 | 1000 | 400 | 0 | GROUND | 0 | Cheap swarm |
| seed.sql:7 | SCOUT | Scout | 70 | 45 | 6 | 20 | 95 | 800 | 300 | 0 | GROUND | 0 | Fast; runs past the front line |
| seed.sql:8 | FOOTMAN | Footman | 120 | 200 | 16 | 25 | 32 | 1000 | 800 | 0 | GROUND | 0 | Solid frontline |
| seed.sql:9 | ARCHER | Archer | 150 | 80 | 14 | 150 | 32 | 1200 | 800 | 0 | GROUND | 0 | Ranged; can hit Griffins |
| seed.sql:10 | KNIGHT | Knight | 320 | 360 | 30 | 30 | 60 | 1000 | 1500 | 1 | GROUND | 0 | Armored; charge doubles first hit |
| seed.sql:11 | GRIFFIN | Griffin Rider | 220 | 120 | 18 | 30 | 55 | 1000 | 1200 | 0 | AIR | 0 | Flies over walls |
| seed.sql:12 | RAM | Battering Ram | 260 | 300 | 70 | 25 | 25 | 1500 | 2000 | 0 | SIEGE | 0 | Hits buildings only |
| seed.sql:13 | SAPPER | Sapper | 400 | 120 | 450 | 25 | 38 | 0 | 2000 | 0 | GROUND | 1 | Walks past troops; explodes once |

### Towers (`tower_defs`, seed.sql:15-22)

| Line | id | name | cost | hp | damage | range | fire_ms | splash | targets | effect | spawn_every_ms | description |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| seed.sql:15 | ARROW_TOWER | Archer Tower | 150 | 450 | 12 | 170 | 1000 | 0 | BOTH | NONE | 0 | Hits the enemy troop nearest your castle |
| seed.sql:16 | BALLISTA | Ballista | 300 | 550 | 50 | 230 | 2500 | 0 | GROUND | NONE | 0 | Double damage vs Armored and Siege |
| seed.sql:17 | FIRE_POT | Fire Pot | 350 | 500 | 22 | 130 | 2000 | 45 | GROUND | NONE | 0 | Splash on ground troops |
| seed.sql:18 | BOLAS | Bolas Tower | 200 | 400 | 8 | 150 | 1500 | 0 | BOTH | SLOW | 0 | Slows ground troops 50% for 3 s; stuns a Griffin for 1 s |
| seed.sql:19 | WINDLASS | Windlass | 200 | 400 | 30 | 200 | 1500 | 0 | AIR | NONE | 0 | Air only |
| seed.sql:20 | CAULDRON | Cauldron | 260 | 450 | 0 | 120 | 3000 | 0 | GROUND | POISON | 0 | 6 damage per second for 4 s |
| seed.sql:21 | BARRACKS | Barracks | 240 | 500 | 0 | 0 | 0 | 0 | NONE | SPAWN_MILITIA | 12000 | Spawns a free militia every 12 s; max 3 alive |
| seed.sql:22 | WALL | Stone Wall | 100 | 1000 | 0 | 0 | 0 | 0 | NONE | BLOCK | 0 | Blocks ground troops; air flies over |

Note: seed.sql:18 (BOLAS) uses `INSERT OR REPLACE`; others use `INSERT OR IGNORE`.


### Upgrades (`upgrade_defs`, seed.sql:24-30)

| Line | id | name | max_level | cost_l1 | cost_l2 | cost_l3 | value_per_level | description |
|---|---|---|---|---|---|---|---|---|
| seed.sql:24 | FARMS | Farms | 3 | 300 | 600 | 1200 | 0 | Passive gold; see farms_income settings |
| seed.sql:25 | MASONRY | Masonry | 3 | 250 | 500 | 900 | 0.20 | Tower and wall max HP +20% per level |
| seed.sql:26 | BLACKSMITH | Blacksmith | 3 | 250 | 500 | 900 | 0.15 | Troop damage +15% per level |
| seed.sql:27 | ARMORY | Armory | 3 | 250 | 500 | 900 | 0.15 | Troop max HP +15% per level (new troops only) |
| seed.sql:28 | FLETCHING | Fletching | 2 | 300 | 700 | NULL | 0.10 | Range +10% per level for ranged units and towers |
| seed.sql:29 | DRILL_YARD | Drill Yard | 2 | 300 | 700 | NULL | -0.20 | Spawn gaps -20% per level |
| seed.sql:30 | CASTLE_WALLS | Castle Walls | 2 | 400 | 800 | NULL | 500 | Castle max HP +500 and heals 500 per level |

### Powers (`power_defs`, seed.sql:32-37)

| Line | id | name | cost | cooldown_ms | duration_ms | once_per_match | value | description |
|---|---|---|---|---|---|---|---|---|
| seed.sql:32 | RALLY | Rally Horn | 200 | 45000 | 10000 | 0 | 0.30 | Troops +30% speed and damage |
| seed.sql:33 | VOLLEY | Arrow Volley | 250 | 40000 | 0 | 0 | 70 | 70 damage to every enemy troop on your half |
| seed.sql:34 | REPAIR | Repair Crews | 300 | 60000 | 0 | 0 | 0.40 | Heals your towers and walls 40% of max HP |
| seed.sql:35 | TAR | Tar Pit | 200 | 45000 | 8000 | 0 | 0.50 | Enemy troops on your half 50% slower |
| seed.sql:36 | STREAK_SHIELD | Streak Shield | 300 | 120000 | 30000 | 0 | 0 | A wrong key does not break your streak |
| seed.sql:37 | METEOR | Meteor | 10000 | 0 | 5000 | 1 | 0 | Destroys the enemy castle; once per match |

### Drops (`drop_defs`, seed.sql:39-52; roll 1-100)

| Line | roll_min | roll_max | kind | amount |
|---|---|---|---|---|
| seed.sql:40 | 1 | 33 | NOTHING | 0 |
| seed.sql:41 | 34 | 36 | POWER_RALLY | 0 |
| seed.sql:42 | 37 | 38 | POWER_VOLLEY | 0 |
| seed.sql:43 | 39 | 40 | POWER_REPAIR | 0 |
| seed.sql:44 | 41 | 43 | POWER_TAR | 0 |
| seed.sql:45 | 44 | 45 | POWER_STREAK_SHIELD | 0 |
| seed.sql:46 | 46 | 65 | GOLD | 25 |
| seed.sql:47 | 66 | 75 | GOLD | 100 |
| seed.sql:48 | 76 | 82 | CHEST | 150 |
| seed.sql:49 | 83 | 88 | RELIC | 0 |
| seed.sql:50 | 89 | 93 | MILITIA | 0 |
| seed.sql:51 | 94 | 97 | BOLT | 40 |
| seed.sql:52 | 98 | 100 | CRATE | 0 |

### Game settings (`game_settings`, seed.sql:54-128 and 138-153)

Each row is `key = value` (value stored as text). Line numbers are in the first column.

| Line | key | value |
|---|---|---|
| seed.sql:54 | `castle_hp` | 3000 |
| seed.sql:55 | `start_gold` | 0 |
| seed.sql:56 | `tick_ms` | 50 |
| seed.sql:57 | `countdown_ms` | 3000 |
| seed.sql:58 | `overtime_start_ms` | 360000 |
| seed.sql:59 | `overtime_multiplier` | 2 |
| seed.sql:60 | `afk_ms` | 90000 |
| seed.sql:61 | `reconnect_ms` | 60000 |
| seed.sql:62 | `heartbeat_timeout_ms` | 15000 |
| seed.sql:63 | `ready_timeout_ms` | 15000 |
| seed.sql:64 | `challenge_expiry_ms` | 30000 |
| seed.sql:65 | `troop_cap` | 40 |
| seed.sql:66 | `queue_max` | 10 |
| seed.sql:67 | `barracks_max_alive` | 3 |
| seed.sql:68 | `match_rating_window` | 200 |
| seed.sql:69 | `rating_window_widen` | 50 |
| seed.sql:70 | `rating_widen_every_ms` | 10000 |
| seed.sql:71 | `elo_k` | 32 |
| seed.sql:72 | `start_rating` | 1000 |
| seed.sql:73 | `sequence_length_start` | 3 |
| seed.sql:74 | `sequence_length_cap` | 8 |
| seed.sql:75 | `minigame_base_gold` | 5 |
| seed.sql:76 | `streak_multiplier_step` | 0.2 |
| seed.sql:77 | `streak_multiplier_cap` | 3 |
| seed.sql:78 | `min_ms_per_key` | 60 |
| seed.sql:79 | `sequence_ms_per_key` | 850 |
| seed.sql:80 | `sequence_min_ms` | 4000 |
| seed.sql:81 | `farms_income_l1` | 4 |
| seed.sql:82 | `farms_income_l2` | 8 |
| seed.sql:83 | `farms_income_l3` | 14 |
| seed.sql:84 | `sell_refund_percent` | 50 |
| seed.sql:85 | `troop_kill_drop_chance` | 35 |
| seed.sql:86 | `troop_kill_drop_percent` | 40 |
| seed.sql:87 | `tower_kill_drop_chance` | 60 |
| seed.sql:88 | `tower_kill_drop_percent` | 50 |
| seed.sql:89 | `slow_duration_ms` | 3000 |
| seed.sql:90 | `slow_percent` | 50 |
| seed.sql:91 | `stun_duration_ms` | 1000 |
| seed.sql:92 | `stun_immunity_ms` | 4000 |
| seed.sql:93 | `poison_duration_ms` | 4000 |
| seed.sql:94 | `poison_damage_per_second` | 6 |
| seed.sql:95 | `item_lifetime_ms` | 10000 |
| seed.sql:96 | `chest_gold` | 150 |
| seed.sql:97 | `golden_hour_ms` | 15000 |
| seed.sql:98 | `golden_hour_multiplier` | 2 |
| seed.sql:99 | `sabotage_percent` | 25 |
| seed.sql:100 | `queue_tick_ms` | 1000 |
| seed.sql:101 | `stats_log_ms` | 10000 |
| seed.sql:105 | `ai_easy_decision_ms` | 1100 |
| seed.sql:106 | `ai_easy_key_delay_ms` | 280 |
| seed.sql:107 | `ai_easy_mistake_percent` | 20 |
| seed.sql:108 | `ai_easy_troop_percent` | 25 |
| seed.sql:109 | `ai_easy_tower_percent` | 8 |
| seed.sql:110 | `ai_easy_power_percent` | 5 |
| seed.sql:111 | `ai_medium_decision_ms` | 1049 |
| seed.sql:112 | `ai_medium_key_delay_ms` | 255 |
| seed.sql:113 | `ai_medium_mistake_percent` | 18.2 |
| seed.sql:114 | `ai_medium_troop_percent` | 26.2 |
| seed.sql:115 | `ai_medium_tower_percent` | 8.4 |
| seed.sql:116 | `ai_medium_power_percent` | 5.2 |
| seed.sql:117 | `ai_hard_decision_ms` | 1000 |
| seed.sql:118 | `ai_hard_key_delay_ms` | 231 |
| seed.sql:119 | `ai_hard_mistake_percent` | 16.5 |
| seed.sql:120 | `ai_hard_troop_percent` | 27.5 |
| seed.sql:121 | `ai_hard_tower_percent` | 8.8 |
| seed.sql:122 | `ai_hard_power_percent` | 5.5 |
| seed.sql:123 | `ai_very_hard_decision_ms` | 953 |
| seed.sql:124 | `ai_very_hard_key_delay_ms` | 210 |
| seed.sql:125 | `ai_very_hard_mistake_percent` | 15 |
| seed.sql:126 | `ai_very_hard_troop_percent` | 28.8 |
| seed.sql:127 | `ai_very_hard_tower_percent` | 9.2 |
| seed.sql:128 | `ai_very_hard_power_percent` | 5.8 |
| seed.sql:138 | `tutorial_start_gold` | 800 |
| seed.sql:139 | `tutorial_free_start_gold` | 200 |
| seed.sql:140 | `tutorial_lesson_castle_hp` | 30000 |
| seed.sql:141 | `tutorial_lesson_overtime_ms` | 3600000 |
| seed.sql:142 | `tutorial_afk_ms` | 3600000 |
| seed.sql:143 | `tutorial_cost_cap` | 300 |
| seed.sql:144 | `tutorial_sequences_goal` | 3 |
| seed.sql:145 | `tutorial_watch_ms` | 12000 |
| seed.sql:146 | `tutorial_sequence_ms_per_key` | 1500 |
| seed.sql:147 | `tutorial_sequence_min_ms` | 8000 |
| seed.sql:148 | `tutorial_ai_decision_ms` | 2000 |
| seed.sql:149 | `tutorial_ai_key_delay_ms` | 450 |
| seed.sql:150 | `tutorial_ai_mistake_percent` | 35 |
| seed.sql:151 | `tutorial_ai_troop_percent` | 12 |
| seed.sql:152 | `tutorial_ai_tower_percent` | 4 |
| seed.sql:153 | `tutorial_ai_power_percent` | 2 |

Seed comments: AI difficulty block seed.sql:102-104; tutorial block seed.sql:134-137.


Other seed rows: AI lord account `users` row, seed.sql:131 (username `Lord Varek (AI)`).


## 2. Database schema (schema.sql)

Tables and CREATE lines (`src/main/resources/db/schema.sql`). Every statement is `IF NOT EXISTS`.

| Table | Line | Columns |
|---|---|---|
| users | schema.sql:5 | id, username (UNIQUE), password_hash, salt, rating (default 1000), wins, losses, best_streak, version, is_bot, created_at |
| friendships | schema.sql:19 | user_low, user_high, requested_by, status (PENDING or ACCEPTED), created_at |
| matches | schema.sql:29 | id, player_a, player_b, winner, end_reason, seed, duration_ms, started_at, ended_at |
| match_events | schema.sql:41 | match_id, tick, user_id, event_type, detail |
| troop_defs | schema.sql:51 | id, name, cost, hp, damage, range_units, speed, attack_ms, spawn_gap_ms, armored, movement, explodes_once, description |
| tower_defs | schema.sql:60 | id, name, cost, hp, damage, range_units, fire_ms, splash_units, targets, effect, spawn_every_ms, description |
| upgrade_defs | schema.sql:70 | id, name, max_level, cost_l1, cost_l2, cost_l3, value_per_level, description |
| power_defs | schema.sql:76 | id, name, cost, cooldown_ms, duration_ms, once_per_match, value, description |
| drop_defs | schema.sql:83 | roll_min, roll_max, kind, amount |
| game_settings | schema.sql:90 | key (PK), value |

Schema comment on deviations from plan: schema.sql:1-3.

## 3. Protocol

- Default port **5555**: `Protocol.java:10` (`DEFAULT_PORT`). `ServerMain.java:24` sets it, `ServerMain.java:27-28` reads `--port`.
- Protocol version: `Protocol.java:9` (`VERSION = 1`).
- Message names: `MessageType.java:7-20`.
  - Client to server (`MessageType.java:9-14`): HELLO, REGISTER, LOGIN, RECONNECT, LOGOUT, PING, FRIEND_REQUEST, FRIEND_ACCEPT, FRIEND_DECLINE, FRIEND_REMOVE, CHALLENGE, CHALLENGE_ACCEPT, CHALLENGE_DECLINE, QUEUE_JOIN, QUEUE_LEAVE, PLAY_AI, CLAIM_ITEM, READY, BUY_TROOP, BUILD_TOWER, SELL_TOWER, BUY_UPGRADE, USE_POWER, SEQ_SUBMIT, SURRENDER, GET_LEADERBOARD, GET_STATS.
  - Server to client (`MessageType.java:16-19`): WELCOME, AUTH_OK, AUTH_FAIL, LOGGED_OUT, CONFIG, PONG, FRIENDS, FRIEND_REQUESTS, PRESENCE, CHALLENGE_IN, CHALLENGE_UPDATE, MATCH_START, QUEUE_STATUS, ITEM_SPAWN, ITEM_GONE, COUNTDOWN, SEQ_NEW, SEQ_RESULT, STATE, EVENT, PAUSED, RESUMED, MATCH_END, LEADERBOARD, STATS, ERROR.
- Server answers PING with PONG: `Server.java:156`.

## 4. Elo (Elo.java)

- Formula: expected = 1 / (1 + 10^((loser - winner) / 400.0)) (`Elo.java:15`). Gain = round(k * (1 - expected)) (`Elo.java:16`). Constant **400.0** is in `Elo.java:15`.
- K = **32**: `game_settings` `elo_k` (seed.sql:71). Read at `Storage.java:32` and `MatchLauncher.java:51`.
- Start rating **1000**: seed.sql:72 (`start_rating`), `schema.sql:10` default, `Storage.java:51`.
- Winner gains `gain`, loser loses the same `gain`: `MatchDao.java:143-147`.
- Rating write uses optimistic locking on `version`: `MatchDao.java:154-168`.

## 5. Threads and pool sizes

| Thread or pool | Size | Name | Source |
|---|---|---|---|
| Acceptor | 1 | `acceptor` | Server.java:79 |
| Lobby timers | 1 (single-thread scheduled, daemon) | `lobby-timers` | Server.java:58-59 |
| Tick scheduler | `Runtime.availableProcessors()` | `tick-N` | Server.java:57; MatchManager.java:28-29 |
| Client reader / writer | 1 each per client | `reader-<addr>`, `writer-<addr>` | ClientConnection.java:82-83, 156 |
| DbWriter | 1 (single-thread executor) | `db-writer` | DbWriter.java:18-19 |
| Read pool | 3 connections | n/a | Storage.java:49 |
| Client network reader / writer | 1 each per link | `net-reader`, `net-writer` | ServerConnection.java:123-124 |
| Client heartbeat | 1 (single-thread scheduled) | `net-heartbeat` | ServerConnection.java:56-57 |
| Bot timers (BotMain) | 4 | n/a | BotMain.java:59 |
| Sound | 1 (single-thread executor) | n/a | Sound.java:38 |

## 6. Heartbeat, reconnect, AFK timings

| Setting | Value | Where |
|---|---|---|
| Client PING interval | 5000 ms | ServerConnection.java:37 (`PING_MS`), scheduled at :70 |
| Client silence limit | 15000 ms | ServerConnection.java:39 (`SILENCE_LIMIT_MS`) |
| Client connect timeout | 3000 ms | ServerConnection.java:40 |
| Client reconnect tries | 3, 2000 ms apart | ServerConnection.java:41-42, reconnect loop :161-174 |
| Server heartbeat timeout | `heartbeat_timeout_ms` 15000 | seed.sql:62; used Server.java:71, dropSilentClients Server.java:130-139 |
| Reconnect window | `reconnect_ms` 60000 | seed.sql:61; Match.java:85; Attendance.java:56, 62 |
| AFK limit | `afk_ms` 90000 | seed.sql:60; Match.java:85; Attendance.java:94; forfeit Match.java:272 |
| Ready timeout | `ready_timeout_ms` 15000 | seed.sql:63 |
| Challenge expiry | `challenge_expiry_ms` 30000 | seed.sql:64; ChallengeService.java:64 |
| Queue tick | `queue_tick_ms` 1000 | seed.sql:100 |
| Match tick | `tick_ms` 50 | seed.sql:56 |

## 7. Controls and modes

Controls (client, `client/screens/GamePanel.java`; plan says Z, X, C, V, B for powers, see section 10):

| Input | Action | Source |
|---|---|---|
| Arrow keys and W/A/S/D | Minigame arrows (U, D, L, R) | GamePanel.java:50 (`ARROW_KEYS`), :263-269 (`bindKeys`); minigame rules MinigamePanel.java:110 |
| Keys 1 to N (N = troop count) | Quick-buy troop | GamePanel.java:270-272 |
| M | Meteor, asks confirmation | GamePanel.java:274 |
| Esc | Toggle game menu | GamePanel.java:281 |
| Enter | Menu enter | GamePanel.java:282 |
| Mouse | Shop tabs, buy, tower slots | GamePanel.java:77 (MouseAdapter); ShopBar.java:32 (tabs), :76 |
| Sell tower | Confirm "Sell this building for half its cost?" | GamePanel.java:240 |
| Surrender | Menu button with confirm | GameMenu.java:92-93 |

Modes (lobby and menus):

| Mode | Source |
|---|---|
| Random match (queue) | PlayPane.java:34 (QUEUE_JOIN) |
| Play vs AI | PlayPane.java:36 (PLAY_AI); AI lord server/ai/AiLord.java:69 |
| Challenge by name | PlayPane.java:76 |
| Challenge a friend | FriendsPane.java:33 |
| Tutorial (client only, unrated) | PlayPane.java:83; client/tutorial/ |
| Leaderboard tab | LobbyPanel.java:37 |
| Glossary | LobbyPanel.java:85 |
| Log out | LobbyPanel.java:86 |

## 8. Plan section 2 requirements to source files

Plan reference: `plan.md:73-85`.

| Requirement | Source files |
|---|---|
| 4 core concepts: concurrency | Match.java:56 (ReentrantLock), MatchManager.java:26-29, Session.java:65 (CAS), ChallengeService.java:33 (AtomicLong) |
| Concepts: networking | Server.java:79 (acceptor), ClientConnection.java:27, 82-83; client/net/ServerConnection.java:37 |
| Concepts: JDBC | db/Storage.java:49, db/DbWriter.java:18, db/ReadPool.java:20, db/ConfigDao.java:32 |
| Concepts: Swing GUI | client/ClientMain.java:33, client/ScreenRouter.java:27, client/screens/GamePanel.java:44 |
| Supporting: sealed interface | server/PlayerAction.java:16 |
| Multi-user concurrency | MatchManager.java:26, Match.java:56, Session.java:65, MatchLauncher.java:31 |
| Transactional atomicity | db/MatchDao.java:65-80 (commit/rollback), db/FriendDao.java:33-42 |
| Optimistic locking on ratings | db/MatchDao.java:154-168 |
| Not Snake/Yahtzee/Minesweeper (real-time castle game) | server/sim/Castle.java:11, sim/Tower.java:13, sim/Troop.java:16 |
| Not three-tier CRUD (real-time simulation core) | server/Match.java:85; server/sim/ package |
| Outside libraries disclosed | pom.xml:21-22 (sqlite-jdbc 3.54.1.0), pom.xml:26-27 (JUnit 5.14.4), pom.xml:36 and :42 (Maven plugins) |
| Original code, no reuse | Not checkable from code |
| Presentation and dates | Not in code |

## 9. Test classes by package

Total run: **322 tests, 0 failures, 0 errors, 0 skipped** (`mvn test`, BUILD SUCCESS, exit 0). Log in `C:\Users\HP\AppData\Local\Temp\claude\s\794484469027\scratchpad\mvn.log`.

Test classes under `src/test/java/com/rivalkeeps/`:

- bot: BotMainTest
- client: ClientMainTest, ScreenRouterTest, ScreenRouterTutorialTest (Preview is a helper, not a test)
- client.audio: SoundTest
- client.net: ClientReconnectTest
- client.render: AnimatorTest, ArtMapTest, AssetLoaderTest, BattlePaintersTest, CameraTest, EffectsTest, HudTest, ItemIconsTest, SnapshotInterpolatorTest, SpriteStripTest, TickClockTest
- client.screens: FriendTest, GameMenuTest, GamePanelTest, GlossaryAndTooltipTest, LobbyLayoutTest, LobbyPanesTest, MenuExtrasTest, MinigamePanelTest, PlayPaneTest, ShopBarTest
- client.tutorial: TutorialGameTest, TutorialOverlayTest, TutorialPanelTest, TutorialScriptTest, TutorialSessionTest (TutorialShots and TutorialTestSupport are helpers)
- client.ui: FadePanelTest
- server: ChallengeServiceTest, LobbyLoopbackTest, MatchConcurrencyTest, MatchEventTest, MatchPauseTest, MatchTest, MatchmakingQueueTest, OutgoingQueueTest, ProtocolAbuseTest, ReconnectLoopbackTest, ServerLoopbackTest, SessionRegistryTest (RawClient, RecordingSink, RecordingStarter are helpers)
- server.ai: AiDifficultyTest
- server.db: AuthServiceTest, DatabaseTest, EloTest, FriendDaoTest, MatchDaoTest, PasswordHasherTest, SqlScriptTest, StatsDaoTest
- server.sim: EconomyTest, MatchActionsTest, MinigameTest, SequenceTimerTest, SimulationTest, VisualEventsTest
- shared: ArenaTest, GameConfigTest, GameLogTest, MessageCodecTest, SnapshotCodecTest

## 10. Where code contradicts docs

1. **Power hotkeys.** plan.md:136 says keys Z, X, C, V, B quick-use powers. Code binds only M (GamePanel.java:274). The Powers tab sells only the Meteor (ShopBar.java:21).
2. **Outgoing queue.** plan.md:684 and 1038 say a BlockingQueue. Code uses `OutgoingQueue`, an ArrayDeque with a ReentrantLock (OutgoingQueue.java:17-21), capacity 256 (ClientConnection.java:27, 39).
3. **Latch.** plan.md:713 mentions a CountDownLatch(2). No CountDownLatch exists in `src/main/java`.
4. **Esc menu.** plan.md:139 says Esc gives surrender or settings. The menu buttons seen are Glossary and Surrender (GameMenu.java:90-93). No settings button was checked.
