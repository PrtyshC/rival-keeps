package com.rivalkeeps.client.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;

/** Clicks and keys in the shop turn into the right protocol messages, and only when affordable. */
class ShopBarTest {

    private static final int TAB_TROOPS = 0;
    private static final int TAB_TOWERS = 1;
    private static final int TAB_POWERS = 3;

    private static Snapshot withGold(long gold, Map<PowerType, Long> cooldowns) {
        return new Snapshot(0, 0, false, gold, 0, 3000, 3000, 3000, 3000, List.of(), cooldowns,
                Map.of(), Map.of(), 0, 0, Map.of(), 0L);
    }

    private static Snapshot withGold(long gold) {
        return withGold(gold, Map.of());
    }

    /** Centre of a tab button, in screen pixels. */
    private static int[] tabCentre(int tab) {
        java.awt.Rectangle r = ShopBar.tabBounds(tab);
        return new int[] {(int) r.getCenterX(), (int) r.getCenterY()};
    }

    /** Centre of the nth item button in the current tab. */
    private static int[] itemCentre(int index) {
        java.awt.Rectangle r = ShopBar.itemBounds(index);
        return new int[] {(int) r.getCenterX(), (int) r.getCenterY()};
    }

    private static ShopBar.Click clickTab(ShopBar shop, int tab) {
        int[] at = tabCentre(tab);
        return shop.click(at[0], at[1]);
    }

    private static ShopBar.Click clickItem(ShopBar shop, int index) {
        int[] at = itemCentre(index);
        return shop.click(at[0], at[1]);
    }

    @Test
    void clickingAffordableTroopBuysIt() {
        ShopBar shop = new ShopBar();
        shop.update(withGold(100), Side.A);
        Message message = clickItem(shop, 0).message();
        assertEquals(MessageType.BUY_TROOP, message.type());
        assertEquals(TroopType.MILITIA.name(), message.fields().get(0));
    }

    @Test
    void clickingUnaffordableTroopSendsNothing() {
        ShopBar shop = new ShopBar();
        shop.update(withGold(10), Side.A);
        assertNull(clickItem(shop, 0).message());
    }

    @Test
    void clickingATowerSelectsItAndClickingAgainCancels() {
        ShopBar shop = new ShopBar();
        shop.update(withGold(1000), Side.A);
        clickTab(shop, TAB_TOWERS);
        assertNull(clickItem(shop, 0).message());
        assertEquals(TowerType.ARROW_TOWER, shop.selectedTower());
        clickItem(shop, 0);
        assertNull(shop.selectedTower());
    }

    @Test
    void keyOneBuysTheFirstTroopAndOutOfRangeKeysDoNothing() {
        ShopBar shop = new ShopBar();
        shop.update(withGold(100), Side.A);
        assertEquals(TroopType.MILITIA.name(), shop.troopHotkey(1).fields().get(0));
        assertNull(shop.troopHotkey(9));
        assertNull(shop.troopHotkey(0));
    }

    @Test
    void powerKeysUseTheMatchingPowerWhenReady() {
        ShopBar shop = new ShopBar();
        shop.update(withGold(300), Side.A);
        Message message = shop.powerHotkey('z');
        assertEquals(MessageType.USE_POWER, message.type());
        assertEquals(PowerType.RALLY.name(), message.fields().get(0));
        assertNull(shop.powerHotkey('q'));
    }

    @Test
    void aPowerOnCooldownIsNotSentAgain() {
        ShopBar shop = new ShopBar();
        shop.update(withGold(300, Map.of(PowerType.RALLY, 5000L)), Side.A);
        assertNull(shop.powerHotkey('z'));
    }

    @Test
    void meteorAsksForConfirmationBeforeItIsSent() {
        ShopBar shop = new ShopBar();
        shop.update(withGold(20_000), Side.A);
        clickTab(shop, TAB_POWERS);
        ShopBar.Click click = clickItem(shop, 5);
        assertTrue(click.confirm());
        assertEquals(PowerType.METEOR.name(), click.message().fields().get(0));
    }

    @Test
    void shopTabsSwitchWhatTheRowShows() {
        ShopBar shop = new ShopBar();
        shop.update(withGold(20_000), Side.A);
        clickTab(shop, TAB_POWERS);
        assertFalse(clickItem(shop, 0).confirm());
        clickTab(shop, TAB_TROOPS);
        assertEquals(MessageType.BUY_TROOP, clickItem(shop, 0).message().type());
    }

    @Test
    void buildAndSellMessagesNameTheSlot() {
        Message build = ShopBar.buildMessage(2, TowerType.BALLISTA);
        assertEquals(MessageType.BUILD_TOWER, build.type());
        assertEquals("2", build.fields().get(0));
        assertEquals("BALLISTA", build.fields().get(1));
        Message sell = ShopBar.sellMessage(3);
        assertEquals(MessageType.SELL_TOWER, sell.type());
        assertEquals("3", sell.fields().get(0));
    }
}
