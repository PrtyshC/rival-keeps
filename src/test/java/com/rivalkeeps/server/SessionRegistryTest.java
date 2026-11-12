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
    void presenceGoesToOnlineFriendsAndNobodyElse() {
        SessionRegistry registry = new SessionRegistry();
        RecordingSink friendSink = new RecordingSink();
        RecordingSink strangerSink = new RecordingSink();
        Session alpha = registry.add("alpha", 1000, new RecordingSink());
        registry.add("bravo", 1050, friendSink);
        registry.add("carol", 990, strangerSink);
        alpha.friends(java.util.Set.of("bravo", "dave_offline"));

        alpha.moveTo(PlayerState.LOBBY, PlayerState.QUEUED);
        registry.announce(alpha);

        assertEquals(java.util.List.of("alpha", "QUEUED", "1000"),
                friendSink.of(MessageType.PRESENCE).findFirst().orElseThrow().fields());
        assertTrue(strangerSink.of(MessageType.PRESENCE).findAny().isEmpty(), "a non-friend sees nothing");
    }

    @Test
    void aPlayerWhoLeftIsAnnouncedAsOffline() {
        SessionRegistry registry = new SessionRegistry();
        RecordingSink friendSink = new RecordingSink();
        Session alpha = registry.add("alpha", 1000, new RecordingSink());
        registry.add("bravo", 1050, friendSink);
        alpha.friends(java.util.Set.of("bravo"));

        registry.remove(alpha);
        registry.announce(alpha);

        assertEquals("OFFLINE", friendSink.of(MessageType.PRESENCE).findFirst().orElseThrow().fields().get(1));
        assertEquals("OFFLINE", registry.statusOf("alpha"));
    }
}
