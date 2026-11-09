package com.rivalkeeps.client.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class OnlinePlayerTest {

    @Test
    void parsesTheListTheServerSends() {
        List<OnlinePlayer> players = OnlinePlayer.parse("alpha,LOBBY,1000;bravo,QUEUED,1050");

        assertEquals(new OnlinePlayer("alpha", "LOBBY", 1000), players.get(0));
        assertEquals(new OnlinePlayer("bravo", "QUEUED", 1050), players.get(1));
    }

    @Test
    void anEmptyListHasNoPlayers() {
        assertTrue(OnlinePlayer.parse("").isEmpty());
    }

    @Test
    void aBrokenEntryIsReportedNotGuessed() {
        assertThrows(IllegalArgumentException.class, () -> OnlinePlayer.parse("alpha,LOBBY"));
    }

    @Test
    void theListShowsTheStateInPlainWords() {
        String text = new OnlinePlayer("bravo", "IN_MATCH", 1050).toString();
        assertTrue(text.contains("in match"));
        assertTrue(text.contains("1050"));
    }
}
