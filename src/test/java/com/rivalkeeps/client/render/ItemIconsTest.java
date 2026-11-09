package com.rivalkeeps.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.DropKind;

/** Clicks land on a visible item only, and an item stops being clickable when its time runs out. */
class ItemIconsTest {

    private static final long NOW = 1_000;

    private static int centreX(Camera camera, double worldX) {
        return (int) Math.round(camera.screenX(worldX));
    }

    @Test
    void aClickOnAnItemClaimsItsId() {
        Camera camera = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);
        ItemIcons icons = new ItemIcons(camera);
        icons.spawn(42, DropKind.CHEST, 100, 10_000, NOW);
        assertEquals(42, icons.claimAt(centreX(camera, 100), ScreenLayout.LANE_Y + 60, NOW));
    }

    @Test
    void aClickAwayFromAnItemClaimsNothing() {
        Camera camera = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);
        ItemIcons icons = new ItemIcons(camera);
        icons.spawn(42, DropKind.CHEST, 100, 10_000, NOW);
        assertEquals(-1, icons.claimAt(centreX(camera, 700), ScreenLayout.LANE_Y + 60, NOW));
    }

    @Test
    void anExpiredItemCannotBeClaimed() {
        Camera camera = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);
        ItemIcons icons = new ItemIcons(camera);
        icons.spawn(42, DropKind.RELIC, 100, 10_000, NOW);
        assertEquals(-1, icons.claimAt(centreX(camera, 100), ScreenLayout.LANE_Y + 60, NOW + 10_000));
    }

    @Test
    void aGoneItemCannotBeClaimed() {
        Camera camera = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);
        ItemIcons icons = new ItemIcons(camera);
        icons.spawn(42, DropKind.CRATE, 100, 10_000, NOW);
        icons.gone(42);
        assertEquals(-1, icons.claimAt(centreX(camera, 100), ScreenLayout.LANE_Y + 60, NOW));
    }
}
