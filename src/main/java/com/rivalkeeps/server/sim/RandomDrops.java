package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Arena;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import com.rivalkeeps.shared.DropEntry;
import com.rivalkeeps.shared.DropKind;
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

    /**
     * Applies an instant drop. Chests, relics and crates are claimed by clicking them on the lane, which
     * arrives in Phase 5. Until then, applying one throws rather than silently losing the reward.
     */
    static void apply(MatchState s, Side side, DropEntry drop) {
        switch (drop.kind()) {
            case NOTHING -> {
            }
            case GOLD -> Economy.addGold(s, side, drop.amount());
            case MILITIA -> {
                if (s.canSpawnTroop(side)) {
                    s.placeTroop(side, TroopType.MILITIA, Arena.spawnX(side), false);
                }
            }
            case BOLT -> lightning(s, side, drop.amount());
            case CHEST, RELIC, CRATE -> throw new UnsupportedOperationException(
                    drop.kind() + " needs the claimable-item code, which arrives in Phase 5");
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
        Combat.hit(s, enemies.get(s.rng().nextInt(enemies.size())), damage, side);
    }
}
