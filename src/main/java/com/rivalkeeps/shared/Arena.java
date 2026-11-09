package com.rivalkeeps.shared;

import com.rivalkeeps.shared.Side;

/**
 * Fixed battlefield geometry (spec 3.2). Side A (blue) is on the left and side B (red) on the right.
 * Every position is in world units from 0 to 1000.
 */
public final class Arena {

    public static final double LENGTH = 1000;
    public static final double MIDLINE = 500;

    private static final double[] SLOTS_A = {150, 250, 350, 450};
    private static final double[] SLOTS_B = {850, 750, 650, 550};

    private Arena() {
    }

    /** The inner edge of a castle, which is where enemies stop. */
    public static double castleEdge(Side side) {
        return side == Side.A ? 40 : 960;
    }

    public static double spawnX(Side side) {
        return side == Side.A ? 50 : 950;
    }

    public static int slotCount() {
        return SLOTS_A.length;
    }

    public static double slotX(Side side, int slot) {
        return (side == Side.A ? SLOTS_A : SLOTS_B)[slot];
    }

    /** +1 when a side's troops walk right, -1 when they walk left. */
    public static int direction(Side side) {
        return side == Side.A ? 1 : -1;
    }

    /** The slot whose position is x, or -1 when x is not a slot. Snapshots carry x, not the slot number. */
    public static int slotAt(Side side, double x) {
        for (int slot = 0; slot < slotCount(); slot++) {
            if (Math.abs(slotX(side, slot) - x) < 0.5) {
                return slot;
            }
        }
        return -1;
    }

    /** True when x lies on this side's half of the lane. */
    public static boolean onHalf(Side side, double x) {
        return side == Side.A ? x < MIDLINE : x >= MIDLINE;
    }
}
