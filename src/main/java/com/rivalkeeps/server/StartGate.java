package com.rivalkeeps.server;

import java.util.EnumSet;

import com.rivalkeeps.shared.Side;

/**
 * The time before a match runs (spec 3.5, 8.3): wait until both battle screens say READY, then count down.
 * If a screen never says READY, the wait times out and the match is cancelled, so one crashed client cannot
 * hold the other player forever. Match owns one and calls it with the match lock held.
 */
final class StartGate {

    /** What one tick of the gate did. */
    enum Step { WAITING, SHOW_SECONDS, OPENED, TIMED_OUT }

    private final EnumSet<Side> ready = EnumSet.noneOf(Side.class);
    private final long readyTimeoutMs;
    private double countdownLeftMs;
    private long waitedMs;
    private long shownSeconds = -1;
    private boolean open;

    StartGate(double countdownMs, long readyTimeoutMs) {
        this.countdownLeftMs = countdownMs;
        this.readyTimeoutMs = readyTimeoutMs;
    }

    void ready(Side side) {
        ready.add(side);
    }

    boolean isOpen() {
        return open;
    }

    /** The countdown number to show after a SHOW_SECONDS step. */
    long seconds() {
        return shownSeconds;
    }

    /** Advances one tick. The countdown starts on the tick both players are ready, at its full length. */
    Step tick(long tickMs) {
        if (ready.size() < Side.values().length) {
            waitedMs += tickMs;
            return waitedMs >= readyTimeoutMs ? Step.TIMED_OUT : Step.WAITING;
        }
        if (shownSeconds >= 0) {
            countdownLeftMs -= tickMs;
        }
        if (countdownLeftMs <= 0) {
            open = true;
            return Step.OPENED;
        }
        long secondsLeft = (long) Math.ceil(countdownLeftMs / 1000.0);
        if (secondsLeft != shownSeconds) {
            shownSeconds = secondsLeft;
            return Step.SHOW_SECONDS;
        }
        return Step.WAITING;
    }
}
