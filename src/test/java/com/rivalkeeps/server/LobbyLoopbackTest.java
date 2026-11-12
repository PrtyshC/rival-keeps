package com.rivalkeeps.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.SocketTimeoutException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/** The lobby over real sockets: friends, presence, and the lists the server pushes (spec Phase 8). */
class LobbyLoopbackTest {

    private static final String PASSWORD = "secret-pass";

    @TempDir
    Path dir;

    private Server server;
    private Storage storage;

    @BeforeEach
    void startServer() throws Exception {
        storage = Storage.open(dir.resolve("lobby.db"));
        GameConfig seeded = storage.config();
        var settings = new java.util.HashMap<>(seeded.settings());
        // Real matches start at 0 gold. The stats test buys one troop.
        settings.put("start_gold", 500.0);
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
    void twoAccountsBecomeFriendsSeeEachOtherAndDuel() throws Exception {
        try (RawClient a = new RawClient(server.port()); RawClient b = new RawClient(server.port())) {
            a.register("alpha", PASSWORD);
            assertEquals("", a.expect(MessageType.FRIENDS).fields().get(0), "a new account has no friends");
            b.register("bravo", PASSWORD);

            a.send(Message.of(MessageType.FRIEND_REQUEST, "bravo"));
            assertEquals("alpha", lastRequests(b), "the request reaches bravo at once");
            a.send(Message.of(MessageType.FRIEND_REQUEST, "bravo"));
            assertEquals("ALREADY_SENT", a.expect(MessageType.ERROR).fields().get(0));

            b.send(Message.of(MessageType.FRIEND_ACCEPT, "alpha"));
            assertEquals("alpha,LOBBY,1000", nonEmptyFriends(b));
            assertEquals("bravo,LOBBY,1000", nonEmptyFriends(a));

            a.send(Message.of(MessageType.QUEUE_JOIN));
            assertEquals(List.of("alpha", "QUEUED", "1000"), b.expect(MessageType.PRESENCE).fields());
            a.send(Message.of(MessageType.QUEUE_LEAVE));
            assertEquals("LOBBY", b.expect(MessageType.PRESENCE).fields().get(1));

            a.send(Message.of(MessageType.CHALLENGE, "bravo"));
            String id = b.expect(MessageType.CHALLENGE_IN).fields().get(0);
            b.send(Message.of(MessageType.CHALLENGE_ACCEPT, id));
            assertEquals("bravo", a.expect(MessageType.MATCH_START).fields().get(2));
        }
    }

    @Test
    void aFriendGoingOfflineIsPushedAndAStrangerSeesNothing() throws Exception {
        try (RawClient a = new RawClient(server.port()); RawClient b = new RawClient(server.port());
                RawClient stranger = new RawClient(server.port())) {
            a.register("alpha", PASSWORD);
            b.register("bravo", PASSWORD);
            stranger.register("carol", PASSWORD);
            stranger.expect(MessageType.FRIEND_REQUESTS);
            a.send(Message.of(MessageType.FRIEND_REQUEST, "bravo"));
            lastRequests(b);
            b.send(Message.of(MessageType.FRIEND_ACCEPT, "alpha"));
            nonEmptyFriends(a);

            b.close();
            assertEquals(List.of("bravo", "OFFLINE", "1000"), a.expect(MessageType.PRESENCE).fields());
            assertTrue(hearsNothing(stranger), "carol is nobody's friend, so she is told nothing");
        }
    }

    @Test
    void theFriendsListSurvivesALogoutAndShowsOfflineFriends() throws Exception {
        try (RawClient a = new RawClient(server.port())) {
            try (RawClient b = new RawClient(server.port())) {
                a.register("alpha", PASSWORD);
                b.register("bravo", PASSWORD);
                a.send(Message.of(MessageType.FRIEND_REQUEST, "bravo"));
                lastRequests(b);
                b.send(Message.of(MessageType.FRIEND_ACCEPT, "alpha"));
                nonEmptyFriends(a);
            }
            a.expect(MessageType.PRESENCE);
            a.send(Message.of(MessageType.LOGOUT));
            a.expect(MessageType.LOGGED_OUT);
            a.send(Message.of(MessageType.LOGIN, "alpha", com.rivalkeeps.shared.MessageCodec.encodeText(PASSWORD)));
            assertEquals("bravo,OFFLINE,1000", a.expect(MessageType.FRIENDS).fields().get(0));

            a.send(Message.of(MessageType.FRIEND_REMOVE, "bravo"));
            assertEquals("", a.expect(MessageType.FRIENDS).fields().get(0));
            a.send(Message.of(MessageType.FRIEND_REMOVE, "bravo"));
            assertEquals("NOT_FRIENDS", a.expect(MessageType.ERROR).fields().get(0));
        }
    }

    @Test
    void statsAndTheLeaderboardShowAFinishedMatch() throws Exception {
        try (RawClient a = new RawClient(server.port()); RawClient b = new RawClient(server.port())) {
            a.register("alpha", PASSWORD);
            b.register("bravo", PASSWORD);
            a.send(Message.of(MessageType.CHALLENGE, "bravo"));
            b.send(Message.of(MessageType.CHALLENGE_ACCEPT, b.expect(MessageType.CHALLENGE_IN).fields().get(0)));
            String matchId = a.expect(MessageType.MATCH_START).fields().get(0);
            a.send(Message.of(MessageType.READY, matchId));
            b.send(Message.of(MessageType.READY, matchId));
            a.waitFor(s -> s.tick() > 0);
            a.send(Message.of(MessageType.BUY_TROOP, "MILITIA"));
            a.waitFor(s -> !s.entities().isEmpty() || s.queueA() > 0);
            b.send(Message.of(MessageType.SURRENDER));
            a.expect(MessageType.MATCH_END);

            // The save runs on the writer thread after the match ends, so ask until it shows.
            List<String> mine = List.of();
            for (int i = 0; i < 100 && (mine.isEmpty() || mine.get(2).equals("0")); i++) {
                Thread.sleep(50);
                a.send(Message.of(MessageType.GET_STATS, "alpha"));
                mine = a.expect(MessageType.STATS).fields();
            }
            assertEquals(List.of("alpha", "1016", "1", "0"), mine.subList(0, 4));
            assertEquals("MILITIA", mine.get(5), "the one troop alpha bought");
            assertEquals(List.of("0", "0"), mine.subList(7, 9), "no head-to-head against yourself");

            a.send(Message.of(MessageType.GET_STATS, "bravo"));
            List<String> theirs = a.expect(MessageType.STATS).fields();
            assertEquals(List.of("1", "0"), theirs.subList(7, 9), "alpha leads bravo 1 - 0");

            a.send(Message.of(MessageType.GET_LEADERBOARD));
            assertEquals("1,alpha,1016,1,0;2,bravo,984,0,1", a.expect(MessageType.LEADERBOARD).fields().get(0));

            a.send(Message.of(MessageType.GET_STATS, "nobody"));
            assertEquals("NO_SUCH_USER", a.expect(MessageType.ERROR).fields().get(0));
        }
    }

    /** Reads until a FRIEND_REQUESTS that is not empty arrives, and returns its list. */
    private static String lastRequests(RawClient client) throws Exception {
        while (true) {
            String list = client.expect(MessageType.FRIEND_REQUESTS).fields().get(0);
            if (!list.isEmpty()) {
                return list;
            }
        }
    }

    private static String nonEmptyFriends(RawClient client) throws Exception {
        while (true) {
            String list = client.expect(MessageType.FRIENDS).fields().get(0);
            if (!list.isEmpty()) {
                return list;
            }
        }
    }

    /** True when the server sends this client nothing for a short while. */
    private static boolean hearsNothing(RawClient client) throws Exception {
        client.timeout(400);
        try {
            client.next();
            return false;
        } catch (SocketTimeoutException expected) {
            return true;
        }
    }
}
