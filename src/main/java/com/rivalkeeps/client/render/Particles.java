package com.rivalkeeps.client.render;

import java.awt.Color;
import java.awt.Graphics2D;
import java.util.Random;

/**
 * A fixed pool of small square particles: sparks, dust, coins, embers (spec 4.6). The pool is a set of
 * arrays made once. A burst reuses the slots of dead particles, so a big fight creates no objects per frame
 * and the garbage collector never causes a stutter. When the pool is full, new particles are simply dropped;
 * nobody misses the 301st spark. EDT only.
 */
public final class Particles {

    private static final int CAPACITY = 300;

    private final double[] x = new double[CAPACITY];
    private final double[] y = new double[CAPACITY];
    private final double[] vx = new double[CAPACITY];
    private final double[] vy = new double[CAPACITY];
    private final double[] gravity = new double[CAPACITY];
    private final double[] lifeLeft = new double[CAPACITY];
    private final double[] lifeTotal = new double[CAPACITY];
    private final int[] size = new int[CAPACITY];
    private final Color[] color = new Color[CAPACITY];
    private final Random random = new Random();
    private int next;

    /**
     * Throws count particles outward from a point. speed is pixels per second, life is seconds, and gravity
     * is pixels per second squared (positive pulls down, negative makes embers rise).
     */
    public void burst(double atX, double atY, int count, Color tint, double speed, double life, double pull) {
        for (int n = 0; n < count; n++) {
            int i = freeSlot();
            if (i < 0) {
                return;
            }
            double angle = random.nextDouble() * Math.PI * 2;
            double v = speed * (0.4 + 0.6 * random.nextDouble());
            x[i] = atX;
            y[i] = atY;
            vx[i] = Math.cos(angle) * v;
            vy[i] = Math.sin(angle) * v - speed * 0.3;
            gravity[i] = pull;
            lifeTotal[i] = life * (0.6 + 0.4 * random.nextDouble());
            lifeLeft[i] = lifeTotal[i];
            size[i] = 3 + random.nextInt(3);
            color[i] = tint;
        }
    }

    /** The next dead slot, searching once around the pool from where the last one was found. */
    private int freeSlot() {
        for (int tried = 0; tried < CAPACITY; tried++) {
            int i = (next + tried) % CAPACITY;
            if (lifeLeft[i] <= 0) {
                next = (i + 1) % CAPACITY;
                return i;
            }
        }
        return -1;
    }

    public void update(double seconds) {
        for (int i = 0; i < CAPACITY; i++) {
            if (lifeLeft[i] > 0) {
                lifeLeft[i] -= seconds;
                vy[i] += gravity[i] * seconds;
                x[i] += vx[i] * seconds;
                y[i] += vy[i] * seconds;
            }
        }
    }

    public void draw(Graphics2D g) {
        for (int i = 0; i < CAPACITY; i++) {
            if (lifeLeft[i] > 0) {
                int alpha = (int) (255 * Math.min(1, lifeLeft[i] / lifeTotal[i] * 1.5));
                Color c = color[i];
                g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, alpha)));
                g.fillRect((int) x[i], (int) y[i], size[i], size[i]);
            }
        }
    }

    /** How many particles are alive. Used by the tests. */
    public int alive() {
        int count = 0;
        for (double life : lifeLeft) {
            if (life > 0) {
                count++;
            }
        }
        return count;
    }
}
