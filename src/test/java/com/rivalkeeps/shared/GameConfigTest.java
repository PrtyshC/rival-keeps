package com.rivalkeeps.shared;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Checks that the temporary defaults cover every unit, building, upgrade and power from section 3. */
class GameConfigTest {

    @Test
    void defaultsCoverEveryType() {
        GameConfig c = GameConfig.defaults();
        assertEquals(TroopType.values().length, c.troops().size());
        assertEquals(TowerType.values().length, c.towers().size());
        assertEquals(UpgradeType.values().length, c.upgrades().size());
        assertEquals(PowerType.values().length, c.powers().size());
    }

    @Test
    void spotCheckNumbersMatchSection3() {
        GameConfig c = GameConfig.defaults();
        assertEquals(400, c.troops().get(TroopType.SAPPER).cost());
        assertEquals(10000, c.powers().get(PowerType.METEOR).cost());
        assertEquals(3000, c.setting("castle_hp"));
        assertEquals(3, c.upgrades().get(UpgradeType.FARMS).maxLevel());
        assertEquals(3, c.upgrades().get(UpgradeType.FARMS).costs().size());
    }

    @Test
    void missingSettingFailsLoudly() {
        assertThrows(IllegalArgumentException.class, () -> GameConfig.defaults().setting("no_such_key"));
    }
}
