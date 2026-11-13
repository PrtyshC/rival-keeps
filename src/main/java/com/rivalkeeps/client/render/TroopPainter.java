package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.shared.EntityAction;
import com.rivalkeeps.shared.EntityKind;
import com.rivalkeeps.shared.EntityView;
import com.rivalkeeps.shared.MovementType;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TroopDef;
import com.rivalkeeps.shared.TroopType;

/**
 * Draws every troop with its Tiny Swords walk or attack animation (spec Phase 12). Walk or attack comes
 * from the server's action field. Troops stand at slightly different depths on the road, picked from their
 * id, so a crowd reads as a crowd and not as one stacked sprite; they are drawn back to front. Flyers hover
 * with a shadow on the ground under them. Code-drawn shapes stand in when the pack is missing. It holds no
 * state between frames. EDT only.
 */
public final class TroopPainter {

    private static final int DEPTH_ROWS = 6;
    private static final int DEPTH_STEP = 4;
    private static final int FLY_HEIGHT = 52;
    private static final Color SHADOW = new Color(0, 0, 0, 60);

    private final Sprites sprites;
    private final Camera camera = new Camera(ScreenLayout.BATTLE.x, ScreenLayout.BATTLE.width);

    public TroopPainter(Sprites sprites) {
        this.sprites = sprites;
    }

    /** Where a troop's feet are on screen. The same troop always gets the same row, so it never jumps. */
    public static int feetY(long id) {
        return ScreenLayout.LANE_Y + 4 + (int) (id % DEPTH_ROWS) * DEPTH_STEP;
    }

    /** The screen y of the middle of a troop's body, where shots land and sparks fly. */
    public static int chestY(long id, boolean flying) {
        return feetY(id) - 20 - (flying ? FLY_HEIGHT : 0);
    }

    public void draw(Graphics2D g, Frame frame, long nowMs) {
        List<EntityView> troops = new ArrayList<>();
        for (EntityView entity : frame.snapshot().entities()) {
            if (entity.kind() == EntityKind.TROOP) {
                troops.add(entity);
            }
        }
        troops.sort(Comparator.comparingInt(e -> feetY(e.id())));
        for (EntityView troop : troops) {
            drawTroop(g, troop, frame.x(troop), nowMs);
        }
    }

    private void drawTroop(Graphics2D g, EntityView entity, double x, long nowMs) {
        TroopType type = TroopType.valueOf(entity.type());
        TroopDef def = Catalog.CONFIG.troops().get(type);
        boolean walking = entity.action() == EntityAction.WALK;
        boolean flying = def.movement() == MovementType.AIR;
        int cx = (int) Math.round(camera.screenX(x));
        int ground = feetY(entity.id());
        g.setColor(SHADOW);
        g.fillOval(cx - 13, ground - 5, 26, 9);
        // Each flyer bobs on its own phase, so a flock does not move as one block.
        int feet = flying ? ground - FLY_HEIGHT + (int) (5 * Math.sin(nowMs / 260.0 + entity.id())) : ground;
        ArtMap.UnitArt art = ArtMap.unit(type);
        // Animations start at a different frame per troop, so a line of militia does not march in step.
        long clock = nowMs + entity.id() * 137;
        Optional<BufferedImage> image = sprites.strip(ArtMap.unitPath(entity.side(), art, walking))
                .map(strip -> strip.frame(Animator.frameIndex(clock, art.fps(), strip.frameCount())));
        if (flying) {
            drawWings(g, cx, feet - 30, Theme.of(entity.side()), clock);
        }
        if (image.isPresent()) {
            SpriteDraw.standing(g, image.get(), cx, feet, art.scale(), entity.side() == Side.B,
                    art.footFromBottom());
        } else {
            g.setColor(Theme.of(entity.side()));
            g.fillRoundRect(cx - 7, feet - 26, 14, 26, 6, 6);
        }
        if (entity.hp() < entity.maxHp()) {
            HpBar.draw(g, cx, feet - (int) (96 * art.scale()) - 4, 26, entity.hp(), entity.maxHp());
        }
    }

    /** A pair of feathered wings behind the rider, beating about three times a second. */
    private static void drawWings(Graphics2D g, int cx, int shoulderY, Color color, long clock) {
        double beat = Math.sin(clock / 55.0);
        int lift = (int) (14 * beat);
        for (int side = -1; side <= 1; side += 2) {
            Polygon wing = new Polygon(
                    new int[] {cx + side * 3, cx + side * 20, cx + side * 38, cx + side * 30, cx + side * 16},
                    new int[] {shoulderY + 4, shoulderY - 10 - lift, shoulderY - 4 - lift, shoulderY + 8,
                        shoulderY + 12}, 5);
            g.setColor(Theme.INK);
            g.fillPolygon(wing);
            wing.translate(0, -2);
            g.setColor(new Color(0xF4EEDC));
            g.fillPolygon(wing);
            g.setColor(color);
            g.fillPolygon(new int[] {cx + side * 3, cx + side * 14, cx + side * 12},
                    new int[] {shoulderY + 2, shoulderY - 5 - lift / 2, shoulderY + 8}, 3);
        }
    }
}
