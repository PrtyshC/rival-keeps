package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Arena;

import com.rivalkeeps.shared.PowerDef;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerDef;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeDef;
import com.rivalkeeps.shared.UpgradeType;

/**
 * The rules for each player action (spec 3.4 to 3.11). Every method checks everything first, then
 * changes state. A refused action leaves the match exactly as it was.
 */
final class Actions {

    private Actions() {
    }

    static ActionResult buyTroop(MatchState s, Side side, TroopType type) {
        if (s.isEnded()) {
            return ActionResult.MATCH_OVER;
        }
        SideState ss = s.side(side);
        if (ss.queue().size() >= (int) s.config().setting("queue_max")) {
            return ActionResult.QUEUE_FULL;
        }
        if (!ss.spend(s.config().troops().get(type).cost())) {
            return ActionResult.NOT_ENOUGH_GOLD;
        }
        ss.queue().add(type);
        return ActionResult.OK;
    }

    static ActionResult buildTower(MatchState s, Side side, int slot, TowerType type) {
        if (s.isEnded()) {
            return ActionResult.MATCH_OVER;
        }
        if (slot < 0 || slot >= Arena.slotCount()) {
            return ActionResult.INVALID_SLOT;
        }
        if (towerAt(s, side, slot) != null) {
            return ActionResult.SLOT_TAKEN;
        }
        TowerDef def = s.config().towers().get(type);
        if (!s.side(side).spend(def.cost())) {
            return ActionResult.NOT_ENOUGH_GOLD;
        }
        s.placeTower(side, slot, type, Modifiers.buildingMaxHp(s, side, def.hp()));
        return ActionResult.OK;
    }

    /** Sells at 50% of cost (setting sell_refund_percent), whatever the building's current HP. */
    static ActionResult sellTower(MatchState s, Side side, int slot) {
        if (s.isEnded()) {
            return ActionResult.MATCH_OVER;
        }
        Tower tower = towerAt(s, side, slot);
        if (tower == null) {
            return ActionResult.NO_TOWER;
        }
        long refund = (long) (tower.def().cost() * s.config().setting("sell_refund_percent") / 100);
        s.side(side).addGold(refund);
        s.removeTower(tower);
        return ActionResult.OK;
    }

    static ActionResult buyUpgrade(MatchState s, Side side, UpgradeType type) {
        if (s.isEnded()) {
            return ActionResult.MATCH_OVER;
        }
        UpgradeDef def = s.config().upgrades().get(type);
        int level = s.upgradeLevel(side, type);
        if (level >= def.maxLevel()) {
            return ActionResult.MAX_LEVEL;
        }
        if (!s.side(side).spend(def.costs().get(level))) {
            return ActionResult.NOT_ENOUGH_GOLD;
        }
        s.side(side).setUpgradeLevel(type, level + 1);
        applyUpgradeToExisting(s, side, type, def);
        return ActionResult.OK;
    }

    /** Masonry and Castle Walls change buildings and the castle that already exist. Other upgrades are read when used. */
    private static void applyUpgradeToExisting(MatchState s, Side side, UpgradeType type, UpgradeDef def) {
        if (type == UpgradeType.MASONRY) {
            for (Tower t : s.towers()) {
                if (t.side() == side) {
                    t.raiseMaxHp(Modifiers.buildingMaxHp(s, side, t.def().hp()) - t.maxHp());
                }
            }
        } else if (type == UpgradeType.CASTLE_WALLS) {
            s.castle(side).raiseMaxHp((int) def.valuePerLevel());
        }
    }

    static ActionResult usePower(MatchState s, Side side, PowerType type) {
        if (s.isEnded()) {
            return ActionResult.MATCH_OVER;
        }
        PowerDef def = s.config().powers().get(type);
        SideState ss = s.side(side);
        if (def.oncePerMatch() && ss.usedOnce(type)) {
            return ActionResult.ALREADY_USED;
        }
        if (!def.oncePerMatch() && ss.cooldownLeftMs(type) > 0) {
            return ActionResult.ON_COOLDOWN;
        }
        if (!ss.spend(def.cost())) {
            return ActionResult.NOT_ENOUGH_GOLD;
        }
        if (def.oncePerMatch()) {
            ss.markUsedOnce(type);
        } else {
            ss.startCooldown(type, def.cooldownMs());
        }
        Power.of(type).activate(s, side);
        s.show("POWER_USED", side, type);
        return ActionResult.OK;
    }

    static ActionResult claimItem(MatchState s, Side side, long id) {
        if (s.isEnded()) {
            return ActionResult.MATCH_OVER;
        }
        return s.items().claim(s, side, id);
    }

    /** Surrender ends the match at once. The other side wins. */
    static ActionResult surrender(MatchState s, Side side) {
        if (s.isEnded()) {
            return ActionResult.MATCH_OVER;
        }
        s.endMatch(side.opponent(), EndReason.SURRENDER);
        return ActionResult.OK;
    }

    private static Tower towerAt(MatchState s, Side side, int slot) {
        for (Tower t : s.towers()) {
            if (t.side() == side && t.slot() == slot) {
                return t;
            }
        }
        return null;
    }
}
