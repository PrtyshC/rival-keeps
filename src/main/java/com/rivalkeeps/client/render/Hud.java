package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.Map;

import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.UpgradeType;

/**
 * Draws the top bar (castle HP, your gold and streak, clock, overtime, upgrade levels for both players) and a
 * centre banner for the countdown or the overtime flash. Only your own gold and streak are shown; the
 * opponent's never reach this client. Called from GamePanel.paintComponent on the Event Dispatch Thread.
 */
public final class Hud {

    /** A large line of text in the middle of the battle view. dim darkens the view behind it. */
    public record Banner(String text, boolean dim) {
    }

    private static final Font BIG = new Font(Font.SANS_SERIF, Font.BOLD, 18);
    private static final Font SMALL = new Font(Font.SANS_SERIF, Font.PLAIN, 14);
    private static final Font TINY = new Font(Font.SANS_SERIF, Font.PLAIN, 11);
    private static final Font HUGE = new Font(Font.SANS_SERIF, Font.BOLD, 64);
    private static final Color PANEL = new Color(0x1E2430);
    private static final int BAR_W = 300;

    public void draw(Graphics2D g, Frame frame, Side mySide, Banner banner) {
        Snapshot s = frame.snapshot();
        drawTopBar(g, s, mySide);
        if (banner != null) {
            drawBanner(g, banner);
        }
    }

    private void drawTopBar(Graphics2D g, Snapshot s, Side mySide) {
        Rectangle hud = ScreenLayout.HUD;
        g.setColor(PANEL);
        g.fillRect(hud.x, hud.y, hud.width, hud.height);
        drawCastleSide(g, Side.A, s, 20, mySide);
        drawCastleSide(g, Side.B, s, hud.width - 20 - BAR_W, mySide);

        g.setFont(BIG);
        g.setColor(Palette.TEXT);
        centerText(g, formatClock(s.elapsedMs()), hud.width / 2, 34);
        if (s.overtime()) {
            g.setColor(Palette.GOLD);
            centerText(g, "OVERTIME x2", hud.width / 2, 60);
        }
    }

    private static void drawCastleSide(Graphics2D g, Side side, Snapshot s, int x, Side mySide) {
        int hp = side == Side.A ? s.castleAHp() : s.castleBHp();
        int maxHp = side == Side.A ? s.castleAMax() : s.castleBMax();
        g.setFont(BIG);
        g.setColor(Palette.of(side));
        String label = (side == Side.A ? "BLUE" : "RED") + " castle" + (side == mySide ? " (you)" : "");
        g.drawString(label, x, 30);
        HpBar.draw(g, x + BAR_W / 2.0, 38, BAR_W, hp, maxHp);
        g.setFont(SMALL);
        g.setColor(Palette.TEXT);
        String line = hp + " / " + maxHp;
        if (side == mySide) {
            line += "    Gold: " + s.myGold() + "    Streak: " + s.myStreak();
        }
        g.drawString(line, x, 62);
        g.setFont(TINY);
        g.drawString(upgradeLine(side == Side.A ? s.upgradesA() : s.upgradesB()), x, 76);
    }

    /** Upgrade levels as small text, for example "Farms 2   Masonry 1". Both players' levels are public. */
    static String upgradeLine(Map<UpgradeType, Integer> levels) {
        if (levels.isEmpty()) {
            return "No upgrades yet";
        }
        StringBuilder line = new StringBuilder();
        for (UpgradeType type : UpgradeType.values()) {
            Integer level = levels.get(type);
            if (level != null) {
                line.append(line.isEmpty() ? "" : "   ").append(type.name().toLowerCase().replace('_', ' '))
                        .append(' ').append(level);
            }
        }
        return line.toString();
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

    public static String formatClock(long elapsedMs) {
        long totalSeconds = elapsedMs / 1000;
        return String.format("%02d:%02d", totalSeconds / 60, totalSeconds % 60);
    }

    private static void centerText(Graphics2D g, String text, int centerX, int baselineY) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(text, centerX - fm.stringWidth(text) / 2, baselineY);
    }
}
