package com.rivalkeeps.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Protocol;

/**
 * Heartbeats and reconnects over real sockets (spec Phase 10): a killed socket pauses the match, the
 * token or a fresh log-in brings the player back, and no return in time is a recorded forfeit.
 */
class ReconnectLoopbackTest {

    private static final String PASSWORD = "secret-pass";

    @TempDir
    Path dir;

    private Server server;
    private Storage storage;

    private void start(Map<String, Double> changes) throws Exception {
        storage = Storage.open(dir.resolve("r.db"));
        GameConfig seed = storage.config();
        Map<String, Double> settings = new HashMap<>(seed.settings());
        settings.putAll(changes);
        server = new Server(0, new GameConfig(seed.troops(), seed.towers(), seed.upgrades(), seed.powers(),
                settings, seed.drops()), storage);
        server.start();
    }

    @AfterEach
    void stopServer() throws Exception {
        server.stop();
        storage.close();
    }

    /** a challenges b, both say READY, and the match is running. Returns a's login token. */
    private static String playing(RawClient a, RawClient b) throws Exception {
        String token = a.register("alpha", PASSWORD).fields().get(0);
        b.register("bravo", PASSWORD);
        a.send(Message.of(MessageType.CHALLENGE, "bravo"));
        b.send(Message.of(MessageType.CHALLENGE_ACCEPT, b.expect(MessageType.CHALLENGE_IN).fields().get(0)));
        String matchId = a.expect(MessageType.MATCH_START).fields().get(0);
        a.send(Message.of(MessageType.READY, matchId));
        b.send(Message.of(MessageType.READY, matchId));
        a.waitFor(s -> s.tick() > 2);
        return token;
    }

    @Test
    void aKilledSocketPausesAndTheTokenResumesTheMatch() throws Exception {
        start(Map.of());
        try (RawClient b = new RawClient(server.port())) {
            String token;
            long tickAtDrop;
            try (RawClient a = new RawClient(server.port())) {
                token = playing(a, b);
                tickAtDrop = a.waitFor(s -> true).tick();
            }
            assertEquals("DISCONNECT", b.expect(MessageType.PAUSED).fields().get(0));

            try (RawClient again = new RawClient(server.port())) {
                again.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
                again.send(Message.of(MessageType.RECONNECT, token));
                Message ok = again.expect(MessageType.AUTH_OK);
                assertEquals("alpha", ok.fields().get(1));
                assertEquals(token, ok.fields().get(0), "the same session, so the same token");
                Message start = again.expect(MessageType.MATCH_START);
                assertEquals("A", start.fields().get(1));
                assertEquals("bravo", start.fields().get(2));

                b.expect(MessageType.RESUMED);
                assertTrue(again.waitFor(s -> true).tick() >= tickAtDrop, "the same match, further on");
                again.expect(MessageType.SEQ_NEW);

                again.send(Message.of(MessageType.SURRENDER));
                assertEquals("SURRENDER", b.expect(MessageType.MATCH_END).fields().get(1));
            }
        }
    }

    @Test
    void loggingInAgainWithThePasswordAlsoTakesTheSeatBack() throws Exception {
        start(Map.of());
        try (RawClient b = new RawClient(server.port())) {
            try (RawClient a = new RawClient(server.port())) {
                playing(a, b);
            }
            b.expect(MessageType.PAUSED);
            try (RawClient again = new RawClient(server.port())) {
                again.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
                again.send(Message.of(MessageType.LOGIN, "alpha", MessageCodec.encodeText(PASSWORD)));
                again.expect(MessageType.AUTH_OK);
                assertEquals("bravo", again.expect(MessageType.MATCH_START).fields().get(2));
                b.expect(MessageType.RESUMED);
            }
        }
    }

    @Test
    void noReconnectIsAForfeitSavedAsDisconnect() throws Exception {
        start(Map.of("reconnect_ms", 500.0));
        try (RawClient b = new RawClient(server.port())) {
            String token;
            try (RawClient a = new RawClient(server.port())) {
                token = playing(a, b);
            }
            Message end = b.expect(MessageType.MATCH_END);
            assertEquals("B", end.fields().get(0));
            assertEquals("DISCONNECT", end.fields().get(1));
            assertEquals("16", end.fields().get(2), "a forfeit is a rated win");

            String reason = null;
            for (int i = 0; i < 100 && reason == null; i++) {
                Thread.sleep(50);
                reason = storage.read(c -> {
                    try (var st = c.createStatement(); var r = st.executeQuery("SELECT end_reason FROM matches")) {
                        return r.next() ? r.getString(1) : null;
                    }
                });
            }
            assertEquals("DISCONNECT", reason);

            // The session ended with the match, so the old token is worthless and the name is free again.
            try (RawClient late = new RawClient(server.port())) {
                late.send(Message.of(MessageType.RECONNECT, token));
                assertEquals("SESSION_EXPIRED", late.expect(MessageType.AUTH_FAIL).fields().get(0));
                late.send(Message.of(MessageType.LOGIN, "alpha", MessageCodec.encodeText(PASSWORD)));
                assertEquals("984", late.expect(MessageType.AUTH_OK).fields().get(2));
            }
        }
    }

    @Test
    void aClientThatGoesSilentIsDroppedAndOnePingKeepsItAlive() throws Exception {
        start(Map.of("heartbeat_timeout_ms", 1500.0));
        try (RawClient quiet = new RawClient(server.port()); RawClient chatty = new RawClient(server.port())) {
            quiet.register("alpha", PASSWORD);
            chatty.register("bravo", PASSWORD);
            long until = System.currentTimeMillis() + 3500;
            while (System.currentTimeMillis() < until) {
                chatty.send(Message.of(MessageType.PING));
                chatty.expect(MessageType.PONG);
                Thread.sleep(300);
            }
            boolean closed = false;
            try {
                quiet.timeout(2000);
                while (true) {
                    quiet.next();
                }
            } catch (AssertionError | java.io.IOException serverClosedIt) {
                closed = true;
            }
            assertTrue(closed, "the silent client is disconnected");
            // The name is free, because the session ended with the connection.
            try (RawClient again = new RawClient(server.port())) {
                again.send(Message.of(MessageType.LOGIN, "alpha", MessageCodec.encodeText(PASSWORD)));
                again.expect(MessageType.AUTH_OK);
            }
        }
    }

    @Test
    void reconnectingWhileTheOldSocketStillLooksAliveTakesItOver() throws Exception {
        start(Map.of());
        try (RawClient old = new RawClient(server.port()); RawClient fresh = new RawClient(server.port())) {
            String token = old.register("alpha", PASSWORD).fields().get(0);
            old.send(Message.of(MessageType.QUEUE_JOIN));
            old.expect(MessageType.QUEUE_STATUS);

            fresh.send(Message.of(MessageType.RECONNECT, token));
            assertEquals("alpha", fresh.expect(MessageType.AUTH_OK).fields().get(1));
            // Back in the lobby, out of the queue, so joining again works.
            fresh.send(Message.of(MessageType.QUEUE_JOIN));
            assertEquals("WAITING", fresh.expect(MessageType.QUEUE_STATUS).fields().get(0));
        }
    }

    @Test
    void aMadeUpTokenIsRefused() throws Exception {
        start(Map.of());
        try (RawClient a = new RawClient(server.port())) {
            a.send(Message.of(MessageType.RECONNECT, "not-a-token"));
            assertEquals("SESSION_EXPIRED", a.expect(MessageType.AUTH_FAIL).fields().get(0));
        }
    }
}
