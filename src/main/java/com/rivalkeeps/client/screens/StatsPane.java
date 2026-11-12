package com.rivalkeeps.client.screens;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;

import javax.swing.JPanel;

import com.rivalkeeps.client.render.Hud;
import com.rivalkeeps.client.ui.Ui;

/**
 * The My Stats tab (spec Phase 9): rating, win rate, best streak, favorite troop and average match
 * length, from one STATS message about the player. EDT only.
 */
final class StatsPane extends JPanel {

    private static final int ROW_H = 28;

    private List<String[]> lines = List.of();

    StatsPane() {
        setOpaque(false);
    }

    /** fields are the STATS message: name, rating, wins, losses, best streak, favorite troop, average ms. */
    void setStats(List<String> fields) {
        int wins = Integer.parseInt(fields.get(2));
        int losses = Integer.parseInt(fields.get(3));
        String troop = fields.get(5);
        lines = List.of(
                new String[] {"Rating", fields.get(1)},
                new String[] {"Rated matches", wins + " won, " + losses + " lost"},
                new String[] {"Win rate", winRate(wins, losses)},
                new String[] {"Best streak", fields.get(4)},
                new String[] {"Favorite troop", troop.isEmpty() ? "none yet" : pretty(troop)},
                new String[] {"Average match", Hud.formatClock(Long.parseLong(fields.get(6)))});
        repaint();
    }

    /** wins * 1.0 / (wins + losses), as a percentage. A player with no rated matches has no rate yet. */
    static String winRate(int wins, int losses) {
        return wins + losses == 0 ? "no rated matches yet" : Math.round(wins * 100.0 / (wins + losses)) + "%";
    }

    /** KNIGHT becomes Knight. */
    static String pretty(String enumName) {
        String lower = enumName.toLowerCase().replace('_', ' ');
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        int y = ROW_H;
        if (lines.isEmpty()) {
            g.setFont(Ui.textFont());
            g.setColor(Ui.TEXT_DIM);
            g.drawString("Loading...", 0, y);
        }
        for (String[] line : lines) {
            g.setFont(Ui.textFont());
            g.setColor(Ui.TEXT_DIM);
            g.drawString(line[0], 0, y);
            g.setFont(Ui.boldFont());
            g.setColor(Ui.TEXT);
            g.drawString(line[1], 190, y);
            y += ROW_H;
        }
        g.dispose();
    }
}
