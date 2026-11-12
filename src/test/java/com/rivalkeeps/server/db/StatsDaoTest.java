package com.rivalkeeps.server.db;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The analytics queries against a small seeded database with known answers (spec Phase 9 tests). */
class StatsDaoTest {

    @TempDir
    Path dir;

    private Connection conn;
    private StatsDao stats;
    private long alice;
    private long bob;
    private long carol;

    @BeforeEach
    void setUp() throws Exception {
        conn = Database.open(Database.fileUrl(dir.resolve("s.db")));
        Database.initialize(conn);
        UserDao users = new UserDao(conn);
        alice = users.insert("alice", "h", "s", 1000);
        bob = users.insert("bobby", "h", "s", 1000);
        carol = users.insert("carol", "h", "s", 1000);
        MatchDao matches = new MatchDao(conn, 32);
        // alice beats bob twice, bob beats alice once, and one draw. carol never plays.
        matches.save(match(alice, bob, alice, 60_000, 9, 3, "KNIGHT", "KNIGHT", "MILITIA"));
        matches.save(match(alice, bob, alice, 120_000, 4, 5, "KNIGHT"));
        matches.save(match(bob, alice, bob, 90_000, 2, 6, "ARCHER", "MILITIA", "MILITIA"));
        matches.save(match(alice, bob, null, 30_000, 1, 1));
        stats = new StatsDao(conn);
    }

    @AfterEach
    void tearDown() throws Exception {
        conn.close();
    }

    /** A rated match where playerA buys the listed troops. A null winner is a draw, which is not rated. */
    private static MatchRecord match(long a, long b, Long winner, long durationMs, int streakA, int streakB,
            String... troopsOfA) {
        List<MatchRecord.EventRow> events = new ArrayList<>();
        for (String troop : troopsOfA) {
            events.add(new MatchRecord.EventRow(events.size(), a, "BUY_TROOP", troop));
        }
        events.add(new MatchRecord.EventRow(99, a, "SEQ_OK", ""));
        return new MatchRecord(a, b, winner, "CASTLE", 1L, durationMs, "2026-01-01T00:00:00Z",
                "2026-01-01T00:02:00Z", winner != null, streakA, streakB, events);
    }

    @Test
    void theLeaderboardIsOrderedByRatingAndSkipsBots() throws Exception {
        try (Statement s = conn.createStatement()) {
            s.executeUpdate("INSERT INTO users (username, password_hash, salt, rating, is_bot)"
                    + " VALUES ('bot_01', 'h', 's', 2000, 1)");
        }
        List<StatsDao.Rank> board = stats.leaderboard();
        assertEquals(List.of("alice", "carol", "bobby"), board.stream().map(StatsDao.Rank::name).toList());
        assertEquals(1, board.get(0).rank());
        assertEquals(2, board.get(0).wins());
        assertEquals(1, board.get(0).losses());
        assertTrue(board.get(0).rating() > 1000 && board.get(2).rating() < 1000);
        assertEquals(1000, board.get(1).rating(), "carol never played");
    }

    @Test
    void theLeaderboardStopsAtTwenty() throws Exception {
        UserDao users = new UserDao(conn);
        for (int i = 0; i < 25; i++) {
            users.insert("extra_" + i, "h", "s", 900 + i);
        }
        assertEquals(StatsDao.LEADERBOARD_SIZE, stats.leaderboard().size());
    }

    @Test
    void aPlayersStatsComeFromTheirRowAndTheirEvents() throws Exception {
        StatsDao.PlayerStats a = stats.stats("alice").orElseThrow();
        assertEquals(2, a.wins());
        assertEquals(1, a.losses());
        assertEquals(9, a.bestStreak(), "the longest streak over all her matches, on either side");
        assertEquals("KNIGHT", a.favoriteTroop(), "3 knights against 1 militia");
        assertEquals(75_000, a.avgMatchMs(), "(60 + 120 + 90 + 30) / 4 seconds");

        StatsDao.PlayerStats b = stats.stats("bobby").orElseThrow();
        assertEquals("MILITIA", b.favoriteTroop());
        assertEquals(5, b.bestStreak());
    }

    @Test
    void aPlayerWithNoMatchesHasEmptyStats() throws Exception {
        StatsDao.PlayerStats c = stats.stats("carol").orElseThrow();
        assertEquals("", c.favoriteTroop());
        assertEquals(0, c.avgMatchMs());
        assertEquals(0, c.bestStreak());
        assertTrue(stats.stats("nobody").isEmpty());
    }

    @Test
    void headToHeadCountsWinsFromEachSideAndIgnoresDraws() throws Exception {
        assertEquals(new StatsDao.HeadToHead(2, 1), stats.headToHead(alice, bob));
        assertEquals(new StatsDao.HeadToHead(1, 2), stats.headToHead(bob, alice));
        assertEquals(new StatsDao.HeadToHead(0, 0), stats.headToHead(alice, carol));
    }

    @Test
    void aShorterStreakNeverLowersTheBest() throws Exception {
        new MatchDao(conn, 32).save(match(alice, bob, alice, 10_000, 3, 0));
        assertEquals(9, stats.stats("alice").orElseThrow().bestStreak());
    }
}
