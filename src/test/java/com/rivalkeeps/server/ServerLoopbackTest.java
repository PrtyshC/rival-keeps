package com.rivalkeeps.server;

import com.rivalkeeps.server.db.SeedConfig;
import com.rivalkeeps.server.db.Storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.rivalkeeps.server.ai.AiLord;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Protocol;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.SnapshotCodec;

/**
 * The real server on a free port, with two raw socket clients. It checks the whole path: handshake,
 * pairing, READY, countdown, a purchase, and the purchase showing in both players' snapshots.
 */
class ServerLoopbackTest {

    private static final int TIMEOUT_MS = 15_000;
    private static final String PASSWORD = "secret-pass";

    @TempDir
    Path dir;

    private Server server;
    private Storage storage;

    /** A bare socket client: reads and writes protocol lines. */
    private static final class RawClient implements AutoCloseable {
        private final Socket socket;
        private final BufferedReader in;
        private final BufferedWriter out;
        String name;

        RawClient(int port) throws Exception {
            socket = new Socket("localhost", port);
            socket.setSoTimeout(TIMEOUT_MS);
            in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        }

        void send(Message message) throws Exception {
            out.write(MessageCodec.encode(message));
            out.write('\n');
            out.flush();
        }

        void sendRaw(String line) throws Exception {
            out.write(line);
            out.write('\n');
            out.flush();
        }

        Message next() throws Exception {
            String line = in.readLine();
            if (line == null) {
                throw new AssertionError("server closed the connection");
            }
            return MessageCodec.decode(line);
        }

        /** Reads until a message of this type arrives. */
        Message expect(MessageType type) throws Exception {
            while (true) {
                Message message = next();
                if (message.type() == type) {
                    return message;
                }
            }
        }

        /** Reads until a snapshot matches the test. */
        Snapshot waitFor(Predicate<Snapshot> test) throws Exception {
            while (true) {
                Message message = next();
                if (message.type() == MessageType.STATE) {
                    Snapshot snapshot = SnapshotCodec.fromMessage(message);
                    if (test.test(snapshot)) {
                        return snapshot;
                    }
                }
            }
        }

        @Override
        public void close() throws Exception {
            socket.close();
        }
    }

    @BeforeEach
    void startServer() throws Exception {
        // Real matches start at 0 gold. The purchase test needs some money to spend.
        storage = Storage.open(dir.resolve("test.db"));
        GameConfig seeded = storage.config();
        var settings = new java.util.HashMap<>(seeded.settings());
        settings.put("start_gold", 500.0);
        // A lone player waits 1 s, not 15 s, for the AI, so the test stays quick.
        settings.put("ai_wait_ms", 1000.0);
        server = new Server(0, new GameConfig(seeded.troops(), seeded.towers(), seeded.upgrades(),
                seeded.powers(), settings, seeded.drops()), storage);
        server.start();
    }

    @AfterEach
    void stopServer() throws Exception {
        server.stop();
        storage.close();
    }

    @Test
    void twoClientsPlayAMatchAndSeeEachOthersPurchases() throws Exception {
        try (RawClient a = new RawClient(server.port()); RawClient b = new RawClient(server.port())) {
            login(a, "alpha");
            login(b, "bravo");
            Message[] starts = startMatch(a, b);
            Message startA = starts[0];
            Message startB = starts[1];
            assertEquals("A", startA.fields().get(1));
            assertEquals("B", startB.fields().get(1));
            String matchId = startA.fields().get(0);

            a.send(Message.of(MessageType.READY, matchId));
            b.send(Message.of(MessageType.READY, matchId));
            a.waitFor(s -> s.tick() > 0);

            a.send(Message.of(MessageType.BUY_TROOP, "MILITIA"));
            Snapshot seenByA = a.waitFor(s -> hasSideATroop(s));
            Snapshot seenByB = b.waitFor(s -> hasSideATroop(s));

            assertTrue(seenByA.myGold() < seenByB.myGold(), "buying costs the buyer gold");
            assertEquals(SeedConfig.get().troops().get(com.rivalkeeps.shared.TroopType.MILITIA).cost(),
                    (long) seenByB.myGold() - seenByA.myGold());
        }
    }

    @Test
    void aSequenceAnsweredOverTheWirePaysTheTyper() throws Exception {
        try (RawClient a = new RawClient(server.port()); RawClient b = new RawClient(server.port())) {
            login(a, "alpha");
            login(b, "bravo");
            String matchId = startMatch(a, b)[0].fields().get(0);
            a.send(Message.of(MessageType.READY, matchId));
            b.send(Message.of(MessageType.READY, matchId));

            Message sequence = a.expect(MessageType.SEQ_NEW);
            // A human needs well over 60 ms per key. The server times the answer on its own clock.
            Thread.sleep(600);
            a.send(Message.of(MessageType.SEQ_SUBMIT, sequence.fields().get(0), sequence.fields().get(1)));
            Message result = a.expect(MessageType.SEQ_RESULT);
            assertEquals("1", result.fields().get(0), "a right answer is ok");
            assertEquals("1", result.fields().get(1), "the streak goes up to 1");
            assertEquals(Integer.toString(5 * sequence.fields().get(1).length()), result.fields().get(2),
                    "base 5 x length, at multiplier 1.0");
        }
    }

    @Test
    void aMalformedLineGetsAnErrorAndTheConnectionStaysOpen() throws Exception {
        try (RawClient a = new RawClient(server.port())) {
            a.sendRaw("NOT_A_MESSAGE|x");
            assertEquals("BAD_LINE", a.expect(MessageType.ERROR).fields().get(0));
            a.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
            assertEquals(MessageType.WELCOME, a.expect(MessageType.WELCOME).type());
        }
    }

