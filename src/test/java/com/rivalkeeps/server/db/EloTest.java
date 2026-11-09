package com.rivalkeeps.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class EloTest {

    @Test
    void evenPlayersGainHalfTheKFactor() {
        assertEquals(16, Elo.winnerGain(1000, 1000, 32));
    }

    @Test
    void anUpsetGainsMoreThanAnExpectedWin() {
        assertEquals(29, Elo.winnerGain(1000, 1400, 32));
    }

    @Test
    void beatingAWeakerPlayerGainsLittle() {
        assertEquals(3, Elo.winnerGain(1400, 1000, 32));
    }
}
