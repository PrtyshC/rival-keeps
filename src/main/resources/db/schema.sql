-- Rival Keeps database schema (spec section 9.2). Every statement is IF NOT EXISTS, so running it
-- again on an existing file changes nothing. Deviations from the plan: the *_defs tables carry the
-- fields GameConfig needs (explodes_once, once_per_match, description) instead of one free-text column.

CREATE TABLE IF NOT EXISTS users (
  id            INTEGER PRIMARY KEY AUTOINCREMENT,
  username      TEXT NOT NULL UNIQUE,
  password_hash TEXT NOT NULL,
  salt          TEXT NOT NULL,
  rating        INTEGER NOT NULL DEFAULT 1000,
  wins          INTEGER NOT NULL DEFAULT 0,
  losses        INTEGER NOT NULL DEFAULT 0,
  best_streak   INTEGER NOT NULL DEFAULT 0,
  version       INTEGER NOT NULL DEFAULT 0,
  is_bot        INTEGER NOT NULL DEFAULT 0,
  created_at    TEXT NOT NULL DEFAULT (datetime('now'))
);

CREATE TABLE IF NOT EXISTS friendships (
  user_low      INTEGER NOT NULL REFERENCES users(id),
  user_high     INTEGER NOT NULL REFERENCES users(id),
  requested_by  INTEGER NOT NULL REFERENCES users(id),
  status        TEXT NOT NULL CHECK (status IN ('PENDING','ACCEPTED')),
  created_at    TEXT NOT NULL DEFAULT (datetime('now')),
  PRIMARY KEY (user_low, user_high),
  CHECK (user_low < user_high)
);

CREATE TABLE IF NOT EXISTS matches (
  id            INTEGER PRIMARY KEY AUTOINCREMENT,
  player_a      INTEGER NOT NULL REFERENCES users(id),
  player_b      INTEGER NOT NULL REFERENCES users(id),
  winner        INTEGER REFERENCES users(id),
  end_reason    TEXT NOT NULL,
  seed          INTEGER NOT NULL,
  duration_ms   INTEGER NOT NULL,
  started_at    TEXT NOT NULL,
  ended_at      TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS match_events (
  match_id      INTEGER NOT NULL REFERENCES matches(id),
  tick          INTEGER NOT NULL,
  user_id       INTEGER NOT NULL REFERENCES users(id),
  event_type    TEXT NOT NULL,
  detail        TEXT
);
CREATE INDEX IF NOT EXISTS idx_events_match ON match_events(match_id);
CREATE INDEX IF NOT EXISTS idx_events_user_type ON match_events(user_id, event_type);

CREATE TABLE IF NOT EXISTS troop_defs (
  id TEXT PRIMARY KEY, name TEXT NOT NULL, cost INTEGER NOT NULL, hp INTEGER NOT NULL,
  damage INTEGER NOT NULL, range_units INTEGER NOT NULL, speed INTEGER NOT NULL,
  attack_ms INTEGER NOT NULL, spawn_gap_ms INTEGER NOT NULL, armored INTEGER NOT NULL DEFAULT 0,
  movement TEXT NOT NULL,
  explodes_once INTEGER NOT NULL DEFAULT 0,
  description TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS tower_defs (
  id TEXT PRIMARY KEY, name TEXT NOT NULL, cost INTEGER NOT NULL, hp INTEGER NOT NULL,
  damage INTEGER NOT NULL, range_units INTEGER NOT NULL, fire_ms INTEGER NOT NULL,
  splash_units INTEGER NOT NULL DEFAULT 0,
  targets TEXT NOT NULL,
  effect TEXT NOT NULL DEFAULT 'NONE',
  spawn_every_ms INTEGER NOT NULL DEFAULT 0,
  description TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS upgrade_defs (
  id TEXT PRIMARY KEY, name TEXT NOT NULL, max_level INTEGER NOT NULL,
  cost_l1 INTEGER NOT NULL, cost_l2 INTEGER, cost_l3 INTEGER,
  value_per_level REAL NOT NULL, description TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS power_defs (
  id TEXT PRIMARY KEY, name TEXT NOT NULL, cost INTEGER NOT NULL,
  cooldown_ms INTEGER NOT NULL, duration_ms INTEGER NOT NULL,
  once_per_match INTEGER NOT NULL DEFAULT 0,
  value REAL NOT NULL, description TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS drop_defs (
  roll_min INTEGER NOT NULL,
  roll_max INTEGER NOT NULL,
  kind TEXT NOT NULL,
  amount INTEGER NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS game_settings (
  key TEXT PRIMARY KEY, value TEXT NOT NULL
);

-- drop_defs had no key, so a repeated seed would add duplicate rows. Each roll_min is one row.
CREATE UNIQUE INDEX IF NOT EXISTS idx_drop_roll_min ON drop_defs (roll_min);
