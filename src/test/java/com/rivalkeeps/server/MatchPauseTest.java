package com.rivalkeeps.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.server.db.SeedConfig;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.SnapshotCodec;
import com.rivalkeeps.shared.TroopType;

/**
 * Pause, reconnect, AFK and the ready timeout (spec Phase 10), driven tick by tick with no threads.
 * Time is counted in ticks, so a 60 s reconnect window runs in a few milliseconds.
 */
class MatchPauseTest {

    private static final int TICK_MS = 50;

    private final RecordingSink a = new RecordingSink();
    private final RecordingSink b = new RecordingSink();

    private static GameConfig config(Map<String, Double> changes) {
        GameConfig seed = SeedConfig.get();
        Map<String, Double> settings = new HashMap<>(seed.settings());
        settings.putAll(changes);
        return new GameConfig(seed.troops(), seed.towers(), seed.upgrades(), seed.powers(), settings, seed.drops());
    }

    private Match running(GameConfig config) {
        Match match = new Match(1, config, 42L, a, b);
        match.onReady(Side.A);
        match.onReady(Side.B);
        ticks(match, 3000 / TICK_MS + 2);
        assertTrue(a.has(MessageType.STATE), "the match is running");
        return match;
    }

    private static boolean ticks(Match match, int count) {
        boolean over = false;
        for (int i = 0; i < count; i++) {
            over = match.tick();
        }
        return over;
    }

    private static long lastTick(RecordingSink sink) {
        List<Message> states = sink.of(MessageType.STATE).toList();
        return SnapshotCodec.fromMessage(states.get(states.size() - 1)).tick();
    }

    private static Message last(RecordingSink sink, MessageType type) {
        List<Message> all = sink.of(type).toList();
        return all.get(all.size() - 1);
    }

    @Test
    void aDroppedPlayerPausesTheMatchAndTheOtherIsTold() {
        Match match = running(config(Map.of()));
        long before = lastTick(b);

        match.leave(Side.A);
        ticks(match, 40);

        assertEquals(before, lastTick(b), "nothing advances while a player is away");
        Message paused = b.of(MessageType.PAUSED).findFirst().orElseThrow();
        assertEquals(List.of("DISCONNECT", "60000"), paused.fields());
        assertEquals(2, b.of(MessageType.PAUSED).count(), "one countdown message per second of the pause");
        assertFalse(b.has(MessageType.MATCH_END));
    }

    @Test
    void requestsDuringAPauseAreRefused() {
        Match match = running(config(Map.of("start_gold", 500.0)));
        match.leave(Side.A);
        match.submit(Side.B, new PlayerAction.BuyTroop(TroopType.MILITIA));
        match.tick();
        assertEquals("PAUSED", last(b, MessageType.ERROR).fields().get(0));
    }

    @Test
    void comingBackInTimeResumesTheMatchWithFreshSequences() {
        Match match = running(config(Map.of()));
        long sequencesBefore = b.of(MessageType.SEQ_NEW).count();
        match.leave(Side.A);
        ticks(match, 100);
        long before = lastTick(b);

        match.rejoin(Side.A);
        assertFalse(ticks(match, 5));

        assertTrue(a.has(MessageType.RESUMED) && b.has(MessageType.RESUMED));
        assertEquals(before + 5, lastTick(b), "the match runs again from where it stopped");
        assertEquals(sequencesBefore + 1, b.of(MessageType.SEQ_NEW).count(),
                "the waiting player also gets a new sequence, because the old one's clock ran on");
        assertFalse(b.of(MessageType.SEQ_RESULT).anyMatch(m -> m.fields().get(3).equals("TIMEOUT")),
                "the pause must not break the waiting player's streak");
    }

    @Test
    void notComingBackForfeitsWhenTheWindowCloses() {
        Match match = running(config(Map.of("reconnect_ms", 2000.0)));
        match.leave(Side.B);
        assertFalse(ticks(match, 39));
        assertTrue(match.tick(), "the 40th paused tick is 2 s");

        Message end = last(a, MessageType.MATCH_END);
        assertEquals(List.of("A", "DISCONNECT"), end.fields().subList(0, 2));
        assertEquals(Side.A, match.outcome().winner());
        assertTrue(match.tick(), "an ended match stays ended");
    }

