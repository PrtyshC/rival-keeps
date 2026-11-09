package com.rivalkeeps.shared;

import static com.rivalkeeps.shared.DefChecks.require;

/**
 * Base stats for one building (spec 3.9).
 *
 * Whether a building attacks comes from targets alone: NONE means it does not attack. An attacking
 * building needs a range and a fire time, but its damage may be 0 when the effect does the work
 * (Cauldron poison, Bolas slow). A non-attacking building has no damage, range, fire time or splash.
 *
 * spawnEveryMs is used only by the Barracks effect (SPAWN_MILITIA). Walls block by position and
 * never attack, so their targets are NONE.
 */
public record TowerDef(
        TowerType id,
        String name,
        int cost,
        int hp,
        int damage,
        int rangeUnits,
        int fireMs,
        int splashUnits,
        TargetKind targets,
        TowerEffect effect,
        int spawnEveryMs,
        String special) {

    public TowerDef {
        require(cost >= 0, id + ": cost must not be negative");
        require(hp > 0, id + ": hp must be positive");
        require(damage >= 0 && splashUnits >= 0, id + ": damage and splash must not be negative");
        if (targets != TargetKind.NONE) {
            require(rangeUnits > 0 && fireMs > 0, id + ": an attacking building needs a range and a fire time");
        } else {
            require(damage == 0 && rangeUnits == 0 && fireMs == 0 && splashUnits == 0,
                    id + ": a non-attacking building must have no damage, range, fire time or splash");
        }
        require((effect == TowerEffect.SPAWN_MILITIA) == (spawnEveryMs > 0),
                id + ": spawnEveryMs is set only for SPAWN_MILITIA buildings");
    }

    /** True when this building attacks. It comes from targets, so the two cannot disagree. */
    public boolean canAttack() {
        return targets != TargetKind.NONE;
    }
}
