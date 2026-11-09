package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;

import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;

/**
 * Draws the top bar (castle HP, your gold, clock, overtime), the empty minigame box (Phase 5), and a
 * centre banner for the countdown or the end of the match. Only your own gold is shown; the opponent's
 * gold never reaches this client. Called from GamePanel.paintComponent on the Event Dispatch Thread.
 */
public final class Hud {

    /** A large line of text in the middle of the battle view. dim darkens the view behind it. */
    public record Banner(String text, boolean dim) {
    }

    private static final Font BIG = new Font(Font.SANS_SERIF, Font.BOLD, 18);
    private static final Font SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
    private static final Font HUGE = new Font(Font.SANS_SERIF, Font.BOLD, 64);
    private static final Color PANEL = new Color(0x1E2430);
    private static final Color PANEL_EDGE = new Color(0x3C4558);
    private static final int BAR_W = 300;

    public void draw(Graphics2D g, Frame frame, Side mySide, Banner banner) {
        Snapshot s = frame.snapshot();
        drawTopBar(g, s, mySide);
        drawMinigameBox(g);
        if (banner != null) {
            drawBanner(g, banner);
        }
    }

    private void drawTopBar(Graphics2D g, Snapshot s, Side mySide) {
        Rectangle hud = ScreenLayout.HUD;
        g.setColor(PANEL);
        g.fillRect(hud.x, hud.y, hud.width, hud.height);
        drawCastleSide(g, Side.A, s.castleAHp(), s.castleAMax(), 20, mySide, s.myGold());
        drawCastleSide(g, Side.B, s.castleBHp(), s.castleBMax(), hud.width - 20 - BAR_W, mySide, s.myGold());

        g.setFont(BIG);
        g.setColor(Palette.TEXT);
        centerText(g, formatClock(s.elapsedMs()), hud.width / 2, 34);
        if (s.overtime()) {
            g.setColor(Palette.GOLD);
            centerText(g, "OVERTIME x2", hud.width / 2, 60);
        }
    }

    private static void drawCastleSide(Graphics2D g, Side side, int hp, int maxHp, int x, Side mySide, long gold) {
        g.setFont(BIG);
        g.setColor(Palette.of(side));
        String label = (side == Side.A ? "BLUE" : "RED") + " castle" + (side == mySide ? " (you)" : "");
        g.drawString(label, x, 30);
        HpBar.draw(g, x + BAR_W / 2.0, 38, BAR_W, hp, maxHp);
        g.setFont(SMALL);
        g.setColor(Palette.TEXT);
        String line = hp + " / " + maxHp;
        if (side == mySide) {
            line += "    Gold: " + gold + "    Streak: --";
        }
        g.drawString(line, x, 62);
    }

    private static void drawMinigameBox(Graphics2D g) {
        Rectangle box = ScreenLayout.MINIGAME;
        g.setColor(PANEL);
        g.fillRect(box.x, box.y, box.width, box.height);
        g.setColor(PANEL_EDGE);
        g.drawRect(box.x, box.y, box.width - 1, box.height - 1);
        g.setFont(BIG);
        g.setColor(Palette.TEXT);
        g.drawString("MINIGAME  (Phase 5)", box.x + 16, box.y + 28);
    }

    private static void drawBanner(Graphics2D g, Banner banner) {
        Rectangle battle = ScreenLayout.BATTLE;
        if (banner.dim()) {
            g.setColor(new Color(0, 0, 0, 170));
            g.fillRect(battle.x, battle.y, battle.width, battle.height);
        }
        g.setFont(banner.dim() ? new Font(Font.SANS_SERIF, Font.BOLD, 44) : HUGE);
        g.setColor(Palette.GOLD);
        centerText(g, banner.text(), battle.x + battle.width / 2, battle.y + battle.height / 2);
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
