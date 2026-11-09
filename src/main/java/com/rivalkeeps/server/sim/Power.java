package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;

/**
 * One power's effect (spec 3.11). Actions checks the cost, the cooldown, and the once-per-match rule,
 * and pays before calling activate. So activate only applies the effect and cannot fail.
 */
interface Power {

    void activate(MatchState s, Side side);

    static Power of(PowerType type) {
        return switch (type) {
            case RALLY -> new RallyPower();
            case VOLLEY -> new VolleyPower();
            case REPAIR -> new RepairPower();
            case TAR -> new TarPower();
            case STREAK_SHIELD -> new StreakShieldPower();
            case METEOR -> new MeteorPower();
        };
    }
}
