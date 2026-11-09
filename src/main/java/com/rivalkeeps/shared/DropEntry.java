package com.rivalkeeps.shared;

/**
 * One row of the minigame drop table (spec 3.6). A roll from 1 to 100 that falls between rollMin
 * and rollMax (inclusive) gives this drop. amount means gold for GOLD, damage for BOLT, and the
 * claimable value for CHEST; it is 0 where unused.
 */
public record DropEntry(int rollMin, int rollMax, DropKind kind, int amount) {

    public DropEntry {
        DefChecks.require(rollMin >= 1 && rollMax <= 100 && rollMin <= rollMax,
                "bad roll range " + rollMin + "-" + rollMax);
        DefChecks.require(amount >= 0, "drop amount must not be negative");
    }
}
