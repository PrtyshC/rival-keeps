package com.rivalkeeps.client.screens;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

import com.rivalkeeps.client.ui.Ui;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * The lobby (spec Phase 8): friends and requests on the left, ways to find a match on the right. It
 * sends requests and shows what the server says. The server decides every change of state, so this panel
 * never guesses. Runs on the EDT.
 */
public final class LobbyPanel extends JPanel {

    private final JLabel who = Ui.title(" ");
    private final JLabel status = Ui.label(" ");
    private final FriendsPane friends;
    private final PlayPane play;

    /** send takes every request the lobby makes. In the game it is the server connection. */
    public LobbyPanel(Consumer<Message> send) {
        setLayout(new BorderLayout(12, 12));
        setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        play = new PlayPane(send, this::showStatus);
        friends = new FriendsPane(message -> {
            if (message.type() == MessageType.CHALLENGE) {
                play.challenging(message.fields().get(0));
            }
            send.accept(message);
        }, this::showStatus);

        JPanel top = Ui.panel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        top.add(who);
        top.add(Ui.button("Log out", () -> send.accept(Message.of(MessageType.LOGOUT))));
        JPanel middle = Ui.panel(new GridLayout(1, 2, 16, 0));
        middle.add(friends);
        middle.add(play);
        add(top, BorderLayout.NORTH);
        add(middle, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
    }

    public void showLoggedIn(String name, int rating) {
        who.setText(name + "  (rating " + rating + ")");
        play.reset();
        showStatus(" ");
    }

    /** Routes one lobby message from the server. */
    public void onMessage(Message message) {
        switch (message.type()) {
            case FRIENDS -> friends.setFriends(message.fields().get(0));
            case FRIEND_REQUESTS -> friends.setRequests(message.fields().get(0));
            case PRESENCE -> friends.presence(message.fields().get(0), message.fields().get(1),
                    Integer.parseInt(message.fields().get(2)));
            case MATCH_START -> {
                play.onMessage(message);
                showStatus(" ");
            }
            case ERROR -> showStatus(message.fields().size() > 1 ? message.fields().get(1)
                    : message.fields().get(0));
            default -> play.onMessage(message);
        }
    }

    private void showStatus(String text) {
        status.setText(text);
    }
}
