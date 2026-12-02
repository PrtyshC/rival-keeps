package com.rivalkeeps.client.screens;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.function.Consumer;

import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JTextField;

import com.rivalkeeps.client.ui.Ui;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * The friends half of the lobby (spec Phase 8): the friends list with each one's status, the requests
 * waiting for an answer, and the box that sends a new request. It only sends requests and shows what the
 * server says back. EDT only.
 */
final class FriendsPane extends JPanel {

    private final Consumer<Message> send;
    private final Consumer<String> status;
    private final DefaultListModel<Friend> friendModel = new DefaultListModel<>();
    private final JList<Friend> friends = Ui.list(friendModel);
    private final DefaultListModel<String> requestModel = new DefaultListModel<>();
    private final JList<String> requests = Ui.list(requestModel);
    private final JTextField addName = Ui.field(12);
    private final JButton challenge = Ui.button("Challenge", this::challengeSelected);
    private final JButton remove = Ui.button("Remove", this::removeSelected);
    private final JLabel record = Ui.label(" ");
    private String askedAbout;

    FriendsPane(Consumer<Message> send, Consumer<String> status) {
        this.send = send;
        this.status = status;
        setOpaque(false);
        setLayout(new BorderLayout(6, 6));
        friends.setCellRenderer(new FriendRow());
        friends.addListSelectionListener(e -> {
            updateButtons();
            if (!e.getValueIsAdjusting()) {
                askHeadToHead();
            }
        });

        // One button row (the add-friend field is its own row) keeps the card short enough for 720 px.
        JPanel friendButtons = Ui.panel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        friendButtons.add(challenge);
        friendButtons.add(remove);
        JPanel addRow = Ui.panel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        addRow.add(addName);
        addRow.add(Ui.button("Add friend", this::addFriend));
        addName.addActionListener(e -> addFriend());
        JPanel rows = Ui.panel(new GridLayout(2, 1, 0, 4));
        rows.add(friendButtons);
        rows.add(addRow);
        JPanel underFriends = Ui.panel(new BorderLayout(0, 4));
        underFriends.add(record, BorderLayout.NORTH);
        underFriends.add(rows, BorderLayout.CENTER);

        JPanel top = Ui.panel(new BorderLayout(6, 6));
        top.add(Ui.title("Friends"), BorderLayout.NORTH);
        top.add(Ui.scroll(friends), BorderLayout.CENTER);
        top.add(underFriends, BorderLayout.SOUTH);

        JPanel requestButtons = Ui.panel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        requestButtons.add(Ui.button("Accept", () -> answer(MessageType.FRIEND_ACCEPT)));
        requestButtons.add(Ui.button("Decline", () -> answer(MessageType.FRIEND_DECLINE)));
        JPanel bottom = Ui.panel(new BorderLayout(6, 6));
        bottom.add(Ui.title("Friend requests"), BorderLayout.NORTH);
        bottom.add(Ui.scroll(requests), BorderLayout.CENTER);
        bottom.add(requestButtons, BorderLayout.SOUTH);
        requests.setVisibleRowCount(2);

        add(top, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);
        updateButtons();
    }

    /** The full list from a FRIENDS message. The selection is kept when that friend is still there. */
    void setFriends(String list) {
        Friend selected = friends.getSelectedValue();
        friendModel.clear();
        for (Friend friend : Friend.parse(list)) {
            friendModel.addElement(friend);
            if (selected != null && selected.name().equals(friend.name())) {
                friends.setSelectedValue(friend, true);
            }
        }
        updateButtons();
    }

    /** One friend changed state (a PRESENCE message). A name that is not in the list is ignored. */
    void presence(String name, String newStatus, int rating) {
        for (int i = 0; i < friendModel.size(); i++) {
            if (friendModel.get(i).name().equals(name)) {
                friendModel.set(i, new Friend(name, newStatus, rating));
            }
        }
        updateButtons();
    }

    /** The answer to askHeadToHead: "You 3 - 5 Sam" under the list, if that friend is still selected. */
    void headToHead(String name, int myWins, int theirWins) {
        Friend selected = friends.getSelectedValue();
        if (selected != null && selected.name().equals(name)) {
            record.setText(recordText(name, myWins, theirWins));
        }
    }

    static String recordText(String name, int myWins, int theirWins) {
        return "Head-to-head:  You " + myWins + " - " + theirWins + " " + name;
    }

    /** Selecting a friend asks the server for the record against them. */
    private void askHeadToHead() {
        Friend selected = friends.getSelectedValue();
        record.setText(" ");
        if (selected != null && !selected.name().equals(askedAbout)) {
            askedAbout = selected.name();
            send.accept(Message.of(MessageType.GET_STATS, selected.name()));
        } else if (selected == null) {
            askedAbout = null;
        }
    }

    /** The full list from a FRIEND_REQUESTS message. Returns true when it holds a request that is new. */
    boolean setRequests(String list) {
        int before = requestModel.size();
        requestModel.clear();
        if (!list.isEmpty()) {
            for (String name : list.split(";")) {
                requestModel.addElement(name);
            }
        }
        return requestModel.size() > before;
    }

    private void challengeSelected() {
        Friend target = friends.getSelectedValue();
        if (target != null && target.canChallenge()) {
            send.accept(Message.of(MessageType.CHALLENGE, target.name()));
            status.accept("Challenging " + target.name() + "...");
        }
    }

    private void removeSelected() {
        Friend target = friends.getSelectedValue();
        if (target != null) {
            send.accept(Message.of(MessageType.FRIEND_REMOVE, target.name()));
        }
    }

    private void addFriend() {
        String name = addName.getText().trim();
        if (!name.matches("[A-Za-z0-9_]{3,16}")) {
            status.accept("Type the friend's user name first.");
            return;
        }
        send.accept(Message.of(MessageType.FRIEND_REQUEST, name));
        status.accept("Friend request sent to " + name + ".");
        addName.setText("");
    }

    private void answer(MessageType type) {
        String from = requests.getSelectedValue();
        if (from == null && requestModel.size() == 1) {
            from = requestModel.get(0);
        }
        if (from == null) {
            status.accept("Pick a request first.");
            return;
        }
        send.accept(Message.of(type, from));
    }

    private void updateButtons() {
        Friend selected = friends.getSelectedValue();
        challenge.setEnabled(selected != null && selected.canChallenge());
        remove.setEnabled(selected != null);
    }
}
