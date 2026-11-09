package com.rivalkeeps.server.sim;

import com.rivalkeeps.server.db.SeedConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.DropEntry;
import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/** Income, overtime, the minigame formulas, drops, and seeded replay. */
class EconomyTest {

    private static final GameConfig CONFIG = SeedConfig.get();

    @Test
    void sequenceGoldFollowsPlanExamples() {
        assertEquals(15, Economy.sequenceGold(CONFIG, 3, 0));   // streak 0: 5 x 3 x 1.0
        assertEquals(120, Economy.sequenceGold(CONFIG, 8, 10)); // streak 10: 5 x 8 x 3.0
    }

    @Test
    void sequenceLengthGrowsEveryTwoWinsAndCapsAtEight() {
        assertEquals(3, Economy.sequenceLength(CONFIG, 0));
        assertEquals(3, Economy.sequenceLength(CONFIG, 1));
        assertEquals(4, Economy.sequenceLength(CONFIG, 2));
        assertEquals(8, Economy.sequenceLength(CONFIG, 10));
        assertEquals(8, Economy.sequenceLength(CONFIG, 100));
    }

    /**
     * Farms at level 1 pay 4 per second. The second that ends at 6:00 is paid by a tick that starts before 6:00,
     * so it is normal income. Every second after that pays 8.
     */
    @Test
    void overtimeDoublesIncomeAtSixMinutes() {
        MatchState s = new MatchState(CONFIG, 1, 10_000);
        assertEquals(ActionResult.OK, s.buyUpgrade(Side.A, UpgradeType.FARMS)); // 300
        long before = s.gold(Side.A);

        for (int i = 0; i < 7200; i++) { // 0 to 360 s
            Simulation.step(s, 50);
        }
        assertEquals(before + 360 * 4, s.gold(Side.A));

        long atSix = s.gold(Side.A);
        for (int i = 0; i < 1200; i++) { // 360 to 420 s
            Simulation.step(s, 50);
        }
        assertEquals(atSix + 60 * 8, s.gold(Side.A));
    }

    @Test
    void sameSeedAndSameActionsGiveTheSameMatch() {
        assertEquals(runScript(2026L), runScript(2026L));
    }

    @Test
    void dropRollsReplayFromTheSameSeed() {
        List<DropEntry> first = rolls(new SplittableRandom(7));
        List<DropEntry> second = rolls(new SplittableRandom(7));
        assertEquals(first, second);
    }

    private static List<DropEntry> rolls(SplittableRandom rng) {
        List<DropEntry> out = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            out.add(RandomDrops.roll(CONFIG, rng));
        }
        return out;
    }

    /** A fixed fight with kills, so the seeded kill rewards actually run. Returns a summary of the result. */
    private static String runScript(long seed) {
        MatchState s = new MatchState(CONFIG, seed, 10_000);
        s.buildTower(Side.A, 0, TowerType.ARROW_TOWER);
        s.buildTower(Side.B, 3, TowerType.FIRE_POT);
        for (int i = 0; i < 3; i++) {
            s.buyTroop(Side.A, TroopType.FOOTMAN);
            s.buyTroop(Side.B, TroopType.MILITIA);
        }
        for (int i = 0; i < 2000; i++) {
            Simulation.step(s, 50);
        }
        assertTrue(s.elapsedMs() == 100_000);
        return s.gold(Side.A) + "," + s.gold(Side.B) + "," + s.castle(Side.A).hp() + ","
                + s.castle(Side.B).hp() + "," + s.aliveTroops(Side.A) + "," + s.aliveTroops(Side.B);
    }
}
