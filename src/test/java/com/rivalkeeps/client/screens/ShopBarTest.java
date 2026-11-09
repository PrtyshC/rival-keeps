package com.rivalkeeps.client.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/** Clicks and keys in the shop turn into the right protocol messages, and only when affordable. */
class ShopBarTest {

    /** Centre of the first troop button (the Militia), in screen pixels. */
    private static final int MILITIA_X = ScreenLayout.SHOP.x + 16 + 30;
    private static final int MILITIA_Y = ScreenLayout.SHOP.y + 50 + 20;
    /** Centre of the first tower button (the Archer Tower). */
    private static final int ARCHER_TOWER_X = ScreenLayout.SHOP.x + 16 + 30;
    private static final int ARCHER_TOWER_Y = ScreenLayout.SHOP.y + 120 + 20;

    @Test
    void clickingAffordableTroopBuysIt() {
        Message message = new ShopBar().click(MILITIA_X, MILITIA_Y, 100);
        assertEquals(MessageType.BUY_TROOP, message.type());
        assertEquals(TroopType.MILITIA.name(), message.fields().get(0));
    }

    @Test
    void clickingUnaffordableTroopSendsNothing() {
        assertNull(new ShopBar().click(MILITIA_X, MILITIA_Y, 10));
    }

    @Test
    void clickingATowerSelectsItAndClickingAgainCancels() {
        ShopBar shop = new ShopBar();
        assertNull(shop.click(ARCHER_TOWER_X, ARCHER_TOWER_Y, 1000));
        assertEquals(TowerType.ARROW_TOWER, shop.selectedTower());
        assertNull(shop.click(ARCHER_TOWER_X, ARCHER_TOWER_Y, 1000));
        assertNull(shop.selectedTower());
    }

    @Test
    void keyOneBuysTheFirstTroopAndOutOfRangeKeysDoNothing() {
        ShopBar shop = new ShopBar();
        assertEquals(TroopType.MILITIA.name(), shop.troopHotkey(1, 100).fields().get(0));
        assertNull(shop.troopHotkey(9, 100));
        assertNull(shop.troopHotkey(0, 100));
    }

    @Test
    void buildMessageNamesTheSlotAndTower() {
        Message message = ShopBar.buildMessage(2, TowerType.BALLISTA);
        assertEquals(MessageType.BUILD_TOWER, message.type());
        assertEquals("2", message.fields().get(0));
        assertEquals("BALLISTA", message.fields().get(1));
    }
}
