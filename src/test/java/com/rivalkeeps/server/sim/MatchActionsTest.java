package com.rivalkeeps.server.sim;

import com.rivalkeeps.server.db.SeedConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.GameConfig;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/** Each player action: its checks, its effect, and what happens when it is refused. */
class MatchActionsTest {

    private static final long TICK = 50;

    private static MatchState match(long gold) {
        return new MatchState(SeedConfig.get(), 1, gold);
    }

    private static void ticks(MatchState s, int n) {
        for (int i = 0; i < n; i++) {
            Simulation.step(s, TICK);
        }
    }

    @Test
    void buyingWithTooLittleGoldChangesNothing() {
        MatchState s = match(50);
        assertEquals(ActionResult.NOT_ENOUGH_GOLD, s.buyTroop(Side.A, TroopType.FOOTMAN));
        assertEquals(50, s.gold(Side.A));
        assertEquals(0, s.queueSize(Side.A));
    }

    @Test
    void buildingInATakenSlotIsRefusedAndKeepsGold() {
        MatchState s = match(10_000);
        assertEquals(ActionResult.OK, s.buildTower(Side.A, 0, TowerType.ARROW_TOWER));
        long goldAfterFirst = s.gold(Side.A);
        assertEquals(ActionResult.SLOT_TAKEN, s.buildTower(Side.A, 0, TowerType.BALLISTA));
        assertEquals(goldAfterFirst, s.gold(Side.A));
        assertEquals(ActionResult.INVALID_SLOT, s.buildTower(Side.A, 4, TowerType.ARROW_TOWER));
    }

    @Test
    void sellingRefundsHalfTheCost() {
        MatchState s = match(10_000);
        s.buildTower(Side.A, 0, TowerType.ARROW_TOWER); // costs 150
        assertEquals(9850, s.gold(Side.A));
        assertEquals(ActionResult.OK, s.sellTower(Side.A, 0));
        assertEquals(9925, s.gold(Side.A));
        assertEquals(ActionResult.NO_TOWER, s.sellTower(Side.A, 0));
    }

    @Test
    void queueHoldsTenTroopsThenRefuses() {
        MatchState s = match(100_000);
        for (int i = 0; i < 10; i++) {
            assertEquals(ActionResult.OK, s.buyTroop(Side.A, TroopType.FOOTMAN));
        }
        assertEquals(ActionResult.QUEUE_FULL, s.buyTroop(Side.A, TroopType.FOOTMAN));
    }

    @Test
    void masonryRaisesExistingTowerHpAndHealsTheAddedPart() {
        MatchState s = match(10_000);
        s.buildTower(Side.A, 0, TowerType.ARROW_TOWER); // 450 HP
        assertEquals(ActionResult.OK, s.buyUpgrade(Side.A, UpgradeType.MASONRY));
        Tower tower = s.towers().get(0);
        assertEquals(540, tower.maxHp()); // 450 * 1.2
        assertEquals(540, tower.hp());
    }

    @Test
    void castleWallsRaiseCastleMaxHpAndHealIt() {
        MatchState s = match(10_000);
        assertEquals(ActionResult.OK, s.buyUpgrade(Side.A, UpgradeType.CASTLE_WALLS));
        assertEquals(3500, s.castle(Side.A).maxHp());
        assertEquals(3500, s.castle(Side.A).hp());
    }

    @Test
    void armoryAppliesToNewTroopsOnly() {
        MatchState s = match(10_000);
        s.buyUpgrade(Side.A, UpgradeType.ARMORY);
        Troop footman = s.placeTroop(Side.A, TroopType.FOOTMAN, 50, false);
        assertEquals(230, footman.maxHp()); // 200 * 1.15
    }

    @Test
    void upgradeStopsAtMaxLevel() {
        MatchState s = match(10_000);
        assertEquals(ActionResult.OK, s.buyUpgrade(Side.A, UpgradeType.FLETCHING)); // 300
        assertEquals(ActionResult.OK, s.buyUpgrade(Side.A, UpgradeType.FLETCHING)); // 700
        assertEquals(ActionResult.MAX_LEVEL, s.buyUpgrade(Side.A, UpgradeType.FLETCHING));
        assertEquals(2, s.upgradeLevel(Side.A, UpgradeType.FLETCHING));
    }

