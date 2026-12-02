package com.rivalkeeps.client.ui;

import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.image.BufferedImage;

import com.rivalkeeps.client.render.Animator;
import com.rivalkeeps.client.render.ArtMap;
import com.rivalkeeps.client.render.SpriteDraw;
import com.rivalkeeps.client.render.Theme;
import com.rivalkeeps.shared.Side;
import com.rivalkeeps.shared.TroopType;

/**
 * Two footmen (one blue, one red) that march on the spot beside the title ribbon of the menu screens. They
 * reuse the match's own troop strips. MenuBackdrop owns the timer and asks for a frame by clock time. EDT only.
 */
final class IdleKnights {

    private static final int GROUND_Y = 100;
    private static final int X = 150;

    private IdleKnights() {
    }

    /** The two small areas the knights occupy, so the timer repaints only those, not the whole screen. */
    static Rectangle[] regions(int panelWidth) {
        return new Rectangle[] {new Rectangle(X - 70, 0, 140, GROUND_Y + 8),
            new Rectangle(panelWidth - X - 70, 0, 140, GROUND_Y + 8)};
    }

    static void paint(Graphics2D g, int panelWidth, long ms) {
        ArtMap.UnitArt art = ArtMap.unit(TroopType.FOOTMAN);
        draw(g, Side.A, art, X, ms, false);
        draw(g, Side.B, art, panelWidth - X, ms, true);
    }

    private static void draw(Graphics2D g, Side side, ArtMap.UnitArt art, int x, long ms, boolean flip) {
        Theme.art().strip(ArtMap.unitPath(side, art, true)).ifPresent(s -> {
            BufferedImage frame = s.frame(Animator.frameIndex(ms, art.fps(), s.frameCount()));
            SpriteDraw.standing(g, frame, x, GROUND_Y, 0.85, flip, art.footFromBottom());
        });
    }
}
