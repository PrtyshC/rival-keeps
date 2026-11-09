package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;

/**
 * Meteor: starts a fall toward the enemy castle. Simulation.step resolves the landing and the
 * "buyer's castle falls first" rule. This class only starts the fall.
 */
final class MeteorPower implements Power {

    @Override
    public void activate(MatchState s, Side side) {
        s.startMeteor(side, (long) s.config().powers().get(PowerType.METEOR).durationMs());
    }
}
