package com.rivalkeeps.shared;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * The balance numbers from spec section 3, as typed records, a drop table, and a settings map.
 *
 * This class holds no numbers. The values come from the database seed (spec 9.3) through ConfigDao, so
 * tuning is a data change. Scalar settings live in a map keyed by name. A missing key throws, so a typo
 * cannot silently become zero. The drop table must cover every roll from 1 to 100 exactly once; the
 * constructor checks this.
 */
public record GameConfig(
        Map<TroopType, TroopDef> troops,
        Map<TowerType, TowerDef> towers,
        Map<UpgradeType, UpgradeDef> upgrades,
        Map<PowerType, PowerDef> powers,
        Map<String, Double> settings,
        List<DropEntry> drops) {

    public GameConfig {
        troops = Map.copyOf(troops);
        towers = Map.copyOf(towers);
        upgrades = Map.copyOf(upgrades);
        powers = Map.copyOf(powers);
        settings = Map.copyOf(settings);
        drops = List.copyOf(drops);
        checkDropCoverage(drops);
    }

    public double setting(String key) {
        Double value = settings.get(key);
        if (value == null) {
            throw new IllegalArgumentException("missing setting: " + key);
        }
        return value;
    }

    private static void checkDropCoverage(List<DropEntry> drops) {
        int next = 1;
        for (DropEntry d : drops.stream().sorted(Comparator.comparingInt(DropEntry::rollMin)).toList()) {
            DefChecks.require(d.rollMin() == next, "drop table has a gap or overlap at roll " + next);
            next = d.rollMax() + 1;
        }
        DefChecks.require(next == 101, "drop table must end at roll 100");
    }
}
