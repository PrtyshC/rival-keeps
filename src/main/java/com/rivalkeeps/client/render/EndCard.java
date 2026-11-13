package com.rivalkeeps.client.render;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;

/**
 * The end-of-match card: a dark layer over the battle view, then a paper panel that drops in, with the
 * result on a ribbon and the stats under it (spec 3.5). The first line is the result. Swing thread only.
 */
public final class EndCard {

    private static final int W = 470;
    private static final long DROP_MS = 450;

    private EndCard() {
    }

    /** lines.get(0) is the headline. The rest are stat lines, one per row. shownForMs drives the entrance. */
    public static void draw(Graphics2D g, List<String> lines, Theme.Ribbon ribbon, long shownForMs) {
        Rectangle battle = ScreenLayout.BATTLE;
        g.setColor(Theme.SHADE);
        g.fillRect(battle.x, battle.y, battle.width, battle.height);
        int h = 110 + 26 * (lines.size() - 1);
        int cx = battle.x + battle.width / 2;
        // Ease out: the card falls fast and settles, instead of sliding at one speed.
        double t = Math.min(1, shownForMs / (double) DROP_MS);
        double settle = 1 - (1 - t) * (1 - t) * (1 - t);
        int y = (int) (battle.y - h + (battle.height / 2 + h / 2 - 6) * settle);
        Theme.panel(g, Theme.Panel.PAPER, cx - W / 2, y, W, h, 0.6);
        Theme.ribbon(g, ribbon, cx - W / 2 - 30, y - 22, W + 60, 76);
        Theme.centered(g, lines.get(0), cx, y + 28, Theme.font(34), Theme.TEXT);
        for (int i = 1; i < lines.size(); i++) {
            g.setFont(Theme.font(17));
            g.setColor(Theme.INK);
            String line = lines.get(i);
            g.drawString(line, cx - g.getFontMetrics().stringWidth(line) / 2, y + 62 + 26 * i);
        }
    }
}
