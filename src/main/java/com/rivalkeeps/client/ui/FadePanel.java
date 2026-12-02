package com.rivalkeeps.client.ui;

import java.awt.Color;
import java.awt.Graphics;
import java.awt.LayoutManager;

import javax.swing.JPanel;
import javax.swing.Timer;

/**
 * A container whose contents fade in from parchment when {@link #fadeIn()} is called. The lobby uses it for
 * the tab switch. The animation is a short javax.swing.Timer, so it runs on the EDT. EDT only.
 */
public class FadePanel extends JPanel {

    private static final long serialVersionUID = 1L;
    static final int STEPS = 8;
    private static final Color WASH = new Color(0xEBD9B0);

    private final transient Timer timer = new Timer(25, e -> step());
    private int step = STEPS;

    public FadePanel(LayoutManager layout) {
        super(layout);
        setOpaque(false);
    }

    /** How opaque the wash is at a step: strong at step 0, gone at STEPS. */
    static int washAlpha(int step) {
        return Math.max(0, Math.min(255, 200 * (STEPS - step) / STEPS));
    }

    public void fadeIn() {
        step = 0;
        timer.restart();
        repaint();
    }

    private void step() {
        step++;
        if (step >= STEPS) {
            timer.stop();
        }
        repaint();
    }

    @Override
    public void paint(Graphics g) {
        super.paint(g);
        int alpha = washAlpha(step);
        if (alpha > 0) {
            g.setColor(new Color(WASH.getRed(), WASH.getGreen(), WASH.getBlue(), alpha));
            g.fillRect(0, 0, getWidth(), getHeight());
        }
    }
}
