package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

/**
 * Paints the ground and the dirt lane once, into an image, so each frame only copies it. The Tiny Swords
 * terrain tiles will replace the flat colors here later (plan 4.1).
 */
public final class Background {

    private Background() {
    }

    public static BufferedImage build(int width, int height) {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Palette.GROUND);
        g.fillRect(0, 0, width, height);
        g.setColor(Palette.DIRT);
        g.fillRect(0, ScreenLayout.LANE_Y - 14, width, 28);
        g.setColor(new Color(0, 0, 0, 40));
        g.fillRect(0, ScreenLayout.LANE_Y - 14, width, 3);
        g.dispose();
        return img;
    }
}
