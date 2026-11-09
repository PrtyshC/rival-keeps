package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;

/**
 * Meteor: starts a fall toward the enemy castle. Simulation.step resolves the landing and the
 * "buyer's castle falls first" rule. This class only starts the fall.
 */
final class MeteorPower implements Power {

    @Override
    public void activate(MatchState s, Side side) {
        long fallMs = (long) s.config().powers().get(PowerType.METEOR).durationMs();
        s.startMeteor(side, fallMs);
        s.tellBoth(Message.of(MessageType.EVENT, "METEOR_START", side.opponent().name(), Long.toString(fallMs)));
    }
}
