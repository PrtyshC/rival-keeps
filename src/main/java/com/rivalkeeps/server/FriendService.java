package com.rivalkeeps.server;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.rivalkeeps.server.db.FriendDao;
import com.rivalkeeps.server.db.Storage;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * Friend requests for logged-in players (spec Phase 8). Runs on the client's reader thread, because every
 * call reads or writes the database. After any change both players get their full lists again, which is
 * simpler than patching them and cannot drift. The friend names are also kept on the Session, so presence
 * can be pushed later without touching the database.
 */
final class FriendService {

    private static final Logger LOG = Logger.getLogger(FriendService.class.getName());

    private interface Work {
        void run() throws SQLException;
    }

    private interface Change {
        boolean run() throws SQLException;
    }

    private final Storage storage;
    private final SessionRegistry sessions;

    FriendService(Storage storage, SessionRegistry sessions) {
        this.storage = storage;
        this.sessions = sessions;
    }

    void request(Session from, String name) {
        attempt(from, () -> {
            String code = storage.write(c -> new FriendDao(c).request(from.userId(), name));
            switch (code) {
                case "OK", "ACCEPTED" -> refreshBoth(from, name);
                case "NO_SUCH_USER" -> error(from, code, "there is no player called " + name);
                case "SELF" -> error(from, code, "you cannot befriend yourself");
                case "ALREADY_SENT" -> error(from, code, "request already sent");
                default -> error(from, code, "you are already friends");
            }
        });
    }

    void accept(Session me, String name) {
        change(me, name, () -> storage.write(c -> new FriendDao(c).accept(me.userId(), name)),
                "NO_REQUEST", "that request is no longer open");
    }

    void decline(Session me, String name) {
        change(me, name, () -> storage.write(c -> new FriendDao(c).decline(me.userId(), name)),
                "NO_REQUEST", "that request is no longer open");
    }

    void remove(Session me, String name) {
        change(me, name, () -> storage.write(c -> new FriendDao(c).remove(me.userId(), name)),
                "NOT_FRIENDS", "you are not friends with " + name);
    }

    /** Sends this player their friends (with status) and their open requests, and remembers the friend names. */
    void refresh(Session who) {
        attempt(who, () -> {
            List<FriendDao.Friend> friends = storage.read(c -> new FriendDao(c).friends(who.userId()));
            List<String> requests = storage.read(c -> new FriendDao(c).requestsTo(who.userId()));
            Set<String> names = new HashSet<>();
            StringBuilder list = new StringBuilder();
            for (FriendDao.Friend friend : friends) {
                names.add(friend.name());
                Session online = sessions.find(friend.name());
                // An online friend's session holds the newest rating; the database may be a save behind.
                int rating = online == null ? friend.rating() : online.rating();
                list.append(list.isEmpty() ? "" : ";").append(friend.name()).append(',')
                        .append(sessions.statusOf(friend.name())).append(',').append(rating);
            }
            who.friends(names);
            who.send(Message.of(MessageType.FRIENDS, list.toString()));
            who.send(Message.of(MessageType.FRIEND_REQUESTS, String.join(";", requests)));
        });
    }

    private void change(Session me, String name, Change change, String failCode, String failText) {
        attempt(me, () -> {
            if (change.run()) {
                refreshBoth(me, name);
            } else {
                error(me, failCode, failText);
            }
        });
    }

    /** Both players see the change at once. The other one may be offline, and then has nothing to refresh. */
    private void refreshBoth(Session me, String otherName) {
        refresh(me);
        Session other = sessions.find(otherName);
        if (other != null) {
            refresh(other);
        }
    }

    private static void attempt(Session who, Work work) {
        try {
            work.run();
        } catch (SQLException e) {
            LOG.log(Level.SEVERE, "friend request failed for " + who.name(), e);
            error(who, "SERVER_ERROR", "the server could not save that, try again");
        }
    }

    private static void error(Session who, String code, String text) {
        who.send(Message.of(MessageType.ERROR, code, text));
    }
}
