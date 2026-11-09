package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Arena;

import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerDef;
import com.rivalkeeps.shared.TowerEffect;

/**
 * One building in a slot: an attacking tower, a Barracks, or a Wall. Its x is the slot position.
 * Its fire and spawn timers count down in milliseconds, and it is ready when a timer is 0 or below.
 */
public final class Tower extends Entity {

    private final TowerDef def;
    private final int slot;
    private long fireCooldownMs;
    private long spawnCooldownMs;

    Tower(long id, Side side, int slot, TowerDef def, int maxHp) {
        super(id, side, Arena.slotX(side, slot), maxHp);
        this.def = def;
        this.slot = slot;
        this.spawnCooldownMs = def.spawnEveryMs();
    }

    public TowerDef def() {
        return def;
    }

    public int slot() {
        return slot;
    }

    /** A Wall is the building whose effect is BLOCK. Ground troops stop at it; air troops fly over it. */
    public boolean isWall() {
        return def.effect() == TowerEffect.BLOCK;
    }

    public boolean canAttack() {
        return def.canAttack();
    }

    /** The Barracks is the building with a spawn interval. */
    public boolean isBarracks() {
        return def.spawnEveryMs() > 0;
    }

    void tickCooldowns(long dt) {
        fireCooldownMs -= dt;
        spawnCooldownMs -= dt;
    }

    boolean readyToFire() {
        return fireCooldownMs <= 0;
    }

    void startFireCooldown() {
        fireCooldownMs = def.fireMs();
    }

    boolean readyToSpawn() {
        return spawnCooldownMs <= 0;
    }

    void startSpawnCooldown() {
        spawnCooldownMs = def.spawnEveryMs();
    }
}
