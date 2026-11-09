package com.rivalkeeps.server;

/**
 * Elo rating math (spec 9.4, step 4). The winner gains exactly what the loser loses, so the total of all
 * ratings never changes. Used at match start, to show each player their change, and inside the match-end
 * transaction, which is the value that is saved.
 */
public final class Elo {

    private Elo() {
    }

    /** Points the winner gains. The expected score comes from the rating gap: an upset gains more. */
    public static int winnerGain(int winnerRating, int loserRating, int k) {
        double expectedWin = 1.0 / (1.0 + Math.pow(10, (loserRating - winnerRating) / 400.0));
        return (int) Math.round(k * (1.0 - expectedWin));
    }
}
