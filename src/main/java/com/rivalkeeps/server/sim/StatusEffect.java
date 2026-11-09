package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Side;

/**
 * A timed effect on a troop (slow or poison). It remembers which side applied it, so a poison death
 * can credit the right owner. Pulses are the fixed beats that poison damage is paid on.
 */
final class StatusEffect {

    private final Side source;
    private long remainingMs;
    private long pulseProgressMs;

    StatusEffect(Side source, long durationMs) {
        this.source = source;
        this.remainingMs = durationMs;
    }

    Side source() {
        return source;
    }

    boolean expired() {
        return remainingMs <= 0;
    }

    /** Moves the clock forward and returns how many full pulses passed in that time. */
    int advance(long dtMs, long pulseMs) {
        remainingMs -= dtMs;
        pulseProgressMs += dtMs;
        int pulses = 0;
        while (pulseProgressMs >= pulseMs) {
            pulseProgressMs -= pulseMs;
            pulses++;
        }
        return pulses;
    }
}
