package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.List;

/**
 * The end-of-match card: a dark layer over the battle view with the result and the basic stats (spec
 * phase 5). The first line is the result, drawn large. Swing thread only.
 */
public final class EndCard {

    private static final Font HEAD = new Font(Font.SANS_SERIF, Font.BOLD, 44);
    private static final Font LINE = new Font(Font.SANS_SERIF, Font.PLAIN, 18);
    private static final Color SHADE = new Color(0, 0, 0, 180);
    private static final Color GOLD = new Color(0xE8B33A);
    private static final Color TEXT = new Color(0xF2EBD9);

    private EndCard() {
    }

    /** lines.get(0) is the headline. The rest are stat lines, one per row. */
    public static void draw(Graphics2D g, List<String> lines) {
        Rectangle battle = ScreenLayout.BATTLE;
        g.setColor(SHADE);
        g.fillRect(battle.x, battle.y, battle.width, battle.height);
        g.setFont(HEAD);
        g.setColor(GOLD);
        centre(g, lines.get(0), battle.x + battle.width / 2, battle.y + battle.height / 2 - 20);
        g.setFont(LINE);
        g.setColor(TEXT);
        for (int i = 1; i < lines.size(); i++) {
            centre(g, lines.get(i), battle.x + battle.width / 2, battle.y + battle.height / 2 + 16 + 26 * i);
        }
    }

    private static void centre(Graphics2D g, String text, int cx, int baseline) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, cx - fm.stringWidth(text) / 2, baseline);
    }
}
