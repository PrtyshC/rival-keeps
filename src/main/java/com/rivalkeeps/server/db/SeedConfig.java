package com.rivalkeeps.server.db;

import java.sql.Connection;
import java.sql.SQLException;

import com.rivalkeeps.shared.GameConfig;

/**
 * The game numbers, read from the seed into a throw-away in-memory database. The client has no database
 * file, and tests need the real numbers without a file, so both use this. The server reads its own
 * database file instead. Loaded on first use, then shared: GameConfig is immutable.
 */
public final class SeedConfig {

    private SeedConfig() {
    }

    public static GameConfig get() {
        return Holder.CONFIG;
    }

    private static GameConfig load() {
        try (Connection connection = Database.openMemory()) {
            return new ConfigDao(connection).load();
        } catch (SQLException e) {
            throw new IllegalStateException("the seed data could not be loaded", e);
        }
    }

    /** Lazy holder: the seed is read the first time anyone asks, not when the class is first touched. */
    private static final class Holder {
        static final GameConfig CONFIG = load();
    }
}
