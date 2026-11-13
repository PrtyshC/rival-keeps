package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Rectangle;

/**
 * Effects on the whole battle view (spec 4.6): screen shake, a colour flash, and a pulsing red edge
 * while the player's own castle is close to falling. That red edge is the game's "you are losing, act now"
 * signal, so it stays until the castle is safe again. EDT only.
 */
public final class ScreenFx {

    private static final long SHAKE_MS = 420;
    private static final int EDGE = 70;

    private double shakeStrength;
    private long shakeStartMs;
    private Color flashColor = Color.WHITE;
    private long flashStartMs;
    private long flashMs;
    private boolean danger;

    /** Shakes the view. strength is the largest offset in pixels. A stronger shake replaces a weaker one. */
    public void shake(double strength, long nowMs) {
        if (strength >= currentStrength(nowMs)) {
            shakeStrength = strength;
            shakeStartMs = nowMs;
        }
    }

    private double currentStrength(long nowMs) {
        double t = (nowMs - shakeStartMs) / (double) SHAKE_MS;
        return t >= 1 ? 0 : shakeStrength * (1 - t);
    }

    /** The sideways offset to draw the battle at right now. The shake wobbles fast and dies away. */
    public int offsetX(long nowMs) {
        return (int) Math.round(currentStrength(nowMs) * Math.sin(nowMs / 17.0));
    }

    public int offsetY(long nowMs) {
        return (int) Math.round(currentStrength(nowMs) * 0.6 * Math.cos(nowMs / 13.0));
    }

    public void flash(Color color, long ms, long nowMs) {
        flashColor = color;
        flashStartMs = nowMs;
        flashMs = ms;
    }

    /** Turns the low-castle warning on or off. */
    public void danger(boolean on) {
        danger = on;
    }

    public boolean inDanger() {
        return danger;
    }

    public void draw(Graphics2D g, long nowMs) {
        Rectangle b = ScreenLayout.BATTLE;
        if (danger) {
            int alpha = 70 + (int) (60 * Math.sin(nowMs / 160.0));
            Color strong = new Color(230, 40, 40, alpha);
            Color none = new Color(230, 40, 40, 0);
            g.setPaint(new GradientPaint(b.x, 0, strong, b.x + EDGE, 0, none));
            g.fillRect(b.x, b.y, EDGE, b.height);
            g.setPaint(new GradientPaint(b.x + b.width - EDGE, 0, none, b.x + b.width, 0, strong));
            g.fillRect(b.x + b.width - EDGE, b.y, EDGE, b.height);
            g.setPaint(new GradientPaint(0, b.y, strong, 0, b.y + EDGE / 2, none));
            g.fillRect(b.x, b.y, b.width, EDGE / 2);
            g.setPaint(new GradientPaint(0, b.y + b.height - EDGE / 2, none, 0, b.y + b.height, strong));
            g.fillRect(b.x, b.y + b.height - EDGE / 2, b.width, EDGE / 2);
        }
        long age = nowMs - flashStartMs;
        if (age < flashMs) {
            int alpha = (int) (flashColor.getAlpha() * (1 - age / (double) flashMs));
            g.setColor(new Color(flashColor.getRed(), flashColor.getGreen(), flashColor.getBlue(), alpha));
            g.fillRect(b.x, b.y, b.width, b.height);
        }
    }
}
