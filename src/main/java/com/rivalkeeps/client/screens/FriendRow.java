package com.rivalkeeps.client.screens;

import java.awt.Color;
import java.awt.Component;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;

import javax.swing.DefaultListCellRenderer;
import javax.swing.Icon;
import javax.swing.JList;

/**
 * Draws one friend in the list: a status dot (green online, orange in a match, yellow busy, grey offline),
 * then the name, rating and status in words. EDT only.
 */
final class FriendRow extends DefaultListCellRenderer {

    private static final long serialVersionUID = 1L;
    private static final Color ONLINE = new Color(0x4CAF50);
    private static final Color IN_MATCH = new Color(0xE8843A);
    private static final Color BUSY = new Color(0xE8B33A);
    private static final Color OFFLINE = new Color(0x8A8F94);

    /** A filled circle in the status colour. */
    private record Dot(Color color) implements Icon {
        @Override
        public void paintIcon(Component c, Graphics g, int x, int y) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(color);
            g2.fillOval(x + 1, y + 1, 10, 10);
            g2.setColor(color.darker());
            g2.drawOval(x + 1, y + 1, 10, 10);
            g2.dispose();
        }

        @Override
        public int getIconWidth() {
            return 14;
        }

        @Override
        public int getIconHeight() {
            return 12;
        }
    }

    @Override
    public Component getListCellRendererComponent(JList<?> list, Object value, int index, boolean selected,
            boolean focused) {
        super.getListCellRendererComponent(list, value, index, selected, focused);
        Friend friend = (Friend) value;
        setText(friend.name() + "   " + friend.rating() + "   " + friend.statusText());
        setIcon(new Dot(colorOf(friend)));
        setIconTextGap(8);
        return this;
    }

    static Color colorOf(Friend friend) {
        return switch (friend.status()) {
            case "LOBBY" -> ONLINE;
            case "IN_MATCH" -> IN_MATCH;
            case "QUEUED", "CHALLENGING" -> BUSY;
            default -> OFFLINE;
        };
    }
}
