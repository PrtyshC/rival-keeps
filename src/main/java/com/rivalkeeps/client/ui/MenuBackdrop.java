package com.rivalkeeps.client.ui;

import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.LayoutManager;
import java.awt.image.BufferedImage;

import javax.swing.JPanel;

import com.rivalkeeps.client.ClientMain;
import com.rivalkeeps.client.render.Background;
import com.rivalkeeps.client.render.Theme;

/**
 * The backdrop of the login and lobby screens: the same battlefield the match is fought on, dimmed, with
 * the game's name on a ribbon. Using the battle's own field is what ties the menus to the game. The image
 * is built once and shared by every menu screen. EDT only.
 */
public class MenuBackdrop extends JPanel {

    private static final long serialVersionUID = 1L;
    private static BufferedImage field;

    private final String heading;

    public MenuBackdrop(LayoutManager layout, String heading) {
        super(layout);
        this.heading = heading;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        if (field == null) {
            field = Background.build(ClientMain.WIDTH, ClientMain.HEIGHT, Theme.art());
        }
        Graphics2D g = (Graphics2D) graphics.create();
        Theme.quality(g);
        g.drawImage(field, 0, 0, null);
        g.setColor(Theme.SHADE);
        g.fillRect(0, 0, getWidth(), getHeight());
        int cx = getWidth() / 2;
        Theme.ribbon(g, Theme.Ribbon.RED, cx - 250, 14, 500, 84);
        Theme.centered(g, heading, cx, 66, Theme.font(38), Theme.TEXT);
        g.dispose();
    }
}
