package com.rivalkeeps.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.function.Predicate;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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

    private Server server;

    /** A bare socket client: reads and writes protocol lines. */
    private static final class RawClient implements AutoCloseable {
        private final Socket socket;
        private final BufferedReader in;
        private final BufferedWriter out;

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
        GameConfig defaults = GameConfig.defaults();
        var settings = new java.util.HashMap<>(defaults.settings());
        settings.put("start_gold", 500.0);
        server = new Server(0, new GameConfig(defaults.troops(), defaults.towers(), defaults.upgrades(),
                defaults.powers(), settings, defaults.drops()));
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop();
    }

    @Test
    void twoClientsPlayAMatchAndSeeEachOthersPurchases() throws Exception {
        try (RawClient a = new RawClient(server.port()); RawClient b = new RawClient(server.port())) {
            a.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
            b.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
            assertEquals(MessageType.WELCOME, a.expect(MessageType.WELCOME).type());

            Message startA = a.expect(MessageType.MATCH_START);
            Message startB = b.expect(MessageType.MATCH_START);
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
            assertEquals(GameConfig.defaults().troops().get(com.rivalkeeps.shared.TroopType.MILITIA).cost(),
                    (long) seenByB.myGold() - seenByA.myGold());
        }
    }

    @Test
    void aSequenceAnsweredOverTheWirePaysTheTyper() throws Exception {
        try (RawClient a = new RawClient(server.port()); RawClient b = new RawClient(server.port())) {
            a.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
            b.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
            a.expect(MessageType.WELCOME);
            String matchId = a.expect(MessageType.MATCH_START).fields().get(0);
            b.expect(MessageType.MATCH_START);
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
            b.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
            b.expect(MessageType.WELCOME);
            try (RawClient a = new RawClient(server.port())) {
                a.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
                String matchId = b.expect(MessageType.MATCH_START).fields().get(0);
                a.expect(MessageType.MATCH_START);
                a.send(Message.of(MessageType.READY, matchId));
                b.send(Message.of(MessageType.READY, matchId));
                b.waitFor(s -> s.tick() > 0);
            }
            // b said HELLO first, so b is side A; when side B leaves, side A wins.
            Message end = b.expect(MessageType.MATCH_END);
            assertEquals("A", end.fields().get(0));
            assertEquals("DISCONNECT", end.fields().get(1));
        }
    }

    private static boolean hasSideATroop(Snapshot s) {
        return s.entities().stream().anyMatch(e -> e.kind() == EntityKind.TROOP
                && e.side() == Side.A && e.type().equals("MILITIA"));
    }
}
