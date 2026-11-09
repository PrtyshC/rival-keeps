package com.rivalkeeps.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Checks the world-to-screen mapping for the battle strip. Pure arithmetic, no window. */
class CameraTest {

    @Test
    void worldEdgesMapToStripEdges() {
        Camera camera = new Camera(0, 1280);
        assertEquals(0.0, camera.screenX(0), 1e-9);
        assertEquals(1280.0, camera.screenX(1000), 1e-9);
    }

    @Test
    void worldMidlineMapsToScreenCenter() {
        Camera camera = new Camera(40, 1200);
        assertEquals(640.0, camera.screenX(500), 1e-9);
    }

    @Test
    void lengthsScaleWithTheStrip() {
        Camera camera = new Camera(0, 1000);
        assertEquals(25.0, camera.screenLength(25), 1e-9);
    }
}
