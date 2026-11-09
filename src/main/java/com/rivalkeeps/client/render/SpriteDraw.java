package com.rivalkeeps.client.render;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Draws a sprite scaled, with its bottom edge on the ground line. Sprites are drawn from their bottom
 * edge so every unit and building stands on the lane. flip mirrors the sprite, so side B faces left.
 */
final class SpriteDraw {

    private SpriteDraw() {
    }

    static void drawCentered(Graphics2D g, BufferedImage img, double centerX, double bottomY, double scale,
            boolean flip) {
        int w = (int) Math.round(img.getWidth() * scale);
        int h = (int) Math.round(img.getHeight() * scale);
        drawBox(g, img, (int) Math.round(centerX - w / 2.0), (int) Math.round(bottomY - h), w, h, flip);
    }

    static void drawBottomLeft(Graphics2D g, BufferedImage img, double leftX, double bottomY, double scale) {
        int w = (int) Math.round(img.getWidth() * scale);
        int h = (int) Math.round(img.getHeight() * scale);
        drawBox(g, img, (int) Math.round(leftX), (int) Math.round(bottomY - h), w, h, false);
    }

    private static void drawBox(Graphics2D g, BufferedImage img, int x, int y, int w, int h, boolean flip) {
        int iw = img.getWidth();
        int ih = img.getHeight();
        if (flip) {
            g.drawImage(img, x + w, y, x, y + h, 0, 0, iw, ih, null);
        } else {
            g.drawImage(img, x, y, x + w, y + h, 0, 0, iw, ih, null);
        }
    }
}
