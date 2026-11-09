package com.rivalkeeps.client;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.client.net.ServerConnection;

/** Builds the screen stack without a window, the way the game does, and checks it starts up cleanly. */
class ScreenRouterTest {

    @Test
    void buildsTheLoginScreenWithoutAServer() {
        assertDoesNotThrow(() -> new ScreenRouter(new ServerConnection()));
    }
}
