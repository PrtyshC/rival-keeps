package com.rivalkeeps.server.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The read-only analytics queries (spec 9.5): leaderboard, one player's stats, and head-to-head. They run
 * on the read pool from reader threads, beside the writer, and never on the match loop.
 */
public final class StatsDao {

    /** How many players the leaderboard shows. */
    public static final int LEADERBOARD_SIZE = 20;

    public record Rank(int rank, String name, int rating, int wins, int losses) {
    }

    /** favoriteTroop is "" when the player has never bought a troop. avgMatchMs is 0 with no matches. */
    public record PlayerStats(long userId, String name, int rating, int wins, int losses, int bestStreak,
            String favoriteTroop, long avgMatchMs) {
    }

    /** Matches between two players, counted from the first one's side. Draws count for neither. */
    public record HeadToHead(int wins, int losses) {
    }

    private final Connection connection;

    public StatsDao(Connection connection) {
        this.connection = connection;
    }

    /** The top players by rating. Bot accounts are left out. Equal ratings are ordered by name. */
    public List<Rank> leaderboard() throws SQLException {
        List<Rank> ranks = new ArrayList<>();
        try (PreparedStatement q = connection.prepareStatement(
                "SELECT username, rating, wins, losses FROM users WHERE is_bot = 0"
                        + " ORDER BY rating DESC, username LIMIT ?")) {
            q.setInt(1, LEADERBOARD_SIZE);
            try (ResultSet r = q.executeQuery()) {
                while (r.next()) {
                    ranks.add(new Rank(ranks.size() + 1, r.getString(1), r.getInt(2), r.getInt(3), r.getInt(4)));
                }
            }
        }
        return ranks;
    }

    public Optional<PlayerStats> stats(String username) throws SQLException {
        try (PreparedStatement q = connection.prepareStatement(
                "SELECT id, username, rating, wins, losses, best_streak FROM users WHERE username = ?")) {
            q.setString(1, username);
            try (ResultSet r = q.executeQuery()) {
                if (!r.next()) {
                    return Optional.empty();
                }
                long id = r.getLong(1);
                return Optional.of(new PlayerStats(id, r.getString(2), r.getInt(3), r.getInt(4), r.getInt(5),
                        r.getInt(6), favoriteTroop(id), averageMatchMs(id)));
            }
        }
    }

    /**
     * The troop this player bought most often. Each BUY_TROOP event row holds the troop name in detail, so
     * the query groups the player's purchases by troop, counts each group, and keeps the biggest.
     */
    private String favoriteTroop(long userId) throws SQLException {
        try (PreparedStatement q = connection.prepareStatement(
                "SELECT detail, COUNT(*) FROM match_events WHERE user_id = ? AND event_type = 'BUY_TROOP'"
                        + " GROUP BY detail ORDER BY COUNT(*) DESC, detail LIMIT 1")) {
            q.setLong(1, userId);
            try (ResultSet r = q.executeQuery()) {
                return r.next() ? r.getString(1) : "";
            }
        }
    }

    private long averageMatchMs(long userId) throws SQLException {
        try (PreparedStatement q = connection.prepareStatement(
                "SELECT AVG(duration_ms) FROM matches WHERE player_a = ? OR player_b = ?")) {
            q.setLong(1, userId);
            q.setLong(2, userId);
            try (ResultSet r = q.executeQuery()) {
                return r.next() ? Math.round(r.getDouble(1)) : 0;
            }
        }
    }

    public HeadToHead headToHead(long me, long other) throws SQLException {
        int wins = 0;
        int losses = 0;
        try (PreparedStatement q = connection.prepareStatement(
                "SELECT winner, COUNT(*) FROM matches WHERE (player_a = ? AND player_b = ?)"
                        + " OR (player_a = ? AND player_b = ?) GROUP BY winner")) {
            q.setLong(1, me);
            q.setLong(2, other);
            q.setLong(3, other);
            q.setLong(4, me);
            try (ResultSet r = q.executeQuery()) {
                while (r.next()) {
                    long winner = r.getLong(1);
                    if (r.wasNull()) {
                        continue;
                    }
                    if (winner == me) {
                        wins = r.getInt(2);
                    } else {
                        losses = r.getInt(2);
                    }
                }
            }
        }
        return new HeadToHead(wins, losses);
    }
}