    @Test
    void volleyHitsOnlyEnemyTroopsOnItsOwnHalf() {
        MatchState s = match(10_000);
        Troop onAHalf = s.placeTroop(Side.B, TroopType.MILITIA, 300, false);
        Troop onBHalf = s.placeTroop(Side.B, TroopType.MILITIA, 700, false);
        assertEquals(ActionResult.OK, s.usePower(Side.A, PowerType.VOLLEY));
        assertTrue(onAHalf.isDead(), "70 damage kills a 60 HP militia on A's half");
        assertEquals(60, onBHalf.hp());
    }

    @Test
    void repairHealsOwnBuildingsByFortyPercent() {
        MatchState s = match(10_000);
        s.buildTower(Side.A, 0, TowerType.ARROW_TOWER);
        Tower tower = s.towers().get(0);
        tower.damage(200); // 450 -> 250
        assertEquals(ActionResult.OK, s.usePower(Side.A, PowerType.REPAIR));
        assertEquals(430, tower.hp()); // 250 + 40% of 450
    }

    @Test
    void rallyBoostsOwnTroopsDamageAndSpeed() {
        MatchState s = match(10_000);
        assertEquals(ActionResult.OK, s.usePower(Side.A, PowerType.RALLY));
        assertEquals(1.3, Modifiers.damageFactor(s, Side.A), 1e-9);
        Troop troop = s.placeTroop(Side.A, TroopType.FOOTMAN, 100, false);
        assertEquals(1.3, Modifiers.speedFactor(s, troop), 1e-9);
    }

    @Test
    void tarSlowsEnemiesOnlyOnTheTarUsersHalf() {
        MatchState s = match(10_000);
        assertEquals(ActionResult.OK, s.usePower(Side.B, PowerType.TAR));
        Troop onBHalf = s.placeTroop(Side.A, TroopType.FOOTMAN, 700, false);
        Troop onAHalf = s.placeTroop(Side.A, TroopType.FOOTMAN, 300, false);
        assertEquals(0.5, Modifiers.speedFactor(s, onBHalf), 1e-9);
        assertEquals(1.0, Modifiers.speedFactor(s, onAHalf), 1e-9);
    }

    @Test
    void powerCannotBeUsedAgainWhileOnCooldown() {
        MatchState s = match(10_000);
        assertEquals(ActionResult.OK, s.usePower(Side.A, PowerType.RALLY));
        assertEquals(ActionResult.ON_COOLDOWN, s.usePower(Side.A, PowerType.RALLY));
    }

    @Test
    void meteorLandsAfterFiveSecondsAndEndsTheMatch() {
        MatchState s = match(20_000);
        assertEquals(ActionResult.OK, s.usePower(Side.A, PowerType.METEOR));
        ticks(s, 99);
        assertFalse(s.isEnded());
        ticks(s, 1); // 100 ticks = 5 s
        assertTrue(s.isEnded());
        assertEquals(Side.A, s.winner());
        assertEquals(EndReason.METEOR, s.endReason());
        assertTrue(s.castle(Side.B).isDead());
    }

    @Test
    void buyerLosesIfOwnCastleFallsDuringTheFall() {
        MatchState s = match(20_000);
        s.usePower(Side.A, PowerType.METEOR);
        ticks(s, 10);
        s.castle(Side.A).damage(Integer.MAX_VALUE);
        Simulation.step(s, TICK);
        assertTrue(s.isEnded());
        assertEquals(Side.B, s.winner());
        assertEquals(EndReason.CASTLE, s.endReason());
        assertFalse(s.meteorInFlight(), "the meteor fizzles");
    }

    @Test
    void meteorWinsWhenBothCastlesFallOnTheLandingTick() {
        MatchState s = match(20_000);
        s.usePower(Side.A, PowerType.METEOR);
        ticks(s, 99);
        s.castle(Side.A).damage(Integer.MAX_VALUE);
        s.castle(Side.B).damage(Integer.MAX_VALUE);
        Simulation.step(s, TICK);
        assertEquals(Side.A, s.winner());
        assertEquals(EndReason.METEOR, s.endReason());
    }

    @Test
    void meteorIsOncePerMatch() {
        MatchState s = match(30_000);
        assertEquals(ActionResult.OK, s.usePower(Side.A, PowerType.METEOR));
        assertEquals(ActionResult.ALREADY_USED, s.usePower(Side.A, PowerType.METEOR));
    }
}
