package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;

/** Rally Horn: your troops are faster and hit harder for the duration. The bonus is read in Modifiers. */
final class RallyPower implements Power {

    @Override
    public void activate(MatchState s, Side side) {
        s.startTimer(side, PowerType.RALLY);
    }
}
