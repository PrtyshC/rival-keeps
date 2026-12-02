package com.rivalkeeps.client.tutorial;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Area;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.List;

import com.rivalkeeps.client.ClientMain;
import com.rivalkeeps.client.render.Theme;
import com.rivalkeeps.client.ui.Ui;

/**
 * The drawing and the box placement for the tutorial overlay: the dimmed screen with its spotlight holes,
 * the pulsing outline, the paper text box, the small free-play tip and the yes/no card, all in the game's
 * own Theme panels and font. It holds no state; the overlay passes everything in. Swing thread only.
 */
final class TutorialPainter {

    static final Font BODY = Theme.font(18);
    static final int PAD = 22;
    static final int LINE = 24;
    private static final int GAP = 12;
    private static final int ROUND = 18;

    private TutorialPainter() {
    }

    /** Dims the whole window, leaving each spotlight rectangle bright. No spotlight dims everything. */
    static void dim(Graphics2D g, List<Rectangle> lit) {
        Area shade = new Area(new Rectangle(0, 0, ClientMain.WIDTH, ClientMain.HEIGHT));
        for (Rectangle r : lit) {
            shade.subtract(new Area(new RoundRectangle2D.Double(r.x, r.y, r.width, r.height, ROUND, ROUND)));
        }
        g.setColor(Theme.SHADE);
        g.fill(shade);
    }

    static void outline(Graphics2D g, List<Rectangle> lit) {
        int alpha = 200 + (int) (55 * Math.sin(System.currentTimeMillis() / 220.0));
        g.setColor(new Color(255, 210, 63, alpha));
        g.setStroke(new BasicStroke(4f));
        for (Rectangle r : lit) {
            g.drawRoundRect(r.x, r.y, r.width, r.height, ROUND, ROUND);
        }
    }

    /** The paper box: the "Step n of N" label, the wrapped text, and a hint line when there is one. */
    static void box(Graphics2D g, Rectangle box, String label, List<String> lines, String hint) {
        Theme.panel(g, Theme.Panel.PAPER, box.x, box.y, box.width, box.height, 0.55);
        g.setFont(Theme.font(14));
        g.setColor(Ui.TEXT_DIM);
        g.drawString(label, box.x + PAD, box.y + PAD + 6);
        int y = lines(g, box, box.y + PAD + 32, lines);
        if (!hint.isEmpty()) {
            // The hint is one line under the box height maths, so a long one shrinks instead of being cut off.
            int size = 15;
            g.setFont(Theme.font(size));
            while (size > 11 && g.getFontMetrics().stringWidth(hint) > box.width - 2 * PAD) {
                g.setFont(Theme.font(--size));
            }
            g.setColor(Ui.ACCENT);
            g.drawString(hint, box.x + PAD, y + 4);
        }
    }

    /** The yes/no card: paper, a blue ribbon with the title, and the wrapped question. */
    static void modal(Graphics2D g, Rectangle box, String title, List<String> lines) {
        Theme.panel(g, Theme.Panel.PAPER, box.x, box.y, box.width, box.height, 0.55);
        Theme.ribbon(g, Theme.Ribbon.BLUE, box.x - 24, box.y - 26, box.width + 48, 70);
        Theme.centered(g, title, box.x + box.width / 2, box.y + 20, Theme.font(26), Theme.TEXT);
        lines(g, box, box.y + PAD + 44, lines);
    }

    static void tip(Graphics2D g, Rectangle at, String text) {
        Theme.panel(g, Theme.Panel.WOOD, at.x, at.y, at.width, at.height, 0.3);
        Theme.centered(g, text, at.x + at.width / 2, at.y + 22, Theme.font(15), Theme.TEXT);
    }

    /** Draws the lines and returns the baseline below the last one. */
    private static int lines(Graphics2D g, Rectangle box, int firstBaseline, List<String> lines) {
        g.setFont(BODY);
        g.setColor(Theme.INK);
        int y = firstBaseline;
        for (String line : lines) {
            g.drawString(line, box.x + PAD, y);
            y += LINE;
        }
        return y;
    }

    /** Breaks text into lines that fit a pixel width. */
    static List<String> wrap(FontMetrics fm, String body, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : body.split(" ")) {
            if (line.length() > 0 && fm.stringWidth(line + " " + word) > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            line.append(line.length() == 0 ? "" : " ").append(word);
        }
        if (line.length() > 0) {
            lines.add(line.toString());
        }
        return lines;
    }

    /** The first corner or edge of the window where a w x h box fits without touching a spotlight or the Skip button. */
    static Rectangle clearSpot(List<Rectangle> lit, Rectangle skip, int w, int h) {
        int right = ClientMain.WIDTH - GAP - w;
        int[][] places = {{340, 100}, {right, 100}, {170, 100}, {340, 345}, {right, 345}, {GAP, 345},
                {GAP, 480}, {right, 480}, {340, 480}};
        List<Rectangle> keepClear = new ArrayList<>();
        for (Rectangle r : lit) {
            Rectangle padded = new Rectangle(r);
            padded.grow(GAP, GAP);
            keepClear.add(padded);
        }
        keepClear.add(skip);
        for (int[] place : places) {
            Rectangle candidate = new Rectangle(place[0], place[1], w, h);
            if (candidate.y + h <= ClientMain.HEIGHT - GAP && keepClear.stream().noneMatch(candidate::intersects)) {
                return candidate;
            }
        }
        return new Rectangle(places[0][0], places[0][1], w, h);
    }
}
