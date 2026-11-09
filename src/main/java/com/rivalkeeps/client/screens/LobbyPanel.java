package com.rivalkeeps.client.screens;

import java.awt.BorderLayout;
import java.awt.FlowLayout;

import javax.swing.BorderFactory;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ListSelectionModel;

import com.rivalkeeps.client.net.ServerConnection;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * The lobby (plan 6.2, first version): the online list, a challenge button, a random-match button, and a
 * banner for an incoming challenge. It sends requests and shows what the server says. The server decides
 * every change of state, so this panel never guesses. Runs on the EDT.
 */
public final class LobbyPanel extends JPanel {

    private final ServerConnection server;
    private final JLabel who = new JLabel(" ");
    private final DefaultListModel<OnlinePlayer> model = new DefaultListModel<>();
    private final JList<OnlinePlayer> players = new JList<>(model);
    private final JButton challenge = new JButton("Challenge");
    private final JButton queue = new JButton("Random match");
    private final JButton logout = new JButton("Log out");
    private final JLabel status = new JLabel(" ");
    private final JPanel banner = new JPanel(new FlowLayout(FlowLayout.CENTER));
    private final JLabel bannerText = new JLabel();
    private final JButton accept = new JButton("Accept");
    private final JButton decline = new JButton("Decline");

    private String myName = "";
    private boolean queued;
    private long incomingId = -1;
    private long outgoingId = -1;
    private String outgoingTo = "";

    public LobbyPanel(ServerConnection server) {
        this.server = server;
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        players.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        banner.add(bannerText);
        banner.add(accept);
        banner.add(decline);
        banner.setVisible(false);

        JPanel top = new JPanel(new BorderLayout());
        top.add(who, BorderLayout.NORTH);
        top.add(banner, BorderLayout.CENTER);
        add(top, BorderLayout.NORTH);
        add(new JScrollPane(players), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.CENTER));
        bottom.add(challenge);
        bottom.add(queue);
        bottom.add(logout);
        bottom.add(status);
        add(bottom, BorderLayout.SOUTH);

        challenge.addActionListener(e -> challengeSelected());
        queue.addActionListener(e -> toggleQueue());
        logout.addActionListener(e -> server.send(Message.of(MessageType.LOGOUT)));
        accept.addActionListener(e -> answer(MessageType.CHALLENGE_ACCEPT));
        decline.addActionListener(e -> answer(MessageType.CHALLENGE_DECLINE));
    }

    public void showLoggedIn(String name, int rating) {
        myName = name;
        who.setText("Logged in as " + name + " (rating " + rating + ")");
    }

    /** Routes one lobby message from the server. */
    public void onMessage(Message message) {
        switch (message.type()) {
            case PLAYERS -> setPlayers(message.fields().get(0));
            case CHALLENGE_IN -> challengeArrived(Long.parseLong(message.fields().get(0)),
                    message.fields().get(1));
            case CHALLENGE_UPDATE -> challengeUpdated(Long.parseLong(message.fields().get(0)),
                    message.fields().get(1));
            case QUEUE_STATUS -> queueUpdated(message.fields().get(0), message.fields().get(1));
            case MATCH_START -> matchStarted();
            case ERROR -> showStatus(message.fields().size() > 1 ? message.fields().get(1)
                    : message.fields().get(0));
            default -> {
            }
        }
    }

    private void setPlayers(String list) {
        OnlinePlayer selected = players.getSelectedValue();
        model.clear();
        for (OnlinePlayer player : OnlinePlayer.parse(list)) {
            model.addElement(player);
            if (selected != null && selected.name().equals(player.name())) {
                players.setSelectedValue(player, true);
            }
        }
    }

    private void challengeSelected() {
        OnlinePlayer target = players.getSelectedValue();
        if (target == null) {
            showStatus("Pick a player first.");
            return;
        }
        if (target.name().equals(myName)) {
            showStatus("Pick someone else.");
            return;
        }
        outgoingTo = target.name();
        server.send(Message.of(MessageType.CHALLENGE, target.name()));
        showStatus("Challenging " + target.name() + "...");
    }

    private void toggleQueue() {
        server.send(Message.of(queued ? MessageType.QUEUE_LEAVE : MessageType.QUEUE_JOIN));
    }

    private void answer(MessageType type) {
        if (incomingId >= 0) {
            server.send(Message.of(type, Long.toString(incomingId)));
        }
        incomingId = -1;
        banner.setVisible(false);
    }

    private void challengeArrived(long id, String from) {
        incomingId = id;
        bannerText.setText(from + " challenges you.");
        banner.setVisible(true);
    }

    private void challengeUpdated(long id, String status) {
        if (status.equals("PENDING")) {
            outgoingId = id;
            showStatus("Waiting for " + outgoingTo + " to answer...");
            return;
        }
        if (id == incomingId) {
            incomingId = -1;
            banner.setVisible(false);
        }
        if (id == outgoingId) {
            outgoingId = -1;
            showStatus(switch (status) {
                case "ACCEPTED" -> "Accepted. Starting the match...";
                case "DECLINED" -> outgoingTo + " declined.";
                case "EXPIRED" -> outgoingTo + " did not answer in time.";
                default -> "The challenge was cancelled.";
            });
        }
    }

    private void queueUpdated(String status, String seconds) {
        switch (status) {
            case "WAITING" -> {
                queued = true;
                queue.setText("Leave queue");
                showStatus("Searching for a match... " + seconds + " s");
            }
            case "CANCELLED" -> {
                queued = false;
                queue.setText("Random match");
                showStatus("Left the queue.");
            }
            default -> {
            }
        }
    }

    /** A match has started, so every lobby action in progress is over. */
    private void matchStarted() {
        queued = false;
        queue.setText("Random match");
        incomingId = -1;
        outgoingId = -1;
        banner.setVisible(false);
        showStatus(" ");
    }

    private void showStatus(String text) {
        status.setText(text);
    }
}
