package com.rivalkeeps.client.ui;

import java.awt.Color;
import java.awt.Font;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.ListModel;
import javax.swing.ListSelectionModel;

/**
 * The one place that builds Swing widgets for the menu screens (login and lobby). Every screen asks here for
 * its buttons, labels, fields and lists, so the whole menu changes look in one file. EDT only.
 */
public final class Ui {

    public static final Color TEXT = new Color(0x2B2B2B);
    public static final Color TEXT_DIM = new Color(0x6E6E6E);
    public static final Color ACCENT = new Color(0x3A6EA5);

    private Ui() {
    }

    public static Font textFont() {
        return new Font(Font.SANS_SERIF, Font.PLAIN, 14);
    }

    public static Font boldFont() {
        return new Font(Font.SANS_SERIF, Font.BOLD, 14);
    }

    public static JButton button(String text, Runnable onClick) {
        JButton button = new JButton(text);
        button.addActionListener(e -> onClick.run());
        return button;
    }

    public static JLabel label(String text) {
        return new JLabel(text);
    }

    public static JLabel title(String text) {
        return new JLabel(text);
    }

    public static JTextField field(int columns) {
        return new JTextField(columns);
    }

    public static JPasswordField passwordField(int columns) {
        return new JPasswordField(columns);
    }

    public static <T> JList<T> list(ListModel<T> model) {
        JList<T> list = new JList<>(model);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        return list;
    }

    public static JScrollPane scroll(JList<?> list) {
        return new JScrollPane(list);
    }

    /** A plain container. Menu screens nest these for layout. */
    public static JPanel panel(java.awt.LayoutManager layout) {
        return new JPanel(layout);
    }
}
