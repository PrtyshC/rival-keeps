package com.rivalkeeps.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The clock shows minutes and seconds, as in the layout mockup (plan 3.3). */
class HudTest {

    @Test
    void formatsElapsedMillisecondsAsMinutesAndSeconds() {
        assertEquals("00:00", Hud.formatClock(0));
        assertEquals("06:42", Hud.formatClock(402_000));
        assertEquals("01:05", Hud.formatClock(65_999));
    }
}
