package com.rivalkeeps.client.render;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Short texts that rise and fade: "+28" where gold dropped, "RALLY!" when a power is used (spec 4.6).
 * A text pops a little larger for its first moments, so the eye catches it. EDT only.
 */
public final class FloatingText {

    private static final long LIFE_MS = 1300;
    private static final int RISE = 46;

    private record Item(String text, double x, double y, Color color, int size, long startMs) {
    }

    private final List<Item> items = new ArrayList<>();

    public void add(String text, double x, double y, Color color, int size, long nowMs) {
        items.add(new Item(text, x, y, color, size, nowMs));
    }

    public int count() {
        return items.size();
    }

    public void draw(Graphics2D g, long nowMs) {
        items.removeIf(item -> nowMs - item.startMs() > LIFE_MS);
        Composite before = g.getComposite();
        for (Item item : items) {
            double t = (nowMs - item.startMs()) / (double) LIFE_MS;
            float alpha = (float) Math.max(0, Math.min(1, (1 - t) * 2.5));
            // Ease out: fast at first, then slowing, like something tossed upward.
            double rise = RISE * (1 - (1 - t) * (1 - t));
            int size = t < 0.12 ? (int) (item.size() * (1.35 - t * 2.9)) : item.size();
            g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
            Theme.centered(g, item.text(), (int) item.x(), (int) (item.y() - rise), Theme.font(size), item.color());
        }
        g.setComposite(before);
    }
}
