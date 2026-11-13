package com.rivalkeeps.client.screens;

import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

import com.rivalkeeps.client.ui.Ui;
import com.rivalkeeps.shared.AiLevel;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * The "find a match" half of the lobby: the random queue, a match against the AI at a chosen level, a
 * challenge to anyone online by user name, and the banner for a challenge that someone sent you. The server
 * decides every change of state, so this pane never guesses; it shows what the server says. EDT only.
 */
final class PlayPane extends JPanel {

    private final Consumer<Message> send;
    private final Consumer<String> status;
    private final JButton queue = Ui.button("Random match", this::toggleQueue);
    private final JComboBox<String> difficulty = new JComboBox<>(levelLabels());
    private final JButton playAi = Ui.button("Play vs AI", this::playAi);
    private final JTextField challengeName = Ui.field(12);
    private final JPanel banner = Ui.panel(new FlowLayout(FlowLayout.LEFT, 6, 0));
    private final JLabel bannerText = Ui.label("");

    private boolean queued;
    private long incomingId = -1;
    private long outgoingId = -1;
    private String outgoingTo = "";

    PlayPane(Consumer<Message> send, Consumer<String> status) {
        this.send = send;
        this.status = status;
        setOpaque(false);
        setLayout(new GridLayout(0, 1, 0, 8));

        JPanel queueRow = Ui.panel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        queueRow.add(queue);
        JPanel aiRow = Ui.panel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        aiRow.add(playAi);
        aiRow.add(difficulty);
        JPanel byName = Ui.panel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        byName.add(challengeName);
        byName.add(Ui.button("Challenge by name", this::challengeByName));
        challengeName.addActionListener(e -> challengeByName());
        banner.add(bannerText);
        banner.add(Ui.button("Accept", () -> answer(MessageType.CHALLENGE_ACCEPT)));
        banner.add(Ui.button("Decline", () -> answer(MessageType.CHALLENGE_DECLINE)));
        banner.setVisible(false);

        add(Ui.title("Play"));
        add(queueRow);
        add(Ui.label("Or play the computer, at the level you choose:"));
        add(aiRow);
        add(Ui.label("Or challenge any online player:"));
        add(byName);
        add(banner);
    }

    private static String[] levelLabels() {
        AiLevel[] levels = AiLevel.values();
        String[] labels = new String[levels.length];
        for (int i = 0; i < levels.length; i++) {
            labels[i] = levels[i].label();
        }
        return labels;
    }

    /** Remembers who a challenge went to, so later updates can name them. FriendsPane calls this too. */
    void challenging(String name) {
        outgoingTo = name;
    }

    void onMessage(Message message) {
        switch (message.type()) {
            case CHALLENGE_IN -> {
                incomingId = Long.parseLong(message.fields().get(0));
                bannerText.setText(message.fields().get(1) + " challenges you!");
                banner.setVisible(true);
            }
            case CHALLENGE_UPDATE -> challengeUpdated(Long.parseLong(message.fields().get(0)),
                    message.fields().get(1));
            case QUEUE_STATUS -> queueUpdated(message.fields().get(0), message.fields().get(1));
            case MATCH_START -> reset();
            default -> {
            }
        }
    }

    /** A match started or the player logged out, so every lobby action in progress is over. */
    void reset() {
        queued = false;
        queue.setText("Random match");
        playAi.setEnabled(true);
        incomingId = -1;
        outgoingId = -1;
        banner.setVisible(false);
    }

    private void toggleQueue() {
        send.accept(Message.of(queued ? MessageType.QUEUE_LEAVE : MessageType.QUEUE_JOIN));
    }

    private void playAi() {
        AiLevel level = AiLevel.values()[difficulty.getSelectedIndex()];
        send.accept(Message.of(MessageType.PLAY_AI, level.name()));
        status.accept("Starting a " + level.label().toLowerCase() + " match against the computer...");
    }

    private void challengeByName() {
        String name = challengeName.getText().trim();
        if (!name.matches("[A-Za-z0-9_]{3,16}")) {
            status.accept("Type the player's user name first.");
            return;
        }
        challenging(name);
        send.accept(Message.of(MessageType.CHALLENGE, name));
        status.accept("Challenging " + name + "...");
    }

    private void answer(MessageType type) {
        if (incomingId >= 0) {
            send.accept(Message.of(type, Long.toString(incomingId)));
        }
        incomingId = -1;
        banner.setVisible(false);
    }

    private void challengeUpdated(long id, String update) {
        if (update.equals("PENDING")) {
            outgoingId = id;
            status.accept("Waiting for " + outgoingTo + " to answer...");
            return;
        }
        if (id == incomingId) {
            incomingId = -1;
            banner.setVisible(false);
            status.accept("That challenge is over.");
        }
        if (id == outgoingId) {
            outgoingId = -1;
            status.accept(switch (update) {
                case "ACCEPTED" -> "Accepted. Starting the match...";
                case "DECLINED" -> outgoingTo + " declined.";
                case "EXPIRED" -> outgoingTo + " did not answer in time.";
                default -> "The challenge was cancelled.";
            });
        }
    }

    private void queueUpdated(String update, String seconds) {
        switch (update) {
            case "WAITING" -> {
                queued = true;
                queue.setText("Leave queue");
                playAi.setEnabled(false);
                status.accept("Searching for another player... " + seconds + " s");
            }
            case "CANCELLED" -> {
                queued = false;
                queue.setText("Random match");
                playAi.setEnabled(true);
                status.accept("Left the queue.");
            }
            default -> {
            }
        }
    }
}
