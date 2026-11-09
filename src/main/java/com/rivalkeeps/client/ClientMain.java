package com.rivalkeeps.client;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import com.rivalkeeps.client.screens.GamePanel;

/**
 * Entry point for the Swing client. The window is built on the Event Dispatch Thread, because Swing
 * components may only be touched from that thread. Phase 3 opens the local battle view.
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
        GamePanel panel = new GamePanel();
        frame.setContentPane(panel);
        frame.pack();
        frame.setResizable(false);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        panel.start();
        System.out.println("started");
    }
}
