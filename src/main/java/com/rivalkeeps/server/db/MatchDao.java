package com.rivalkeeps.server.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import com.rivalkeeps.server.Elo;

/**
 * Saves a finished match and its rating changes in one transaction (spec 9.4). Either everything is saved
 * or nothing is. Each rating change checks the user's version, so a row that changed under us is caught and the
 * whole transaction is rolled back and retried, up to three times.
 *
 * checkpoint is a test seam: the tests use it to fail the transaction halfway, or to change a row between the
 * read and the update. The server passes a no-op.
 */
public final class MatchDao {

    /** Thrown inside the transaction when a row changed since it was read. It means "retry", not "fail". */
    private static final class VersionConflict extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    /** The ratings after a rated match. Null when the match was not rated. */
    public record NewRatings(int playerA, int playerB) {
    }

    /** A named point inside the transaction. Tests use it to inject a failure or a concurrent change. */
    @FunctionalInterface
    public interface Checkpoint {
        void at(String step) throws SQLException;
    }

    private static final int MAX_ATTEMPTS = 3;

    private final Connection connection;
    private final int eloK;
    private final Checkpoint checkpoint;

    public MatchDao(Connection connection, int eloK) {
        this(connection, eloK, step -> { });
    }

    public MatchDao(Connection connection, int eloK, Checkpoint checkpoint) {
        this.connection = connection;
        this.eloK = eloK;
        this.checkpoint = checkpoint;
    }

    public NewRatings save(MatchRecord match) throws SQLException {
        for (int attempt = 1; ; attempt++) {
            try {
                return saveOnce(match);
            } catch (VersionConflict conflict) {
                if (attempt == MAX_ATTEMPTS) {
                    throw new SQLException("match " + match.endedAt() + " kept conflicting with rating changes", conflict);
                }
            }
        }
    }

    private NewRatings saveOnce(MatchRecord match) throws SQLException {
        connection.setAutoCommit(false);
        try {
            long matchId = insertMatch(match);
            insertEvents(matchId, match);
            checkpoint.at("after-events");
            NewRatings ratings = match.rated() ? updateRatings(match) : null;
            raiseBestStreak(match.playerA(), match.bestStreakA());
            raiseBestStreak(match.playerB(), match.bestStreakB());
            checkpoint.at("before-commit");
            connection.commit();
            return ratings;
        } catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private long insertMatch(MatchRecord match) throws SQLException {
        try (PreparedStatement q = connection.prepareStatement(
                "INSERT INTO matches (player_a, player_b, winner, end_reason, seed, duration_ms, started_at, ended_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            q.setLong(1, match.playerA());
            q.setLong(2, match.playerB());
            if (match.winner() == null) {
                q.setNull(3, java.sql.Types.INTEGER);
            } else {
                q.setLong(3, match.winner());
            }
            q.setString(4, match.endReason());
            q.setLong(5, match.seed());
            q.setLong(6, match.durationMs());
            q.setString(7, match.startedAt());
            q.setString(8, match.endedAt());
            q.executeUpdate();
            try (ResultSet keys = q.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private void insertEvents(long matchId, MatchRecord match) throws SQLException {
        if (match.events().isEmpty()) {
            return;
        }
        try (PreparedStatement q = connection.prepareStatement(
                "INSERT INTO match_events (match_id, tick, user_id, event_type, detail) VALUES (?, ?, ?, ?, ?)")) {
            for (MatchRecord.EventRow event : match.events()) {
                q.setLong(1, matchId);
                q.setInt(2, event.tick());
                q.setLong(3, event.userId());
                q.setString(4, event.type());
                q.setString(5, event.detail());
                q.addBatch();
            }
            q.executeBatch();
        }
    }

    /** A longer streak replaces the stored one; a shorter one changes nothing. No version bump: it is not a rating. */
    private void raiseBestStreak(long userId, int streak) throws SQLException {
        try (PreparedStatement q = connection.prepareStatement(
                "UPDATE users SET best_streak = ? WHERE id = ? AND best_streak < ?")) {
            q.setInt(1, streak);
            q.setLong(2, userId);
            q.setInt(3, streak);
            q.executeUpdate();
        }
    }

    /** Caller is inside the transaction. Reads both ratings, then writes the new ones with version checks. */
    private NewRatings updateRatings(MatchRecord match) throws SQLException {
        long winnerId = match.winner();
        long loserId = winnerId == match.playerA() ? match.playerB() : match.playerA();
        int[] winner = readRating(winnerId);
        int[] loser = readRating(loserId);
        int gain = Elo.winnerGain(winner[0], loser[0], eloK);
        checkpoint.at("before-update");
        int newWinner = winner[0] + gain;
        int newLoser = loser[0] - gain;
        writeRating(winnerId, winner[1], newWinner, "wins");
        writeRating(loserId, loser[1], newLoser, "losses");
        return winnerId == match.playerA() ? new NewRatings(newWinner, newLoser) : new NewRatings(newLoser, newWinner);
    }

    /** Returns {rating, version} for the user. */
    private int[] readRating(long userId) throws SQLException {
        try (PreparedStatement q = connection.prepareStatement("SELECT rating, version FROM users WHERE id = ?")) {
            q.setLong(1, userId);
            try (ResultSet r = q.executeQuery()) {
                if (!r.next()) {
                    throw new SQLException("no user with id " + userId);
                }
                return new int[] {r.getInt("rating"), r.getInt("version")};
            }
        }
    }

    /** The column name is one of two fixed strings chosen in code, never user input. */
    private void writeRating(long userId, int expectedVersion, int newRating, String counter) throws SQLException {
        String sql = "UPDATE users SET rating = ?, " + counter + " = " + counter
                + " + 1, version = version + 1 WHERE id = ? AND version = ?";
        try (PreparedStatement q = connection.prepareStatement(sql)) {
            q.setInt(1, newRating);
            q.setLong(2, userId);
            q.setInt(3, expectedVersion);
            if (q.executeUpdate() != 1) {
                throw new VersionConflict();
            }
        }
    }
}
