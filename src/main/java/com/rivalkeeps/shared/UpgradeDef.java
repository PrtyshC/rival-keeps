package com.rivalkeeps.shared;

import java.util.List;

/**
 * One upgrade line (spec 3.10). costs has one entry per level, so its size is maxLevel.
 * valuePerLevel means different things per upgrade (a percent, HP, or a range change), so the
 * description says what it is. Farms income is in the settings, not here, because its steps are uneven.
 */
public record UpgradeDef(
        UpgradeType id,
        String name,
        int maxLevel,
        List<Integer> costs,
        double valuePerLevel,
        String description) {

    public UpgradeDef {
        costs = List.copyOf(costs);
    }
}
