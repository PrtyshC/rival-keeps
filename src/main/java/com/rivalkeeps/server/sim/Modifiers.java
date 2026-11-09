package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Arena;

import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.StatusEffectType;
import com.rivalkeeps.shared.TowerDef;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopDef;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * Turns upgrade levels and active powers into the final numbers the rules use (spec 3.10 and 3.11).
 * Nothing here stores state. Each method reads the match and returns a number.
 */
final class Modifiers {

    private Modifiers() {
    }

    /** Upgrade level times that upgrade's per-level value (for example 0.15 for Blacksmith). */
    private static double levelBonus(MatchState s, Side side, UpgradeType type) {
        return s.upgradeLevel(side, type) * s.config().upgrades().get(type).valuePerLevel();
    }

    /** Armory: applies when a troop spawns, so it does not change troops already on the lane. */
    static int troopMaxHp(MatchState s, Side side, TroopDef def) {
        return (int) Math.round(def.hp() * (1 + levelBonus(s, side, UpgradeType.ARMORY)));
    }

    /** Masonry: towers and walls. */
    static int buildingMaxHp(MatchState s, Side side, int baseHp) {
        return (int) Math.round(baseHp * (1 + levelBonus(s, side, UpgradeType.MASONRY)));
    }

    /** Blacksmith and Rally both multiply troop damage. */
    static double damageFactor(MatchState s, Side side) {
        double rally = s.isPowerActive(side, PowerType.RALLY)
                ? 1 + s.config().powers().get(PowerType.RALLY).value()
                : 1;
        return (1 + levelBonus(s, side, UpgradeType.BLACKSMITH)) * rally;
    }

    /** Rally speeds up your own troops. Bolas slows the troop it hits. Tar slows enemies on the Tar user's half. */
    static double speedFactor(MatchState s, Troop troop) {
        Side side = troop.side();
        Side enemy = side.opponent();
        double factor = 1;
        if (s.isPowerActive(side, PowerType.RALLY)) {
            factor *= 1 + s.config().powers().get(PowerType.RALLY).value();
        }
        if (troop.hasEffect(StatusEffectType.SLOW)) {
            factor *= 1 - s.config().setting("slow_percent") / 100;
        }
        if (s.isPowerActive(enemy, PowerType.TAR) && Arena.onHalf(enemy, troop.x())) {
            factor *= 1 - s.config().powers().get(PowerType.TAR).value();
        }
        return factor;
    }

    /** Drill Yard: the spawn gap shrinks. Read when a troop leaves the gate. */
    static long spawnGapMs(MatchState s, Side side, TroopDef def) {
        return Math.round(def.spawnGapMs() * (1 + levelBonus(s, side, UpgradeType.DRILL_YARD)));
    }

    /** Fletching: archers get the bonus. */
    static double troopRange(MatchState s, Side side, TroopDef def) {
        if (def.id() != TroopType.ARCHER) {
            return def.rangeUnits();
        }
        return def.rangeUnits() * (1 + levelBonus(s, side, UpgradeType.FLETCHING));
    }

    /** Fletching: archer towers, ballistas, and windlasses get the bonus. */
    static double towerRange(MatchState s, Side side, TowerDef def) {
        boolean fletched = def.id() == TowerType.ARROW_TOWER
                || def.id() == TowerType.BALLISTA
                || def.id() == TowerType.WINDLASS;
        if (!fletched) {
            return def.rangeUnits();
        }
        return def.rangeUnits() * (1 + levelBonus(s, side, UpgradeType.FLETCHING));
    }

    /** Farms: the income steps are in settings because they are uneven (4, 8, 14). */
    static long farmsIncomePerSecond(MatchState s, Side side) {
        int level = s.upgradeLevel(side, UpgradeType.FARMS);
        if (level == 0) {
            return 0;
        }
        return (long) s.config().setting("farms_income_l" + level);
    }
}
