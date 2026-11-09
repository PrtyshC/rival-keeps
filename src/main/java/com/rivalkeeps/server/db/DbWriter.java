package com.rivalkeeps.server.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The only thread that writes to the database (spec 9.1). Every write runs here one at a time, so two
 * match results never interleave and the optimistic version checks only fail when something outside the
 * server changed a row. Match ticks never submit here; match results are handed over at match end.
 */
public final class DbWriter implements AutoCloseable {

    private final ExecutorService thread = Executors.newSingleThreadExecutor(task -> {
        Thread t = new Thread(task, "db-writer");
        t.setDaemon(true);
        return t;
    });
    private final Connection connection;

    public DbWriter(String url) throws SQLException {
        this.connection = Database.open(url);
    }

    /** Queues a write. The future finishes with the result, or with the SQLException that stopped it. */
    public <T> CompletableFuture<T> submit(SqlWork<T> work) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return work.run(connection);
            } catch (SQLException e) {
                throw new CompletionException(e);
            }
        }, thread);
    }

    /** Queues a write and waits for it. Only for a reader thread that needs the answer before it can reply. */
    public <T> T call(SqlWork<T> work) throws SQLException {
        try {
            return submit(work).get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SQLException("interrupted while waiting for a database write", e);
        } catch (ExecutionException e) {
            // get() unwraps CompletionException, so the cause is the SQLException itself when there is one.
            if (e.getCause() instanceof SQLException sql) {
                throw sql;
            }
            throw new SQLException("database write failed", e.getCause());
        }
    }

    @Override
    public void close() throws SQLException {
        thread.shutdown();
        connection.close();
    }
}
