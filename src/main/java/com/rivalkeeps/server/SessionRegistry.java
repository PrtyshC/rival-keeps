package com.rivalkeeps.server;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import com.rivalkeeps.server.db.UserRow;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * Who is online, by name. Names are unique, so a second login with the same name is refused. The lobby
 * list is sent to every logged-in player whenever it changes, using the same non-blocking send as matches.
 */
public final class SessionRegistry {

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    private final ConcurrentHashMap<String, Session> byName = new ConcurrentHashMap<>();

    /** Letters, digits and _, 3 to 16 characters. Also keeps names safe inside protocol fields. */
    public static boolean validName(String name) {
        return NAME.matcher(name).matches();
    }

    /** Adds the player, or returns null when the name is already online. */
    public Session add(String name, int rating, MessageSink sink) {
        return put(new Session(name, rating, sink));
    }

    /** Adds a logged-in account, or returns null when that name is already online. */
    public Session add(UserRow user, String token, MessageSink sink) {
        return put(new Session(user.username(), user.id(), user.rating(), token, sink));
    }

    private Session put(Session session) {
        return byName.putIfAbsent(session.name(), session) == null ? session : null;
    }

    public void remove(Session session) {
        byName.remove(session.name(), session);
    }

    /** The online player with this name, or null. */
    public Session find(String name) {
        return byName.get(name);
    }

    public List<Session> all() {
        return new ArrayList<>(byName.values());
    }

    /** Sends the whole online list to everyone: "name,STATE,rating;..." */
    public void broadcastPlayers() {
        StringBuilder list = new StringBuilder();
        for (Session session : all()) {
            if (list.length() > 0) {
                list.append(';');
            }
            list.append(session.name()).append(',').append(session.state()).append(',').append(session.rating());
        }
        Message message = Message.of(MessageType.PLAYERS, list.toString());
        for (Session session : all()) {
            session.send(message);
        }
    }
}
