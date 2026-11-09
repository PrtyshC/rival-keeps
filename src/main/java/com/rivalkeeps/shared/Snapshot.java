package com.rivalkeeps.shared;

import java.util.List;
import java.util.Map;

/**
 * Everything one player sees in one tick (spec 7.4). It holds only that player's own gold, streak and
 * timers, never the opponent's, because the server builds a separate snapshot per player.
 * The compact constructor copies every collection, so a snapshot cannot change after it is sent.
 * activePowers and goldenHourLeftMs drive the countdown bars (Streak Shield, Golden Hour).
 */
public record Snapshot(
        long tick,
        long elapsedMs,
        boolean overtime,
        long myGold,
        int myStreak,
        int castleAHp,
        int castleAMax,
        int castleBHp,
        int castleBMax,
        List<EntityView> entities,
        Map<PowerType, Long> cooldowns,
        Map<UpgradeType, Integer> upgradesA,
        Map<UpgradeType, Integer> upgradesB,
        int queueA,
        int queueB,
        Map<PowerType, Long> activePowers,
        long goldenHourLeftMs) {

    public Snapshot {
        entities = List.copyOf(entities);
        cooldowns = Map.copyOf(cooldowns);
        upgradesA = Map.copyOf(upgradesA);
        upgradesB = Map.copyOf(upgradesB);
        activePowers = Map.copyOf(activePowers);
    }
}
