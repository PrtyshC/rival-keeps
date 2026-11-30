package com.rivalkeeps.client.tutorial;

import com.rivalkeeps.shared.Arena;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;

/**
 * The single small tip shown during free play. It looks at the newest snapshot and picks the most useful
 * thing to say right now, or nothing. It never pauses anything and holds no state, so the panel decides how
 * long a tip stays. No Swing; any thread.
 */
final class TutorialTips {

    private static final double CASTLE_DANGER = 0.4;

    private TutorialTips() {
    }

    /** The tip for this moment, or null when the learner is doing fine. */
    static String pick(Snapshot s, GameConfig config) {
        return pick(s, config, TutorialMode.ADVANCED);
    }

    /** Basic only talks about what Basic taught, so it never mentions upgrades. */
    static String pick(Snapshot s, GameConfig config, TutorialMode mode) {
        if (s == null) {
            return null;
        }
        long cheapestTroop = config.troops().values().stream().mapToLong(t -> t.cost()).min().orElse(0);
        long cheapestTower = config.towers().values().stream().mapToLong(t -> t.cost()).min().orElse(0);
        boolean enemyOnMyHalf = s.entities().stream().anyMatch(e -> e.kind() == EntityKind.TROOP
                && e.side() == Side.B && Arena.onHalf(Side.A, e.x()));
        boolean hasTower = s.entities().stream().anyMatch(TutorialTips::mine);
        if (s.castleAHp() < s.castleAMax() * CASTLE_DANGER) {
            return "Your castle is in danger! Buy troops or build a tower now.";
        }
        if (s.myGold() < cheapestTroop) {
            return "No gold to spend? Type the arrows in the box to earn some.";
        }
        if (enemyOnMyHalf) {
            return hasTower ? "Enemy troops are on your side. Buy troops to meet them."
                    : "Enemy troops are on your side. Build a tower or buy troops.";
        }
        if (!hasTower && s.myGold() >= cheapestTower) {
            return "You can afford a tower. Open the Towers tab and click a glowing slot.";
        }
        if (mode == TutorialMode.ADVANCED && s.upgradesA().isEmpty() && s.myGold() >= config.upgrades().values().stream()
                .mapToLong(u -> u.costs().get(0)).min().orElse(Long.MAX_VALUE)) {
            return "An upgrade lasts the whole match. Try one in the Upgrades tab.";
        }
        return null;
    }

    private static boolean mine(EntityView e) {
        return e.kind() == EntityKind.BUILDING && e.side() == Side.A;
    }
}
