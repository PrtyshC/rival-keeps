package com.rivalkeeps.shared;

/**
 * Base stats for one tower or wall (spec 3.9). Barracks and Wall have no attack, so their
 * damage, range and fire time are 0. The effect is kept as text until Phase 5 gives it a type.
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
        String effect,
        String special) {
}
