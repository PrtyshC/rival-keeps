package com.rivalkeeps.client.screens;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JPanel;

import com.rivalkeeps.client.ui.Ui;

/**
 * The Leaderboard tab (spec Phase 9): the top 20 players by rating, drawn as a small table. The rows come
 * from one LEADERBOARD message, asked for each time the tab is opened. The player's own row is highlighted.
 * EDT only.
 */
final class RankPane extends JPanel {

    private record Row(String rank, String name, String rating, String wins, String losses) {
    }

    private static final int ROW_H = 22;
    private static final int[] COLUMN_X = {0, 50, 250, 340, 410};
    private static final String[] HEADINGS = {"#", "Player", "Rating", "Wins", "Losses"};

    private final List<Row> rows = new ArrayList<>();
    private String myName = "";
    private boolean loaded;

    RankPane() {
        setOpaque(false);
    }

    void myName(String name) {
        myName = name;
    }

    /** "rank,name,rating,wins,losses" items separated by ";". An empty list means nobody has registered. */
    void setRows(String list) {
        rows.clear();
        loaded = true;
        if (!list.isEmpty()) {
            for (String item : list.split(";")) {
                String[] p = item.split(",");
                if (p.length != 5) {
                    throw new IllegalArgumentException("bad leaderboard entry: " + item);
                }
                rows.add(new Row(p[0], p[1], p[2], p[3], p[4]));
            }
        }
        repaint();
    }

    int rowCount() {
        return rows.size();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int y = ROW_H;
        g.setFont(Ui.boldFont());
        g.setColor(Ui.TEXT_DIM);
        drawRow(g, y, HEADINGS);
        g.setFont(Ui.textFont());
        if (!loaded) {
            g.drawString("Loading...", 0, y + ROW_H);
        }
        for (Row row : rows) {
            y += ROW_H;
            boolean me = row.name().equals(myName);
            g.setFont(me ? Ui.boldFont() : Ui.textFont());
            g.setColor(me ? Ui.ACCENT : Ui.TEXT);
            drawRow(g, y, new String[] {row.rank(), row.name(), row.rating(), row.wins(), row.losses()});
        }
        g.dispose();
    }

    private static void drawRow(Graphics2D g, int y, String[] cells) {
        for (int i = 0; i < cells.length; i++) {
            g.drawString(cells[i], COLUMN_X[i], y);
        }
    }
}
