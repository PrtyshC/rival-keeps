package com.rivalkeeps.client.screens;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;

import com.rivalkeeps.client.render.ScreenLayout;
import com.rivalkeeps.client.render.Theme;

/**
 * The row of arrow keys in the minigame, and every animation on them (spec Phase 12). A new sequence
 * drops in one key after another. A right key pops and turns gold. A wrong key turns red and shakes. A
 * finished sequence does a wave while the server checks it. The next key to press has a pulsing outline, so
 * the eye always knows where it is. All motion is worked out from the time each thing happened, so there is
 * no per-frame state to keep in step. Swing thread only.
 */
final class KeyTiles {

    static final int SIZE = 58;
    private static final int GAP = 8;
    private static final int TOP = 68;
    private static final long ENTER_MS = 170;
    private static final long ENTER_STAGGER_MS = 35;
    private static final long POP_MS = 150;
    private static final long SHAKE_MS = 360;
    private static final long WAVE_MS = 700;
    private static final long NEVER = Long.MIN_VALUE / 2;
    /** An arrow pointing up, in a box from -0.5 to 0.5. It is turned for the other three directions. */
    private static final double[][] ARROW = {
        {0, -0.34}, {0.32, 0.02}, {0.13, 0.02}, {0.13, 0.32}, {-0.13, 0.32}, {-0.13, 0.02}, {-0.32, 0.02}};

    private String arrows = "";
    private long startMs = NEVER;
    private long[] pressedMs = new long[0];
    private int wrongIndex = -1;
    private long wrongMs = NEVER;
    private long completeMs = NEVER;

    void start(String keys, long nowMs) {
        arrows = keys;
        startMs = nowMs;
        pressedMs = new long[keys.length()];
        java.util.Arrays.fill(pressedMs, NEVER);
        wrongIndex = -1;
        completeMs = NEVER;
    }

    void right(int index, long nowMs) {
        pressedMs[index] = nowMs;
    }

    void wrong(int index, long nowMs) {
        wrongIndex = index;
        wrongMs = nowMs;
    }

    void complete(long nowMs) {
        completeMs = nowMs;
    }

    int centreX(int index) {
        Rectangle box = ScreenLayout.MINIGAME;
        int total = arrows.length() * SIZE + (arrows.length() - 1) * GAP;
        return box.x + (box.width - total) / 2 + index * (SIZE + GAP) + SIZE / 2;
    }

    int centreY() {
        return ScreenLayout.MINIGAME.y + TOP + SIZE / 2;
    }

    void draw(Graphics2D g, int typedCount, boolean waiting, long nowMs) {
        Composite before = g.getComposite();
        for (int i = 0; i < arrows.length(); i++) {
            double enter = (nowMs - startMs - i * ENTER_STAGGER_MS) / (double) ENTER_MS;
            if (enter <= 0) {
                continue;
            }
            enter = Math.min(1, enter);
            double eased = 1 - (1 - enter) * (1 - enter);
            double dx = 0;
            double dy = -(1 - eased) * 40;
            double scale = 1;
            long sincePress = nowMs - pressedMs[i];
            if (sincePress < POP_MS) {
                scale = 1 + 0.32 * (1 - sincePress / (double) POP_MS);
            }
            long sinceComplete = nowMs - completeMs;
            if (sinceComplete < WAVE_MS) {
                dy -= 12 * Math.max(0, Math.sin(sinceComplete / 80.0 - i * 0.8));
            }
            boolean wrong = i == wrongIndex;
            long sinceWrong = nowMs - wrongMs;
            if (wrong && sinceWrong < SHAKE_MS) {
                dx = 8 * Math.sin(sinceWrong / 16.0) * (1 - sinceWrong / (double) SHAKE_MS);
            }
            boolean done = i < typedCount;
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) eased));
            drawKey(g, arrows.charAt(i), centreX(i) + dx, centreY() + dy, scale, done, wrong);
            if (i == typedCount && !waiting && enter >= 1) {
                drawCursor(g, centreX(i), centreY(), nowMs);
            }
        }
        g.setComposite(before);
    }

    private static void drawKey(Graphics2D g, char arrow, double cx, double cy, double scale, boolean done,
            boolean wrong) {
        AffineTransform before = g.getTransform();
        g.translate(cx, cy);
        g.scale(scale, scale);
        Theme.Panel look = wrong ? Theme.Panel.BUTTON_RED : done ? Theme.Panel.BUTTON_DOWN : Theme.Panel.BUTTON;
        Theme.panel(g, look, -SIZE / 2, -SIZE / 2, SIZE, SIZE, 0.36);
        // A pressed key sits a little lower, like a real button that has gone down.
        g.translate(0, done && !wrong ? 1 : -3);
        g.rotate(switch (arrow) {
            case 'R' -> Math.PI / 2;
            case 'D' -> Math.PI;
            case 'L' -> -Math.PI / 2;
            default -> 0;
        });
        Path2D shape = new Path2D.Double();
        for (int p = 0; p < ARROW.length; p++) {
            double x = ARROW[p][0] * SIZE * 0.9;
            double y = ARROW[p][1] * SIZE * 0.9;
            if (p == 0) {
                shape.moveTo(x, y);
            } else {
                shape.lineTo(x, y);
            }
        }
        shape.closePath();
        g.setColor(Theme.INK);
        g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(shape);
        g.setColor(wrong ? Theme.TEXT : done ? Theme.GOLD : Theme.TEXT);
        g.fill(shape);
        g.setStroke(new BasicStroke(1f));
        g.setTransform(before);
    }

    /** A gold outline that breathes around the key to press next. */
    private static void drawCursor(Graphics2D g, int cx, int cy, long nowMs) {
        int grow = 3 + (int) (3 * Math.sin(nowMs / 120.0));
        g.setColor(new Color(255, 210, 63, 220));
        g.setStroke(new BasicStroke(3f));
        g.drawRoundRect(cx - SIZE / 2 - grow, cy - SIZE / 2 - grow, SIZE + 2 * grow, SIZE + 2 * grow, 14, 14);
        g.setStroke(new BasicStroke(1f));
    }
}
