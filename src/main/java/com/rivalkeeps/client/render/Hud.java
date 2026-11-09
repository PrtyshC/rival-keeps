package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;

import com.rivalkeeps.server.sim.Castle;
import com.rivalkeeps.server.sim.MatchState;
import com.rivalkeeps.shared.Side;

/**
 * Draws the top HUD (castle bars, clock, gold, overtime banner), the bottom layout boxes, and the end
 * overlay. The minigame and shop are only drawn as empty boxes until Phase 5 makes them work.
 * Called from GamePanel.paintComponent on the Event Dispatch Thread.
 */
public final class Hud {

    private static final Font BIG = new Font(Font.SANS_SERIF, Font.BOLD, 18);
    private static final Font SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
    private static final Color PANEL = new Color(0x1E2430);
    private static final Color PANEL_EDGE = new Color(0x3C4558);
    private static final int BAR_W = 300;

    public void draw(Graphics2D g, MatchState state) {
        drawTopBar(g, state);
        drawBottomBoxes(g);
        if (state.isEnded()) {
            drawEndOverlay(g, state);
        }
    }

    private void drawTopBar(Graphics2D g, MatchState state) {
        Rectangle hud = ScreenLayout.HUD;
        g.setColor(PANEL);
        g.fillRect(hud.x, hud.y, hud.width, hud.height);
        drawCastleSide(g, Side.A, state.castle(Side.A), 20, state.gold(Side.A));
        drawCastleSide(g, Side.B, state.castle(Side.B), hud.width - 20 - BAR_W, state.gold(Side.B));

        g.setFont(BIG);
        g.setColor(Palette.TEXT);
        String clock = formatClock(state.elapsedMs());
        centerText(g, clock, hud.width / 2, 34);
        if (state.isOvertime()) {
            g.setColor(Palette.GOLD);
            centerText(g, "OVERTIME x2", hud.width / 2, 60);
        }
    }

    private void drawCastleSide(Graphics2D g, Side side, Castle castle, int x, long gold) {
        g.setFont(BIG);
        g.setColor(Palette.of(side));
        g.drawString((side == Side.A ? "BLUE" : "RED") + " castle", x, 30);
        HpBar.draw(g, x + BAR_W / 2.0, 38, BAR_W, castle.hp(), castle.maxHp());
        g.setFont(SMALL);
        g.setColor(Palette.TEXT);
        g.drawString(castle.hp() + " / " + castle.maxHp() + "    Gold: " + gold + "    Streak: --", x, 62);
    }

    private void drawBottomBoxes(Graphics2D g) {
        drawBox(g, ScreenLayout.MINIGAME, "MINIGAME  (Phase 5)");
        drawBox(g, ScreenLayout.SHOP, "SHOP  (Phase 5)");
        g.setFont(SMALL);
        g.setColor(Palette.TEXT);
        g.drawString("Troops   Towers   Upgrades   Powers", ScreenLayout.SHOP.x + 16, ScreenLayout.SHOP.y + 52);
        g.drawString("Debug: T = random troops for both sides,  Y = random towers for both sides",
                ScreenLayout.SHOP.x + 16, ScreenLayout.SHOP.y + 84);
        g.setColor(Palette.GOLD);
        g.setFont(BIG);
        g.drawString("↑  ←  ↓  ↓  →", ScreenLayout.MINIGAME.x + 16,
                ScreenLayout.MINIGAME.y + 60);
    }

    private static void drawBox(Graphics2D g, Rectangle box, String title) {
        g.setColor(PANEL);
        g.fillRect(box.x, box.y, box.width, box.height);
        g.setColor(PANEL_EDGE);
        g.drawRect(box.x, box.y, box.width - 1, box.height - 1);
        g.setFont(BIG);
        g.setColor(Palette.TEXT);
        g.drawString(title, box.x + 16, box.y + 28);
    }

    private static void drawEndOverlay(Graphics2D g, MatchState state) {
        g.setColor(new Color(0, 0, 0, 170));
        g.fillRect(0, ScreenLayout.BATTLE.y, ScreenLayout.BATTLE.width, ScreenLayout.BATTLE.height);
        String who = state.winner() == null ? "Draw" : (state.winner() == Side.A ? "Blue" : "Red") + " wins";
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 44));
        g.setColor(Palette.GOLD);
        centerText(g, who, ScreenLayout.BATTLE.x + ScreenLayout.BATTLE.width / 2,
                ScreenLayout.BATTLE.y + ScreenLayout.BATTLE.height / 2);
        g.setFont(SMALL);
        g.setColor(Palette.TEXT);
        centerText(g, "Ended by: " + state.endReason(), ScreenLayout.BATTLE.x + ScreenLayout.BATTLE.width / 2,
                ScreenLayout.BATTLE.y + ScreenLayout.BATTLE.height / 2 + 30);
    }

    static String formatClock(long elapsedMs) {
        long totalSeconds = elapsedMs / 1000;
        return String.format("%02d:%02d", totalSeconds / 60, totalSeconds % 60);
    }

    private static void centerText(Graphics2D g, String text, int centerX, int baselineY) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, centerX - fm.stringWidth(text) / 2, baselineY);
    }
}
