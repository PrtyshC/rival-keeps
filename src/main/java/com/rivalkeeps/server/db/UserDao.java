package com.rivalkeeps.server.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

/**
 * Reads and inserts account rows. Every query is a prepared statement with the user's name passed as a
 * parameter, never joined into the SQL text (spec 9.1). Rating changes are in MatchDao, inside the
 * match-end transaction.
 */
public final class UserDao {

    private final Connection connection;

    public UserDao(Connection connection) {
        this.connection = connection;
    }

    public Optional<UserRow> findByName(String username) throws SQLException {
        try (PreparedStatement q = connection.prepareStatement(
                "SELECT id, username, password_hash, salt, rating, version, is_bot FROM users WHERE username = ?")) {
            q.setString(1, username);
            try (ResultSet r = q.executeQuery()) {
                if (!r.next()) {
                    return Optional.empty();
                }
                return Optional.of(new UserRow(r.getLong("id"), r.getString("username"),
                        r.getString("password_hash"), r.getString("salt"), r.getInt("rating"),
                        r.getInt("version"), r.getInt("is_bot") == 1));
            }
        }
    }

    /** The stress-test bots register as bot_NN. They are marked, so the leaderboard can leave them out. */
    public static boolean isTestBot(String username) {
        return username.startsWith("bot_");
    }

    /** Inserts a new account and returns its id. The UNIQUE constraint is the last check against two sign-ups. */
    public long insert(String username, String passwordHash, String salt, int startRating) throws SQLException {
        try (PreparedStatement q = connection.prepareStatement(
                "INSERT INTO users (username, password_hash, salt, rating, is_bot) VALUES (?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            q.setString(1, username);
            q.setString(2, passwordHash);
            q.setString(3, salt);
            q.setInt(4, startRating);
            q.setInt(5, isTestBot(username) ? 1 : 0);
            q.executeUpdate();
            try (ResultSet keys = q.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }
}
