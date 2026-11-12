package com.rivalkeeps.server;

import com.rivalkeeps.shared.Side;

/** Where one player sits in a match: which match, which side they play, and who they play against. */
public record Seat(Match match, Side side, String opponent) {
}
