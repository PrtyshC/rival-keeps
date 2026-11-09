package com.rivalkeeps.server.db;

import java.sql.Connection;
import java.sql.SQLException;

/** One piece of database work, run with a connection the pool or writer lends out. */
@FunctionalInterface
public interface SqlWork<T> {

    T run(Connection connection) throws SQLException;
}
