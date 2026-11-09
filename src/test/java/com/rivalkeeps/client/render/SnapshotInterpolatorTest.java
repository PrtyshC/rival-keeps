package com.rivalkeeps.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.client.net.ServerConnection.Received;
import com.rivalkeeps.shared.EntityAction;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;

/** A troop glides between the last two snapshots, one tick behind the newest. Times are nanoseconds. */
class SnapshotInterpolatorTest {

    private static final long MS = 1_000_000L;
    private static final long T0 = 1_000 * MS;

    private static Received received(long tick, int troopX, long arrivedNanos) {
        EntityView troop = new EntityView(7, EntityKind.TROOP, "MILITIA", Side.A, troopX, 50, 50,
                EntityAction.WALK);
        Snapshot snapshot = new Snapshot(tick, tick * 50, false, 0, 0, 3000, 3000, 3000, 3000,
                List.of(troop), Map.of(), Map.of(), Map.of(), 0, 0, Map.of(), 0L);
        return new Received(snapshot, arrivedNanos);
    }

    @Test
    void noSnapshotMeansNoFrame() {
        assertNull(new SnapshotInterpolator(50).frameAt(T0));
    }

    @Test
    void singleSnapshotIsDrawnAsItIs() {
        SnapshotInterpolator interpolator = new SnapshotInterpolator(50);
        interpolator.accept(received(1, 100, T0));
        assertEquals(100.0, interpolator.frameAt(T0 + 10 * MS).x(entityOf(7, 100)), 1e-9);
    }

    @Test
    void troopMovesSmoothlyBetweenTheLastTwoSnapshots() {
        SnapshotInterpolator interpolator = new SnapshotInterpolator(50);
        interpolator.accept(received(1, 100, T0));
        interpolator.accept(received(2, 150, T0 + 50 * MS));

        // Right at the new arrival, still showing the older position one tick behind.
        assertEquals(100.0, x(interpolator, T0 + 50 * MS), 1e-9);
        assertEquals(125.0, x(interpolator, T0 + 75 * MS), 1e-9);
        // Once a full tick has passed, it stays at the newer position until the next snapshot.
        assertEquals(150.0, x(interpolator, T0 + 200 * MS), 1e-9);
    }

    @Test
    void newTroopAppearsWhereItIs() {
        SnapshotInterpolator interpolator = new SnapshotInterpolator(50);
        interpolator.accept(new Received(new Snapshot(1, 50, false, 0, 0, 3000, 3000, 3000, 3000,
                List.of(), Map.of(), Map.of(), Map.of(), 0, 0, Map.of(), 0L), T0));
        interpolator.accept(received(2, 120, T0 + 50 * MS));
        assertEquals(120.0, x(interpolator, T0 + 80 * MS), 1e-9);
    }

    private static double x(SnapshotInterpolator interpolator, long nowNanos) {
        return interpolator.frameAt(nowNanos).x(entityOf(7, 0));
    }

    private static EntityView entityOf(long id, int x) {
        return new EntityView(id, EntityKind.TROOP, "MILITIA", Side.A, x, 50, 50, EntityAction.WALK);
    }
}
