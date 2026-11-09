package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Arena;

import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;

/** Arrow Volley: instant damage to every enemy troop on your half. */
final class VolleyPower implements Power {

    @Override
    public void activate(MatchState s, Side side) {
        int damage = (int) s.config().powers().get(PowerType.VOLLEY).value();
        for (Troop troop : s.troops()) {
            if (troop.side() == side.opponent() && !troop.isDead() && Arena.onHalf(side, troop.x())) {
                Combat.hit(s, troop, damage, side);
            }
        }
    }
}
