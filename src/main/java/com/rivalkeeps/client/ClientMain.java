package com.rivalkeeps.client;

import java.io.IOException;

import javax.swing.JFrame;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;

import com.rivalkeeps.client.audio.Sound;
import com.rivalkeeps.client.net.ServerConnection;
import java.util.logging.Logger;

import com.rivalkeeps.shared.GameLog;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.Protocol;

/**
 * Entry point for the Swing client. It connects to the server first, on the main thread, so a missing
 * server is reported before any window opens. Then the window is built on the Event Dispatch Thread,
 * because Swing components may only be touched from that thread.
 */
public final class ClientMain {

    private static final Logger LOG = Logger.getLogger(ClientMain.class.getName());
    public static final String TITLE = "Rival Keeps";
    public static final int WIDTH = 1280;
    public static final int HEIGHT = 720;

    private ClientMain() {
    }

    public static void main(String[] args) {
        String host = Protocol.DEFAULT_HOST;
        int port = Protocol.DEFAULT_PORT;
        for (int i = 0; i + 1 < args.length; i++) {
            if (args[i].equals("--host")) {
                host = args[i + 1];
            } else if (args[i].equals("--port")) {
                port = Integer.parseInt(args[i + 1]);
            }
        }
        GameLog.init("client");
        Sound.enable();
        Sound.music("lobby");
        ServerConnection server = new ServerConnection();
        try {
            server.connect(host, port);
        } catch (IOException e) {
            System.err.println("Could not connect to " + host + ":" + port + " (" + e.getMessage() + ")");
            LOG.severe("could not connect to " + host + ":" + port + ": " + e.getMessage());
            showUnreachable(host, port);
            System.exit(1);
            return;
        }
        LOG.info("connected to " + host + ":" + port);
        server.send(Message.of(MessageType.HELLO, Integer.toString(Protocol.VERSION)));
        SwingUtilities.invokeLater(() -> openWindow(server));
    }

    /** Players see a message, not a silent exit. Swing is touched only on the Event Dispatch Thread. */
    private static void showUnreachable(String host, int port) {
        try {
            SwingUtilities.invokeAndWait(() -> JOptionPane.showMessageDialog(null,
                    "Could not reach the game server at " + host + ":" + port + ".\n"
                            + "Check your internet connection, then try again. The server may be restarting.",
                    TITLE, JOptionPane.ERROR_MESSAGE));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.lang.reflect.InvocationTargetException e) {
            LOG.warning("could not show the error dialog: " + e.getMessage());
        }
    }

    private static void openWindow(ServerConnection server) {
        JFrame frame = new JFrame(TITLE);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        ScreenRouter screens = new ScreenRouter(server);
        frame.setContentPane(screens);
        frame.pack();
        frame.setResizable(false);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        screens.start();
        LOG.info("window opened");
        System.out.println("started");
    }
}
