package com.rivalkeeps.server;

import com.rivalkeeps.server.db.SeedConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.MessageType;

/** The random queue with a fake clock, so the 15 s AI wait can be checked without waiting 15 s. */
class MatchmakingQueueTest {

    private SessionRegistry registry;
    private RecordingStarter starter;
    private long[] clockMs;
    private MatchmakingQueue queue;

    @BeforeEach
    void setUp() {
        registry = new SessionRegistry();
        starter = new RecordingStarter();
        clockMs = new long[] {0};
        queue = new MatchmakingQueue(registry, starter, SeedConfig.get(), () -> clockMs[0]);
    }

    private Session player(String name, int rating) {
        return registry.add(name, rating, new RecordingSink());
    }

    @Test
    void twoPlayersWithCloseRatingsArePaired() {
        Session a = player("alpha", 1000);
        Session b = player("bravo", 1050);
        queue.join(a);
        queue.join(b);

        queue.tick();

        assertEquals(1, starter.pvp.size());
        assertEquals(PlayerState.IN_MATCH, a.state());
        assertEquals(PlayerState.IN_MATCH, b.state());
    }

    @Test
    void aLonePlayerGetsAnAiMatchAfter15Seconds() {
        Session a = player("alpha", 1000);
        queue.join(a);

        clockMs[0] = 14_999;
        queue.tick();
        assertTrue(starter.ai.isEmpty(), "not yet");

        clockMs[0] = 15_000;
        queue.tick();
        assertEquals(List.of("alpha"), starter.ai);
        assertEquals(PlayerState.IN_MATCH, a.state());
    }

    @Test
    void farApartPlayersWaitAndBothGetTheAi() {
        queue.join(player("weak", 1000));
        queue.join(player("strong", 1500));

        clockMs[0] = 14_000;
        queue.tick();
        assertTrue(starter.pvp.isEmpty());
        assertTrue(starter.ai.isEmpty());

        clockMs[0] = 15_000;
        queue.tick();
        assertTrue(starter.pvp.isEmpty());
        assertEquals(2, starter.ai.size());
    }

    @Test
    void theRatingWindowWidensWithWaiting() {
        assertEquals(200, queue.window(0), 0.001);
        assertEquals(250, queue.window(10_000), 0.001);
        assertEquals(350, queue.window(35_000), 0.001);
    }

    @Test
    void aPlayerInAMatchCannotJoinTheQueue() {
        RecordingSink sink = new RecordingSink();
        Session busy = registry.add("busy", 1000, sink);
        busy.moveTo(PlayerState.LOBBY, PlayerState.IN_MATCH);

        queue.join(busy);

        assertTrue(sink.of(MessageType.ERROR).anyMatch(m -> m.fields().get(0).equals("BUSY")));
        assertEquals(PlayerState.IN_MATCH, busy.state());
        clockMs[0] = 60_000;
        queue.tick();
        assertTrue(starter.ai.isEmpty(), "a busy player is never queued");
    }

    @Test
    void leavingTheQueueStopsTheWait() {
        Session a = player("alpha", 1000);
        queue.join(a);
        queue.leave(a);

        assertEquals(PlayerState.LOBBY, a.state());
        clockMs[0] = 60_000;
        queue.tick();
        assertTrue(starter.ai.isEmpty());
    }

    @Test
    void aDroppedPlayerIsRemovedFromTheQueue() {
        Session a = player("alpha", 1000);
        queue.join(a);
        queue.onDisconnect(a);

        clockMs[0] = 60_000;
        queue.tick();
        assertTrue(starter.ai.isEmpty());
    }
}
