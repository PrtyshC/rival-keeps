package com.rivalkeeps.client.render;

import com.rivalkeeps.server.sim.Arena;

/**
 * Maps world x (0 to 1000, see plan 3.2) to screen pixels inside the battle strip. It is used only on
 * the Event Dispatch Thread, from the painters. Screen shake will be added in Phase 12.
 */
public final class Camera {

    private final double leftPx;
    private final double widthPx;

    public Camera(double leftPx, double widthPx) {
        this.leftPx = leftPx;
        this.widthPx = widthPx;
    }

    public double screenX(double worldX) {
        return leftPx + worldX * widthPx / Arena.LENGTH;
    }

    public double screenLength(double worldUnits) {
        return worldUnits * widthPx / Arena.LENGTH;
    }
}
