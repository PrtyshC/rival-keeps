package com.rivalkeeps.shared;

/**
 * Base stats for one troop type (spec 3.8). Speed is in units per second, and the
 * attack and spawn timers are in milliseconds. A sapper has attackMs 0, meaning it explodes once.
 */
public record TroopDef(
        TroopType id,
        String name,
        int cost,
        int hp,
        int damage,
        int rangeUnits,
        int speed,
        int attackMs,
        int spawnGapMs,
        boolean armored,
        MovementType movement,
        String special) {
}
