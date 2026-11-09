package com.rivalkeeps.server.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * A fixed set of read connections (spec 9.1: three). A reader thread borrows one for a login check and
 * gives it back. Reads never wait for the writer, because WAL mode lets them run beside it. Called from
 * reader threads only, never from the match loop.
 */
public final class ReadPool implements AutoCloseable {

    private final BlockingQueue<Connection> free;
    private final List<Connection> all = new ArrayList<>();

    public ReadPool(String url, int size) throws SQLException {
        free = new ArrayBlockingQueue<>(size);
        for (int i = 0; i < size; i++) {
            Connection connection = Database.open(url);
            all.add(connection);
            free.add(connection);
        }
    }

    /** Borrows a connection, runs the work, and gives the connection back even if the work fails. */
    public <T> T read(SqlWork<T> work) throws SQLException {
        Connection connection;
        try {
            connection = free.take();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("interrupted while waiting for a database connection", e);
        }
        try {
            return work.run(connection);
        } finally {
            free.add(connection);
        }
    }

    @Override
    public void close() throws SQLException {
        SQLException first = null;
        for (Connection connection : all) {
            try {
                connection.close();
            } catch (SQLException e) {
                first = first == null ? e : first;
            }
        }
        if (first != null) {
            throw first;
        }
    }
}
