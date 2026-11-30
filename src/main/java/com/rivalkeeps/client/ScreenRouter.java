package com.rivalkeeps.client;

import java.awt.CardLayout;
import java.awt.Dimension;
import java.io.IOException;

import javax.swing.JPanel;
import javax.swing.Timer;

import com.rivalkeeps.client.audio.Sound;
import com.rivalkeeps.client.net.ServerConnection;
import com.rivalkeeps.client.screens.GamePanel;
import com.rivalkeeps.client.screens.LobbyPanel;
import com.rivalkeeps.client.screens.LoginPanel;
import com.rivalkeeps.client.tutorial.TutorialMode;
import com.rivalkeeps.client.tutorial.TutorialPanel;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageCodec;
import com.rivalkeeps.shared.MessageType;
import com.rivalkeeps.shared.AiLevel;

/**
 * The one reader of the server's messages. It shows login, then the lobby, then a battle screen for each
 * match, and hands every message to the screen it belongs to. Only this class drains the connection's
 * queue, so two screens never steal each other's messages. Runs on the EDT.
 */
public final class ScreenRouter extends JPanel {

    private static final String LOGIN = "login";
    private static final String LOBBY = "lobby";
    private static final String GAME = "game";
    private static final String TUTORIAL = "tutorial";
    private static final int POLL_MS = 16;
    /** How long the end card stays before the lobby comes back. Long enough to read it. */
    private static final int RETURN_TO_LOBBY_MS = 6000;

    private final ServerConnection server;
    private final CardLayout cards = new CardLayout();
    private final LoginPanel login;
    private final LobbyPanel lobby;
    private final Timer poller;
    private GamePanel game;
    // Separate from game, so server messages keep going to the lobby while someone learns.
    private TutorialPanel tutorial;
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
        lobby = new LobbyPanel(server::send, () -> startTutorial(TutorialMode.BASIC),
                () -> startTutorial(TutorialMode.ADVANCED));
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
                // Fields: token, name, rating. The token lets the connection rejoin by itself if it drops.
                // After a reconnect this arrives again, so any battle screen still up is put away first.
                server.token(message.fields().get(0));
                cancelReturnToLobby();
                removeGame();
                removeTutorial();
                loggedIn = true;
                Sound.music("lobby");
                lobby.showLoggedIn(message.fields().get(1), Integer.parseInt(message.fields().get(2)));
                cards.show(this, LOBBY);
            }
            case AUTH_FAIL -> {
                // Also the answer to a reconnect whose session has ended, so the login card comes back.
                toLogin();
                login.showRefusal(message.fields().get(0));
            }
            case LOGGED_OUT -> {
                toLogin();
                login.reset();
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
        if (!server.isOpen()) {
            // The connection was lost earlier. Logging in again starts with a new socket.
            try {
                server.reopen();
            } catch (IOException e) {
                login.showMessage("The server cannot be reached. Try again in a moment.");
                return;
            }
        }
        server.send(Message.of(type, name, MessageCodec.encodeText(password)));
    }

    /** Back to the login card, with no session: nothing to reconnect to and no battle on screen. */
    private void toLogin() {
        server.token(null);
        loggedIn = false;
        cancelReturnToLobby();
        removeGame();
        removeTutorial();
        cards.show(this, LOGIN);
    }

    /** An error belongs to whichever screen is up. Losing the server for good goes back to the login card. */
    private void routeError(Message message) {
        String code = message.fields().get(0);
        String text = message.fields().size() > 1 ? message.fields().get(1) : code;
        if (code.equals("DISCONNECTED")) {
            toLogin();
            login.showMessage("Lost the connection to the server. Log in again to continue.");
        } else if (game != null) {
            game.onMessage(message);
        } else if (!loggedIn) {
            login.showMessage(text);
        } else {
            lobby.onMessage(message);
        }
    }

    private void startMatch(Message message) {
        cancelReturnToLobby();
        removeGame();
        removeTutorial();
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
        Sound.music("lobby");
        cards.show(this, LOBBY);
    }

    private void startTutorial(TutorialMode mode) {
        if (tutorial == null) {
            tutorial = new TutorialPanel(mode, this::endTutorial, () -> {
                removeTutorial();
                startTutorial(TutorialMode.ADVANCED);
            });
            add(tutorial, TUTORIAL);
            cards.show(this, TUTORIAL);
            tutorial.start();
        }
    }

    /** Leaving the tutorial always lands in the lobby; playAi also asks for an Easy match from there. */
    private void endTutorial(boolean playAi) {
        removeTutorial();
        lobby.refresh();
        Sound.music("lobby");
        cards.show(this, LOBBY);
        if (playAi) {
            server.send(Message.of(MessageType.PLAY_AI, AiLevel.EASY.name()));
        }
    }

    private void removeTutorial() {
        if (tutorial != null) {
            tutorial.stop();
            remove(tutorial);
            tutorial = null;
        }
    }

    private void removeGame() {
        if (game != null) {
            game.stop();
            remove(game);
            game = null;
        }
    }
}
