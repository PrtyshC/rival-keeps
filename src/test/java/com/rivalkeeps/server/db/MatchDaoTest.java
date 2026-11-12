package com.rivalkeeps.server.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The match-end transaction (plan 9.4). The checkpoint seam lets a test fail the transaction halfway, or
 * change a row between the read and the update, and then check what the database kept.
 */
class MatchDaoTest {

    @TempDir
    Path dir;

    private Connection conn;
    private long alice;
    private long bob;

    @BeforeEach
    void setUp() throws Exception {
        conn = Database.open(Database.fileUrl(dir.resolve("m.db")));
        Database.initialize(conn);
        UserDao users = new UserDao(conn);
        alice = users.insert("alice", "h", "s", 1000);
        bob = users.insert("bobby", "h", "s", 1000);
    }

    @AfterEach
    void tearDown() throws Exception {
        conn.close();
    }

    private MatchRecord aliceWins(boolean rated) {
        return new MatchRecord(alice, bob, alice, "CASTLE", 42L, 90_000L, "2026-01-01T00:00:00Z",
                "2026-01-01T00:01:30Z", rated, 7, 2,
                List.of(new MatchRecord.EventRow(3, alice, "BUY_TROOP", "MILITIA")));
    }

    @Test
    void aRatedMatchSavesTheMatchEventsAndBothRatings() throws Exception {
        MatchDao.NewRatings ratings = new MatchDao(conn, 32).save(aliceWins(true));
        assertEquals(1016, ratings.playerA());
        assertEquals(984, ratings.playerB());
        assertEquals(1, count("matches"));
        assertEquals(1, count("match_events"));
        assertEquals(1016, rating(alice));
        assertEquals(984, rating(bob));
    }

    @Test
    void anUnratedMatchIsSavedWithoutMovingRatings() throws Exception {
        assertNull(new MatchDao(conn, 32).save(aliceWins(false)));
        assertEquals(1, count("matches"));
        assertEquals(1000, rating(alice));
    }

    @Test
    void aFailureHalfwayRollsBackEverything() throws Exception {
        MatchDao failing = new MatchDao(conn, 32, step -> {
            if (step.equals("before-update")) {
                throw new IllegalStateException("disk full, simulated");
            }
        });
        assertThrows(IllegalStateException.class, () -> failing.save(aliceWins(true)));
        assertEquals(0, count("matches"), "the match row must not survive a failed transaction");
        assertEquals(0, count("match_events"));
        assertEquals(1000, rating(alice));
        assertEquals(0, version(alice));
    }

    @Test
    void aRowChangedUnderneathIsCaughtAndTheSaveIsRetried() throws Exception {
        boolean[] changedOnce = {false};
        MatchDao retrying = new MatchDao(conn, 32, step -> {
            if (step.equals("before-update") && !changedOnce[0]) {
                changedOnce[0] = true;
                // Stands in for another writer: bumps alice's version after our read, so our update matches nothing.
                execute("UPDATE users SET version = version + 1 WHERE id = " + alice);
            }
        });
        MatchDao.NewRatings ratings = retrying.save(aliceWins(true));
        assertEquals(1016, ratings.playerA());
        assertEquals(1, count("matches"), "the conflicted attempt was rolled back, so only one match is saved");
        assertEquals(1, version(alice));
    }

    @Test
    void aRowThatKeepsChangingGivesUpAfterThreeTries() throws Exception {
        MatchDao alwaysChanging = new MatchDao(conn, 32, step -> {
            if (step.equals("before-update")) {
                execute("UPDATE users SET version = version + 1 WHERE id = " + alice);
            }
        });
        assertThrows(SQLException.class, () -> alwaysChanging.save(aliceWins(true)));
        assertEquals(0, count("matches"));
    }

    private void execute(String sql) throws SQLException {
        try (Statement s = conn.createStatement()) {
            s.executeUpdate(sql);
        }
    }

    private long count(String table) throws SQLException {
        return scalar("SELECT COUNT(*) FROM " + table);
    }

    private int rating(long id) throws SQLException {
        return (int) scalar("SELECT rating FROM users WHERE id = " + id);
    }

    private int version(long id) throws SQLException {
        return (int) scalar("SELECT version FROM users WHERE id = " + id);
    }

    private long scalar(String sql) throws SQLException {
        try (Statement s = conn.createStatement(); ResultSet r = s.executeQuery(sql)) {
            r.next();
            return r.getLong(1);
        }
    }
}
