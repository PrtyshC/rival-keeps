package com.rivalkeeps.client.render;

import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * One-shot sprite animations from the pack's effects folder: a dust puff where a troop fell, an explosion
 * where a sapper or a fire pot hit. Each one plays its strip once and is gone. EDT only.
 */
public final class Bursts {

    private record Burst(String strip, double x, double y, double scale, long startMs, long lifeMs) {
    }

    private final Sprites sprites;
    private final List<Burst> bursts = new ArrayList<>();

    public Bursts(Sprites sprites) {
        this.sprites = sprites;
    }

    /** A dust puff centred on a point. */
    public void dust(double x, double y, double scale, long nowMs) {
        bursts.add(new Burst(ArtMap.DUST, x, y, scale, nowMs, 420));
    }

    /** An explosion centred on a point. */
    public void explosion(double x, double y, double scale, long nowMs) {
        bursts.add(new Burst(ArtMap.EXPLOSION, x, y, scale, nowMs, 640));
    }

    public int count() {
        return bursts.size();
    }

    public void draw(Graphics2D g, long nowMs) {
        bursts.removeIf(b -> nowMs - b.startMs() >= b.lifeMs());
        for (Burst b : bursts) {
            Optional<SpriteStrip> strip = sprites.strip(b.strip());
            double t = (nowMs - b.startMs()) / (double) b.lifeMs();
            if (strip.isPresent()) {
                int index = Math.min(strip.get().frameCount() - 1, (int) (t * strip.get().frameCount()));
                SpriteDraw.centered(g, strip.get().frame(index), b.x(), b.y(), b.scale());
            } else {
                int r = (int) (10 * b.scale() * (0.5 + t));
                g.setColor(new java.awt.Color(255, 220, 160, (int) (200 * (1 - t))));
                g.fillOval((int) b.x() - r, (int) b.y() - r, 2 * r, 2 * r);
            }
        }
    }
}
