package com.rivalkeeps.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.Component;
import java.awt.Container;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;

import javax.swing.JButton;
import javax.swing.SwingUtilities;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.rivalkeeps.client.net.ServerConnection;
import com.rivalkeeps.client.screens.GamePanel;
import com.rivalkeeps.client.tutorial.TutorialPanel;
import com.rivalkeeps.server.Server;
import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Protocol;

/** The tutorial inside the real screen stack and a real server: it opens from the lobby and yields to the server. */
class ScreenRouterTutorialTest {

    @TempDir
    Path dir;

    private Server server;
    private Storage storage;
    private ServerConnection link;
    private ScreenRouter router;

    @BeforeEach
    void start() throws Exception {
        storage = Storage.open(dir.resolve("router.db"));
        server = new Server(0, storage.config(), storage);
        server.start();
        link = new ServerConnection();
        link.connect("localhost", server.port());
        link.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
        SwingUtilities.invokeAndWait(() -> {
            router = new ScreenRouter(link);
            router.setSize(ClientMain.WIDTH, ClientMain.HEIGHT);
            router.start();
        });
        link.send(Message.of(MessageType.REGISTER, "learner", MessageCodec.encodeText("secret-pass")));
        waitFor(this::loggedIn);
    }

    @AfterEach
    void stop() throws Exception {
        server.stop();
        storage.close();
    }

    private static void waitFor(BooleanSupplier condition) throws Exception {
        long end = System.nanoTime() + 15_000_000_000L;
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > end) {
                throw new AssertionError("timed out");
            }
            Thread.sleep(20);
        }
    }

    /** The lobby is built from the start; the greeting with the player name says the login went through. */
    private boolean loggedIn() {
        boolean[] seen = new boolean[1];
        try {
            SwingUtilities.invokeAndWait(() -> seen[0] = hasLabel(router, "learner"));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return seen[0];
    }

    private static boolean hasLabel(Container root, String text) {
        for (Component c : root.getComponents()) {
            if (c instanceof javax.swing.JLabel l && l.getText() != null && l.getText().contains(text)) {
                return true;
            }
            if (c instanceof Container inner && hasLabel(inner, text)) {
                return true;
            }
        }
        return false;
    }

    private JButton buttonOnEdt(String text) {
        JButton[] found = new JButton[1];
        try {
            SwingUtilities.invokeAndWait(() -> found[0] = button(router, text));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return found[0];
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

    private boolean has(Class<? extends Component> type) throws Exception {
        boolean[] present = new boolean[1];
        SwingUtilities.invokeAndWait(() -> {
            for (Component c : router.getComponents()) {
                present[0] |= type.isInstance(c);
            }
        });
        return present[0];
    }

    private void openTutorial() throws Exception {
        SwingUtilities.invokeAndWait(() -> button(router, "Tutorial: learn to play").doClick());
        assertTrue(has(TutorialPanel.class));
    }

    @Test
    void theTutorialOpensFromTheLobbyAndAServerMatchReplacesIt() throws Exception {
        openTutorial();
        link.send(Message.of(MessageType.PLAY_AI, "EASY"));
        waitFor(() -> {
            try {
                return !has(TutorialPanel.class) && has(GamePanel.class);
            } catch (Exception e) {
                return false;
            }
        });
        link.send(Message.of(MessageType.SURRENDER));
    }

    @Test
    void loggingOutLeavesTheTutorialCleanly() throws Exception {
        openTutorial();
        link.send(Message.of(MessageType.LOGOUT));
        waitFor(() -> {
            try {
                return !has(TutorialPanel.class);
            } catch (Exception e) {
                return false;
            }
        });
        assertFalse(has(TutorialPanel.class));
        waitFor(() -> Thread.getAllStackTraces().keySet().stream()
                .noneMatch(t -> t.getName().equals("tutorial-ticker") && t.isAlive()));
    }

    @Test
    void theAdvancedButtonOpensTheTutorialToo() throws Exception {
        SwingUtilities.invokeAndWait(() -> button(router, "Advanced tutorial").doClick());
        assertTrue(has(TutorialPanel.class));
        // Log out so the tutorial's match thread is stopped before the next test counts threads.
        link.send(Message.of(MessageType.LOGOUT));
        waitFor(() -> Thread.getAllStackTraces().keySet().stream()
                .noneMatch(t -> t.getName().equals("tutorial-ticker") && t.isAlive()));
    }
}
