package com.rivalkeeps.client.render;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Splits a horizontal sprite sheet into square frames. The frame size is the image height, which is
 * how the Tiny Swords strips are laid out. A partial frame at the right edge is dropped.
 * Used only on the Event Dispatch Thread.
 */
public final class SpriteStrip {

    private final List<BufferedImage> frames;

    private SpriteStrip(List<BufferedImage> frames) {
        this.frames = frames;
    }

    public static SpriteStrip split(BufferedImage strip) {
        return split(strip, strip.getHeight());
    }

    /** For strips whose frames are not square, such as the trees: every frame is frameWidth wide. */
    public static SpriteStrip split(BufferedImage strip, int frameWidth) {
        List<BufferedImage> frames = new ArrayList<>();
        for (int x = 0; x + frameWidth <= strip.getWidth(); x += frameWidth) {
            frames.add(strip.getSubimage(x, 0, frameWidth, strip.getHeight()));
        }
        return new SpriteStrip(List.copyOf(frames));
    }

    public int frameCount() {
        return frames.size();
    }

    /** Wraps the index, so any frame number from the Animator is safe to pass in. */
    public BufferedImage frame(int index) {
        if (frames.isEmpty()) {
            throw new IllegalStateException("strip has no frames");
        }
        return frames.get(Math.floorMod(index, frames.size()));
    }
}
