package com.rivalkeeps.client.render;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.imageio.ImageIO;

/**
 * Loads PNG art from disk once and keeps it. A missing file is not an error: the painters then draw
 * their code-made shapes instead, so the game still runs before the art packs are downloaded.
 * Called only on the Event Dispatch Thread.
 */
public final class AssetLoader {

    private static final Logger LOG = Logger.getLogger(AssetLoader.class.getName());

    private final Map<Path, Optional<BufferedImage>> cache = new HashMap<>();

    public Optional<BufferedImage> load(Path file) {
        return cache.computeIfAbsent(file, AssetLoader::readOrEmpty);
    }

    private static Optional<BufferedImage> readOrEmpty(Path file) {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return Optional.ofNullable(ImageIO.read(file.toFile()));
        } catch (IOException e) {
            LOG.log(Level.WARNING, "could not read image " + file, e);
            return Optional.empty();
        }
    }
}
