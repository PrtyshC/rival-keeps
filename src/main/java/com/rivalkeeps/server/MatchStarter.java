package com.rivalkeeps.server;

import com.rivalkeeps.shared.AiLevel;

/**
 * How the lobby and the queue start a match without knowing how matches are built. The caller has already
 * moved the players to IN_MATCH with compare-and-set. Server implements this.
 */
public interface MatchStarter {

    void startPlayers(Session first, Session second);

    void startAgainstAi(Session human, AiLevel level);
}
