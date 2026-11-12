package com.rivalkeeps.client.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** The small pieces of text logic in the lobby tabs. */
class LobbyPanesTest {

    @Test
    void winRateIsWinsOverRatedMatches() {
        assertEquals("75%", StatsPane.winRate(3, 1));
        assertEquals("0%", StatsPane.winRate(0, 4));
        assertEquals("no rated matches yet", StatsPane.winRate(0, 0));
    }

    @Test
    void troopNamesAreShownInPlainWords() {
        assertEquals("Knight", StatsPane.pretty("KNIGHT"));
        assertEquals("Arrow tower", StatsPane.pretty("ARROW_TOWER"));
    }

    @Test
    void theLeaderboardReadsTheServersRows() {
        RankPane pane = new RankPane();
        pane.setRows("1,alpha,1016,1,0;2,bravo,984,0,1");
        assertEquals(2, pane.rowCount());
        pane.setRows("");
        assertEquals(0, pane.rowCount());
        assertThrows(IllegalArgumentException.class, () -> pane.setRows("1,alpha"));
    }

    @Test
    void theHeadToHeadLineNamesBothSides() {
        assertEquals("Head-to-head:  You 3 - 5 Sam", FriendsPane.recordText("Sam", 3, 5));
    }
}
