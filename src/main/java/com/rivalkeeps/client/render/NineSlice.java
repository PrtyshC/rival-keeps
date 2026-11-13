package com.rivalkeeps.client.render;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Stretches a Tiny Swords panel sheet to any size. The pack draws each panel as a 3 x 3 grid of pieces
 * with empty gaps between them: four corners, four edges and a middle. Corners keep their shape, edges
 * repeat one way, and the middle repeats both ways. A bar sheet has one row, so only its middle column
 * repeats. The pieces are found by scanning for the empty gaps, so no pixel positions are hard-coded.
 * Finished panels are cached by size, because a screen draws the same few panels every frame. EDT only.
 */
public final class NineSlice {

    private static final int OPAQUE_FROM = 8;

    private final BufferedImage sheet;
    private final int[][] columns;
    private final int[][] rows;
    private final Map<String, BufferedImage> rendered = new HashMap<>();

    private NineSlice(BufferedImage sheet, int[][] columns, int[][] rows) {
        this.sheet = sheet;
        this.columns = columns;
        this.rows = rows;
    }

    /** Reads the piece layout from the sheet. It must have 3 columns of pieces, and 1 or 3 rows. */
    public static NineSlice of(BufferedImage sheet) {
        int[][] columns = runs(sheet, true);
        int[][] rows = runs(sheet, false);
        if (columns.length != 3 || (rows.length != 3 && rows.length != 1)) {
            throw new IllegalArgumentException("not a panel sheet: " + columns.length + " x " + rows.length);
        }
        return new NineSlice(sheet, columns, rows);
    }

    /** The stretches of columns (or rows) that hold any visible pixel, as {first, last} pairs. */
    private static int[][] runs(BufferedImage img, boolean alongX) {
        int length = alongX ? img.getWidth() : img.getHeight();
        int across = alongX ? img.getHeight() : img.getWidth();
        List<int[]> found = new ArrayList<>();
        int start = -1;
        for (int i = 0; i <= length; i++) {
            boolean filled = false;
            for (int j = 0; i < length && j < across && !filled; j++) {
                int argb = alongX ? img.getRGB(i, j) : img.getRGB(j, i);
                filled = (argb >>> 24) > OPAQUE_FROM;
            }
            if (filled && start < 0) {
                start = i;
            } else if (!filled && start >= 0) {
                found.add(new int[] {start, i - 1});
                start = -1;
            }
        }
        return found.toArray(new int[0][]);
    }

    /** The panel at this size. scale sets how large the corner pieces are drawn. */
    public BufferedImage render(int width, int height, double scale) {
        return rendered.computeIfAbsent(width + "x" + height + "@" + scale, key -> build(width, height, scale));
    }

    private BufferedImage build(int width, int height, double scale) {
        BufferedImage out = new BufferedImage(Math.max(1, width), Math.max(1, height), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        int[] xs = edges(columns, width, scale);
        int[] ys = rows.length == 1 ? new int[] {0, height} : edges(rows, height, scale);
        for (int r = 0; r < rows.length; r++) {
            for (int c = 0; c < 3; c++) {
                // Middle pieces repeat instead of stretching, so wood grain and paper keep their texture.
                int stepX = c == 1 ? Math.max(1, (int) Math.round((columns[c][1] - columns[c][0] + 1) * scale))
                        : xs[c + 1] - xs[c];
                int stepY = rows.length == 3 && r == 1
                        ? Math.max(1, (int) Math.round((rows[r][1] - rows[r][0] + 1) * scale)) : ys[r + 1] - ys[r];
                g.setClip(xs[c], ys[r], xs[c + 1] - xs[c], ys[r + 1] - ys[r]);
                for (int y = ys[r]; y < ys[r + 1]; y += Math.max(1, stepY)) {
                    for (int x = xs[c]; x < xs[c + 1]; x += Math.max(1, stepX)) {
                        g.drawImage(sheet, x, y, x + stepX, y + stepY,
                                columns[c][0], rows[r][0], columns[c][1] + 1, rows[r][1] + 1, null);
                    }
                }
            }
        }
        g.dispose();
        return out;
    }

    /** Where the three pieces along one axis start and end: fixed ends, and a middle that takes the rest. */
    private static int[] edges(int[][] pieces, int total, double scale) {
        int first = (int) Math.round((pieces[0][1] - pieces[0][0] + 1) * scale);
        int last = (int) Math.round((pieces[2][1] - pieces[2][0] + 1) * scale);
        if (first + last > total) {
            first = total / 2;
            last = total - first;
        }
        return new int[] {0, first, total - last, total};
    }
}
