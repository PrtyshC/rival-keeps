package com.rivalkeeps.client.screens;

import java.util.ArrayList;
import java.util.List;

/**
 * One row of the friends list, read from a FRIENDS message: "name,STATUS,rating" items separated by ";".
 * The server built the text, so a malformed item is a protocol bug and is reported, not guessed at.
 */
public record Friend(String name, String status, int rating) {

    public static List<Friend> parse(String list) {
        List<Friend> friends = new ArrayList<>();
        if (list.isEmpty()) {
            return friends;
        }
        for (String item : list.split(";")) {
            String[] parts = item.split(",");
            if (parts.length != 3) {
                throw new IllegalArgumentException("bad friend entry: " + item);
            }
            friends.add(new Friend(parts[0], parts[1], Integer.parseInt(parts[2])));
        }
        return friends;
    }

    /** Only a friend who is idle in the lobby can take a challenge. */
    public boolean canChallenge() {
        return status.equals("LOBBY");
    }

    public boolean online() {
        return !status.equals("OFFLINE") && !status.equals("DISCONNECTED");
    }

    /** The status in plain words, for the list. */
    public String statusText() {
        return switch (status) {
            case "LOBBY" -> "online";
            case "IN_MATCH" -> "in a match";
            case "QUEUED" -> "searching";
            case "CHALLENGING" -> "challenging";
            case "DISCONNECTED" -> "reconnecting";
            default -> "offline";
        };
    }
}
