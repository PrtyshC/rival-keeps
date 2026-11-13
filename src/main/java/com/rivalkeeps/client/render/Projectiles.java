package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Arrows, bolts and lobbed pots in flight (spec 7.5). They are for show only: the server has already
 * applied the damage when it sends the SHOT event, and the client draws something flying from the shooter to
 * the target for a fraction of a second. Each one follows an arc and turns to face the way it is moving.
 * EDT only.
 */
public final class Projectiles {

    /** How a shot looks: its flight time, how high it arcs, and what is drawn. */
    public enum Style {
        ARROW(230, 26, 0.6), BIG_ARROW(260, 34, 0.9), BOLT(150, 4, 1.2), FIRE(430, 70, 0), SLIME(430, 60, 0),
        STONE(380, 50, 0), RAIN(420, 0, 0.7);

        private final long flightMs;
        private final int arc;
        private final double arrowScale;

        Style(long flightMs, int arc, double arrowScale) {
            this.flightMs = flightMs;
            this.arc = arc;
            this.arrowScale = arrowScale;
        }

        /** The style for a SHOT event's kind field, which is the shooter's tower or troop type. */
        public static Style of(String shooter) {
            return switch (shooter) {
                case "BALLISTA" -> BOLT;
                case "WINDLASS" -> BIG_ARROW;
                case "FIRE_POT" -> FIRE;
                case "CAULDRON" -> SLIME;
                case "BOLAS" -> STONE;
                default -> ARROW;
            };
        }
    }

    /** A shot that has landed, so the caller can add an impact where it hit. */
    public record Landed(Style style, double x, double y) {
    }

    private record Shot(Style style, double fromX, double fromY, double toX, double toY, long startMs) {
    }

    private static final Color FIRE_CORE = new Color(0xFFE08A);
    private static final Color FIRE_GLOW = new Color(0xFF7A1F);
    private static final Color SLIME = new Color(0x8BE05A);
    private static final Color STONE = new Color(0x8A6B4A);

    private final Sprites sprites;
    private final List<Shot> shots = new ArrayList<>();

    public Projectiles(Sprites sprites) {
        this.sprites = sprites;
    }

    public void fire(Style style, double fromX, double fromY, double toX, double toY, long nowMs) {
        shots.add(new Shot(style, fromX, fromY, toX, toY, nowMs));
    }

    /** Removes the shots that have arrived and returns them. Call once per frame, before draw. */
    public List<Landed> land(long nowMs) {
        List<Landed> landed = new ArrayList<>();
        shots.removeIf(shot -> {
            if (nowMs - shot.startMs() < shot.style().flightMs) {
                return false;
            }
            landed.add(new Landed(shot.style(), shot.toX(), shot.toY()));
            return true;
        });
        return landed;
    }

    public int inFlight() {
        return shots.size();
    }

    public void draw(Graphics2D g, long nowMs) {
        Optional<BufferedImage> arrow = sprites.image(ArtMap.ARROW);
        for (Shot shot : shots) {
            double t = Math.max(0, Math.min(1, (nowMs - shot.startMs()) / (double) shot.style().flightMs));
            double x = shot.fromX() + (shot.toX() - shot.fromX()) * t;
            double y = height(shot, t);
            if (shot.style().arrowScale > 0) {
                // The angle comes from where the shot will be a moment later, so it tips over along the arc.
                double ahead = Math.min(1, t + 0.05);
                double angle = Math.atan2(height(shot, ahead) - y,
                        shot.fromX() + (shot.toX() - shot.fromX()) * ahead - x);
                drawArrow(g, arrow, x, y, angle, shot.style().arrowScale);
            } else {
                drawBlob(g, shot.style(), x, y);
            }
        }
    }

    private static double height(Shot shot, double t) {
        return shot.fromY() + (shot.toY() - shot.fromY()) * t - shot.style().arc * 4 * t * (1 - t);
    }

    private static void drawArrow(Graphics2D g, Optional<BufferedImage> arrow, double x, double y, double angle,
            double scale) {
        AffineTransform before = g.getTransform();
        g.translate(x, y);
        g.rotate(angle);
        if (arrow.isPresent()) {
            SpriteDraw.centered(g, arrow.get(), 0, 0, scale);
        } else {
            g.setColor(Theme.INK);
            g.fillRect((int) (-12 * scale), -1, (int) (24 * scale), 3);
        }
        g.setTransform(before);
    }

    private static void drawBlob(Graphics2D g, Style style, double x, double y) {
        Color core = style == Style.FIRE ? FIRE_CORE : style == Style.SLIME ? SLIME : STONE;
        if (style == Style.FIRE) {
            g.setColor(new Color(FIRE_GLOW.getRed(), FIRE_GLOW.getGreen(), FIRE_GLOW.getBlue(), 150));
            g.fillOval((int) x - 10, (int) y - 10, 20, 20);
        }
        g.setColor(Theme.INK);
        g.fillOval((int) x - 6, (int) y - 6, 12, 12);
        g.setColor(core);
        g.fillOval((int) x - 4, (int) y - 4, 8, 8);
    }
}
