package com.rivalkeeps.client.screens;

import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.function.Consumer;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

import com.rivalkeeps.client.audio.Sound;
import com.rivalkeeps.client.render.Theme;
import com.rivalkeeps.client.ui.MenuBackdrop;
import com.rivalkeeps.client.ui.Ui;
import com.rivalkeeps.client.ui.VolumeRows;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * The lobby (spec Phases 8 and 9): friends and requests on the left; on the right, three tabs for finding
 * a match, the leaderboard, and the player's own stats. It sends requests and shows what the server says.
 * The server decides every change of state, so this panel never guesses. Runs on the EDT.
 */
public final class LobbyPanel extends MenuBackdrop {

    private static final long serialVersionUID = 1L;

    private static final String PLAY = "Play";
    private static final String RANKS = "Leaderboard";
    private static final String STATS = "My stats";

    private final transient Consumer<Message> send;
    private final JLabel who = Ui.title(" ");
    private final JLabel status = Ui.label(" ");
    private final FriendsPane friends;
    private final PlayPane play;
    private final RankPane ranks = new RankPane();
    private final StatsPane stats = new StatsPane();
    private final CardLayout tabs = new CardLayout();
    private final JPanel tabBody = Ui.panel(tabs);
    private String myName = "";

    /** send takes every request the lobby makes. In the game it is the server connection. */
    public LobbyPanel(Consumer<Message> send) {
        this(send, () -> { });
    }

    /** onTutorial is what the Tutorial button does. */
    public LobbyPanel(Consumer<Message> send, Runnable onTutorial) {
        this(send, onTutorial, () -> { });
    }

    /** onTutorial starts the basic tutorial (the big button); onAdvanced starts the full one. */
    public LobbyPanel(Consumer<Message> send, Runnable onTutorial, Runnable onAdvanced) {
        super(new BorderLayout(12, 10), "RIVAL KEEPS");
        this.send = send;
        // The top inset leaves room for the title ribbon that the backdrop paints.
        setBorder(BorderFactory.createEmptyBorder(104, 40, 18, 40));
        who.setForeground(Theme.TEXT);
        status.setForeground(Theme.GOLD);
        status.setFont(Theme.font(17));
        play = new PlayPane(send, this::showStatus, onTutorial, onAdvanced);
        friends = new FriendsPane(message -> {
            if (message.type() == MessageType.CHALLENGE) {
                play.challenging(message.fields().get(0));
            }
            send.accept(message);
        }, this::showStatus);

        JPanel top = Ui.panel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        top.add(who);
        top.add(Ui.button("Log out", () -> send.accept(Message.of(MessageType.LOGOUT))));
        top.add(Ui.button("Sound", () -> VolumeRows.showDialog(this)));
        top.add(Ui.button("Glossary", () -> GlossaryDialog.show(this, false)));

        JPanel tabRow = Ui.panel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        tabRow.add(Ui.button(PLAY, () -> showTab(PLAY)));
        tabRow.add(Ui.button(RANKS, () -> showTab(RANKS)));
        tabRow.add(Ui.button(STATS, () -> showTab(STATS)));
        tabBody.add(play, PLAY);
        tabBody.add(ranks, RANKS);
        tabBody.add(stats, STATS);
        JPanel right = Ui.paper(new BorderLayout(8, 12));
        right.add(tabRow, BorderLayout.NORTH);
        right.add(tabBody, BorderLayout.CENTER);

        JPanel middle = Ui.panel(new GridLayout(1, 2, 16, 0));
        JPanel left = Ui.paper(new BorderLayout());
        left.add(friends, BorderLayout.CENTER);
        middle.add(left);
        middle.add(right);
        add(top, BorderLayout.NORTH);
        add(middle, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
    }

    public void showLoggedIn(String name, int rating) {
        myName = name;
        ranks.myName(name);
        showRating(rating);
        play.reset();
        showTab(PLAY);
        showStatus(" ");
    }

    /**
     * Called when the lobby comes back after a match. The rating may have changed, so the player's own stats
     * are asked for again; the answer updates the header.
     */
    public void refresh() {
        if (!myName.isEmpty()) {
            send.accept(Message.of(MessageType.GET_STATS, myName));
        }
    }

    /** Routes one lobby message from the server. */
    public void onMessage(Message message) {
        List<String> f = message.fields();
        switch (message.type()) {
            case FRIENDS -> friends.setFriends(f.get(0));
            case FRIEND_REQUESTS -> {
                if (friends.setRequests(f.get(0))) {
                    Sound.play("friend");
                    showStatus("You have a new friend request.");
                }
            }
            case PRESENCE -> friends.presence(f.get(0), f.get(1), Integer.parseInt(f.get(2)));
            case LEADERBOARD -> ranks.setRows(f.get(0));
            case STATS -> onStats(f);
            case MATCH_START -> {
                play.onMessage(message);
                showStatus(" ");
                Sound.play("match_found");
            }
            case CHALLENGE_IN -> {
                play.onMessage(message);
                showTab(PLAY);
                Sound.play("challenge");
            }
            case ERROR -> showStatus(f.size() > 1 ? f.get(1) : f.get(0));
            default -> play.onMessage(message);
        }
    }

    /** My own STATS fill the stats tab and the header. Anyone else's are a head-to-head for the friends list. */
    private void onStats(List<String> f) {
        if (f.get(0).equals(myName)) {
            stats.setStats(f);
            showRating(Integer.parseInt(f.get(1)));
        } else {
            friends.headToHead(f.get(0), Integer.parseInt(f.get(7)), Integer.parseInt(f.get(8)));
        }
    }

    /** Opening a tab asks the server for fresh numbers, so the tab is never stale. */
    private void showTab(String tab) {
        tabs.show(tabBody, tab);
        if (myName.isEmpty()) {
            return;
        }
        if (tab.equals(RANKS)) {
            send.accept(Message.of(MessageType.GET_LEADERBOARD));
        } else if (tab.equals(STATS)) {
            send.accept(Message.of(MessageType.GET_STATS, myName));
        }
    }

    private void showRating(int rating) {
        who.setText(myName + "  (rating " + rating + ")");
    }

    private void showStatus(String text) {
        status.setText(text);
    }
}
