package com.rivalkeeps.client.tutorial;

import java.awt.Rectangle;
import java.util.List;

import com.rivalkeeps.client.ClientMain;
import com.rivalkeeps.client.render.BuildingPainter;
import com.rivalkeeps.client.render.Camera;
import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.client.screens.ShopBar;
import com.rivalkeeps.client.tutorial.TutorialStep.Spot;
import com.rivalkeeps.shared.Arena;
import com.rivalkeeps.shared.Side;

/**
 * Where each named spotlight sits on the 1280 x 720 screen. It reads the same layout and shop geometry the
 * painters use, so the light lands on the real thing even if a rectangle moves. Pure geometry; any thread.
 */
final class TutorialSpots {

    private static final Camera CAMERA = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);
    private static final int CLOCK_HALF = 125;

    private TutorialSpots() {
    }

    /** The lit rectangles for a spot, cut to the window so a castle at the edge does not leave it. */
    static List<Rectangle> of(Spot spot) {
        return of(spot, -1);
    }

    /** openTab is the shop tab now open (0 to 3), or -1 if unknown; a TAB_ spot lights its cards once open. */
    static List<Rectangle> of(Spot spot, int openTab) {
        Rectangle window = new Rectangle(0, 0, ClientMain.WIDTH, ClientMain.HEIGHT);
        return raw(spot, openTab).stream().map(window::intersection).toList();
    }

    private static List<Rectangle> raw(Spot spot, int open) {
        return switch (spot) {
            case NONE -> List.of();
            case CASTLES -> List.of(castle(Side.A), castle(Side.B));
            case CASTLES_HUD -> List.of(castle(Side.A), castle(Side.B),
                    new Rectangle(0, 0, ScreenLayout.HUD.width, ScreenLayout.HUD.height + 2));
            case HUD -> List.of(new Rectangle(0, 0, ScreenLayout.HUD.width, ScreenLayout.HUD.height + 2));
            case CLOCK -> List.of(new Rectangle(ScreenLayout.HUD.width / 2 - CLOCK_HALF, 0, 2 * CLOCK_HALF,
                    ScreenLayout.HUD.height));
            case GOLD -> List.of(new Rectangle(ScreenLayout.SHOP.x + 14, ScreenLayout.SHOP.y + 4,
                    ScreenLayout.SHOP.width - 28, 50));
            case MINIGAME -> List.of(inset(ScreenLayout.MINIGAME));
            case SHOP -> List.of(inset(ScreenLayout.SHOP));
            case SHOP_TABS -> List.of(span(ShopBar.tabBounds(0), ShopBar.tabBounds(3), 6));
            case SHOP_ITEMS -> List.of(span(ShopBar.itemBounds(0), ShopBar.itemBounds(7), 6));
            case MY_SLOTS -> List.of(slots());
            case TAB_TROOPS -> List.of(tabOrCards(0, open));
            case TAB_TOWERS -> List.of(tabOrCards(1, open));
            case TAB_TOWERS_SLOTS -> List.of(tabOrCards(1, open), slots());
            case TAB_UPGRADES -> List.of(tabOrCards(2, open));
            case TAB_POWERS -> List.of(tabOrCards(3, open));
            case MY_HALF -> List.of(new Rectangle(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.y,
                    (int) CAMERA.screenX(Arena.MIDLINE), ScreenLayout.BATTLE.height));
        };
    }

    private static Rectangle castle(Side side) {
        int cx = (int) BuildingPainter.castleCenterX(CAMERA, side);
        return new Rectangle(cx - 75, BuildingPainter.GROUND_Y - 150, 150, 190);
    }

    /** The four empty slots on the player's half, with room for a building standing in each. */
    private static Rectangle slots() {
        int left = (int) CAMERA.screenX(Arena.slotX(Side.A, 0)) - BuildingPainter.BUILDING_W / 2 - 8;
        int right = (int) CAMERA.screenX(Arena.slotX(Side.A, Arena.slotCount() - 1))
                + BuildingPainter.BUILDING_W / 2 + 8;
        int top = BuildingPainter.GROUND_Y - BuildingPainter.BUILDING_H + 20;
        return new Rectangle(left, top, right - left, BuildingPainter.GROUND_Y + 28 - top);
    }

    /** The tab button until that tab is open, then its row of cards, so a beginner never hunts. */
    private static Rectangle tabOrCards(int tab, int open) {
        if (open == tab) {
            return span(ShopBar.itemBounds(0), ShopBar.itemBounds(7), 6);
        }
        return span(ShopBar.tabBounds(tab), ShopBar.tabBounds(tab), 4);
    }

    private static Rectangle inset(Rectangle r) {
        return new Rectangle(r.x + 4, r.y + 6, r.width - 8, r.height - 12);
    }

    /** The box around two shop rectangles and everything between them. */
    private static Rectangle span(Rectangle first, Rectangle last, int pad) {
        Rectangle all = first.union(last);
        all.grow(pad, pad);
        return all;
    }
}
