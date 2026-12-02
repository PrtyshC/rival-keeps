package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;
import java.util.Map;
import java.util.Optional;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.UpgradeType;

/**
 * Draws the top bar: each lord's portrait, name and castle health, both players' upgrade levels, the
 * troops waiting at each gate, and the match clock on a ribbon with the overtime warning. It also draws the
 * big centre banner (countdown, overtime, pause). Only public facts are shown for the opponent; their gold
 * and streak never reach this client. Called from GamePanel.paintComponent on the Event Dispatch Thread.
 */
public final class Hud {

    /** A large line of text in the middle of the battle view. dim darkens the view behind it. */
    public record Banner(String text, boolean dim) {
    }

    private static final int BAR_W = 300;
    private static final int BAR_H = 18;
    private static final int PORTRAIT = 64;
    /** The clock starts warning this long before overtime, so the doubling never comes as a surprise. */
    private static final long OVERTIME_WARNING_MS = 30_000;

    private final Icons icons = new Icons(Theme.art());

    public void draw(Graphics2D g, Frame frame, Side mySide, String opponent, Banner banner, long nowMs) {
        Snapshot s = frame.snapshot();
        Rectangle hud = ScreenLayout.HUD;
        Theme.panel(g, Theme.Panel.WOOD, hud.x - 12, hud.y - 14, hud.width + 24, hud.height + 20, 0.45);
        drawLord(g, Side.A, s, mySide, opponent, 14);
        drawLord(g, Side.B, s, mySide, opponent, hud.width - 14 - PORTRAIT - 10 - BAR_W);
        drawClock(g, s, nowMs);
        if (banner != null) {
            drawBanner(g, banner, nowMs);
        }
    }

    private void drawLord(Graphics2D g, Side side, Snapshot s, Side mySide, String opponent, int x) {
        int hp = side == Side.A ? s.castleAHp() : s.castleBHp();
        int maxHp = side == Side.A ? s.castleAMax() : s.castleBMax();
        // Blue reads left to right and red is mirrored, so each portrait sits at the outer edge.
        int portraitX = side == Side.A ? x : x + BAR_W + 10;
        int barX = side == Side.A ? x + PORTRAIT + 10 : x;
        Optional<BufferedImage> face = Theme.ui("Human Avatars/Avatars_0" + (side == Side.A ? 1 : 6) + ".png");
        if (face.isPresent()) {
            SpriteDraw.fit(g, face.get(), portraitX - 8, 0, PORTRAIT + 16);
        } else {
            g.setColor(Theme.of(side));
            g.fillOval(portraitX, 8, PORTRAIT, PORTRAIT);
        }
        // The name plates take their lord's colour, and your own carries a YOU tag, so left/right is never a guess.
        String name = side == mySide ? "YOU" : opponent;
        Color tint = Theme.of(side);
        String gate = "Gate " + (side == Side.A ? s.queueA() : s.queueB());
        if (side == Side.A) {
            Theme.text(g, name, barX, 24, Theme.font(18), tint);
            Theme.rightAligned(g, gate, barX + BAR_W, 24, Theme.font(13), Theme.TEXT_DIM);
        } else {
            Theme.rightAligned(g, name, barX + BAR_W, 24, Theme.font(18), tint);
            Theme.text(g, gate, barX, 24, Theme.font(13), Theme.TEXT_DIM);
        }
        double health = maxHp <= 0 ? 0 : hp / (double) maxHp;
        Theme.bar(g, barX, 31, BAR_W, BAR_H, health, health < 0.3 ? Theme.DANGER : Theme.of(side));
        Theme.centered(g, hp + " / " + maxHp, barX + BAR_W / 2, 46, Theme.font(14), Theme.TEXT);
        drawUpgrades(g, side == Side.A ? s.upgradesA() : s.upgradesB(), barX, side == Side.B);
    }

