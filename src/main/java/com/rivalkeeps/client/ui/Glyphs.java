package com.rivalkeeps.client.ui;

import java.awt.BasicStroke;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;

import javax.swing.Icon;

import com.rivalkeeps.client.render.Theme;

/**
 * Tiny icons drawn with Graphics2D for the icon-only menu buttons, so no image files are needed.
 * Used on the EDT only.
 */
public final class Glyphs {

    private static final int SIZE = 22;

    private Glyphs() {
    }

    private abstract static class Glyph implements Icon {
        @Override
        public void paintIcon(Component c, Graphics graphics, int x, int y) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.translate(x, y);
            g.setColor(c.isEnabled() ? Theme.TEXT : Theme.TEXT_DIM);
            g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            draw(g);
            g.dispose();
        }

        abstract void draw(Graphics2D g);

        @Override
        public int getIconWidth() {
            return SIZE;
        }

        @Override
        public int getIconHeight() {
            return SIZE;
        }
    }

    /** A loudspeaker with two sound waves. */
    public static Icon speaker() {
        return new Glyph() {
            @Override
            void draw(Graphics2D g) {
                g.fill(new Polygon(new int[] {1, 6, 11, 11, 6, 1}, new int[] {8, 8, 3, 19, 14, 14}, 6));
                g.drawArc(8, 6, 7, 10, -60, 120);
                g.drawArc(7, 2, 13, 18, -60, 120);
            }
        };
    }

    /** An open book, for the glossary. */
    public static Icon book() {
        return new Glyph() {
            @Override
            void draw(Graphics2D g) {
                g.drawRect(1, 3, 9, 15);
                g.drawRect(11, 3, 9, 15);
                g.drawLine(3, 8, 8, 8);
                g.drawLine(3, 12, 8, 12);
                g.drawLine(13, 8, 18, 8);
                g.drawLine(13, 12, 18, 12);
            }
        };
    }
}
