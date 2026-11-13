package com.rivalkeeps.client.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/** What the minigame box sends for each arrow key. The server still decides the real result. */
class MinigamePanelTest {

    @Test
    void typingTheWholeSequenceSendsItOnceAndThenWaits() {
        MinigamePanel box = new MinigamePanel();
        box.onSequence(5, "UDL", 4000, 0);
        assertNull(box.press('U', 0));
        assertNull(box.press('D', 0));
        Message sent = box.press('L', 0);
        assertEquals(MessageType.SEQ_SUBMIT, sent.type());
        assertEquals("5", sent.fields().get(0));
        assertEquals("UDL", sent.fields().get(1));
        assertNull(box.press('R', 0), "nothing more is sent while the server answers");
    }

    @Test
    void aWrongKeySendsWhatWasTypedPlusThatKey() {
        MinigamePanel box = new MinigamePanel();
        box.onSequence(9, "UDL", 4000, 0);
        box.press('U', 0);
        Message sent = box.press('L', 0);
        assertEquals("9", sent.fields().get(0));
        assertEquals("UL", sent.fields().get(1), "the wrong key is included so the server sees the miss");
    }

    @Test
    void aNewSequenceStartsFreshAfterTheResult() {
        MinigamePanel box = new MinigamePanel();
        box.onSequence(1, "U", 4000, 0);
        box.press('U', 0);
        box.onResult(true, 1, 15, "OK", 0);
        box.onSequence(2, "DD", 4000, 0);
        assertNull(box.press('D', 0));
        assertEquals("2", box.press('D', 0).fields().get(0));
        assertEquals(1, box.streak());
    }
}
