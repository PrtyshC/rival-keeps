package com.rivalkeeps.client.ui;

import java.awt.Component;
import java.awt.FlowLayout;
import java.awt.GridLayout;

import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

import com.rivalkeeps.client.audio.Sound;

/**
 * The sound and music volume controls, shared by the lobby's Sound dialog and the in-battle Esc menu, so
 * both change the same saved levels in the same way. The Swing rows are for the lobby; the in-battle menu
 * draws its own buttons and only reuses {@link #change} and {@link #levelText}. Swing thread only.
 */
public final class VolumeRows {

    private VolumeRows() {
    }

    /** Raises or lowers one volume by a step (Sound clamps it to 0 to 10). Effects give a click to hear it. */
    public static void change(boolean music, int by) {
        if (music) {
            Sound.musicLevel(Sound.musicLevel() + by);
        } else {
            Sound.effectsLevel(Sound.effectsLevel() + by);
            Sound.play("coin");
        }
    }

    public static String levelText(int level) {
        return level == 0 ? "off" : Integer.toString(level);
    }

    /** Opens a small modal box with both rows. */
    public static void showDialog(Component parent) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), "Sound", JDialog.DEFAULT_MODALITY_TYPE);
        JPanel rows = Ui.paper(new GridLayout(3, 1, 0, 8));
        rows.add(row("Sound", false));
        rows.add(row("Music", true));
        rows.add(Ui.button("Close", dialog::dispose));
        dialog.setContentPane(rows);
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }

    private static JPanel row(String name, boolean music) {
        JPanel row = Ui.panel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        JLabel level = Ui.label(levelText(music ? Sound.musicLevel() : Sound.effectsLevel()));
        row.add(Ui.label(name));
        row.add(Ui.button("-", () -> {
            change(music, -1);
            level.setText(levelText(music ? Sound.musicLevel() : Sound.effectsLevel()));
        }));
        row.add(level);
        row.add(Ui.button("+", () -> {
            change(music, 1);
            level.setText(levelText(music ? Sound.musicLevel() : Sound.effectsLevel()));
        }));
        return row;
    }
}
