package com.rivalkeeps.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Times are in nanoseconds, as the real clock gives them. The step here is 50 ms. */
class TickClockTest {

    private static final long MS = 1_000_000L;

    @Test
    void firstCallOnlySetsTheStartTime() {
        TickClock clock = new TickClock(50);
        assertEquals(0, clock.stepsDue(1_000 * MS));
    }

    @Test
    void keepsLeftoverTimeBetweenFrames() {
        TickClock clock = new TickClock(50);
        clock.stepsDue(0);
        assertEquals(2, clock.stepsDue(120 * MS));
        assertEquals(0, clock.stepsDue(130 * MS));
        assertEquals(1, clock.stepsDue(150 * MS));
    }

    @Test
    void longPauseRunsAtMostTheCapThenResumes() {
        TickClock clock = new TickClock(50);
        clock.stepsDue(0);
        assertEquals(TickClock.MAX_STEPS_PER_CALL, clock.stepsDue(10_000 * MS));
        assertEquals(2, clock.stepsDue(10_060 * MS));
    }
}
