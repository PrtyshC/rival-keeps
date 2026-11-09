package com.rivalkeeps.shared;

import static com.rivalkeeps.shared.DefChecks.require;

import java.util.List;

/**
 * One upgrade line (spec 3.10). costs has one entry per level, so its size must equal maxLevel.
 *
 * valuePerLevel is not typed yet: the unit depends on the upgrade (a percent, HP, or a spawn-gap change).
 * The description says what it means. Phase 5 replaces it with typed effects. Farms income is in the
 * settings, not here, because its steps are uneven.
 */
public record UpgradeDef(
        UpgradeType id,
        String name,
        int maxLevel,
        List<Integer> costs,
        double valuePerLevel,
        String description) {

    public UpgradeDef {
        require(maxLevel > 0, id + ": maxLevel must be positive");
        costs = List.copyOf(costs);
        require(costs.size() == maxLevel, id + ": needs exactly one cost per level");
    }
}
