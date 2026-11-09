package com.rivalkeeps.server.sim;

/** Why a match ended. The names match the matches.end_reason values in spec section 9.2. */
public enum EndReason {
    CASTLE, METEOR, SURRENDER, DISCONNECT, AFK
}
