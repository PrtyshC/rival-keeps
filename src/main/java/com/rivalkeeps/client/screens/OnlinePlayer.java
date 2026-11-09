package com.rivalkeeps.client.screens;

import java.util.ArrayList;
import java.util.List;

/**
 * One row of the lobby list, read from a PLAYERS message: "name,STATE,rating" items separated by ";".
 * The server built the text, so a malformed item is a protocol bug and is reported, not guessed at.
 */
public record OnlinePlayer(String name, String state, int rating) {

    public static List<OnlinePlayer> parse(String list) {
        List<OnlinePlayer> players = new ArrayList<>();
        if (list.isEmpty()) {
            return players;
        }
        for (String item : list.split(";")) {
            String[] parts = item.split(",");
            if (parts.length != 3) {
                throw new IllegalArgumentException("bad player entry: " + item);
            }
            players.add(new OnlinePlayer(parts[0], parts[1], Integer.parseInt(parts[2])));
        }
        return players;
    }

    /** Shown in the list. The state is plain words so the player can read it at a glance. */
    @Override
    public String toString() {
        return name + "   (" + state.toLowerCase().replace('_', ' ') + ", rating " + rating + ")";
    }
}
