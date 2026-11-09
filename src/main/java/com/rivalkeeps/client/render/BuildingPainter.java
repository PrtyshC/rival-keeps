package com.rivalkeeps.client.render;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.image.BufferedImage;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.rivalkeeps.server.sim.Arena;
import com.rivalkeeps.server.sim.Castle;
import com.rivalkeeps.server.sim.MatchState;
import com.rivalkeeps.server.sim.Tower;
import com.rivalkeeps.shared.Side;

/**
 * Draws castles, empty tower slots, and the towers, walls and barracks in them. It uses the Tiny Swords
 * sprites when they are present and code-drawn shapes when they are not. Called from
 * GamePanel.paintComponent on the Event Dispatch Thread. Holds no game state between frames.
 */
public final class BuildingPainter {

    /** Scale for every building sprite. The sprites are 2 to 3 times taller than the lane allows at full size. */
    static final double SCALE = 0.5;
    /** Slot and shape size. Matches a Tiny Swords tower at SCALE. */
    static final int BUILDING_W = 64;
    static final int BUILDING_H = 128;

    private static final Color WALL_GREY = new Color(0x8A8F94);
    private static final Color BARRACKS_BROWN = new Color(0x7A5230);
    private static final Color TOWER_STONE = new Color(0xC9BBA0);

    private final Sprites sprites;
    private final Camera camera = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);

    public BuildingPainter(Sprites sprites) {
        this.sprites = sprites;
    }

    public void draw(Graphics2D g, MatchState state) {
        drawSlots(g, state);
        for (Side side : Side.values()) {
            drawCastle(g, state.castle(side), side);
        }
        for (Tower tower : state.towers()) {
            drawTower(g, tower);
        }
    }

    private void drawSlots(Graphics2D g, MatchState state) {
        g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f,
                new float[] {6f, 6f}, 0f));
        for (Side side : Side.values()) {
            Set<Integer> taken = occupiedSlots(state, side);
            for (int slot = 0; slot < Arena.slotCount(); slot++) {
                if (taken.contains(slot)) {
                    continue;
                }
                g.setColor(Palette.of(side).darker());
                int cx = (int) Math.round(camera.screenX(Arena.slotX(side, slot)));
                g.drawRect(cx - BUILDING_W / 2, ScreenLayout.LANE_Y - BUILDING_H, BUILDING_W, BUILDING_H);
            }
        }
        g.setStroke(new BasicStroke(1f));
    }

    private static Set<Integer> occupiedSlots(MatchState state, Side side) {
        return state.towers().stream()
                .filter(t -> t.side() == side)
                .map(Tower::slot)
                .collect(Collectors.toSet());
    }

    private void drawCastle(Graphics2D g, Castle castle, Side side) {
        Optional<BufferedImage> art = sprites.image(ArtMap.buildingPath(side, "Castle.png"));
        if (art.isPresent()) {
            drawCastleSprite(g, castle, side, art.get());
        } else {
            drawCastleShape(g, castle, side);
        }
    }

    private void drawCastleSprite(Graphics2D g, Castle castle, Side side, BufferedImage art) {
        int w = (int) Math.round(art.getWidth() * SCALE);
        int h = (int) Math.round(art.getHeight() * SCALE);
        double leftX = side == Side.A ? camera.screenX(0) : camera.screenX(Arena.LENGTH) - w;
        SpriteDraw.drawBottomLeft(g, art, leftX, ScreenLayout.LANE_Y, SCALE);
        HpBar.draw(g, leftX + w / 2.0, ScreenLayout.LANE_Y - h - 10, 60, castle.hp(), castle.maxHp());
    }

    private void drawCastleShape(Graphics2D g, Castle castle, Side side) {
        double outer = side == Side.A ? 0 : Arena.LENGTH;
        int x1 = (int) Math.round(camera.screenX(Math.min(castle.x(), outer)));
        int x2 = (int) Math.round(camera.screenX(Math.max(castle.x(), outer)));
        int top = ScreenLayout.LANE_Y - 90;
        g.setColor(Palette.of(side));
        g.fillRect(x1, top + 20, x2 - x1, ScreenLayout.LANE_Y + 10 - (top + 20));
        g.setColor(Palette.of(side).darker());
        g.fillPolygon(new Polygon(
                new int[] {x1, (x1 + x2) / 2, x2},
                new int[] {top + 20, top, top + 20}, 3));
        HpBar.draw(g, (x1 + x2) / 2.0, top - 10, 60, castle.hp(), castle.maxHp());
    }

    private void drawTower(Graphics2D g, Tower tower) {
        int cx = (int) Math.round(camera.screenX(tower.x()));
        int top = ScreenLayout.LANE_Y - BUILDING_H;
        if (tower.isWall()) {
            g.setColor(WALL_GREY);
            g.fillRect(cx - BUILDING_W / 2, top + BUILDING_H / 2, BUILDING_W, BUILDING_H / 2);
        } else {
            drawTowerBody(g, tower, cx);
        }
        g.setColor(Palette.TEXT);
        g.drawString(String.valueOf(tower.def().name().charAt(0)), cx - 4, ScreenLayout.LANE_Y - 8);
        HpBar.draw(g, cx, top - 8, BUILDING_W, tower.hp(), tower.maxHp());
    }

    private void drawTowerBody(Graphics2D g, Tower tower, int cx) {
        String file = tower.isBarracks() ? "Barracks.png" : "Tower.png";
        Optional<BufferedImage> art = sprites.image(ArtMap.buildingPath(tower.side(), file));
        if (art.isPresent()) {
            SpriteDraw.drawCentered(g, art.get(), cx, ScreenLayout.LANE_Y, SCALE, false);
        } else if (tower.isBarracks()) {
            g.setColor(BARRACKS_BROWN);
            g.fillRect(cx - BUILDING_W / 2, ScreenLayout.LANE_Y - BUILDING_H, BUILDING_W, BUILDING_H);
        } else {
            g.setColor(TOWER_STONE);
            g.fillRect(cx - BUILDING_W / 2 + 4, ScreenLayout.LANE_Y - BUILDING_H + 8, BUILDING_W - 8,
                    BUILDING_H - 8);
            g.setColor(Palette.of(tower.side()));
            g.fillRect(cx - BUILDING_W / 2 + 4, ScreenLayout.LANE_Y - BUILDING_H, BUILDING_W - 8, 8);
        }
    }
}
