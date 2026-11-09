package com.rivalkeeps.client.render;

import java.awt.Graphics2D;

/** Draws a small health bar centered on x. Shared by the troop and building painters. */
final class HpBar {

    private static final int HEIGHT = 4;

    private HpBar() {
    }

    static void draw(Graphics2D g, double centerX, int y, int width, int hp, int maxHp) {
        int left = (int) Math.round(centerX - width / 2.0);
        double fraction = maxHp <= 0 ? 0 : Math.max(0, Math.min(1, hp / (double) maxHp));
        g.setColor(Palette.HP_BACK);
        g.fillRect(left, y, width, HEIGHT);
        g.setColor(fraction < 0.3 ? Palette.HP_LOW : Palette.HP_GOOD);
        g.fillRect(left, y, (int) Math.round(width * fraction), HEIGHT);
    }
}
