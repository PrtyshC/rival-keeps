package com.rivalkeeps.server;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;

import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.GameLog;
import com.rivalkeeps.shared.Protocol;

/**
 * Entry point for the game server. It opens the database (the game numbers and the accounts), binds the port,
 * starts the acceptor, and returns; the acceptor keeps the JVM alive. --db picks the file, and the file is
 * created and seeded on first run.
 */
public final class ServerMain {

    private static final Path DEFAULT_DB = Path.of("data", "rivalkeeps.db");

    private ServerMain() {
    }

    public static void main(String[] args) throws IOException, SQLException {
        int port = Protocol.DEFAULT_PORT;
        Path db = DEFAULT_DB;
        for (int i = 0; i + 1 < args.length; i++) {
            if (args[i].equals("--port")) {
                port = Integer.parseInt(args[i + 1]);
            } else if (args[i].equals("--db")) {
                db = Path.of(args[i + 1]);
            }
        }
        GameLog.init("server");
        Storage storage = Storage.open(db);
        Server server = new Server(port, storage.config(), storage);
        server.start();
        System.out.println("started on port " + server.port() + ", database " + db.toAbsolutePath());
    }
}
