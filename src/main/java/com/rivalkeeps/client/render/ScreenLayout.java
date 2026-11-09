package com.rivalkeeps.client.render;

import java.awt.Rectangle;

import com.rivalkeeps.client.ClientMain;

/**
 * Where each part of the 1280 x 720 window sits (plan 3.3). The HUD is the top strip, the battle view
 * takes about 65% of the height, and the minigame and shop share the bottom. Only the painters read this.
 */
public final class ScreenLayout {

    public static final Rectangle HUD = new Rectangle(0, 0, ClientMain.WIDTH, 80);
    public static final Rectangle BATTLE = new Rectangle(0, 80, ClientMain.WIDTH, 390);
    public static final Rectangle MINIGAME = new Rectangle(0, 470, 640, 250);
    public static final Rectangle SHOP = new Rectangle(640, 470, 640, 250);

    /** Screen y of the lane (the ground line that troops walk on). */
    public static final int LANE_Y = BATTLE.y + BATTLE.height / 2 + 40;

    private ScreenLayout() {
    }
}
