package com.rivalkeeps.server.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.rivalkeeps.shared.GameConfig;

/** The schema and the seed: every table is loaded once, and rerunning start-up changes nothing. */
class DatabaseTest {

    @TempDir
    Path dir;

    @Test
    void seedLoadsEveryTableAndRerunningStartUpAddsNothing() throws Exception {
        try (Connection c = Database.open(Database.fileUrl(dir.resolve("seed.db")))) {
            Database.initialize(c);
            Database.initialize(c);
            assertEquals(8, count(c, "troop_defs"));
            assertEquals(8, count(c, "tower_defs"));
            assertEquals(7, count(c, "upgrade_defs"));
            assertEquals(6, count(c, "power_defs"));
            assertEquals(13, count(c, "drop_defs"));
            assertEquals(1, count(c, "users WHERE is_bot = 1"));
        }
    }

    @Test
    void theSeedBuildsAValidConfig() {
        GameConfig config = SeedConfig.get();
        assertEquals(8, config.troops().size());
        assertEquals(3000.0, config.setting("castle_hp"));
    }

    /** An existing file from an older build lacks the newest settings. Starting again adds them, and nothing else. */
    @Test
    void anOlderDatabaseGetsNewSettingsWithoutDuplicates() throws Exception {
        try (Connection c = Database.open(Database.fileUrl(dir.resolve("old.db")))) {
            Database.initialize(c);
            try (Statement s = c.createStatement()) {
                s.executeUpdate("DELETE FROM game_settings WHERE key = 'sequence_min_ms'");
            }
            Database.initialize(c);
            assertEquals(1, count(c, "game_settings WHERE key = 'sequence_min_ms'"));
            assertEquals(13, count(c, "drop_defs"));
            assertEquals(8, count(c, "troop_defs"));
        }
    }

    private static long count(Connection c, String table) throws Exception {
        try (Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT COUNT(*) FROM " + table)) {
            r.next();
            return r.getLong(1);
        }
    }
}
