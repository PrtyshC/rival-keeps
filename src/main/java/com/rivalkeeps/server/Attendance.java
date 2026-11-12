package com.rivalkeeps.server;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.rivalkeeps.shared.Side;

/**
 * Who is missing from a match, and for how long (spec 8.5). It tracks players whose connection dropped,
 * players who came back, and players who are connected but have stopped playing (AFK). Time is counted in
 * ticks, not read from a clock, so a test can run a whole minute in an instant. Match owns one of these and
 * every call is made with the match lock held.
 */
final class Attendance {

    private final long reconnectMs;
    private final long afkMs;
    /** In the order they left, so the first one to leave is the one who forfeits. */
    private final List<Side> away = new ArrayList<>();
    private final EnumSet<Side> back = EnumSet.noneOf(Side.class);
    private final long[] idleMs = new long[Side.values().length];
    private boolean paused;
    private long pausedMs;

    Attendance(long reconnectMs, long afkMs) {
        this.reconnectMs = reconnectMs;
        this.afkMs = afkMs;
    }

    /** A player's connection dropped. */
    void leave(Side side) {
        back.remove(side);
        if (!away.contains(side)) {
            away.add(side);
        }
    }

    /** A player is on a new connection. They need the things a snapshot does not carry, even if never away. */
    void rejoin(Side side) {
        away.remove(side);
        back.add(side);
    }

    boolean anyAway() {
        return !away.isEmpty();
    }

    /** Marks the match paused. Returns the time left before the first player to leave forfeits. */
    long pause() {
        if (!paused) {
            paused = true;
            pausedMs = 0;
        }
        return Math.max(0, reconnectMs - pausedMs);
    }

    /** Adds one tick to the pause. Returns the side that forfeits once the window has closed, else null. */
    Side waitOneTick(long tickMs) {
        pausedMs += tickMs;
        return pausedMs >= reconnectMs ? away.get(0) : null;
    }

    /** True once each second of the pause, so the players can be told how long is left. */
    boolean secondJustStarted(long tickMs) {
        return pausedMs % 1000 < tickMs;
    }

    /** Ends a pause. Returns true if there was one. */
    boolean resume() {
        boolean was = paused;
        paused = false;
        return was;
    }

    /** The players who reconnected since this was last asked. Call it only when nobody is away. */
    Set<Side> takeBack() {
        Set<Side> returned = EnumSet.copyOf(back);
        back.clear();
        return returned;
    }

    /** A player sent a game request, so they are at the keyboard. */
    void played(Side side) {
        idleMs[side.ordinal()] = 0;
    }

    /** Adds one tick of silence to both players, and returns those who have now been silent too long. */
    Set<Side> idleTooLong(long tickMs) {
        Set<Side> idle = EnumSet.noneOf(Side.class);
        for (Side side : Side.values()) {
            idleMs[side.ordinal()] += tickMs;
            if (idleMs[side.ordinal()] >= afkMs) {
                idle.add(side);
            }
        }
        return idle;
    }
}
