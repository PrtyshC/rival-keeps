package com.rivalkeeps.client.screens;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.Test;

import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/** The lobby's "Play vs AI" sends the chosen level, and is switched off while the player is queued. */
class PlayPaneTest {

    private static void onEdt(Runnable action) throws Exception {
        SwingUtilities.invokeAndWait(action);
    }

    private static <T extends Component> T find(Container root, Class<T> type) {
        for (Component c : root.getComponents()) {
            if (type.isInstance(c)) {
                return type.cast(c);
            }
            if (c instanceof Container inner) {
                T found = find(inner, type);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static JButton button(Container root, String text) {
        for (Component c : root.getComponents()) {
            if (c instanceof JButton b && text.equals(b.getText())) {
                return b;
            }
            if (c instanceof Container inner) {
                JButton found = button(inner, text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Test
    void playVsAiSendsTheLevelChosenInTheDropdown() throws Exception {
        List<Message> sent = new ArrayList<>();
        AtomicReference<PlayPane> pane = new AtomicReference<>();
        onEdt(() -> pane.set(new PlayPane(sent::add, text -> { })));

        onEdt(() -> {
            JComboBox<?> levels = find(pane.get(), JComboBox.class);
            levels.setSelectedIndex(2);
            button(pane.get(), "Play vs AI").doClick();
        });

        assertEquals(1, sent.size());
        assertEquals(MessageType.PLAY_AI, sent.get(0).type());
        assertEquals("HARD", sent.get(0).fields().get(0));
    }

    @Test
    void theAiButtonIsOffWhileQueuedAndBackOnWhenTheQueueIsLeft() throws Exception {
        AtomicReference<PlayPane> pane = new AtomicReference<>();
        onEdt(() -> pane.set(new PlayPane(message -> { }, text -> { })));

        onEdt(() -> pane.get().onMessage(Message.of(MessageType.QUEUE_STATUS, "WAITING", "0")));
        onEdt(() -> assertFalse(button(pane.get(), "Play vs AI").isEnabled()));

        onEdt(() -> pane.get().onMessage(Message.of(MessageType.QUEUE_STATUS, "CANCELLED", "0")));
        onEdt(() -> assertTrue(button(pane.get(), "Play vs AI").isEnabled()));
    }
}
