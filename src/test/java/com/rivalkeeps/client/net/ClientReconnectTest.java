package com.rivalkeeps.client.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.rivalkeeps.server.Server;
import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Protocol;

/**
 * The real client connection against a real server (spec Phase 10, task 6). The server is told to drop
 * any client that is silent for one second, which is shorter than the client's 5 s heartbeat, so the
 * client's socket is cut mid-match. The client must then reconnect by itself and get its match back.
 */
class ClientReconnectTest {

    private static final long WAIT_MS = 15_000;

    @TempDir
    Path dir;

    private Server server;
    private Storage storage;

    private void start(Map<String, Double> changes) throws Exception {
        storage = Storage.open(dir.resolve("c.db"));
        GameConfig seed = storage.config();
        Map<String, Double> settings = new HashMap<>(seed.settings());
        settings.putAll(changes);
        server = new Server(0, new GameConfig(seed.troops(), seed.towers(), seed.upgrades(), seed.powers(),
                settings, seed.drops()), storage);
        server.start();
    }

    @AfterEach
    void stop() throws Exception {
        server.stop();
        storage.close();
    }

    /** Polls the connection until a message of this type arrives, and returns it. */
    private static Message await(ServerConnection link, MessageType type, String firstField) throws Exception {
        long deadline = System.currentTimeMillis() + WAIT_MS;
        while (System.currentTimeMillis() < deadline) {
            Message m = link.nextEvent();
            if (m == null) {
                Thread.sleep(10);
            } else if (m.type() == type && (firstField == null || m.fields().get(0).equals(firstField))) {
                return m;
            }
        }
        throw new AssertionError("no " + type + " " + firstField + " within " + WAIT_MS + " ms");
    }

    @Test
    void aCutSocketMidMatchIsReconnectedAndTheMatchComesBack() throws Exception {
        start(Map.of("heartbeat_timeout_ms", 1000.0, "ai_wait_ms", 200.0));
        ServerConnection link = new ServerConnection();
        link.connect("localhost", server.port());
        link.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
        link.send(Message.of(MessageType.REGISTER, "alpha", MessageCodec.encodeText("secret-pass")));
        String token = await(link, MessageType.AUTH_OK, null).fields().get(0);
        link.token(token);
        link.send(Message.of(MessageType.QUEUE_JOIN));
        Message firstStart = await(link, MessageType.MATCH_START, null);
        link.send(Message.of(MessageType.READY, firstStart.fields().get(0)));

        // The client now says nothing for over a second, so the server closes its socket.
        await(link, MessageType.ERROR, "RECONNECTING");
        Message again = await(link, MessageType.AUTH_OK, null);
        assertEquals(token, again.fields().get(0), "the same session");
        Message secondStart = await(link, MessageType.MATCH_START, null);
        assertEquals(firstStart.fields(), secondStart.fields(), "the same match, the same side");
        assertTrue(link.isOpen());

        long deadline = System.currentTimeMillis() + WAIT_MS;
        while (link.latest() == null && System.currentTimeMillis() < deadline) {
            Thread.sleep(20);
        }
        assertNotNull(link.latest(), "snapshots flow again on the new socket");
    }

    @Test
    void withNoTokenALostConnectionIsReportedOnceAndNotRetried() throws Exception {
        start(Map.of("heartbeat_timeout_ms", 500.0));
        ServerConnection link = new ServerConnection();
        link.connect("localhost", server.port());
        link.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
        await(link, MessageType.ERROR, "DISCONNECTED");
        assertFalse(link.isOpen());

        // The login screen opens a new socket when the player tries again.
        link.reopen();
        assertTrue(link.isOpen());
        await(link, MessageType.WELCOME, null);
    }

    @Test
    void aTokenTheServerNoLongerKnowsEndsAtTheLoginScreen() throws Exception {
        start(Map.of("heartbeat_timeout_ms", 700.0));
        ServerConnection link = new ServerConnection();
        link.connect("localhost", server.port());
        link.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
        link.send(Message.of(MessageType.REGISTER, "alpha", MessageCodec.encodeText("secret-pass")));
        link.token(await(link, MessageType.AUTH_OK, null).fields().get(0));

        // Dropped while in the lobby: the server forgets the session, so the token is refused.
        await(link, MessageType.ERROR, "RECONNECTING");
        assertEquals("SESSION_EXPIRED", await(link, MessageType.AUTH_FAIL, null).fields().get(0));
    }
}
