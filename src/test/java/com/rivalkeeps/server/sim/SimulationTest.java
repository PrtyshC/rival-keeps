package com.rivalkeeps.server.sim;

import com.rivalkeeps.server.db.SeedConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.StatusEffectType;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/**
 * Tick-by-tick checks of the battle rules. Every expected number is worked out from spec section 3.
 * Each test builds a small, fixed scene, so a failure points at one rule.
 */
class SimulationTest {

    private static final long TICK = 50;

    private static MatchState match() {
        return new MatchState(SeedConfig.get(), 1, 10_000);
    }

    private static void ticks(MatchState s, int n) {
        for (int i = 0; i < n; i++) {
            Simulation.step(s, TICK);
        }
    }

    @Test
    void footmanDiesToArcherTowerInExpectedTicks() {
        MatchState s = match();
        assertEquals(ActionResult.OK, s.buildTower(Side.B, 3, TowerType.ARROW_TOWER)); // x = 550
        Troop footman = s.placeTroop(Side.A, TroopType.FOOTMAN, 380, false);

        int tick = 0;
        while (!footman.isDead() && tick < 1000) {
            Simulation.step(s, TICK);
            tick++;
        }
        // The tower fires on tick 1 and then every 20 ticks (1000 ms). A footman has 200 HP and the
        // tower does 12, so 17 shots kill it. Shot 17 lands on tick 1 + 16 * 20 = 321.
        assertEquals(321, tick);
    }

    @Test
    void wallBlocksGroundTroop() {
        MatchState s = match();
        assertEquals(ActionResult.OK, s.buildTower(Side.B, 3, TowerType.WALL)); // x = 550
        Troop footman = s.placeTroop(Side.A, TroopType.FOOTMAN, 300, false);

        for (int i = 0; i < 600; i++) {
            Simulation.step(s, TICK);
            assertTrue(footman.x() < 550, "footman got past the wall at tick " + (i + 1));
        }
        assertTrue(footman.x() >= 524, "footman should stop at the wall's range, was " + footman.x());
        assertFalse(footman.isDead());
    }

    @Test
    void sapperWalksPastMilitiaAndExplodesOnTower() {
        MatchState s = match();
        assertEquals(ActionResult.OK, s.buildTower(Side.B, 3, TowerType.ARROW_TOWER)); // x = 550
        Troop militia = s.placeTroop(Side.B, TroopType.MILITIA, 480, false);
        Troop sapper = s.placeTroop(Side.A, TroopType.SAPPER, 300, false);
        Tower tower = s.towers().get(0);

        double lastX = sapper.x();
        for (int i = 0; i < 2000 && !sapper.isDead(); i++) {
            lastX = sapper.x();
            Simulation.step(s, TICK);
        }
        assertTrue(sapper.isDead(), "sapper should explode");
        assertTrue(lastX > 480, "sapper should have walked past the militia, died at " + lastX);
        assertTrue(tower.isDead(), "the explosion should destroy the tower");
        assertFalse(militia.isDead(), "the sapper does not hit troops");
    }

    @Test
    void griffinFliesOverWall() {
        MatchState s = match();
        assertEquals(ActionResult.OK, s.buildTower(Side.B, 3, TowerType.WALL)); // x = 550
        Troop griffin = s.placeTroop(Side.A, TroopType.GRIFFIN, 300, false);

        ticks(s, 300);
        assertFalse(griffin.isDead());
        assertTrue(griffin.x() > 550, "griffin should be past the wall, was " + griffin.x());
    }

    @Test
    void ballistaCannotHitGriffinButArcherTowerCan() {
        MatchState ballistaMatch = match();
        assertEquals(ActionResult.OK, ballistaMatch.buildTower(Side.B, 2, TowerType.BALLISTA)); // x = 650
        Troop griffinB = ballistaMatch.placeTroop(Side.A, TroopType.GRIFFIN, 600, false);
        ticks(ballistaMatch, 40);
        assertEquals(120, griffinB.hp(), "ballista is ground-only and must not hit a griffin");

        MatchState archerMatch = match();
        assertEquals(ActionResult.OK, archerMatch.buildTower(Side.B, 2, TowerType.ARROW_TOWER)); // x = 650
        Troop griffinA = archerMatch.placeTroop(Side.A, TroopType.GRIFFIN, 600, false);
        Simulation.step(archerMatch, TICK);
        assertEquals(108, griffinA.hp(), "archer tower hits air and does 12 damage");
    }

