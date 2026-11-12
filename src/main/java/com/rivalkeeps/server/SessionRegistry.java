package com.rivalkeeps.server;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import com.rivalkeeps.server.db.UserRow;
import com.rivalkeeps.shared.Message;
import com.rivalkeeps.shared.MessageType;

/**
 * Who is online, by name. Names are unique, so a second login with the same name is refused. A change of
 * state is pushed to that player's online friends, using the same non-blocking send as matches.
 */
public final class SessionRegistry {

    public static final String OFFLINE = "OFFLINE";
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

    /** The session a login token belongs to, or null. A session that has ended is not found. */
    public Session findByToken(String token) {
        for (Session session : byName.values()) {
            if (token.equals(session.token())) {
                return session;
            }
        }
        return null;
    }

    public List<Session> all() {
        return new ArrayList<>(byName.values());
    }

    /** What a friend sees for this player: the state name, or OFFLINE once the player is gone. */
    public String statusOf(String name) {
        Session session = byName.get(name);
        return session == null ? OFFLINE : session.state().name();
    }

    /**
     * Pushes this player's status to their online friends only (spec Phase 8). Call it after every change
     * of state. Nobody else is told, so a stranger cannot watch when someone is online.
     */
    public void announce(Session who) {
        String status = byName.get(who.name()) == who ? who.state().name() : OFFLINE;
        Message message = Message.of(MessageType.PRESENCE, who.name(), status, Integer.toString(who.rating()));
        for (String friend : who.friends()) {
            Session online = byName.get(friend);
            if (online != null) {
                online.send(message);
            }
        }
    }
}
