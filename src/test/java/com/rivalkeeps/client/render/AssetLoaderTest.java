package com.rivalkeeps.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.awt.image.BufferedImage;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A missing picture must be an empty result, not an exception, so the code-drawn shapes take over. */
class AssetLoaderTest {

    @TempDir
    Path dir;

    @Test
    void missingFileGivesEmpty() {
        assertFalse(new AssetLoader().load(dir.resolve("nope.png")).isPresent());
    }

    @Test
    void readsAPngOnceAndKeepsIt() throws Exception {
        Path file = dir.resolve("tiny.png");
        ImageIO.write(new BufferedImage(7, 5, BufferedImage.TYPE_INT_ARGB), "png", file.toFile());
        AssetLoader loader = new AssetLoader();
        BufferedImage first = loader.load(file).orElseThrow();
        assertEquals(7, first.getWidth());
        assertSame(first, loader.load(file).orElseThrow());
    }
}