    @Test
    void aWrongProtocolVersionIsRefused() throws Exception {
        try (RawClient a = new RawClient(server.port())) {
            a.send(Message.of(MessageType.HELLO, "999"));
            assertEquals("BAD_VERSION", a.expect(MessageType.ERROR).fields().get(0));
        }
    }

    @Test
    void aClientLeavingMidMatchEndsItForTheOther() throws Exception {
        try (RawClient b = new RawClient(server.port())) {
            login(b, "bravo");
            try (RawClient a = new RawClient(server.port())) {
                login(a, "alpha");
                // b challenges, so b is side A; when side B leaves, side A wins.
                String matchId = startMatch(b, a)[0].fields().get(0);
                a.send(Message.of(MessageType.READY, matchId));
                b.send(Message.of(MessageType.READY, matchId));
                b.waitFor(s -> s.tick() > 0);
            }
            Message end = b.expect(MessageType.MATCH_END);
            assertEquals("A", end.fields().get(0));
            assertEquals("DISCONNECT", end.fields().get(1));
        }
    }

    @Test
    void fourClientsRunTwoMatchesAtTheSameTime() throws Exception {
        try (RawClient w = new RawClient(server.port()); RawClient x = new RawClient(server.port());
                RawClient y = new RawClient(server.port()); RawClient z = new RawClient(server.port())) {
            login(w, "wolves");
            login(x, "xerxes");
            login(y, "yonder");
            login(z, "zephyr");
            String first = startMatch(w, x)[0].fields().get(0);
            String second = startMatch(y, z)[0].fields().get(0);
            assertTrue(!first.equals(second), "two matches get two ids");
            for (RawClient c : new RawClient[] {w, x, y, z}) {
                c.send(Message.of(MessageType.READY, c == y || c == z ? second : first));
            }
            // Both matches tick: each pair sees its own match's snapshots.
            w.waitFor(s -> s.tick() > 0);
            y.waitFor(s -> s.tick() > 0);
        }
    }

    @Test
    void aLonePlayerGetsAnAiOpponentAfterWaiting() throws Exception {
        try (RawClient a = new RawClient(server.port())) {
            login(a, "solo");
            a.send(Message.of(MessageType.QUEUE_JOIN));
            Message start = a.expect(MessageType.MATCH_START);
            assertEquals(AiLord.NAME, start.fields().get(2));
            a.send(Message.of(MessageType.READY, start.fields().get(0)));
            a.waitFor(s -> s.tick() > 0);
            // The AI has the same starting gold as a player, so it spends it on troops within a few seconds.
            a.waitFor(s -> s.entities().stream().anyMatch(e -> e.kind() == EntityKind.TROOP
                    && e.side() == Side.B));
        }
    }

    @Test
    void aFinishedMatchMovesRatingsAndSavesThem() throws Exception {
        try (RawClient a = new RawClient(server.port()); RawClient b = new RawClient(server.port())) {
            login(a, "alpha");
            login(b, "bravo");
            String matchId = startMatch(a, b)[0].fields().get(0);
            a.send(Message.of(MessageType.READY, matchId));
            b.send(Message.of(MessageType.READY, matchId));
            a.waitFor(s -> s.tick() > 0);

            a.send(Message.of(MessageType.SURRENDER));
            Message endA = a.expect(MessageType.MATCH_END);
            Message endB = b.expect(MessageType.MATCH_END);
            // Both start at 1000, so the winner gains 16 and the loser loses 16.
            assertEquals("B", endA.fields().get(0));
            assertEquals("-16", endA.fields().get(2));
            assertEquals("16", endB.fields().get(2));

            // The save runs in the background; wait until the database holds the new rating.
            long deadline = System.currentTimeMillis() + TIMEOUT_MS;
            int saved = 0;
            while (saved != 1016 && System.currentTimeMillis() < deadline) {
                Thread.sleep(50);
                saved = storage.auth().login("bravo", PASSWORD).user().rating();
            }
            assertEquals(1016, saved);
        }
    }

    @Test
    void logoutReturnsToTheLoginCardAndTheAccountCanLogInAgain() throws Exception {
        try (RawClient a = new RawClient(server.port())) {
            login(a, "alpha");
            a.send(Message.of(MessageType.LOGOUT));
            a.expect(MessageType.LOGGED_OUT);
            a.send(Message.of(MessageType.LOGIN, "alpha", MessageCodec.encodeText(PASSWORD)));
            assertEquals("alpha", a.expect(MessageType.AUTH_OK).fields().get(1));
        }
    }

    /** Says HELLO, then registers a new account and is logged in as it. */
    private static void login(RawClient client, String name) throws Exception {
        client.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
        client.expect(MessageType.WELCOME);
        client.send(Message.of(MessageType.REGISTER, name, MessageCodec.encodeText(PASSWORD)));
        assertEquals(name, client.expect(MessageType.AUTH_OK).fields().get(1));
        client.name = name;
    }

    /** challenger challenges target, target accepts. Returns both MATCH_START messages: [challenger, target]. */
    private static Message[] startMatch(RawClient challenger, RawClient target) throws Exception {
        challenger.send(Message.of(MessageType.CHALLENGE, targetName(target)));
        String challengeId = target.expect(MessageType.CHALLENGE_IN).fields().get(0);
        target.send(Message.of(MessageType.CHALLENGE_ACCEPT, challengeId));
        return new Message[] {challenger.expect(MessageType.MATCH_START), target.expect(MessageType.MATCH_START)};
    }

    private static String targetName(RawClient target) {
        return target.name;
    }

    private static boolean hasSideATroop(Snapshot s) {
        return s.entities().stream().anyMatch(e -> e.kind() == EntityKind.TROOP
                && e.side() == Side.A && e.type().equals("MILITIA"));
    }
}
