package com.rivalkeeps.client.render;

import java.util.HashMap;
import java.util.Map;

import com.rivalkeeps.client.net.ServerConnection.Received;
import com.rivalkeeps.shared.EntityView;

/**
 * Draws the battle one tick behind the newest snapshot and moves each troop smoothly between the last two
 * (plan 7.6). The screen shows the state the server sent one tick ago, which is always in the past, so
 * the troops never have to be guessed forward. Only the Swing thread uses it.
 */
public final class SnapshotInterpolator {

    private final double tickNanos;
    private Received previous;
    private Received current;

    public SnapshotInterpolator(long tickMs) {
        this.tickNanos = tickMs * 1_000_000.0;
    }

    /** Call with each new snapshot, in the order they arrived. */
    public void accept(Received received) {
        previous = current;
        current = received;
    }

    /** The frame to draw at nowNanos, or null before the first snapshot arrives. */
    public Frame frameAt(long nowNanos) {
        if (current == null) {
            return null;
        }
        Map<Long, Double> troopX = new HashMap<>();
        double alpha = previous == null ? 1 : clamp((nowNanos - current.arrivedNanos()) / tickNanos);
        Map<Long, EntityView> before = previous == null ? Map.of() : byId(previous);
        for (EntityView entity : current.snapshot().entities()) {
            EntityView old = before.get(entity.id());
            double from = old == null ? entity.x() : old.x();
            troopX.put(entity.id(), from + (entity.x() - from) * alpha);
        }
        return new Frame(current.snapshot(), troopX);
    }

    private static Map<Long, EntityView> byId(Received received) {
        Map<Long, EntityView> byId = new HashMap<>();
        for (EntityView entity : received.snapshot().entities()) {
            byId.put(entity.id(), entity);
        }
        return byId;
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
