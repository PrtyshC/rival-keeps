package com.rivalkeeps.client.render;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Draws a sprite scaled, standing on a ground line. Tiny Swords frames have empty space under the feet, so
 * each call says how many source pixels that is; the feet then land exactly on the ground whatever the
 * frame size. flip mirrors the sprite, so side B faces left.
 */
public final class SpriteDraw {

    private SpriteDraw() {
    }

    /** Draws img centred on centerX with its feet (footFromBottom source pixels above the image bottom) on groundY. */
    public static void standing(Graphics2D g, BufferedImage img, double centerX, double groundY, double scale,
            boolean flip, int footFromBottom) {
        int w = (int) Math.round(img.getWidth() * scale);
        int h = (int) Math.round(img.getHeight() * scale);
        int x = (int) Math.round(centerX - w / 2.0);
        int y = (int) Math.round(groundY - h + footFromBottom * scale);
        if (flip) {
            g.drawImage(img, x + w, y, x, y + h, 0, 0, img.getWidth(), img.getHeight(), null);
        } else {
            g.drawImage(img, x, y, x + w, y + h, 0, 0, img.getWidth(), img.getHeight(), null);
        }
    }

    /** Draws img centred on a point, for effects and icons that do not stand on the ground. */
    public static void centered(Graphics2D g, BufferedImage img, double centerX, double centerY, double scale) {
        int w = (int) Math.round(img.getWidth() * scale);
        int h = (int) Math.round(img.getHeight() * scale);
        g.drawImage(img, (int) Math.round(centerX - w / 2.0), (int) Math.round(centerY - h / 2.0), w, h, null);
    }

    /** Draws img to fit inside a box, keeping its shape. Used for shop and HUD icons. */
    public static void fit(Graphics2D g, BufferedImage img, int x, int y, int size) {
        double scale = Math.min(size / (double) img.getWidth(), size / (double) img.getHeight());
        centered(g, img, x + size / 2.0, y + size / 2.0, scale);
    }
}