    @Test
    void bolasTowerAppliesSlow() {
        MatchState s = match();
        assertEquals(ActionResult.OK, s.buildTower(Side.B, 3, TowerType.BOLAS)); // x = 550, range 150
        Troop scout = s.placeTroop(Side.A, TroopType.SCOUT, 420, false);
        Simulation.step(s, TICK);
        assertTrue(scout.hasEffect(StatusEffectType.SLOW));
    }

    @Test
    void bolasStunsAGriffinForOneSecondAndStopsIt() {
        MatchState s = match();
        assertEquals(ActionResult.OK, s.buildTower(Side.B, 3, TowerType.BOLAS)); // x = 550, range 150
        Troop griffin = s.placeTroop(Side.A, TroopType.GRIFFIN, 420, false);
        Simulation.step(s, TICK);
        assertTrue(griffin.hasEffect(StatusEffectType.STUN));
        assertFalse(griffin.hasEffect(StatusEffectType.SLOW), "a flyer is stunned, not slowed");
        double x = griffin.x();
        ticks(s, 10);
        assertEquals(x, griffin.x(), 1e-9, "a stunned troop does not walk");
    }

    @Test
    void stunEndsAfterOneSecondAndImmunityStopsAChain() {
        MatchState s = match();
        Troop griffin = s.placeTroop(Side.A, TroopType.GRIFFIN, 100, false);
        griffin.applyEffect(StatusEffectType.STUN, Side.B, 1000);
        ticks(s, 20); // 1000 ms: the stun ends on this tick
        assertFalse(griffin.hasEffect(StatusEffectType.STUN));
        griffin.applyEffect(StatusEffectType.STUN, Side.B, 1000);
        assertFalse(griffin.hasEffect(StatusEffectType.STUN), "immune right after a stun");
        ticks(s, 80); // 4000 ms of immunity
        griffin.applyEffect(StatusEffectType.STUN, Side.B, 1000);
        assertTrue(griffin.hasEffect(StatusEffectType.STUN), "immunity has worn off");
    }

    @Test
    void slowHalvesSpeedForThreeSecondsThenEnds() {
        MatchState s = match();
        Troop scout = s.placeTroop(Side.A, TroopType.SCOUT, 100, false);
        scout.applyEffect(StatusEffectType.SLOW, Side.B, 3000);

        double start = scout.x();
        Simulation.step(s, TICK);
        assertEquals(2.375, scout.x() - start, 1e-9, "scout speed 95 at 50% = 2.375 per tick");

        ticks(s, 58); // ticks 2 to 59: still slowed
        assertTrue(scout.hasEffect(StatusEffectType.SLOW));

        double beforeTick60 = scout.x();
        Simulation.step(s, TICK); // tick 60: 3000 ms have passed, so the slow ends first
        assertFalse(scout.hasEffect(StatusEffectType.SLOW));
        assertEquals(4.75, scout.x() - beforeTick60, 1e-9, "full speed after the slow ends");
    }

    @Test
    void scoutReachesCastleBeforeFootman() {
        MatchState s = match();
        Troop scout = s.placeTroop(Side.A, TroopType.SCOUT, 100, false);
        Troop footman = s.placeTroop(Side.A, TroopType.FOOTMAN, 100, false);

        int scoutTicks = 0;
        int footmanTicks = 0;
        for (int tick = 1; tick <= 1000 && (scoutTicks == 0 || footmanTicks == 0); tick++) {
            Simulation.step(s, TICK);
            if (scoutTicks == 0 && scout.x() >= 900) {
                scoutTicks = tick;
            }
            if (footmanTicks == 0 && footman.x() >= 900) {
                footmanTicks = tick;
            }
        }
        assertTrue(scoutTicks > 0 && footmanTicks > 0);
        assertTrue(scoutTicks < footmanTicks, "scout " + scoutTicks + " vs footman " + footmanTicks);
    }

