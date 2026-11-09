package com.rivalkeeps.client.render;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.Rectangle;
import java.util.Set;
import java.util.stream.Collectors;

import com.rivalkeeps.server.sim.Arena;
import com.rivalkeeps.server.sim.Castle;
import com.rivalkeeps.server.sim.MatchState;
import com.rivalkeeps.server.sim.Tower;
import com.rivalkeeps.shared.Side;

/**
 * Draws castles, empty tower slots, and the towers, walls and barracks in them. Called from
 * GamePanel.paintComponent on the Event Dispatch Thread. Holds no state between frames.
 */
public final class BuildingPainter {

    private static final int BUILDING_W = 34;
    private static final int BUILDING_H = 44;
    private static final Color WALL_GREY = new Color(0x8A8F94);
    private static final Color BARRACKS_BROWN = new Color(0x7A5230);
    private static final Color TOWER_STONE = new Color(0xC9BBA0);

    private final Camera camera = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);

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
        Rectangle box = new Rectangle(cx - BUILDING_W / 2, top, BUILDING_W, BUILDING_H);
        if (tower.isWall()) {
            g.setColor(WALL_GREY);
            g.fillRect(box.x, box.y + BUILDING_H / 2, box.width, BUILDING_H / 2);
        } else if (tower.isBarracks()) {
            g.setColor(BARRACKS_BROWN);
            g.fillRect(box.x, box.y, box.width, box.height);
        } else {
            g.setColor(TOWER_STONE);
            g.fillRect(box.x + 4, box.y + 8, box.width - 8, box.height - 8);
            g.setColor(Palette.of(tower.side()));
            g.fillRect(box.x + 4, box.y, box.width - 8, 8);
        }
        g.setColor(Palette.TEXT);
        g.drawString(String.valueOf(tower.def().name().charAt(0)), cx - 4, box.y + BUILDING_H - 6);
        HpBar.draw(g, cx, top - 8, BUILDING_W, tower.hp(), tower.maxHp());
    }
}
