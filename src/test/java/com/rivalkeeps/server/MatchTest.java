package com.rivalkeeps.server;

import com.rivalkeeps.server.db.SeedConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.SnapshotCodec;
import com.rivalkeeps.shared.TroopType;

/**
 * Drives one match tick by tick, with no threads and no sockets. Each side's messages go to its own
 * recording sink, so the tests can check exactly what each player was sent.
 */
class MatchTest {

    /** Records everything one side is sent. */
    private static final class Recorder implements MessageSink {
        private final List<Message> messages = new ArrayList<>();

        @Override
        public void send(Message message) {
            messages.add(message);
        }

        boolean has(MessageType type) {
            return messages.stream().anyMatch(m -> m.type() == type);
        }

        Snapshot lastSnapshot() {
            for (int i = messages.size() - 1; i >= 0; i--) {
                if (messages.get(i).type() == MessageType.STATE) {
                    return SnapshotCodec.fromMessage(messages.get(i));
                }
            }
            throw new AssertionError("no snapshot was sent");
        }

        void clear() {
            messages.clear();
        }
    }

    private static final class Fixture {
        final Recorder a = new Recorder();
        final Recorder b = new Recorder();
        final Match match;

        Fixture(GameConfig config) {
            match = new Match(1, config, 42L, a, b);
        }

        /** Both players say READY, then the countdown runs out and the match is running. */
        void startAndRun() {
            match.onReady(Side.A);
            match.onReady(Side.B);
            int ticks = (int) (3000 / match.tickMs()) + 5;
            for (int i = 0; i < ticks; i++) {
                match.tick();
            }
            a.clear();
            b.clear();
        }
    }

    @Test
    void countdownRunsBeforeTheMatchStarts() {
        Fixture f = new Fixture(SeedConfig.get());
        f.match.onReady(Side.A);
        f.match.tick();
        assertFalse(f.a.has(MessageType.STATE), "no snapshots before both players are ready");
        f.match.onReady(Side.B);
        f.match.tick();
        assertTrue(f.a.has(MessageType.COUNTDOWN));
        assertTrue(f.b.has(MessageType.COUNTDOWN));
        for (int i = 0; i < 70; i++) {
            f.match.tick();
        }
        assertTrue(f.a.has(MessageType.STATE), "snapshots start once the countdown ends");
    }

    /** Defaults, but with a starting purse, so a test can buy things. Real matches start at 0 gold. */
    private static GameConfig withStartGold(double gold) {
        GameConfig defaults = SeedConfig.get();
        var settings = new java.util.HashMap<>(defaults.settings());
        settings.put("start_gold", gold);
        return new GameConfig(defaults.troops(), defaults.towers(), defaults.upgrades(),
                defaults.powers(), settings, defaults.drops());
    }

    @Test
    void aNewMatchStartsWithNoGold() {
        Fixture f = new Fixture(SeedConfig.get());
        f.startAndRun();
        f.match.submit(Side.A, new PlayerAction.BuyTroop(TroopType.MILITIA));
        f.match.tick();
        assertEquals(0, f.a.lastSnapshot().myGold());
        assertEquals("NOT_ENOUGH_GOLD", f.a.messages.stream()
                .filter(m -> m.type() == MessageType.ERROR).findFirst().orElseThrow().fields().get(0));
    }

    @Test
    void buyingATroopShowsInBothPlayersSnapshots() {
        Fixture f = new Fixture(withStartGold(500));
        f.startAndRun();
        f.match.submit(Side.A, new PlayerAction.BuyTroop(TroopType.MILITIA));
        f.match.tick();

        Snapshot seenByA = f.a.lastSnapshot();
        Snapshot seenByB = f.b.lastSnapshot();
        assertTrue(seenByA.entities().stream().anyMatch(e -> e.kind() == EntityKind.TROOP
                && e.side() == Side.A && e.type().equals("MILITIA")));
        assertTrue(seenByB.entities().stream().anyMatch(e -> e.kind() == EntityKind.TROOP
                && e.side() == Side.A && e.type().equals("MILITIA")));
    }

    @Test
    void eachPlayerSeesOnlyTheirOwnGold() {
        Fixture f = new Fixture(withStartGold(500));
        f.startAndRun();
        f.match.submit(Side.A, new PlayerAction.BuyTroop(TroopType.MILITIA));
        f.match.tick();

        long startGold = 500;
        long militiaCost = SeedConfig.get().troops().get(TroopType.MILITIA).cost();
        assertEquals(startGold - militiaCost, f.a.lastSnapshot().myGold());
        assertEquals(startGold, f.b.lastSnapshot().myGold());
    }

    @Test
    void aRefusedRequestSendsAnErrorOnlyToTheSender() {
        Fixture f = new Fixture(SeedConfig.get());
        f.startAndRun();
        f.match.submit(Side.A, new PlayerAction.BuildTower(9, com.rivalkeeps.shared.TowerType.ARROW_TOWER));
        f.match.tick();
        assertTrue(f.a.has(MessageType.ERROR));
        assertEquals("INVALID_SLOT", f.a.messages.stream()
                .filter(m -> m.type() == MessageType.ERROR).findFirst().orElseThrow().fields().get(0));
        assertFalse(f.b.has(MessageType.ERROR));
    }

    @Test
    void requestsBeforeTheStartAreRefused() {
        Fixture f = new Fixture(SeedConfig.get());
        f.match.submit(Side.A, new PlayerAction.BuyTroop(TroopType.MILITIA));
        f.match.tick();
        assertTrue(f.a.has(MessageType.ERROR));
        assertEquals("NOT_STARTED", f.a.messages.get(f.a.messages.size() - 1).fields().get(0));
    }

    @Test
    void castleFallEndsTheMatchAndBothPlayersHearIt() {
        GameConfig defaults = SeedConfig.get();
        var settings = new java.util.HashMap<>(defaults.settings());
        settings.put("castle_hp", 20.0);
        settings.put("start_gold", 500.0);
        GameConfig weak = new GameConfig(defaults.troops(), defaults.towers(), defaults.upgrades(),
                defaults.powers(), settings, defaults.drops());
        Fixture f = new Fixture(weak);
        f.startAndRun();
        f.match.submit(Side.A, new PlayerAction.BuyTroop(TroopType.FOOTMAN));

        boolean over = false;
        for (int i = 0; i < 5000 && !over; i++) {
            over = f.match.tick();
        }
        assertTrue(over, "the match should end once a castle falls");
        for (Recorder r : List.of(f.a, f.b)) {
            Message end = r.messages.get(r.messages.size() - 1);
            assertEquals(MessageType.MATCH_END, end.type());
            assertEquals("A", end.fields().get(0));
            assertEquals("CASTLE", end.fields().get(1));
        }
    }

    @Test
    void aDisconnectedPlayerLeavesTheOtherWinning() {
        Fixture f = new Fixture(SeedConfig.get());
        f.startAndRun();
        f.match.abandon(Side.A);
        assertTrue(f.match.tick());
        Message end = f.b.messages.get(f.b.messages.size() - 1);
        assertEquals(MessageType.MATCH_END, end.type());
        assertEquals("B", end.fields().get(0));
        assertEquals("DISCONNECT", end.fields().get(1));
    }
}
