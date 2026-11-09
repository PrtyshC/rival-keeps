package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;

import com.rivalkeeps.shared.Side;

/**
 * The meteor on both screens: a warning line, a shadow on the target castle that grows, a falling rock,
 * and a flash at impact (spec 3.11). The server sends the start and the impact; the timing in between
 * is only for show, since the server already decided when the meteor lands. Swing thread only.
 */
public final class MeteorOverlay {

    private static final long FLASH_MS = 600;
    private static final double ROCK_R = 22;
    private static final double CASTLE_CENTRE_A = 20;
    private static final double CASTLE_CENTRE_B = 980;
    private static final Font WARNING = new Font(Font.SANS_SERIF, Font.BOLD, 20);
    private static final Color ROCK = new Color(0xE0592A);
    private static final Color GLOW = new Color(0xFFB347);
    private static final Color SHADOW = new Color(0, 0, 0, 120);

    private Side target;
    private long startMs;
    private long fallMs;
    private boolean falling;
    private long flashUntilMs;

    /** The server says a meteor is on its way toward target's castle. */
    public void start(Side target, long fallMs, long nowMs) {
        this.target = target;
        this.fallMs = fallMs;
        this.startMs = nowMs;
        this.falling = true;
    }

    /** The meteor has landed. The screen flashes for a moment. */
    public void impact(long nowMs) {
        falling = false;
        flashUntilMs = nowMs + FLASH_MS;
    }

    public void draw(Graphics2D g, Camera camera, long nowMs) {
        if (falling) {
            drawFalling(g, camera, nowMs);
        }
        if (nowMs < flashUntilMs) {
            int alpha = (int) (200 * (flashUntilMs - nowMs) / (double) FLASH_MS);
            Rectangle battle = ScreenLayout.BATTLE;
            g.setColor(new Color(255, 240, 200, alpha));
            g.fillRect(battle.x, battle.y, battle.width, battle.height);
        }
    }

    private void drawFalling(Graphics2D g, Camera camera, long nowMs) {
        double t = Math.min(1.0, Math.max(0.0, (nowMs - startMs) / (double) fallMs));
        Rectangle battle = ScreenLayout.BATTLE;
        double castleX = camera.screenX(target == Side.A ? CASTLE_CENTRE_A : CASTLE_CENTRE_B);
        double shadow = 20 + 60 * t;
        g.setColor(SHADOW);
        g.fillOval((int) (castleX - shadow), ScreenLayout.LANE_Y - 8, (int) (2 * shadow), 16);
        double rockY = battle.y + t * (ScreenLayout.LANE_Y - battle.y - ROCK_R);
        g.setColor(GLOW);
        g.fillOval((int) (castleX - ROCK_R * 1.6), (int) (rockY - ROCK_R * 1.6),
                (int) (ROCK_R * 3.2), (int) (ROCK_R * 3.2));
        g.setColor(ROCK);
        g.fillOval((int) (castleX - ROCK_R), (int) (rockY - ROCK_R), (int) (2 * ROCK_R), (int) (2 * ROCK_R));
        long secondsLeft = Math.max(0, Math.round((fallMs - (nowMs - startMs)) / 1000.0));
        g.setFont(WARNING);
        g.setColor(ROCK);
        g.drawString("METEOR incoming: " + secondsLeft + " s", battle.x + 16, battle.y + 30);
    }
}
