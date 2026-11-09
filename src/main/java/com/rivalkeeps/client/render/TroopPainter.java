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

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.shared.Arena;
import com.rivalkeeps.shared.EntityAction;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.MovementType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.TroopDef;
import com.rivalkeeps.shared.TroopType;

/**
 * Draws every troop with Tiny Swords sprites when present and code-drawn shapes when not, plus a dust puff
 * where a troop died. Walk or attack comes from the server's action field. A troop that vanishes between
 * frames has died. It keeps the last frame's troops, so it is stateful and must only be used on the EDT.
 */
public final class TroopPainter {

    private static final long PUFF_MS = 400;
    /** Scale for unit sprites. A 192 px Tiny Swords frame becomes 96 px, the same height as a tower. */
    static final double UNIT_SCALE = 0.5;

    private final Sprites sprites;
    private final Camera camera = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);
    private Map<Long, Seen> previous = new HashMap<>();
    private final List<Puff> puffs = new ArrayList<>();

    private record Seen(double x, Side side) {
    }

    private record Puff(double screenX, Side side, long startMs) {
    }

    public TroopPainter(Sprites sprites) {
        this.sprites = sprites;
    }

    public void draw(Graphics2D g, Frame frame) {
        Snapshot s = frame.snapshot();
        long now = s.elapsedMs();
        Map<Long, Seen> current = new HashMap<>();
        for (EntityView entity : s.entities()) {
            if (entity.kind() == EntityKind.TROOP) {
                double x = frame.x(entity);
                current.put(entity.id(), new Seen(x, entity.side()));
                drawTroop(g, entity, x, now);
            }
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

    private void drawTroop(Graphics2D g, EntityView entity, double x, long now) {
        TroopType type = TroopType.valueOf(entity.type());
        TroopDef def = Catalog.CONFIG.troops().get(type);
        boolean walking = entity.action() == EntityAction.WALK;
        int cx = (int) Math.round(camera.screenX(x));
        int bob = walking && Animator.frameIndex(now, 8, 2) == 1 ? -2 : 0;
        int baseY = ScreenLayout.LANE_Y + 2 + bob;
        boolean flying = def.movement() == MovementType.AIR;
        if (flying) {
            baseY -= 40;
        }
        Optional<BufferedImage> frame = unitFrame(type, entity.side(), walking, now);
        if (frame.isPresent()) {
            // Wings go behind the body, at shoulder height, so the rider sits on them.
            if (flying) {
                drawWings(g, cx, baseY - SHOULDER_SPRITE, Palette.of(entity.side()), walking, now);
            }
            SpriteDraw.drawCentered(g, frame.get(), cx, baseY, UNIT_SCALE, entity.side() == Side.B);
        } else {
            drawShapes(g, def, entity.side(), cx, baseY, walking, now);
        }
        g.setColor(Palette.TEXT);
        g.drawString(String.valueOf(def.name().charAt(0)), cx - 3, baseY - 26);
        HpBar.draw(g, cx, baseY - 32, 22, entity.hp(), entity.maxHp());
    }

    private Optional<BufferedImage> unitFrame(TroopType type, Side side, boolean walking, long now) {
        return ArtMap.unit(type).flatMap(art -> sprites.strip(ArtMap.unitPath(side, art, walking))
                .map(strip -> strip.frame(Animator.frameIndex(now, art.fps(), strip.frameCount()))));
    }

    private void drawShapes(Graphics2D g, TroopDef def, Side side, int cx, int baseY, boolean walking, long now) {
        Color color = Palette.of(side);
        if (def.movement() == MovementType.SIEGE) {
            drawWagon(g, cx, baseY, color);
        } else if (def.movement() == MovementType.AIR) {
            g.setColor(color);
            drawWings(g, cx, baseY - SHOULDER_SHAPE, color, walking, now);
            g.fillOval(cx - 6, baseY - 8, 12, 9);
        } else {
            drawFootUnit(g, cx, baseY, color, def.armored());
        }
        drawWeapon(g, cx, baseY, Arena.direction(side), color, walking, now);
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

    /** Where a flyer's wings join its body: above the feet, at shoulder height, for each art style. */
    private static final int SHOULDER_SPRITE = 66;
    private static final int SHOULDER_SHAPE = 14;

    /** A pair of wings rooted at the shoulder line, one each side, lifting on the flap. */
    private static void drawWings(Graphics2D g, int cx, int shoulderY, Color color, boolean walking, long now) {
        int flap = walking ? Animator.frameIndex(now, 6, 2) : 0;
        g.setColor(color.brighter());
        for (int side = -1; side <= 1; side += 2) {
            g.fill(new Polygon(
                    new int[] {cx + side * 4, cx + side * 30, cx + side * 22},
                    new int[] {shoulderY + 2, shoulderY - 12 - flap * 4, shoulderY + 8}, 3));
        }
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
