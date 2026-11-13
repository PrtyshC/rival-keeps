package com.rivalkeeps.client.render;

import java.awt.Graphics2D;

/** Draws a small health bar centered on x: green, then yellow, then red as it empties. */
final class HpBar {

    private static final int HEIGHT = 5;

    private HpBar() {
    }

    static void draw(Graphics2D g, double centerX, int y, int width, int hp, int maxHp) {
        int left = (int) Math.round(centerX - width / 2.0);
        double fraction = maxHp <= 0 ? 0 : Math.max(0, Math.min(1, hp / (double) maxHp));
        Theme.bar(g, left, y, width, HEIGHT, fraction,
                fraction < 0.3 ? Theme.DANGER : fraction < 0.6 ? Theme.GOLD : Theme.GOOD);
    }
}
