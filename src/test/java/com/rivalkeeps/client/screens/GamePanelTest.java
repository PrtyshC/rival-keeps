package com.rivalkeeps.client.screens;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.client.net.ServerConnection;

/** Builds the battle panel with no server and paints it once. No window is shown. */
class GamePanelTest {

    @Test
    void paintsWhileWaitingForTheServer() {
        GamePanel panel = new GamePanel(new ServerConnection());
        BufferedImage img = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        panel.paintComponent(g);
        g.dispose();
    }
}
