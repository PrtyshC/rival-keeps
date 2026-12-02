package com.rivalkeeps.client.screens;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;
import javax.swing.JButton;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIf;

/** The lobby at the real window size 1280x720: nothing may hang past its card, and notes must fit their column. */
@DisabledIf("java.awt.GraphicsEnvironment#isHeadless")
class LobbyLayoutTest {

    private static void collect(Container root, List<Component> out) {
        for (Component c : root.getComponents()) {
            out.add(c);
            if (c instanceof Container inner) {
                collect(inner, out);
            }
        }
    }

    @Test
    void everyButtonAndNoteFitsAt1280x720() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            LobbyPanel lobby = new LobbyPanel(m -> { });
            // A frame peer makes validate() real; without it Swing keeps stale sizes.
            javax.swing.JFrame frame = new javax.swing.JFrame();
            frame.setContentPane(lobby);
            frame.addNotify();
            lobby.setSize(1280, 720);
            lobby.validate();
            layoutAll(lobby);
            dump(lobby);
            List<Component> all = new ArrayList<>();
            collect(lobby, all);
            for (Component c : all) {
                // GridBag shrinks rows below their preferred height when the pane is too wide: catch that too.
                if (c.getParent() instanceof PlayPane && c.isVisible()) {
                    assertTrue(c.getHeight() >= c.getPreferredSize().height, "row squeezed: " + c.getClass());
                }
                if (c instanceof JButton && c.getParent().getWidth() > 0) { // hidden rows (the banner) are never laid out
                    Container parent = c.getParent();
                    assertTrue(c.getY() + c.getHeight() <= parent.getHeight(), "button cut off: " + ((JButton) c).getText());
                    assertTrue(c.getX() + c.getWidth() <= parent.getWidth(), "button cut at side: " + ((JButton) c).getText());
                }
                if (c instanceof javax.swing.JTextArea note) {
                    assertTrue(note.getPreferredSize().width <= note.getParent().getWidth(), "note wider than its column");
                }
            }
        });
    }

    private static void layoutAll(Container c) {
        c.doLayout();
        for (Component child : c.getComponents()) {
            if (child instanceof Container inner) {
                layoutAll(inner);
            }
        }
    }

    /** Writes a picture when -Dlobby.png=path is given, so a person can check the look. */
    private static void dump(LobbyPanel lobby) {
        String path = System.getProperty("lobby.png");
        if (path == null) {
            return;
        }
        try {
            BufferedImage img = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            lobby.paint(g);
            g.dispose();
            Files.createDirectories(Path.of(path).toAbsolutePath().getParent());
            ImageIO.write(img, "png", new File(path));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
