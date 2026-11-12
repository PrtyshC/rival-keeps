package com.rivalkeeps.bot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.rivalkeeps.server.Server;
import com.rivalkeeps.server.db.StatsDao;
import com.rivalkeeps.server.db.Storage;

/** The stress test against a real server in this process: several matches at once, and no errors. */
class BotMainTest {

    @TempDir
    Path dir;

    @Test
    void fourMatchesRunAtOnceAndEndWithoutErrors() throws Exception {
        try (Storage storage = Storage.open(dir.resolve("bots.db"))) {
            Server server = new Server(0, storage.config(), storage);
            server.start();
            try {
                ByteArrayOutputStream text = new ByteArrayOutputStream();
                int errors = BotMain.run("localhost", server.port(), 4, 6, new PrintStream(text, true));
                String report = text.toString();
                assertEquals(0, errors, report);
                assertTrue(report.contains("matches finished: 4 of 4"), report);
                assertTrue(report.contains("ended by SURRENDER: 4"), report);

                // Run it again: the accounts exist now, so the bots log in instead of registering.
                assertEquals(0, BotMain.run("localhost", server.port(), 2, 3, new PrintStream(text, true)));
                assertTrue(storage.read(c -> new StatsDao(c).leaderboard()).isEmpty(),
                        "bot accounts never show on the leaderboard");
            } finally {
                server.stop();
            }
        }
    }
}
