package com.rivalkeeps.client.render;

/**
 * Turns real elapsed time into fixed simulation steps. The Swing timer fires about every 16 ms, but the
 * rules run in 50 ms ticks (plan 3.12), so this keeps the leftover time until a whole tick is due.
 * Only the Event Dispatch Thread calls it.
 */
public final class TickClock {

    /** Stops a long pause (a dragged window, a debugger) from running hundreds of ticks in one frame. */
    static final int MAX_STEPS_PER_CALL = 10;

    private final long stepNanos;
    private long lastNanos = Long.MIN_VALUE;
    private long leftoverNanos;

    public TickClock(long stepMs) {
        this.stepNanos = stepMs * 1_000_000L;
    }

    /** Returns how many whole steps are due at nowNanos. The first call only sets the starting time. */
    public int stepsDue(long nowNanos) {
        if (lastNanos == Long.MIN_VALUE) {
            lastNanos = nowNanos;
            return 0;
        }
        leftoverNanos += nowNanos - lastNanos;
        lastNanos = nowNanos;
        int steps = (int) Math.min(MAX_STEPS_PER_CALL, leftoverNanos / stepNanos);
        leftoverNanos -= (long) steps * stepNanos;
        if (steps == MAX_STEPS_PER_CALL) {
            leftoverNanos = Math.min(leftoverNanos, stepNanos);
        }
        return steps;
    }
}
