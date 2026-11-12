package com.rivalkeeps.server.sim;

/**
 * Why a match ended. The names match the matches.end_reason values in spec section 9.2. CANCELLED is a
 * match that never started, because a player's battle screen did not load in time.
 */
public enum EndReason {
    CASTLE, METEOR, SURRENDER, DISCONNECT, AFK, CANCELLED
}
