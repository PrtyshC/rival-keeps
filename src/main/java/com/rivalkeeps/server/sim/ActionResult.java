package com.rivalkeeps.server.sim;

/**
 * What a player action returned. OK means the change was made. Every other value means nothing changed.
 * The names match the ERROR codes in spec 7.3 where they overlap.
 */
public enum ActionResult {
    OK,
    NOT_ENOUGH_GOLD,
    QUEUE_FULL,
    SLOT_TAKEN,
    INVALID_SLOT,
    NO_TOWER,
    MAX_LEVEL,
    ON_COOLDOWN,
    ALREADY_USED,
    MATCH_OVER,
    STALE_SEQUENCE,
    SEQUENCE_EXPIRED,
    NO_SUCH_ITEM,
    ITEM_EXPIRED
}
