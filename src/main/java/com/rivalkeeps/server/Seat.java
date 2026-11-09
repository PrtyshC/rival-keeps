package com.rivalkeeps.server;

import com.rivalkeeps.shared.Side;

/** Where one connection sits in a match: which match, and which side it plays. */
public record Seat(Match match, Side side) {
}
