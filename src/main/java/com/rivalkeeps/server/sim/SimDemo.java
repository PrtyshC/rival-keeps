package com.rivalkeeps.server.sim;

import com.rivalkeeps.server.db.SeedConfig;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * Runs a scripted two-minute battle in the console with no server and no window. It prints castle HP and
 * gold once per second. The script is fixed and the seed is fixed, so every run prints the same lines.
 */
public final class SimDemo {

    private static final long TICK_MS = 50;
    private static final long TICKS_PER_SECOND = 1000 / TICK_MS;
    private static final long TOTAL_SECONDS = 120;
    private static final TroopType[] CYCLE = {
            TroopType.MILITIA, TroopType.FOOTMAN, TroopType.ARCHER, TroopType.KNIGHT, TroopType.SCOUT};

    private SimDemo() {
    }

    public static void main(String[] args) {
        MatchState s = new MatchState(SeedConfig.get(), 2026L, 1000);
        s.buyUpgrade(Side.A, UpgradeType.FARMS);
        s.buyUpgrade(Side.B, UpgradeType.FARMS);
        s.buyTroop(Side.A, TroopType.FOOTMAN);
        s.buyTroop(Side.A, TroopType.FOOTMAN);
        s.buildTower(Side.A, 0, TowerType.ARROW_TOWER);
        s.buyTroop(Side.B, TroopType.MILITIA);
        s.buyTroop(Side.B, TroopType.MILITIA);
        s.buildTower(Side.B, 3, TowerType.FIRE_POT);

        long tick = 0;
        for (long second = 1; second <= TOTAL_SECONDS && !s.isEnded(); second++) {
            for (long i = 0; i < TICKS_PER_SECOND && !s.isEnded(); i++) {
                Simulation.step(s, TICK_MS);
                tick++;
            }
            if (second % 10 == 0) {
                int n = (int) (second / 10);
                s.buyTroop(Side.A, CYCLE[n % CYCLE.length]);
                s.buyTroop(Side.B, CYCLE[(n + 2) % CYCLE.length]);
            }
            if (second == 60) {
                s.usePower(Side.A, PowerType.RALLY);
            }
            System.out.println(line(s, second));
        }
        System.out.println(outcome(s, tick));
    }

    private static String line(MatchState s, long second) {
        return String.format("t=%3ds  castle A %4d  castle B %4d  gold A %5d  gold B %5d  troops %2d/%2d",
                second, s.castle(Side.A).hp(), s.castle(Side.B).hp(),
                s.gold(Side.A), s.gold(Side.B), s.aliveTroops(Side.A), s.aliveTroops(Side.B));
    }

    private static String outcome(MatchState s, long tick) {
        if (!s.isEnded()) {
            return "no winner after " + tick + " ticks";
        }
        String who = s.winner() == null ? "draw" : "winner " + s.winner();
        return "match over at " + s.elapsedMs() + " ms: " + who + " (" + s.endReason() + ")";
    }
}
