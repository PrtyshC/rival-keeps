package com.rivalkeeps.server.sim;

import com.rivalkeeps.shared.Arena;

import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TroopDef;
import com.rivalkeeps.shared.TroopType;

/**
 * Moves queued troops out of the gate, one at a time (spec 3.8). The next troop waits for the
 * spawn gap of the troop that just left, after the Drill Yard discount. Nothing leaves while the
 * side is at its troop cap.
 */
final class Spawner {

    private Spawner() {
    }

    static void step(MatchState s, long dt) {
        for (Side side : Side.values()) {
            spawnFromQueue(s, side, dt);
        }
    }

    private static void spawnFromQueue(MatchState s, Side side, long dt) {
        SideState ss = s.side(side);
        ss.tickSpawnCooldown(dt);
        if (ss.queue().isEmpty() || ss.spawnCooldownMs() > 0 || !s.canSpawnTroop(side)) {
            return;
        }
        TroopType type = ss.queue().poll();
        TroopDef def = s.config().troops().get(type);
        s.placeTroop(side, type, Arena.spawnX(side), false);
        ss.setSpawnCooldownMs(Modifiers.spawnGapMs(s, side, def));
    }
}
