package com.rivalkeeps.shared;

/**
 * What a building does besides attacking, or instead of attacking (spec 3.9). SLOW and POISON
 * match the timed effects in StatusEffectType. SPAWN_MILITIA and BLOCK are not timed effects,
 * so they live here.
 */
public enum TowerEffect {
    NONE, SLOW, POISON, SPAWN_MILITIA, BLOCK
}
