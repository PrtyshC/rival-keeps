package com.rivalkeeps.server.sim;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;

import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * One side's money and timers: gold, the spawn queue, upgrade levels, power cooldowns, and the
 * powers that are running now. Every change to gold goes through spend or addGold, so it cannot go negative.
 */
final class SideState {

    private static final long MS_PER_SECOND = 1000;

    private long gold;
    private final Deque<TroopType> queue = new ArrayDeque<>();
    private long spawnCooldownMs;
    private long incomeProgressMs;
    private long goldenHourMs;
    private final Map<UpgradeType, Integer> upgrades = new EnumMap<>(UpgradeType.class);
    private final Map<PowerType, Long> cooldownsMs = new EnumMap<>(PowerType.class);
    private final Map<PowerType, Long> activeMs = new EnumMap<>(PowerType.class);
    private final EnumSet<PowerType> usedOnce = EnumSet.noneOf(PowerType.class);

    SideState(long startGold) {
        this.gold = startGold;
    }

    long gold() {
        return gold;
    }

    void addGold(long amount) {
        gold += amount;
    }

    /** Takes the cost if there is enough gold. Returns false and changes nothing otherwise. */
    boolean spend(long cost) {
        if (cost > gold) {
            return false;
        }
        gold -= cost;
        return true;
    }

    Deque<TroopType> queue() {
        return queue;
    }

    long spawnCooldownMs() {
        return spawnCooldownMs;
    }

    void setSpawnCooldownMs(long ms) {
        spawnCooldownMs = ms;
    }

    void tickSpawnCooldown(long dt) {
        spawnCooldownMs -= dt;
    }

    /** Adds time to the income clock and returns how many whole seconds have completed. */
    long takeWholeSeconds(long dt) {
        incomeProgressMs += dt;
        long seconds = incomeProgressMs / MS_PER_SECOND;
        incomeProgressMs %= MS_PER_SECOND;
        return seconds;
    }

    int upgradeLevel(UpgradeType type) {
        return upgrades.getOrDefault(type, 0);
    }

    void setUpgradeLevel(UpgradeType type, int level) {
        upgrades.put(type, level);
    }

    long cooldownLeftMs(PowerType type) {
        return cooldownsMs.getOrDefault(type, 0L);
    }

    void startCooldown(PowerType type, long ms) {
        cooldownsMs.put(type, ms);
    }

    boolean isActive(PowerType type) {
        return activeMs.containsKey(type);
    }

    void startTimer(PowerType type, long ms) {
        activeMs.put(type, ms);
    }

    boolean usedOnce(PowerType type) {
        return usedOnce.contains(type);
    }

    void markUsedOnce(PowerType type) {
        usedOnce.add(type);
    }

    Map<PowerType, Long> activePowers() {
        return Map.copyOf(activeMs);
    }

    /** Golden Hour (a relic): minigame gold is doubled while it runs. Claiming again restarts it. */
    void startGoldenHour(long ms) {
        goldenHourMs = ms;
    }

    boolean isGoldenHour() {
        return goldenHourMs > 0;
    }

    long goldenHourLeftMs() {
        return goldenHourMs;
    }

    /** Counts down every cooldown and active power, and drops the ones that have finished. */
    void tickTimers(long dt) {
        cooldownsMs.replaceAll((k, v) -> v - dt);
        cooldownsMs.values().removeIf(v -> v <= 0);
        activeMs.replaceAll((k, v) -> v - dt);
        activeMs.values().removeIf(v -> v <= 0);
        goldenHourMs = Math.max(0, goldenHourMs - dt);
    }
}
