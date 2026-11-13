package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;

import com.rivalkeeps.shared.Arena;
import com.rivalkeeps.shared.Side;

/**
 * The meteor on both screens (spec 3.11, Phase 12): a warning ribbon that counts down, a shadow on the
 * target castle that grows, and a glowing rock with a fire trail that crosses the sky over the five
 * seconds. The server sends the start and the impact; the path in between is only for show, since the
 * server already decided when the meteor lands. Swing thread only.
 */
public final class MeteorOverlay {

    private static final double ROCK_R = 20;
    private static final int TRAIL = 14;
    private static final Color ROCK = new Color(0x4B2F2A);
    private static final Color GLOW = new Color(0xFF8A2A);
    private static final Color CORE = new Color(0xFFE08A);
    private static final Color SHADOW = new Color(0, 0, 0, 110);

    private Side target;
    private long startMs;
    private long fallMs;
    private boolean falling;

    /** The server says a meteor is on its way toward target's castle. */
    public void start(Side target, long fallMs, long nowMs) {
        this.target = target;
        this.fallMs = Math.max(1, fallMs);
        this.startMs = nowMs;
        this.falling = true;
    }

    /** The meteor has landed, or fizzled because the match ended. */
    public void impact() {
        falling = false;
    }

    public boolean isFalling() {
        return falling;
    }

    /** Where the meteor is aimed, in screen x. Valid while it is falling. */
    public double targetX(Camera camera) {
        return BuildingPainter.castleCenterX(camera, target);
    }

    public void draw(Graphics2D g, Camera camera, long nowMs) {
        if (!falling) {
            return;
        }
        double t = Math.min(1.0, Math.max(0.0, (nowMs - startMs) / (double) fallMs));
        Rectangle battle = ScreenLayout.BATTLE;
        double castleX = targetX(camera);
        double shadow = 24 + 70 * t;
        g.setColor(SHADOW);
        g.fillOval((int) (castleX - shadow), ScreenLayout.LANE_Y - 4, (int) (2 * shadow), 20);
        // The rock comes in at a slant from the middle of the field, and speeds up as it falls.
        double eased = t * t;
        double startX = castleX + Arena.direction(target) * 420;
        for (int i = TRAIL; i >= 0; i--) {
            double back = Math.max(0, eased - i * 0.012);
            double x = startX + (castleX - startX) * back;
            double y = battle.y - 30 + (ScreenLayout.LANE_Y - 50 - battle.y + 30) * back;
            double r = ROCK_R * (1.5 - i / (double) TRAIL);
            g.setColor(new Color(GLOW.getRed(), GLOW.getGreen(), GLOW.getBlue(), 200 - i * 12));
            g.fillOval((int) (x - r), (int) (y - r), (int) (2 * r), (int) (2 * r));
            if (i == 0) {
                g.setColor(CORE);
                g.fillOval((int) (x - ROCK_R * 1.1), (int) (y - ROCK_R * 1.1), (int) (ROCK_R * 2.2), (int) (ROCK_R * 2.2));
                g.setColor(ROCK);
                g.fillOval((int) (x - ROCK_R * 0.8), (int) (y - ROCK_R * 0.8), (int) (ROCK_R * 1.6), (int) (ROCK_R * 1.6));
            }
        }
        long secondsLeft = Math.max(0, (fallMs - (nowMs - startMs) + 999) / 1000);
        int cx = battle.x + battle.width / 2;
        int wobble = (int) (3 * Math.sin(nowMs / 60.0));
        Theme.ribbon(g, Theme.Ribbon.RED, cx - 190 + wobble, battle.y + 6, 380, 56);
        Theme.centered(g, "METEOR  " + secondsLeft, cx + wobble, battle.y + 42, Theme.font(26), Theme.TEXT);
    }
}
