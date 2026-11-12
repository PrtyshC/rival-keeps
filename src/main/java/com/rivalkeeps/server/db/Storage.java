package com.rivalkeeps.server.db;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;

import com.rivalkeeps.server.ai.AiLord;
import com.rivalkeeps.shared.GameConfig;

/**
 * Everything the server keeps on disk, behind one object: the file, the read pool, the single writer, the
 * account service, and the match-end save. The game numbers come from the same file, so the server's config
 * is whatever the seed says. Created once at start-up and closed at shutdown.
 */
public final class Storage implements AutoCloseable {

    private final GameConfig config;
    private final ReadPool reads;
    private final DbWriter writes;
    private final AuthService auth;
    private final int eloK;
    private final long botUserId;

    private Storage(GameConfig config, ReadPool reads, DbWriter writes, AuthService auth, long botUserId) {
        this.config = config;
        this.reads = reads;
        this.writes = writes;
        this.auth = auth;
        this.eloK = (int) config.setting("elo_k");
        this.botUserId = botUserId;
    }

    /** Opens the database file, creating and seeding it the first time. Call once, before the server accepts anyone. */
    public static Storage open(Path file) throws SQLException {
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
        } catch (IOException e) {
            throw new SQLException("cannot create the folder for " + file, e);
        }
        String url = Database.fileUrl(file);
        GameConfig config;
        try (Connection setup = Database.open(url)) {
            Database.initialize(setup);
            config = new ConfigDao(setup).load();
        }
        ReadPool reads = new ReadPool(url, 3);
        DbWriter writes = new DbWriter(url);
        AuthService auth = new AuthService(reads, writes, (int) config.setting("start_rating"));
        long botId = reads.read(c -> new UserDao(c).findByName(AiLord.NAME)
                .orElseThrow(() -> new SQLException("the seed has no AI lord account")).id());
        return new Storage(config, reads, writes, auth, botId);
    }

    /** The game numbers as the file holds them. The server is built from these. */
    public GameConfig config() {
        return config;
    }

    public AuthService auth() {
        return auth;
    }

    /** The account the AI lord plays under, so its actions can be saved against a real user id. */
    public long botUserId() {
        return botUserId;
    }

    /** Saves a finished match in the background. The future gives the new ratings, or null for an unrated match. */
    public CompletableFuture<MatchDao.NewRatings> saveMatch(MatchRecord match) {
        return writes.submit(c -> new MatchDao(c, eloK).save(match));
    }

    /** Runs a read on the read pool. For reader threads and lobby timers, never the match loop. */
    public <T> T read(SqlWork<T> work) throws SQLException {
        return reads.read(work);
    }

    /** Runs a write on the single writer thread and waits for it. Never call this from the match loop. */
    public <T> T write(SqlWork<T> work) throws SQLException {
        return writes.call(work);
    }

    @Override
    public void close() throws SQLException {
        try {
            writes.close();
        } finally {
            reads.close();
        }
    }
}
