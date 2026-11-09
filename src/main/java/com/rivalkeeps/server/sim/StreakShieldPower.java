package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;

/**
 * Streak Shield: a wrong key does not break your streak. The minigame code that checks this arrives in
 * Phase 5. This class only starts the timer.
 */
final class StreakShieldPower implements Power {

    @Override
    public void activate(MatchState s, Side side) {
        s.startTimer(side, PowerType.STREAK_SHIELD);
    }
}
