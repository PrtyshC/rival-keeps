package com.rivalkeeps.server.db;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs a .sql file from the classpath (schema.sql, seed.sql). Used once at start-up, never during a match.
 * Statements are split on ';' only outside single quotes and line comments, so a description such as
 * "explodes once; walks past troops" stays one value.
 */
final class SqlScript {

    private SqlScript() {
    }

    /** Runs every statement in the resource inside one transaction, so a failed seed leaves nothing behind. */
    static void run(Connection connection, String resource) throws SQLException {
        String sql = read(resource);
        boolean wasAutoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try (Statement statement = connection.createStatement()) {
            for (String one : split(sql)) {
                statement.execute(one);
            }
            connection.commit();
        } catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(wasAutoCommit);
        }
    }

    static List<String> split(String sql) {
        List<String> statements = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuote = false;
        boolean inLineComment = false;
        for (int i = 0; i < sql.length(); i++) {
            char ch = sql.charAt(i);
            if (inLineComment) {
                inLineComment = ch != '\n';
                current.append(ch);
                continue;
            }
            if (!inQuote && ch == '-' && i + 1 < sql.length() && sql.charAt(i + 1) == '-') {
                inLineComment = true;
            }
            if (ch == '\'') {
                inQuote = !inQuote;
            }
            if (ch == ';' && !inQuote) {
                addIfNotBlank(statements, current);
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        addIfNotBlank(statements, current);
        return statements;
    }

    private static void addIfNotBlank(List<String> statements, CharSequence text) {
        if (!text.toString().isBlank()) {
            statements.add(text.toString());
        }
    }

    private static String read(String resource) throws SQLException {
        try (InputStream in = SqlScript.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new SQLException("missing database resource: " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new SQLException("cannot read " + resource, e);
        }
    }
}
