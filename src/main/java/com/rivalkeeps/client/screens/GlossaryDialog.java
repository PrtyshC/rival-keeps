package com.rivalkeeps.client.screens;

import java.awt.Component;
import java.util.LinkedHashMap;
import java.util.Map;

import javax.swing.JDialog;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;

import com.rivalkeeps.client.Catalog;
import com.rivalkeeps.client.ui.Ui;
import com.rivalkeeps.shared.DropEntry;
import com.rivalkeeps.shared.PowerType;
import com.rivalkeeps.shared.TowerType;
import com.rivalkeeps.shared.TroopType;
import com.rivalkeeps.shared.UpgradeType;

/**
 * A read-only reference of every troop, tower, upgrade, drop and power, built from the same config the game
 * uses so it can never disagree with the rules. Opened from the lobby and from the Esc menu. Opening it in a
 * match does NOT pause anything: the server keeps simulating, and the dialog says so. EDT only.
 */
final class GlossaryDialog {

    private GlossaryDialog() {
    }

    /** One text per tab, in tab order. Separate from the dialog so a test can read it without a screen. */
    static Map<String, String> sections() {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("Troops", lines(TroopType.values()));
        out.put("Towers", lines(TowerType.values()));
        out.put("Upgrades", lines(UpgradeType.values()));
        StringBuilder drops = new StringBuilder("Popups that appear on the battlefield. Click one to claim it.\n\n");
        for (DropEntry d : Catalog.CONFIG.drops()) {
            drops.append(d.kind().name().replace('_', ' ').toLowerCase()).append(": ")
                    .append(d.rollMax() - d.rollMin() + 1).append("% of rolls\n");
        }
        out.put("Items/Drops", drops.toString());
        out.put("Powers", lines(PowerType.values()));
        return out;
    }

    private static String lines(Enum<?>[] items) {
        StringBuilder text = new StringBuilder();
        for (Enum<?> item : items) {
            text.append(ShopPainter.describe(item)).append("\n\n");
        }
        return text.toString();
    }

    /** inMatch adds the note that the battle keeps running behind the dialog. */
    static void show(Component parent, boolean inMatch) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), "Glossary",
                JDialog.DEFAULT_MODALITY_TYPE);
        JTabbedPane tabs = new JTabbedPane();
        sections().forEach((name, text) -> {
            JTextArea area = new JTextArea(text);
            area.setEditable(false);
            area.setLineWrap(true);
            area.setWrapStyleWord(true);
            area.setFont(Ui.textFont());
            tabs.addTab(name, new JScrollPane(area));
        });
        dialog.add(tabs);
        if (inMatch) {
            dialog.add(Ui.label("The match keeps running while this is open."), java.awt.BorderLayout.NORTH);
        }
        dialog.setSize(640, 460);
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }
}
