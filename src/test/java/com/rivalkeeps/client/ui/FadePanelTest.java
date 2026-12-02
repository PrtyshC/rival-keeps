package com.rivalkeeps.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FadePanelTest {

    @Test
    void washFadesToNothing() {
        assertTrue(FadePanel.washAlpha(0) > FadePanel.washAlpha(3));
        assertEquals(0, FadePanel.washAlpha(FadePanel.STEPS));
        assertEquals(0, FadePanel.washAlpha(99));
    }
}
