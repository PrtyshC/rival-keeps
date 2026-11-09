package com.rivalkeeps.server;

import java.io.IOException;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.GameLog;
import com.rivalkeeps.shared.Protocol;

/**
 * Entry point for the game server. It binds the port, starts the acceptor, and returns; the acceptor
 * keeps the JVM alive. The --db option is accepted now and used from Phase 7, when the database arrives.
 */
public final class ServerMain {

    private ServerMain() {
    }

    public static void main(String[] args) throws IOException {
        int port = Protocol.DEFAULT_PORT;
        for (int i = 0; i + 1 < args.length; i++) {
            if (args[i].equals("--port")) {
                port = Integer.parseInt(args[i + 1]);
            }
        }
        GameLog.init("server");
        Server server = new Server(port, GameConfig.defaults());
        server.start();
        System.out.println("started on port " + server.port());
    }
}
