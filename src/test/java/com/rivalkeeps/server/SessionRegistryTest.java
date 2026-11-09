package com.rivalkeeps.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.MessageType;

class SessionRegistryTest {

    @Test
    void namesAreThreeToSixteenLettersDigitsOrUnderscore() {
        assertTrue(SessionRegistry.validName("abc"));
        assertTrue(SessionRegistry.validName("Player_01"));
        assertTrue(SessionRegistry.validName("abcdefghijklmnop"));
        assertFalse(SessionRegistry.validName("ab"));
        assertFalse(SessionRegistry.validName("abcdefghijklmnopq"));
        assertFalse(SessionRegistry.validName("a|b"));
        assertFalse(SessionRegistry.validName("a b c"));
    }

    @Test
    void aTakenNameIsRefusedUntilItIsRemoved() {
        SessionRegistry registry = new SessionRegistry();
        Session first = registry.add("alpha", 1000, new RecordingSink());

        assertNull(registry.add("alpha", 1000, new RecordingSink()));
        registry.remove(first);
        assertNull(registry.find("alpha"));
        assertNotNull(registry.add("alpha", 1000, new RecordingSink()));
    }

    @Test
    void theLobbyListNamesEveryOnlinePlayer() {
        SessionRegistry registry = new SessionRegistry();
        RecordingSink sink = new RecordingSink();
        registry.add("alpha", 1000, sink);
        registry.add("bravo", 1050, new RecordingSink());

        registry.broadcastPlayers();

        String list = sink.of(MessageType.PLAYERS).findFirst().orElseThrow().fields().get(0);
        assertTrue(list.contains("alpha,LOBBY,1000"));
        assertTrue(list.contains("bravo,LOBBY,1050"));
        assertEquals(2, list.split(";").length);
    }
}
