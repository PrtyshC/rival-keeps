package com.rivalkeeps.server.db;

/**
 * One row of the users table, as read from the database. The version is the optimistic-lock counter that
 * MatchDao checks before it changes a rating (spec 9.4).
 */
public record UserRow(long id, String username, String passwordHash, String salt, int rating, int version,
        boolean bot) {
}
