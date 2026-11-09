package com.rivalkeeps.client.render;

import java.awt.Color;

import com.rivalkeeps.shared.Side;

/**
 * The colors the placeholder shapes use. Side A is blue and side B is red (plan 3.2). These are temporary
 * until the Tiny Swords art is in; the art replaces the shapes, not these side colors.
 */
public final class Palette {

    public static final Color BLUE = new Color(0x3A6EA5);
    public static final Color RED = new Color(0xB5443B);
    public static final Color GROUND = new Color(0x6B8F47);
    public static final Color DIRT = new Color(0x9C7A4E);
    public static final Color HP_BACK = new Color(0x2A2A2A);
    public static final Color HP_GOOD = new Color(0x4CAF50);
    public static final Color HP_LOW = new Color(0xE53935);
    public static final Color TEXT = new Color(0xF2EBD9);
    public static final Color GOLD = new Color(0xE8B33A);

    private Palette() {
    }

    public static Color of(Side side) {
        return side == Side.A ? BLUE : RED;
    }
}
