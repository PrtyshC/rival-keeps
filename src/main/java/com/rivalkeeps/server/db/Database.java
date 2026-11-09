package com.rivalkeeps.server.db;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Opens the SQLite database and makes sure its tables and game data exist (spec 9.1). Runs at start-up
 * on the main thread, before any client can connect. Every connection gets the same PRAGMAs, so reads and
 * the writer behave the same way.
 */
public final class Database {

    private static final String SCHEMA = "/db/schema.sql";
    private static final String SEED = "/db/seed.sql";
    private static final String MEMORY_URL = "jdbc:sqlite::memory:";

    private Database() {
    }

    public static String fileUrl(Path file) {
        return "jdbc:sqlite:" + file.toAbsolutePath();
    }

    /** A new connection with foreign keys on and a 5 s wait for locks. WAL lets reads run beside the writer. */
    public static Connection open(String url) throws SQLException {
        Connection connection = DriverManager.getConnection(url);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.execute("PRAGMA foreign_keys=ON");
            statement.execute("PRAGMA busy_timeout=5000");
        }
        return connection;
    }

    /** A throw-away database in memory, for the client's defaults and for tests. It lasts as long as the connection. */
    public static Connection openMemory() throws SQLException {
        Connection connection = open(MEMORY_URL);
        initialize(connection);
        return connection;
    }

    /** Creates the tables if missing, and loads the seed only when the settings table is still empty. */
    public static void initialize(Connection connection) throws SQLException {
        SqlScript.run(connection, SCHEMA);
        if (isEmpty(connection, "game_settings")) {
            SqlScript.run(connection, SEED);
        }
    }

    private static boolean isEmpty(Connection connection, String table) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rows.next();
            return rows.getLong(1) == 0;
        }
    }
}
