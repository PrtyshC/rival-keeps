package com.rivalkeeps.client.tutorial;

import java.util.Set;
import java.util.function.Predicate;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * One screen of the tutorial, as plain data. An EXPLAIN step pauses the game and waits for the learner to
 * press Next. A DO step runs the game and ends by itself when its condition becomes true. The FREE step is
 * the real match. The step also says which requests the learner may send while it is showing, so a lesson
 * cannot be spoiled by buying the wrong thing. No Swing here; any thread.
 */
record TutorialStep(String id, Kind kind, Spot spot, String text, Set<MessageType> allowed, PowerType onlyPower,
        long minGold, Predicate<Progress> done) {

    enum Kind { EXPLAIN, DO, FREE }

    /**
     * What the overlay should light up. TutorialSpots turns each name into screen rectangles. The TAB_ spots
     * light the tab to click, and its cards once that tab is open.
     */
    enum Spot { NONE, CASTLES, CASTLES_HUD, HUD, CLOCK, GOLD, MINIGAME, SHOP, SHOP_TABS, SHOP_ITEMS, MY_SLOTS, TAB_TROOPS,
        TAB_TOWERS, TAB_TOWERS_SLOTS, TAB_UPGRADES, TAB_POWERS, MY_HALF }

    /** What the lesson has seen since this step began: the snapshots at its start and now, and arrows finished. */
    record Progress(Snapshot now, Snapshot start, int sequences) {
    }

    /** True when the learner may send this request during this step. */
    boolean permits(Message message, GameConfig config) {
        if (kind == Kind.FREE) {
            return true;
        }
        if (!allowed.contains(message.type())) {
            return false;
        }
        try {
            if (message.type() == MessageType.USE_POWER && onlyPower != null
                    && !message.fields().get(0).equals(onlyPower.name())) {
                return false;
            }
            return costOf(message, config) <= config.setting("tutorial_cost_cap");
        } catch (IllegalArgumentException | IndexOutOfBoundsException e) {
            return false;
        }
    }

    /** The gold a purchase request would cost, or 0 for a request that costs nothing. */
    private static long costOf(Message m, GameConfig config) {
        return switch (m.type()) {
            case BUY_TROOP -> config.troops().get(TroopType.valueOf(m.fields().get(0))).cost();
            case BUILD_TOWER -> config.towers().get(TowerType.valueOf(m.fields().get(1))).cost();
            case BUY_UPGRADE -> config.upgrades().get(UpgradeType.valueOf(m.fields().get(0))).costs().get(0);
            case USE_POWER -> config.powers().get(PowerType.valueOf(m.fields().get(0))).cost();
            default -> 0;
        };
    }
}
