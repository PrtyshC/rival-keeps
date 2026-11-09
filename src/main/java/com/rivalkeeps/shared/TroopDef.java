package com.rivalkeeps.shared;

import static com.rivalkeeps.shared.DefChecks.require;

/**
 * Base stats for one troop type (spec 3.8). Speed is units per second; timers are milliseconds.
 *
 * explodesOnce marks the Sapper, which deals its damage once and dies. Such a troop must have
 * attackMs 0. Every other troop needs a real attack interval. Nothing else uses 0 as a special value.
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
        boolean explodesOnce,
        String special) {

    public TroopDef {
        require(cost >= 0, id + ": cost must not be negative");
        require(hp > 0, id + ": hp must be positive");
        require(damage > 0, id + ": damage must be positive");
        require(rangeUnits > 0, id + ": range must be positive");
        require(speed > 0, id + ": speed must be positive");
        require(spawnGapMs > 0, id + ": spawn gap must be positive");
        require(explodesOnce ? attackMs == 0 : attackMs > 0,
                id + ": explodesOnce troops need attackMs 0; all other troops need attackMs above 0");
    }
}
