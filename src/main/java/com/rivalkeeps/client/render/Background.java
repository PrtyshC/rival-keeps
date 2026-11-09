package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Optional;

/**
 * Paints the ground once, into an image, so each frame only copies it. The ground is the grass tile
 * repeated when the art is present, or a flat green when it is not. The dirt lane is always drawn in code.
 */
public final class Background {

    private Background() {
    }

    public static BufferedImage build(int width, int height, Optional<BufferedImage> grass) {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        if (grass.isPresent()) {
            tile(g, grass.get(), width, height);
        } else {
            g.setColor(Palette.GROUND);
            g.fillRect(0, 0, width, height);
        }
        g.setColor(Palette.DIRT);
        g.fillRect(0, ScreenLayout.LANE_Y - 14, width, 28);
        g.setColor(new Color(0, 0, 0, 40));
        g.fillRect(0, ScreenLayout.LANE_Y - 14, width, 3);
        g.dispose();
        return img;
    }

    private static void tile(Graphics2D g, BufferedImage tile, int width, int height) {
        for (int y = 0; y < height; y += tile.getHeight()) {
            for (int x = 0; x < width; x += tile.getWidth()) {
                g.drawImage(tile, x, y, null);
            }
        }
    }
}
