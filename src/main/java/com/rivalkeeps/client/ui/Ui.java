package com.rivalkeeps.client.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListModel;
import javax.swing.ListSelectionModel;
import javax.swing.text.JTextComponent;

import com.rivalkeeps.client.audio.Sound;
import com.rivalkeeps.client.render.Theme;

/**
 * The one place that builds Swing widgets for the menu screens (login and lobby). Every screen asks here for
 * its buttons, labels, fields and lists, so the menus share the battle screen's font, colours and Tiny
 * Swords panels, and the whole menu changes look in one file. EDT only.
 */
public final class Ui {

    /** Text colours for things drawn on paper panels. */
    public static final Color TEXT = Theme.INK;
    public static final Color TEXT_DIM = new Color(0x7A6A58);
    public static final Color ACCENT = new Color(0x2F6FA8);
    private static final Color FIELD = new Color(0xFFF8E6);
    private static final Color SELECTED = new Color(0xF2CF7A);

    private Ui() {
    }

    public static Font textFont() {
        return Theme.font(15);
    }

    public static Font boldFont() {
        return Theme.font(16);
    }

    /** A blue Tiny Swords button. It sinks when pressed, goes dark when disabled, and clicks when used. */
    public static JButton button(String text, Runnable onClick) {
        JButton button = new JButton(text) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                Theme.quality(g);
                boolean down = getModel().isArmed() && getModel().isPressed();
                Theme.Panel look = !isEnabled() ? Theme.Panel.DARK : down ? Theme.Panel.BUTTON_DOWN : Theme.Panel.BUTTON;
                Theme.panel(g, look, 0, 0, getWidth(), getHeight(), 0.32);
                Theme.centered(g, getText(), getWidth() / 2, getHeight() / 2 + (down ? 6 : 3), getFont(),
                        isEnabled() ? Theme.TEXT : Theme.TEXT_DIM);
                g.dispose();
            }
        };
        button.setFont(Theme.font(16));
        button.setContentAreaFilled(false);
        button.setBorderPainted(false);
        button.setFocusPainted(false);
        button.setOpaque(false);
        int width = button.getFontMetrics(button.getFont()).stringWidth(text) + 44;
        button.setPreferredSize(new Dimension(Math.max(96, width), 42));
        button.addActionListener(e -> {
            Sound.play("click");
            onClick.run();
        });
        return button;
    }

    public static JLabel label(String text) {
        JLabel label = new JLabel(text);
        label.setFont(textFont());
        label.setForeground(TEXT);
        return label;
    }

    public static JLabel title(String text) {
        JLabel label = new JLabel(text);
        label.setFont(Theme.font(22));
        label.setForeground(TEXT);
        return label;
    }

    public static JTextField field(int columns) {
        return styled(new JTextField(columns));
    }

    public static JPasswordField passwordField(int columns) {
        return styled(new JPasswordField(columns));
    }

    private static <T extends JTextComponent> T styled(T field) {
        field.setFont(Theme.font(17));
        field.setForeground(TEXT);
        field.setBackground(FIELD);
        field.setCaretColor(TEXT);
        field.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(Theme.INK, 2),
                BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        return field;
    }

    public static <T> JList<T> list(ListModel<T> model) {
        JList<T> list = new JList<>(model);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setFont(textFont());
        list.setForeground(TEXT);
        list.setBackground(FIELD);
        list.setSelectionBackground(SELECTED);
        list.setSelectionForeground(TEXT);
        list.setFixedCellHeight(26);
        return list;
    }

    public static JScrollPane scroll(JList<?> list) {
        JScrollPane pane = new JScrollPane(list);
        pane.setBorder(BorderFactory.createLineBorder(Theme.INK, 2));
        return pane;
    }

    /** A see-through container. Menu screens nest these for layout. */
    public static JPanel panel(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setOpaque(false);
        return panel;
    }

    /** A paper card: a container with the pack's parchment drawn behind its contents. */
    public static JPanel paper(LayoutManager layout) {
        JPanel panel = new JPanel(layout) {
            private static final long serialVersionUID = 1L;

            @Override
            protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                Theme.quality(g);
                Theme.panel(g, Theme.Panel.PAPER, 0, 0, getWidth(), getHeight(), 0.55);
                g.dispose();
            }
        };
        panel.setOpaque(false);
        panel.setBorder(BorderFactory.createEmptyBorder(24, 28, 26, 28));
        return panel;
    }
}
