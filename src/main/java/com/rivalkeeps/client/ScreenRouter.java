package com.rivalkeeps.client;

import java.awt.CardLayout;
import java.awt.Dimension;

import javax.swing.JPanel;
import javax.swing.Timer;

import com.rivalkeeps.client.net.ServerConnection;
import com.rivalkeeps.client.screens.GamePanel;
import com.rivalkeeps.client.screens.LobbyPanel;
import com.rivalkeeps.client.screens.LoginPanel;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;

/**
 * The one reader of the server's messages. It shows login, then the lobby, then a battle screen for each
 * match, and hands every message to the screen it belongs to. Only this class drains the connection's
 * queue, so two screens never steal each other's messages. Runs on the EDT.
 */
public final class ScreenRouter extends JPanel {

    private static final String LOGIN = "login";
    private static final String LOBBY = "lobby";
    private static final String GAME = "game";
    private static final int POLL_MS = 16;
    /** How long the end card stays before the lobby comes back. Long enough to read it. */
    private static final int RETURN_TO_LOBBY_MS = 6000;

    private final ServerConnection server;
    private final CardLayout cards = new CardLayout();
    private final LoginPanel login;
    private final LobbyPanel lobby;
    private final Timer poller;
    private GamePanel game;
    private Timer returnTimer;
    private boolean loggedIn;

    public ScreenRouter(ServerConnection server) {
        this.server = server;
        setLayout(cards);
        setPreferredSize(new Dimension(ClientMain.WIDTH, ClientMain.HEIGHT));
        login = new LoginPanel(new LoginPanel.Actions() {
            @Override
            public void logIn(String name, String password) {
                sendCredentials(MessageType.LOGIN, name, password);
            }

            @Override
            public void register(String name, String password) {
                sendCredentials(MessageType.REGISTER, name, password);
            }
        });
        lobby = new LobbyPanel(server::send);
        add(login, LOGIN);
        add(lobby, LOBBY);
        cards.show(this, LOGIN);
        poller = new Timer(POLL_MS, e -> drainMessages());
    }

    /** Starts reading the server. Called once, after the window is shown. */
    public void start() {
        poller.start();
    }

    private void drainMessages() {
        for (Message message = server.nextEvent(); message != null; message = server.nextEvent()) {
            route(message);
        }
    }

    private void route(Message message) {
        switch (message.type()) {
            case AUTH_OK -> {
                // Fields: token, name, rating. The token is kept by the server for a later reconnect (Phase 10).
                loggedIn = true;
                lobby.showLoggedIn(message.fields().get(1), Integer.parseInt(message.fields().get(2)));
                cards.show(this, LOBBY);
            }
            case AUTH_FAIL -> login.showRefusal(message.fields().get(0));
            case LOGGED_OUT -> {
                loggedIn = false;
                login.reset();
                cards.show(this, LOGIN);
            }
            case FRIENDS, FRIEND_REQUESTS, PRESENCE, CHALLENGE_IN, CHALLENGE_UPDATE, QUEUE_STATUS,
                    LEADERBOARD -> lobby.onMessage(message);
            case STATS -> {
                // My own stats belong to the lobby; the opponent's head-to-head belongs to the battle.
                lobby.onMessage(message);
                if (game != null) {
                    game.onMessage(message);
                }
            }
            case MATCH_START -> startMatch(message);
            case MATCH_END -> {
                if (game != null) {
                    game.onMessage(message);
                }
                scheduleReturnToLobby();
            }
            case ERROR -> routeError(message);
            default -> {
                if (game != null) {
                    game.onMessage(message);
                }
            }
        }
    }

    /** The password is Base64 on the wire, so it cannot break the '|' field separator (spec 7.1). */
    private void sendCredentials(MessageType type, String name, String password) {
        server.send(Message.of(type, name, MessageCodec.encodeText(password)));
    }

    /** An error belongs to whichever screen is up. A lost connection is shown on the lobby or login screen. */
    private void routeError(Message message) {
        if (game != null) {
            game.onMessage(message);
            return;
        }
        if (!loggedIn) {
            login.showMessage(message.fields().size() > 1 ? message.fields().get(1) : message.fields().get(0));
            return;
        }
        lobby.onMessage(message);
    }

    private void startMatch(Message message) {
        cancelReturnToLobby();
        removeGame();
        // Drop the last snapshot of the match before this one, so the new battle never draws it.
        server.forgetSnapshot();
        game = new GamePanel(server);
        add(game, GAME);
        cards.show(this, GAME);
        game.start();
        game.onMessage(message);
        lobby.onMessage(message);
    }

    private void scheduleReturnToLobby() {
        cancelReturnToLobby();
        returnTimer = new Timer(RETURN_TO_LOBBY_MS, e -> backToLobby());
        returnTimer.setRepeats(false);
        returnTimer.start();
    }

    private void cancelReturnToLobby() {
        if (returnTimer != null) {
            returnTimer.stop();
            returnTimer = null;
        }
    }

    private void backToLobby() {
        returnTimer = null;
        removeGame();
        lobby.refresh();
        cards.show(this, LOBBY);
    }

    private void removeGame() {
        if (game != null) {
            game.stop();
            remove(game);
            game = null;
        }
    }
}
