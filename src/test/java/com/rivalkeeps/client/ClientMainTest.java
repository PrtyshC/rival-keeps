package com.rivalkeeps.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Runs on the test thread and opens no window. It checks the window constants the rest of the game uses. */
class ClientMainTest {

    @Test
    void windowIsTitledAndSized() {
        assertEquals("Rival Keeps", ClientMain.TITLE);
        assertEquals(1280, ClientMain.WIDTH);
        assertEquals(720, ClientMain.HEIGHT);
    }
}
