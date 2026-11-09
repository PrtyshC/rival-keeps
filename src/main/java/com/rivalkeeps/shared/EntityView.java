package com.rivalkeeps.shared;

/**
 * One unit or building as one player sees it in a snapshot (spec 7.4). Positions are world
 * units from 0 to 1000. The id is the server's entity ID, so the client can match it across ticks.
 */
public record EntityView(
        long id,
        EntityKind kind,
        String type,
        Side side,
        int x,
        int hp,
        int maxHp,
        EntityAction action) {
}
