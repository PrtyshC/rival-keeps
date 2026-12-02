package com.rivalkeeps.client.screens;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.util.function.Consumer;

import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextArea;
import javax.swing.JTextField;

import com.rivalkeeps.client.render.Theme;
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
        this(send, status, () -> { });
    }

    PlayPane(Consumer<Message> send, Consumer<String> status, Runnable onTutorial) {
        this(send, status, onTutorial, () -> { });
    }

    /**
     * onTutorial opens the short basic tutorial (the big button, first on the pane, for new players);
     * onAdvanced opens the full one.
     */
    PlayPane(Consumer<Message> send, Consumer<String> status, Runnable onTutorial, Runnable onAdvanced) {
        this.send = send;
        this.status = status;
        setOpaque(false);
        // Each row keeps its own height (a grid of equal rows shrank the big tutorial button); hidden rows take none.
        setLayout(new GridBagLayout());

        // Queue and AI share one row so the whole pane fits in the card without clipping.
        JPanel fightRow = Ui.panel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        // Random match is the main action of the lobby, so it is the one big button; the rest are smaller.
        queue.setFont(Theme.font(20));
        queue.setPreferredSize(new Dimension(230, 56));
        Ui.small(playAi);
        fightRow.add(queue);
        fightRow.add(playAi);
        fightRow.add(difficulty);
        JPanel byName = Ui.panel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        byName.add(challengeName);
        byName.add(Ui.small(Ui.button("Challenge by name", this::challengeByName)));
        challengeName.addActionListener(e -> challengeByName());
        banner.add(bannerText);
        banner.add(Ui.button("Accept", () -> answer(MessageType.CHALLENGE_ACCEPT)));
        banner.add(Ui.button("Decline", () -> answer(MessageType.CHALLENGE_DECLINE)));
        banner.setVisible(false);

        JButton tutorial = Ui.button("Tutorial: learn to play", onTutorial);
        tutorial.setPreferredSize(new Dimension(COLUMN, 42));
        JButton advanced = Ui.button("Advanced tutorial", onAdvanced);
        advanced.setPreferredSize(new Dimension(COLUMN, 42));
        JPanel learn = Ui.panel(new GridLayout(1, 2, 12, 0));
        learn.add(column(tutorial, "A guided practice match: type arrows for gold, send troops, build."));
        learn.add(column(advanced, "Towers, upgrades, powers and popups, once you know the basics."));

        row(Ui.title("Play"));
        // The banner sits at the top so an incoming challenge can never fall off the bottom of the card.
        row(banner);
        row(heading("LEARN"));
        row(learn);
        row(heading("FIGHT"));
        row(fightRow);
        row(heading("CHALLENGE"));
        row(byName);
        // A last row that soaks up spare height, so the rows above stay at the top at their own size.
        GridBagConstraints rest = new GridBagConstraints();
        rest.gridy = rows;
        rest.weighty = 1;
        add(new JPanel(), rest);
    }

    private int rows;

    private static final int COLUMN = 264;

    /** A small dim section heading. */
    private static JLabel heading(String text) {
        JLabel label = Ui.label(text);
        label.setFont(Theme.font(13));
        label.setForeground(Ui.TEXT_DIM);
        return label;
    }

    /**
     * A dim description that wraps at the given width. A JTextArea wraps at its real width; an HTML label
     * measured wider than its style said and ran past the card edge. The fixed two-line height also keeps
     * GridBag from squeezing every row when a note reports a wide preferred size.
     */
    static JTextArea note(String text, int width) {
        JTextArea area = new JTextArea(text);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        area.setEditable(false);
        area.setFocusable(false);
        area.setOpaque(false);
        area.setBorder(null);
        area.setFont(Theme.font(13));
        area.setForeground(Ui.TEXT_DIM);
        area.setPreferredSize(new Dimension(width, 36));
        area.setMinimumSize(new Dimension(width, 36));
        return area;
    }

    private static JPanel column(JButton button, String description) {
        JPanel column = Ui.panel(new BorderLayout(0, 4));
        column.add(button, BorderLayout.NORTH);
        column.add(note(description, COLUMN), BorderLayout.CENTER);
        return column;
    }

    private void row(JComponent part) {
        GridBagConstraints c = new GridBagConstraints();
        c.gridy = rows++;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.NORTHWEST;
        c.insets = new java.awt.Insets(0, 0, 8, 0);
        add(part, c);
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
