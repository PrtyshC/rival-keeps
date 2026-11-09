package com.rivalkeeps.client.render;

/**
 * Picks which frame of a looping animation to show, from elapsed time alone. It keeps no state, so
 * every entity can call it with its own clock or with the shared battle clock.
 */
public final class Animator {

    private Animator() {
    }

    /** Frames advance at fps frames per second and loop over frameCount frames. */
    public static int frameIndex(long elapsedMs, int fps, int frameCount) {
        if (frameCount <= 0) {
            return 0;
        }
        return (int) ((Math.max(0, elapsedMs) * fps / 1000) % frameCount);
    }
}
