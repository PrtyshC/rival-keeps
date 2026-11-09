package com.rivalkeeps.shared;

import com.rivalkeeps.server.db.SeedConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * Checks the defaults against section 3, and checks that the record rules reject inconsistent
 * balance data. These tests guard against the sentinel-zero bugs: a special case must be stated
 * with its own field, never inferred from a 0.
 */
class GameConfigTest {

    private static final GameConfig C = SeedConfig.get();

    @Test
    void defaultsCoverEveryType() {
        assertEquals(TroopType.values().length, C.troops().size());
        assertEquals(TowerType.values().length, C.towers().size());
        assertEquals(UpgradeType.values().length, C.upgrades().size());
        assertEquals(PowerType.values().length, C.powers().size());
    }

    @Test
    void spotCheckNumbersMatchSection3() {
        assertEquals(400, C.troops().get(TroopType.SAPPER).cost());
        assertEquals(10000, C.powers().get(PowerType.METEOR).cost());
        assertEquals(3000, C.setting("castle_hp"));
        assertEquals(3, C.upgrades().get(UpgradeType.FARMS).maxLevel());
        assertEquals(3, C.upgrades().get(UpgradeType.FARMS).costs().size());
    }

    @Test
    void missingSettingFailsLoudly() {
        assertThrows(IllegalArgumentException.class, () -> C.setting("no_such_key"));
    }

    @Test
    void onlySapperExplodesOnce() {
        for (TroopDef t : C.troops().values()) {
            if (t.id() == TroopType.SAPPER) {
                assertTrue(t.explodesOnce());
                assertEquals(0, t.attackMs());
            } else {
                assertFalse(t.explodesOnce(), t.id().name());
                assertTrue(t.attackMs() > 0, t.id().name());
            }
        }
    }

    @Test
    void attackingBuildingsHaveRangeAndFireTimeAndOthersHaveNone() {
        for (TowerDef t : C.towers().values()) {
            if (t.canAttack()) {
                assertTrue(t.rangeUnits() > 0 && t.fireMs() > 0, t.id().name());
            } else {
                assertEquals(0, t.rangeUnits(), t.id().name());
                assertEquals(0, t.fireMs(), t.id().name());
            }
        }
    }

    @Test
    void barracksSpawnsAndWallBlocksWithoutAttacking() {
        TowerDef barracks = C.towers().get(TowerType.BARRACKS);
        assertEquals(TowerEffect.SPAWN_MILITIA, barracks.effect());
        assertEquals(12000, barracks.spawnEveryMs());
        assertFalse(barracks.canAttack());

        TowerDef wall = C.towers().get(TowerType.WALL);
        assertEquals(TowerEffect.BLOCK, wall.effect());
        assertEquals(0, wall.spawnEveryMs());
        assertFalse(wall.canAttack());
    }

    @Test
    void onlyMeteorIsOncePerMatch() {
        for (PowerDef p : C.powers().values()) {
            if (p.id() == PowerType.METEOR) {
                assertTrue(p.oncePerMatch());
                assertEquals(0, p.cooldownMs());
            } else {
                assertFalse(p.oncePerMatch(), p.id().name());
                assertTrue(p.cooldownMs() > 0, p.id().name());
            }
        }
    }

    @Test
    void dropTableCoversEveryRollOnce() {
        boolean[] covered = new boolean[101];
        for (DropEntry d : C.drops()) {
            for (int r = d.rollMin(); r <= d.rollMax(); r++) {
                assertFalse(covered[r], "roll " + r + " covered twice");
                covered[r] = true;
            }
        }
        for (int r = 1; r <= 100; r++) {
            assertTrue(covered[r], "roll " + r + " not covered");
        }
    }

    @Test
    void rejectsDropTableWithGap() {
        assertThrows(IllegalArgumentException.class, () -> new GameConfig(
                C.troops(), C.towers(), C.upgrades(), C.powers(), C.settings(),
                List.of(new DropEntry(1, 50, DropKind.NOTHING, 0), new DropEntry(60, 100, DropKind.GOLD, 25))));
    }

    @Test
    void rejectsTroopWithZeroAttackIntervalUnlessItExplodes() {
        assertThrows(IllegalArgumentException.class, () ->
                new TroopDef(TroopType.MILITIA, "x", 50, 60, 8, 25, 45, 0, 400, false, MovementType.GROUND, false, ""));
    }

    @Test
    void rejectsExplodingTroopWithAttackInterval() {
        assertThrows(IllegalArgumentException.class, () ->
                new TroopDef(TroopType.SAPPER, "x", 400, 120, 450, 25, 38, 1000, 2000, false, MovementType.GROUND, true, ""));
    }

    @Test
    void rejectsAttackingBuildingWithoutRange() {
        assertThrows(IllegalArgumentException.class, () ->
                new TowerDef(TowerType.WALL, "x", 100, 1000, 0, 0, 1000, 0, TargetKind.GROUND, TowerEffect.NONE, 0, ""));
    }

    @Test
    void rejectsNonAttackingBuildingWithDamage() {
        assertThrows(IllegalArgumentException.class, () ->
                new TowerDef(TowerType.WALL, "x", 100, 1000, 5, 0, 0, 0, TargetKind.NONE, TowerEffect.BLOCK, 0, ""));
    }

    @Test
    void rejectsSpawnEffectWithoutInterval() {
        assertThrows(IllegalArgumentException.class, () ->
                new TowerDef(TowerType.BARRACKS, "x", 240, 500, 0, 0, 0, 0, TargetKind.NONE, TowerEffect.SPAWN_MILITIA, 0, ""));
    }

    @Test
    void rejectsOncePerMatchPowerWithCooldown() {
        assertThrows(IllegalArgumentException.class, () ->
                new PowerDef(PowerType.METEOR, "x", 10000, 5000, 5000, true, 0, ""));
    }

    @Test
    void rejectsRepeatablePowerWithoutCooldown() {
        assertThrows(IllegalArgumentException.class, () ->
                new PowerDef(PowerType.RALLY, "x", 200, 0, 10000, false, 0.3, ""));
    }

    @Test
    void rejectsUpgradeWithWrongCostCount() {
        assertThrows(IllegalArgumentException.class, () ->
                new UpgradeDef(UpgradeType.FARMS, "x", 3, List.of(300, 600), 0, ""));
    }
}
