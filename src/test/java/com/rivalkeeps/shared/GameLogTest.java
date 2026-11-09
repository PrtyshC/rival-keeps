package com.rivalkeeps.shared;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.FileHandler;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The log file is created, and a crash with its stack trace ends up in it. */
class GameLogTest {

    @TempDir
    Path folder;

    @AfterEach
    void detachFileHandlers() {
        Logger root = Logger.getLogger("");
        for (Handler h : root.getHandlers()) {
            if (h instanceof FileHandler) {
                root.removeHandler(h);
                h.close();
            }
        }
    }

    @Test
    void aCrashWithItsStackTraceIsWrittenToTheRunsLogFile() throws IOException {
        Path file = GameLog.init(folder, "test");
        Logger.getLogger("com.rivalkeeps.test").log(Level.SEVERE, "boom in the match",
                new IllegalStateException("bad state"));
        for (Handler h : Logger.getLogger("").getHandlers()) {
            h.flush();
        }
        String text = Files.readString(file);
        assertTrue(text.contains("SEVERE"), text);
        assertTrue(text.contains("test | boom in the match"), text);
        assertTrue(text.contains("IllegalStateException: bad state"), text);
    }
}