    /** The line shown for the first seconds of a match: which side you are. */
    public static String sideText(Side mySide) {
        return mySide == Side.A ? "You are BLUE (left)" : "You are RED (right)";
    }

    public void drawSideBanner(Graphics2D g, Side mySide) {
        Rectangle battle = ScreenLayout.BATTLE;
        int cx = battle.x + battle.width / 2;
        Theme.ribbon(g, mySide == Side.A ? Theme.Ribbon.BLUE : Theme.Ribbon.RED, cx - 220, battle.y + 20, 440, 70);
        Theme.centered(g, sideText(mySide), cx, battle.y + 62, Theme.font(30), Theme.TEXT);
    }

    /** One small icon per upgrade bought, with its level. Both players' upgrades are public (spec 3.10). */
    private void drawUpgrades(Graphics2D g, Map<UpgradeType, Integer> levels, int barX, boolean fromRight) {
        int i = 0;
        for (UpgradeType type : UpgradeType.values()) {
            Integer level = levels.get(type);
            if (level == null) {
                continue;
            }
            int x = fromRight ? barX + BAR_W - 40 - i * 42 : barX + i * 42;
            Optional<BufferedImage> icon = icons.of(type);
            if (icon.isPresent()) {
                SpriteDraw.fit(g, icon.get(), x, 55, 20);
            }
            Theme.text(g, roman(level), x + 23, 71, Theme.font(13), Theme.GOLD);
            i++;
        }
    }

    static String roman(int level) {
        return switch (level) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            default -> Integer.toString(level);
        };
    }

    private void drawClock(Graphics2D g, Snapshot s, long nowMs) {
        Rectangle hud = ScreenLayout.HUD;
        int cx = hud.width / 2;
        Theme.ribbon(g, s.overtime() ? Theme.Ribbon.RED : Theme.Ribbon.YELLOW, cx - 110, 2, 220, 50);
        Theme.centered(g, formatClock(s.elapsedMs()), cx, 33, Theme.font(24), s.overtime() ? Theme.TEXT : Theme.INK);
        long toOvertime = (long) Catalog.CONFIG.setting("overtime_start_ms") - s.elapsedMs();
        if (s.overtime()) {
            int pulse = 200 + (int) (55 * Math.sin(nowMs / 140.0));
            Theme.centered(g, "OVERTIME  gold x2", cx, 70, Theme.font(16), new Color(255, pulse, 63));
        } else if (toOvertime <= OVERTIME_WARNING_MS) {
            Theme.centered(g, "Overtime in " + (toOvertime + 999) / 1000 + " s", cx, 70, Theme.font(15),
                    Theme.GOLD);
        }
    }

    private static void drawBanner(Graphics2D g, Banner banner, long nowMs) {
        Rectangle battle = ScreenLayout.BATTLE;
        if (banner.dim()) {
            g.setColor(Theme.SHADE);
            g.fillRect(battle.x, battle.y, battle.width, battle.height);
        }
        int cx = battle.x + battle.width / 2;
        int cy = battle.y + battle.height / 2;
        if (banner.dim()) {
            int w = Math.max(360, g.getFontMetrics(Theme.font(30)).stringWidth(banner.text()) + 140);
            Theme.ribbon(g, Theme.Ribbon.BLACK, cx - w / 2, cy - 40, w, 70);
            Theme.centered(g, banner.text(), cx, cy + 4, Theme.font(30), Theme.TEXT);
        } else {
            // Short banners (the countdown, OVERTIME) throb, so they feel like a drum beat.
            int size = 84 + (int) (10 * Math.sin(nowMs / 110.0));
            Theme.centered(g, banner.text(), cx, cy + 10, Theme.font(size), Theme.GOLD);
        }
    }

    public static String formatClock(long elapsedMs) {
        long totalSeconds = elapsedMs / 1000;
        return String.format("%02d:%02d", totalSeconds / 60, totalSeconds % 60);
    }
}
