package com.rivalkeeps.client;

import java.awt.Dimension;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

/**
 * Entry point for the Swing client. The window is built on the Event Dispatch Thread,
 * because Swing components may only be touched from that thread.
 */
public final class ClientMain {

    public static final String TITLE = "Rival Keeps";
    public static final int WIDTH = 1280;
    public static final int HEIGHT = 720;

    private ClientMain() {
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(ClientMain::openWindow);
    }

    private static void openWindow() {
        JFrame frame = new JFrame(TITLE);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.getContentPane().setPreferredSize(new Dimension(WIDTH, HEIGHT));
        frame.pack();
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        System.out.println("started");
    }
}
