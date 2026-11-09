package com.rivalkeeps.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

/** Frames are squares cut from the strip's height. The images are made in memory, no files. */
class SpriteStripTest {

    @Test
    void splitsAStripIntoSquareFrames() {
        BufferedImage strip = new BufferedImage(256, 64, BufferedImage.TYPE_INT_ARGB);
        SpriteStrip sprites = SpriteStrip.split(strip);
        assertEquals(4, sprites.frameCount());
        assertEquals(64, sprites.frame(0).getWidth());
        assertEquals(64, sprites.frame(0).getHeight());
    }

    @Test
    void dropsAPartialFrameAtTheEnd() {
        BufferedImage strip = new BufferedImage(100, 64, BufferedImage.TYPE_INT_ARGB);
        assertEquals(1, SpriteStrip.split(strip).frameCount());
    }

    @Test
    void frameIndexWrapsAround() {
        BufferedImage strip = new BufferedImage(256, 64, BufferedImage.TYPE_INT_ARGB);
        SpriteStrip sprites = SpriteStrip.split(strip);
        assertSame(sprites.frame(1), sprites.frame(5));
        assertSame(sprites.frame(3), sprites.frame(-1));
    }

    @Test
    void stripWithNoFullFrameHasNoFrames() {
        BufferedImage tooNarrow = new BufferedImage(20, 64, BufferedImage.TYPE_INT_ARGB);
        SpriteStrip sprites = SpriteStrip.split(tooNarrow);
        assertEquals(0, sprites.frameCount());
        assertThrows(IllegalStateException.class, () -> sprites.frame(0));
    }
}
