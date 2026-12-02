package com.rivalkeeps.client.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Color;

import org.junit.jupiter.api.Test;

/** Tip rotation and the friend presence colours. */
class MenuExtrasTest {

    @Test
    void tipsWrapAround() {
        assertEquals(Tips.at(0), Tips.at(Tips.count()));
        assertEquals(Tips.at(Tips.count() - 1), Tips.at(-1));
        assertNotEquals(Tips.at(0), Tips.at(1));
        assertTrue(Tips.count() >= 6);
    }

    @Test
    void presenceColoursAreGreenGoldGrey() {
        Color online = FriendRow.colorOf(new Friend("a", "LOBBY", 1000));
        Color match = FriendRow.colorOf(new Friend("a", "IN_MATCH", 1000));
        Color off = FriendRow.colorOf(new Friend("a", "OFFLINE", 1000));
        assertTrue(online.getGreen() > online.getRed() && online.getGreen() > online.getBlue());
        assertTrue(match.getRed() > match.getBlue() && match.getGreen() > match.getBlue());
        assertEquals(off.getRed() - off.getBlue() < 20, true);
        assertNotEquals(online, match);
        assertNotEquals(match, off);
    }
}
