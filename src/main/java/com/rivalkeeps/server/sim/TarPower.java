package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;

/** Tar Pit: enemy troops on your half move slower for the duration. The slow is read in Modifiers. */
final class TarPower implements Power {

    @Override
    public void activate(MatchState s, Side side) {
        s.startTimer(side, PowerType.TAR);
    }
}
