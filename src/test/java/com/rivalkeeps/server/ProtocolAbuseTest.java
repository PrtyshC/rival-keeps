package com.rivalkeeps.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * A hostile or broken client must never hurt the server (spec 6.1: the server is in charge). These tests
 * send every message type with missing, wrong and absurd fields, in every state a client can be in, and
 * then check that the connection still answers and that an honest player on the same server is unharmed.
 */
class ProtocolAbuseTest {

    private static final String PASSWORD = "secret-pass";
    private static final List<String> BAD_FIELDS = List.of("", "x", "-1", "99999999999999999999", "NaN", "A;B,C",
            "DROP TABLE users", " ", "MILITIA", "4", "null", "é中");

    @TempDir
    Path dir;

    private Server server;
    private Storage storage;

    @BeforeEach
    void start() throws Exception {
        storage = Storage.open(dir.resolve("abuse.db"));
        server = new Server(0, storage.config(), storage);
        server.start();
    }

    @AfterEach
    void stop() throws Exception {
        server.stop();
        storage.close();
    }

    /** Every message type with zero, one, two and three bad fields. The reply to PING proves it survived. */
    private static void abuse(RawClient client) throws Exception {
        Random random = new Random(7);
        for (MessageType type : MessageType.values()) {
            if (type == MessageType.LOGOUT || type == MessageType.SURRENDER) {
                // These two are valid with no fields and would end the state under test.
                continue;
            }
            for (int fields = 0; fields <= 3; fields++) {
                StringBuilder line = new StringBuilder(type.name());
                for (int f = 0; f < fields; f++) {
                    line.append('|').append(BAD_FIELDS.get(random.nextInt(BAD_FIELDS.size())));
                }
                client.sendRaw(line.toString());
            }
        }
        client.sendRaw("");
        client.sendRaw("|||");
        client.sendRaw("x".repeat(20_000));
        client.send(Message.of(MessageType.PING));
        client.expect(MessageType.PONG);
    }

    @Test
    void garbageBeforeLoginIsRefusedAndTheConnectionSurvives() throws Exception {
        try (RawClient stranger = new RawClient(server.port())) {
            abuse(stranger);
            stranger.send(Message.of(MessageType.QUEUE_JOIN));
            assertEquals("NOT_LOGGED_IN", stranger.expect(MessageType.ERROR).fields().get(0));
        }
    }

    @Test
    void garbageFromTheLobbyDoesNotBreakTheSession() throws Exception {
        try (RawClient a = new RawClient(server.port())) {
            a.register("alpha", PASSWORD);
            abuse(a);
            a.send(Message.of(MessageType.GET_STATS, "alpha"));
            assertEquals("alpha", a.expect(MessageType.STATS).fields().get(0));
        }
    }

    @Test
    void garbageDuringAMatchCannotCheatOrCrashIt() throws Exception {
        try (RawClient a = new RawClient(server.port()); RawClient b = new RawClient(server.port())) {
            a.register("alpha", PASSWORD);
            b.register("bravo", PASSWORD);
            a.send(Message.of(MessageType.CHALLENGE, "bravo"));
            b.send(Message.of(MessageType.CHALLENGE_ACCEPT, b.expect(MessageType.CHALLENGE_IN).fields().get(0)));
            String matchId = a.expect(MessageType.MATCH_START).fields().get(0);
            a.send(Message.of(MessageType.READY, matchId));
            b.send(Message.of(MessageType.READY, matchId));
            b.waitFor(s -> s.tick() > 0);

            abuse(a);
            // Requests a cheater would try: someone else's sequence, a slot that does not exist, a fake item.
            a.send(Message.of(MessageType.SEQ_SUBMIT, "1", "UUUUUUUU"));
            a.send(Message.of(MessageType.BUILD_TOWER, "7", "WALL"));
            a.send(Message.of(MessageType.BUILD_TOWER, "-1", "WALL"));
            a.send(Message.of(MessageType.CLAIM_ITEM, "123456"));
            a.send(Message.of(MessageType.USE_POWER, "METEOR"));
            a.send(Message.of(MessageType.BUY_TROOP, "KNIGHT"));

            long tick = b.waitFor(s -> true).tick();
            var later = b.waitFor(s -> s.tick() > tick + 10);
            assertEquals(3000, later.castleAHp());
            assertEquals(3000, later.castleBHp());
            assertTrue(later.entities().isEmpty(), "nothing was bought with gold that does not exist");
            assertEquals(0, a.waitFor(s -> s.tick() > tick + 10).myGold(), "no gold was invented");

            b.send(Message.of(MessageType.SURRENDER));
            assertEquals("A", a.expect(MessageType.MATCH_END).fields().get(0));
        }
    }

    @Test
    void sqlInANameOrPasswordIsJustText() throws Exception {
        try (RawClient a = new RawClient(server.port())) {
            a.register("alpha", PASSWORD);
            a.send(Message.of(MessageType.FRIEND_REQUEST, "x' OR '1'='1"));
            assertEquals("NO_SUCH_USER", a.expect(MessageType.ERROR).fields().get(0));
            a.send(Message.of(MessageType.GET_STATS, "alpha'; DROP TABLE users;--"));
            assertEquals("NO_SUCH_USER", a.expect(MessageType.ERROR).fields().get(0));
            a.send(Message.of(MessageType.GET_STATS, "alpha"));
            assertEquals("alpha", a.expect(MessageType.STATS).fields().get(0), "the users table is still there");
        }
    }
}
