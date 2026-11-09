package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;

/** Repair Crews: heals your towers and walls by a share of their max HP. The castle is not included. */
final class RepairPower implements Power {

    @Override
    public void activate(MatchState s, Side side) {
        double fraction = s.config().powers().get(PowerType.REPAIR).value();
        for (Tower tower : s.towers()) {
            if (tower.side() == side && !tower.isDead()) {
                tower.heal((int) Math.round(tower.maxHp() * fraction));
            }
        }
    }
}
