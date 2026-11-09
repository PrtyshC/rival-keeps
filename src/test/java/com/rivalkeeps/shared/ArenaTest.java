package com.rivalkeeps.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Slot positions are exact, so a tower's x maps back to its slot. */
class ArenaTest {

    @Test
    void slotPositionsMapBackToTheirSlot() {
        for (Side side : Side.values()) {
            for (int slot = 0; slot < Arena.slotCount(); slot++) {
                assertEquals(slot, Arena.slotAt(side, Arena.slotX(side, slot)));
            }
        }
    }

    @Test
    void positionsThatAreNotSlotsGiveMinusOne() {
        assertEquals(-1, Arena.slotAt(Side.A, 151));
        assertEquals(-1, Arena.slotAt(Side.B, 150));
    }
}