    @Test
    void knightChargeKillsMilitiaInOneHit() {
        MatchState s = match();
        Troop knight = s.placeTroop(Side.A, TroopType.KNIGHT, 900, false);
        Troop militia = s.placeTroop(Side.B, TroopType.MILITIA, 920, false);
        Simulation.step(s, TICK);
        assertTrue(militia.isDead(), "charge doubles 30 to 60, and militia has 60 HP");
        assertEquals(360, knight.hp());
    }

    @Test
    void ballistaDoublesDamageAgainstKnight() {
        MatchState s = match();
        assertEquals(ActionResult.OK, s.buildTower(Side.B, 3, TowerType.BALLISTA)); // x = 550
        Troop knight = s.placeTroop(Side.A, TroopType.KNIGHT, 400, false);
        Simulation.step(s, TICK);
        assertEquals(260, knight.hp(), "ballista 50 doubled vs armored is 100");
    }

    @Test
    void firePotSplashHitsNeighboursWithinRadius() {
        MatchState s = match();
        assertEquals(ActionResult.OK, s.buildTower(Side.B, 3, TowerType.FIRE_POT)); // x = 550, range 130
        Troop near = s.placeTroop(Side.A, TroopType.MILITIA, 420, false);
        Troop target = s.placeTroop(Side.A, TroopType.MILITIA, 440, false);
        Simulation.step(s, TICK);
        // The target is the troop nearest B's castle (x 440). The splash reaches x 420 (20 away, within 45).
        assertEquals(38, target.hp());
        assertEquals(38, near.hp());
    }

    @Test
    void troopsHitTroopsBeforeBuildings() {
        MatchState s = match();
        assertEquals(ActionResult.OK, s.buildTower(Side.B, 0, TowerType.ARROW_TOWER)); // x = 850
        Tower tower = s.towers().get(0);
        Troop militia = s.placeTroop(Side.B, TroopType.MILITIA, 880, false);
        s.placeTroop(Side.A, TroopType.FOOTMAN, 860, false);
        Simulation.step(s, TICK);
        assertEquals(44, militia.hp(), "footman hits the troop first: 60 - 16");
        assertEquals(450, tower.hp(), "the tower in range is not the footman's first choice");
    }

    @Test
    void ramIsBlockedByEnemyTroopItCannotHit() {
        MatchState s = match();
        Troop ram = s.placeTroop(Side.A, TroopType.RAM, 900, false);
        Troop militia = s.placeTroop(Side.B, TroopType.MILITIA, 920, false);
        ticks(s, 10);
        assertEquals(900, ram.x(), 1e-9, "ram must not move while an enemy troop is in range");
        assertEquals(60, militia.hp(), "the ram never hits troops");
    }

    @Test
    void barracksSpawnsEveryTwelveSecondsUpToCap() {
        MatchState s = match();
        assertEquals(ActionResult.OK, s.buildTower(Side.B, 3, TowerType.BARRACKS)); // x = 550
        ticks(s, 239);
        assertEquals(0, s.aliveFromBarracks(Side.B));
        ticks(s, 1); // tick 240 = 12 s
        assertEquals(1, s.aliveFromBarracks(Side.B));
        ticks(s, 720); // ticks 241 to 960: spawns at 480, 720, 960
        assertEquals(3, s.aliveFromBarracks(Side.B));
        ticks(s, 240); // tick 1200: a fourth militia is refused by the cap of 3
        assertEquals(3, s.aliveFromBarracks(Side.B));
    }

    @Test
    void spawnQueueLeavesOneTroopAtATime() {
        MatchState s = match();
        s.buyTroop(Side.A, TroopType.FOOTMAN);
        s.buyTroop(Side.A, TroopType.FOOTMAN);
        Simulation.step(s, TICK);
        assertEquals(1, s.queueSize(Side.A), "first footman leaves on tick 1");
        ticks(s, 15); // tick 16: gap of 800 ms is not over yet
        assertEquals(1, s.queueSize(Side.A));
        Simulation.step(s, TICK); // tick 17: gap over
        assertEquals(0, s.queueSize(Side.A));
    }
}
