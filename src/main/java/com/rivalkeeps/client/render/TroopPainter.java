package com.rivalkeeps.client.render;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.rivalkeeps.server.sim.Arena;
import com.rivalkeeps.server.sim.MatchState;
import com.rivalkeeps.server.sim.Troop;
import com.rivalkeeps.shared.MovementType;
import com.rivalkeeps.shared.Side;

/**
 * Draws every troop, with Tiny Swords sprites when present and code-drawn shapes when not, plus a short
 * puff where a troop died. Walking is detected by comparing each troop's x with the last frame; a troop
 * that stays still plays its attack animation, because the rules stop a troop only when something is in
 * range. It keeps the last frame's troops, so it is stateful and must only be used from the EDT.
 */
public final class TroopPainter {

    private static final long PUFF_MS = 400;
    private static final double MOVE_EPSILON = 0.01;
    /** Scale for unit sprites. A 192 px Tiny Swords frame becomes 96 px, the same height as a tower. */
    static final double UNIT_SCALE = 0.5;

    private final Sprites sprites;
    private final Camera camera = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);
    private Map<Long, Seen> previous = new HashMap<>();
    private final List<Puff> puffs = new ArrayList<>();

    private record Seen(double x, Side side, boolean walking) {
    }

    private record Puff(double screenX, Side side, long startMs) {
    }

    public TroopPainter(Sprites sprites) {
        this.sprites = sprites;
    }

    public void draw(Graphics2D g, MatchState state) {
        long now = state.elapsedMs();
        Map<Long, Seen> current = new HashMap<>();
        for (Troop troop : state.troops()) {
            Seen before = previous.get(troop.id());
            boolean walking = before == null || Math.abs(before.x() - troop.x()) > MOVE_EPSILON;
            current.put(troop.id(), new Seen(troop.x(), troop.side(), walking));
            drawTroop(g, troop, walking, now);
        }
        for (Map.Entry<Long, Seen> gone : previous.entrySet()) {
            if (!current.containsKey(gone.getKey())) {
                Seen seen = gone.getValue();
                puffs.add(new Puff(camera.screenX(seen.x()), seen.side(), now));
            }
        }
        previous = current;
        drawPuffs(g, now);
    }

    private void drawTroop(Graphics2D g, Troop troop, boolean walking, long now) {
        int cx = (int) Math.round(camera.screenX(troop.x()));
        int bob = walking && Animator.frameIndex(now, 8, 2) == 1 ? -2 : 0;
        int baseY = ScreenLayout.LANE_Y + 2 + bob;
        if (troop.movement() == MovementType.AIR) {
            baseY -= 40;
        }
        Optional<BufferedImage> frame = unitFrame(troop, walking, now);
        if (frame.isPresent()) {
            SpriteDraw.drawCentered(g, frame.get(), cx, baseY, UNIT_SCALE, troop.side() == Side.B);
            if (troop.movement() == MovementType.AIR) {
                drawWings(g, cx, baseY, Palette.of(troop.side()), walking, now);
            }
        } else {
            drawShapes(g, troop, cx, baseY, walking, now);
        }
        g.setColor(Palette.TEXT);
        g.drawString(String.valueOf(troop.def().name().charAt(0)), cx - 3, baseY - 26);
        HpBar.draw(g, cx, baseY - 32, 22, troop.hp(), troop.maxHp());
    }

    private Optional<BufferedImage> unitFrame(Troop troop, boolean walking, long now) {
        return ArtMap.unit(troop.def().id()).flatMap(art -> {
            String path = ArtMap.unitPath(troop.side(), art, walking);
            return sprites.strip(path).map(strip -> strip.frame(
                    Animator.frameIndex(now, art.fps(), strip.frameCount())));
        });
    }

    private void drawShapes(Graphics2D g, Troop troop, int cx, int baseY, boolean walking, long now) {
        Color color = Palette.of(troop.side());
        if (troop.movement() == MovementType.SIEGE) {
            drawWagon(g, cx, baseY, color);
        } else if (troop.movement() == MovementType.AIR) {
            g.setColor(color);
            g.fillOval(cx - 6, baseY - 8, 12, 9);
            drawWings(g, cx, baseY, color, walking, now);
        } else {
            drawFootUnit(g, cx, baseY, color, troop.def().armored());
        }
        drawWeapon(g, cx, baseY, Arena.direction(troop.side()), color, walking, now);
    }

    private static void drawFootUnit(Graphics2D g, int cx, int baseY, Color color, boolean armored) {
        g.setColor(color);
        g.fillRect(cx - 5, baseY - 16, 10, 16);
        g.setColor(armored ? new Color(0x9EA7B3) : new Color(0xE3C29A));
        g.fillOval(cx - 4, baseY - 24, 8, 8);
        if (armored) {
            g.setColor(new Color(0x5A6270));
            g.fillRect(cx - 5, baseY - 16, 10, 3);
        }
    }

    private static void drawWagon(Graphics2D g, int cx, int baseY, Color color) {
        g.setColor(color);
        g.fillRect(cx - 11, baseY - 14, 22, 10);
        g.setColor(Color.DARK_GRAY);
        g.fillOval(cx - 10, baseY - 4, 7, 7);
        g.fillOval(cx + 3, baseY - 4, 7, 7);
    }

    private static void drawWings(Graphics2D g, int cx, int baseY, Color color, boolean walking, long now) {
        int flap = walking ? Animator.frameIndex(now, 6, 2) : 0;
        g.setColor(color.brighter());
        g.fill(new Polygon(new int[] {cx - 2, cx - 12, cx - 4},
                new int[] {baseY - 6, baseY - 14 - flap * 4, baseY - 2}, 3));
        g.fill(new Polygon(new int[] {cx + 2, cx + 12, cx + 4},
                new int[] {baseY - 6, baseY - 14 - flap * 4, baseY - 2}, 3));
    }

    private static void drawWeapon(Graphics2D g, int cx, int baseY, int dir, Color color,
            boolean walking, long now) {
        g.setStroke(new BasicStroke(2f));
        g.setColor(color.darker());
        int handX = cx + dir * 4;
        int tipX = cx + dir * 14;
        int tipY = walking ? baseY - 10 : baseY - 18 + Animator.frameIndex(now, 4, 2) * 8;
        g.drawLine(handX, baseY - 10, tipX, tipY);
        g.setStroke(new BasicStroke(1f));
    }

    private void drawPuffs(Graphics2D g, long now) {
        puffs.removeIf(p -> now - p.startMs() > PUFF_MS);
        Optional<SpriteStrip> dust = sprites.strip(ArtMap.DUST);
        for (Puff puff : puffs) {
            long age = now - puff.startMs();
            if (dust.isPresent()) {
                SpriteStrip strip = dust.get();
                int index = (int) (age * strip.frameCount() / PUFF_MS);
                SpriteDraw.drawCentered(g, strip.frame(index), puff.screenX(), ScreenLayout.LANE_Y + 10, 1.0,
                        false);
            } else {
                drawCirclePuff(g, puff, age);
            }
        }
    }

    private static void drawCirclePuff(Graphics2D g, Puff puff, long age) {
        int alpha = (int) (200 * (1 - age / (double) PUFF_MS));
        Color c = Palette.of(puff.side());
        g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, alpha)));
        int r = (int) (6 + 10 * age / (double) PUFF_MS);
        int x = (int) Math.round(puff.screenX());
        g.fillOval(x - r, ScreenLayout.LANE_Y - r, 2 * r, 2 * r);
    }
}
