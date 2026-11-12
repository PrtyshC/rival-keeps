package com.rivalkeeps.client.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class FriendTest {

    @Test
    void parsesTheServersList() {
        List<Friend> friends = Friend.parse("alpha,LOBBY,1000;bravo,OFFLINE,1050");
        assertEquals(List.of(new Friend("alpha", "LOBBY", 1000), new Friend("bravo", "OFFLINE", 1050)), friends);
    }

    @Test
    void anEmptyListHasNoFriends() {
        assertTrue(Friend.parse("").isEmpty());
    }

    @Test
    void aBrokenEntryIsReported() {
        assertThrows(IllegalArgumentException.class, () -> Friend.parse("alpha,LOBBY"));
    }

    @Test
    void onlyAnIdleFriendCanBeChallenged() {
        assertTrue(new Friend("a", "LOBBY", 1).canChallenge());
        assertFalse(new Friend("a", "IN_MATCH", 1).canChallenge());
        assertFalse(new Friend("a", "OFFLINE", 1).canChallenge());
        assertEquals("in a match", new Friend("a", "IN_MATCH", 1).statusText());
        assertFalse(new Friend("a", "DISCONNECTED", 1).online());
    }
}
