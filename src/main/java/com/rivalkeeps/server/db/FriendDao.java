package com.rivalkeeps.server.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Friend requests and friendships (spec 9.2, 9.4). A pair of players is always stored as one row with the
 * smaller id in user_low, so "A asked B" and "B asked A" land on the same primary key and cannot both exist.
 * Writes run on the DbWriter thread and reads on the read pool. Never called from the match loop.
 */
public final class FriendDao {

    /** One accepted friend: the name and the rating the database holds. */
    public record Friend(String name, int rating) {
    }

    private final Connection connection;

    public FriendDao(Connection connection) {
        this.connection = connection;
    }

    /**
     * Sends a request, in one transaction: find the user, then insert. Returns OK, NO_SUCH_USER, SELF,
     * ALREADY_SENT, ALREADY_FRIENDS, or ACCEPTED when the other player had already asked (the two requests
     * become one friendship).
     */
    public String request(long me, String targetName) throws SQLException {
        connection.setAutoCommit(false);
        try {
            String code = requestInTransaction(me, targetName);
            connection.commit();
            return code;
        } catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private String requestInTransaction(long me, String targetName) throws SQLException {
        long other = idOf(targetName);
        if (other < 0) {
            return "NO_SUCH_USER";
        }
        if (other == me) {
            return "SELF";
        }
        // The primary key refuses a second row for the pair, so a duplicate inserts nothing.
        try (PreparedStatement q = connection.prepareStatement(
                "INSERT OR IGNORE INTO friendships (user_low, user_high, requested_by, status)"
                        + " VALUES (?, ?, ?, 'PENDING')")) {
            setPair(q, 1, me, other);
            q.setLong(3, me);
            if (q.executeUpdate() == 1) {
                return "OK";
            }
        }
        try (PreparedStatement q = connection.prepareStatement(
                "SELECT requested_by, status FROM friendships WHERE user_low = ? AND user_high = ?")) {
            setPair(q, 1, me, other);
            try (ResultSet r = q.executeQuery()) {
                r.next();
                if (r.getString("status").equals("ACCEPTED")) {
                    return "ALREADY_FRIENDS";
                }
                if (r.getLong("requested_by") == me) {
                    return "ALREADY_SENT";
                }
            }
        }
        return setAccepted(me, other) ? "ACCEPTED" : "ALREADY_FRIENDS";
    }

    /** Accepts a request that otherName sent to me. False when there is no such request. */
    public boolean accept(long me, String otherName) throws SQLException {
        long other = idOf(otherName);
        return other >= 0 && setAccepted(me, other);
    }

    /** Declines (deletes) a request that otherName sent to me. False when there is no such request. */
    public boolean decline(long me, String otherName) throws SQLException {
        long other = idOf(otherName);
        if (other < 0) {
            return false;
        }
        try (PreparedStatement q = connection.prepareStatement(
                "DELETE FROM friendships WHERE user_low = ? AND user_high = ? AND status = 'PENDING'"
                        + " AND requested_by = ?")) {
            setPair(q, 1, me, other);
            q.setLong(3, other);
            return q.executeUpdate() == 1;
        }
    }

    /** Ends a friendship from either side. False when the two were not friends. */
    public boolean remove(long me, String otherName) throws SQLException {
        long other = idOf(otherName);
        if (other < 0) {
            return false;
        }
        try (PreparedStatement q = connection.prepareStatement(
                "DELETE FROM friendships WHERE user_low = ? AND user_high = ? AND status = 'ACCEPTED'")) {
            setPair(q, 1, me, other);
            return q.executeUpdate() == 1;
        }
    }

    public List<Friend> friends(long me) throws SQLException {
        List<Friend> friends = new ArrayList<>();
        try (PreparedStatement q = connection.prepareStatement(otherSide("u.username, u.rating")
                + " AND f.status = 'ACCEPTED' ORDER BY u.username")) {
            q.setLong(1, me);
            q.setLong(2, me);
            q.setLong(3, me);
            try (ResultSet r = q.executeQuery()) {
                while (r.next()) {
                    friends.add(new Friend(r.getString(1), r.getInt(2)));
                }
            }
        }
        return friends;
    }

    /** Names of the players whose requests are waiting for my answer. */
    public List<String> requestsTo(long me) throws SQLException {
        List<String> names = new ArrayList<>();
        try (PreparedStatement q = connection.prepareStatement(otherSide("u.username")
                + " AND f.status = 'PENDING' AND f.requested_by <> ? ORDER BY u.username")) {
            q.setLong(1, me);
            q.setLong(2, me);
            q.setLong(3, me);
            q.setLong(4, me);
            try (ResultSet r = q.executeQuery()) {
                while (r.next()) {
                    names.add(r.getString(1));
                }
            }
        }
        return names;
    }

    /** Rows that involve me, joined to the user on the other side of the pair. Takes my id three times. */
    private static String otherSide(String columns) {
        return "SELECT " + columns + " FROM friendships f JOIN users u"
                + " ON u.id = CASE WHEN f.user_low = ? THEN f.user_high ELSE f.user_low END"
                + " WHERE (f.user_low = ? OR f.user_high = ?)";
    }

    private boolean setAccepted(long me, long other) throws SQLException {
        try (PreparedStatement q = connection.prepareStatement(
                "UPDATE friendships SET status = 'ACCEPTED' WHERE user_low = ? AND user_high = ?"
                        + " AND status = 'PENDING' AND requested_by = ?")) {
            setPair(q, 1, me, other);
            q.setLong(3, other);
            return q.executeUpdate() == 1;
        }
    }

    /** The id behind a name, or -1. The AI lord's account has no password and cannot be a friend. */
    private long idOf(String username) throws SQLException {
        try (PreparedStatement q = connection.prepareStatement(
                "SELECT id FROM users WHERE username = ? AND password_hash <> '-'")) {
            q.setString(1, username);
            try (ResultSet r = q.executeQuery()) {
                return r.next() ? r.getLong(1) : -1;
            }
        }
    }

    private static void setPair(PreparedStatement q, int at, long a, long b) throws SQLException {
        q.setLong(at, Math.min(a, b));
        q.setLong(at + 1, Math.max(a, b));
    }
}