    @Test
    void whenBothLeaveTheFirstOneOutForfeits() {
        Match match = running(config(Map.of("reconnect_ms", 1000.0)));
        match.leave(Side.B);
        ticks(match, 5);
        match.leave(Side.A);
        ticks(match, 30);
        assertEquals(Side.A, match.outcome().winner(), "B left first, so B forfeits");
    }

    @Test
    void aPlayerWhoReturnsWhileTheOtherIsStillAwayKeepsWaiting() {
        Match match = running(config(Map.of()));
        match.leave(Side.A);
        ticks(match, 5);
        match.leave(Side.B);
        match.rejoin(Side.A);
        long pausedBefore = a.of(MessageType.PAUSED).count();
        ticks(match, 25);
        assertFalse(a.has(MessageType.RESUMED), "B is still away");
        assertTrue(a.of(MessageType.PAUSED).count() > pausedBefore, "A keeps hearing the countdown");

        match.rejoin(Side.B);
        ticks(match, 2);
        assertTrue(a.has(MessageType.RESUMED));
    }

    @Test
    void aReconnectedPlayerIsToldAboutAMeteorInFlight() {
        Match match = running(config(Map.of("start_gold", 20000.0)));
        match.submit(Side.B, new PlayerAction.UsePower(PowerType.METEOR));
        ticks(match, 20);
        match.leave(Side.A);
        ticks(match, 10);
        long before = a.of(MessageType.EVENT).filter(m -> m.fields().get(0).equals("METEOR_START")).count();

        match.rejoin(Side.A);
        ticks(match, 1);

        List<Message> starts = a.of(MessageType.EVENT).filter(m -> m.fields().get(0).equals("METEOR_START"))
                .toList();
        assertEquals(before + 1, starts.size());
        assertEquals("4000", starts.get(starts.size() - 1).fields().get(2), "1 s of the 5 s fall has passed");
    }

    @Test
    void aSilentPlayerForfeitsAsAfk() {
        Match match = running(config(Map.of("afk_ms", 2000.0, "start_gold", 500.0)));
        // B keeps sending something every half second. A sends nothing at all.
        boolean over = false;
        for (int i = 0; i < 60 && !over; i++) {
            if (i % 10 == 0) {
                match.submit(Side.B, new PlayerAction.BuyTroop(TroopType.MILITIA));
            }
            over = match.tick();
        }
        assertTrue(over);
        assertEquals(List.of("B", "AFK"), last(b, MessageType.MATCH_END).fields().subList(0, 2));
    }

    @Test
    void twoSilentPlayersDraw() {
        Match match = running(config(Map.of("afk_ms", 1000.0)));
        assertTrue(ticks(match, 20));
        assertEquals(List.of("DRAW", "AFK"), last(a, MessageType.MATCH_END).fields().subList(0, 2));
        assertNull(match.outcome().winner());
    }

    @Test
    void evenARefusedRequestCountsAsBeingThere() {
        Match match = running(config(Map.of("afk_ms", 1000.0)));
        for (int i = 0; i < 60; i++) {
            match.submit(Side.A, new PlayerAction.BuyTroop(TroopType.KNIGHT));
            match.submit(Side.B, new PlayerAction.BuyTroop(TroopType.KNIGHT));
            assertFalse(match.tick(), "both players are at the keyboard, even with no gold");
        }
    }

    @Test
    void aMatchWhoseScreenNeverLoadsIsCancelled() {
        Match match = new Match(1, config(Map.of("ready_timeout_ms", 1000.0)), 42L, a, b);
        match.onReady(Side.A);
        assertFalse(ticks(match, 19));
        assertTrue(match.tick());
        assertEquals(List.of("DRAW", "CANCELLED", "0"), last(a, MessageType.MATCH_END).fields());
        assertFalse(a.has(MessageType.STATE));
    }

    @Test
    void timeAwayDoesNotCountAsAfk() {
        Match match = running(config(Map.of("afk_ms", 1000.0, "reconnect_ms", 60000.0)));
        match.leave(Side.A);
        assertFalse(ticks(match, 100), "5 s paused is not 5 s idle");
    }
}
