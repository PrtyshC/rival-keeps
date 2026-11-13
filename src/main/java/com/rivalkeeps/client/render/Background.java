package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.Optional;
import java.util.Random;

/**
 * Paints the battlefield once, into an image, so each frame only copies it: grass, a pine wood along the
 * top, the dirt road the troops walk on, and bushes, rocks, sheep and gold along the bottom. The same
 * seed is used every time, so the field looks the same in every match. Without the art pack it is flat
 * colour with the road. The menu screens reuse it, dimmed, as their backdrop.
 */
public final class Background {

    private static final long SEED = 20261218L;
    private static final Color ROAD = new Color(0xD3B37C);
    private static final Color ROAD_EDGE = new Color(0xA9864F);
    private static final Color ROAD_SPECK = new Color(0xBF9C62);
    private static final int ROAD_TOP = ScreenLayout.LANE_Y - 14;
    private static final int ROAD_BOTTOM = ScreenLayout.LANE_Y + 32;

    private Background() {
    }

    public static BufferedImage build(int width, int height, Sprites sprites) {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        Random random = new Random(SEED);
        Optional<BufferedImage> grass = sprites.image(ArtMap.TILESET).map(ArtMap::grassTile);
        if (grass.isPresent()) {
            for (int y = 0; y < height; y += grass.get().getHeight()) {
                for (int x = 0; x < width; x += grass.get().getWidth()) {
                    g.drawImage(grass.get(), x, y, null);
                }
            }
        } else {
            g.setColor(Palette.GROUND);
            g.fillRect(0, 0, width, height);
        }
        int top = ScreenLayout.BATTLE.y;
        // The wood is in shade, which also sets the trees apart from the bright field below.
        g.setPaint(new GradientPaint(0, top, new Color(0, 40, 30, 130), 0, top + 120, new Color(0, 40, 30, 0)));
        g.fillRect(0, top, width, 120);
        trees(g, sprites, random, width, top);
        road(g, random, width);
        scatter(g, sprites, random, width);
        // Darker corners pull the eye to the middle of the lane.
        int bottom = top + ScreenLayout.BATTLE.height;
        g.setPaint(new GradientPaint(0, bottom - 70, new Color(0, 0, 0, 0), 0, bottom, new Color(0, 0, 0, 90)));
        g.fillRect(0, bottom - 70, width, 70);
        g.dispose();
        return img;
    }

    private static void trees(Graphics2D g, Sprites sprites, Random random, int width, int top) {
        Optional<SpriteStrip> strip = sprites.image(ArtMap.TREE).map(t -> SpriteStrip.split(t, ArtMap.TREE_FRAME_W));
        if (strip.isEmpty()) {
            return;
        }
        // Two rows, back row first, so the nearer trees overlap the farther ones.
        for (int row = 0; row < 2; row++) {
            for (int x = -20 + row * 34; x < width + 40; x += 62 + random.nextInt(18)) {
                BufferedImage tree = strip.get().frame(random.nextInt(strip.get().frameCount()));
                double scale = 0.46 + random.nextDouble() * 0.12;
                SpriteDraw.standing(g, tree, x, top + 96 + row * 22 + random.nextInt(8), scale, false, 15);
            }
        }
    }

    /** A worn dirt road with uneven edges: each short piece of the edge sits a little higher or lower. */
    private static void road(Graphics2D g, Random random, int width) {
        for (int x = 0; x < width; x += 6) {
            int up = random.nextInt(5);
            int down = random.nextInt(5);
            g.setColor(ROAD_EDGE);
            g.fillRect(x, ROAD_TOP - up - 3, 6, ROAD_BOTTOM - ROAD_TOP + up + down + 6);
            g.setColor(ROAD);
            g.fillRect(x, ROAD_TOP - up, 6, ROAD_BOTTOM - ROAD_TOP + up + down);
        }
        g.setColor(ROAD_SPECK);
        for (int i = 0; i < 260; i++) {
            int size = 2 + random.nextInt(3);
            g.fillRect(random.nextInt(width), ROAD_TOP + random.nextInt(ROAD_BOTTOM - ROAD_TOP - 4), size * 2, size);
        }
    }

    /** Decorations below the road. They sit low on the field, so they never hide a troop. */
    private static void scatter(Graphics2D g, Sprites sprites, Random random, int width) {
        int low = ROAD_BOTTOM + 34;
        int high = ScreenLayout.BATTLE.y + ScreenLayout.BATTLE.height - 4;
        Optional<SpriteStrip> bush = sprites.strip(ArtMap.BUSH);
        Optional<SpriteStrip> sheep = sprites.strip(ArtMap.SHEEP);
        for (int x = 30; x < width; x += 70 + random.nextInt(90)) {
            int at = x;
            int y = low + random.nextInt(high - low);
            int kind = random.nextInt(10);
            if (kind < 4 && bush.isPresent()) {
                SpriteDraw.standing(g, bush.get().frame(0), x, y, 0.6, random.nextBoolean(), 49);
            } else if (kind < 7) {
                sprites.image(ArtMap.rock(1 + random.nextInt(4)))
                        .ifPresent(rock -> SpriteDraw.standing(g, rock, at, y, 0.6, false, 8));
            } else if (kind < 9 && sheep.isPresent()) {
                SpriteDraw.standing(g, sheep.get().frame(0), x, y, 0.55, random.nextBoolean(), 44);
            } else {
                sprites.image(ArtMap.GOLD_STONE)
                        .ifPresent(gold -> SpriteDraw.standing(g, gold, at, y, 0.5, false, 40));
            }
        }
    }
}
