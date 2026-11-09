package com.rivalkeeps.client.screens;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import org.junit.jupiter.api.Test;

/** Builds the battle panel and paints one frame into an image. No window is shown. */
class GamePanelTest {

    @Test
    void paintsOneFrameWithoutErrors() {
        GamePanel panel = new GamePanel();
        BufferedImage img = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        panel.paintComponent(g);
        g.dispose();
    }
}
