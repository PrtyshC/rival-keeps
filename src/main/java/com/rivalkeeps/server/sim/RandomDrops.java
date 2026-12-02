package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Arena;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import com.rivalkeeps.shared.DropEntry;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TroopType;

/**
 * The minigame drop table (spec 3.6). The server rolls, so a player cannot choose a lucky result.
 * Every roll uses the match's seeded generator, so a seed replays the same drops.
 */
final class RandomDrops {

    private RandomDrops() {
    }

    static DropEntry roll(GameConfig config, SplittableRandom rng) {
        int roll = rng.nextInt(1, 101);
        for (DropEntry entry : config.drops()) {
            if (roll >= entry.rollMin() && roll <= entry.rollMax()) {
                return entry;
            }
        }
        throw new IllegalStateException("drop table does not cover roll " + roll);
    }

    /** Applies a drop. Chests, relics, crates and powers wait on the lane to be clicked, so they become items. */
    static void apply(MatchState s, Side side, DropEntry drop) {
        switch (drop.kind()) {
            case NOTHING -> {
            }
            case GOLD -> {
                Economy.addGold(s, side, drop.amount());
                s.show(side, "BONUS", "GOLD", drop.amount() * s.overtimeMultiplier());
            }
            case MILITIA -> {
                if (s.canSpawnTroop(side)) {
                    s.placeTroop(side, TroopType.MILITIA, Arena.spawnX(side), false);
                    s.show(side, "BONUS", "MILITIA", 0);
                }
            }
            case BOLT -> lightning(s, side, drop.amount());
            case CHEST, RELIC, CRATE, POWER_RALLY, POWER_VOLLEY, POWER_REPAIR, POWER_TAR, POWER_STREAK_SHIELD -> s.items().spawn(s, side, drop.kind());
        }
    }

    /** Lightning Bolt: damage to one random enemy troop. The pick uses the match's generator. */
    private static void lightning(MatchState s, Side side, int damage) {
        List<Troop> enemies = new ArrayList<>();
        for (Troop troop : s.troops()) {
            if (troop.side() != side && !troop.isDead()) {
                enemies.add(troop);
            }
        }
        if (enemies.isEmpty()) {
            return;
        }
        Troop struck = enemies.get(s.rng().nextInt(enemies.size()));
        s.show("LIGHTNING", struck.x());
        Combat.hit(s, struck, damage, side);
    }
}
