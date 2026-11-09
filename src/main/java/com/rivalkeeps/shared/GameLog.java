package com.rivalkeeps.shared;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.logging.FileHandler;
import java.util.logging.Formatter;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * Writes the game's log to one file per run, so playtest problems can be sent back. Every java.util.logging
 * message goes there (server, client, match), and so does any crash on any thread, with its stack trace.
 * Call init() once, at the start of main(). Logs also still print to the console.
 */
public final class GameLog {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static final Logger CRASH = Logger.getLogger("crash");

    private GameLog() {
    }

    /** Opens logs/<role>-<date-time>.log under the working folder. Returns the file, or null if it failed. */
    public static Path init(String role) {
        return init(Path.of("logs"), role);
    }

    /** Same as init(role), into the given folder. Tests use a temporary folder. */
    public static Path init(Path folder, String role) {
        try {
            Files.createDirectories(folder);
            // The process id keeps two games started in the same second from sharing one file.
            Path file = folder.resolve(role + "-" + LocalDateTime.now().format(STAMP)
                    + "-pid" + ProcessHandle.current().pid() + ".log");
            FileHandler handler = new FileHandler(file.toAbsolutePath().toString(), true);
            handler.setFormatter(new LineFormatter());
            handler.setLevel(Level.ALL);
            Logger root = Logger.getLogger("");
            root.addHandler(handler);
            root.setLevel(Level.INFO);
            Thread.setDefaultUncaughtExceptionHandler((thread, error) ->
                    CRASH.log(Level.SEVERE, "uncaught exception on thread " + thread.getName(), error));
            Logger.getLogger(GameLog.class.getName()).info("logging to " + file.toAbsolutePath());
            return file;
        } catch (IOException e) {
            System.err.println("Could not open the log file: " + e.getMessage());
            return null;
        }
    }

    /** One line per record: time, level, short logger name, message, then the stack trace if there is one. */
    static final class LineFormatter extends Formatter {

        @Override
        public String format(LogRecord record) {
            StringBuilder line = new StringBuilder();
            line.append(TIME.format(Instant.ofEpochMilli(record.getMillis()).atZone(ZoneId.systemDefault())))
                    .append(' ')
                    .append(String.format("%-7s", record.getLevel().getName()))
                    .append(' ')
                    .append(shortName(record.getLoggerName()))
                    .append(" | ")
                    .append(formatMessage(record))
                    .append(System.lineSeparator());
            if (record.getThrown() != null) {
                StringWriter trace = new StringWriter();
                record.getThrown().printStackTrace(new PrintWriter(trace));
                line.append(trace);
            }
            return line.toString();
        }

        private static String shortName(String logger) {
            if (logger == null || logger.isEmpty()) {
                return "root";
            }
            return logger.substring(logger.lastIndexOf('.') + 1);
        }
    }
}
