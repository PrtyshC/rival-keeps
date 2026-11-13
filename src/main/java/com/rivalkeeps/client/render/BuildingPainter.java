package com.rivalkeeps.client.render;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.shared.Arena;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.Snapshot;
import com.rivalkeeps.shared.TowerType;

/**
 * Draws castles, empty tower slots, and the towers, walls and barracks in them, all from the Tiny Swords
 * pack. Each tower type has its own building and a name tag, so a glance tells them apart. A castle that is
 * losing burns, which is the loudest signal on the field. Code-drawn shapes stand in when the pack is
 * missing. Called from GamePanel.paintComponent on the Event Dispatch Thread. Holds no game state.
 */
public final class BuildingPainter {

    /** The clickable size of a slot, and the size of a stand-in shape. */
    public static final int BUILDING_W = 64;
    public static final int BUILDING_H = 128;
    /** Buildings stand a little behind the road, so troops walk in front of them. */
    public static final int GROUND_Y = ScreenLayout.LANE_Y - 8;

    private static final double CASTLE_SCALE = 0.56;
    private static final int CASTLE_INSET = 74;
    private static final Color SLOT = new Color(0, 0, 0, 55);
    private static final Color FUMES = new Color(0x8BE05A);

    private final Sprites sprites;
    private final Camera camera = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);

    public BuildingPainter(Sprites sprites) {
        this.sprites = sprites;
    }

    /**
     * buildSide is the side whose empty slots should glow because that player has picked a tower to place,
     * or null. nowMs drives the fire, fumes and glow animations.
     */
    public void draw(Graphics2D g, Frame frame, Side buildSide, long nowMs) {
        Snapshot s = frame.snapshot();
        drawSlots(g, s, buildSide, nowMs);
        drawCastle(g, Side.A, s.castleAHp(), s.castleAMax(), nowMs);
        drawCastle(g, Side.B, s.castleBHp(), s.castleBMax(), nowMs);
        for (EntityView entity : s.entities()) {
            if (entity.kind() == EntityKind.BUILDING) {
                drawBuilding(g, entity, nowMs);
            }
        }
    }

    private void drawSlots(Graphics2D g, Snapshot s, Side buildSide, long nowMs) {
        for (Side side : Side.values()) {
            Set<Integer> taken = occupiedSlots(s, side);
            for (int slot = 0; slot < Arena.slotCount(); slot++) {
                if (taken.contains(slot)) {
                    continue;
                }
                int cx = (int) Math.round(camera.screenX(Arena.slotX(side, slot)));
                g.setColor(SLOT);
                g.fillOval(cx - 30, GROUND_Y - 12, 60, 22);
                if (side == buildSide) {
                    // A slow pulse says "click here" without pulling the eye off the fight.
                    int alpha = 120 + (int) (100 * Math.sin(nowMs / 180.0));
                    g.setColor(new Color(255, 210, 63, Math.max(0, alpha)));
                    g.setStroke(new BasicStroke(3f));
                    g.drawOval(cx - 30, GROUND_Y - 12, 60, 22);
                    g.setStroke(new BasicStroke(1f));
                    Theme.centered(g, "+", cx, GROUND_Y + 6, Theme.font(22), Theme.GOLD);
                }
            }
        }
    }

    /** The slot of this side under a click, empty or not, or -1. */
    public static int slotUnder(Camera camera, Side side, int x, int y) {
        for (int slot = 0; slot < Arena.slotCount(); slot++) {
            int cx = (int) Math.round(camera.screenX(Arena.slotX(side, slot)));
            if (Math.abs(x - cx) <= BUILDING_W / 2 && y >= GROUND_Y - BUILDING_H && y <= GROUND_Y + 22) {
                return slot;
            }
        }
        return -1;
    }

    /** The slots of one side that hold a building. */
    public static Set<Integer> occupiedSlots(Snapshot s, Side side) {
        return s.entities().stream()
                .filter(e -> e.kind() == EntityKind.BUILDING && e.side() == side)
                .map(e -> Arena.slotAt(side, e.x()))
                .collect(Collectors.toSet());
    }

    /** The screen x of the middle of a castle. Effects aim here. */
    public static double castleCenterX(Camera camera, Side side) {
        return side == Side.A ? camera.screenX(0) + CASTLE_INSET : camera.screenX(Arena.LENGTH) - CASTLE_INSET;
    }

    private void drawCastle(Graphics2D g, Side side, int hp, int maxHp, long nowMs) {
        double cx = castleCenterX(camera, side);
        Optional<BufferedImage> art = sprites.image(ArtMap.buildingPath(side, "Castle.png"));
        if (art.isPresent()) {
            SpriteDraw.standing(g, art.get(), cx, GROUND_Y + 6, CASTLE_SCALE, false, 7);
        } else {
            g.setColor(Palette.of(side));
            g.fillRect((int) cx - 44, GROUND_Y - 90, 88, 96);
        }
        double health = maxHp <= 0 ? 0 : hp / (double) maxHp;
        // Fires break out as the castle weakens: one below 60%, three below 30%.
        if (health < 0.6) {
            drawFire(g, cx - 18, GROUND_Y - 62, 1.6, nowMs);
        }
        if (health < 0.3) {
            drawFire(g, cx + 30, GROUND_Y - 78, 2.0, nowMs + 300);
            drawFire(g, cx - 46, GROUND_Y - 40, 1.4, nowMs + 600);
        }
        HpBar.draw(g, cx, GROUND_Y - 128, 96, hp, maxHp);
    }

    private void drawFire(Graphics2D g, double x, double baseY, double scale, long nowMs) {
        Optional<SpriteStrip> fire = sprites.strip(ArtMap.FIRE);
        if (fire.isPresent()) {
            int index = Animator.frameIndex(nowMs, 12, fire.get().frameCount() - 3);
            SpriteDraw.standing(g, fire.get().frame(index), x, baseY, scale, false, 0);
        } else {
            g.setColor(new Color(0xFF8A2A));
            g.fillOval((int) x - 5, (int) baseY - 14, 10, 14);
        }
    }

    private void drawBuilding(Graphics2D g, EntityView building, long nowMs) {
        TowerType type = TowerType.valueOf(building.type());
        int cx = (int) Math.round(camera.screenX(building.x()));
        int top = type == TowerType.WALL ? drawWall(g, cx) : drawBody(g, building.side(), type, cx);
        if (type == TowerType.FIRE_POT) {
            drawFire(g, cx, top + 30, 1.5, nowMs + building.id() * 131);
        } else if (type == TowerType.CAULDRON) {
            drawFumes(g, cx, top + 10, nowMs + building.id() * 131);
        }
        if (building.hp() < building.maxHp() * 0.35) {
            drawFire(g, cx + 12, GROUND_Y - 30, 1.2, nowMs + building.id() * 71);
        }
        Theme.centered(g, shortName(type), cx, top - 10, Theme.font(11), Theme.TEXT);
        HpBar.draw(g, cx, top - 6, 46, building.hp(), building.maxHp());
    }

    /** Draws the building and returns the y of its roof, where the name tag and health bar go. */
    private int drawBody(Graphics2D g, Side side, TowerType type, int cx) {
        ArtMap.BuildingArt art = ArtMap.building(type);
        Optional<BufferedImage> image = sprites.image(ArtMap.buildingPath(side, art.file()));
        if (image.isPresent()) {
            SpriteDraw.standing(g, image.get(), cx, GROUND_Y, art.scale(), false, art.footFromBottom());
            return GROUND_Y - (int) ((image.get().getHeight() - art.footFromBottom() - 44) * art.scale());
        }
        g.setColor(Palette.of(side));
        g.fillRect(cx - BUILDING_W / 2 + 6, GROUND_Y - 84, BUILDING_W - 12, 84);
        return GROUND_Y - 84;
    }

    /** A Stone Wall is a heap of the pack's rocks: wide and low, so it reads as a barrier, not a tower. */
    private int drawWall(Graphics2D g, int cx) {
        boolean drawn = false;
        int[][] stones = {{-16, -18, 4}, {14, -18, 2}, {-22, 0, 3}, {0, 2, 4}, {22, 0, 1}};
        for (int[] stone : stones) {
            Optional<BufferedImage> rock = sprites.image(ArtMap.rock(stone[2]));
            if (rock.isPresent()) {
                SpriteDraw.standing(g, rock.get(), cx + stone[0], GROUND_Y + 6 + stone[1], 0.85, false, 8);
                drawn = true;
            }
        }
        if (!drawn) {
            g.setColor(new Color(0x8A8F94));
            g.fillRect(cx - BUILDING_W / 2, GROUND_Y - 44, BUILDING_W, 50);
        }
        return GROUND_Y - 52;
    }

    /** Green bubbles rising from the Cauldron's roof. */
    private static void drawFumes(Graphics2D g, int cx, int topY, long nowMs) {
        for (int i = 0; i < 4; i++) {
            double phase = ((nowMs / 900.0) + i * 0.25) % 1.0;
            int size = 5 + (int) (6 * phase);
            int alpha = (int) (200 * (1 - phase));
            g.setColor(new Color(FUMES.getRed(), FUMES.getGreen(), FUMES.getBlue(), alpha));
            g.fillOval(cx - 12 + i * 7 - size / 2, topY - (int) (26 * phase), size, size);
        }
    }

    /** The first word of the tower's name from the database, which is how players say it. */
    static String shortName(TowerType type) {
        String name = Catalog.CONFIG.towers().get(type).name();
        return type == TowerType.ARROW_TOWER ? "Archers" : name.replace(" Tower", "");
    }
}
