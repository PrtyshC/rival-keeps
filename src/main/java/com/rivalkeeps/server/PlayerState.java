package com.rivalkeeps.server;

/**
 * Where one logged-in player is (spec 6.2). Every move between states is a compare-and-set, so two
 * threads cannot both claim the same player. The names are sent to the lobby list, so keep them short.
 */
public enum PlayerState {
    LOBBY, QUEUED, CHALLENGING, IN_MATCH, DISCONNECTED
}
