package com.rivalkeeps.client.render;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The frame number depends only on elapsed time, the fps, and the frame count. */
class AnimatorTest {

    @Test
    void startsAtFrameZero() {
        assertEquals(0, Animator.frameIndex(0, 8, 2));
    }

    @Test
    void advancesOneFramePerStepOfTheClock() {
        assertEquals(1, Animator.frameIndex(125, 8, 2));
        assertEquals(0, Animator.frameIndex(250, 8, 2));
    }

    @Test
    void zeroFramesOrNegativeTimeGiveFrameZero() {
        assertEquals(0, Animator.frameIndex(5000, 10, 0));
        assertEquals(0, Animator.frameIndex(-500, 10, 4));
    }
}
