package com.rivalkeeps.client.render;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The art cache for the battle view. Paths are relative to the pack root, and every file is read at most
 * once. A missing file gives Optional.empty, so the painters fall back to code-drawn shapes.
 * Used only on the Event Dispatch Thread.
 */
public final class Sprites {

    private final Path root;
    private final AssetLoader loader;
    private final Map<String, Optional<SpriteStrip>> strips = new HashMap<>();

    public Sprites(Path root, AssetLoader loader) {
        this.root = root;
        this.loader = loader;
    }

    public Optional<BufferedImage> image(String relativePath) {
        return loader.load(root.resolve(relativePath));
    }

    public Optional<SpriteStrip> strip(String relativePath) {
        return strips.computeIfAbsent(relativePath, p -> image(p).map(SpriteStrip::split));
    }
}
